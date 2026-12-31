package com.cinevault.tv.player

import com.cinevault.tv.model.SubtitleTrackItem
import java.net.URLDecoder
import java.util.Locale

/**
 * Pure-Kotlin helper for extracting readable subtitle file/release names from Stremio
 * subtitle addon metadata or URLs and formatting Track Picker display lines.
 */
object SubtitleDisplayHelper {
    private val SUBTITLE_EXT_REGEX = Regex("\\.(srt|vtt|ass|ssa|sub|sbv|dfxp|ttml)(\\b|$)", RegexOption.IGNORE_CASE)
    private val RELEASE_HINT_REGEX = Regex(
        "(2160p|1080p|720p|480p|web[-.\\s]?dl|webrip|bluray|bdrip|remux|hdtv|x264|x265|h\\.?264|h\\.?265|hevc|av1|aac|ddp|dts|atmos|s\\d{1,2}e\\d{1,2}|sdh|forced|hi\\b)",
        RegexOption.IGNORE_CASE
    )
    private val OPAQUE_ID_REGEX = Regex("^[0-9a-fA-F_-]{6,}$")
    private val GENERIC_SEGMENTS = setOf(
        "sub", "subs", "subtitle", "subtitles", "download", "file", "files",
        "get", "fetch", "raw", "stream", "index", "srt", "vtt", "ass", "ssa", "default", "caption", "captions"
    )
    private val QUERY_FILENAME_KEYS = setOf(
        "filename", "file_name", "file", "name", "title", "sub", "subtitle", "release", "release_name", "f"
    )

    fun extractSubtitleFileName(
        explicitCandidates: List<String?>,
        url: String?,
        rawId: String? = null,
        language: String? = null,
        addonName: String? = null
    ): String? {
        for (raw in explicitCandidates) {
            cleanCandidate(raw, language, addonName)?.let { return it }
        }
        extractFromUrl(url, language, addonName)?.let { return it }
        extractFromRawId(rawId, language, addonName)?.let { return it }
        return null
    }

    fun buildExternalSubtitleDetail(
        sub: SubtitleTrackItem,
        isPreferred: Boolean
    ): String {
        val fileName = sub.fileName?.takeIf { it.isNotBlank() }
            ?: sub.label?.takeIf { it.isNotBlank() }
            ?: extractFromUrl(sub.url, sub.language, sub.addonName)

        val metaParts = buildList {
            if (isPreferred) add("Preferred")
            if (sub.addonName.isNotBlank()) add(sub.addonName)
            val fmt = sub.formatHint?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
            if (fmt != null && (fileName == null || !fileName.endsWith(".$fmt", ignoreCase = true))) {
                add(fmt)
            }
        }
        val metaLine = metaParts.joinToString(" · ")
        return when {
            !fileName.isNullOrBlank() && metaLine.isNotEmpty() -> "$fileName\n$metaLine"
            !fileName.isNullOrBlank() -> fileName
            else -> metaLine
        }
    }

    private fun extractFromUrl(
        url: String?,
        language: String?,
        addonName: String?
    ): String? {
        if (url.isNullOrBlank()) return null

        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isNotBlank()) {
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val key = pair.substring(0, eq).trim().lowercase(Locale.US)
                if (key in QUERY_FILENAME_KEYS) {
                    val value = decodeUrlSafely(pair.substring(eq + 1))
                    cleanCandidate(value, language, addonName)?.let { return it }
                }
            }
        }

        val path = url.substringBefore('?').substringBefore('#')
        val lastSegment = decodeUrlSafely(path.substringAfterLast('/'))
        if (lastSegment.isNotBlank()) {
            val cleaned = cleanCandidate(lastSegment, language, addonName)
            if (cleaned != null) {
                val stem = cleaned.substringBeforeLast('.')
                val looksOpaque = OPAQUE_ID_REGEX.matches(stem) && !RELEASE_HINT_REGEX.containsMatchIn(cleaned)
                if (!looksOpaque) {
                    return cleaned
                }
            }
        }
        return null
    }

    private fun extractFromRawId(
        rawId: String?,
        language: String?,
        addonName: String?
    ): String? {
        val cleaned = cleanCandidate(rawId, language, addonName) ?: return null
        if (SUBTITLE_EXT_REGEX.containsMatchIn(cleaned) || RELEASE_HINT_REGEX.containsMatchIn(cleaned)) {
            return cleaned
        }
        return null
    }

    private fun cleanCandidate(
        raw: String?,
        language: String?,
        addonName: String?
    ): String? {
        if (raw.isNullOrBlank()) return null
        val tail = raw.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        if (tail.length < 2) return null

        val lower = tail.lowercase(Locale.US)
        if (lower in GENERIC_SEGMENTS) return null
        if (!addonName.isNullOrBlank() && lower == addonName.trim().lowercase(Locale.US)) return null
        if (!language.isNullOrBlank()) {
            val rawLangLower = language.trim().lowercase(Locale.US)
            val resolvedLangLower = SubtitleLanguageHelper.displayName(language).trim().lowercase(Locale.US)
            if (lower == rawLangLower || lower == resolvedLangLower) return null
        }
        val stem = tail.substringBeforeLast('.')
        if (OPAQUE_ID_REGEX.matches(tail) || (tail.contains('.') && OPAQUE_ID_REGEX.matches(stem) && !RELEASE_HINT_REGEX.containsMatchIn(tail))) {
            return null
        }
        return tail
    }

    private fun decodeUrlSafely(raw: String): String {
        var current = raw
        repeat(2) {
            val next = runCatching { URLDecoder.decode(current, "UTF-8") }.getOrDefault(current)
            if (next == current) return current
            current = next
        }
        return current
    }
}
