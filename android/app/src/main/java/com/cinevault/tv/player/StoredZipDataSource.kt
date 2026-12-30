package com.cinevault.tv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.util.Locale

internal data class StoredZipEntry(
    val fileName: String,
    val compressionMethod: Int,
    val flags: Int,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val localHeaderOffset: Long
) {
    val isEncrypted: Boolean get() = (flags and 0x01) != 0
    val isStored: Boolean get() = compressionMethod == COMPRESSION_STORED
    val isDirectory: Boolean get() = fileName.endsWith("/")

    companion object {
        const val COMPRESSION_STORED = 0
        const val COMPRESSION_DEFLATE = 8
    }
}

internal sealed class StoredZipSelection {
    data class Playable(val entry: StoredZipEntry) : StoredZipSelection()
    data class Unsupported(val reason: String) : StoredZipSelection()
    data object NotFound : StoredZipSelection()
}

internal data class ZipCentralDirectoryLocation(
    val cdOffset: Long,
    val cdSize: Long,
    val totalEntries: Long
)

/**
 * Per-playback detection state shared across DataSource instances created for the same stream.
 * Once offset 0 detects a Stored ZIP (ZIP32 or ZIP64 >4 GB), every subsequent open/seek maps
 * logical video byte positions `[0, videoSize)` directly to `[videoDataOffset, videoDataOffset + videoSize)`.
 */
internal class StoredZipDetectionState {
    @Volatile var mode: Mode = Mode.UNKNOWN
        private set
    @Volatile var videoDataOffset: Long = 0L
        private set
    @Volatile var videoSize: Long = C.LENGTH_UNSET.toLong()
        private set
    @Volatile var entryName: String? = null
        private set
    @Volatile var unsupportedReason: String? = null
        private set

    enum class Mode {
        UNKNOWN,
        NOT_ZIP,
        STORED_ZIP,
        UNSUPPORTED_ZIP
    }

    fun markNotZip() {
        mode = Mode.NOT_ZIP
    }

    fun markStoredZip(dataOffset: Long, sizeBytes: Long, fileName: String) {
        videoDataOffset = dataOffset
        videoSize = sizeBytes
        entryName = fileName
        unsupportedReason = null
        mode = Mode.STORED_ZIP
    }

    fun markUnsupportedZip(reason: String) {
        unsupportedReason = reason
        mode = Mode.UNSUPPORTED_ZIP
    }
}

/**
 * Transparent zero-disk HTTP Range DataSource for "Stored as ZIP" streams (ZIP32 & ZIP64 >4 GB).
 *
 * - Non-ZIP streams (MKV, MP4, M2TS, TS, HLS, DASH, subtitles) peek only 4 bytes on the first
 *   open(0) and pass through on the exact same HTTP connection with zero extra RTTs.
 * - Stored (uncompressed, method = 0) ZIP streams parse the EOCD + ZIP64 EOCD + Central Directory
 *   via a single tail Range read (<= 64 KB), select the main playable video entry (skipping samples,
 *   NFOs, subtitles, and metadata), read its Local File Header to locate the exact raw data offset,
 *   and expose `[0, videoSize)` transparently to ExoPlayer and [M2tsToTsDataSource].
 */
