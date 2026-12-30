package com.cinevault.tv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.Locale

/**
 * Per-playback detection state shared across DataSource instances created for the same stream.
 * Once the first open at offset 0 inspects the initial bytes, subsequent seeks know immediately
 * whether to strip 192-byte Blu-ray BDAV M2TS packets down to 188-byte MPEG-TS packets.
 */
internal class M2tsDetectionState {
    @Volatile var mode: Mode = Mode.UNKNOWN
        private set
    @Volatile var baseOffset: Int = 0
        private set
    @Volatile var rawTotalLength: Long = C.LENGTH_UNSET.toLong()
        private set

    enum class Mode {
        UNKNOWN,
        NOT_M2TS,
        M2TS
    }

    fun markNotM2ts() {
        mode = Mode.NOT_M2TS
    }

    fun markM2ts(packetBaseOffset: Int, rawTotalBytes: Long) {
        baseOffset = packetBaseOffset.coerceIn(0, M2TS_PACKET_SIZE - 1)
        if (rawTotalBytes > 0L) {
            rawTotalLength = rawTotalBytes
        }
        mode = Mode.M2TS
    }

    fun updateRawTotalLength(rawTotalBytes: Long) {
        if (rawTotalBytes > 0L && rawTotalLength <= 0L) {
            rawTotalLength = rawTotalBytes
        }
    }

    fun logicalTotalLength(): Long {
        val raw = rawTotalLength
        if (raw <= 0L) return C.LENGTH_UNSET.toLong()
        val usable = (raw - baseOffset).coerceAtLeast(0L)
        return (usable / M2TS_PACKET_SIZE) * TS_PACKET_SIZE
    }

    companion object {
        const val M2TS_PACKET_SIZE = 192
        const val TS_PACKET_SIZE = 188
        const val M2TS_HEADER_SIZE = 4
        const val TS_SYNC_BYTE: Byte = 0x47
    }
}

/**
 * Transparent on-the-fly Blu-ray M2TS (192-byte BDAV packets) to standard MPEG-TS (188-byte)
 * DataSource wrapper for Media3 ExoPlayer.
 *
 * - Non-M2TS streams (MKV, MP4, WebM, AVI, TS, HLS, DASH, subtitles) pass through with zero
 *   extra HTTP requests and zero per-read overhead.
 * - Blu-ray M2TS streams are detected automatically from the first 1024 bytes (5 consecutive
 *   0x47 sync bytes at 192-byte stride, even when CDN URLs omit the `.m2ts` extension).
 * - Maps arbitrary logical TS seek positions (`188`-byte space) cleanly to exact M2TS byte
 *   positions (`192`-byte space) so timeline duration detection and seeking work seamlessly,
 *   including on top of ParallelRamRangeDataSource.
 */
