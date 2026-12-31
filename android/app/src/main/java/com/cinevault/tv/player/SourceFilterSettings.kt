package com.cinevault.tv.player

import android.content.Context
import androidx.compose.runtime.Immutable
import com.cinevault.tv.model.ParsedStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.util.Locale

enum class SourceExcludeTag(
    val prefKey: String,
    val label: String,
    val group: String
) {
    DV("dv", "Dolby Vision (DV)", "HDR"),
    HDR10_PLUS("hdr10plus", "HDR10+", "HDR"),
    HDR10("hdr10", "HDR10", "HDR"),
    HDR("hdr", "HDR", "HDR"),
    RES_4K("4k", "4K / 2160p", "Resolution"),
    RES_1080P("1080p", "1080p", "Resolution"),
    RES_720P("720p", "720p", "Resolution"),
    RES_480P("480p", "480p", "Resolution"),
    AV1("av1", "AV1", "Codec"),
    HEVC("hevc", "HEVC / x265", "Codec"),
    REMUX("remux", "Remux", "Codec"),
    CAM("cam", "CAM / TS", "Codec");

    companion object {
        fun fromPrefKey(key: String): SourceExcludeTag? =
            entries.firstOrNull { it.prefKey == key.trim().lowercase(Locale.US) }
    }
}

enum class SourceSortPriority(
    val prefValue: String,
    val label: String,
    val description: String
) {
    BIGGEST_SIZE(
        prefValue = "biggest_size",
        label = "Largest file first",
        description = "Puts the largest file size first across all matching sources, then preferred audio language."
    ),
    HIGHEST_QUALITY(
        prefValue = "highest_quality",
        label = "Highest resolution first",
        description = "Sorts 4K → 1080p → 720p → 480p first, then largest file size, then preferred audio language."
    ),
    SMALLEST_SIZE(
        prefValue = "smallest_size",
        label = "Smallest file first",
        description = "Puts the smallest file size first across all matching sources, then preferred audio language."
    );

    companion object {
        fun fromPref(value: String?): SourceSortPriority =
            entries.firstOrNull { it.prefValue == value } ?: BIGGEST_SIZE
    }
}

val SOURCE_LANGUAGE_OPTIONS = listOf(
    "English",
    "Hindi",
    "Dual Audio",
    "Multi",
    "Japanese",
    "Korean",
    "Tamil",
    "Telugu",
    "Spanish",
    "French"
)

@Immutable
data class SourceFilterConfig(
    val excludedTags: Set<SourceExcludeTag> = emptySet(),
    val excludedSources: Set<String> = emptySet(),
    val preferredLanguages: List<String> = emptyList(),
    val sortPriority: SourceSortPriority = SourceSortPriority.BIGGEST_SIZE,
    val preloadSourcesOnDetail: Boolean = true,
    val hideUnknownFormatSources: Boolean = true
)

@Immutable
data class FilteredSourcesResult(
    val matched: List<ParsedStream>,
    val excludedCount: Int
)

class SourceFilterStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<SourceFilterConfig> = _config.asStateFlow()

    private fun loadConfig(): SourceFilterConfig {
        val rawExcluded = prefs.getString(KEY_EXCLUDED_TAGS, "").orEmpty()
        val excluded = rawExcluded.split(",")
            .mapNotNull { SourceExcludeTag.fromPrefKey(it) }
            .toSet()

        val rawExcludedSources = prefs.getString(KEY_EXCLUDED_SOURCES, "").orEmpty()
        val excludedSources = rawExcludedSources.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val rawLangs = prefs.getString(KEY_PREFERRED_LANGS, "").orEmpty()
        val langs = rawLangs.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it in SOURCE_LANGUAGE_OPTIONS }
            .distinct()

        val sortPriority = SourceSortPriority.fromPref(prefs.getString(KEY_SORT_PRIORITY, null))
        val preloadOnDetail = prefs.getBoolean(KEY_PRELOAD_SOURCES_ON_DETAIL, true)
        val hideUnknownFormats = prefs.getBoolean(KEY_HIDE_UNKNOWN_FORMAT_SOURCES, true)

        return SourceFilterConfig(
            excludedTags = excluded,
            excludedSources = excludedSources,
            preferredLanguages = langs,
            sortPriority = sortPriority,
            preloadSourcesOnDetail = preloadOnDetail,
            hideUnknownFormatSources = hideUnknownFormats
        )
    }

    private fun update(transform: (SourceFilterConfig) -> SourceFilterConfig) {
        val next = transform(_config.value)
        if (next == _config.value) return
        _config.value = next
        prefs.edit()
            .putString(KEY_EXCLUDED_TAGS, next.excludedTags.joinToString(",") { it.prefKey })
            .putString(KEY_EXCLUDED_SOURCES, next.excludedSources.joinToString("\n"))
            .putString(KEY_PREFERRED_LANGS, next.preferredLanguages.joinToString(","))
            .putString(KEY_SORT_PRIORITY, next.sortPriority.prefValue)
            .putBoolean(KEY_PRELOAD_SOURCES_ON_DETAIL, next.preloadSourcesOnDetail)
            .putBoolean(KEY_HIDE_UNKNOWN_FORMAT_SOURCES, next.hideUnknownFormatSources)
            .apply()
    }

    fun toggleExcludedTag(tag: SourceExcludeTag) {
        update { cur ->
            val updated = cur.excludedTags.toMutableSet()
            if (!updated.add(tag)) updated.remove(tag)
            cur.copy(excludedTags = updated)
        }
    }

    fun clearExcludedTags() {
        update { it.copy(excludedTags = emptySet()) }
    }

    fun toggleExcludedSource(sourceName: String) {
        val clean = sourceName.trim()
        if (clean.isEmpty()) return
        update { cur ->
            val updated = cur.excludedSources.toMutableSet()
            val existing = updated.firstOrNull { it.equals(clean, ignoreCase = true) }
            if (existing != null) {
                updated.remove(existing)
            } else {
                updated.add(clean)
            }
            cur.copy(excludedSources = updated)
        }
    }

    fun clearExcludedSources() {
        update { it.copy(excludedSources = emptySet()) }
    }

    fun togglePreferredLanguage(language: String) {
        update { cur ->
            val updated = cur.preferredLanguages.toMutableList()
            if (updated.contains(language)) {
                updated.remove(language)
            } else {
                updated.add(language)
            }
            cur.copy(preferredLanguages = updated)
        }
    }

    fun clearPreferredLanguages() {
        update { it.copy(preferredLanguages = emptyList()) }
    }

    fun setSortPriority(priority: SourceSortPriority) {
        update { it.copy(sortPriority = priority) }
    }

    fun setPreloadSourcesOnDetail(enabled: Boolean) {
        update { it.copy(preloadSourcesOnDetail = enabled) }
    }

    fun setHideUnknownFormatSources(enabled: Boolean) {
        update { it.copy(hideUnknownFormatSources = enabled) }
    }

    fun resetAll() {
        update { SourceFilterConfig() }
    }

    companion object {
        private const val PREFS_NAME = "cinevault_source_filter_prefs"
        private const val KEY_EXCLUDED_TAGS = "excluded_tags"
        private const val KEY_EXCLUDED_SOURCES = "excluded_sources"
        private const val KEY_PREFERRED_LANGS = "preferred_languages"
        private const val KEY_SORT_PRIORITY = "sort_priority"
        private const val KEY_PRELOAD_SOURCES_ON_DETAIL = "preload_sources_on_detail"
        private const val KEY_HIDE_UNKNOWN_FORMAT_SOURCES = "hide_unknown_format_sources"
    }
}

object SourceFilterEngine {
    private val DV_REGEX = Regex("(?<![a-z0-9])(?:dv|dovi|dolby[ ._-]*vision|dolbyvision|dolby\\.v)(?![a-z0-9])")
    private val HDR10_PLUS_REGEX = Regex("(?<![a-z0-9])hdr[ ._-]*10\\s*(?:\\+|plus)(?![a-z0-9])")
    private val HDR10_REGEX = Regex("(?<![a-z0-9])hdr[ ._-]*10(?![a-z0-9+])")
    private val HDR_ANY_REGEX = Regex("(?<![a-z0-9])(?:hdr(?:[ ._-]*10(?:\\+|plus)?)?|hlg)(?![a-z0-9])")

    private val RES_4K_REGEX = Regex("(?<![a-z0-9])(?:2160p|4k|uhd)(?![a-z0-9])")
    private val RES_1080P_REGEX = Regex("(?<![a-z0-9])1080[pi]?(?![a-z0-9])")
    private val RES_720P_REGEX = Regex("(?<![a-z0-9])720p(?![a-z0-9])")
    private val RES_480P_REGEX = Regex("(?<![a-z0-9])(?:480p|576p|sd)(?![a-z0-9])")

