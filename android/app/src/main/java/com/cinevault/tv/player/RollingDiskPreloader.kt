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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val lock = ReentrantLock()
    private val workAvailable = lock.newCondition()
    private val dataAvailable = lock.newCondition()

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
    private var disabled: Boolean = targetAheadBytes <= 0L

    @Volatile
    private var released: Boolean = false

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

    fun matchesUrl(url: String): Boolean {
        if (url == originalStreamUrl || url == resolvedUrl) return true
        val cleanUrl = url.substringBefore('#')
        return cleanUrl == originalStreamUrl.substringBefore('#') ||
            cleanUrl == resolvedUrl.substringBefore('#')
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

            startWorkersNow = !workersStarted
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
            // Clean up any other old session directories when starting a fresh playback session
            // so total disk cache never silently accumulates across multiple movies.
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
                // Re-hydrate valid completed chunks if user kept cache across exit.
                sessionDir.listFiles()?.forEach { file ->
                    val name = file.name
                    when {
                        name.endsWith(PART_SUFFIX) -> runCatching { file.delete() }
                        name.startsWith(CHUNK_PREFIX) && name.endsWith(BIN_SUFFIX) -> {
                            val idx = name.removePrefix(CHUNK_PREFIX)
                                .removeSuffix(BIN_SUFFIX)
                                .toLongOrNull()
                            val expectedChunkLen = if (idx != null) expectedLengthForChunk(idx, expectedTotalLength) else -1L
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

    fun hasReadableBytes(chunkIndex: Long, offsetInChunk: Long): Boolean {
        if (!isReady) return false
        return lock.withLock {
            val completeLen = completeChunks[chunkIndex]
            if (completeLen != null && offsetInChunk < completeLen) {
                return@withLock true
            }
            val inProg = inProgressChunks[chunkIndex]
            inProg != null && !inProg.failed && !inProg.cancelled && inProg.bytesWritten > offsetInChunk
        }
    }

    fun onReaderOpened(readerId: Long, position: Long, usingDirectUpstream: Boolean) {
        if (!isReady) return
        val chunkIdx = (position / CHUNK_SIZE).coerceAtLeast(0L)
        val (filesToDelete, callsToCancel) = lock.withLock {
            activeReaderChunks[readerId] = chunkIdx
            // On seek or open away from previous playhead, immediately orient workers unless
            // we are already anchored and this is a tiny probe.
            if (!playheadAnchorConfirmed || kotlin.math.abs(position - activePlayheadByte) > CHUNK_SIZE * 2L) {
                activePlayheadByte = position.coerceAtLeast(0L)
            }
            if (usingDirectUpstream) {
                directUpstreamChunkIndex = chunkIdx
            } else if (directUpstreamChunkIndex == chunkIdx) {
                directUpstreamChunkIndex = -1L
            }
            val evictResult = evictOutsideWindowLocked()
            workAvailable.signalAll()
            evictResult
        }
        cancelCallsQuietly(callsToCancel)
        deleteFilesQuietly(filesToDelete)
    }

    fun onReaderProgress(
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
            dataAvailable.signalAll()
            workAvailable.signalAll()
        }
    }

    fun wakeReaders() {
        lock.withLock {
            dataAvailable.signalAll()
        }
    }

    internal sealed class ChunkReadHandle {
        data class Complete(val file: File, val length: Long) : ChunkReadHandle()
        data class InProgress(val entry: InProgressChunk) : ChunkReadHandle()
        data object FallbackToUpstream : ChunkReadHandle()
    }

    internal fun acquireChunkForRead(
        chunkIndex: Long,
        offsetInChunk: Long,
        isCancelled: () -> Boolean
    ): ChunkReadHandle {
        if (!isReady || isCancelled()) return ChunkReadHandle.FallbackToUpstream
        lock.withLock {
            val completeLen = completeChunks[chunkIndex]
            if (completeLen != null && offsetInChunk < completeLen) {
                val binFile = chunkBinFile(chunkIndex)
                if (binFile.exists()) {
                    return ChunkReadHandle.Complete(binFile, completeLen)
                } else {
                    completeChunks.remove(chunkIndex)
                }
            }
            val inProg = inProgressChunks[chunkIndex]
            if (inProg != null && !inProg.failed && !inProg.cancelled) {
                return ChunkReadHandle.InProgress(inProg)
            }
            // Kick workers to prioritize this chunk if it is at the playhead,
            // while returning FallbackToUpstream if not immediately started so playback never stalls.
            if (directUpstreamChunkIndex == chunkIndex) {
                directUpstreamChunkIndex = -1L
            }
            workAvailable.signalAll()
            return ChunkReadHandle.FallbackToUpstream
        }
    }

    internal fun awaitInProgressBytes(
        entry: InProgressChunk,
        offsetInChunk: Long,
        isCancelled: () -> Boolean
    ): Long {
        val deadlineMs = SystemClock.elapsedRealtime() + IN_PROGRESS_WAIT_TIMEOUT_MS
        lock.withLock {
            while (!released && !disabled && !isCancelled()) {
                val completeLen = completeChunks[entry.chunkIndex]
                if (completeLen != null && completeLen > offsetInChunk) {
                    return completeLen
                }
                val written = entry.bytesWritten
                if (written > offsetInChunk) {
                    return written
                }
                if (entry.failed || entry.cancelled || entry.finished) {
                    return -1L
                }
                val remainingMs = deadlineMs - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    return -1L
                }
                runCatching {
                    dataAvailable.await(minOf(remainingMs, 150L), TimeUnit.MILLISECONDS)
                }
            }
            return -1L
        }
    }

    fun aheadCachedBytes(): Long {
        if (!isReady) return 0L
        return lock.withLock {
            val total = totalLength
            if (total <= 0L) return@withLock 0L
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
            for ((idx, entry) in inProgressChunks) {
                if (idx < playheadChunk || idx > maxAheadChunk) continue
                if (entry.failed || entry.cancelled) continue
                val written = entry.bytesWritten
                ahead += if (idx == playheadChunk) {
                    (written - playheadOffset).coerceAtLeast(0L)
                } else {
                    written
                }
            }
            ahead.coerceAtLeast(0L)
        }
    }

    fun currentDiskUsageBytes(): Long {
        return lock.withLock {
            var sum = 0L
            for (len in completeChunks.values) sum += len
            for (entry in inProgressChunks.values) sum += entry.bytesWritten
            sum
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
            val nextEntry = acquireNextWork()
            if (nextEntry == null) {
                lock.withLock {
                    if (!released && !disabled) {
                        runCatching { workAvailable.await(450L, TimeUnit.MILLISECONDS) }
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

    private fun acquireNextWork(): InProgressChunk? {
        val filesToDelete = ArrayList<File>()
        val callsToCancel = ArrayList<Call>()
        val result = lock.withLock {
            if (released || disabled || !initialized || totalLength <= 0L) {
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
            val reqBuilder = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", userAgent)
                .header("Range", rangeHeader)
                .header("Accept-Encoding", "identity")
            for ((k, v) in extraHeaders) {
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
                var retryWithOriginalNow = false
                call.execute().use { res ->
                    val code = res.code
                    if (code == 200) {
                        // Server ignored Range header; disable preloader so we never waste bandwidth.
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

                    // Validate Content-Range offset matches requested startByte.
                    val contentRange = res.header("Content-Range")?.trim().orEmpty()
                    if (contentRange.isNotEmpty() && !contentRange.startsWith("bytes $startByte-", ignoreCase = true)) {
                        failEntry(entry, retryDelayMs = 0L)
                        disableSession()
                        return 0L
                    }

                    // Update resolvedUrl if originalUrl redirected to a fresh CDN URL.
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
                    var lastSignaled = 0L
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
                                if (written - lastSignaled >= SIGNAL_BATCH_BYTES) {
                                    lastSignaled = written
                                    lock.withLock { dataAvailable.signalAll() }
                                }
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
                                entry.finished = true
                                dataAvailable.signalAll()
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
                workAvailable.signalAll()
                dataAvailable.signalAll()
                return@withLock 0L
            }
            minOf(consecutiveFailures * 1_000L, 4_000L)
        }
    }

    private fun failEntry(entry: InProgressChunk, retryDelayMs: Long) {
        lock.withLock {
            inProgressChunks.remove(entry.chunkIndex)
            entry.failed = true
            if (retryDelayMs > 0L) {
                chunkRetryNotBeforeMs[entry.chunkIndex] = SystemClock.elapsedRealtime() + retryDelayMs
            }
            dataAvailable.signalAll()
            workAvailable.signalAll()
        }
        runCatching { entry.file.delete() }
    }

    private fun computeSafeWindowChunksLocked(): Long {
        if (targetAheadBytes <= 0L) return 0L
        val currentUsage = completeChunks.values.sum() + inProgressChunks.values.sumOf { it.bytesWritten }
        val usable = runCatching { cacheRootDir.usableSpace }.getOrDefault(0L)
        val effectiveBudget = if (usable > 0L) {
            val availableAboveReserve = (usable + currentUsage - PlaybackCacheSettingsStore.MIN_FREE_STORAGE_RESERVE_BYTES)
                .coerceAtLeast(0L)
            minOf(targetAheadBytes, availableAboveReserve)
        } else {
            minOf(targetAheadBytes, 256L * 1024L * 1024L)
        }
        if (effectiveBudget < CHUNK_SIZE) return 0L
        return (effectiveBudget / CHUNK_SIZE).coerceAtLeast(1L)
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

        // 1. Cancel any in-progress downloads that fell behind or way ahead after a seek.
        val cancelEntries = inProgressChunks.entries.filter { (idx, _) ->
            idx < keepStartChunk || idx > keepEndChunk
        }
        for ((idx, entry) in cancelEntries) {
            entry.cancelled = true
            entry.call?.let { callsToCancel.add(it) }
            inProgressChunks.remove(idx)
            filesToDelete.add(entry.file)
        }

        // 2. Evict completed chunks outside the sliding window.
        val obsoleteComplete = completeChunks.keys.filter { idx ->
            idx < keepStartChunk || idx > keepEndChunk
        }
        for (idx in obsoleteComplete) {
            completeChunks.remove(idx)
            filesToDelete.add(chunkBinFile(idx))
        }

        // 3. Enforce hard budget cap (keep behind-margin up to BEHIND_KEEP_CHUNKS, evict oldest/furthest if over).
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
            for (entry in inProgressChunks.values) {
                entry.cancelled = true
                entry.call?.let { activeCalls.add(it) }
            }
            workAvailable.signalAll()
            dataAvailable.signalAll()
        }
        activeCalls.forEach { runCatching { it.cancel() } }
    }

    fun release(deleteDiskFiles: Boolean) {
        val activeCalls = ArrayList<Call>()
        lock.withLock {
            if (released) return
            released = true
            disabled = true
            for (entry in inProgressChunks.values) {
                entry.cancelled = true
                entry.call?.let { activeCalls.add(it) }
            }
            inProgressChunks.clear()
            activeReaderChunks.clear()
            workAvailable.signalAll()
            dataAvailable.signalAll()
        }
        activeCalls.forEach { runCatching { it.cancel() } }
        scope.cancel()
        if (deleteDiskFiles) {
            val dir = sessionDir
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { dir.deleteRecursively() }
            }
        } else {
            // Still remove unfinished .part files cleanly.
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
        @Volatile var finished: Boolean = false
        @Volatile var failed: Boolean = false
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
        private const val SIGNAL_BATCH_BYTES: Long = 32L * 1024L
        private const val IN_PROGRESS_WAIT_TIMEOUT_MS: Long = 6_000L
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

    private var upstreamDelegate: DataSource? = null
    private var openChunkIndex: Long = -1L
    private var openChunkRaf: RandomAccessFile? = null
    private var openChunkIsPart: Boolean = false
    private var openChunkEntry: RollingDiskPreloadSession.InProgressChunk? = null
    private var openChunkLength: Long = 0L

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        currentDataSpec = dataSpec
        bytesReadSinceOpen = 0L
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

        // First open before metadata is known: zero-latency upstream open + initialize preloader.
        if (!session.isReady) {
            val delegate = upstreamFactory.createDataSource()
            val len = delegate.open(dataSpec)
            upstreamDelegate = delegate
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

        // MKV Cues / MP4 moov tail probe: serve fast via upstream without shifting the preload window.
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

        if (session.hasReadableBytes(startChunk, startOffsetInChunk)) {
            // Instant disk hit!
            session.onReaderOpened(readerId, currentPosition, usingDirectUpstream = false)
        } else {
            // Zero-latency seek: stream immediately from upstream while workers prefetch chunk+1..N.
            val delegate = upstreamFactory.createDataSource()
            val len = delegate.open(dataSpec)
            upstreamDelegate = delegate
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

        // Seamless handoff from initial/seek upstream stream to rolling disk buffer
        // the moment currentPosition enters a chunk that is already available on disk.
        if (upstreamDelegate != null && !isTailProbe && session.isReady) {
            val chunkIdx = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
            val offsetInChunk = currentPosition % RollingDiskPreloadSession.CHUNK_SIZE
            if (session.hasReadableBytes(chunkIdx, offsetInChunk)) {
                closeUpstreamDelegate()
                if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                    bytesRemaining = (session.totalLengthBytes() - currentPosition).coerceAtLeast(0L)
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
                    session.onReaderProgress(
                        readerId = readerId,
                        position = currentPosition,
                        bytesReadSinceOpen = bytesReadSinceOpen,
                        usingDirectUpstream = true
                    )
                }
                bytesTransferred(n)
            }
            return n
        }

        // Disk preload read path.
        val readFromDisk = readFromDiskOrFallback(buffer, offset, toRead)
        if (readFromDisk > 0) {
            currentPosition += readFromDisk
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining -= readFromDisk
            }
            bytesReadSinceOpen += readFromDisk
            bytesTransferred(readFromDisk)
        }
        return readFromDisk
    }

    private fun readFromDiskOrFallback(buffer: ByteArray, offset: Int, maxToRead: Int): Int {
        val chunkIdx = currentPosition / RollingDiskPreloadSession.CHUNK_SIZE
        val offsetInChunk = currentPosition % RollingDiskPreloadSession.CHUNK_SIZE

        session.onReaderProgress(
            readerId = readerId,
            position = currentPosition,
            bytesReadSinceOpen = bytesReadSinceOpen,
            usingDirectUpstream = false
        )

        if (openChunkIndex != chunkIdx) {
            closeOpenChunkFile()
        }

        // Fast path: reuse already-opened completed chunk RandomAccessFile.
        val cachedRaf = openChunkRaf
        if (cachedRaf != null && openChunkIndex == chunkIdx && !openChunkIsPart) {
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

        // Acquire chunk handle (complete .bin, in-progress .part, or fallback to upstream).
        val handle = session.acquireChunkForRead(chunkIdx, offsetInChunk) { closed }
        when (handle) {
            is RollingDiskPreloadSession.ChunkReadHandle.Complete -> {
                val available = (handle.length - offsetInChunk).coerceAtLeast(0L)
                if (available > 0L) {
                    val n = runCatching {
                        val raf = RandomAccessFile(handle.file, "r")
                        openChunkRaf = raf
                        openChunkIndex = chunkIdx
                        openChunkIsPart = false
                        openChunkEntry = null
                        openChunkLength = handle.length
                        raf.seek(offsetInChunk)
                        raf.read(buffer, offset, minOf(maxToRead.toLong(), available).toInt())
                    }.getOrDefault(-1)
                    if (n > 0) return n
                }
                closeOpenChunkFile()
            }

            is RollingDiskPreloadSession.ChunkReadHandle.InProgress -> {
                val entry = handle.entry
                val availableUntil = session.awaitInProgressBytes(entry, offsetInChunk) { closed }
                if (availableUntil > offsetInChunk && !closed) {
                    val readable = minOf(maxToRead.toLong(), availableUntil - offsetInChunk).toInt()
                    val n = runCatching {
                        val raf = if (openChunkRaf != null && openChunkIndex == chunkIdx && openChunkEntry === entry) {
                            openChunkRaf!!
                        } else {
                            closeOpenChunkFile()
                            val fileToOpen = if (entry.file.exists()) {
                                entry.file
                            } else {
                                // Atomic rename to .bin just happened; re-acquire complete handle on retry.
                                null
                            }
                            fileToOpen?.let { f ->
                                RandomAccessFile(f, "r").also {
                                    openChunkRaf = it
                                    openChunkIndex = chunkIdx
                                    openChunkIsPart = true
                                    openChunkEntry = entry
                                    openChunkLength = entry.expectedLength
                                }
                            }
                        }
                        if (raf != null) {
                            raf.seek(offsetInChunk)
                            raf.read(buffer, offset, readable)
                        } else {
                            -1
                        }
                    }.getOrDefault(-1)
                    if (n > 0) return n
                }
                closeOpenChunkFile()
                // One quick re-check in case chunk finished renaming to .bin while we awaited.
                val retryHandle = session.acquireChunkForRead(chunkIdx, offsetInChunk) { closed }
                if (retryHandle is RollingDiskPreloadSession.ChunkReadHandle.Complete) {
                    val available = (retryHandle.length - offsetInChunk).coerceAtLeast(0L)
                    if (available > 0L) {
                        val n = runCatching {
                            val raf = RandomAccessFile(retryHandle.file, "r")
                            openChunkRaf = raf
                            openChunkIndex = chunkIdx
                            openChunkIsPart = false
                            openChunkEntry = null
                            openChunkLength = retryHandle.length
                            raf.seek(offsetInChunk)
                            raf.read(buffer, offset, minOf(maxToRead.toLong(), available).toInt())
                        }.getOrDefault(-1)
                        if (n > 0) return n
                    }
                    closeOpenChunkFile()
                }
            }

            RollingDiskPreloadSession.ChunkReadHandle.FallbackToUpstream -> Unit
        }

        if (closed) return C.RESULT_END_OF_INPUT

        // Seamless upstream fallback at exact currentPosition so playback never stalls.
        val fallbackUri = resolvedUri ?: currentDataSpec?.uri ?: return C.RESULT_END_OF_INPUT
        val fallbackSpec = DataSpec.Builder()
            .setUri(fallbackUri)
            .setPosition(currentPosition)
            .setLength(bytesRemaining)
            .build()
        val delegate = upstreamFactory.createDataSource()
        delegate.open(fallbackSpec)
        upstreamDelegate = delegate
        session.onReaderProgress(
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
        session.wakeReaders()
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
        openChunkIsPart = false
        openChunkEntry = null
        openChunkLength = 0L
    }

    private fun closeUpstreamDelegate() {
        runCatching { upstreamDelegate?.close() }
        upstreamDelegate = null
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
