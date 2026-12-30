package com.cinevault.tv.network

import com.cinevault.tv.model.InstalledAddon
import com.cinevault.tv.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal object ImdbIdFallbackHelper {
    private val IMDB_ID_REGEX = Regex("^tt\\d{5,}$")
    private val WIKIDATA_ID_REGEX = Regex("^Q\\d+$", RegexOption.IGNORE_CASE)
    private val YEAR_REGEX = Regex("\\b(19|20)\\d{2}\\b")
    private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val MOVIE_ACCEPT_TYPES = setOf("movie", "feature", "tvmovie", "tv movie", "short", "video")
    private val MOVIE_REJECT_TYPES = setOf(
        "tvseries", "tv series", "tvminiseries", "tv mini-series",
        "tvepisode", "tv episode", "videogame", "video game", "podcastseries"
    )
    private val TV_ACCEPT_TYPES = setOf(
        "tvseries", "tv series", "tvminiseries", "tv mini-series",
        "tvshort", "tv short", "tvspecial", "tv special"
    )
    private val TV_REJECT_TYPES = setOf(
        "movie", "feature", "tvmovie", "tv movie",
        "videogame", "video game", "tvepisode", "tv episode"
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun normalizeImdbId(raw: String?): String? {
        val clean = raw?.trim()?.lowercase(Locale.US) ?: return null
        return clean.takeIf { IMDB_ID_REGEX.matches(it) }
    }

    fun buildWikidataImdbUrl(wikidataId: String?): String? {
        val clean = wikidataId?.trim() ?: return null
        if (!WIKIDATA_ID_REGEX.matches(clean)) return null
        return "https://www.wikidata.org/w/api.php?action=wbgetclaims&entity=${clean.uppercase(Locale.US)}&property=P345&format=json"
    }

    fun extractWikidataImdbId(jsonBody: String): String? {
        if (jsonBody.isBlank()) return null
        val root = runCatching { json.parseToJsonElement(jsonBody).jsonObject }.getOrNull() ?: return null
        val claims = root["claims"] as? JsonObject ?: return null
        val p345 = claims["P345"] as? JsonArray ?: return null
        for (entry in p345) {
            val obj = entry as? JsonObject ?: continue
            val mainsnak = obj["mainsnak"] as? JsonObject ?: continue
            val datavalue = mainsnak["datavalue"] as? JsonObject ?: continue
            val rawValue = runCatching { datavalue["value"]?.jsonPrimitive?.content }.getOrNull()
            val normalized = normalizeImdbId(rawValue)
            if (normalized != null) return normalized
        }
        return null
    }

    fun buildImdbSuggestionUrls(title: String, year: String?): List<String> {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return emptyList()
        val yearDigits = extractYear(year)
        val queries = buildList {
            if (yearDigits != null) add("$cleanTitle $yearDigits")
            add(cleanTitle)
        }.distinct()
        return queries.map { q ->
            val encoded = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
            "https://v3.sg.media-imdb.com/suggestion/x/$encoded.json"
        }
    }

    fun matchImdbSuggestionJson(
        jsonBody: String,
        title: String,
        year: String?,
        mediaType: MediaType
    ): String? {
        if (jsonBody.isBlank()) return null
        val targetNorm = normalizeTitle(title)
        if (targetNorm.isEmpty()) return null
        val targetYear = extractYear(year)

        val root = runCatching { json.parseToJsonElement(jsonBody).jsonObject }.getOrNull() ?: return null
        val candidates = root["d"] as? JsonArray ?: return null

        var bestId: String? = null
        var bestScore = -1

        for (item in candidates) {
            val obj = item as? JsonObject ?: continue
            val rawId = runCatching { obj["id"]?.jsonPrimitive?.content }.getOrNull()
            val imdbId = normalizeImdbId(rawId) ?: continue
            val qid = runCatching { obj["qid"]?.jsonPrimitive?.content }.getOrNull()?.trim()?.lowercase(Locale.US)
            val q = runCatching { obj["q"]?.jsonPrimitive?.content }.getOrNull()?.trim()?.lowercase(Locale.US)

            if (!isMediaTypeCompatible(mediaType, qid, q)) continue

            val candTitle = runCatching { obj["l"]?.jsonPrimitive?.content }.getOrNull().orEmpty()
            val candNorm = normalizeTitle(candTitle)
            if (candNorm.isEmpty()) continue

            val titleScore = when {
                candNorm == targetNorm -> 100
                candNorm.contains(targetNorm) || targetNorm.contains(candNorm) -> {
                    val shorter = minOf(candNorm.length, targetNorm.length).toDouble()
                    val longer = maxOf(candNorm.length, targetNorm.length).toDouble()
                    if (longer > 0.0 && (shorter / longer) >= 0.80) 50 else continue
                }
                else -> continue
            }

            val candYear = runCatching { obj["y"]?.jsonPrimitive?.intOrNull }.getOrNull()
                ?: extractYear(runCatching { obj["y"]?.jsonPrimitive?.content }.getOrNull())

            var totalScore = titleScore
            if (targetYear != null) {
                if (candYear != null) {
                    val diff = abs(candYear - targetYear)
                    when {
                        diff == 0 -> totalScore += 40
                        diff == 1 -> totalScore += 20
                        else -> continue
                    }
                } else if (titleScore < 100) {
                    continue
                }
            }

            val minAccepted = if (targetYear != null && candYear != null && abs(candYear - targetYear) <= 1) 70 else 100
            if (totalScore >= minAccepted && totalScore > bestScore) {
                bestScore = totalScore
                bestId = imdbId
            }
        }
        return bestId
    }

    fun resolveFallbackTmdbContentId(
        tmdbId: Int,
        addons: List<InstalledAddon>
    ): String? {
        if (tmdbId <= 0) return null
        val candidate = "tmdb:$tmdbId"
        return candidate.takeIf { id ->
            addons.any { it.enabled && it.supportsStreams && it.supportsIdPrefix(id) }
        }
    }

    private fun isMediaTypeCompatible(
        mediaType: MediaType,
        qid: String?,
        q: String?
    ): Boolean {
        val tokens = listOfNotNull(qid, q).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        return when (mediaType) {
            MediaType.MOVIE -> {
                if (tokens.any { it in MOVIE_REJECT_TYPES }) return false
                tokens.any { it in MOVIE_ACCEPT_TYPES }
            }
            MediaType.TV -> {
                if (tokens.any { it in TV_REJECT_TYPES }) return false
                tokens.any { it in TV_ACCEPT_TYPES }
            }
            MediaType.PERSON -> false
        }
    }

    private fun normalizeTitle(raw: String): String {
        val folded = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS_REGEX, "")
        val cleaned = folded.lowercase(Locale.US)
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return if (cleaned.startsWith("the ") && cleaned.length > 4) {
            cleaned.removePrefix("the ").trim()
        } else {
            cleaned
        }
    }

    private fun extractYear(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        return YEAR_REGEX.find(raw)?.value?.toIntOrNull()
    }
}