    private val AV1_REGEX = Regex("(?<![a-z0-9])av1(?![a-z0-9])")
    private val HEVC_REGEX = Regex("(?<![a-z0-9])(?:hevc|h[ ._-]?265|x265)(?![a-z0-9])")
    private val REMUX_REGEX = Regex("(?<![a-z0-9])(?:remux|bdremux)(?![a-z0-9])")
    private val CAM_REGEX = Regex("(?<![a-z0-9])(?:cam|camrip|hdcam|hdts|telesync|telecine|tsrip)(?![a-z0-9])")

    // Hard-blocked archive, Blu-ray/DVD disc, and unsupported non-ExoPlayer container extensions anywhere in URL/metadata.
    private val HARD_BLOCKED_CONTAINER_EXT_REGEX = Regex(
        pattern = "\\.(?:zip|rar|7z|tar|gz|tgz|bz2|xz|iso|m2ts|mts|bdmv|mpls|clpi|ssif|vob|ifo|bup|wmv|asf|rmvb|mpg|mpeg|m2v|ogv|ogm|divx|f4v|swf|wtv|mxf|par2|nzb|torrent)(?![a-z0-9])",
        option = RegexOption.IGNORE_CASE
    )
    // Non-video file extensions rejected when they are the actual file extension at the end of a URL/filename.
    private val NON_VIDEO_END_EXT_REGEX = Regex(
        pattern = "\\.(?:nfo|txt|md|srt|vtt|ass|ssa|sub|idx|sup|jpg|jpeg|png|webp|gif|bmp|pdf|exe|apk|dmg|mp3|flac|wav|aac|m4a|ogg|opus|ac3|dts|eac3|sfv|md5|sha1|url|html|htm|json|xml|img|bin|nrg|mdf|cab|cue|rm|dat|dvr-ms|m3u|pls|part|tmp|bak|log|ini|cfg|msi|pkg|deb|rpm)$",
        option = RegexOption.IGNORE_CASE
    )
    // Stricter metadata-line check excluding audio/subtitle release tokens (aac, flac, opus, sub, ac3, dts)
    // so extensionless torrent names like "Movie.2024.1080p.WEB-DL.AAC" or "Movie.2024.Multi.Sub" are kept.
    private val META_LINE_NON_VIDEO_END_EXT_REGEX = Regex(
        pattern = "\\.(?:nfo|txt|md|srt|vtt|ass|ssa|idx|sup|jpg|jpeg|png|webp|gif|bmp|pdf|exe|apk|dmg|mp3|wav|m4a|ogg|sfv|md5|sha1|url|html|htm|json|xml|img|bin|nrg|mdf|cab|cue|rm|dat|dvr-ms|m3u|pls|part|tmp|bak|log|ini|cfg|msi|pkg|deb|rpm)$",
        option = RegexOption.IGNORE_CASE
    )
    private val UNSUPPORTED_PACK_HINT_REGEX = Regex(
        pattern = "(?:stored\\s+as\\s+zip|zip\\s+archive|rar\\s+archive|compressed\\s+archive|bdmv[/\\\\]stream)",
        option = RegexOption.IGNORE_CASE
    )
    private val SUPPORTED_VIDEO_EXT_SET = setOf(
        "mkv", "mp4", "m4v", "webm", "mov", "avi", "ts",
        "flv", "3gp", "m3u8", "mpd"
    )
    private val EXPLICIT_TAIL_EXT_REGEX = Regex("\\.([a-z0-9]{2,5})$", RegexOption.IGNORE_CASE)
    private val UNAMBIGUOUS_CONTAINER_EXT_REGEX = Regex(
        pattern = "\\.(mkv|mp4|m4v|webm|mov|avi|flv|3gp|m3u8|mpd)(?![a-z0-9])",
        option = RegexOption.IGNORE_CASE
    )
    private val TS_TAIL_EXT_REGEX = Regex("(?<!hd)\\.ts$", RegexOption.IGNORE_CASE)
    private val HARD_BLOCKED_TOKEN_REGEX = Regex(
        pattern = "(?<![a-z0-9])(?:m2ts|bdmv|bd-?iso|dvd-?iso|dvd5|dvd9|dvd-?r|vob|rmvb|wmv|asf|ogm|ogv|f4v|wtv|mxf)(?![a-z0-9])",
        option = RegexOption.IGNORE_CASE
    )
    private val NON_DOTTED_CONTAINER_TOKEN_REGEX = Regex(
        pattern = "(?<![a-z0-9])(mkv|matroska|mp4|m4v|webm|avi|m3u8|hls|mpd)(?![a-z0-9])",
        option = RegexOption.IGNORE_CASE
    )
    private val QUERY_FILENAME_PARAM_REGEX = Regex(
        pattern = "(?:^|[&;\\s])(?:filename|file|name|title)=[\"]?([^&;\"\\r\\n]+)",
        option = RegexOption.IGNORE_CASE
    )

