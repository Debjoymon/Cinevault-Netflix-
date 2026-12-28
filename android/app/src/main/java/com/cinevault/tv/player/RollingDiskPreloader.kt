package com.cinevault.tv.player

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@OptIn(UnstableApi::class)
class RollingDiskPreloadSession(
    private val cacheRootDir: File,
    val originalStreamUrl: String,
    private val userAgent: String,
    private val extraHeaders: Map<String, String>,
    private val httpClient: OkHttpClient,
    private val targetAheadBytes: Long,
    parallelConnections: Int,
    private val onContentLengthResolved: ((Long) -> Unit)? = null
) {
    private val workerCount: Int = parallelConnections.coerceIn(1, MAX_PARALLEL_CONNECTIONS)
    private val sessionDir: File = File(cacheRootDir, sessionFolderKey(originalStreamUrl))
    private val originalHost: String? = runCatching { Uri.parse(originalStreamUrl).host?.lowercase(Locale.US) }.getOrNull()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val lock = ReentrantLock()
    private val workAvailable = lock.newCondition()

    private val completeChunks = HashMap<Long, Long>()
    private val inProgressChunks = HashMap<Long, InProgressChunk>()
    private val chunkRetryNotBeforeMs = HashMap<Long, Long>()
    private val activeReaderChunks = HashMap<Long, Long>()

    @Volatile
    private var totalLength: Long = -1L

    @Volatile
    private var resolvedUrl: String = originalStreamUrl

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var playbackStarted: Boolean = false

    @Volatile
    private var disabled: Boolean = targetAheadBytes <= 0L

    @Volatile
    private var released: Boolean = false

    // Lock-free snapshot read by UI HUD once per second — never blocks Main Thread.
    @Volatile
    private var cachedAheadBytesSnapshot: Long = 0L

    private val activeWorkerCalls = AtomicInteger(0)
    private val activeUpstreamReaders = AtomicInteger(0)

    // Cached outside lock to avoid blocking statvfs syscalls inside critical sections.
    @Volatile
    private var cachedUsableSpaceBytes: Long = -1L

    @Volatile
    private var lastUsableSpaceCheckMs: Long = 0L

    private var cachedResponseHeaders: Map<String, List<String>> = emptyMap()
    private var activePlayheadByte: Long = 0L
    private var playheadAnchorConfirmed: Boolean = false
    private var directUpstreamChunkIndex: Long = -1L
    private var workersStarted: Boolean = false
    private var consecutiveFailures: Int = 0
    private var rateLimitUntilMs: Long = 0L

    val isReady: Boolean get() = initialized && !disabled && !released && totalLength > 0L
    val isDisabled: Boolean get() = disabled || released

    fun totalLengthBytes(): Long = totalLength

    fun currentResolvedUrl(): String = resolvedUrl

    fun cachedHeaders(): Map<String, List<String>> = cachedResponseHeaders

    // Lock-free O(1) reads safe for Main Thread HUD polling.
    fun aheadCachedBytes(): Long = if (isReady) cachedAheadBytesSnapshot else 0L

    fun activeConnectionsCount(): Int =
        if (isReady) (activeWorkerCalls.get() + activeUpstreamReaders.get()).coerceAtLeast(0) else 0

    internal fun onUpstreamReaderChanged(active: Boolean) {
        if (active) {
            activeUpstreamReaders.incrementAndGet()
        } else {
            activeUpstreamReaders.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
        }
    }

    fun hasCustomRequestHeaders(): Boolean = extraHeaders.isNotEmpty()

    fun matchesUrl(url: String): Boolean {
        if (url == originalStreamUrl || url == resolvedUrl) return true
        val cleanUrl = url.substringBefore('#')
        return cleanUrl == originalStreamUrl.substringBefore('#') ||
            cleanUrl == resolvedUrl.substringBefore('#')
    }

    /**
     * Called when ExoPlayer reaches STATE_READY or renders its first frame.
     * Deferring background workers until playback actually starts ensures 100% of network
     * bandwidth goes to instant stream startup, MKV Cues / MP4 moov parsing, and first frame.
     */
    fun notifyPlaybackStarted() {
        if (disabled || released || playbackStarted) return
        val startNow: Boolean
        lock.withLock {
            if (disabled || released) return
            playbackStarted = true
            startNow = initialized && !workersStarted
            if (startNow) {
                workersStarted = true
            }
            workAvailable.signalAll()
        }
        if (startNow) {
            refreshUsableSpaceAsyncIfStale()
            startWorkers()
        }
    }

    fun tryInitializeFromUpstream(
        finalUrl: String,
        responseHeaders: Map<String, List<String>>,
        dataSpec: DataSpec,
        openedLength: Long
    ): Boolean {
        if (disabled || released) return false
        if (initialized) return true

        val contentType = findHeaderValue(responseHeaders, "content-type")
            ?.lowercase(Locale.US)
            .orEmpty()
        if (contentType.contains("mpegurl") ||
            contentType.contains("m3u8") ||
            contentType.contains("dash+xml") ||
            contentType.contains("text/html") ||
            contentType.startsWith("text/") ||
            contentType.contains("xml")
        ) {
            disableSession()
            return false
        }

        val contentEncoding = findHeaderValue(responseHeaders, "content-encoding")
            ?.lowercase(Locale.US)
            .orEmpty()
        if (contentEncoding.isNotEmpty() && contentEncoding != "identity") {
            disableSession()
            return false
        }

        val parsedTotal = parseContentRangeTotal(responseHeaders)
            ?: if (openedLength > 0L && dataSpec.length == C.LENGTH_UNSET.toLong()) {
                dataSpec.position + openedLength
            } else if (dataSpec.position == 0L) {
                findHeaderValue(responseHeaders, "content-length")?.toLongOrNull() ?: 0L
            } else {
                0L
            }

        if (parsedTotal < MIN_FILE_SIZE_FOR_PRELOAD_BYTES) {
            disableSession()
            return false
        }

        val acceptRanges = findHeaderValue(responseHeaders, "accept-ranges")
            ?.lowercase(Locale.US)
            .orEmpty()
        if (acceptRanges == "none") {
            disableSession()
            return false
        }

        // Refresh usable space outside the lock before initializing.
        refreshUsableSpaceBlocking()

        val startWorkersNow: Boolean
        lock.withLock {
            if (disabled || released) return false
            if (initialized) return true

            totalLength = parsedTotal
            resolvedUrl = finalUrl.ifBlank { originalStreamUrl }
            cachedResponseHeaders = responseHeaders
            activePlayheadByte = dataSpec.position.coerceAtLeast(0L)
            directUpstreamChunkIndex = activePlayheadByte / CHUNK_SIZE
            initialized = true

            prepareSessionDirectoryLocked(parsedTotal)
            updateAheadSnapshotLocked()

            startWorkersNow = playbackStarted && !workersStarted && !disabled
            if (startWorkersNow) {
                workersStarted = true
            }
            workAvailable.signalAll()
        }

        onContentLengthResolved?.invoke(parsedTotal)

        if (startWorkersNow) {
            startWorkers()
        }
        return true
    }

    private fun prepareSessionDirectoryLocked(expectedTotalLength: Long) {
        runCatching {
            if (!cacheRootDir.exists()) cacheRootDir.mkdirs()
            cacheRootDir.listFiles()?.forEach { sibling ->
                if (sibling.isDirectory && sibling.name != sessionDir.name) {
                    runCatching { sibling.deleteRecursively() }
                }
            }
            if (!sessionDir.exists()) sessionDir.mkdirs()

            val metaFile = File(sessionDir, META_FILE_NAME)
            val savedLength = runCatching {
                if (metaFile.exists()) metaFile.readText().trim().toLongOrNull() else null
            }.getOrNull()

            if (savedLength == expectedTotalLength) {
                sessionDir.listFiles()?.forEach { file ->
                    val name = file.name
                    when {
                        name.endsWith(PART_SUFFIX) -> runCatching { file.delete() }
                        name.startsWith(CHUNK_PREFIX) && name.endsWith(BIN_SUFFIX) -> {
                            val idx = name.removePrefix(CHUNK_PREFIX)
                                .removeSuffix(BIN_SUFFIX)
                                .toLongOrNull()
                            val expectedChunkLen = if (idx != null) {
                                expectedLengthForChunk(idx, expectedTotalLength)
                            } else {
                                -1L
                            }
                            if (idx != null && expectedChunkLen > 0L && file.length() == expectedChunkLen) {
                                completeChunks[idx] = expectedChunkLen
                            } else {
                                runCatching { file.delete() }
                            }
                        }
                    }
                }
            } else {
                sessionDir.listFiles()?.forEach { file ->
                    runCatching { file.deleteRecursively() }
                }
                runCatching { metaFile.writeText(expectedTotalLength.toString()) }
            }
        }.onFailure {
            disabled = true
        }
    }

    fun isLikelyMetadataTailProbe(position: Long, requestedLength: Long): Boolean {
        val total = totalLength
        if (total < 64L * 1024L * 1024L) return false
        val nearTail = position >= total - TAIL_PROBE_WINDOW_BYTES
        if (!nearTail) return false
        val currentPlayhead = lock.withLock { activePlayheadByte }
        val playheadFarFromTail = currentPlayhead < total - (32L * 1024L * 1024L)
        val isSmallRange = requestedLength in 1L..TAIL_PROBE_WINDOW_BYTES
        return playheadFarFromTail || isSmallRange
    }

    /**
     * Readers ONLY read 100% completed, immutable `.bin` chunks — never concurrent `.part` files.
     * This eliminates open/close thrashing, partial-read stalls, and filesystem rename races.
     */
    fun getCompleteChunkFile(chunkIndex: Long, offsetInChunk: Long): Pair<File, Long>? {
        if (!isReady) return null
        val len = lock.withLock { completeChunks[chunkIndex] } ?: return null
        if (offsetInChunk >= len) return null
        val binFile = chunkBinFile(chunkIndex)
        if (!binFile.exists()) {
            lock.withLock {
                completeChunks.remove(chunkIndex)
                updateAheadSnapshotLocked()
            }
            return null
        }
        return binFile to len
    }

    fun isChunkComplete(chunkIndex: Long): Boolean {
        if (!isReady) return false
        return lock.withLock { completeChunks.containsKey(chunkIndex) }
    }

    /**
     * Requires at least [minConsecutive] completed chunks (or all remaining chunks to EOF)
     * before switching a live upstream stream onto disk, preventing rapid disk↔network ping-pong.
     */
    fun hasConsecutiveCompleteChunks(startChunk: Long, minConsecutive: Int = 2): Boolean {
        if (!isReady) return false
        val total = totalLength
        if (total <= 0L) return false
        val totalChunks = (total + CHUNK_SIZE - 1L) / CHUNK_SIZE
        val neededEnd = minOf(totalChunks - 1L, startChunk + minConsecutive.coerceAtLeast(1) - 1L)
        if (startChunk > neededEnd) return false
        return lock.withLock {
            for (c in startChunk..neededEnd) {
                if (!completeChunks.containsKey(c)) return@withLock false
            }
            true
        }
    }

    fun onReaderOpened(readerId: Long, position: Long, usingDirectUpstream: Boolean) {
        if (!isReady) return
        val chunkIdx = (position / CHUNK_SIZE).coerceAtLeast(0L)
        val (filesToDelete, callsToCancel) = lock.withLock {
            activeReaderChunks[readerId] = chunkIdx
            if (!playheadAnchorConfirmed || kotlin.math.abs(position - activePlayheadByte) > CHUNK_SIZE * 2L) {
                activePlayheadByte = position.coerceAtLeast(0L)
            }
            if (usingDirectUpstream) {
                directUpstreamChunkIndex = chunkIdx
            } else if (directUpstreamChunkIndex == chunkIdx) {
                directUpstreamChunkIndex = -1L
            }
            val evictResult = evictOutsideWindowLocked()
            updateAheadSnapshotLocked()
            workAvailable.signalAll()
            evictResult
        }
        cancelCallsQuietly(callsToCancel)
        deleteFilesQuietly(filesToDelete)
    }

    /**
     * Invoked at most once per chunk transition (every ~4 MB) — never per 8 KB read.
     */
    fun onReaderChunkChanged(
        readerId: Long,
        position: Long,
        bytesReadSinceOpen: Long,
        usingDirectUpstream: Boolean
    ) {
        if (!isReady) return
        val chunkIdx = (position / CHUNK_SIZE).coerceAtLeast(0L)
        val (filesToDelete, callsToCancel) = lock.withLock {
            activeReaderChunks[readerId] = chunkIdx
            val shouldUpdatePlayhead = bytesReadSinceOpen >= PLAYHEAD_CONFIRM_BYTES ||
                position >= activePlayheadByte ||
                !playheadAnchorConfirmed
            if (shouldUpdatePlayhead) {
                if (bytesReadSinceOpen >= PLAYHEAD_CONFIRM_BYTES) {
                    playheadAnchorConfirmed = true
                }
                activePlayheadByte = position.coerceAtLeast(0L)
            }
            if (usingDirectUpstream) {
                directUpstreamChunkIndex = chunkIdx
            } else if (directUpstreamChunkIndex != -1L) {
                directUpstreamChunkIndex = -1L
            }
            val evictResult = evictOutsideWindowLocked()
            updateAheadSnapshotLocked()
            workAvailable.signalAll()
            evictResult
        }
        cancelCallsQuietly(callsToCancel)
        deleteFilesQuietly(filesToDelete)
    }

    fun onReaderClosed(readerId: Long) {
        lock.withLock {
            activeReaderChunks.remove(readerId)
            if (activeReaderChunks.isEmpty()) {
                directUpstreamChunkIndex = -1L
            }
            workAvailable.signalAll()
        }
    }

    private fun startWorkers() {
        repeat(workerCount) {
            scope.launch {
                runWorkerLoop()
            }
        }
    }

    private suspend fun runWorkerLoop() {
        while (scope.isActive && !released && !disabled) {
            refreshUsableSpaceIfStale()
            val nextEntry = acquireNextWork()
            if (nextEntry == null) {
                lock.withLock {
                    if (!released && !disabled) {
                        runCatching { workAvailable.await(500L, TimeUnit.MILLISECONDS) }
                    }
                }
                continue
            }

            val backoffMs = downloadChunk(nextEntry)
            if (backoffMs > 0L && scope.isActive && !released && !disabled) {
                delay(backoffMs)
            }
        }
    }

    private fun refreshUsableSpaceIfStale() {
        val now = SystemClock.elapsedRealtime()
        if (cachedUsableSpaceBytes >= 0L && now - lastUsableSpaceCheckMs < USABLE_SPACE_REFRESH_MS) {
            return
        }
        refreshUsableSpaceBlocking()
    }

    private fun refreshUsableSpaceAsyncIfStale() {
        val now = SystemClock.elapsedRealtime()
        if (cachedUsableSpaceBytes >= 0L && now - lastUsableSpaceCheckMs < USABLE_SPACE_REFRESH_MS) {
            return
        }
        scope.launch {
            refreshUsableSpaceBlocking()
        }
    }

    private fun refreshUsableSpaceBlocking() {
        val usable = runCatching {
            if (!cacheRootDir.exists()) cacheRootDir.mkdirs()
            cacheRootDir.usableSpace
        }.getOrDefault(-1L)
        cachedUsableSpaceBytes = usable
        lastUsableSpaceCheckMs = SystemClock.elapsedRealtime()
    }

    private fun acquireNextWork(): InProgressChunk? {
        val filesToDelete = ArrayList<File>()
        val callsToCancel = ArrayList<Call>()
        val result = lock.withLock {
            if (released || disabled || !initialized || !playbackStarted || totalLength <= 0L) {
                return@withLock null
            }
            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs < rateLimitUntilMs && inProgressChunks.isNotEmpty()) {
                return@withLock null
            }

            val (evictedFiles, evictedCalls) = evictOutsideWindowLocked()
            filesToDelete.addAll(evictedFiles)
            callsToCancel.addAll(evictedCalls)

            val windowChunks = computeSafeWindowChunksLocked()
            if (windowChunks <= 0L) {
                return@withLock null
            }

            val totalChunks = (totalLength + CHUNK_SIZE - 1L) / CHUNK_SIZE
            val playheadChunk = (activePlayheadByte / CHUNK_SIZE).coerceIn(0L, totalChunks - 1L)
            val startChunk = if (directUpstreamChunkIndex == playheadChunk) {
                playheadChunk + 1L
            } else {
                playheadChunk
            }
            val endChunk = minOf(totalChunks - 1L, playheadChunk + windowChunks - 1L)

            if (startChunk > endChunk) {
                return@withLock null
            }

            for (c in startChunk..endChunk) {
                if (completeChunks.containsKey(c) || inProgressChunks.containsKey(c)) continue
                val notBefore = chunkRetryNotBeforeMs[c] ?: 0L
                if (nowMs < notBefore) continue

                val expectedLen = expectedLengthForChunk(c, totalLength)
                if (expectedLen <= 0L) continue
                val entry = InProgressChunk(
                    chunkIndex = c,
                    file = chunkPartFile(c),
                    expectedLength = expectedLen
                )
                inProgressChunks[c] = entry
                return@withLock entry
            }
            null
        }
        cancelCallsQuietly(callsToCancel)
        deleteFilesQuietly(filesToDelete)
        return result
    }

    private fun downloadChunk(entry: InProgressChunk): Long {
        val startByte = entry.chunkIndex * CHUNK_SIZE
        val endByte = startByte + entry.expectedLength - 1L
        val rangeHeader = "bytes=$startByte-$endByte"
        var targetUrl = resolvedUrl
        var retriedOriginal = false

        while (!released && !disabled && !entry.cancelled) {
            val targetHost = runCatching { Uri.parse(targetUrl).host?.lowercase(Locale.US) }.getOrNull()
            val isCrossOriginRedirect = originalHost != null && targetHost != null && originalHost != targetHost

            val reqBuilder = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", userAgent)
                .header("Range", rangeHeader)
                .header("Accept-Encoding", "identity")
            for ((k, v) in extraHeaders) {
                val lower = k.lowercase(Locale.US)
                if (isCrossOriginRedirect && (lower == "authorization" || lower == "cookie")) {
                    continue
                }
                reqBuilder.header(k, v)
            }

            val call = httpClient.newCall(reqBuilder.build())
            entry.call = call
            if (released || disabled || entry.cancelled) {
                call.cancel()
                failEntry(entry, retryDelayMs = 0L)
                return 0L
            }

            try {
                activeWorkerCalls.incrementAndGet()
                var retryWithOriginalNow = false
                call.execute().use { res ->
                    val code = res.code
                    if (code == 200) {
                        failEntry(entry, retryDelayMs = 0L)
                        disableSession()
                        return 0L
                    }
                    if (code == 429 || code == 503) {
                        val cooldown = lock.withLock {
                            rateLimitUntilMs = SystemClock.elapsedRealtime() + RATE_LIMIT_COOLDOWN_MS
                            consecutiveFailures += 1
                            minOf(consecutiveFailures * 1_500L, 6_000L)
                        }
                        failEntry(entry, retryDelayMs = cooldown)
                        return cooldown
                    }
                    if (code == 401 || code == 403 || code == 404 || code == 410 || code == 416) {
                        if (!retriedOriginal && targetUrl != originalStreamUrl) {
                            retriedOriginal = true
                            targetUrl = originalStreamUrl
                            retryWithOriginalNow = true
                            return@use
                        }
                        failEntry(entry, retryDelayMs = 0L)
                        disableSession()
                        return 0L
                    }
                    if (code != 206) {
                        val backoff = recordFailureBackoff()
                        failEntry(entry, retryDelayMs = backoff)
                        return backoff
                    }

                    val contentRange = res.header("Content-Range")?.trim().orEmpty()
                    if (contentRange.isNotEmpty() && !contentRange.startsWith("bytes $startByte-", ignoreCase = true)) {
                        failEntry(entry, retryDelayMs = 0L)
                        disableSession()
                        return 0L
                    }

                    val finalReqUrl = res.request.url.toString()
                    if (finalReqUrl.isNotBlank()) {
                        resolvedUrl = finalReqUrl
                    }

                    val body = res.body ?: run {
                        val backoff = recordFailureBackoff()
                        failEntry(entry, retryDelayMs = backoff)
                        return backoff
                    }

                    val partFile = entry.file
                    if (!sessionDir.exists()) sessionDir.mkdirs()
                    if (partFile.exists()) runCatching { partFile.delete() }

                    var written = 0L
                    val buf = ByteArray(IO_BUFFER_BYTES)

                    FileOutputStream(partFile).use { fos ->
                        body.byteStream().use { input ->
                            while (written < entry.expectedLength && !released && !disabled && !entry.cancelled) {
                                val remaining = (entry.expectedLength - written).toInt().coerceAtMost(buf.size)
                                val read = input.read(buf, 0, remaining)
                                if (read < 0) break
                                if (read == 0) continue
                                fos.write(buf, 0, read)
                                written += read
                                entry.bytesWritten = written
                            }
                        }
                    }

                    if (written == entry.expectedLength && !released && !disabled && !entry.cancelled) {
                        val binFile = chunkBinFile(entry.chunkIndex)
                        if (binFile.exists()) runCatching { binFile.delete() }
                        val renamed = partFile.renameTo(binFile)
                        if (renamed) {
                            lock.withLock {
                                consecutiveFailures = 0
                                inProgressChunks.remove(entry.chunkIndex)
                                chunkRetryNotBeforeMs.remove(entry.chunkIndex)
                                completeChunks[entry.chunkIndex] = entry.expectedLength
                                updateAheadSnapshotLocked()
                                workAvailable.signalAll()
                            }
                            return 0L
                        }
                    }

                    failEntry(entry, retryDelayMs = if (entry.cancelled) 0L else 1_500L)
                    return if (entry.cancelled) 0L else 500L
                }
                if (retryWithOriginalNow) continue
                return 0L
            } catch (io: IOException) {
                val msg = io.message.orEmpty().lowercase(Locale.US)
                val isDiskFull = msg.contains("enospc") || msg.contains("no space")
                if (isDiskFull) {
                    refreshUsableSpaceBlocking()
                }
                val backoff = if (entry.cancelled || released) {
                    0L
                } else if (isDiskFull) {
                    5_000L
                } else {
                    recordFailureBackoff()
                }
                failEntry(entry, retryDelayMs = backoff)
                return backoff
            } catch (_: Throwable) {
                val backoff = if (entry.cancelled || released) 0L else recordFailureBackoff()
                failEntry(entry, retryDelayMs = backoff)
                return backoff
            } finally {
                activeWorkerCalls.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
                entry.call = null
            }
        }

        failEntry(entry, retryDelayMs = 0L)
        return 0L
    }

    private fun recordFailureBackoff(): Long {
        return lock.withLock {
            consecutiveFailures += 1
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                disabled = true
                cachedAheadBytesSnapshot = 0L
                workAvailable.signalAll()
                return@withLock 0L
            }
            minOf(consecutiveFailures * 1_000L, 4_000L)
        }
    }

    private fun failEntry(entry: InProgressChunk, retryDelayMs: Long) {
        lock.withLock {
            inProgressChunks.remove(entry.chunkIndex)
            if (retryDelayMs > 0L) {
                chunkRetryNotBeforeMs[entry.chunkIndex] = SystemClock.elapsedRealtime() + retryDelayMs
            }
            updateAheadSnapshotLocked()
            workAvailable.signalAll()
        }
        runCatching { entry.file.delete() }
    }

    private fun computeSafeWindowChunksLocked(): Long {
        if (targetAheadBytes <= 0L) return 0L
        val currentUsage = completeChunks.values.sum() + inProgressChunks.values.sumOf { it.bytesWritten }
        val usable = cachedUsableSpaceBytes
        val effectiveBudget = if (usable > 0L) {
            val availableAboveReserve = (usable + currentUsage - PlaybackCacheSettingsStore.MIN_FREE_STORAGE_RESERVE_BYTES)
                .coerceAtLeast(0L)
            minOf(targetAheadBytes, availableAboveReserve)
        } else if (usable == 0L) {
            0L
        } else {
            minOf(targetAheadBytes, 256L * 1024L * 1024L)
        }
        if (effectiveBudget < CHUNK_SIZE) return 0L
        return (effectiveBudget / CHUNK_SIZE).coerceAtLeast(1L)
    }

    private fun updateAheadSnapshotLocked() {
        val total = totalLength
        if (!initialized || disabled || released || total <= 0L) {
            cachedAheadBytesSnapshot = 0L
            return
        }
        val playhead = activePlayheadByte.coerceIn(0L, total)
        val playheadChunk = playhead / CHUNK_SIZE
        val playheadOffset = playhead % CHUNK_SIZE
        val maxAheadChunk = playheadChunk + ((targetAheadBytes + CHUNK_SIZE - 1L) / CHUNK_SIZE) + 2L

        var ahead = 0L
        for ((idx, len) in completeChunks) {
            if (idx < playheadChunk || idx > maxAheadChunk) continue
            ahead += if (idx == playheadChunk) {
                (len - playheadOffset).coerceAtLeast(0L)
            } else {
                len
            }
        }
        cachedAheadBytesSnapshot = ahead.coerceAtLeast(0L)
    }

    private fun evictOutsideWindowLocked(): Pair<List<File>, List<Call>> {
        val total = totalLength
        if (total <= 0L) return emptyList<File>() to emptyList()

        val playheadChunk = (activePlayheadByte / CHUNK_SIZE).coerceAtLeast(0L)
        val minReaderChunk = activeReaderChunks.values.minOrNull()?.coerceAtMost(playheadChunk) ?: playheadChunk
        val keepStartChunk = (minReaderChunk - BEHIND_KEEP_CHUNKS).coerceAtLeast(0L)
        val windowChunks = computeSafeWindowChunksLocked().coerceAtLeast(2L)
        val keepEndChunk = playheadChunk + windowChunks + 2L

        val filesToDelete = ArrayList<File>()
        val callsToCancel = ArrayList<Call>()

        val cancelEntries = inProgressChunks.entries.filter { (idx, _) ->
            idx < keepStartChunk || idx > keepEndChunk
        }
        for ((idx, entry) in cancelEntries) {
            entry.cancelled = true
            entry.call?.let { callsToCancel.add(it) }
            inProgressChunks.remove(idx)
            filesToDelete.add(entry.file)
        }

        val obsoleteComplete = completeChunks.keys.filter { idx ->
            idx < keepStartChunk || idx > keepEndChunk
        }
        for (idx in obsoleteComplete) {
            completeChunks.remove(idx)
            filesToDelete.add(chunkBinFile(idx))
        }

        val maxTotalBytes = targetAheadBytes + (BEHIND_KEEP_CHUNKS * CHUNK_SIZE)
        var currentBytes = completeChunks.values.sum()
        if (currentBytes > maxTotalBytes) {
            val behindCandidates = completeChunks.keys
                .filter { it < minReaderChunk }
                .sorted()
            for (idx in behindCandidates) {
                if (currentBytes <= maxTotalBytes) break
                val removed = completeChunks.remove(idx) ?: continue
                currentBytes -= removed
                filesToDelete.add(chunkBinFile(idx))
            }
        }
        if (currentBytes > maxTotalBytes) {
            val farAheadCandidates = completeChunks.keys
                .filter { it > playheadChunk + 2L }
                .sortedDescending()
            for (idx in farAheadCandidates) {
                if (currentBytes <= maxTotalBytes) break
                val removed = completeChunks.remove(idx) ?: continue
                currentBytes -= removed
                filesToDelete.add(chunkBinFile(idx))
            }
        }

        return filesToDelete to callsToCancel
    }

    private fun disableSession() {
        val activeCalls = ArrayList<Call>()
        lock.withLock {
            if (disabled) return
            disabled = true
            cachedAheadBytesSnapshot = 0L
            for (entry in inProgressChunks.values) {
                entry.cancelled = true
                entry.call?.let { activeCalls.add(it) }
            }
            workAvailable.signalAll()
        }
        activeCalls.forEach { runCatching { it.cancel() } }
    }

    fun release(deleteDiskFiles: Boolean) {
        val activeCalls = ArrayList<Call>()
        lock.withLock {
            if (released) return
            released = true
            disabled = true
            cachedAheadBytesSnapshot = 0L
            for (entry in inProgressChunks.values) {
                entry.cancelled = true
                entry.call?.let { activeCalls.add(it) }
            }
            inProgressChunks.clear()
            activeReaderChunks.clear()
            workAvailable.signalAll()
        }
        activeCalls.forEach { runCatching { it.cancel() } }
        scope.cancel()
        if (deleteDiskFiles) {
            val dir = sessionDir
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { dir.deleteRecursively() }
            }
        } else {
            val dir = sessionDir
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    dir.listFiles()?.forEach { f ->
                        if (f.name.endsWith(PART_SUFFIX)) f.delete()
                    }
                }
            }
        }
    }

    private fun chunkBinFile(chunkIndex: Long): File =
        File(sessionDir, "$CHUNK_PREFIX$chunkIndex$BIN_SUFFIX")

    private fun chunkPartFile(chunkIndex: Long): File =
        File(sessionDir, "$CHUNK_PREFIX$chunkIndex$PART_SUFFIX")

    private fun expectedLengthForChunk(chunkIndex: Long, total: Long): Long {
        val start = chunkIndex * CHUNK_SIZE
        if (start >= total) return 0L
        return minOf(CHUNK_SIZE, total - start)
    }

    private fun deleteFilesQuietly(files: List<File>) {
        if (files.isEmpty()) return
        for (file in files) {
            runCatching { file.delete() }
        }
    }

    private fun cancelCallsQuietly(calls: List<Call>) {
        if (calls.isEmpty()) return
        for (call in calls) {
            runCatching { call.cancel() }
        }
    }

    internal class InProgressChunk(
        val chunkIndex: Long,
        val file: File,
        val expectedLength: Long
    ) {
        @Volatile var bytesWritten: Long = 0L
        @Volatile var cancelled: Boolean = false
        @Volatile var call: Call? = null
    }

    companion object {
        const val CHUNK_SIZE: Long = 4L * 1024L * 1024L
        private const val BEHIND_KEEP_CHUNKS: Long = 3L
        private const val MAX_PARALLEL_CONNECTIONS: Int = 4
        private const val MIN_FILE_SIZE_FOR_PRELOAD_BYTES: Long = 16L * 1024L * 1024L
        private const val TAIL_PROBE_WINDOW_BYTES: Long = 8L * 1024L * 1024L
        private const val PLAYHEAD_CONFIRM_BYTES: Long = 512L * 1024L
        private const val IO_BUFFER_BYTES: Int = 64 * 1024
        private const val USABLE_SPACE_REFRESH_MS: Long = 3_000L
        private const val RATE_LIMIT_COOLDOWN_MS: Long = 30_000L
        private const val MAX_CONSECUTIVE_FAILURES: Int = 8
        private const val META_FILE_NAME = "meta.txt"
        private const val CHUNK_PREFIX = "chunk_"
        private const val BIN_SUFFIX = ".bin"
        private const val PART_SUFFIX = ".part"

        private fun sessionFolderKey(url: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(24)
            for (i in 0 until 12) {
                sb.append(String.format(Locale.US, "%02x", digest[i]))
            }
            return sb.toString()
        }

        private fun findHeaderValue(headers: Map<String, List<String>>, name: String): String? {
            for ((k, values) in headers) {
                if (k.equals(name, ignoreCase = true)) {
                    return values.firstOrNull { it.isNotBlank() }?.trim()
                }
            }
            return null
        }

        private fun parseContentRangeTotal(headers: Map<String, List<String>>): Long? {
            for ((k, values) in headers) {
                if (!k.equals("content-range", ignoreCase = true)) continue
                for (value in values) {
                    val total = value.substringAfter('/', missingDelimiterValue = "")
                        .trim()
                        .toLongOrNull()
                    if (total != null && total > 0L) return total
                }
            }
            return null
        }
    }
}

