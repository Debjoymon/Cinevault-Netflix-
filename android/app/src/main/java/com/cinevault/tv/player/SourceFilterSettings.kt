package com.cinevault.tv.player

import android.content.Context
import androidx.compose.runtime.Immutable
import com.cinevault.tv.model.ParsedStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val autoPlayFirstSource: Boolean = true,
    val preloadSourcesOnDetail: Boolean = true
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
        val autoPlay = prefs.getBoolean(KEY_AUTO_PLAY_FIRST, true)
        val preloadOnDetail = prefs.getBoolean(KEY_PRELOAD_SOURCES_ON_DETAIL, true)

        return SourceFilterConfig(
            excludedTags = excluded,
            excludedSources = excludedSources,
            preferredLanguages = langs,
            sortPriority = sortPriority,
            autoPlayFirstSource = autoPlay,
            preloadSourcesOnDetail = preloadOnDetail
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
            .putBoolean(KEY_AUTO_PLAY_FIRST, next.autoPlayFirstSource)
            .putBoolean(KEY_PRELOAD_SOURCES_ON_DETAIL, next.preloadSourcesOnDetail)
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

    fun setAutoPlayFirstSource(enabled: Boolean) {
        update { it.copy(autoPlayFirstSource = enabled) }
    }

    fun setPreloadSourcesOnDetail(enabled: Boolean) {
        update { it.copy(preloadSourcesOnDetail = enabled) }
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
        private const val KEY_AUTO_PLAY_FIRST = "auto_play_first_source"
        private const val KEY_PRELOAD_SOURCES_ON_DETAIL = "preload_sources_on_detail"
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

    fun extractSourceName(stream: ParsedStream): String =
        stream.addonName.trim().ifEmpty { "Unknown" }

    fun filterAndSort(
        playableStreams: List<ParsedStream>,
        config: SourceFilterConfig
    ): FilteredSourcesResult {
        if (playableStreams.isEmpty()) {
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
        val scored = ArrayList<ScoredStream>(playableStreams.size)
        var excludedCount = 0

        playableStreams.forEachIndexed { originalIndex, stream ->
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
