package com.cinevault.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import java.util.Locale

internal data class TrackDisplayInfo(
    val displayName: String,
    val languageName: String,
    val detailBadge: String?
)

@OptIn(UnstableApi::class)
internal object ExoTrackMetadataHelper {

    fun buildTrackInfo(
        fmt: Format,
        fallback: String,
        isAudio: Boolean,
        isSupported: Boolean = true
    ): TrackDisplayInfo {
        val langCode = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
        val resolvedLang = langCode?.let { code ->
            Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
                ?: code.uppercase(Locale.US)
        }

        val rawLabel = fmt.label?.takeIf { it.isNotBlank() }
        val languageName = resolvedLang ?: rawLabel ?: fallback

        if (isAudio) {
            val baseLang = resolvedLang ?: rawLabel ?: "Unknown"
            val codecLabel = audioCodecLabel(fmt.sampleMimeType)
            val channelLabel = audioChannelLayoutLabel(fmt.channelCount)
            val formatSummary = listOfNotNull(codecLabel, channelLabel).joinToString(" ")
            val displayName = if (formatSummary.isNotEmpty()) "$baseLang · $formatSummary" else baseLang

            val badges = mutableListOf<String>()
            if (rawLabel != null &&
                !rawLabel.equals(baseLang, ignoreCase = true) &&
                !rawLabel.equals(formatSummary, ignoreCase = true)
            ) {
                badges.add(rawLabel)
            }
            if (fmt.bitrate > 0) {
                badges.add("${fmt.bitrate / 1000} kbps")
            }
            if ((fmt.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0 &&
                (rawLabel == null || !rawLabel.contains("commentary", ignoreCase = true))
            ) {
                badges.add("Commentary")
            }
            if ((fmt.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO) != 0 &&
                (rawLabel == null || !rawLabel.contains("description", ignoreCase = true))
            ) {
                badges.add("Audio Description")
            }
            if ((fmt.roleFlags and C.ROLE_FLAG_DUB) != 0 &&
                (rawLabel == null || !rawLabel.contains("dub", ignoreCase = true))
            ) {
                badges.add("Dub")
            }
            if (!isSupported) {
                badges.add("Unsupported")
            }
            return TrackDisplayInfo(
                displayName = displayName,
                languageName = languageName,
                detailBadge = badges.takeIf { it.isNotEmpty() }?.joinToString(" · ")
            )
        }

        val displayName = when {
            rawLabel != null && resolvedLang != null && !rawLabel.equals(resolvedLang, ignoreCase = true) ->
                "$resolvedLang · $rawLabel"
            rawLabel != null -> rawLabel
            resolvedLang != null -> resolvedLang
            else -> fallback
        }

        val badges = mutableListOf<String>()
        subtitleCodecLabel(fmt.sampleMimeType)?.let { badges.add(it) }
        if ((fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) {
            badges.add("Forced")
        }
        if ((fmt.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND)) != 0) {
            badges.add("SDH")
        }
        if ((fmt.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0) {
            badges.add("Commentary")
        }

        return TrackDisplayInfo(
            displayName = displayName,
            languageName = languageName,
            detailBadge = badges.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        )
    }

    fun audioCodecLabel(mime: String?): String? = when (mime) {
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_AC3 -> "AC-3"
        MimeTypes.AUDIO_E_AC3 -> "E-AC-3"
        MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3 Atmos"
        MimeTypes.AUDIO_DTS -> "DTS"
        MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
        MimeTypes.AUDIO_DTS_EXPRESS -> "DTS Express"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        MimeTypes.AUDIO_MPEG -> "MP3"
        MimeTypes.AUDIO_VORBIS -> "Vorbis"
        MimeTypes.AUDIO_RAW -> "PCM"
        null -> null
        else -> when {
            mime.contains("dts.uhd", ignoreCase = true) -> "DTS:X"
            mime.startsWith("audio/") -> mime.removePrefix("audio/").uppercase(Locale.US)
            else -> mime.uppercase(Locale.US)
        }
    }

    fun audioChannelLayoutLabel(channelCount: Int): String? = when {
        channelCount <= 0 -> null
        channelCount == 1 -> "Mono"
        channelCount == 2 -> "Stereo"
        channelCount == 3 -> "2.1"
        channelCount == 6 -> "5.1"
        channelCount == 7 -> "6.1"
        channelCount == 8 -> "7.1"
        else -> "${channelCount}ch"
    }

    fun subtitleCodecLabel(mime: String?): String? = when (mime) {
        MimeTypes.APPLICATION_SUBRIP -> "SRT"
        MimeTypes.TEXT_VTT -> "VTT"
        MimeTypes.TEXT_SSA -> "ASS/SSA"
        MimeTypes.APPLICATION_PGS -> "PGS"
        MimeTypes.APPLICATION_CEA608, MimeTypes.APPLICATION_CEA708 -> "CC"
        else -> null
    }

    fun formatVideoBitrate(bps: Long): String {
        return if (bps >= 1_000_000L) {
            val mbps = bps / 1_000_000.0
            if (mbps >= 100.0) {
                String.format(Locale.US, "%.0f Mbps", mbps)
            } else {
                String.format(Locale.US, "%.1f Mbps", mbps)
            }
        } else {
            "${bps / 1_000L} kbps"
        }
    }

    fun resolveEstimatedVideoBitrateBps(
        totalBytes: Long,
        durationMs: Long,
        selectedAudioBitrateBps: Long
    ): Long {
        if (totalBytes <= 0L || durationMs <= 10_000L) return 0L
        val overallBps = ((totalBytes.toDouble() * 8.0) / (durationMs / 1000.0)).toLong()
        if (overallBps !in 100_000L..350_000_000L) return 0L
        val estimatedVideoBps = if (selectedAudioBitrateBps in 1L..(overallBps / 2L)) {
            overallBps - selectedAudioBitrateBps
        } else {
            overallBps
        }
        return if (estimatedVideoBps in 100_000L..350_000_000L) estimatedVideoBps else 0L
    }

    fun buildPlaybackTechBadges(
        selectedVideoFormat: Format?,
        videoBitrateBps: Long,
        selectedAudioBadge: String?
    ): List<String> {
        val techBadges = ArrayList<String>(5)
        selectedVideoFormat?.let { vFmt ->
            val w = vFmt.width
            val h = vFmt.height
            when {
                w >= 3200 || h >= 1800 -> techBadges.add("4K")
                w >= 1800 || h >= 1000 -> techBadges.add("1080p")
                w >= 1200 || h >= 680 -> techBadges.add("720p")
                h > 0 -> techBadges.add("${h}p")
            }
            val mime = vFmt.sampleMimeType.orEmpty().lowercase(Locale.US)
            val codecs = vFmt.codecs.orEmpty().lowercase(Locale.US)
            val transfer = vFmt.colorInfo?.colorTransfer
            when {
                mime == MimeTypes.VIDEO_DOLBY_VISION ||
                    codecs.startsWith("dvhe") ||
                    codecs.startsWith("dvh1") ||
                    codecs.startsWith("dav1") ->
                    techBadges.add("Dolby Vision")
                transfer == C.COLOR_TRANSFER_ST2084 ->
                    techBadges.add("HDR10")
                transfer == C.COLOR_TRANSFER_HLG ->
                    techBadges.add("HLG")
            }
            when (mime) {
                MimeTypes.VIDEO_AV1 -> techBadges.add("AV1")
                MimeTypes.VIDEO_H265 -> if ("Dolby Vision" !in techBadges) techBadges.add("HEVC")
            }
        }
        if (videoBitrateBps > 0L) {
            techBadges.add(formatVideoBitrate(videoBitrateBps))
        }
        selectedAudioBadge?.takeIf { it.isNotBlank() }?.let { audBadge ->
            techBadges.add(audBadge)
        }
        return techBadges
    }

    fun inferStreamMimeFromUrl(url: String): String? {
        val pathLower = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return when {
            pathLower.endsWith(".m3u8") || pathLower.endsWith(".m3u") -> MimeTypes.APPLICATION_M3U8
            pathLower.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    fun formatCauseDetail(cause: Throwable?, outerMessage: String?): String? {
        var current = cause
        var depth = 0
        while (current != null && depth < 3) {
            val cls = current.javaClass.simpleName.takeIf { it.isNotBlank() }
            val msg = current.localizedMessage?.takeIf {
                it.isNotBlank() && !it.equals(outerMessage, ignoreCase = true)
            }
            if (msg != null) {
                return if (cls != null) "$cls: $msg" else msg
            }
            if (current.cause == null && cls != null) {
                return cls
            }
            current = current.cause
            depth += 1
        }
        return null
    }

    fun buildContainerUnsupportedMessage(probe: StreamProbeResult?, fallbackMsg: String): String {
        if (probe == null) return fallbackMsg
        return when {
            probe.statusCode >= 400 ->
                "Source returned HTTP ${probe.statusCode}."
            probe.looksLikeHtml ->
                "This source returned a web page instead of video."
            probe.isBinaryData ->
                "Unsupported or unreadable binary stream format."
            probe.textSnippet != null ->
                "This source returned text instead of video: \"${probe.textSnippet}\"."
            probe.detectedMimeType != null ->
                "Stream manifest (${probe.contentType ?: probe.detectedMimeType}) could not be parsed."
            !probe.contentType.isNullOrBlank() ->
                "Unsupported video format (${probe.contentType})."
            else ->
                "Unsupported or unreadable stream format."
        }
    }

    fun formatPlaybackErrorMessage(error: PlaybackException): String {
        val causeDetail = formatCauseDetail(error.cause, error.localizedMessage)
        val detail = causeDetail
            ?: error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "ExoPlayer could not open this stream."
        return "${error.errorCodeName}: $detail"
    }
}