@OptIn(UnstableApi::class)
class RollingDiskPreloadDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val session: RollingDiskPreloadSession
) : BaseDataSource(/* isNetwork = */ true) {

    private val readerId: Long = nextReaderId.incrementAndGet()

    private var currentDataSpec: DataSpec? = null
    private var originalSpecLength: Long = C.LENGTH_UNSET.toLong()
    private var resolvedUri: Uri? = null
    private var lastResponseHeaders: Map<String, List<String>> = emptyMap()
    private var opened: Boolean = false

    @Volatile
    private var closed: Boolean = false

    private var isTargetStream: Boolean = false
    private var isTailProbe: Boolean = false
    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var bytesReadSinceOpen: Long = 0L
    private var lastReportedChunkIndex: Long = -1L
    private var lastHandoffCheckedChunk: Long = -1L

    private var upstreamDelegate: DataSource? = null
    private var upstreamCounted: Boolean = false
    private var openChunkIndex: Long = -1L
    private var openChunkRaf: RandomAccessFile? = null
    private var openChunkLength: Long = 0L

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        currentDataSpec = dataSpec
        originalSpecLength = dataSpec.length
        bytesReadSinceOpen = 0L
        lastReportedChunkIndex = -1L
        lastHandoffCheckedChunk = -1L
        isTailProbe = false
        transferInitializing(dataSpec)

        if (!isEligibleMediaRequest(dataSpec)) {
            val delegate = upstreamFactory.createDataSource()
            val len = delegate.open(dataSpec)
            upstreamDelegate = delegate
            isTargetStream = false
            resolvedUri = delegate.uri ?: dataSpec.uri
            lastResponseHeaders = delegate.responseHeaders
            opened = true
            transferStarted(dataSpec)
            return len
        }

        isTargetStream = true
        currentPosition = dataSpec.position.coerceAtLeast(0L)

        // First open before metadata is known: zero-latency upstream open + initialize metadata.
        if (!session.isReady) {
            val delegate = upstreamFactory.createDataSource()
            val len = delegate.open(dataSpec)
            attachUpstreamDelegate(delegate)
            val effectiveUri = delegate.uri ?: dataSpec.uri
            resolvedUri = effectiveUri
            lastResponseHeaders = delegate.responseHeaders
            bytesRemaining = len
            session.tryInitializeFromUpstream(
                finalUrl = effectiveUri.toString(),
                responseHeaders = lastResponseHeaders,
                dataSpec = dataSpec,
                openedLength = len
            )
            if (session.isReady) {
                lastReportedChunkIndex = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
                session.onReaderOpened(readerId, currentPosition, usingDirectUpstream = true)
            }
            opened = true
            transferStarted(dataSpec)
            return len
        }

        val totalLength = session.totalLengthBytes()
        if (currentPosition > totalLength) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        if (currentPosition == totalLength) {
            bytesRemaining = 0L
            resolvedUri = Uri.parse(session.currentResolvedUrl())
            lastResponseHeaders = session.cachedHeaders()
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        val maxRemaining = totalLength - currentPosition
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, maxRemaining)
        } else {
            maxRemaining
        }
        resolvedUri = Uri.parse(session.currentResolvedUrl())
        lastResponseHeaders = session.cachedHeaders()

        // MKV Cues / MP4 moov tail probe: serve directly via upstream without disturbing preload window.
        if (session.isLikelyMetadataTailProbe(currentPosition, dataSpec.length)) {
            isTailProbe = true
            val delegate = upstreamFactory.createDataSource()
            val len = delegate.open(dataSpec)
            upstreamDelegate = delegate
            resolvedUri = delegate.uri ?: resolvedUri
            lastResponseHeaders = delegate.responseHeaders.ifEmpty { lastResponseHeaders }
            bytesRemaining = len
            opened = true
            transferStarted(dataSpec)
            return len
        }

        val startChunk = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
        val startOffsetInChunk = currentPosition % RollingDiskPreloadSession.CHUNK_SIZE
        lastReportedChunkIndex = startChunk

        if (session.getCompleteChunkFile(startChunk, startOffsetInChunk) != null) {
            // Instant completed-chunk disk hit!
            session.onReaderOpened(readerId, currentPosition, usingDirectUpstream = false)
        } else {
            // Zero-latency seek: stream immediately from upstream while workers prefetch chunk+1..N.
            val delegate = upstreamFactory.createDataSource()
            val len = delegate.open(dataSpec)
            attachUpstreamDelegate(delegate)
            resolvedUri = delegate.uri ?: resolvedUri
            lastResponseHeaders = delegate.responseHeaders.ifEmpty { lastResponseHeaders }
            if (len != C.LENGTH_UNSET.toLong()) {
                bytesRemaining = len
            }
            session.onReaderOpened(readerId, currentPosition, usingDirectUpstream = true)
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (closed) return C.RESULT_END_OF_INPUT

        if (!isTargetStream) {
            val n = upstreamDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
            if (n > 0) bytesTransferred(n)
            return n
        }

        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        // Seamless handoff from upstream to disk ONLY when crossing into at least 2 consecutive
        // 100% COMPLETE `.bin` chunks on disk (or remaining chunks to EOF) — eliminates ping-pong.
        if (upstreamDelegate != null && !isTailProbe && session.isReady) {
            val chunkIdx = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
            if (chunkIdx != lastHandoffCheckedChunk) {
                lastHandoffCheckedChunk = chunkIdx
                if (session.hasConsecutiveCompleteChunks(chunkIdx, minConsecutive = 2)) {
                    closeUpstreamDelegate()
                    if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                        bytesRemaining = (session.totalLengthBytes() - currentPosition).coerceAtLeast(0L)
                    }
                }
            }
        }

        val activeUpstream = upstreamDelegate
        if (activeUpstream != null) {
            val n = activeUpstream.read(buffer, offset, toRead)
            if (n > 0) {
                currentPosition += n
                if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                    bytesRemaining -= n
                }
                bytesReadSinceOpen += n
                if (!isTailProbe && session.isReady) {
                    val newChunk = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
                    if (newChunk != lastReportedChunkIndex) {
                        lastReportedChunkIndex = newChunk
                        session.onReaderChunkChanged(
                            readerId = readerId,
                            position = currentPosition,
                            bytesReadSinceOpen = bytesReadSinceOpen,
                            usingDirectUpstream = true
                        )
                    }
                }
                bytesTransferred(n)
            }
            return n
        }

        // Disk preload read path (completed immutable `.bin` chunks only).
        val readBytes = readFromCompletedChunkOrFallback(buffer, offset, toRead)
        if (readBytes > 0) {
            currentPosition += readBytes
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining -= readBytes
            }
            bytesReadSinceOpen += readBytes
            bytesTransferred(readBytes)
        }
        return readBytes
    }

    private fun readFromCompletedChunkOrFallback(buffer: ByteArray, offset: Int, maxToRead: Int): Int {
        val chunkIdx = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
        val offsetInChunk = currentPosition % RollingDiskPreloadSession.CHUNK_SIZE

        if (chunkIdx != lastReportedChunkIndex) {
            lastReportedChunkIndex = chunkIdx
            session.onReaderChunkChanged(
                readerId = readerId,
                position = currentPosition,
                bytesReadSinceOpen = bytesReadSinceOpen,
                usingDirectUpstream = false
            )
        }

        if (openChunkIndex != chunkIdx) {
            closeOpenChunkFile()
        }

        // Fast path: reuse already-opened completed chunk RandomAccessFile (zero syscalls/locks).
        val cachedRaf = openChunkRaf
        if (cachedRaf != null && openChunkIndex == chunkIdx) {
            val available = (openChunkLength - offsetInChunk).coerceAtLeast(0L)
            if (available > 0L) {
                val want = minOf(maxToRead.toLong(), available).toInt()
                val n = runCatching {
                    cachedRaf.seek(offsetInChunk)
                    cachedRaf.read(buffer, offset, want)
                }.getOrDefault(-1)
                if (n > 0) return n
            }
            closeOpenChunkFile()
        }

        // Open completed `.bin` chunk if ready on disk.
        val completeChunk = session.getCompleteChunkFile(chunkIdx, offsetInChunk)
        if (completeChunk != null) {
            val (binFile, chunkLen) = completeChunk
            val available = (chunkLen - offsetInChunk).coerceAtLeast(0L)
            if (available > 0L) {
                val n = runCatching {
                    val raf = RandomAccessFile(binFile, "r")
                    openChunkRaf = raf
                    openChunkIndex = chunkIdx
                    openChunkLength = chunkLen
                    raf.seek(offsetInChunk)
                    raf.read(buffer, offset, minOf(maxToRead.toLong(), available).toInt())
                }.getOrDefault(-1)
                if (n > 0) return n
            }
            closeOpenChunkFile()
        }

        if (closed) return C.RESULT_END_OF_INPUT

        // Next chunk isn't completed on disk yet: open upstream stream at exact currentPosition.
        // Prefer the direct CDN resolvedUri when no custom proxy headers are needed (avoids extra
        // StremThru/Torrentio redirect hops), falling back to original URI on error.
        val preferredUri = if (!session.hasCustomRequestHeaders()) {
            resolvedUri ?: currentDataSpec?.uri
        } else {
            currentDataSpec?.uri ?: resolvedUri
        } ?: return C.RESULT_END_OF_INPUT
        val fallbackLength = if (originalSpecLength == C.LENGTH_UNSET.toLong()) {
            C.LENGTH_UNSET.toLong()
        } else {
            bytesRemaining
        }
        val delegate = upstreamFactory.createDataSource()
        val primarySpec = DataSpec.Builder()
            .setUri(preferredUri)
            .setPosition(currentPosition)
            .setLength(fallbackLength)
            .build()
        try {
            delegate.open(primarySpec)
        } catch (primaryErr: IOException) {
            val origUri = currentDataSpec?.uri
            if (origUri != null && origUri != preferredUri) {
                runCatching { delegate.close() }
                val retrySpec = DataSpec.Builder()
                    .setUri(origUri)
                    .setPosition(currentPosition)
                    .setLength(fallbackLength)
                    .build()
                delegate.open(retrySpec)
            } else {
                throw primaryErr
            }
        }
        attachUpstreamDelegate(delegate)
        lastHandoffCheckedChunk = chunkIdx
        lastReportedChunkIndex = chunkIdx
        session.onReaderChunkChanged(
            readerId = readerId,
            position = currentPosition,
            bytesReadSinceOpen = bytesReadSinceOpen,
            usingDirectUpstream = true
        )
        return delegate.read(buffer, offset, maxToRead)
    }

    override fun getUri(): Uri? = resolvedUri ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = lastResponseHeaders

    override fun close() {
        closed = true
        session.onReaderClosed(readerId)
        closeOpenChunkFile()
        closeUpstreamDelegate()
        if (opened) {
            opened = false
            transferEnded()
        }
        currentDataSpec = null
    }

    private fun closeOpenChunkFile() {
        runCatching { openChunkRaf?.close() }
        openChunkRaf = null
        openChunkIndex = -1L
        openChunkLength = 0L
    }

    private fun attachUpstreamDelegate(delegate: DataSource) {
        upstreamDelegate = delegate
        if (!upstreamCounted) {
            upstreamCounted = true
            session.onUpstreamReaderChanged(active = true)
        }
    }

    private fun closeUpstreamDelegate() {
        runCatching { upstreamDelegate?.close() }
        upstreamDelegate = null
        if (upstreamCounted) {
            upstreamCounted = false
            session.onUpstreamReaderChanged(active = false)
        }
    }

    private fun isEligibleMediaRequest(dataSpec: DataSpec): Boolean {
        if (session.isDisabled) return false
        val uri = dataSpec.uri
        val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return false
        val path = uri.path.orEmpty().lowercase(Locale.US)
        if (path.endsWith(".srt") ||
            path.endsWith(".vtt") ||
            path.endsWith(".ass") ||
            path.endsWith(".ssa") ||
            path.endsWith(".m3u8") ||
            path.endsWith(".m3u") ||
            path.endsWith(".mpd")
        ) {
            return false
        }
        return session.matchesUrl(uri.toString())
    }

    companion object {
        private val nextReaderId = AtomicLong(1L)
    }
}
