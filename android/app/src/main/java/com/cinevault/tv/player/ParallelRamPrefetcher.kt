package com.cinevault.tv.player

import android.net.Uri
import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

internal enum class RamSlotState {
    DOWNLOADING,
    COMPLETE,
    FAILED,
    CANCELLED
}

/**
 * A single 2 MB in-RAM chunk slot filled sequentially by one background Range worker
 * and read concurrently (zero-copy via [filledBytes] happens-before visibility) by ExoPlayer.
 */
internal class RamChunkSlot(
    val chunkIndex: Long,
    val expectedLength: Int,
    val generation: Long,
    val data: ByteArray
) {
    val monitor = Object()

    @Volatile
    var filledBytes: Int = 0

    @Volatile
    var state: RamSlotState = RamSlotState.DOWNLOADING

    // Guarded by ParallelRamSession.lock
    var pinCount: Int = 0
    var workerActive: Boolean = true
    var pendingRecycle: Boolean = false
    var activeCall: Call? = null

    fun notifyWaiters() {
        synchronized(monitor) {
            monitor.notifyAll()
        }
    }
}

/**
 * Pure in-RAM parallel HTTP Range reader session for a single media stream.
 *
 * Zero disk I/O: uses a strictly bounded, reusable pool of 2 MB ByteArrays in RAM
 * (12 MB on low-RAM TVs, up to 20 MB on normal TVs) fed by 2 or 4 concurrent HTTP/1.1
 * Range connections. Feeds ExoPlayer's own RAM [androidx.media3.exoplayer.DefaultLoadControl]
 * at memory-copy speed while keeping seeking instant and memory strictly bounded.
 */
