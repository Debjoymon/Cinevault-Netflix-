package com.cinevault.tv.data

import android.app.ActivityManager
import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.cinevault.tv.model.CardChip
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.network.NetworkMonitor
import com.cinevault.tv.network.TMDBService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Immutable
sealed interface TrailerSource {
    data class YouTube(val videoKey: String) : TrailerSource
    data class DirectStream(val url: String) : TrailerSource
}

@Immutable
data class TrailerMetadata(
    val cacheKey: String,
    val source: TrailerSource?,
    val logoUrl: String?,
    val backdropUrl: String?,
    val certification: String?,
    val runtimeOrSeasons: String?,
    val genres: List<String>,
    val qualityBadge: String = "HD",
    val overview: String? = null,
    val tagline: String? = null,
    val director: String? = null,
    val starring: List<String> = emptyList()
)

@Immutable
data class HeroCredits(
    val tagline: String? = null,
    val director: String? = null,
    val starring: List<String> = emptyList(),
    val runtimeOrSeasons: String? = null,
    val certification: String? = null
)

class TrailerRepository(
    private val tmdbService: TMDBService
) {
    private val cache = LruCache<String, TrailerMetadata>(120)
    private val creditsCache = LruCache<String, HeroCredits>(80)
    private val inFlightScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<TrailerMetadata>>()
    private var cachedApiKey: String = tmdbService.effectiveKey

    fun trimMemory(aggressive: Boolean) {
        if (aggressive) {
            cache.evictAll()
            creditsCache.evictAll()
        } else {
            cache.trimToSize(32)
            creditsCache.trimToSize(20)
        }
    }

    fun quickFallbackMetadata(item: MediaItem): TrailerMetadata {
        val mediaType = item.resolvedMediaType
        val typeKey = if (mediaType == MediaType.TV) "tv" else "movie"
        val key = "$typeKey:${item.id}"
        if (cachedApiKey == tmdbService.effectiveKey) {
            cache.get(key)?.let { return it }
        }
        val heroDetail = if (mediaType == MediaType.MOVIE) tmdbService.cachedHeroDetail(item.id) else null
        return TrailerMetadata(
            cacheKey = key,
            source = null,
            logoUrl = heroDetail?.logoURL,
            backdropUrl = heroDetail?.cardBackdropURL ?: item.cardBackdropURL ?: item.cardPosterURL,
            certification = heroDetail?.certification,
            runtimeOrSeasons = heroDetail?.formattedRuntime?.takeIf { it.isNotBlank() }
                ?: tmdbService.cachedRuntimeOrSeasons(item.id, mediaType),
            genres = heroDetail?.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }
                .ifEmpty { genreNamesFor(item.genreIds) }.take(3),
            qualityBadge = "HD",
            overview = item.overview?.takeIf { it.isNotBlank() } ?: heroDetail?.overview?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun loadCardChips(item: MediaItem): List<CardChip> =
        tmdbService.loadCardChips(item)

    suspend fun resolvePreviewMetadata(
        item: MediaItem,
        allowNetwork: Boolean
    ): TrailerMetadata {
        val activeKey = tmdbService.effectiveKey
        if (cachedApiKey != activeKey) {
            cache.evictAll()
            creditsCache.evictAll()
            inFlight.values.forEach { it.cancel() }
            inFlight.clear()
            cachedApiKey = activeKey
        }

        val mediaType = item.resolvedMediaType
        val typeKey = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$typeKey:${item.id}"

        cache.get(cacheKey)?.let { return it }

        // 1. Check existing in-memory metadata caches first (Zero network calls)
        if (mediaType == MediaType.MOVIE) {
            tmdbService.cachedMovieDetail(item.id)?.let { bundle ->
                val detail = bundle.detail
                val directorName = bundle.crew.firstOrNull { it.job.equals("Director", ignoreCase = true) }?.name
                val starringNames = bundle.cast.map { it.name }.filter { it.isNotBlank() }.take(3)
                val meta = TrailerMetadata(
                    cacheKey = cacheKey,
                    source = bundle.trailer?.toTrailerSource(),
                    logoUrl = detail.logoURL,
                    backdropUrl = detail.cardBackdropURL ?: item.cardBackdropURL ?: item.cardPosterURL,
                    certification = detail.certification,
                    runtimeOrSeasons = detail.formattedRuntime.takeIf { it.isNotBlank() },
                    genres = detail.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }.take(3)
                        .ifEmpty { genreNamesFor(item.genreIds).take(3) },
                    qualityBadge = "HD",
                    overview = detail.overview?.takeIf { it.isNotBlank() } ?: item.overview?.takeIf { it.isNotBlank() },
                    tagline = detail.tagline?.takeIf { it.isNotBlank() },
                    director = directorName,
                    starring = starringNames
                )
                cache.put(cacheKey, meta)
                return meta
            }
        } else if (mediaType == MediaType.TV) {
            tmdbService.cachedTVDetail(item.id)?.let { bundle ->
                val detail = bundle.detail
                val seasons = detail.numberOfSeasons ?: 0
                val episodes = detail.numberOfEpisodes ?: 0
                val seasonsText = when {
                    seasons == 1 && episodes > 0 -> if (episodes == 1) "1 Episode" else "$episodes Episodes"
                    seasons > 1 -> "$seasons Seasons"
                    seasons == 1 -> "1 Season"
                    else -> null
                }
                val creatorName = bundle.crew.firstOrNull {
                    it.job.equals("Creator", ignoreCase = true) ||
                        it.job.equals("Executive Producer", ignoreCase = true) ||
                        it.job.equals("Director", ignoreCase = true)
                }?.name
                val starringNames = bundle.cast.map { it.name }.filter { it.isNotBlank() }.take(3)
                val meta = TrailerMetadata(
                    cacheKey = cacheKey,
                    source = bundle.trailer?.toTrailerSource(),
                    logoUrl = detail.logoURL,
                    backdropUrl = detail.cardBackdropURL ?: item.cardBackdropURL ?: item.cardPosterURL,
                    certification = detail.certification,
                    runtimeOrSeasons = seasonsText,
                    genres = detail.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }.take(3)
                        .ifEmpty { genreNamesFor(item.genreIds).take(3) },
                    qualityBadge = "HD",
                    overview = detail.overview?.takeIf { it.isNotBlank() } ?: item.overview?.takeIf { it.isNotBlank() },
                    tagline = detail.tagline?.takeIf { it.isNotBlank() },
                    director = creatorName,
                    starring = starringNames
                )
                cache.put(cacheKey, meta)
                return meta
            }
        }

        val heroDetail = if (mediaType == MediaType.MOVIE) tmdbService.cachedHeroDetail(item.id) else null

        if (!allowNetwork || !tmdbService.hasKey || mediaType == MediaType.PERSON) {
            return TrailerMetadata(
                cacheKey = cacheKey,
                source = null,
                logoUrl = heroDetail?.logoURL,
                backdropUrl = heroDetail?.cardBackdropURL ?: item.cardBackdropURL ?: item.cardPosterURL,
                certification = heroDetail?.certification,
                runtimeOrSeasons = heroDetail?.formattedRuntime?.takeIf { it.isNotBlank() },
                genres = heroDetail?.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }.take(3)
                    .ifEmpty { genreNamesFor(item.genreIds).take(3) },
                qualityBadge = "HD",
                overview = heroDetail?.overview?.takeIf { it.isNotBlank() } ?: item.overview?.takeIf { it.isNotBlank() }
            )
        }

        // 2. Trailer absent in existing metadata -> coalesce concurrent fetches per title
        //    so Hero, Showcase, and neighbor pre-warms share a single TMDB round trip.
        val existing = inFlight[cacheKey]
        if (existing != null && !existing.isCancelled) {
            return existing.await()
        }
        val created = inFlightScope.async {
            coroutineScope {
                val videosDeferred = async {
                    runCatching { tmdbService.fetchVideos(item.id, mediaType) }
                }
                val enrichmentDeferred = async {
                    if (heroDetail != null) null
                    else runCatching { tmdbService.fetchQuickCardEnrichment(item.id, mediaType) }.getOrNull()
                }

                val videosResult = videosDeferred.await()
                val videos = videosResult.getOrNull().orEmpty()
                val enrichment = enrichmentDeferred.await()
                val bestVideo = tmdbService.selectBestTrailer(
                    videos = videos,
                    preferredLang = Locale.getDefault().language.ifBlank { "en" }
                )

                val meta = TrailerMetadata(
                    cacheKey = cacheKey,
                    source = bestVideo?.toTrailerSource(),
                    logoUrl = heroDetail?.logoURL ?: enrichment?.logoUrl,
                    backdropUrl = enrichment?.backdropUrl ?: heroDetail?.cardBackdropURL ?: item.cardBackdropURL ?: item.cardPosterURL,
                    certification = heroDetail?.certification ?: enrichment?.certification,
                    runtimeOrSeasons = heroDetail?.formattedRuntime?.takeIf { it.isNotBlank() }
                        ?: enrichment?.runtimeOrSeasons,
                    genres = (enrichment?.genres?.takeIf { it.isNotEmpty() }
                        ?: heroDetail?.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }
                        ).ifEmpty { genreNamesFor(item.genreIds) }.take(3),
                    qualityBadge = "HD",
                    overview = enrichment?.overview
                        ?: heroDetail?.overview?.takeIf { it.isNotBlank() }
                        ?: item.overview?.takeIf { it.isNotBlank() }
                )
                if (videosResult.isSuccess || meta.source != null || !meta.logoUrl.isNullOrBlank()) {
                    cache.put(cacheKey, meta)
                }
                meta
            }
        }
        val prior = inFlight.putIfAbsent(cacheKey, created)
        val active = if (prior != null && !prior.isCancelled) {
            created.cancel()
            prior
        } else {
            if (prior != null) inFlight[cacheKey] = created
            created.invokeOnCompletion { inFlight.remove(cacheKey, created) }
            created
        }
        return active.await()
    }

    fun cachedHeroCredits(item: MediaItem): HeroCredits? {
        if (cachedApiKey != tmdbService.effectiveKey) return null
        val mediaType = item.resolvedMediaType
        val key = "${if (mediaType == MediaType.TV) "tv" else "movie"}:${item.id}"
        return creditsCache.get(key)
    }

    suspend fun resolveHeroCredits(item: MediaItem): HeroCredits {
        val activeKey = tmdbService.effectiveKey
        if (cachedApiKey != activeKey) {
            cache.evictAll()
            creditsCache.evictAll()
            inFlight.values.forEach { it.cancel() }
            inFlight.clear()
            cachedApiKey = activeKey
        }
        val mediaType = item.resolvedMediaType
        val key = "${if (mediaType == MediaType.TV) "tv" else "movie"}:${item.id}"
        creditsCache.get(key)?.let { return it }
        if (!tmdbService.hasKey || mediaType == MediaType.PERSON) return HeroCredits()

        val result = runCatching {
            if (mediaType == MediaType.TV) {
                val bundle = tmdbService.fetchTVDetail(item.id)
                val seasons = bundle.detail.numberOfSeasons ?: 0
                val episodes = bundle.detail.numberOfEpisodes ?: 0
                val seasonsText = when {
                    seasons == 1 && episodes > 0 -> if (episodes == 1) "1 Episode" else "$episodes Episodes"
                    seasons > 1 -> "$seasons Seasons"
                    seasons == 1 -> "1 Season"
                    else -> null
                }
                HeroCredits(
                    tagline = bundle.detail.tagline?.takeIf { it.isNotBlank() },
                    director = bundle.crew.firstOrNull {
                        it.job.equals("Creator", ignoreCase = true) ||
                            it.job.equals("Executive Producer", ignoreCase = true) ||
                            it.job.equals("Director", ignoreCase = true)
                    }?.name,
                    starring = bundle.cast.map { it.name }.filter { it.isNotBlank() }.take(3),
                    runtimeOrSeasons = seasonsText,
                    certification = bundle.detail.certification
                )
            } else {
                val bundle = tmdbService.fetchMovieDetail(item.id)
                HeroCredits(
                    tagline = bundle.detail.tagline?.takeIf { it.isNotBlank() },
                    director = bundle.crew.firstOrNull { it.job.equals("Director", ignoreCase = true) }?.name,
                    starring = bundle.cast.map { it.name }.filter { it.isNotBlank() }.take(3),
                    runtimeOrSeasons = bundle.detail.formattedRuntime.takeIf { it.isNotBlank() },
                    certification = bundle.detail.certification
                )
            }
        }.getOrDefault(HeroCredits())
        creditsCache.put(key, result)
        return result
    }

    private fun VideoItem.toTrailerSource(): TrailerSource? =
        if (site.equals("YouTube", ignoreCase = true) && key.isNotBlank()) {
            TrailerSource.YouTube(key)
        } else {
            null
        }

    companion object {
        fun isLowRamDevice(context: Context): Boolean {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            if (am.isLowRamDevice) return true
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            return info.lowMemory || info.totalMem in 1L until 1_500_000_000L
        }

        fun isUnderMemoryPressure(context: Context): Boolean {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            return info.lowMemory
        }

        fun canAutoplay(
            context: Context,
            autoplaySettingEnabled: Boolean,
            networkMonitor: NetworkMonitor,
            isScrollingFast: Boolean,
            isHeroTrailerPlaying: Boolean
        ): Boolean {
            if (!autoplaySettingEnabled) return false
            if (isScrollingFast) return false
            if (isHeroTrailerPlaying) return false
            if (!networkMonitor.isConnected.value) return false
            if (isUnderMemoryPressure(context)) return false
            return true
        }

        private val TMDB_GENRES: Map<Int, String> = mapOf(
            28 to "Action",
            12 to "Adventure",
            16 to "Animation",
            35 to "Comedy",
            80 to "Crime",
            99 to "Documentary",
            18 to "Drama",
            10751 to "Family",
            14 to "Fantasy",
            36 to "History",
            27 to "Horror",
            10402 to "Music",
            9648 to "Mystery",
            10749 to "Romance",
            878 to "Sci-Fi",
            10770 to "TV Movie",
            53 to "Thriller",
            10752 to "War",
            37 to "Western",
            10759 to "Action & Adventure",
            10762 to "Kids",
            10763 to "News",
            10764 to "Reality",
            10765 to "Sci-Fi & Fantasy",
            10766 to "Soap",
            10767 to "Talk",
            10768 to "War & Politics"
        )

        fun genreNamesFor(ids: List<Int>?): List<String> =
            ids.orEmpty().mapNotNull { TMDB_GENRES[it] }.distinct()
    }
}
