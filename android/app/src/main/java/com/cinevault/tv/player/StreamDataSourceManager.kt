package com.cinevault.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

data class StreamProbeResult(
    val statusCode: Int,
    val finalUrl: String,
    val contentType: String?,
    val detectedMimeType: String?,
    val looksLikeVideoContainer: Boolean,
    val looksLikeHtml: Boolean,
    val textSnippet: String?,
    val isBinaryData: Boolean = false
)

@OptIn(UnstableApi::class)
class StreamDataSourceManager(
    context: Context,
    private val baseClientProvider: () -> OkHttpClient = { OkHttpClient() }
) {
    private val appContext = context.applicationContext

    private val mediaUserAgent: String by lazy {
        Util.getUserAgent(appContext, "CineVaultTV")
    }

    // Dedicated HTTP/1.1 pool for streaming playback so large progressive/HLS streams
    // are not throttled by OkHttp HTTP/2 flow-control windows or blocked by images/API calls.
    private val streamHttpClient: OkHttpClient by lazy {
        baseClientProvider().newBuilder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 16
                }
            )
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_1_1))
            .cache(null)
            .retryOnConnectionFailure(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val streamUpstreamDataSourceFactory: DataSource.Factory by lazy {
        DefaultDataSource.Factory(
            appContext,
            OkHttpDataSource.Factory(streamHttpClient).setUserAgent(mediaUserAgent)
        )
    }

    private val databaseProvider by lazy { StandaloneDatabaseProvider(appContext) }

    private val streamingCacheDir: File by lazy {
        File(appContext.cacheDir, "media3_stream_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    private val diskPreloadRootDir: File by lazy {
        File(appContext.cacheDir, "cinevault_disk_preload").apply {
            if (!exists()) mkdirs()
        }
    }

    @Volatile
    private var streamingCacheInitialized = false

    // LRU-evicted cache in cacheDir so streaming chunks reduce rebuffering.
    val streamingCache: SimpleCache by lazy {
        streamingCacheInitialized = true
        val dir = streamingCacheDir
        val usable = runCatching { dir.usableSpace }.getOrDefault(0L)
        val maxBytes = if (usable > 0L) {
            (usable / 6L).coerceIn(MIN_STREAM_CACHE_MAX_BYTES, DEFAULT_STREAM_CACHE_MAX_BYTES)
        } else {
            DEFAULT_STREAM_CACHE_MAX_BYTES
        }
        SimpleCache(dir, LeastRecentlyUsedCacheEvictor(maxBytes), databaseProvider)
    }

    @Volatile
    private var streamingCacheFailed = false

    private fun getStreamingCacheOrNull(): SimpleCache? {
        if (streamingCacheFailed) return null
        return runCatching { streamingCache }
            .onFailure { streamingCacheFailed = true }
            .getOrNull()
    }

    private fun sanitizeRequestHeaders(headers: Map<String, String>): Pair<String, Map<String, String>> {
        if (headers.isEmpty()) return mediaUserAgent to emptyMap()
        val blocked = setOf("host", "content-length", "range", "connection", "accept-encoding")
        var resolvedUserAgent = mediaUserAgent
        val cleaned = LinkedHashMap<String, String>(headers.size)
        for ((k, v) in headers) {
            val key = k.trim()
            val value = v.trim()
            if (key.isEmpty() || value.isEmpty()) continue
            val lower = key.lowercase(Locale.US)
            if (lower in blocked) continue
            if (lower == "user-agent") {
                resolvedUserAgent = value
            } else {
                cleaned[key] = value
            }
        }
        return resolvedUserAgent to cleaned
    }

    private fun buildUpstreamDataSourceFactory(requestHeaders: Map<String, String>): DataSource.Factory {
        if (requestHeaders.isEmpty()) return streamUpstreamDataSourceFactory
        val (ua, extraHeaders) = sanitizeRequestHeaders(requestHeaders)
        val okHttpFactory = OkHttpDataSource.Factory(streamHttpClient)
            .setUserAgent(ua)
            .apply {
                if (extraHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(extraHeaders)
                }
            }
        return DefaultDataSource.Factory(appContext, okHttpFactory)
    }

    fun createRollingDiskPreloadSession(
        streamUrl: String,
        requestHeaders: Map<String, String> = emptyMap(),
        targetAheadBytes: Long,
        parallelConnections: Int,
        onContentLengthResolved: ((Long) -> Unit)? = null
    ): RollingDiskPreloadSession? {
        if (targetAheadBytes <= 0L) return null
        val lowerUrl = streamUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null
        val cleanPath = lowerUrl.substringBefore('?').substringBefore('#')
        if (cleanPath.endsWith(".m3u8") || cleanPath.endsWith(".m3u") || cleanPath.endsWith(".mpd")) {
            return null
        }
        val (ua, extraHeaders) = sanitizeRequestHeaders(requestHeaders)
        return RollingDiskPreloadSession(
            cacheRootDir = diskPreloadRootDir,
            originalStreamUrl = streamUrl,
            userAgent = ua,
            extraHeaders = extraHeaders,
            httpClient = streamHttpClient,
            targetAheadBytes = targetAheadBytes,
            parallelConnections = parallelConnections,
            onContentLengthResolved = onContentLengthResolved
        )
    }

    fun diskPreloadCacheSizeBytes(): Long {
        val preloadBytes = calculateDirectorySizeBytes(diskPreloadRootDir)
        val legacyBytes = if (streamingCacheDir.exists()) {
            calculateDirectorySizeBytes(streamingCacheDir)
        } else {
            0L
        }
        return preloadBytes + legacyBytes
    }

    fun clearAllPreloadCache() {
        runCatching {
            diskPreloadRootDir.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }
        if (streamingCacheInitialized) {
            runCatching {
                val cache = getStreamingCacheOrNull() ?: return@runCatching
                for (key in cache.keys.toList()) {
                    runCatching { cache.removeResource(key) }
                }
            }
        } else {
            runCatching {
                streamingCacheDir.listFiles()?.forEach { child ->
                    runCatching { child.deleteRecursively() }
                }
            }
        }
    }

    fun cleanupOrphanedDiskPreloadIfNeeded(autoClear: Boolean) {
        if (!diskPreloadRootDir.exists()) return
        if (autoClear) {
            runCatching {
                diskPreloadRootDir.listFiles()?.forEach { child ->
                    runCatching { child.deleteRecursively() }
                }
            }
        } else {
            runCatching {
                diskPreloadRootDir.listFiles()?.forEach { dir ->
                    if (dir.isDirectory) {
                        dir.listFiles()?.forEach { f ->
                            if (f.name.endsWith(".part")) {
                                runCatching { f.delete() }
                            }
                        }
                    }
                }
            }
        }
    }

    fun buildPlaybackDataSourceFactory(
        bypassStreamingCache: Boolean = true,
        requestHeaders: Map<String, String> = emptyMap(),
        rollingPreloadSession: RollingDiskPreloadSession? = null,
        onContentLengthResolved: ((Long) -> Unit)? = null
    ): DataSource.Factory {
        val baseUpstreamFactory = buildUpstreamDataSourceFactory(requestHeaders)
        val useRollingPreload = !bypassStreamingCache &&
            rollingPreloadSession != null &&
            !rollingPreloadSession.isDisabled

        val streamCacheFactory: DataSource.Factory = when {
            useRollingPreload -> {
                val activeSession = rollingPreloadSession!!
                DataSource.Factory {
                    RollingDiskPreloadDataSource(
                        upstreamFactory = baseUpstreamFactory,
                        session = activeSession
                    )
                }
            }
            bypassStreamingCache -> baseUpstreamFactory
            else -> {
                val cache = getStreamingCacheOrNull()
                if (cache == null) {
                    baseUpstreamFactory
                } else {
                    val usable = runCatching { streamingCacheDir.usableSpace }.getOrDefault(0L)
                    val allowWrites = usable <= 0L || usable >= MIN_FREE_SPACE_FOR_WRITES_BYTES
                    CacheDataSource.Factory()
                        .setCache(cache)
                        .setUpstreamDataSourceFactory(baseUpstreamFactory)
                        .setCacheWriteDataSinkFactory(
                            if (allowWrites) {
                                CacheDataSink.Factory()
                                    .setCache(cache)
                                    .setFragmentSize(STREAM_CACHE_FRAGMENT_BYTES)
                            } else {
                                null
                            }
                        )
                        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                }
            }
        }

        return DataSource.Factory {
            val dataSource = runCatching { streamCacheFactory.createDataSource() }
                .getOrElse { baseUpstreamFactory.createDataSource() }
            if (onContentLengthResolved != null) {
                ContentLengthTrackingDataSource(dataSource, onContentLengthResolved)
            } else {
                dataSource
            }
        }
    }

    fun probeStream(url: String, requestHeaders: Map<String, String> = emptyMap()): StreamProbeResult? {
        val lowerScheme = url.lowercase(Locale.US)
        if (!lowerScheme.startsWith("http://") && !lowerScheme.startsWith("https://")) return null
        val (ua, extraHeaders) = sanitizeRequestHeaders(requestHeaders)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Range", "bytes=0-4095")
        for ((k, v) in extraHeaders) {
            reqBuilder.header(k, v)
        }
        return runCatching {
            val probeClient = streamHttpClient.newBuilder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .build()
            probeClient.newCall(reqBuilder.build()).execute().use { res ->
                val contentType = res.header("Content-Type")?.trim()?.takeIf { it.isNotEmpty() }
                val lowerCt = contentType?.lowercase(Locale.US).orEmpty()
                val finalUrl = res.request.url.toString()
                val lowerFinalUrl = finalUrl.lowercase(Locale.US)
                val bodyBytes = ByteArray(4096)
                var totalRead = 0
                res.body?.byteStream()?.use { stream ->
                    while (totalRead < bodyBytes.size) {
                        val n = stream.read(bodyBytes, totalRead, bodyBytes.size - totalRead)
                        if (n <= 0) break
                        totalRead += n
                    }
                }
                val slice = if (totalRead > 0) bodyBytes.copyOf(totalRead) else ByteArray(0)
                val looksBinary = isBinaryPayload(slice)
                val textHead = if (slice.isNotEmpty() && !looksBinary) {
                    String(slice, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                } else {
                    ""
                }
                val lowerHead = textHead.lowercase(Locale.US)

                val isHls = lowerCt.contains("mpegurl") ||
                    lowerCt.contains("m3u8") ||
                    lowerHead.startsWith("#extm3u") ||
                    lowerFinalUrl.substringBefore('?').endsWith(".m3u8")
                val isDash = lowerCt.contains("dash+xml") ||
                    (lowerHead.startsWith("<?xml") && lowerHead.contains("<mpd")) ||
                    lowerHead.startsWith("<mpd") ||
                    lowerFinalUrl.substringBefore('?').endsWith(".mpd")
                val detectedMime = when {
                    isHls -> MimeTypes.APPLICATION_M3U8
                    isDash -> MimeTypes.APPLICATION_MPD
                    else -> null
                }

                val isVideoMagic = matchesKnownVideoContainer(slice)
                val isVideoContentType = lowerCt.startsWith("video/") ||
                    lowerCt.contains("mp2t") ||
                    lowerCt.contains("matroska") ||
                    lowerCt.contains("webm") ||
                    lowerCt.contains("mp4") ||
                    lowerCt.contains("quicktime") ||
                    lowerCt.contains("x-msvideo")
                val looksLikeVideo = isVideoMagic ||
                    (isVideoContentType && !lowerHead.startsWith("<!doctype") && !lowerHead.startsWith("<html"))

                val looksLikeHtml = !looksBinary && (
                    lowerCt.contains("text/html") ||
                        lowerHead.startsWith("<!doctype html") ||
                        lowerHead.startsWith("<html")
                    )

                val snippet = if (!looksBinary && !looksLikeVideo && detectedMime == null && textHead.isNotEmpty() && !looksLikeHtml) {
                    val clean = textHead
                        .filter { it == '\n' || it == '\r' || it == '\t' || it.code in 0x20..0x7E || it.code in 0xA0..0x24F }
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    when {
                        clean.isEmpty() -> null
                        clean.length > 140 -> clean.take(137) + "..."
                        else -> clean
                    }
                } else {
                    null
                }

                StreamProbeResult(
                    statusCode = res.code,
                    finalUrl = finalUrl,
                    contentType = contentType,
                    detectedMimeType = detectedMime,
                    looksLikeVideoContainer = looksLikeVideo,
                    looksLikeHtml = looksLikeHtml,
                    textSnippet = snippet,
                    isBinaryData = looksBinary && !looksLikeVideo
                )
            }
        }.getOrNull()
    }

    private fun isBinaryPayload(slice: ByteArray): Boolean {
        if (slice.isEmpty()) return false
        val inspectLen = minOf(slice.size, 512)
        // Gzip / ZIP / RAR magic bytes are binary, never readable text
        if (slice.size >= 2 && slice[0] == 0x1F.toByte() && slice[1] == 0x8B.toByte()) return true
        if (slice.size >= 4 && slice[0] == 0x50.toByte() && slice[1] == 0x4B.toByte() &&
            (slice[2] == 0x03.toByte() || slice[2] == 0x05.toByte())
        ) return true
        if (slice.size >= 4 && slice[0] == 0x52.toByte() && slice[1] == 0x61.toByte() &&
            slice[2] == 0x72.toByte() && slice[3] == 0x21.toByte()
        ) return true

        var controlOrInvalidCount = 0
        for (i in 0 until inspectLen) {
            val b = slice[i].toInt() and 0xFF
            if (b == 0) return true
            val isWhitespace = b == 0x09 || b == 0x0A || b == 0x0D
            val isControl = b < 0x20 && !isWhitespace || b == 0x7F
            if (isControl) {
                controlOrInvalidCount += 1
            }
        }
        if (controlOrInvalidCount * 20 > inspectLen) return true // > 5% control chars

        val decoded = String(slice, 0, inspectLen, Charsets.UTF_8)
        val replacementCount = decoded.count { it == '\uFFFD' }
        return replacementCount > 0 && replacementCount * 25 >= decoded.length // >= 4% invalid UTF-8
    }

    private fun matchesKnownVideoContainer(slice: ByteArray): Boolean {
        if (slice.size < 4) return false
        // Matroska / WebM (EBML)
        if (slice[0] == 0x1A.toByte() && slice[1] == 0x45.toByte() &&
            slice[2] == 0xDF.toByte() && slice[3] == 0xA3.toByte()
        ) return true
        // FLV
        if (slice[0] == 'F'.code.toByte() && slice[1] == 'L'.code.toByte() &&
            slice[2] == 'V'.code.toByte()
        ) return true
        // Ogg
        if (slice[0] == 'O'.code.toByte() && slice[1] == 'g'.code.toByte() &&
            slice[2] == 'g'.code.toByte() && slice[3] == 'S'.code.toByte()
        ) return true
        // MPEG-PS pack header
        if (slice[0] == 0x00.toByte() && slice[1] == 0x00.toByte() &&
            slice[2] == 0x01.toByte() && slice[3] == 0xBA.toByte()
        ) return true
        // ASF / WMV
        if (slice.size >= 8 &&
            slice[0] == 0x30.toByte() && slice[1] == 0x26.toByte() &&
            slice[2] == 0xB2.toByte() && slice[3] == 0x75.toByte()
        ) return true
        // AVI (RIFF....AVI )
        if (slice.size >= 12 &&
            slice[0] == 'R'.code.toByte() && slice[1] == 'I'.code.toByte() &&
            slice[2] == 'F'.code.toByte() && slice[3] == 'F'.code.toByte() &&
            slice[8] == 'A'.code.toByte() && slice[9] == 'V'.code.toByte() &&
            slice[10] == 'I'.code.toByte()
        ) return true
        // ISOBMFF / MP4 / MOV / fMP4 boxes
        if (slice.size >= 8) {
            val box = String(slice, 4, 4, Charsets.ISO_8859_1)
            if (box == "ftyp" || box == "moov" || box == "moof" || box == "mdat" ||
                box == "styp" || box == "free" || box == "wide"
            ) return true
        }
        // MPEG-TS (188-byte packets, allowing non-zero start offset up to 187 bytes)
        if (slice.size >= 377) {
            for (offset in 0 until 188) {
                if (slice[offset] == 0x47.toByte() &&
                    offset + 376 < slice.size &&
                    slice[offset + 188] == 0x47.toByte() &&
                    slice[offset + 376] == 0x47.toByte()
                ) return true
            }
        } else if (slice.size >= 189 && slice[0] == 0x47.toByte() && slice[188] == 0x47.toByte()) {
            return true
        }
        // Blu-ray M2TS (192-byte packets with 4-byte arrival timestamp)
        if (slice.size >= 389) {
            for (offset in 4 until 196) {
                if (slice[offset] == 0x47.toByte() &&
                    offset + 384 < slice.size &&
                    slice[offset + 192] == 0x47.toByte() &&
                    slice[offset + 384] == 0x47.toByte()
                ) return true
            }
        }
        return false
    }

    companion object {
        private const val MIN_STREAM_CACHE_MAX_BYTES = 64L * 1024L * 1024L
        private const val DEFAULT_STREAM_CACHE_MAX_BYTES = 512L * 1024L * 1024L
        private const val MIN_FREE_SPACE_FOR_WRITES_BYTES = 128L * 1024L * 1024L
        private const val STREAM_CACHE_FRAGMENT_BYTES = 2L * 1024L * 1024L
    }
}

@OptIn(UnstableApi::class)
private class ContentLengthTrackingDataSource(
    private val delegate: DataSource,
    private val onContentLengthResolved: (Long) -> Unit
) : DataSource by delegate {
    override fun open(dataSpec: DataSpec): Long {
        val len = delegate.open(dataSpec)
        val resolvedUri = delegate.uri ?: dataSpec.uri
        val scheme = resolvedUri.scheme.orEmpty().lowercase(Locale.US)
        val path = resolvedUri.path.orEmpty().lowercase(Locale.US)
        val isAuxiliary = scheme == "file" ||
            scheme == "content" ||
            path.endsWith(".srt") ||
            path.endsWith(".vtt") ||
            path.endsWith(".ass") ||
            path.endsWith(".ssa") ||
            path.endsWith(".m3u8") ||
            path.endsWith(".mpd")
        if (!isAuxiliary) {
            val totalBytes = parseContentRangeTotal(delegate.responseHeaders)
                ?: if (len > 0L && dataSpec.length == C.LENGTH_UNSET.toLong()) {
                    dataSpec.position + len
                } else {
                    0L
                }
            if (totalBytes > 0L) {
                onContentLengthResolved(totalBytes)
            }
        }
        return len
    }

    private fun parseContentRangeTotal(headers: Map<String, List<String>>): Long? {
        for ((key, values) in headers) {
            if (!key.equals("content-range", ignoreCase = true)) continue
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