@OptIn(UnstableApi::class)
class ParallelRamSession(
    private val originalStreamUrl: String,
    private val userAgent: String,
    private val extraHeaders: Map<String, String>,
    httpClient: OkHttpClient,
    parallelConnections: Int,
    isLowRamDevice: Boolean,
    private val onContentLengthResolved: ((Long) -> Unit)? = null
) {
    private val workerHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val requestedWorkers: Int = parallelConnections.coerceIn(1, 4)

    // Strictly bounded RAM window: <= 20 MB on normal TVs, <= 12 MB on low-RAM TVs
    private val windowAheadChunks: Int = if (isLowRamDevice) {
        (requestedWorkers + 2).coerceIn(4, 6)
    } else {
        (requestedWorkers * 2 + 2).coerceIn(6, 10)
    }

    private val maxPoolSize: Int = windowAheadChunks + 2

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val lock = Any()
    private val slots = HashMap<Long, RamChunkSlot>()
    private val bufferPool = ArrayDeque<ByteArray>()
    private var totalAllocatedBuffers: Int = 0
    private val workerJobs = mutableListOf<Job>()
    private val workerWakeSignal = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var released: Boolean = false

    @Volatile
    private var disabled: Boolean = requestedWorkers <= 1

    @Volatile
    private var paused: Boolean = false

    @Volatile
    private var playbackStarted: Boolean = false

    @Volatile
    private var effectiveMaxWorkers: Int = requestedWorkers

    @Volatile
    private var totalLength: Long = C.LENGTH_UNSET.toLong()

    @Volatile
    private var resolvedUri: String = originalStreamUrl

    @Volatile
    private var playheadChunk: Long = 0L

    @Volatile
    private var generation: Long = 1L

    @Volatile
    private var rateLimitUntilMs: Long = 0L

    private var consecutiveRateLimits: Int = 0
    private var consecutiveWorkerFailures: Int = 0

    private val activeWorkerConns = AtomicInteger(0)
    private val activeUpstreamConns = AtomicInteger(0)
    private val activeDirectFetches = AtomicInteger(0)

    val isDisabled: Boolean
        get() = disabled || released

    val isReady: Boolean
        get() = !disabled && !released && totalLength >= MIN_STREAM_SIZE_FOR_PARALLEL

    val hasPlaybackStarted: Boolean
        get() = playbackStarted

    fun currentTotalLength(): Long = totalLength

    fun currentResolvedUri(): String = resolvedUri

    fun isPrimaryStreamUri(uri: Uri): Boolean {
        val raw = uri.toString()
        if (raw.isBlank()) return false
        return raw == originalStreamUrl || raw == resolvedUri
    }

    fun activeConnectionsCount(): Int {
        if (released) return 0
        return (activeWorkerConns.get() + activeUpstreamConns.get()).coerceAtLeast(0)
    }

    internal fun onUpstreamActiveChanged(delta: Int) {
        val next = activeUpstreamConns.addAndGet(delta)
        if (next < 0) activeUpstreamConns.set(0)
    }

    fun notifyPlaybackStarted() {
        if (disabled || released) return
        if (!playbackStarted) {
            playbackStarted = true
            if (isReady && !paused) {
                scheduleWorkers()
            }
        }
    }

    fun setPaused(isPaused: Boolean) {
        if (released) return
        paused = isPaused
        if (!isPaused && isReady && playbackStarted) {
            workerWakeSignal.trySend(Unit)
            scheduleWorkers()
        }
    }

    internal fun onUpstreamOpened(
        finalUrl: String?,
        contentLength: Long,
        supportsRanges: Boolean
    ) {
        if (released) return
        if (!supportsRanges) {
            disable()
            return
        }
        var shouldStart = false
        synchronized(lock) {
            if (released || disabled) return
            if (!finalUrl.isNullOrBlank() &&
                (finalUrl.startsWith("http://", ignoreCase = true) ||
                    finalUrl.startsWith("https://", ignoreCase = true))
            ) {
                resolvedUri = finalUrl
            }
            if (contentLength > 0L && totalLength <= 0L) {
                totalLength = contentLength
                onContentLengthResolved?.invoke(contentLength)
            }
            shouldStart = playbackStarted && totalLength >= MIN_STREAM_SIZE_FOR_PARALLEL
        }
        if (shouldStart) {
            scheduleWorkers()
        }
    }

    internal fun hasReadyBytesForSeek(chunkIdx: Long, offsetInChunk: Int): Boolean {
        if (!isReady) return false
        synchronized(lock) {
            val slot = slots[chunkIdx] ?: return false
            if (slot.state == RamSlotState.FAILED || slot.state == RamSlotState.CANCELLED) return false
            return slot.filledBytes > offsetInChunk
        }
    }

    internal fun updatePlayhead(chunkIdx: Long, kickWorkers: Boolean = true) {
        if (released || disabled) return
        val safeChunk = chunkIdx.coerceAtLeast(0L)
        val callsToCancel = ArrayList<Call>()
        val slotsToWake = ArrayList<RamChunkSlot>()
        synchronized(lock) {
            playheadChunk = safeChunk
            evictOutsideWindowLocked(safeChunk, callsToCancel, slotsToWake)
        }
        for (call in callsToCancel) {
            runCatching { call.cancel() }
        }
        for (slot in slotsToWake) {
            slot.notifyWaiters()
        }
        if (kickWorkers && isReady && !paused) {
            workerWakeSignal.trySend(Unit)
            scheduleWorkers()
        }
    }

    /**
     * Cancels obsolete workers and immediately recycles out-of-window RAM chunks
     * so seeking has zero latency and zero stale network contention.
     */
    internal fun prepareForSeek(targetChunk: Long) {
        if (released || disabled) return
        val safeChunk = targetChunk.coerceAtLeast(0L)
        val callsToCancel = ArrayList<Call>()
        val slotsToWake = ArrayList<RamChunkSlot>()
        synchronized(lock) {
            playheadChunk = safeChunk
            generation += 1L
            val windowEnd = safeChunk + windowAheadChunks
            val iterator = slots.entries.iterator()
            while (iterator.hasNext()) {
                val (idx, slot) = iterator.next()
                if (idx < safeChunk || idx >= windowEnd) {
                    iterator.remove()
                    slot.state = RamSlotState.CANCELLED
                    slot.pendingRecycle = true
                    slot.activeCall?.let { callsToCancel.add(it) }
                    slot.activeCall = null
                    slotsToWake.add(slot)
                    tryRecycleSlotLocked(slot)
                }
            }
        }
        for (call in callsToCancel) {
            runCatching { call.cancel() }
        }
        for (slot in slotsToWake) {
            slot.notifyWaiters()
        }
        workerWakeSignal.trySend(Unit)
    }

    /**
     * Acquires a pinned reference to [chunkIdx] (creating and dispatching it if not yet queued).
     * Caller MUST pair every non-null return with [releaseSlotPin].
     */
    internal fun acquireOrStartSlot(chunkIdx: Long): RamChunkSlot? {
        if (!isReady) return null
        val total = totalLength
        val chunkStart = chunkIdx * CHUNK_SIZE
        if (chunkStart < 0L || chunkStart >= total) return null

        var createdNew = false
        val slot: RamChunkSlot
        synchronized(lock) {
            if (!isReady) return null
            val existing = slots[chunkIdx]
            if (existing != null &&
                existing.state != RamSlotState.FAILED &&
                existing.state != RamSlotState.CANCELLED
            ) {
                existing.pinCount += 1
                slot = existing
            } else {
                if (existing != null) {
                    slots.remove(chunkIdx)
                    existing.pendingRecycle = true
                    tryRecycleSlotLocked(existing)
                }
                if (activeDirectFetches.get() >= MAX_DIRECT_FETCHES) return null
                val buf = borrowBufferLocked() ?: return null
                val expectedLen = minOf(CHUNK_SIZE, total - chunkStart).toInt()
                val fresh = RamChunkSlot(
                    chunkIndex = chunkIdx,
                    expectedLength = expectedLen,
                    generation = generation,
                    data = buf
                )
                fresh.pinCount = 1
                slots[chunkIdx] = fresh
                slot = fresh
                createdNew = true
            }
        }
        if (createdNew) {
            launchDirectFetchForSlot(slot)
        }
        scheduleWorkers()
        return slot
    }

    internal fun releaseSlotPin(slot: RamChunkSlot) {
        synchronized(lock) {
            if (slot.pinCount > 0) {
                slot.pinCount -= 1
            }
            if (slot.pendingRecycle) {
                tryRecycleSlotLocked(slot)
            }
        }
    }

    fun disable() {
        val callsToCancel = ArrayList<Call>()
        val slotsToWake = ArrayList<RamChunkSlot>()
        synchronized(lock) {
            if (disabled) return
            disabled = true
            generation += 1L
            for (slot in slots.values) {
                slot.state = RamSlotState.CANCELLED
                slot.pendingRecycle = true
                slot.activeCall?.let { callsToCancel.add(it) }
                slot.activeCall = null
                slotsToWake.add(slot)
                tryRecycleSlotLocked(slot)
            }
            slots.clear()
            bufferPool.clear()
            totalAllocatedBuffers = 0
        }
        for (call in callsToCancel) {
            runCatching { call.cancel() }
        }
        for (slot in slotsToWake) {
            slot.notifyWaiters()
        }
        workerWakeSignal.trySend(Unit)
    }

    fun release() {
        val callsToCancel = ArrayList<Call>()
        val slotsToWake = ArrayList<RamChunkSlot>()
        synchronized(lock) {
            if (released) return
            released = true
            disabled = true
            generation += 1L
            for (slot in slots.values) {
                slot.state = RamSlotState.CANCELLED
                slot.pendingRecycle = true
                slot.activeCall?.let { callsToCancel.add(it) }
                slot.activeCall = null
                slotsToWake.add(slot)
            }
            slots.clear()
            bufferPool.clear()
            totalAllocatedBuffers = 0
            workerJobs.forEach { it.cancel() }
            workerJobs.clear()
        }
        for (call in callsToCancel) {
            runCatching { call.cancel() }
        }
        for (slot in slotsToWake) {
            slot.notifyWaiters()
        }
        workerWakeSignal.close()
        scope.cancel()
    }

    private fun borrowBufferLocked(): ByteArray? {
        if (bufferPool.isNotEmpty()) {
            return bufferPool.removeFirst()
        }
        if (totalAllocatedBuffers >= maxPoolSize) {
            return null
        }
        totalAllocatedBuffers += 1
        return ByteArray(CHUNK_SIZE_INT)
    }

    private fun tryRecycleSlotLocked(slot: RamChunkSlot) {
        if (slot.pinCount == 0 && !slot.workerActive && slot.pendingRecycle) {
            slot.pendingRecycle = false
            if (!released && !disabled && bufferPool.size < maxPoolSize) {
                bufferPool.addLast(slot.data)
            } else if (totalAllocatedBuffers > 0) {
                totalAllocatedBuffers -= 1
            }
        }
    }

    private fun evictOutsideWindowLocked(
        currentChunk: Long,
        callsToCancel: MutableList<Call>,
        slotsToWake: MutableList<RamChunkSlot>
    ) {
        val minKeep = (currentChunk - MAX_RETAIN_BEHIND_CHUNKS).coerceAtLeast(0L)
        val maxKeepExclusive = currentChunk + windowAheadChunks + 2L
        val iterator = slots.entries.iterator()
        while (iterator.hasNext()) {
            val (idx, slot) = iterator.next()
            if (idx < minKeep || idx >= maxKeepExclusive) {
                iterator.remove()
                slot.pendingRecycle = true
                if (slot.state == RamSlotState.DOWNLOADING) {
                    slot.state = RamSlotState.CANCELLED
                    slot.activeCall?.let { callsToCancel.add(it) }
                    slot.activeCall = null
                    slotsToWake.add(slot)
                }
                tryRecycleSlotLocked(slot)
            }
        }
    }

    internal fun scheduleWorkers() {
        if (!isReady || paused) return
        synchronized(lock) {
            if (!isReady || paused) return
            workerJobs.removeAll { !it.isActive }
            val desired = effectiveMaxWorkers.coerceIn(1, requestedWorkers)
            while (workerJobs.size < desired) {
                val job = scope.launch {
                    runWorkerLoop()
                }
                workerJobs.add(job)
            }
        }
        workerWakeSignal.trySend(Unit)
    }

    private fun launchDirectFetchForSlot(slot: RamChunkSlot) {
        activeDirectFetches.incrementAndGet()
        scope.launch {
            try {
                downloadSlot(slot)
            } finally {
                val rem = activeDirectFetches.decrementAndGet()
                if (rem < 0) activeDirectFetches.set(0)
            }
        }
    }

    private suspend fun runWorkerLoop() {
        while (scope.isActive && isReady) {
            if (paused) {
                workerWakeSignal.receiveCatching().getOrNull() ?: break
                continue
            }
            val now = SystemClock.elapsedRealtime()
            val waitUntil = rateLimitUntilMs
            if (waitUntil > now) {
                delay((waitUntil - now).coerceAtMost(2_000L))
                continue
            }

            val nextSlot = claimNextWindowSlot()
            if (nextSlot == null) {
                // Entire RAM window ahead is full (or pool at cap); sleep at 0% CPU until playhead advances
                workerWakeSignal.receiveCatching().getOrNull() ?: break
                continue
            }

            downloadSlot(nextSlot)
        }
    }

    private fun claimNextWindowSlot(): RamChunkSlot? {
        val callsToCancel = ArrayList<Call>()
        val slotsToWake = ArrayList<RamChunkSlot>()
        val claimed: RamChunkSlot? = synchronized(lock) {
            if (!isReady || paused) return@synchronized null
            val total = totalLength
            if (total <= 0L) return@synchronized null
            val startChunk = playheadChunk.coerceAtLeast(0L)
            evictOutsideWindowLocked(startChunk, callsToCancel, slotsToWake)

            val totalChunks = (total + CHUNK_SIZE - 1L) / CHUNK_SIZE
            val endChunkExclusive = minOf(totalChunks, startChunk + windowAheadChunks)
            for (idx in startChunk until endChunkExclusive) {
                val existing = slots[idx]
                if (existing != null) {
                    if (existing.state == RamSlotState.FAILED) {
                        slots.remove(idx)
                        existing.pendingRecycle = true
                        tryRecycleSlotLocked(existing)
                    } else {
                        continue
                    }
                }
                val chunkStart = idx * CHUNK_SIZE
                val expectedLen = minOf(CHUNK_SIZE, total - chunkStart).toInt()
                if (expectedLen <= 0) return@synchronized null
                val buf = borrowBufferLocked() ?: return@synchronized null
                val fresh = RamChunkSlot(
                    chunkIndex = idx,
                    expectedLength = expectedLen,
                    generation = generation,
                    data = buf
                )
                slots[idx] = fresh
                return@synchronized fresh
            }
            null
        }
        for (call in callsToCancel) {
            runCatching { call.cancel() }
        }
        for (slot in slotsToWake) {
            slot.notifyWaiters()
        }
        return claimed
    }

    private suspend fun downloadSlot(slot: RamChunkSlot) {
        val chunkStart = slot.chunkIndex * CHUNK_SIZE
        val chunkEndInclusive = chunkStart + slot.expectedLength.toLong() - 1L
        if (chunkEndInclusive < chunkStart) {
            finishSlot(slot, RamSlotState.FAILED)
            return
        }

        var succeeded = false
        var attemptedFallbackOriginalUrl = false
        try {
            var attempt = 0
            while (attempt < 2 && !succeeded && !released && !disabled && slot.state == RamSlotState.DOWNLOADING) {
                attempt += 1
                val resumeOffsetInChunk = slot.filledBytes.coerceIn(0, slot.expectedLength)
                val reqStart = chunkStart + resumeOffsetInChunk.toLong()
                if (reqStart > chunkEndInclusive) {
                    succeeded = true
                    break
                }
                val targetUrl = if (attemptedFallbackOriginalUrl) originalStreamUrl else resolvedUri
                val request = try {
                    Request.Builder()
                        .url(targetUrl)
                        .header("User-Agent", userAgent)
                        .header("Range", "bytes=$reqStart-$chunkEndInclusive")
                        .apply {
                            for ((k, v) in extraHeaders) {
                                header(k, v)
                            }
                        }
                        .build()
                } catch (_: Throwable) {
                    break
                }

                val call = workerHttpClient.newCall(request)
                synchronized(lock) {
                    if (slot.state != RamSlotState.DOWNLOADING || released || disabled) {
                        return
                    }
                    slot.activeCall = call
                }

                var retryDelayMs = 0L
                var abortSlot = false
                activeWorkerConns.incrementAndGet()
                val prevPriority = runCatching { Process.getThreadPriority(Process.myTid()) }
                    .getOrDefault(Process.THREAD_PRIORITY_DEFAULT)
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_LESS_FAVORABLE) }
                try {
                    call.execute().use { response ->
                        val code = response.code
                        when {
                            code == 206 || (code == 200 && reqStart == 0L) -> {
                                val finalUrl = response.request.url.toString()
                                if (finalUrl.startsWith("http://", ignoreCase = true) ||
                                    finalUrl.startsWith("https://", ignoreCase = true)
                                ) {
                                    resolvedUri = finalUrl
                                }
                                val body = response.body ?: return@use
                                val stream = body.byteStream()
                                var totalRead = resumeOffsetInChunk
                                val targetBytes = slot.expectedLength
                                while (totalRead < targetBytes) {
                                    if (released || disabled || slot.state != RamSlotState.DOWNLOADING) {
                                        return@use
                                    }
                                    val toRead = minOf(WORKER_READ_BUFFER_SIZE, targetBytes - totalRead)
                                    val n = stream.read(slot.data, totalRead, toRead)
                                    if (n <= 0) break
                                    totalRead += n
                                    slot.filledBytes = totalRead
                                    slot.notifyWaiters()
                                }
                                if (totalRead >= targetBytes && slot.state == RamSlotState.DOWNLOADING) {
                                    succeeded = true
                                    synchronized(lock) {
                                        consecutiveRateLimits = 0
                                        consecutiveWorkerFailures = 0
                                    }
                                }
                            }
                            code == 200 && reqStart > 0L -> {
                                // Server ignored Range header; disable parallel Range fetching cleanly
                                disable()
                                abortSlot = true
                            }
                            code == 429 || code == 503 -> {
                                handleRateLimit()
                                retryDelayMs = 400L
                            }
                            code in listOf(401, 403, 404, 410) -> {
                                if (!attemptedFallbackOriginalUrl && targetUrl != originalStreamUrl) {
                                    attemptedFallbackOriginalUrl = true
                                    resolvedUri = originalStreamUrl
                                } else {
                                    disable()
                                    abortSlot = true
                                }
                            }
                            else -> {
                                handleWorkerFailure()
                                retryDelayMs = 250L
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    if (slot.state == RamSlotState.CANCELLED || released || disabled) {
                        abortSlot = true
                    } else if (!attemptedFallbackOriginalUrl && targetUrl != originalStreamUrl) {
                        attemptedFallbackOriginalUrl = true
                        resolvedUri = originalStreamUrl
                    } else {
                        handleWorkerFailure()
                        retryDelayMs = 200L
                    }
                } finally {
                    runCatching { Process.setThreadPriority(prevPriority) }
                    val rem = activeWorkerConns.decrementAndGet()
                    if (rem < 0) activeWorkerConns.set(0)
                    synchronized(lock) {
                        if (slot.activeCall === call) {
                            slot.activeCall = null
                        }
                    }
                }

                if (abortSlot) break
                if (!succeeded && retryDelayMs > 0L) {
                    delay(retryDelayMs)
                }
            }
        } finally {
            val finalState = when {
                succeeded && slot.state == RamSlotState.DOWNLOADING -> RamSlotState.COMPLETE
                slot.state == RamSlotState.CANCELLED -> RamSlotState.CANCELLED
                else -> RamSlotState.FAILED
            }
            finishSlot(slot, finalState)
        }
    }

    private fun finishSlot(slot: RamChunkSlot, finalState: RamSlotState) {
        synchronized(lock) {
            slot.workerActive = false
            slot.activeCall = null
            if (slot.state == RamSlotState.DOWNLOADING) {
                slot.state = finalState
            }
            if (finalState == RamSlotState.FAILED || finalState == RamSlotState.CANCELLED) {
                if (slots[slot.chunkIndex] === slot) {
                    slots.remove(slot.chunkIndex)
                }
                slot.pendingRecycle = true
                tryRecycleSlotLocked(slot)
            } else if (slot.pendingRecycle) {
                tryRecycleSlotLocked(slot)
            }
        }
        slot.notifyWaiters()
        workerWakeSignal.trySend(Unit)
    }

    private fun handleRateLimit() {
        synchronized(lock) {
            consecutiveRateLimits += 1
            val backoffMs = (1_000L shl minOf(consecutiveRateLimits - 1, 3)).coerceAtMost(8_000L)
            rateLimitUntilMs = SystemClock.elapsedRealtime() + backoffMs
            if (effectiveMaxWorkers > 1) {
                effectiveMaxWorkers = (effectiveMaxWorkers / 2).coerceAtLeast(1)
                if (consecutiveRateLimits >= 3) {
                    disabled = true
                }
            } else if (consecutiveRateLimits >= 2) {
                disabled = true
            }
        }
    }

    private fun handleWorkerFailure() {
        synchronized(lock) {
            consecutiveWorkerFailures += 1
            if (consecutiveWorkerFailures >= 3) {
                disabled = true
            }
        }
    }

    companion object {
        const val CHUNK_SIZE: Long = 2L * 1024L * 1024L
        const val CHUNK_SIZE_INT: Int = 2 * 1024 * 1024
        const val MIN_STREAM_SIZE_FOR_PARALLEL: Long = 8L * 1024L * 1024L
        const val WORKER_READ_BUFFER_SIZE: Int = 64 * 1024
        const val MAX_RETAIN_BEHIND_CHUNKS: Long = 1L
        private const val MAX_DIRECT_FETCHES: Int = 2
    }
}

/**
 * ExoPlayer [DataSource] backed by [ParallelRamSession].
 *
 * - Auxiliary requests (subtitles, manifests, local files, small probes) bypass directly to [upstreamFactory].
 * - Initial open probes the server on [upstreamFactory] for instant first-frame startup, then hands off
 *   seamlessly to in-RAM parallel Range chunks with zero disk writes.
 * - Any chunk failure or timeout transparently falls back to direct [upstreamFactory] so playback never freezes.
 */
@OptIn(UnstableApi::class)
class ParallelRamRangeDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val session: ParallelRamSession
) : DataSource {

    private val transferListeners = mutableListOf<TransferListener>()
    private var upstream: DataSource? = null
    private var upstreamCountedAsActive: Boolean = false
    private var passthroughMode: Boolean = false

    private var activeDataSpec: DataSpec? = null
    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var readingFromRam: Boolean = false
    private var lastReportedChunk: Long = -1L

    @Volatile
    private var closed: Boolean = false

    @Volatile
    private var pinnedSlot: RamChunkSlot? = null

    override fun addTransferListener(transferListener: TransferListener) {
        if (transferListener !in transferListeners) {
            transferListeners.add(transferListener)
        }
        upstream?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        closeInternal()
        activeDataSpec = dataSpec
        currentPosition = dataSpec.position.coerceAtLeast(0L)
        bytesRemaining = dataSpec.length
        readingFromRam = false
        lastReportedChunk = -1L

        val uri = dataSpec.uri
        val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
        val path = uri.path.orEmpty().lowercase(Locale.US)
        val isAuxiliary = !session.isPrimaryStreamUri(uri) ||
            (scheme != "http" && scheme != "https") ||
            path.endsWith(".srt") ||
            path.endsWith(".vtt") ||
            path.endsWith(".ass") ||
            path.endsWith(".ssa") ||
            path.endsWith(".m3u8") ||
            path.endsWith(".m3u") ||
            path.endsWith(".mpd")
        val isSmallExplicitRange = dataSpec.length != C.LENGTH_UNSET.toLong() &&
            dataSpec.length in 1L..SMALL_PROBE_MAX_BYTES

        if (isAuxiliary || isSmallExplicitRange || session.isDisabled) {
            passthroughMode = true
            return openUpstream(dataSpec, countActive = false, useResolvedUri = false)
        }

        passthroughMode = false

        if (session.isReady && session.hasPlaybackStarted) {
            val totalLen = session.currentTotalLength()
            if (currentPosition >= totalLen) {
                bytesRemaining = 0L
                return 0L
            }
            val remainingToEnd = totalLen - currentPosition
            val effectiveLen = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
                remainingToEnd
            } else {
                minOf(dataSpec.length, remainingToEnd)
            }
            bytesRemaining = effectiveLen

            // Tiny tail read (e.g. MKV Cues seek near end of file) -> direct upstream, don't churn workers
            if (remainingToEnd <= ParallelRamSession.CHUNK_SIZE) {
                return openUpstream(dataSpec, countActive = true, useResolvedUri = true)
            }

            val seekChunk = currentPosition / ParallelRamSession.CHUNK_SIZE
            val offsetInChunk = (currentPosition % ParallelRamSession.CHUNK_SIZE).toInt()

            if (session.hasReadyBytesForSeek(seekChunk, offsetInChunk)) {
                // Instant 0 ms seek from RAM when bytes are already downloaded!
                session.updatePlayhead(seekChunk, kickWorkers = true)
                lastReportedChunk = seekChunk
                readingFromRam = true
                return effectiveLen
            }

            // Uncached seek position: cancel obsolete workers immediately (< 0.1 ms), open upstream
            // directly just like 1-connection ExoPlayer, and pre-fetch subsequent chunks in parallel.
            session.prepareForSeek(seekChunk)
            lastReportedChunk = seekChunk
            session.updatePlayhead(seekChunk + 1L, kickWorkers = true)
            return openUpstream(dataSpec, countActive = true, useResolvedUri = true)
        }

        // Before playback starts (all initial probes, MKV Cues/moov reads, initial resume seek):
        // behave 100% identically to single-connection ExoPlayer with zero competing workers.
        val openedLen = openUpstream(dataSpec, countActive = true, useResolvedUri = false)
        inspectUpstreamProbe(dataSpec, openedLen)
        return openedLen
    }

    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        if (readLength == 0) return 0
        if (closed) throw InterruptedIOException("DataSource closed")
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val maxToRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            readLength
        } else {
            minOf(readLength.toLong(), bytesRemaining).toInt()
        }
        if (maxToRead <= 0) return C.RESULT_END_OF_INPUT

        if (passthroughMode || session.isDisabled) {
            if (readingFromRam) {
                switchFromRamToUpstream()
            }
            return readFromUpstream(buffer, offset, maxToRead)
        }

        if (readingFromRam) {
            return readFromRam(buffer, offset, maxToRead)
        }

        // Currently reading from upstream: hand off to RAM parallel workers only after playback has
        // started AND the target chunk already has downloaded bytes (proving Range requests succeed).
        var upstreamReadCap = maxToRead
        if (session.isReady && session.hasPlaybackStarted) {
            val currentChunk = currentPosition / ParallelRamSession.CHUNK_SIZE
            val offsetInChunk = (currentPosition % ParallelRamSession.CHUNK_SIZE).toInt()
            if (lastReportedChunk < 0L) {
                lastReportedChunk = currentChunk
                session.updatePlayhead(currentChunk + 1L, kickWorkers = true)
            } else if ((offsetInChunk == 0 || currentChunk != lastReportedChunk) &&
                session.hasReadyBytesForSeek(currentChunk, offsetInChunk)
            ) {
                // Reached a chunk with ready bytes in the parallel RAM window: hand off seamlessly!
                closeUpstreamOnly()
                readingFromRam = true
                lastReportedChunk = currentChunk
                session.updatePlayhead(currentChunk, kickWorkers = true)
                return readFromRam(buffer, offset, maxToRead)
            } else if (currentChunk != lastReportedChunk) {
                lastReportedChunk = currentChunk
                session.updatePlayhead(currentChunk + 1L, kickWorkers = true)
            }
            // Align upstream read to the next 2 MB chunk boundary so handoff is exact with zero overlap bytes.
            val nextBoundary = (currentChunk + 1L) * ParallelRamSession.CHUNK_SIZE
            val bytesToBoundary = (nextBoundary - currentPosition).coerceAtLeast(1L)
            upstreamReadCap = minOf(maxToRead.toLong(), bytesToBoundary).toInt()
        }

        return readFromUpstream(buffer, offset, upstreamReadCap)
    }

    private fun readFromRam(buffer: ByteArray, offset: Int, maxToRead: Int): Int {
        val totalLen = session.currentTotalLength()
        if (totalLen > 0L && currentPosition >= totalLen) {
            return C.RESULT_END_OF_INPUT
        }

        val chunkIdx = currentPosition / ParallelRamSession.CHUNK_SIZE
        val offsetInChunk = (currentPosition % ParallelRamSession.CHUNK_SIZE).toInt()

        if (chunkIdx != lastReportedChunk) {
            lastReportedChunk = chunkIdx
            session.updatePlayhead(chunkIdx, kickWorkers = true)
        }

        var slot = pinnedSlot
        if (slot == null || slot.chunkIndex != chunkIdx) {
            releaseCurrentPin()
            slot = session.acquireOrStartSlot(chunkIdx)
            if (slot == null) {
                switchFromRamToUpstream()
                return readFromUpstream(buffer, offset, maxToRead)
            }
            pinnedSlot = slot
        }

        var lastProgressBytes = slot.filledBytes
        var lastProgressMs = SystemClock.elapsedRealtime()

        while (true) {
            if (closed) throw InterruptedIOException("DataSource closed")
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Loader interrupted")

            val avail = slot.filledBytes
            if (avail > offsetInChunk) {
                val copyLen = minOf(maxToRead, avail - offsetInChunk)
                System.arraycopy(slot.data, offsetInChunk, buffer, offset, copyLen)
                currentPosition += copyLen
                if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                    bytesRemaining = (bytesRemaining - copyLen).coerceAtLeast(0L)
                }
                if (offsetInChunk + copyLen >= slot.expectedLength) {
                    releaseCurrentPin()
                    session.updatePlayhead(chunkIdx + 1L, kickWorkers = true)
                }
                return copyLen
            }

            val state = slot.state
            if (state == RamSlotState.COMPLETE) {
                // Reached end of this chunk
                if (offsetInChunk >= slot.filledBytes) {
                    releaseCurrentPin()
                    if (totalLen > 0L && currentPosition >= totalLen) {
                        return C.RESULT_END_OF_INPUT
                    }
                    switchFromRamToUpstream()
                    return readFromUpstream(buffer, offset, maxToRead)
                }
            } else if (state == RamSlotState.FAILED || state == RamSlotState.CANCELLED || session.isDisabled) {
                releaseCurrentPin()
                switchFromRamToUpstream()
                return readFromUpstream(buffer, offset, maxToRead)
            }

            if (avail != lastProgressBytes) {
                lastProgressBytes = avail
                lastProgressMs = SystemClock.elapsedRealtime()
            } else if (SystemClock.elapsedRealtime() - lastProgressMs >= SLOT_WAIT_TIMEOUT_MS) {
                // Worker stalled without progress: smoothly fall back to direct upstream
                releaseCurrentPin()
                switchFromRamToUpstream()
                return readFromUpstream(buffer, offset, maxToRead)
            }

            try {
                synchronized(slot.monitor) {
                    if (!closed && slot.filledBytes <= offsetInChunk && slot.state == RamSlotState.DOWNLOADING) {
                        slot.monitor.wait(SLOT_WAIT_SLICE_MS)
                    }
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Interrupted while waiting for RAM chunk")
            }
        }
    }

    private fun switchFromRamToUpstream() {
        releaseCurrentPin()
        readingFromRam = false
        val baseSpec = activeDataSpec ?: throw IOException("No active DataSpec for upstream fallback")
        val fallbackLength = if (baseSpec.length == C.LENGTH_UNSET.toLong() ||
            bytesRemaining == C.LENGTH_UNSET.toLong()
        ) {
            C.LENGTH_UNSET.toLong()
        } else {
            bytesRemaining.coerceAtLeast(0L)
        }
        val fallbackSpec = baseSpec.buildUpon()
            .setPosition(currentPosition)
            .setLength(fallbackLength)
            .build()
        openUpstream(fallbackSpec, countActive = true, useResolvedUri = true)
    }

    private fun openUpstream(
        dataSpec: DataSpec,
        countActive: Boolean,
        useResolvedUri: Boolean
    ): Long {
        closeUpstreamOnly()
        val ds = upstreamFactory.createDataSource()
        for (listener in transferListeners) {
            ds.addTransferListener(listener)
        }
        val targetSpec = if (useResolvedUri) {
            val directUrl = session.currentResolvedUri()
            if (directUrl.isNotBlank() && directUrl != dataSpec.uri.toString()) {
                dataSpec.buildUpon().setUri(Uri.parse(directUrl)).build()
            } else {
                dataSpec
            }
        } else {
            dataSpec
        }

        val len = try {
            ds.open(targetSpec)
        } catch (e: IOException) {
            if (targetSpec !== dataSpec) {
                runCatching { ds.close() }
                ds.open(dataSpec)
            } else {
                throw e
            }
        }
        upstream = ds
        if (countActive) {
            upstreamCountedAsActive = true
            session.onUpstreamActiveChanged(+1)
        }
        if (bytesRemaining == C.LENGTH_UNSET.toLong() && len != C.LENGTH_UNSET.toLong()) {
            bytesRemaining = len
        }
        return len
    }

    private fun readFromUpstream(buffer: ByteArray, offset: Int, maxToRead: Int): Int {
        val ds = upstream ?: return C.RESULT_END_OF_INPUT
        val n = ds.read(buffer, offset, maxToRead)
        if (n > 0) {
            currentPosition += n
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining = (bytesRemaining - n).coerceAtLeast(0L)
            }
        }
        return n
    }

    private fun inspectUpstreamProbe(dataSpec: DataSpec, openedLen: Long) {
        val ds = upstream ?: return
        val headers = ds.responseHeaders
        val finalUrl = ds.uri?.toString()
        val contentRangeTotal = parseContentRangeTotal(headers)
        val acceptRanges = findHeaderIgnoreCase(headers, "accept-ranges")?.lowercase(Locale.US)

        val totalLen = when {
            contentRangeTotal != null && contentRangeTotal > 0L -> contentRangeTotal
            openedLen > 0L && dataSpec.length == C.LENGTH_UNSET.toLong() -> dataSpec.position + openedLen
            else -> 0L
        }

        val rangeExplicitlyDenied = acceptRanges == "none" ||
            (dataSpec.position > 0L && contentRangeTotal == null)
        val supportsRanges = !rangeExplicitlyDenied &&
            (contentRangeTotal != null || acceptRanges?.contains("bytes") == true || totalLen >= ParallelRamSession.MIN_STREAM_SIZE_FOR_PARALLEL)

        session.onUpstreamOpened(
            finalUrl = finalUrl,
            contentLength = totalLen,
            supportsRanges = supportsRanges
        )
    }

    private fun parseContentRangeTotal(headers: Map<String, List<String>>): Long? {
        val value = findHeaderIgnoreCase(headers, "content-range") ?: return null
        val total = value.substringAfter('/', missingDelimiterValue = "").trim().toLongOrNull()
        return total?.takeIf { it > 0L }
    }

    private fun findHeaderIgnoreCase(headers: Map<String, List<String>>, name: String): String? {
        for ((k, values) in headers) {
            if (k.equals(name, ignoreCase = true)) {
                return values.firstOrNull()?.trim()
            }
        }
        return null
    }

    private fun releaseCurrentPin() {
        val slot = pinnedSlot ?: return
        pinnedSlot = null
        session.releaseSlotPin(slot)
    }

    private fun closeUpstreamOnly() {
        val ds = upstream
        upstream = null
        if (upstreamCountedAsActive) {
            upstreamCountedAsActive = false
            session.onUpstreamActiveChanged(-1)
        }
        if (ds != null) {
            runCatching { ds.close() }
        }
    }

    private fun closeInternal() {
        val slot = pinnedSlot
        releaseCurrentPin()
        slot?.notifyWaiters()
        closeUpstreamOnly()
        readingFromRam = false
    }

    override fun getUri(): Uri? {
        return upstream?.uri ?: activeDataSpec?.uri
    }

    override fun getResponseHeaders(): Map<String, List<String>> {
        return upstream?.responseHeaders ?: emptyMap()
    }

    override fun close() {
        closed = true
        closeInternal()
        activeDataSpec = null
    }

    companion object {
        private const val SMALL_PROBE_MAX_BYTES = 1L * 1024L * 1024L
        private const val SLOT_WAIT_TIMEOUT_MS = 15_000L
        private const val SLOT_WAIT_SLICE_MS = 200L
    }
}
