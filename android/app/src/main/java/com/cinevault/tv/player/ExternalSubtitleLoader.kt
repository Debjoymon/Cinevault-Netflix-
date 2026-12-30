package com.cinevault.tv.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.SubtitleTrackItem
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

@OptIn(UnstableApi::class)
internal object ExternalSubtitleLoader {
    const val EXT_SUB_TRACK_ID_PREFIX = "cinevault_ext:"
    private const val MAX_SUBTITLE_DOWNLOAD_BYTES = 5 * 1024 * 1024

    fun inferExternalSubtitleMime(sub: SubtitleTrackItem): String {
        val hint = sub.formatHint?.lowercase(Locale.US)
        val lower = "${sub.url.substringBefore('?')} ${sub.label.orEmpty()}".lowercase(Locale.US)
        return when {
            hint == "vtt" || lower.contains(".vtt") -> MimeTypes.TEXT_VTT
            hint == "ass" || hint == "ssa" || lower.contains(".ass") || lower.contains(".ssa") -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    fun buildTrackLabel(externalSub: SubtitleTrackItem): String =
        "${SubtitleLanguageHelper.displayName(externalSub.language)} (${externalSub.addonName})"

    fun buildSubtitleConfiguration(
        externalSub: SubtitleTrackItem,
        cachedId: String?,
        cachedUri: String?,
        cachedMime: String?
    ): MediaItem.SubtitleConfiguration? {
        val matchingCachedUri = cachedUri?.takeIf { cached ->
            cachedId == externalSub.id &&
                (!cached.startsWith("file:") || runCatching {
                    Uri.parse(cached).path?.let { File(it).exists() } == true
                }.getOrDefault(false))
        }
        val hasMatchingCache = matchingCachedUri != null
        val isRawZipUrl = !hasMatchingCache &&
            externalSub.url.lowercase(Locale.US).substringBefore('?').endsWith(".zip")
        if (isRawZipUrl) return null

        val targetUri = matchingCachedUri ?: externalSub.url
        val mimeType = if (hasMatchingCache && cachedMime != null) {
            cachedMime
        } else {
            inferExternalSubtitleMime(externalSub)
        }
        val normLang = SubtitleLanguageHelper.normalizeCode(externalSub.language)
            ?: externalSub.language.lowercase(Locale.US)
        val subLabel = buildTrackLabel(externalSub)
        return MediaItem.SubtitleConfiguration.Builder(Uri.parse(targetUri))
            .setId("$EXT_SUB_TRACK_ID_PREFIX${externalSub.id}")
            .setMimeType(mimeType)
            .setLanguage(normLang)
            .setLabel(subLabel)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    fun resolveAndCache(appContext: Context, sub: SubtitleTrackItem): Pair<String, String> {
        val httpClient = CineVaultApplication.instance.baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder()
            .url(sub.url)
            .header("User-Agent", "CineVaultTV/1.0")
            .build()

        val (rawBytes, contentType, contentDisp) = httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("HTTP ${res.code}")
            }
            val body = res.body ?: throw IOException("Empty subtitle file")
            val bytes = readBytesLimited(body.byteStream(), MAX_SUBTITLE_DOWNLOAD_BYTES)
            if (bytes.isEmpty()) throw IOException("Empty subtitle file")
            Triple(
                bytes,
                res.header("Content-Type")?.lowercase(Locale.US).orEmpty(),
                res.header("Content-Disposition")?.lowercase(Locale.US).orEmpty()
            )
        }

        var payloadBytes = rawBytes
        var extractedEntryName = ""
        if (rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte() &&
            rawBytes[2] == 0x03.toByte() &&
            rawBytes[3] == 0x04.toByte()
        ) {
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var bestBytes: ByteArray? = null
                var bestName = ""
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val nameLower = entry.name.lowercase(Locale.US)
                        if (nameLower.endsWith(".ass") ||
                            nameLower.endsWith(".ssa") ||
                            nameLower.endsWith(".vtt") ||
                            nameLower.endsWith(".srt")
                        ) {
                            bestBytes = readBytesLimited(zis, MAX_SUBTITLE_DOWNLOAD_BYTES)
                            bestName = nameLower
                            break
                        } else if (bestBytes == null) {
                            bestBytes = readBytesLimited(zis, MAX_SUBTITLE_DOWNLOAD_BYTES)
                            bestName = nameLower
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                if (bestBytes != null && bestBytes.isNotEmpty()) {
                    payloadBytes = bestBytes
                    extractedEntryName = bestName
                }
            }
        }

        val headSample = payloadBytes.copyOfRange(0, minOf(payloadBytes.size, 1024))
            .toString(Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val hints = "$extractedEntryName $contentType $contentDisp ${sub.formatHint.orEmpty()} ${sub.url}".lowercase(Locale.US)
        val (ext, mimeType) = when {
            headSample.startsWith("WEBVTT", ignoreCase = true) ||
                hints.contains("text/vtt") ||
                hints.contains(".vtt") -> "vtt" to MimeTypes.TEXT_VTT
            headSample.contains("[Script Info]", ignoreCase = true) ||
                headSample.contains("[V4+ Styles]", ignoreCase = true) ||
                hints.contains("text/x-ssa") ||
                hints.contains(".ass") ||
                hints.contains(".ssa") -> "ass" to MimeTypes.TEXT_SSA
            else -> "srt" to MimeTypes.APPLICATION_SUBRIP
        }

        val cacheDir = File(appContext.cacheDir, "cinevault_ext_subs").apply { mkdirs() }
        cacheDir.listFiles()?.let { files ->
            if (files.size > 16) {
                files.sortedBy { it.lastModified() }.dropLast(12).forEach { runCatching { it.delete() } }
            }
        }
        val fileKey = UUID.nameUUIDFromBytes(sub.url.toByteArray()).toString()
        val outFile = File(cacheDir, "$fileKey.$ext")
        outFile.writeBytes(payloadBytes)
        return Uri.fromFile(outFile).toString() to mimeType
    }

    private fun readBytesLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IOException("Subtitle file too large")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