    private fun decodeUrlSafely(raw: String): String {
        var cur = raw
        repeat(2) {
            val next = runCatching { URLDecoder.decode(cur, "UTF-8") }.getOrDefault(cur)
            if (next == cur) return cur
            cur = next
        }
        return cur
    }

    private fun extractQueryFilenameValues(decodedQuery: String): List<String> {
        if (decodedQuery.isBlank()) return emptyList()
        return QUERY_FILENAME_PARAM_REGEX.findAll(decodedQuery)
            .map { it.groupValues[1].trim().substringAfterLast('/').substringAfterLast('\\').trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    private val SIZE_PARSE_REGEX = Regex("(\\d+(?:[.,]\\d+)?)\\s*(TiB|TB|GiB|GB|MiB|MB|KiB|KB)\\b", RegexOption.IGNORE_CASE)

    private val LANG_REGEX_MAP: Map<String, Regex> = mapOf(
        "Hindi" to Regex("(?<![a-z0-9])(?:hindi|hin)(?![a-z0-9])"),
        "Multi" to Regex("(?<![a-z0-9])(?:multi[ ._-]*audio|multilingual|multi)(?![a-z0-9])"),
        "Dual Audio" to Regex("(?<![a-z0-9])(?:dual[ ._-]*audio|dual)(?![a-z0-9])"),
        "English" to Regex("(?<![a-z0-9])(?:english|eng)(?![a-z0-9])"),
        "Tamil" to Regex("(?<![a-z0-9])(?:tamil|tam)(?![a-z0-9])"),
        "Telugu" to Regex("(?<![a-z0-9])(?:telugu|tel)(?![a-z0-9])"),
        "Malayalam" to Regex("(?<![a-z0-9])(?:malayalam|mal)(?![a-z0-9])"),
        "Kannada" to Regex("(?<![a-z0-9])(?:kannada|kan)(?![a-z0-9])"),
        "Bengali" to Regex("(?<![a-z0-9])(?:bengali|ben)(?![a-z0-9])"),
        "Punjabi" to Regex("(?<![a-z0-9])(?:punjabi|pun)(?![a-z0-9])"),
        "Marathi" to Regex("(?<![a-z0-9])marathi(?![a-z0-9])"),
        "Japanese" to Regex("(?<![a-z0-9])(?:japanese|jpn|jap)(?![a-z0-9])"),
        "Korean" to Regex("(?<![a-z0-9])(?:korean|kor)(?![a-z0-9])"),
        "Spanish" to Regex("(?<![a-z0-9])(?:spanish|spa|esp|latino|castellano)(?![a-z0-9])"),
        "French" to Regex("(?<![a-z0-9])(?:french|fra|fre|vff|vfq)(?![a-z0-9])"),
        "German" to Regex("(?<![a-z0-9])(?:german|ger|deu)(?![a-z0-9])"),
        "Italian" to Regex("(?<![a-z0-9])(?:italian|ita)(?![a-z0-9])"),
        "Portuguese" to Regex("(?<![a-z0-9])(?:portuguese|por)(?![a-z0-9])"),
        "Russian" to Regex("(?<![a-z0-9])(?:russian|rus)(?![a-z0-9])"),
        "Arabic" to Regex("(?<![a-z0-9])arabic(?![a-z0-9])"),
        "Chinese" to Regex("(?<![a-z0-9])chinese(?![a-z0-9])")
    )

    private val FLAG_LANG_MAP: List<Pair<String, String>> = listOf(
        "🇬🇧" to "English",
        "🇺🇸" to "English",
        "🇯🇵" to "Japanese",
        "🇰🇷" to "Korean",
        "🇪🇸" to "Spanish",
        "🇲🇽" to "Spanish",
        "🇫🇷" to "French",
        "🇩🇪" to "German",
        "🇮🇹" to "Italian",
        "🇵🇹" to "Portuguese",
        "🇧🇷" to "Portuguese",
        "🇷🇺" to "Russian",
        "🇨🇳" to "Chinese"
    )

    private val NON_HINDI_INDIAN_LANGS = setOf(
        "Tamil", "Telugu", "Malayalam", "Kannada", "Bengali", "Punjabi", "Marathi"
    )

    private fun extractMetaText(stream: ParsedStream): String {
        val urlTail = stream.url
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('/')
            .orEmpty()
        return "${stream.title} ${stream.subtitle} $urlTail".lowercase(Locale.US)
    }

    fun extractAudioLanguages(stream: ParsedStream): List<String> {
        val result = LinkedHashSet<String>()
        stream.audioTags.forEach { tag ->
            val trimmed = tag.trim()
            if (trimmed.isNotEmpty()) result.add(trimmed)
        }
        val rawText = "${stream.title} ${stream.subtitle}"
        val metaText = extractMetaText(stream)
        for ((lang, regex) in LANG_REGEX_MAP) {
            if (lang !in result && regex.containsMatchIn(metaText)) {
                result.add(lang)
            }
        }
        for ((flag, lang) in FLAG_LANG_MAP) {
            if (lang !in result && rawText.contains(flag)) {
                result.add(lang)
            }
        }
        if (rawText.contains("🇮🇳") && "Hindi" !in result && result.none { it in NON_HINDI_INDIAN_LANGS }) {
            result.add("Hindi")
        }
        return result.toList()
    }

    fun extractVideoFormatTags(lowerText: String): List<String> {
        val tags = ArrayList<String>(2)
        if (DV_REGEX.containsMatchIn(lowerText)) {
            tags.add("DV")
        }
        when {
            HDR10_PLUS_REGEX.containsMatchIn(lowerText) -> tags.add("HDR10+")
            HDR10_REGEX.containsMatchIn(lowerText) -> tags.add("HDR10")
            HDR_ANY_REGEX.containsMatchIn(lowerText) -> tags.add("HDR")
        }
        return tags
    }

    fun matchesTag(stream: ParsedStream, tag: SourceExcludeTag, metaText: String = extractMetaText(stream)): Boolean =
        when (tag) {
            SourceExcludeTag.DV -> "DV" in stream.videoFormatTags || DV_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.HDR10_PLUS -> "HDR10+" in stream.videoFormatTags || HDR10_PLUS_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.HDR10 -> "HDR10" in stream.videoFormatTags || "HDR10+" in stream.videoFormatTags || HDR10_REGEX.containsMatchIn(metaText) || HDR10_PLUS_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.HDR -> stream.videoFormatTags.any { it.startsWith("HDR") } || HDR_ANY_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.RES_4K -> stream.resolution == "4K" || RES_4K_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.RES_1080P -> stream.resolution == "1080p" || RES_1080P_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.RES_720P -> stream.resolution == "720p" || RES_720P_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.RES_480P -> stream.resolution == "480p" || RES_480P_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.AV1 -> stream.codec == "AV1" || AV1_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.HEVC -> stream.codec == "HEVC" || HEVC_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.REMUX -> REMUX_REGEX.containsMatchIn(metaText)
            SourceExcludeTag.CAM -> CAM_REGEX.containsMatchIn(metaText)
        }

    fun parseSizeBytes(stream: ParsedStream, metaText: String? = null): Long {
        if (stream.sizeBytes > 0L) return stream.sizeBytes
        val primary = stream.sizeLabel?.let { parseSizeString(it) } ?: 0L
        if (primary > 0L) return primary
        return parseSizeString(metaText ?: extractMetaText(stream))
    }

    fun parseSizeString(text: String): Long {
        val match = SIZE_PARSE_REGEX.find(text) ?: return 0L
        val num = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
        if (num <= 0.0) return 0L
        val multiplier = when (match.groupValues[2].lowercase(Locale.US)) {
            "tib" -> 1_099_511_627_776.0
            "tb" -> 1_000_000_000_000.0
            "gib" -> 1_073_741_824.0
            "gb" -> 1_000_000_000.0
            "mib" -> 1_048_576.0
            "mb" -> 1_000_000.0
            "kib" -> 1_024.0
            "kb" -> 1_000.0
            else -> return 0L
        }
        return (num * multiplier).toLong().coerceAtLeast(0L)
    }

    fun resolutionRank(stream: ParsedStream): Int = when (stream.resolution) {
        "4K" -> 0
        "1080p" -> 1
        "720p" -> 2
        "480p" -> 3
        else -> 4
    }

    private fun languageRank(stream: ParsedStream, preferredLanguages: List<String>, metaText: String?): Int {
        if (preferredLanguages.isEmpty()) return 0
        for ((index, lang) in preferredLanguages.withIndex()) {
            if (stream.audioTags.any { it.equals(lang, ignoreCase = true) }) {
                return index
            }
            if (metaText != null) {
                val regex = LANG_REGEX_MAP[lang]
                if (regex != null && regex.containsMatchIn(metaText)) {
                    return index
                }
            }
        }
        return preferredLanguages.size
    }

    fun isUnsupportedOrNonVideoStream(stream: ParsedStream): Boolean =
        isUnsupportedOrNonVideoRaw(
            url = stream.url,
            fileName = stream.fileName,
            title = stream.title,
            subtitle = stream.subtitle
        )

    fun isUnsupportedOrNonVideoRaw(
        url: String?,
        fileName: String?,
        title: String?,
        subtitle: String?
    ): Boolean {
        val rawUrlPath = url
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.let(::decodeUrlSafely)
            .orEmpty()
        val rawUrlQuery = url
            ?.takeIf { it.contains('?') }
            ?.substringAfter('?')
            ?.substringBefore('#')
            ?.let(::decodeUrlSafely)
            .orEmpty()
        val queryFileNames = extractQueryFilenameValues(rawUrlQuery)
        val urlTail = rawUrlPath.substringAfterLast('/')
        val cleanFileName = fileName?.trim().orEmpty()
        val combinedMeta = "${title.orEmpty()} ${subtitle.orEmpty()} $cleanFileName"

        // Always reject archives (.zip, .rar, .7z, .iso), Blu-ray M2TS/BDMV, and torrent/pack hints.
        if (HARD_BLOCKED_CONTAINER_EXT_REGEX.containsMatchIn(rawUrlPath) ||
            HARD_BLOCKED_CONTAINER_EXT_REGEX.containsMatchIn(rawUrlQuery) ||
            HARD_BLOCKED_CONTAINER_EXT_REGEX.containsMatchIn(combinedMeta) ||
            HARD_BLOCKED_TOKEN_REGEX.containsMatchIn(combinedMeta) ||
            HARD_BLOCKED_TOKEN_REGEX.containsMatchIn(rawUrlPath) ||
            HARD_BLOCKED_TOKEN_REGEX.containsMatchIn(rawUrlQuery) ||
            UNSUPPORTED_PACK_HINT_REGEX.containsMatchIn(combinedMeta)
        ) {
            return true
        }

        // Reject explicit non-video file extensions at the end of the URL path, query filename params,
        // and use the release-token-safe regex on filename so extensionless titles
        // like "Movie.2024.1080p.WEB-DL.AAC" or "Movie.2024.Multi.Sub" are kept.
        if (NON_VIDEO_END_EXT_REGEX.containsMatchIn(urlTail) ||
            queryFileNames.any { qName -> NON_VIDEO_END_EXT_REGEX.containsMatchIn(qName) } ||
            META_LINE_NON_VIDEO_END_EXT_REGEX.containsMatchIn(cleanFileName)
        ) {
            return true
        }

        // Check individual lines in title/subtitle when a line itself is a non-video filename
        // and neither the URL nor filename has a supported video extension.
        val urlTailExt = EXPLICIT_TAIL_EXT_REGEX.find(urlTail)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
        val fileNameExt = EXPLICIT_TAIL_EXT_REGEX.find(cleanFileName)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
        val hasKnownSupportedVideoExt = (urlTailExt != null && urlTailExt in SUPPORTED_VIDEO_EXT_SET) ||
            (fileNameExt != null && fileNameExt in SUPPORTED_VIDEO_EXT_SET)

        if (!hasKnownSupportedVideoExt) {
            val metaLines = listOfNotNull(title, subtitle)
                .flatMap { it.lineSequence().map { line -> line.trim() }.toList() }
            if (metaLines.any { line -> META_LINE_NON_VIDEO_END_EXT_REGEX.containsMatchIn(line) }) {
                return true
            }
        }

        // If the URL tail itself looks like an explicit file with an extension (not a domain or route token),
        // require it to be a known playable video/manifest extension.
        if (urlTailExt != null &&
            urlTailExt.any { it.isLetter() } &&
            urlTailExt !in SUPPORTED_VIDEO_EXT_SET &&
            urlTailExt !in setOf("php", "asp", "aspx", "jsp", "do", "cgi")
        ) {
            val looksLikeFilePath = urlTail.contains(' ') || urlTail.count { it == '.' } >= 2 ||
                cleanFileName.endsWith(".$urlTailExt", ignoreCase = true)
            if (looksLikeFilePath) return true
        }

        return false
    }

    private fun containerLabelForExt(ext: String): String? = when (ext.lowercase(Locale.US)) {
        "mkv", "matroska" -> "MKV"
        "mp4" -> "MP4"
        "m4v" -> "M4V"
        "avi" -> "AVI"
        "webm" -> "WEBM"
        "mov" -> "MOV"
        "ts" -> "TS"
        "flv" -> "FLV"
        "3gp" -> "3GP"
        "m3u8", "hls" -> "HLS"
        "mpd" -> "DASH"
        else -> null
    }

    fun extractContainerFormat(
        url: String?,
        fileName: String?,
        title: String?,
        subtitle: String?
    ): String? {
        val cleanFileName = fileName?.trim().orEmpty()
        if (cleanFileName.isNotEmpty()) {
            val fnExt = EXPLICIT_TAIL_EXT_REGEX.find(cleanFileName)?.groupValues?.getOrNull(1)
            if (fnExt != null) {
                containerLabelForExt(fnExt)?.let { return it }
            }
        }

        val rawUrlPath = url
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.let(::decodeUrlSafely)
            .orEmpty()
        val rawUrlQuery = url
            ?.takeIf { it.contains('?') }
            ?.substringAfter('?')
            ?.substringBefore('#')
            ?.let(::decodeUrlSafely)
            .orEmpty()
        val queryFileNames = extractQueryFilenameValues(rawUrlQuery)
        val urlTail = rawUrlPath.substringAfterLast('/')
        if (urlTail.isNotEmpty()) {
            val urlExt = EXPLICIT_TAIL_EXT_REGEX.find(urlTail)?.groupValues?.getOrNull(1)
            if (urlExt != null) {
                containerLabelForExt(urlExt)?.let { return it }
            }
        }
        for (qName in queryFileNames) {
            val qExt = EXPLICIT_TAIL_EXT_REGEX.find(qName)?.groupValues?.getOrNull(1)
            if (qExt != null) {
                containerLabelForExt(qExt)?.let { return it }
            }
        }

        val metaLines = listOfNotNull(title, subtitle)
            .flatMap { it.lineSequence().map { line -> line.trim() }.toList() }
            .filter { it.isNotEmpty() }

        // Check unambiguous container extensions anywhere in filename, decoded URL/query, or metadata lines.
        if (cleanFileName.isNotEmpty()) {
            UNAMBIGUOUS_CONTAINER_EXT_REGEX.find(cleanFileName)?.groupValues?.getOrNull(1)
                ?.let { containerLabelForExt(it) }
                ?.let { return it }
        }
        if (rawUrlPath.isNotEmpty()) {
            UNAMBIGUOUS_CONTAINER_EXT_REGEX.find(rawUrlPath)?.groupValues?.getOrNull(1)
                ?.let { containerLabelForExt(it) }
                ?.let { return it }
        }
        if (rawUrlQuery.isNotEmpty()) {
            UNAMBIGUOUS_CONTAINER_EXT_REGEX.find(rawUrlQuery)?.groupValues?.getOrNull(1)
                ?.let { containerLabelForExt(it) }
                ?.let { return it }
        }
        for (line in metaLines) {
            UNAMBIGUOUS_CONTAINER_EXT_REGEX.find(line)?.groupValues?.getOrNull(1)
                ?.let { containerLabelForExt(it) }
                ?.let { return it }
        }

        // Only detect .ts at the very end of a trimmed metadata line (and not .hdts) to avoid Telesync false positives.
        if (metaLines.any { line -> TS_TAIL_EXT_REGEX.containsMatchIn(line) }) {
            return "TS"
        }

        // Check standalone non-dotted container tokens (e.g. "2.4 GB | MKV | HEVC", "[MP4]", "HLS").
        if (cleanFileName.isNotEmpty()) {
            NON_DOTTED_CONTAINER_TOKEN_REGEX.find(cleanFileName)?.groupValues?.getOrNull(1)
                ?.let { containerLabelForExt(it) }
                ?.let { return it }
        }
        for (line in metaLines) {
            NON_DOTTED_CONTAINER_TOKEN_REGEX.find(line)?.groupValues?.getOrNull(1)
                ?.let { containerLabelForExt(it) }
                ?.let { return it }
        }

        return null
    }

    fun extractSourceName(stream: ParsedStream): String =
        stream.addonName.trim().ifEmpty { "Unknown" }

    fun filterAndSort(
        playableStreams: List<ParsedStream>,
        config: SourceFilterConfig
    ): FilteredSourcesResult {
        val supportedStreams = playableStreams.filterNot { isUnsupportedOrNonVideoStream(it) }
        if (supportedStreams.isEmpty()) {
            return FilteredSourcesResult(matched = emptyList(), excludedCount = 0)
        }

        val excluded = config.excludedTags
        val hasExclusions = excluded.isNotEmpty()
        val excludedSourceKeys = config.excludedSources
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toHashSet()
        val hasExcludedSources = excludedSourceKeys.isNotEmpty()
        val hasPreferredLangs = config.preferredLanguages.isNotEmpty()
        val scored = ArrayList<ScoredStream>(supportedStreams.size)
        var excludedCount = 0

        supportedStreams.forEachIndexed { originalIndex, stream ->
            if (config.hideUnknownFormatSources) {
                val hasKnownFormat = !stream.containerFormat.isNullOrBlank() ||
                    stream.isHLS ||
                    extractContainerFormat(
                        url = stream.url,
                        fileName = stream.fileName,
                        title = stream.title,
                        subtitle = stream.subtitle
                    ) != null
                if (!hasKnownFormat) {
                    excludedCount += 1
                    return@forEachIndexed
                }
            }
            if (hasExcludedSources && extractSourceName(stream).lowercase(Locale.US) in excludedSourceKeys) {
                excludedCount += 1
                return@forEachIndexed
            }
            val needMetaText = hasExclusions || (hasPreferredLangs && stream.audioTags.isEmpty()) ||
                (stream.sizeBytes <= 0L && stream.sizeLabel == null)
            val metaText = if (needMetaText) extractMetaText(stream) else null
            if (hasExclusions && excluded.any { tag -> matchesTag(stream, tag, metaText!!) }) {
                excludedCount += 1
                return@forEachIndexed
            }
            scored.add(
                ScoredStream(
                    stream = stream,
                    langRank = languageRank(stream, config.preferredLanguages, metaText),
                    sizeBytes = parseSizeBytes(stream, metaText),
                    resRank = resolutionRank(stream),
                    originalIndex = originalIndex
                )
            )
        }

        val comparator = when (config.sortPriority) {
            SourceSortPriority.BIGGEST_SIZE ->
                compareByDescending<ScoredStream> { it.sizeBytes }
                    .thenBy { it.langRank }
                    .thenBy { it.resRank }
                    .thenBy { it.originalIndex }
            SourceSortPriority.HIGHEST_QUALITY ->
                compareBy<ScoredStream> { it.resRank }
                    .thenByDescending { it.sizeBytes }
                    .thenBy { it.langRank }
                    .thenBy { it.originalIndex }
            SourceSortPriority.SMALLEST_SIZE ->
                compareBy<ScoredStream> { if (it.sizeBytes > 0L) 0 else 1 }
                    .thenBy { it.sizeBytes }
                    .thenBy { it.langRank }
                    .thenBy { it.resRank }
                    .thenBy { it.originalIndex }
        }

        scored.sortWith(comparator)
        return FilteredSourcesResult(
            matched = scored.map { it.stream },
            excludedCount = excludedCount
        )
    }

    private data class ScoredStream(
        val stream: ParsedStream,
        val langRank: Int,
        val sizeBytes: Long,
        val resRank: Int,
        val originalIndex: Int
    )
}