@OptIn(UnstableApi::class)
internal class M2tsToTsDataSource(
    private val delegate: DataSource,
    private val detectionState: M2tsDetectionState,
    private val primaryStreamUrl: String? = null
) : DataSource {

    private var passthroughMode: Boolean = false
    private var m2tsActive: Boolean = false

    // One-shot initial peek buffer used when a stream is detected as NOT_M2TS on first open(0).
    private var passthroughPeekBuf: ByteArray? = null
    private var passthroughPeekPos: Int = 0
    private var passthroughPeekLen: Int = 0

    // M2TS -> TS packet stripping buffers (48 KB raw -> 47 KB TS).
    private var rawBuf: ByteArray? = null
    private var rawBufLen: Int = 0
    private var tsBuf: ByteArray? = null
    private var tsBufPos: Int = 0
    private var tsBufLimit: Int = 0
    private var initialSkipInFirstPacket: Int = 0
    private var logicalRemaining: Long = C.LENGTH_UNSET.toLong()
    private var delegateEof: Boolean = false

    override fun addTransferListener(transferListener: TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        resetBuffers()

        if (isAuxiliaryOrNonVideoRequest(dataSpec.uri) ||
            (primaryStreamUrl != null && dataSpec.uri.toString() != primaryStreamUrl)
        ) {
            passthroughMode = true
            m2tsActive = false
            return delegate.open(dataSpec)
        }

        when (detectionState.mode) {
            M2tsDetectionState.Mode.NOT_M2TS -> {
                passthroughMode = true
                m2tsActive = false
                return delegate.open(dataSpec)
            }

            M2tsDetectionState.Mode.M2TS -> {
                passthroughMode = false
                m2tsActive = true
                return openMappedM2ts(dataSpec)
            }

            M2tsDetectionState.Mode.UNKNOWN -> {
                // Only sniff at offset 0 so random-offset opens never misalign.
                if (dataSpec.position != 0L) {
                    passthroughMode = true
                    m2tsActive = false
                    return delegate.open(dataSpec)
                }

                val openedRawLen = delegate.open(dataSpec)
                val peek = ByteArray(PEEK_BUFFER_BYTES)
                var totalPeeked = 0
                while (totalPeeked < PEEK_BUFFER_BYTES) {
                    val n = delegate.read(peek, totalPeeked, PEEK_BUFFER_BYTES - totalPeeked)
                    if (n == C.RESULT_END_OF_INPUT) {
                        delegateEof = true
                        break
                    }
                    if (n > 0) {
                        totalPeeked += n
                    }
                }

                val detectedBaseOffset = detectBluRayM2tsBaseOffset(peek, totalPeeked)
                if (detectedBaseOffset == null) {
                    if (totalPeeked >= M2tsDetectionState.M2TS_PACKET_SIZE * 4 ||
                        (delegateEof && dataSpec.length == C.LENGTH_UNSET.toLong())
                    ) {
                        detectionState.markNotM2ts()
                    }
                    passthroughMode = true
                    m2tsActive = false
                    passthroughPeekBuf = peek
                    passthroughPeekPos = 0
                    passthroughPeekLen = totalPeeked
                    return openedRawLen
                }

                // Confirmed Blu-ray M2TS stream!
                val rawTotal = resolveRawTotalLength(delegate.responseHeaders, dataSpec, openedRawLen)
                detectionState.markM2ts(detectedBaseOffset, rawTotal)
                passthroughMode = false
                m2tsActive = true

                // Seed rawBuf with already-peeked bytes starting at detectedBaseOffset (0 extra HTTP RTTs!).
                val rb = ByteArray(RAW_BUF_SIZE)
                val usablePeek = (totalPeeked - detectedBaseOffset).coerceAtLeast(0)
                if (usablePeek > 0) {
                    System.arraycopy(peek, detectedBaseOffset, rb, 0, usablePeek)
                }
                rawBuf = rb
                rawBufLen = usablePeek
                tsBuf = ByteArray(TS_BUF_SIZE)
                tsBufPos = 0
                tsBufLimit = 0
                initialSkipInFirstPacket = 0

                val logicalTotal = detectionState.logicalTotalLength()
                logicalRemaining = when {
                    logicalTotal > 0L && dataSpec.length != C.LENGTH_UNSET.toLong() ->
                        minOf(dataSpec.length, logicalTotal)
                    logicalTotal > 0L -> logicalTotal
                    dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                    else -> C.LENGTH_UNSET.toLong()
                }
                return logicalRemaining
            }
        }
    }

    private fun openMappedM2ts(dataSpec: DataSpec): Long {
        val logicalPos = dataSpec.position.coerceAtLeast(0L)
        val logicalTotal = detectionState.logicalTotalLength()
        if (logicalTotal > 0L) {
            if (logicalPos > logicalTotal) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            if (logicalPos == logicalTotal) {
                logicalRemaining = 0L
                delegateEof = true
                return 0L
            }
        }

        val startPacket = logicalPos / M2tsDetectionState.TS_PACKET_SIZE
        val offsetInPacket = (logicalPos % M2tsDetectionState.TS_PACKET_SIZE).toInt()
        val rawStartByte = detectionState.baseOffset.toLong() + startPacket * M2tsDetectionState.M2TS_PACKET_SIZE

        val requestedLogicalLen = when {
            logicalTotal > 0L && dataSpec.length != C.LENGTH_UNSET.toLong() ->
                minOf(dataSpec.length, logicalTotal - logicalPos)
            logicalTotal > 0L -> logicalTotal - logicalPos
            else -> dataSpec.length
        }

        val rawLength = computeMappedM2tsRawLength(
            dataSpecLength = dataSpec.length,
            logicalPos = logicalPos,
            requestedLogicalLen = requestedLogicalLen,
            startPacket = startPacket,
            rawStartByte = rawStartByte,
            knownRawTotal = detectionState.rawTotalLength
        )

        val mappedSpec = dataSpec.buildUpon()
            .setPosition(rawStartByte)
            .setLength(rawLength)
            .build()

        val openedRawLen = delegate.open(mappedSpec)
        if (detectionState.rawTotalLength <= 0L) {
            val resolvedTotal = resolveRawTotalLength(delegate.responseHeaders, mappedSpec, openedRawLen)
            if (resolvedTotal > 0L) {
                detectionState.updateRawTotalLength(resolvedTotal)
            }
        }

        rawBuf = ByteArray(RAW_BUF_SIZE)
        rawBufLen = 0
        tsBuf = ByteArray(TS_BUF_SIZE)
        tsBufPos = 0
        tsBufLimit = 0
        initialSkipInFirstPacket = offsetInPacket

        val refreshedLogicalTotal = detectionState.logicalTotalLength()
        logicalRemaining = when {
            refreshedLogicalTotal > 0L && dataSpec.length != C.LENGTH_UNSET.toLong() ->
                minOf(dataSpec.length, (refreshedLogicalTotal - logicalPos).coerceAtLeast(0L))
            refreshedLogicalTotal > 0L -> (refreshedLogicalTotal - logicalPos).coerceAtLeast(0L)
            requestedLogicalLen != C.LENGTH_UNSET.toLong() -> requestedLogicalLen
            else -> C.LENGTH_UNSET.toLong()
        }
        return logicalRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        if (passthroughMode || !m2tsActive) {
            val peek = passthroughPeekBuf
            if (peek != null && passthroughPeekPos < passthroughPeekLen) {
                val copyLen = minOf(length, passthroughPeekLen - passthroughPeekPos)
                System.arraycopy(peek, passthroughPeekPos, buffer, offset, copyLen)
                passthroughPeekPos += copyLen
                if (passthroughPeekPos >= passthroughPeekLen) {
                    passthroughPeekBuf = null
                }
                return copyLen
            }
            if (delegateEof) return C.RESULT_END_OF_INPUT
            return delegate.read(buffer, offset, length)
        }

        if (logicalRemaining == 0L) return C.RESULT_END_OF_INPUT

        val maxToRead = if (logicalRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), logicalRemaining).toInt()
        }
        if (maxToRead <= 0) return C.RESULT_END_OF_INPUT

        val outBuf = tsBuf ?: return C.RESULT_END_OF_INPUT
        if (tsBufPos >= tsBufLimit) {
            if (!pumpNextTsPackets()) {
                return C.RESULT_END_OF_INPUT
            }
        }

        val available = tsBufLimit - tsBufPos
        if (available <= 0) return C.RESULT_END_OF_INPUT
        val copyLen = minOf(maxToRead, available)
        System.arraycopy(outBuf, tsBufPos, buffer, offset, copyLen)
        tsBufPos += copyLen
        if (logicalRemaining != C.LENGTH_UNSET.toLong()) {
            logicalRemaining -= copyLen
        }
        return copyLen
    }

    private fun pumpNextTsPackets(): Boolean {
        val rb = rawBuf ?: return false
        val tb = tsBuf ?: return false

        while (true) {
            while (rawBufLen < M2tsDetectionState.M2TS_PACKET_SIZE && !delegateEof) {
                val n = delegate.read(rb, rawBufLen, rb.size - rawBufLen)
                if (n == C.RESULT_END_OF_INPUT) {
                    delegateEof = true
                    break
                }
                if (n > 0) {
                    rawBufLen += n
                }
            }

            if (rawBufLen < M2tsDetectionState.M2TS_PACKET_SIZE) {
                return false
            }

            var readPos = 0
            var outLimit = 0

            while (readPos + M2tsDetectionState.M2TS_PACKET_SIZE <= rawBufLen &&
                outLimit + M2tsDetectionState.TS_PACKET_SIZE <= tb.size
            ) {
                if (rb[readPos + M2tsDetectionState.M2TS_HEADER_SIZE] == M2tsDetectionState.TS_SYNC_BYTE) {
                    System.arraycopy(
                        rb,
                        readPos + M2tsDetectionState.M2TS_HEADER_SIZE,
                        tb,
                        outLimit,
                        M2tsDetectionState.TS_PACKET_SIZE
                    )
                    outLimit += M2tsDetectionState.TS_PACKET_SIZE
                    readPos += M2tsDetectionState.M2TS_PACKET_SIZE
                } else {
                    // Self-heal resync if a Blu-ray cut had a stray byte between packets.
                    val syncPos = findNextM2tsSync(rb, readPos, rawBufLen)
                    if (syncPos < 0) {
                        // Keep the last 191 bytes in case sync straddles the next read.
                        readPos = (rawBufLen - (M2tsDetectionState.M2TS_PACKET_SIZE - 1)).coerceAtLeast(readPos + 1)
                        break
                    }
                    if (syncPos + M2tsDetectionState.TS_PACKET_SIZE <= rawBufLen) {
                        System.arraycopy(
                            rb,
                            syncPos,
                            tb,
                            outLimit,
                            M2tsDetectionState.TS_PACKET_SIZE
                        )
                        outLimit += M2tsDetectionState.TS_PACKET_SIZE
                        readPos = syncPos + M2tsDetectionState.TS_PACKET_SIZE
                    } else {
                        readPos = (syncPos - M2tsDetectionState.M2TS_HEADER_SIZE).coerceAtLeast(0)
                        break
                    }
                }
            }

            // Compact leftover tail bytes (< 192) to the start of rawBuf.
            val leftover = rawBufLen - readPos
            if (leftover > 0 && readPos > 0) {
                System.arraycopy(rb, readPos, rb, 0, leftover)
            }
            rawBufLen = leftover

            if (outLimit > 0) {
                val skip = initialSkipInFirstPacket
                initialSkipInFirstPacket = 0
                if (skip < outLimit) {
                    tsBufPos = skip
                    tsBufLimit = outLimit
                    return true
                }
                // Extremely rare: skip exceeded outLimit (impossible since skip <= 187 and outLimit >= 188),
                // but loop safely if it ever happens.
            } else if (delegateEof) {
                return false
            }
        }
    }

    override fun getUri(): Uri? = delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

    override fun close() {
        resetBuffers()
        delegate.close()
    }

    private fun resetBuffers() {
        passthroughPeekBuf = null
        passthroughPeekPos = 0
        passthroughPeekLen = 0
        rawBuf = null
        rawBufLen = 0
        tsBuf = null
        tsBufPos = 0
        tsBufLimit = 0
        initialSkipInFirstPacket = 0
        logicalRemaining = C.LENGTH_UNSET.toLong()
        delegateEof = false
    }

    companion object {
        private const val PEEK_BUFFER_BYTES = 1024
        private const val PACKETS_PER_BATCH = 256
        private const val RAW_BUF_SIZE = M2tsDetectionState.M2TS_PACKET_SIZE * PACKETS_PER_BATCH
        private const val TS_BUF_SIZE = M2tsDetectionState.TS_PACKET_SIZE * PACKETS_PER_BATCH

        private fun isAuxiliaryOrNonVideoRequest(uri: Uri): Boolean {
            val scheme = uri.scheme.orEmpty().lowercase(Locale.US)
            if (scheme != "http" && scheme != "https" && scheme != "file" && scheme != "content") {
                return true
            }
            val path = uri.path.orEmpty().lowercase(Locale.US)
            return path.endsWith(".srt") ||
                path.endsWith(".vtt") ||
                path.endsWith(".ass") ||
                path.endsWith(".ssa") ||
                path.endsWith(".m3u8") ||
                path.endsWith(".m3u") ||
                path.endsWith(".mpd")
        }

        /**
         * Returns the packet base offset (0 for standard Blu-ray M2TS where 0x47 sits at byte 4,
         * 196, 388, 580, 772...) if the buffer is 192-byte BDAV M2TS, or null otherwise.
         */
        internal fun detectBluRayM2tsBaseOffset(buf: ByteArray, length: Int): Int? {
            if (length < M2tsDetectionState.M2TS_PACKET_SIZE * 4) return null

            // Reject standard 188-byte MPEG-TS first so we never misclassify regular .ts streams.
            if (length >= M2tsDetectionState.TS_PACKET_SIZE * 4) {
                for (offset in 0 until M2tsDetectionState.TS_PACKET_SIZE) {
                    if (offset + M2tsDetectionState.TS_PACKET_SIZE * 3 < length &&
                        buf[offset] == M2tsDetectionState.TS_SYNC_BYTE &&
                        buf[offset + M2tsDetectionState.TS_PACKET_SIZE] == M2tsDetectionState.TS_SYNC_BYTE &&
                        buf[offset + M2tsDetectionState.TS_PACKET_SIZE * 2] == M2tsDetectionState.TS_SYNC_BYTE &&
                        buf[offset + M2tsDetectionState.TS_PACKET_SIZE * 3] == M2tsDetectionState.TS_SYNC_BYTE
                    ) {
                        return null
                    }
                }
            }

            // Fast check for canonical Blu-ray M2TS (sync byte at offset 4, 196, 388, 580, 772).
            if (matchesM2tsSyncStride(buf, length, M2tsDetectionState.M2TS_HEADER_SIZE)) {
                return 0
            }

            // General scan across 0..191 in case stream starts mid-packet.
            for (syncOffset in 0 until M2tsDetectionState.M2TS_PACKET_SIZE) {
                if (syncOffset == M2tsDetectionState.M2TS_HEADER_SIZE) continue
                if (matchesM2tsSyncStride(buf, length, syncOffset)) {
                    return (syncOffset - M2tsDetectionState.M2TS_HEADER_SIZE + M2tsDetectionState.M2TS_PACKET_SIZE) %
                        M2tsDetectionState.M2TS_PACKET_SIZE
                }
            }
            return null
        }

        private fun matchesM2tsSyncStride(buf: ByteArray, length: Int, syncOffset: Int): Boolean {
            val stride = M2tsDetectionState.M2TS_PACKET_SIZE
            if (syncOffset + stride * 3 >= length) return false
            if (buf[syncOffset] != M2tsDetectionState.TS_SYNC_BYTE ||
                buf[syncOffset + stride] != M2tsDetectionState.TS_SYNC_BYTE ||
                buf[syncOffset + stride * 2] != M2tsDetectionState.TS_SYNC_BYTE ||
                buf[syncOffset + stride * 3] != M2tsDetectionState.TS_SYNC_BYTE
            ) {
                return false
            }
            // Verify 5th sync byte whenever buffer length permits (1 in 256^5 false-positive rate).
            if (syncOffset + stride * 4 < length &&
                buf[syncOffset + stride * 4] != M2tsDetectionState.TS_SYNC_BYTE
            ) {
                return false
            }
            return true
        }

        internal fun computeMappedM2tsRawLength(
            dataSpecLength: Long,
            logicalPos: Long,
            requestedLogicalLen: Long,
            startPacket: Long,
            rawStartByte: Long,
            knownRawTotal: Long
        ): Long {
            if (dataSpecLength == C.LENGTH_UNSET.toLong() ||
                requestedLogicalLen == C.LENGTH_UNSET.toLong()
            ) {
                return C.LENGTH_UNSET.toLong()
            }
            val endLogicalExclusive = logicalPos + requestedLogicalLen
            val endPacketExclusive = (endLogicalExclusive + M2tsDetectionState.TS_PACKET_SIZE - 1L) /
                M2tsDetectionState.TS_PACKET_SIZE
            val packetCount = (endPacketExclusive - startPacket).coerceAtLeast(1L)
            val neededRaw = packetCount * M2tsDetectionState.M2TS_PACKET_SIZE
            return if (knownRawTotal > 0L) {
                minOf(neededRaw, (knownRawTotal - rawStartByte).coerceAtLeast(0L))
            } else {
                neededRaw
            }
        }

        internal fun findNextM2tsSync(buf: ByteArray, from: Int, limit: Int): Int {
            val stride = M2tsDetectionState.M2TS_PACKET_SIZE
            // Require at least two consecutive 0x47 sync bytes at 192-byte stride so a stray 0x47
            // payload byte near the buffer tail never triggers a false-positive misaligned packet.
            val maxScan = limit - stride - 1
            var i = from.coerceAtLeast(0)
            while (i <= maxScan) {
                if (buf[i] == M2tsDetectionState.TS_SYNC_BYTE &&
                    buf[i + stride] == M2tsDetectionState.TS_SYNC_BYTE
                ) {
                    val next2 = i + stride * 2
                    if (next2 >= limit || buf[next2] == M2tsDetectionState.TS_SYNC_BYTE) {
                        return i
                    }
                }
                i += 1
            }
            return -1
        }

        private fun resolveRawTotalLength(
            headers: Map<String, List<String>>,
            dataSpec: DataSpec,
            openedLength: Long
        ): Long {
            for ((k, values) in headers) {
                if (!k.equals("content-range", ignoreCase = true)) continue
                for (value in values) {
                    val total = value.substringAfter('/', missingDelimiterValue = "")
                        .trim()
                        .toLongOrNull()
                    if (total != null && total > 0L) return total
                }
            }
            if (openedLength > 0L && dataSpec.length == C.LENGTH_UNSET.toLong()) {
                return dataSpec.position + openedLength
            }
            if (dataSpec.position == 0L) {
                for ((k, values) in headers) {
                    if (k.equals("content-length", ignoreCase = true)) {
                        val cl = values.firstOrNull { it.isNotBlank() }?.trim()?.toLongOrNull()
                        if (cl != null && cl > 0L) return cl
                    }
                }
            }
            return C.LENGTH_UNSET.toLong()
        }
    }
}