@OptIn(UnstableApi::class)
internal class StoredZipDataSource(
    private val delegate: DataSource,
    private val detectionState: StoredZipDetectionState,
    private val primaryStreamUrl: String? = null
) : DataSource {

    private var passthroughMode: Boolean = false
    private var zipActive: Boolean = false

    private var passthroughPeekBuf: ByteArray? = null
    private var passthroughPeekPos: Int = 0
    private var passthroughPeekLen: Int = 0
    private var delegateEof: Boolean = false

    private var logicalRemaining: Long = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        resetState()

        if (isAuxiliaryOrNonVideoRequest(dataSpec.uri) ||
            (primaryStreamUrl != null && dataSpec.uri.toString() != primaryStreamUrl)
        ) {
            passthroughMode = true
            zipActive = false
            return delegate.open(dataSpec)
        }

        when (detectionState.mode) {
            StoredZipDetectionState.Mode.NOT_ZIP -> {
                passthroughMode = true
                zipActive = false
                return delegate.open(dataSpec)
            }

            StoredZipDetectionState.Mode.STORED_ZIP -> {
                passthroughMode = false
                zipActive = true
                return openMappedZipEntry(dataSpec)
            }

            StoredZipDetectionState.Mode.UNSUPPORTED_ZIP -> {
                throw ParserException.createForUnsupportedContainerFeature(
                    detectionState.unsupportedReason
                        ?: "Unsupported compressed ZIP archive — only uncompressed (Stored) ZIP streams can be played."
                )
            }

            StoredZipDetectionState.Mode.UNKNOWN -> {
                if (dataSpec.position != 0L) {
                    passthroughMode = true
                    zipActive = false
                    return delegate.open(dataSpec)
                }

                val openedRawLen = delegate.open(dataSpec)
                val peek = ByteArray(ZIP_MAGIC_BYTES)
                var totalPeeked = 0
                while (totalPeeked < ZIP_MAGIC_BYTES) {
                    val n = delegate.read(peek, totalPeeked, ZIP_MAGIC_BYTES - totalPeeked)
                    if (n == C.RESULT_END_OF_INPUT) {
                        delegateEof = true
                        break
                    }
                    if (n > 0) {
                        totalPeeked += n
                    }
                }

                if (!isZipLocalHeaderMagic(peek, totalPeeked)) {
                    if (totalPeeked >= ZIP_MAGIC_BYTES || delegateEof) {
                        detectionState.markNotZip()
                    }
                    passthroughMode = true
                    zipActive = false
                    passthroughPeekBuf = peek
                    passthroughPeekPos = 0
                    passthroughPeekLen = totalPeeked
                    return openedRawLen
                }

                // Confirmed ZIP magic (`PK\x03\x04`): resolve total raw archive size before closing initial handle.
                val zipTotalLength = resolveRawTotalLength(delegate.responseHeaders, dataSpec, openedRawLen)
                runCatching { delegate.close() }

                if (zipTotalLength < EOCD_MIN_SIZE.toLong()) {
                    val reason = "ZIP archive size is unknown and cannot be seek-streamed."
                    detectionState.markUnsupportedZip(reason)
                    throw ParserException.createForUnsupportedContainerFeature(reason)
                }

                val resolved = resolveStoredZipEntry(dataSpec, zipTotalLength)
                when (resolved) {
                    is ZipResolveOutcome.Ready -> {
                        detectionState.markStoredZip(
                            dataOffset = resolved.dataOffset,
                            sizeBytes = resolved.videoSize,
                            fileName = resolved.fileName
                        )
                        passthroughMode = false
                        zipActive = true
                        return openMappedZipEntry(dataSpec)
                    }

                    is ZipResolveOutcome.Unsupported -> {
                        detectionState.markUnsupportedZip(resolved.reason)
                        throw ParserException.createForUnsupportedContainerFeature(resolved.reason)
                    }

                    is ZipResolveOutcome.NotValidZip -> {
                        detectionState.markNotZip()
                        passthroughMode = true
                        zipActive = false
                        return delegate.open(dataSpec)
                    }
                }
            }
        }
    }

    private sealed class ZipResolveOutcome {
        data class Ready(val dataOffset: Long, val videoSize: Long, val fileName: String) : ZipResolveOutcome()
        data class Unsupported(val reason: String) : ZipResolveOutcome()
        data object NotValidZip : ZipResolveOutcome()
    }

    private fun resolveStoredZipEntry(
        baseSpec: DataSpec,
        zipTotalLength: Long
    ): ZipResolveOutcome {
        val tailLen = minOf(zipTotalLength, MAX_TAIL_READ_BYTES).toInt()
        val tailStart = zipTotalLength - tailLen
        val tailBuf = readRangeExact(baseSpec, tailStart, tailLen)
            ?: return ZipResolveOutcome.NotValidZip

        val eocdPos = findEocdOffset(tailBuf, tailBuf.size)
        if (eocdPos < 0) {
            return ZipResolveOutcome.NotValidZip
        }

        val loc = resolveCentralDirectoryLocation(
            tailBuf = tailBuf,
            tailStart = tailStart,
            eocdPos = eocdPos,
            readRange = { pos, len -> readRangeExact(baseSpec, pos, len) }
        ) ?: return ZipResolveOutcome.Unsupported(
            "ZIP archive directory is truncated or corrupted."
        )

        if (loc.cdSize <= 0L || loc.cdSize > MAX_CENTRAL_DIR_BYTES || loc.cdOffset < 0L ||
            loc.cdOffset + loc.cdSize > zipTotalLength
        ) {
            return ZipResolveOutcome.Unsupported(
                "ZIP archive directory is too large or out of bounds to stream."
            )
        }

        val cdBytes = if (loc.cdOffset >= tailStart &&
            loc.cdOffset + loc.cdSize <= tailStart + tailBuf.size
        ) {
            val relStart = (loc.cdOffset - tailStart).toInt()
            tailBuf.copyOfRange(relStart, relStart + loc.cdSize.toInt())
        } else {
            readRangeExact(baseSpec, loc.cdOffset, loc.cdSize.toInt())
                ?: return ZipResolveOutcome.Unsupported("Failed to read ZIP central directory.")
        }

        val entries = parseCentralDirectoryEntries(cdBytes, loc.totalEntries)
        val selection = selectBestPlayableZipEntry(entries)
        val chosen = when (selection) {
            is StoredZipSelection.Playable -> selection.entry
            is StoredZipSelection.Unsupported -> return ZipResolveOutcome.Unsupported(selection.reason)
            StoredZipSelection.NotFound -> return ZipResolveOutcome.Unsupported(
                "No playable video file was found inside this ZIP archive."
            )
        }

        // Read the entry's own 30-byte Local File Header because lfhExtraLen may differ from cdExtraLen.
        val lfh = readRangeExact(baseSpec, chosen.localHeaderOffset, LOCAL_FILE_HEADER_SIZE)
            ?: return ZipResolveOutcome.Unsupported("Failed to read ZIP local file header.")
        val dataOffset = computeLocalFileDataOffset(chosen.localHeaderOffset, lfh)
            ?: return ZipResolveOutcome.Unsupported("ZIP local file header is invalid.")

        if (dataOffset < 0L || chosen.uncompressedSize <= 0L || dataOffset + chosen.uncompressedSize > zipTotalLength) {
            return ZipResolveOutcome.Unsupported("ZIP video entry bounds exceed archive size.")
        }

        return ZipResolveOutcome.Ready(
            dataOffset = dataOffset,
            videoSize = chosen.uncompressedSize,
            fileName = chosen.fileName
        )
    }

    private fun readRangeExact(baseSpec: DataSpec, position: Long, length: Int): ByteArray? {
        if (position < 0L || length <= 0) return null
        val spec = baseSpec.buildUpon()
            .setPosition(position)
            .setLength(length.toLong())
            .build()
        return try {
            delegate.open(spec)
            val buf = ByteArray(length)
            var totalRead = 0
            while (totalRead < length) {
                val n = delegate.read(buf, totalRead, length - totalRead)
                if (n == C.RESULT_END_OF_INPUT) break
                if (n > 0) totalRead += n
            }
            if (totalRead == length) buf else null
        } catch (_: IOException) {
            null
        } finally {
            runCatching { delegate.close() }
        }
    }

    private fun openMappedZipEntry(dataSpec: DataSpec): Long {
        val videoSize = detectionState.videoSize
        val logicalPos = dataSpec.position.coerceAtLeast(0L)
        if (videoSize > 0L) {
            if (logicalPos > videoSize) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            if (logicalPos == videoSize) {
                logicalRemaining = 0L
                delegateEof = true
                return 0L
            }
        }

        val remainingInEntry = if (videoSize > 0L) (videoSize - logicalPos).coerceAtLeast(0L) else C.LENGTH_UNSET.toLong()
        val logicalLen = when {
            remainingInEntry != C.LENGTH_UNSET.toLong() && dataSpec.length != C.LENGTH_UNSET.toLong() ->
                minOf(dataSpec.length, remainingInEntry)
            remainingInEntry != C.LENGTH_UNSET.toLong() -> remainingInEntry
            else -> dataSpec.length
        }

        // Preserve open-ended HTTP Range (`Range: bytes=X-`) when caller requested LENGTH_UNSET
        // while enforcing the exact video entry boundary locally via `logicalRemaining`.
        val mappedLength = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            C.LENGTH_UNSET.toLong()
        } else {
            logicalLen
        }

        val mappedSpec = dataSpec.buildUpon()
            .setPosition(detectionState.videoDataOffset + logicalPos)
            .setLength(mappedLength)
            .build()

        delegate.open(mappedSpec)
        logicalRemaining = logicalLen
        return logicalRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        if (passthroughMode || !zipActive) {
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

        if (logicalRemaining == 0L || delegateEof) return C.RESULT_END_OF_INPUT

        val maxToRead = if (logicalRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), logicalRemaining).toInt()
        }
        if (maxToRead <= 0) return C.RESULT_END_OF_INPUT

        val n = delegate.read(buffer, offset, maxToRead)
        if (n == C.RESULT_END_OF_INPUT) {
            delegateEof = true
            return C.RESULT_END_OF_INPUT
        }
        if (n > 0 && logicalRemaining != C.LENGTH_UNSET.toLong()) {
            logicalRemaining = (logicalRemaining - n).coerceAtLeast(0L)
        }
        return n
    }

    override fun getUri(): Uri? = delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val rawHeaders = delegate.responseHeaders
        if (!zipActive || rawHeaders.isEmpty()) return rawHeaders
        // Strip outer ZIP Content-Range / Content-Length so downstream wrappers (e.g. M2tsToTsDataSource)
        // use the exact unwrapped video entry size returned by open() instead of the outer archive size.
        return rawHeaders.filterKeys { key ->
            !key.equals("content-range", ignoreCase = true) &&
                !key.equals("content-length", ignoreCase = true)
        }
    }

    override fun close() {
        resetState()
        delegate.close()
    }

    private fun resetState() {
        passthroughPeekBuf = null
        passthroughPeekPos = 0
        passthroughPeekLen = 0
        delegateEof = false
        logicalRemaining = C.LENGTH_UNSET.toLong()
    }

    companion object {
        private const val ZIP_MAGIC_BYTES = 4
        internal const val EOCD_MIN_SIZE = 22
        internal const val ZIP64_LOCATOR_SIZE = 20
        internal const val ZIP64_EOCD_MIN_SIZE = 56
        internal const val LOCAL_FILE_HEADER_SIZE = 30
        internal const val CENTRAL_DIR_HEADER_SIZE = 46

        private const val MAX_TAIL_READ_BYTES = 65_557L // 22-byte EOCD + 65,535 max comment
        private const val MAX_CENTRAL_DIR_BYTES = 8L * 1024L * 1024L // 8 MB safety cap

        internal const val SIG_LOCAL_FILE_HEADER = 0x04034B50L
        internal const val SIG_CENTRAL_DIR_HEADER = 0x02014B50L
        internal const val SIG_EOCD = 0x06054B50L
        internal const val SIG_ZIP64_EOCD = 0x06064B50L
        internal const val SIG_ZIP64_LOCATOR = 0x07064B50L
        internal const val EXTRA_ID_ZIP64 = 0x0001
        internal const val UINT16_MAX = 0xFFFF
        internal const val UINT32_MAX = 0xFFFFFFFFL

        private const val FALLBACK_NON_TEXT_MIN_BYTES = 10L * 1024L * 1024L

        private val VIDEO_EXTENSIONS = setOf(
            "mkv", "mp4", "m4v", "m2ts", "mts", "ts", "avi", "mov",
            "webm", "mpg", "mpeg", "flv", "wmv", "vob", "ogv", "3gp"
        )

        private val NON_VIDEO_EXTENSIONS = setOf(
            "srt", "vtt", "ass", "ssa", "sub", "idx", "sup",
            "nfo", "txt", "md", "url", "sfv", "md5", "sha1",
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "ico",
            "exe", "bat", "sh", "zip", "rar", "7z", "tar", "gz", "iso"
        )

        private val SAMPLE_NAME_REGEX = Regex(
            pattern = "(^|[/\\\\._\\-\\s(\\[])(sample|trailer|preview|featurette|bonus|behind[._\\-\\s]?the[._\\-\\s]?scenes)([/\\\\._\\-\\s)\\]]|$)",
            option = RegexOption.IGNORE_CASE
        )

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

        internal fun isZipLocalHeaderMagic(buf: ByteArray, length: Int): Boolean {
            return length >= 4 &&
                buf[0] == 0x50.toByte() &&
                buf[1] == 0x4B.toByte() &&
                buf[2] == 0x03.toByte() &&
                buf[3] == 0x04.toByte()
        }

        internal fun findEocdOffset(buf: ByteArray, length: Int): Int {
            if (length < EOCD_MIN_SIZE) return -1
            val maxPos = length - EOCD_MIN_SIZE
            var fallbackPos = -1
            for (pos in maxPos downTo 0) {
                if (readUInt32LE(buf, pos) == SIG_EOCD) {
                    val commentLen = readUInt16LE(buf, pos + 20)
                    if (pos + EOCD_MIN_SIZE + commentLen == length) {
                        return pos
                    }
                    if (fallbackPos < 0 && pos + EOCD_MIN_SIZE + commentLen <= length) {
                        fallbackPos = pos
                    }
                }
            }
            return fallbackPos
        }

        internal fun resolveCentralDirectoryLocation(
            tailBuf: ByteArray,
            tailStart: Long,
            eocdPos: Int,
            readRange: (position: Long, length: Int) -> ByteArray?
        ): ZipCentralDirectoryLocation? {
            if (eocdPos < 0 || eocdPos + EOCD_MIN_SIZE > tailBuf.size) return null

            var totalEntries = readUInt16LE(tailBuf, eocdPos + 10).toLong()
            var cdSize = readUInt32LE(tailBuf, eocdPos + 12)
            var cdOffset = readUInt32LE(tailBuf, eocdPos + 16)

            val locatorPos = eocdPos - ZIP64_LOCATOR_SIZE
            val hasZip64Locator = locatorPos >= 0 &&
                readUInt32LE(tailBuf, locatorPos) == SIG_ZIP64_LOCATOR
            val needsZip64 = hasZip64Locator ||
                totalEntries == UINT16_MAX.toLong() ||
                cdSize == UINT32_MAX ||
                cdOffset == UINT32_MAX

            if (hasZip64Locator && needsZip64) {
                val zip64EocdOffset = readInt64LE(tailBuf, locatorPos + 8)
                if (zip64EocdOffset >= 0L) {
                    val z64Buf = if (zip64EocdOffset >= tailStart &&
                        zip64EocdOffset + ZIP64_EOCD_MIN_SIZE <= tailStart + tailBuf.size
                    ) {
                        val rel = (zip64EocdOffset - tailStart).toInt()
                        tailBuf.copyOfRange(rel, rel + ZIP64_EOCD_MIN_SIZE)
                    } else {
                        readRange(zip64EocdOffset, ZIP64_EOCD_MIN_SIZE)
                    }
                    if (z64Buf != null &&
                        z64Buf.size >= ZIP64_EOCD_MIN_SIZE &&
                        readUInt32LE(z64Buf, 0) == SIG_ZIP64_EOCD
                    ) {
                        val entries64 = readInt64LE(z64Buf, 32)
                        val size64 = readInt64LE(z64Buf, 40)
                        val offset64 = readInt64LE(z64Buf, 48)
                        if (entries64 >= 0L) totalEntries = entries64
                        if (size64 > 0L) cdSize = size64
                        if (offset64 >= 0L) cdOffset = offset64
                    }
                }
            }

            if (cdOffset < 0L || cdSize <= 0L) return null
            return ZipCentralDirectoryLocation(
                cdOffset = cdOffset,
                cdSize = cdSize,
                totalEntries = totalEntries
            )
        }

        internal fun parseCentralDirectoryEntries(
            cdBytes: ByteArray,
            expectedEntries: Long = Long.MAX_VALUE
        ): List<StoredZipEntry> {
            val entries = ArrayList<StoredZipEntry>()
            var pos = 0
            val limit = cdBytes.size
            val maxCount = expectedEntries.coerceIn(0L, 100_000L)

            while (pos + CENTRAL_DIR_HEADER_SIZE <= limit && entries.size < maxCount) {
                if (readUInt32LE(cdBytes, pos) != SIG_CENTRAL_DIR_HEADER) {
                    break
                }
                val flags = readUInt16LE(cdBytes, pos + 8)
                val method = readUInt16LE(cdBytes, pos + 10)
                val comp32 = readUInt32LE(cdBytes, pos + 20)
                val uncomp32 = readUInt32LE(cdBytes, pos + 24)
                val nameLen = readUInt16LE(cdBytes, pos + 28)
                val extraLen = readUInt16LE(cdBytes, pos + 30)
                val commentLen = readUInt16LE(cdBytes, pos + 32)
                val localOffset32 = readUInt32LE(cdBytes, pos + 42)

                val nameStart = pos + CENTRAL_DIR_HEADER_SIZE
                val extraStart = nameStart + nameLen
                val extraEnd = extraStart + extraLen
                val nextPos = extraEnd + commentLen
                if (nextPos > limit || nextPos <= pos) {
                    break
                }

                val fileName = String(cdBytes, nameStart, nameLen, Charsets.UTF_8)
                var uncompressedSize = uncomp32
                var compressedSize = comp32
                var localHeaderOffset = localOffset32

                if (extraLen >= 4 &&
                    (uncomp32 == UINT32_MAX || comp32 == UINT32_MAX || localOffset32 == UINT32_MAX)
                ) {
                    var cursor = extraStart
                    while (cursor + 4 <= extraEnd) {
                        val headerId = readUInt16LE(cdBytes, cursor)
                        val dataSize = readUInt16LE(cdBytes, cursor + 2)
                        val fieldStart = cursor + 4
                        val fieldEnd = (fieldStart + dataSize).coerceAtMost(extraEnd)
                        if (headerId == EXTRA_ID_ZIP64) {
                            var zPos = fieldStart
                            if (uncomp32 == UINT32_MAX && zPos + 8 <= fieldEnd) {
                                uncompressedSize = readInt64LE(cdBytes, zPos)
                                zPos += 8
                            }
                            if (comp32 == UINT32_MAX && zPos + 8 <= fieldEnd) {
                                compressedSize = readInt64LE(cdBytes, zPos)
                                zPos += 8
                            }
                            if (localOffset32 == UINT32_MAX && zPos + 8 <= fieldEnd) {
                                localHeaderOffset = readInt64LE(cdBytes, zPos)
                            }
                            break
                        }
                        cursor = fieldEnd
                    }
                }

                entries.add(
                    StoredZipEntry(
                        fileName = fileName,
                        compressionMethod = method,
                        flags = flags,
                        compressedSize = compressedSize,
                        uncompressedSize = uncompressedSize,
                        localHeaderOffset = localHeaderOffset
                    )
                )
                pos = nextPos
            }
            return entries
        }

        internal fun selectBestPlayableZipEntry(entries: List<StoredZipEntry>): StoredZipSelection {
            val candidates = entries.filter { entry ->
                !entry.isDirectory &&
                    entry.uncompressedSize > 0L &&
                    !entry.fileName.startsWith("__MACOSX/", ignoreCase = true) &&
                    !entry.fileName.substringAfterLast('/').startsWith("._")
            }
            if (candidates.isEmpty()) return StoredZipSelection.NotFound

            val videoCandidates = candidates.filter { isVideoFileName(it.fileName) }
            val playableVideos = videoCandidates.filter { entry ->
                !entry.isEncrypted &&
                    entry.isStored &&
                    (entry.compressedSize <= 0L || entry.compressedSize == entry.uncompressedSize)
            }
            if (playableVideos.isNotEmpty()) {
                val nonSamples = playableVideos.filterNot { isLikelySampleOrExtra(it.fileName) }
                val pool = if (nonSamples.isNotEmpty()) nonSamples else playableVideos
                return StoredZipSelection.Playable(pool.maxBy { it.uncompressedSize })
            }

            // If video entries exist inside the ZIP but are encrypted or compressed (e.g. Deflate), report clearly.
            val largestBlockedVideo = videoCandidates.maxByOrNull { it.uncompressedSize }
            if (largestBlockedVideo != null) {
                val reason = when {
                    largestBlockedVideo.isEncrypted ->
                        "This ZIP archive is password-protected / encrypted and cannot be streamed."
                    largestBlockedVideo.compressionMethod == StoredZipEntry.COMPRESSION_DEFLATE ->
                        "This ZIP archive is compressed (Deflate) — only uncompressed (Stored) ZIP archives can be streamed."
                    else ->
                        "This ZIP archive uses compression method ${largestBlockedVideo.compressionMethod} — only uncompressed (Stored) ZIP archives can be streamed."
                }
                return StoredZipSelection.Unsupported(reason)
            }

            // Fallback for single-video Debrid ZIPs with extensionless or uncommon media filenames.
            val storedLargeFallback = candidates
                .filter { entry ->
                    !entry.isEncrypted &&
                        entry.isStored &&
                        entry.uncompressedSize >= FALLBACK_NON_TEXT_MIN_BYTES &&
                        !isKnownNonVideoFileName(entry.fileName) &&
                        (entry.compressedSize <= 0L || entry.compressedSize == entry.uncompressedSize)
                }
                .maxByOrNull { it.uncompressedSize }
            if (storedLargeFallback != null) {
                return StoredZipSelection.Playable(storedLargeFallback)
            }

            val compressedFallback = candidates
                .filter { it.uncompressedSize >= FALLBACK_NON_TEXT_MIN_BYTES && !isKnownNonVideoFileName(it.fileName) }
                .maxByOrNull { it.uncompressedSize }
            if (compressedFallback != null) {
                val reason = if (compressedFallback.isEncrypted) {
                    "This ZIP archive is encrypted and cannot be streamed."
                } else {
                    "This ZIP archive is compressed (method ${compressedFallback.compressionMethod}) — only uncompressed (Stored) ZIP archives can be streamed."
                }
                return StoredZipSelection.Unsupported(reason)
            }

            return StoredZipSelection.NotFound
        }

        internal fun computeLocalFileDataOffset(localHeaderOffset: Long, localHeaderBytes: ByteArray): Long? {
            if (localHeaderOffset < 0L || localHeaderBytes.size < LOCAL_FILE_HEADER_SIZE) return null
            if (readUInt32LE(localHeaderBytes, 0) != SIG_LOCAL_FILE_HEADER) return null
            val nameLen = readUInt16LE(localHeaderBytes, 26)
            val extraLen = readUInt16LE(localHeaderBytes, 28)
            return localHeaderOffset + LOCAL_FILE_HEADER_SIZE.toLong() + nameLen.toLong() + extraLen.toLong()
        }

        private fun isVideoFileName(fileName: String): Boolean {
            val base = fileName.substringAfterLast('/').substringAfterLast('\\')
            val ext = base.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
            return ext in VIDEO_EXTENSIONS
        }

        private fun isKnownNonVideoFileName(fileName: String): Boolean {
            val base = fileName.substringAfterLast('/').substringAfterLast('\\')
            val ext = base.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
            return ext in NON_VIDEO_EXTENSIONS
        }

        private fun isLikelySampleOrExtra(fileName: String): Boolean =
            SAMPLE_NAME_REGEX.containsMatchIn(fileName)

        internal fun readUInt16LE(buf: ByteArray, offset: Int): Int {
            return (buf[offset].toInt() and 0xFF) or
                ((buf[offset + 1].toInt() and 0xFF) shl 8)
        }

        internal fun readUInt32LE(buf: ByteArray, offset: Int): Long {
            return (buf[offset].toLong() and 0xFFL) or
                ((buf[offset + 1].toLong() and 0xFFL) shl 8) or
                ((buf[offset + 2].toLong() and 0xFFL) shl 16) or
                ((buf[offset + 3].toLong() and 0xFFL) shl 24)
        }

        internal fun readInt64LE(buf: ByteArray, offset: Int): Long {
            return (buf[offset].toLong() and 0xFFL) or
                ((buf[offset + 1].toLong() and 0xFFL) shl 8) or
                ((buf[offset + 2].toLong() and 0xFFL) shl 16) or
                ((buf[offset + 3].toLong() and 0xFFL) shl 24) or
                ((buf[offset + 4].toLong() and 0xFFL) shl 32) or
                ((buf[offset + 5].toLong() and 0xFFL) shl 40) or
                ((buf[offset + 6].toLong() and 0xFFL) shl 48) or
                ((buf[offset + 7].toLong() and 0xFFL) shl 56)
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
