package com.cinevault.tv.network

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.cinevault.tv.model.BrowseTopicDefinition
import com.cinevault.tv.model.BrowseTopicGroup
import com.cinevault.tv.model.CardChip
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.model.ChipType
import com.cinevault.tv.model.CreatorInfo
import com.cinevault.tv.model.CrewMember
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.ExternalIDs
import com.cinevault.tv.model.Genre
import com.cinevault.tv.model.LastEpisodeInfo
import com.cinevault.tv.model.MIN_TOPIC_TITLE_COUNT
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.MovieDetail
import com.cinevault.tv.model.PersonDetail
import com.cinevault.tv.model.ProductionCompany
import com.cinevault.tv.model.ResolvedBrowseTopic
import com.cinevault.tv.model.ReviewSource
import com.cinevault.tv.model.SeasonInfo
import com.cinevault.tv.model.ShowDetail
import com.cinevault.tv.model.SpokenLanguage
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.model.buildTmdbKeywordsParam
import com.cinevault.tv.model.normalizeKeywordText
import com.cinevault.tv.model.selectVerifiedKeywordId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
@Serializable
data class HomeFeed(
    val hero: MovieDetail? = null,
    val heroes: List<MovieDetail> = emptyList(),
    val trending: List<MediaItem> = emptyList(),
    val popularMovies: List<MediaItem> = emptyList(),
    val popularTV: List<MediaItem> = emptyList(),
    val nowPlaying: List<MediaItem> = emptyList(),
    val topRated: List<MediaItem> = emptyList(),
    val topTV: List<MediaItem> = emptyList(),
    val actionMovies: List<MediaItem> = emptyList(),
    val sciFiMovies: List<MediaItem> = emptyList(),
    val animationMovies: List<MediaItem> = emptyList(),
    val thrillerMovies: List<MediaItem> = emptyList(),
    val comedyMovies: List<MediaItem> = emptyList(),
    val horrorMovies: List<MediaItem> = emptyList(),
    val trendingTV: List<MediaItem> = emptyList(),
    val dramaTV: List<MediaItem> = emptyList(),
    val comedyTV: List<MediaItem> = emptyList(),
    val sciFiTV: List<MediaItem> = emptyList(),
    val crimeTV: List<MediaItem> = emptyList(),
    val animeTrendingTV: List<MediaItem> = emptyList(),
    val animeTopRatedTV: List<MediaItem> = emptyList(),
    val animeActionTV: List<MediaItem> = emptyList(),
    val animeSciFiFantasyTV: List<MediaItem> = emptyList(),
    val animePopularMovies: List<MediaItem> = emptyList(),
    val animeTopRatedMovies: List<MediaItem> = emptyList(),
    val isFullFeed: Boolean = true
)

@Immutable
data class MovieDetailBundle(
    val detail: MovieDetail,
    val cast: List<CastMember>,
    val trailer: VideoItem?,
    val recommendations: List<MediaItem>,
    val videos: List<VideoItem> = emptyList(),
    val crew: List<CrewMember> = emptyList()
)

@Immutable
data class TVDetailBundle(
    val detail: ShowDetail,
    val cast: List<CastMember>,
    val trailer: VideoItem?,
    val recommendations: List<MediaItem>,
    val videos: List<VideoItem> = emptyList(),
    val crew: List<CrewMember> = emptyList()
)

@Immutable
data class PersonDetailBundle(
    val person: PersonDetail,
    val credits: List<MediaItem>,
    val movies: List<MediaItem> = emptyList(),
    val shows: List<MediaItem> = emptyList(),
    val directing: List<MediaItem> = emptyList()
)

@Immutable
data class PagedMediaResult(
    val items: List<MediaItem>,
    val page: Int,
    val totalPages: Int,
    val totalResults: Int = items.size
) {
    val hasMore: Boolean get() = page < totalPages && items.isNotEmpty()
}

@Immutable
data class PagedReviewsResult(
    val items: List<TitleReview>,
    val page: Int,
    val totalPages: Int
) {
    val hasMore: Boolean get() = page < totalPages && items.isNotEmpty()
}

@Immutable
data class StreamingPlatformRowSpec(
    val id: String,
    val title: String,
    val sortMode: String = "popular",
    val movieGenreIds: String? = null,
    val tvGenreIds: String? = null,
    val isRanked: Boolean = false,
    val minVoteAverage: Double? = null
)

@Immutable
data class StreamingPlatformRow(
    val spec: StreamingPlatformRowSpec,
    val items: List<MediaItem>,
    val currentPage: Int = 1,
    val canLoadMore: Boolean = true
)

@Immutable
data class StreamingPlatformFeed(
    val platform: StreamingPlatform,
    val mediaType: String,
    val region: String,
    val rows: List<StreamingPlatformRow>
)

class TMDBService(
    context: Context,
    private val okHttpClientProvider: () -> OkHttpClient = {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }
) {
    private val appContext = context.applicationContext
    private val prefs by lazy { appContext.getSharedPreferences("cinevault_prefs", Context.MODE_PRIVATE) }
    private val homeFeedCacheFile = File(appContext.filesDir, "home_feed_cache_v1.json")
    private val keyPref = "user_tmdb_key"

    private val _userApiKey = MutableStateFlow(prefs.getString(keyPref, "") ?: "")
    val userApiKey: StateFlow<String> = _userApiKey.asStateFlow()

    val effectiveKey: String
        get() = _userApiKey.value.trim()

    val hasKey: Boolean
        get() = effectiveKey.isNotEmpty()

    @Volatile
    private var cachedHomeFeedKey: String? = null
    @Volatile
    private var cachedHomeFeed: HomeFeed? = null

    private val movieDetailCache = LruCache<Int, MovieDetailBundle>(60)
    private val tvDetailCache = LruCache<Int, TVDetailBundle>(60)
    private val recommendationsCache = LruCache<String, List<MediaItem>>(60)
    private val runtimeLabelCache = LruCache<String, String>(120)
    private val personDetailCache = LruCache<Int, PersonDetailBundle>(30)
    private val seasonEpisodesCache = LruCache<String, List<EpisodeItem>>(40)
    private val imdbIdCache = LruCache<String, String>(120)
    private val videosCache = LruCache<String, List<VideoItem>>(80)
    private val quickEnrichmentCache = LruCache<String, QuickCardEnrichment>(100)
    private val discoverCache = LruCache<String, PagedMediaResult>(60)
    private val platformFeedCache = LruCache<String, StreamingPlatformFeed>(24)
    private val platformRegionCache = LruCache<String, String>(24)
    private val cardChipsCache = LruCache<String, List<CardChip>>(100)
    private val reviewsCache = LruCache<String, List<TitleReview>>(60)

    fun trimMemory(aggressive: Boolean) {
        if (aggressive) {
            movieDetailCache.evictAll()
            tvDetailCache.evictAll()
            recommendationsCache.evictAll()
            personDetailCache.evictAll()
            seasonEpisodesCache.evictAll()
            videosCache.evictAll()
            quickEnrichmentCache.evictAll()
            discoverCache.evictAll()
            platformFeedCache.evictAll()
            cardChipsCache.evictAll()
            reviewsCache.evictAll()
        } else {
            movieDetailCache.trimToSize(16)
            tvDetailCache.trimToSize(16)
            recommendationsCache.trimToSize(16)
            personDetailCache.trimToSize(8)
            seasonEpisodesCache.trimToSize(12)
            videosCache.trimToSize(20)
            quickEnrichmentCache.trimToSize(24)
            discoverCache.trimToSize(12)
            platformFeedCache.trimToSize(6)
            cardChipsCache.trimToSize(24)
            reviewsCache.trimToSize(12)
        }
    }
    private val keywordIdCache = ConcurrentHashMap<String, Int>()
    private val browseTopicCache = ConcurrentHashMap<String, ResolvedBrowseTopic>()
    private val browseTopicsCacheFile by lazy { File(appContext.filesDir, "browse_topics_cache_v1.json") }
    private val topicResolveSemaphore = Semaphore(6)
    @Volatile
    private var browseTopicsDiskLoadedKey: String? = null
    @Volatile
    private var cachedProviderLogos: Map<Int, String>? = null

    private val sharedRequestScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightRequests = ConcurrentHashMap<String, Deferred<Any?>>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> coalesceInFlight(
        key: String,
        block: suspend () -> T
    ): T {
        val existing = inFlightRequests[key]
        if (existing != null && !existing.isCancelled) {
            return existing.await() as T
        }
        val created = sharedRequestScope.async { block() }
        val prior = inFlightRequests.putIfAbsent(key, created)
        val active = if (prior != null && !prior.isCancelled) {
            created.cancel()
            prior
        } else {
            if (prior != null) {
                inFlightRequests[key] = created
            }
            created.invokeOnCompletion {
                inFlightRequests.remove(key, created)
            }
            created
        }
        return active.await() as T
    }

    fun currentCachedHomeFeed(): HomeFeed? =
        if (cachedHomeFeedKey == effectiveKey) cachedHomeFeed else null

    suspend fun loadCachedHomeFeedFromDisk(): HomeFeed? = withContext(Dispatchers.IO) {
        val keySnapshot = effectiveKey
        if (keySnapshot.isEmpty() || !homeFeedCacheFile.exists()) return@withContext null
        runCatching {
            val raw = homeFeedCacheFile.readText()
            val envelope = json.decodeFromString<CachedHomeFeedEnvelope>(raw)
            if (envelope.keyHash != hashApiKey(keySnapshot)) return@withContext null
            cachedHomeFeedKey = keySnapshot
            cachedHomeFeed = envelope.feed
            envelope.feed
        }.getOrNull()
    }

    private suspend fun saveHomeFeedToDisk(keySnapshot: String, feed: HomeFeed) = withContext(Dispatchers.IO) {
        if (keySnapshot.isEmpty()) return@withContext
        runCatching {
            val envelope = CachedHomeFeedEnvelope(
                keyHash = hashApiKey(keySnapshot),
                savedAtMillis = System.currentTimeMillis(),
                feed = feed
            )
            val tmp = File(appContext.filesDir, "home_feed_cache_v1.json.tmp")
            tmp.writeText(json.encodeToString(envelope))
            if (!tmp.renameTo(homeFeedCacheFile)) {
                homeFeedCacheFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    private fun hashApiKey(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }
    }

    fun cachedMovieDetail(id: Int): MovieDetailBundle? = movieDetailCache.get(id)

    fun cachedTVDetail(id: Int): TVDetailBundle? = tvDetailCache.get(id)

    fun cachedRecommendations(id: Int, mediaType: MediaType): List<MediaItem>? {
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        return recommendationsCache.get("$type:$id")
    }

    fun cachedRuntimeOrSeasons(id: Int, mediaType: MediaType): String? {
        if (mediaType == MediaType.TV) {
            tvDetailCache.get(id)?.detail?.numberOfSeasons?.takeIf { it > 0 }?.let { count ->
                return if (count == 1) "1 Season" else "$count Seasons"
            }
            return runtimeLabelCache.get("tv:$id")?.takeIf { it.isNotEmpty() }
        }
        movieDetailCache.get(id)?.detail?.formattedRuntime?.takeIf { it.isNotEmpty() }?.let { return it }
        cachedHeroDetail(id)?.formattedRuntime?.takeIf { it.isNotEmpty() }?.let { return it }
        return runtimeLabelCache.get("movie:$id")?.takeIf { it.isNotEmpty() }
    }

    fun cachedHeroDetail(id: Int): MovieDetail? =
        currentCachedHomeFeed()?.heroes?.firstOrNull { it.id == id }

    fun setApiKey(key: String) {
        val trimmed = key.trim()
        prefs.edit().putString(keyPref, trimmed).apply()
        cachedHomeFeed = null
        cachedHomeFeedKey = null
        runCatching { homeFeedCacheFile.delete() }
        movieDetailCache.evictAll()
        tvDetailCache.evictAll()
        recommendationsCache.evictAll()
        runtimeLabelCache.evictAll()
        personDetailCache.evictAll()
        seasonEpisodesCache.evictAll()
        imdbIdCache.evictAll()
        videosCache.evictAll()
        quickEnrichmentCache.evictAll()
        discoverCache.evictAll()
        platformFeedCache.evictAll()
        platformRegionCache.evictAll()
        cachedProviderLogos = null
        cardChipsCache.evictAll()
        reviewsCache.evictAll()
        keywordIdCache.clear()
        browseTopicCache.clear()
        browseTopicsDiskLoadedKey = null
        runCatching { browseTopicsCacheFile.delete() }
        inFlightRequests.values.forEach { it.cancel() }
        inFlightRequests.clear()
        _userApiKey.value = trimmed
    }

    private val baseUrl = "https://api.themoviedb.org/3"

    private val json by lazy {
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }
    }

    private val client: OkHttpClient by lazy(okHttpClientProvider)

    @Serializable
    private data class CachedHomeFeedEnvelope(
        val keyHash: String,
        val savedAtMillis: Long,
        val feed: HomeFeed
    )

    @Serializable
    private data class PagedMedia(
        val page: Int = 1,
        val results: List<MediaItem> = emptyList(),
        @SerialName("total_pages") val totalPages: Int = 1,
        @SerialName("total_results") val totalResults: Int = 0
    )

    @Serializable
    private data class TMDBKeywordSearchItem(
        val id: Int = 0,
        val name: String = ""
    )

    @Serializable
    private data class TMDBKeywordSearchResponse(
        val page: Int = 1,
        val results: List<TMDBKeywordSearchItem> = emptyList()
    )

    @Serializable
    private data class CachedBrowseTopicEntry(
        val topicId: String,
        val withKeywords: String? = null,
        val totalCount: Int = 0,
        val isEligible: Boolean = false
    )

    @Serializable
    private data class CachedBrowseTopicsEnvelope(
        val keyHash: String,
        val savedAtMillis: Long,
        val keywordIds: Map<String, Int> = emptyMap(),
        val topics: Map<String, CachedBrowseTopicEntry> = emptyMap()
    )

    @Serializable
    private data class WatchProviderItem(
        @SerialName("provider_id") val providerId: Int,
        @SerialName("provider_name") val providerName: String = "",
        @SerialName("logo_path") val logoPath: String? = null
    )

    @Serializable
    private data class WatchProvidersResponse(
        val results: List<WatchProviderItem> = emptyList()
    )

    @Serializable
    private data class TMDBLogoAsset(
        @SerialName("file_path") val filePath: String,
        @SerialName("iso_639_1") val iso6391: String? = null,
        @SerialName("aspect_ratio") val aspectRatio: Double? = null,
        @SerialName("vote_average") val voteAverage: Double? = null,
        @SerialName("vote_count") val voteCount: Int? = null
    )

    @Serializable
    private data class TMDBImagesBlock(
        val logos: List<TMDBLogoAsset>? = null,
        val posters: List<TMDBLogoAsset>? = null
    )

    @Serializable
    private data class TMDBReleaseDateEntry(
        val certification: String? = null,
        val descriptors: List<String>? = null
    )

    @Serializable
    private data class TMDBCountryRelease(
        @SerialName("iso_3166_1") val iso31661: String,
        @SerialName("release_dates") val releaseDates: List<TMDBReleaseDateEntry> = emptyList()
    )

    @Serializable
    private data class TMDBReleaseDatesBlock(val results: List<TMDBCountryRelease>? = null)

    @Serializable
    private data class TMDBContentRatingEntry(
        @SerialName("iso_3166_1") val iso31661: String,
        val rating: String = "",
        val descriptors: List<String>? = null
    )

    @Serializable
    private data class TMDBContentRatingsBlock(val results: List<TMDBContentRatingEntry>? = null)

    @Serializable
    private data class TMDBKeyword(val name: String = "")

    @Serializable
    private data class TMDBKeywordsBlock(
        val keywords: List<TMDBKeyword>? = null,
        val results: List<TMDBKeyword>? = null
    ) {
        val names: List<String>
            get() = (keywords ?: results).orEmpty()
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
    }

    @Serializable
    private data class RuntimePayload(
        val runtime: Int? = null,
        @SerialName("number_of_seasons") val numberOfSeasons: Int? = null
    )

    @Serializable
    private data class CreditsBlock(
        val cast: List<CastMember> = emptyList(),
        val crew: List<CrewMember> = emptyList()
    )

    @Serializable
    private data class VideosBlock(val results: List<VideoItem> = emptyList())

    @Serializable
    private data class MovieAppendPayload(
        val id: Int,
        val title: String,
        val tagline: String? = null,
        val overview: String? = null,
        @SerialName("poster_path") val posterPath: String? = null,
        @SerialName("backdrop_path") val backdropPath: String? = null,
        @SerialName("release_date") val releaseDate: String? = null,
        val runtime: Int? = null,
        @SerialName("vote_average") val voteAverage: Double? = null,
        @SerialName("vote_count") val voteCount: Int? = null,
        val genres: List<Genre>? = null,
        val status: String? = null,
        val budget: Long? = null,
        val revenue: Long? = null,
        @SerialName("imdb_id") val imdbId: String? = null,
        @SerialName("external_ids") val externalIds: ExternalIDs? = null,
        val credits: CreditsBlock? = null,
        val videos: VideosBlock? = null,
        val recommendations: PagedMedia? = null,
        val similar: PagedMedia? = null,
        val images: TMDBImagesBlock? = null,
        @SerialName("release_dates") val releaseDates: TMDBReleaseDatesBlock? = null,
        val keywords: TMDBKeywordsBlock? = null,
        @SerialName("production_companies") val productionCompanies: List<ProductionCompany>? = null,
        @SerialName("spoken_languages") val spokenLanguages: List<SpokenLanguage>? = null,
        @SerialName("original_language") val originalLanguage: String? = null
    )

    @Serializable
    private data class TVAppendPayload(
        val id: Int,
        val name: String,
        val tagline: String? = null,
        val overview: String? = null,
        @SerialName("poster_path") val posterPath: String? = null,
        @SerialName("backdrop_path") val backdropPath: String? = null,
        @SerialName("first_air_date") val firstAirDate: String? = null,
        @SerialName("number_of_seasons") val numberOfSeasons: Int? = null,
        @SerialName("number_of_episodes") val numberOfEpisodes: Int? = null,
        @SerialName("vote_average") val voteAverage: Double? = null,
        @SerialName("vote_count") val voteCount: Int? = null,
        val genres: List<Genre>? = null,
        val status: String? = null,
        val seasons: List<SeasonInfo>? = null,
        @SerialName("external_ids") val externalIds: ExternalIDs? = null,
        val credits: CreditsBlock? = null,
        val videos: VideosBlock? = null,
        val recommendations: PagedMedia? = null,
        val similar: PagedMedia? = null,
        val images: TMDBImagesBlock? = null,
        @SerialName("content_ratings") val contentRatings: TMDBContentRatingsBlock? = null,
        val keywords: TMDBKeywordsBlock? = null,
        @SerialName("last_episode_to_air") val lastEpisodeToAir: LastEpisodeInfo? = null,
        @SerialName("production_companies") val productionCompanies: List<ProductionCompany>? = null,
        val networks: List<ProductionCompany>? = null,
        @SerialName("created_by") val createdBy: List<CreatorInfo>? = null,
        @SerialName("spoken_languages") val spokenLanguages: List<SpokenLanguage>? = null,
        @SerialName("original_language") val originalLanguage: String? = null
    )

    @Serializable
    private data class ChipMetaPayload(
        @SerialName("release_date") val releaseDate: String? = null,
        val tagline: String? = null,
        @SerialName("last_episode_to_air") val lastEpisodeToAir: LastEpisodeInfo? = null
    )

    @Serializable
    private data class ReviewAuthorDetails(
        val name: String? = null,
        val username: String? = null,
        val rating: Double? = null
    )

    @Serializable
    private data class TMDBReview(
        val id: String = "",
        val author: String? = null,
        @SerialName("author_details") val authorDetails: ReviewAuthorDetails? = null,
        val content: String = "",
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    private data class ReviewsResponse(
        val page: Int = 1,
        val results: List<TMDBReview> = emptyList(),
        @SerialName("total_pages") val totalPages: Int = 1
    )

    @Serializable
    private data class SeasonResponse(val episodes: List<EpisodeItem> = emptyList())

    @Serializable
    private data class PersonCrewCredit(
        val id: Int,
        val title: String? = null,
        val name: String? = null,
        val overview: String? = null,
        @SerialName("poster_path") val posterPath: String? = null,
        @SerialName("backdrop_path") val backdropPath: String? = null,
        @SerialName("vote_average") val voteAverage: Double? = null,
        @SerialName("release_date") val releaseDate: String? = null,
        @SerialName("first_air_date") val firstAirDate: String? = null,
        @SerialName("media_type") val mediaType: String? = null,
        @SerialName("genre_ids") val genreIds: List<Int>? = null,
        val job: String? = null,
        val department: String? = null
    ) {
        fun toMediaItem(): MediaItem = MediaItem(
            id = id,
            title = title,
            name = name,
            overview = overview,
            posterPath = posterPath,
            backdropPath = backdropPath,
            voteAverage = voteAverage,
            releaseDate = releaseDate,
            firstAirDate = firstAirDate,
            mediaType = mediaType,
            genreIds = genreIds
        )
    }

    @Serializable
    private data class CombinedCredits(
        val cast: List<MediaItem>? = null,
        val crew: List<PersonCrewCredit>? = null
    )

    @Serializable
    private data class PersonPayload(
        val id: Int,
        val name: String,
        val biography: String? = null,
        val birthday: String? = null,
        val deathday: String? = null,
        @SerialName("place_of_birth") val placeOfBirth: String? = null,
        @SerialName("known_for_department") val knownForDepartment: String? = null,
        @SerialName("profile_path") val profilePath: String? = null,
        @SerialName("combined_credits") val combinedCredits: CombinedCredits? = null
    )

    private fun buildTmdbRequest(
        endpoint: String,
        params: Map<String, String> = emptyMap(),
        bypassHttpCache: Boolean = false
    ): Request {
        val key = effectiveKey
        if (key.isEmpty()) {
            throw IOException("TMDB API Key missing. Please add your free TMDB API key in Settings.")
        }

        val isBearer = key.startsWith("ey") || key.length > 40
        val urlBuilder = "$baseUrl$endpoint".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        if (!isBearer) {
            urlBuilder.addQueryParameter("api_key", key)
        }

        val reqBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
        if (isBearer) {
            reqBuilder.header("Authorization", "Bearer $key")
        }
        if (bypassHttpCache) {
            reqBuilder.cacheControl(CacheControl.FORCE_NETWORK)
        }
        return reqBuilder.build()
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend inline fun <reified T> tmdbGet(
        endpoint: String,
        params: Map<String, String> = emptyMap(),
        bypassHttpCache: Boolean = false
    ): T = withContext(Dispatchers.IO) {
        val call = client.newCall(buildTmdbRequest(endpoint, params, bypassHttpCache))
        val cancelHandle = kotlin.coroutines.coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { call.cancel() }
            }
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 401) {
                        throw IOException("Invalid TMDB API key or token (HTTP 401).")
                    }
                    throw IOException("TMDB error HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty TMDB response")
                json.decodeFromStream<T>(body.byteStream())
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    private data class FeedSlot(
        val slug: String,
        val endpoint: String,
        val params: Map<String, String> = emptyMap(),
        val tagType: String? = null
    )

    private val allFeedSlots = listOf(
        FeedSlot("trending", "/trending/all/day"),
        FeedSlot("popularMovies", "/movie/popular", mapOf("page" to "1"), "movie"),
        FeedSlot("popularTV", "/tv/popular", mapOf("page" to "1"), "tv"),
        FeedSlot("nowPlaying", "/movie/now_playing", tagType = "movie"),
        FeedSlot("topRated", "/movie/top_rated", tagType = "movie"),
        FeedSlot("topTV", "/tv/top_rated", tagType = "tv"),
        FeedSlot("actionMovies", "/discover/movie", mapOf("with_genres" to "28", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("sciFiMovies", "/discover/movie", mapOf("with_genres" to "878", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("animationMovies", "/discover/movie", mapOf("with_genres" to "16", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("thrillerMovies", "/discover/movie", mapOf("with_genres" to "53", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("comedyMovies", "/discover/movie", mapOf("with_genres" to "35", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("horrorMovies", "/discover/movie", mapOf("with_genres" to "27", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("trendingTV", "/trending/tv/day", tagType = "tv"),
        FeedSlot("dramaTV", "/discover/tv", mapOf("with_genres" to "18", "sort_by" to "popularity.desc"), "tv"),
        FeedSlot("comedyTV", "/discover/tv", mapOf("with_genres" to "35", "sort_by" to "popularity.desc"), "tv"),
        FeedSlot("sciFiTV", "/discover/tv", mapOf("with_genres" to "10765", "sort_by" to "popularity.desc"), "tv"),
        FeedSlot("crimeTV", "/discover/tv", mapOf("with_genres" to "80", "sort_by" to "popularity.desc"), "tv")
    )

    private val animeFeedSlots = listOf(
        FeedSlot("animeTrendingTV", "/discover/tv", mapOf("with_genres" to "16", "with_original_language" to "ja", "sort_by" to "popularity.desc"), "tv"),
        FeedSlot("animeTopRatedTV", "/discover/tv", mapOf("with_genres" to "16", "with_original_language" to "ja", "sort_by" to "vote_average.desc", "vote_count.gte" to "200"), "tv"),
        FeedSlot("animeActionTV", "/discover/tv", mapOf("with_genres" to "16,10759", "with_original_language" to "ja", "sort_by" to "popularity.desc"), "tv"),
        FeedSlot("animeSciFiFantasyTV", "/discover/tv", mapOf("with_genres" to "16,10765", "with_original_language" to "ja", "sort_by" to "popularity.desc"), "tv"),
        FeedSlot("animePopularMovies", "/discover/movie", mapOf("with_genres" to "16", "with_original_language" to "ja", "sort_by" to "popularity.desc"), "movie"),
        FeedSlot("animeTopRatedMovies", "/discover/movie", mapOf("with_genres" to "16", "with_original_language" to "ja", "sort_by" to "vote_average.desc", "vote_count.gte" to "150"), "movie")
    )

    private fun initialSlugsFor(priority: String): Set<String> = when (priority.lowercase(Locale.US)) {
        "shows" -> setOf("trendingTV", "popularTV", "dramaTV")
        "movies" -> setOf("trending", "nowPlaying", "popularMovies")
        else -> setOf("trending", "popularMovies", "popularTV")
    }

    private fun mergeSlots(base: HomeFeed, results: Map<String, List<MediaItem>>, isFullFeed: Boolean): HomeFeed =
        base.copy(
            trending = results["trending"] ?: base.trending,
            popularMovies = results["popularMovies"] ?: base.popularMovies,
            popularTV = results["popularTV"] ?: base.popularTV,
            nowPlaying = results["nowPlaying"] ?: base.nowPlaying,
            topRated = results["topRated"] ?: base.topRated,
            topTV = results["topTV"] ?: base.topTV,
            actionMovies = results["actionMovies"] ?: base.actionMovies,
            sciFiMovies = results["sciFiMovies"] ?: base.sciFiMovies,
            animationMovies = results["animationMovies"] ?: base.animationMovies,
            thrillerMovies = results["thrillerMovies"] ?: base.thrillerMovies,
            comedyMovies = results["comedyMovies"] ?: base.comedyMovies,
            horrorMovies = results["horrorMovies"] ?: base.horrorMovies,
            trendingTV = results["trendingTV"] ?: base.trendingTV,
            dramaTV = results["dramaTV"] ?: base.dramaTV,
            comedyTV = results["comedyTV"] ?: base.comedyTV,
            sciFiTV = results["sciFiTV"] ?: base.sciFiTV,
            crimeTV = results["crimeTV"] ?: base.crimeTV,
            animeTrendingTV = results["animeTrendingTV"] ?: base.animeTrendingTV,
            animeTopRatedTV = results["animeTopRatedTV"] ?: base.animeTopRatedTV,
            animeActionTV = results["animeActionTV"] ?: base.animeActionTV,
            animeSciFiFantasyTV = results["animeSciFiFantasyTV"] ?: base.animeSciFiFantasyTV,
            animePopularMovies = results["animePopularMovies"] ?: base.animePopularMovies,
            animeTopRatedMovies = results["animeTopRatedMovies"] ?: base.animeTopRatedMovies,
            isFullFeed = isFullFeed
        )

    private suspend fun fetchSlots(
        slots: List<FeedSlot>,
        bypassHttpCache: Boolean
    ): Pair<Map<String, List<MediaItem>>, Throwable?> = coroutineScope {
        val deferred = slots.map { slot ->
            slot to async {
                try {
                    val res = tmdbGet<PagedMedia>(slot.endpoint, slot.params, bypassHttpCache)
                    Result.success(slot.tagType?.let { tagMediaType(res.results, it) } ?: res.results)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
        }
        val map = LinkedHashMap<String, List<MediaItem>>(slots.size)
        var firstError: Throwable? = null
        for ((slot, def) in deferred) {
            val outcome = def.await()
            outcome.onSuccess { map[slot.slug] = it }
                .onFailure {
                    if (it is CancellationException) throw it
                    if (firstError == null) firstError = it
                }
        }
        map to firstError
    }

    /**
     * Fetches only the first 3 above-the-fold rows for [priority] in parallel so the Home
     * screen paints quickly without waiting on all 17 rows or the unused 6-hero detail wave.
     */
    suspend fun fetchInitialHomeFeed(
        priority: String = "home",
        bypassHttpCache: Boolean = false
    ): HomeFeed {
        val keySnapshot = effectiveKey
        if (keySnapshot.isEmpty()) {
            throw IOException("TMDB API Key missing. Please add your free TMDB API key in Settings.")
        }
        val slugs = initialSlugsFor(priority)
        val slots = allFeedSlots.filter { it.slug in slugs }
        val (fetched, firstError) = fetchSlots(slots, bypassHttpCache)
        if (fetched.isEmpty() && firstError != null) {
            throw firstError
        }
        val existing = currentCachedHomeFeed()
        val base = existing ?: HomeFeed(isFullFeed = false)
        val merged = mergeSlots(base, fetched, isFullFeed = existing?.isFullFeed == true && !bypassHttpCache)
        cachedHomeFeedKey = keySnapshot
        cachedHomeFeed = merged
        if (existing == null || !existing.isFullFeed) {
            saveHomeFeedToDisk(keySnapshot, merged)
        }
        return merged
    }

    /**
     * Lazily loads the remaining lower-fold catalog rows and persists the full feed to disk.
     */
    suspend fun fetchRemainingHomeFeed(
        base: HomeFeed,
        priority: String = "home",
        bypassHttpCache: Boolean = false
    ): HomeFeed {
        val keySnapshot = effectiveKey
        if (keySnapshot.isEmpty()) return base
        val alreadyFetched = initialSlugsFor(priority)
        val remaining = allFeedSlots.filterNot { it.slug in alreadyFetched }
        val (fetched, _) = fetchSlots(remaining, bypassHttpCache)
        val latestBase = currentCachedHomeFeed() ?: base
        val merged = mergeSlots(latestBase, fetched, isFullFeed = true)
        cachedHomeFeedKey = keySnapshot
        cachedHomeFeed = merged
        saveHomeFeedToDisk(keySnapshot, merged)
        return merged
    }

    /**
     * Lazily loads the Japanese animation (Anime) showcase rows and persists them inside the
     * shared disk-cached [HomeFeed] so subsequent visits to the Anime tab paint instantly.
     */
    suspend fun fetchAnimeHomeFeed(
        base: HomeFeed? = null,
        bypassHttpCache: Boolean = false
    ): HomeFeed {
        val keySnapshot = effectiveKey
        val fallbackBase = base ?: currentCachedHomeFeed() ?: HomeFeed(isFullFeed = false)
        if (keySnapshot.isEmpty()) return fallbackBase
        val (fetched, _) = fetchSlots(animeFeedSlots, bypassHttpCache)
        val latestBase = currentCachedHomeFeed() ?: fallbackBase
        val merged = mergeSlots(latestBase, fetched, isFullFeed = latestBase.isFullFeed)
        cachedHomeFeedKey = keySnapshot
        cachedHomeFeed = merged
        saveHomeFeedToDisk(keySnapshot, merged)
        return merged
    }

    private fun tagMediaType(items: List<MediaItem>, type: String): List<MediaItem> =
        items.map { item -> if (item.mediaType != null) item else item.copy(mediaType = type) }

    fun defaultWatchRegion(): String {
        val code = Locale.getDefault().country.trim().uppercase(Locale.US)
        return if (code.length == 2 && code.all { it in 'A'..'Z' }) code else "US"
    }

    /**
     * Fetches official TMDB watch-provider square logo URLs keyed by TMDB provider_id.
     * Cached in memory so Home Streaming Platform cards render crisp logos without repeat requests.
     */
    suspend fun fetchWatchProviderLogos(): Map<Int, String> {
        cachedProviderLogos?.let { return it }
        if (!hasKey) return emptyMap()
        return coalesceInFlight("watch_provider_logos:$effectiveKey") {
            cachedProviderLogos?.let { return@coalesceInFlight it }
            val fetched = runCatching {
                val res = tmdbGet<WatchProvidersResponse>(
                    endpoint = "/watch/providers/movie",
                    params = mapOf("language" to "en-US")
                )
                res.results.mapNotNull { item ->
                    val path = item.logoPath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    item.providerId to "https://image.tmdb.org/t/p/w185$path"
                }.toMap()
            }.getOrDefault(emptyMap())
            if (fetched.isNotEmpty()) {
                cachedProviderLogos = fetched
            }
            fetched
        }
    }

    /**
     * Loads a subsequent page for any Home feed slot (used for infinite horizontal Home rows).
     */
    suspend fun fetchHomeSlotPage(slug: String, page: Int): PagedMediaResult {
        if (!hasKey) return PagedMediaResult(emptyList(), page, page)
        val slot = allFeedSlots.firstOrNull { it.slug == slug }
            ?: animeFeedSlots.firstOrNull { it.slug == slug }
            ?: return PagedMediaResult(emptyList(), page, page)
        val safePage = page.coerceAtLeast(1)
        val params = LinkedHashMap<String, String>(slot.params)
        params["page"] = safePage.toString()
        val res = tmdbGet<PagedMedia>(slot.endpoint, params)
        val tagged = slot.tagType?.let { tagMediaType(res.results, it) } ?: res.results
        val cleaned = tagged.filter { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
        return PagedMediaResult(
            items = cleaned,
            page = res.page.coerceAtLeast(safePage),
            totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(25)
        )
    }

    suspend fun search(query: String, category: String = "all", genreId: String? = null): List<MediaItem> =
        searchPaged(query = query, category = category, genreId = genreId, page = 1).items

    /**
     * Paginated search & search-recommendations endpoint supporting infinite scrolling across
     * free-text search, genre shortcuts, Movies/Series filters, and default recommendations.
     */
    suspend fun searchPaged(
        query: String,
        category: String = "all",
        genreId: String? = null,
        page: Int = 1
    ): PagedMediaResult {
        val safePage = page.coerceAtLeast(1)
        val pageStr = safePage.toString()
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            val endpoint = when (category) {
                "movie" -> "/search/movie"
                "tv" -> "/search/tv"
                "person" -> "/search/person"
                else -> "/search/multi"
            }
            val res = tmdbGet<PagedMedia>(
                endpoint = endpoint,
                params = mapOf("query" to trimmed, "include_adult" to "false", "page" to pageStr)
            )
            val items = if (category == "movie" || category == "tv" || category == "person") {
                tagMediaType(res.results, category)
            } else {
                res.results
            }
            return PagedMediaResult(
                items = items,
                page = res.page.coerceAtLeast(safePage),
                totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(50)
            )
        }

        if (!genreId.isNullOrEmpty() && (category == "movie" || category == "tv")) {
            val res = tmdbGet<PagedMedia>(
                endpoint = "/discover/$category",
                params = mapOf(
                    "with_genres" to genreId,
                    "sort_by" to "popularity.desc",
                    "include_adult" to "false",
                    "page" to pageStr
                )
            )
            return PagedMediaResult(
                items = tagMediaType(res.results, category).filter { !it.posterPath.isNullOrBlank() },
                page = res.page.coerceAtLeast(safePage),
                totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(50)
            )
        }

        if (category == "movie") {
            val res = tmdbGet<PagedMedia>("/movie/popular", mapOf("page" to pageStr))
            return PagedMediaResult(
                items = tagMediaType(res.results, "movie").filter { !it.posterPath.isNullOrBlank() },
                page = res.page.coerceAtLeast(safePage),
                totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(50)
            )
        }
        if (category == "tv") {
            val res = tmdbGet<PagedMedia>("/tv/popular", mapOf("page" to pageStr))
            return PagedMediaResult(
                items = tagMediaType(res.results, "tv").filter { !it.posterPath.isNullOrBlank() },
                page = res.page.coerceAtLeast(safePage),
                totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(50)
            )
        }
        // Default Search Recommendations: paginate weekly trending across movies & TV
        val res = tmdbGet<PagedMedia>("/trending/all/week", mapOf("page" to pageStr))
        return PagedMediaResult(
            items = res.results.filter { it.resolvedMediaType != MediaType.PERSON && !it.posterPath.isNullOrBlank() },
            page = res.page.coerceAtLeast(safePage),
            totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(50)
        )
    }

    /**
     * Discovers movies and/or TV series filtered by original language, genre/mood IDs,
     * and optional streaming watch provider IDs.
     */
    suspend fun discover(
        mediaType: String = "all",
        languageCode: String? = null,
        movieGenreIds: String? = null,
        tvGenreIds: String? = null,
        sortMode: String = "popular",
        page: Int = 1,
        watchProviderIds: String? = null,
        watchRegion: String? = null,
        monetizationTypes: String? = null,
        minVoteAverage: Double? = null
    ): List<MediaItem> = discoverPaged(
        mediaType = mediaType,
        languageCode = languageCode,
        movieGenreIds = movieGenreIds,
        tvGenreIds = tvGenreIds,
        sortMode = sortMode,
        page = page,
        watchProviderIds = watchProviderIds,
        watchRegion = watchRegion,
        monetizationTypes = monetizationTypes,
        minVoteAverage = minVoteAverage
    ).items

    suspend fun discoverPaged(
        mediaType: String = "all",
        languageCode: String? = null,
        movieGenreIds: String? = null,
        tvGenreIds: String? = null,
        sortMode: String = "popular",
        page: Int = 1,
        watchProviderIds: String? = null,
        watchRegion: String? = null,
        monetizationTypes: String? = null,
        minVoteAverage: Double? = null,
        companyId: Int? = null,
        networkId: Int? = null,
        releaseDateGte: String? = null,
        releaseDateLte: String? = null,
        withKeywords: String? = null
    ): PagedMediaResult {
        val normalizedType = when (mediaType) {
            "movie", "tv" -> mediaType
            else -> "all"
        }
        val lang = languageCode?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val mGenres = movieGenreIds?.trim()?.takeIf { it.isNotEmpty() }
        val tGenres = tvGenreIds?.trim()?.takeIf { it.isNotEmpty() }
        val keywordsParam = withKeywords?.trim()?.takeIf { it.isNotEmpty() }
        val providers = watchProviderIds?.trim()?.takeIf { it.isNotEmpty() }
        val region = watchRegion?.trim()?.uppercase(Locale.US)?.takeIf { it.length == 2 }
            ?: if (providers != null) defaultWatchRegion() else null
        val monetization = monetizationTypes?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (providers != null) "flatrate" else null
        val dateGte = releaseDateGte?.trim()?.takeIf { it.isNotEmpty() }
        val dateLte = releaseDateLte?.trim()?.takeIf { it.isNotEmpty() }
        val minVoteKey = minVoteAverage?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
        val safePage = page.coerceAtLeast(1)
        val cacheKey = "$normalizedType|${lang.orEmpty()}|${mGenres.orEmpty()}|${tGenres.orEmpty()}|$sortMode|$safePage|${providers.orEmpty()}|${region.orEmpty()}|${monetization.orEmpty()}|$minVoteKey|c=${companyId ?: ""}|n=${networkId ?: ""}|g=${dateGte.orEmpty()}|l=${dateLte.orEmpty()}|kw=${keywordsParam.orEmpty()}"
        discoverCache.get(cacheKey)?.let { return it }

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val minVotes = when {
            (companyId != null || networkId != null) && sortMode == "top_rated" -> "25"
            providers != null && sortMode == "top_rated" -> "50"
            keywordsParam != null && sortMode == "top_rated" -> if (lang != null && lang != "en") "20" else "50"
            lang != null && lang != "en" -> "30"
            else -> "100"
        }

        suspend fun fetchFor(type: String, effectiveRegion: String?): PagedMediaResult {
            val isTv = type == "tv"
            val params = LinkedHashMap<String, String>()
            params["include_adult"] = "false"
            params["page"] = safePage.toString()
            when (sortMode) {
                "top_rated" -> {
                    params["sort_by"] = "vote_average.desc"
                    params["vote_count.gte"] = minVotes
                }
                "newest" -> {
                    params["sort_by"] = if (isTv) "first_air_date.desc" else "primary_release_date.desc"
                    params[if (isTv) "first_air_date.lte" else "primary_release_date.lte"] = today
                    params["vote_count.gte"] = when {
                        companyId != null || networkId != null -> "3"
                        providers != null -> "5"
                        keywordsParam != null -> "5"
                        lang != null && lang != "en" -> "5"
                        else -> "15"
                    }
                }
                else -> {
                    params["sort_by"] = "popularity.desc"
                }
            }
            if (dateGte != null) {
                params[if (isTv) "first_air_date.gte" else "primary_release_date.gte"] = dateGte
            }
            if (dateLte != null) {
                val lteKey = if (isTv) "first_air_date.lte" else "primary_release_date.lte"
                params[lteKey] = params[lteKey]?.let { existing -> minOf(existing, dateLte) } ?: dateLte
            }
            if (minVoteAverage != null) {
                params["vote_average.gte"] = String.format(Locale.US, "%.1f", minVoteAverage)
                if (!params.containsKey("vote_count.gte")) {
                    params["vote_count.gte"] = if (providers != null) "40" else "80"
                }
            }
            if (lang != null) {
                params["with_original_language"] = lang
            }
            val genreParam = if (isTv) tGenres else mGenres
            if (genreParam != null) {
                params["with_genres"] = genreParam
            }
            if (keywordsParam != null) {
                params["with_keywords"] = keywordsParam
            }
            if (isTv && networkId != null) {
                params["with_networks"] = networkId.toString()
            } else if (companyId != null) {
                params["with_companies"] = companyId.toString()
            }
            if (providers != null && effectiveRegion != null) {
                params["with_watch_providers"] = providers
                params["watch_region"] = effectiveRegion
                if (monetization != null) {
                    params["with_watch_monetization_types"] = monetization
                }
            }
            val res = tmdbGet<PagedMedia>("/discover/$type", params)
            val cleaned = tagMediaType(res.results, type).filter { !it.posterPath.isNullOrBlank() }
            return PagedMediaResult(
                items = cleaned,
                page = res.page.coerceAtLeast(safePage),
                totalPages = res.totalPages.coerceAtLeast(safePage).coerceAtMost(50),
                totalResults = if (res.totalResults > 0) res.totalResults else cleaned.size
            )
        }

        suspend fun executeForRegion(effectiveRegion: String?): PagedMediaResult = when (normalizedType) {
            "movie" -> fetchFor("movie", effectiveRegion)
            "tv" -> fetchFor("tv", effectiveRegion)
            else -> coroutineScope {
                val moviesDef = async {
                    try {
                        Result.success(fetchFor("movie", effectiveRegion))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                val tvDef = async {
                    try {
                        Result.success(fetchFor("tv", effectiveRegion))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                val moviesRes = moviesDef.await()
                val tvRes = tvDef.await()
                if (moviesRes.isFailure && tvRes.isFailure) {
                    throw (moviesRes.exceptionOrNull() ?: tvRes.exceptionOrNull()!!)
                }
                val moviesPage = moviesRes.getOrNull()
                val tvPage = tvRes.getOrNull()
                val movies = moviesPage?.items.orEmpty()
                val shows = tvPage?.items.orEmpty()
                val maxTotalPages = maxOf(moviesPage?.totalPages ?: 1, tvPage?.totalPages ?: 1)
                val combinedTotalResults = (moviesPage?.totalResults ?: 0) + (tvPage?.totalResults ?: 0)
                if (movies.isEmpty() && shows.isEmpty()) {
                    return@coroutineScope PagedMediaResult(emptyList(), safePage, safePage, 0)
                }
                val merged = when (sortMode) {
                    "top_rated" -> (movies + shows).sortedByDescending { it.voteAverage ?: 0.0 }
                    "newest" -> (movies + shows).sortedByDescending { it.releaseDate ?: it.firstAirDate ?: "" }
                    else -> {
                        val interleaved = ArrayList<MediaItem>(movies.size + shows.size)
                        val maxLen = maxOf(movies.size, shows.size)
                        for (i in 0 until maxLen) {
                            if (i < movies.size) interleaved.add(movies[i])
                            if (i < shows.size) interleaved.add(shows[i])
                        }
                        interleaved
                    }
                }.distinctBy { "${it.mediaType ?: "m"}:${it.id}" }
                PagedMediaResult(
                    items = merged,
                    page = safePage,
                    totalPages = maxTotalPages,
                    totalResults = combinedTotalResults
                )
            }
        }

        var result = executeForRegion(region)
        // If a streaming provider has no local-region availability (e.g. Hulu outside US), fall back to US catalog.
        if (providers != null && safePage == 1 && result.items.isEmpty() && region != null && region != "US") {
            result = executeForRegion("US")
        }

        if (result.items.isNotEmpty()) {
            discoverCache.put(cacheKey, result)
        }
        return result
    }

    fun cachedBrowseTopicsSnapshot(): Map<String, ResolvedBrowseTopic> =
        browseTopicCache.toMap()

    private suspend fun loadBrowseTopicsCacheFromDisk() = withContext(Dispatchers.IO) {
        val keySnapshot = effectiveKey
        if (keySnapshot.isEmpty() || browseTopicsDiskLoadedKey == keySnapshot) return@withContext
        browseTopicsDiskLoadedKey = keySnapshot
        if (!browseTopicsCacheFile.exists()) return@withContext
        runCatching {
            val raw = browseTopicsCacheFile.readText()
            val envelope = json.decodeFromString<CachedBrowseTopicsEnvelope>(raw)
            val ageMs = System.currentTimeMillis() - envelope.savedAtMillis
            if (envelope.keyHash != hashApiKey(keySnapshot) || ageMs > 7L * 24L * 60L * 60L * 1000L) {
                return@runCatching
            }
            envelope.keywordIds.forEach { (term, id) ->
                keywordIdCache.putIfAbsent(term, id)
            }
            envelope.topics.forEach { (topicId, entry) ->
                browseTopicCache.putIfAbsent(
                    topicId,
                    ResolvedBrowseTopic(
                        topicId = entry.topicId,
                        withKeywords = entry.withKeywords,
                        totalCount = entry.totalCount,
                        isEligible = entry.isEligible
                    )
                )
            }
        }
    }

    private suspend fun saveBrowseTopicsCacheToDisk() = withContext(Dispatchers.IO) {
        val keySnapshot = effectiveKey
        if (keySnapshot.isEmpty()) return@withContext
        runCatching {
            val envelope = CachedBrowseTopicsEnvelope(
                keyHash = hashApiKey(keySnapshot),
                savedAtMillis = System.currentTimeMillis(),
                keywordIds = keywordIdCache.toMap(),
                topics = browseTopicCache.mapValues { (_, resolved) ->
                    CachedBrowseTopicEntry(
                        topicId = resolved.topicId,
                        withKeywords = resolved.withKeywords,
                        totalCount = resolved.totalCount,
                        isEligible = resolved.isEligible
                    )
                }
            )
            val tmp = File(appContext.filesDir, "browse_topics_cache_v1.json.tmp")
            tmp.writeText(json.encodeToString(envelope))
            if (!tmp.renameTo(browseTopicsCacheFile)) {
                browseTopicsCacheFile.writeText(json.encodeToString(envelope))
                tmp.delete()
            }
        }
    }

    /**
     * Resolves a single TMDB keyword term via /search/keyword, verifies the match strictly,
     * and caches both hits and verified misses (-1 sentinel) in memory/disk.
     */
    suspend fun resolveKeywordId(term: String): Int? {
        val norm = normalizeKeywordText(term)
        if (norm.isEmpty() || effectiveKey.isEmpty()) return null
        keywordIdCache[norm]?.let { cached ->
            return cached.takeIf { it > 0 }
        }
        return coalesceInFlight("kw_search:$norm") {
            keywordIdCache[norm]?.let { cached ->
                return@coalesceInFlight cached.takeIf { it > 0 }
            }
            val res = try {
                tmdbGet<TMDBKeywordSearchResponse>(
                    endpoint = "/search/keyword",
                    params = mapOf("query" to term.trim(), "page" to "1")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Transient network error: do not poison cache with a permanent miss.
                return@coalesceInFlight null
            }
            val matchedId = selectVerifiedKeywordId(
                query = term,
                candidates = res.results.map { it.id to it.name }
            )
            keywordIdCache[norm] = matchedId ?: -1
            matchedId
        }
    }

    /**
     * Resolves all keyword terms for a Categories topic, combines them (OR `|` / AND `,`),
     * and checks total TMDB titles across Movies + Series with no other filters.
     */
    suspend fun resolveSingleBrowseTopic(topic: BrowseTopicDefinition): ResolvedBrowseTopic {
        browseTopicCache[topic.id]?.let { return it }
        loadBrowseTopicsCacheFromDisk()
        browseTopicCache[topic.id]?.let { return it }
        return coalesceInFlight("browse_topic:${topic.id}") {
            browseTopicCache[topic.id]?.let { return@coalesceInFlight it }
            val uniqueTerms = topic.keywordGroups.flatten().distinctBy { normalizeKeywordText(it) }
            val resolvedMap = HashMap<String, Int?>(uniqueTerms.size)
            for (term in uniqueTerms) {
                val norm = normalizeKeywordText(term)
                resolvedMap[norm] = resolveKeywordId(term)
            }
            val withKeywords = buildTmdbKeywordsParam(topic.keywordGroups, resolvedMap)
            if (withKeywords == null) {
                val miss = ResolvedBrowseTopic(
                    topicId = topic.id,
                    withKeywords = null,
                    totalCount = 0,
                    isEligible = false
                )
                browseTopicCache[topic.id] = miss
                return@coalesceInFlight miss
            }

            val totalCount = coroutineScope {
                val movieCountDef = async {
                    runCatching {
                        val params = LinkedHashMap<String, String>()
                        params["include_adult"] = "false"
                        params["page"] = "1"
                        params["with_keywords"] = withKeywords
                        topic.movieGenreIds?.takeIf { it.isNotBlank() }?.let { params["with_genres"] = it }
                        tmdbGet<PagedMedia>("/discover/movie", params).totalResults
                    }.getOrDefault(0)
                }
                val tvCountDef = async {
                    runCatching {
                        val params = LinkedHashMap<String, String>()
                        params["include_adult"] = "false"
                        params["page"] = "1"
                        params["with_keywords"] = withKeywords
                        topic.tvGenreIds?.takeIf { it.isNotBlank() }?.let { params["with_genres"] = it }
                        tmdbGet<PagedMedia>("/discover/tv", params).totalResults
                    }.getOrDefault(0)
                }
                movieCountDef.await() + tvCountDef.await()
            }
            val resolved = ResolvedBrowseTopic(
                topicId = topic.id,
                withKeywords = withKeywords,
                totalCount = totalCount,
                isEligible = totalCount >= MIN_TOPIC_TITLE_COUNT
            )
            browseTopicCache[topic.id] = resolved
            resolved
        }
    }

    /**
     * Resolves and verifies all Topics in [groups], using disk cache first and bounded concurrency
     * for uncached topics so the TMDB rate limit is never hit.
     */
    suspend fun loadEligibleBrowseTopics(groups: List<BrowseTopicGroup>): Map<String, ResolvedBrowseTopic> {
        if (effectiveKey.isEmpty()) return emptyMap()
        loadBrowseTopicsCacheFromDisk()
        val allTopics = groups.flatMap { it.topics }
        val missing = allTopics.filter { !browseTopicCache.containsKey(it.id) }
        if (missing.isEmpty()) {
            return browseTopicCache.toMap()
        }
        coroutineScope {
            missing.map { topic ->
                async {
                    topicResolveSemaphore.withPermit {
                        runCatching { resolveSingleBrowseTopic(topic) }
                    }
                }
            }.forEach { it.await() }
        }
        saveBrowseTopicsCacheToDisk()
        return browseTopicCache.toMap()
    }

    /**
     * Resolves the best TMDB watch_region for a given StreamingPlatform (local country if supported,
     * otherwise falls back to US so every platform catalog is rich worldwide).
     */
    suspend fun resolveWatchRegionForPlatform(platform: StreamingPlatform): String {
        platformRegionCache.get(platform.id)?.let { return it }
        val preferred = defaultWatchRegion()
        val fallbackRegion = platform.defaultRegion.uppercase(Locale.US)
        if (preferred == fallbackRegion) {
            platformRegionCache.put(platform.id, fallbackRegion)
            return fallbackRegion
        }
        return coalesceInFlight("platform_region:${platform.id}:$preferred") {
            platformRegionCache.get(platform.id)?.let { return@coalesceInFlight it }
            val probe = runCatching {
                discoverPaged(
                    mediaType = "all",
                    sortMode = "popular",
                    page = 1,
                    watchProviderIds = platform.providerIds,
                    watchRegion = preferred,
                    monetizationTypes = platform.monetizationTypes
                )
            }.getOrNull()
            val chosen = if (probe != null && probe.items.size >= 6) preferred else fallbackRegion
            platformRegionCache.put(platform.id, chosen)
            chosen
        }
    }

    fun cachedStreamingPlatformHub(platformId: String, mediaType: String): StreamingPlatformFeed? =
        platformFeedCache.get("$platformId|$mediaType")

    /**
     * Fetches a full Home-style streaming platform feed (Top 10, New Releases, Recommended,
     * Top Rated, Trending, and Genre rows) filtered by All / Movies / TV Shows.
     */
    suspend fun fetchStreamingPlatformHub(
        platform: StreamingPlatform,
        mediaType: String = "all"
    ): StreamingPlatformFeed {
        val normalizedType = when (mediaType) {
            "movie", "tv" -> mediaType
            else -> "all"
        }
        val cacheKey = "${platform.id}|$normalizedType"
        platformFeedCache.get(cacheKey)?.let { return it }

        return coalesceInFlight("platform_hub:$cacheKey") {
            platformFeedCache.get(cacheKey)?.let { return@coalesceInFlight it }
            val region = resolveWatchRegionForPlatform(platform)
        val specs = listOf(
            StreamingPlatformRowSpec(
                id = "top10",
                title = "Top 10 on ${platform.name}",
                sortMode = "popular",
                isRanked = true
            ),
            StreamingPlatformRowSpec(
                id = "new_releases",
                title = "New on ${platform.name}",
                sortMode = "newest"
            ),
            StreamingPlatformRowSpec(
                id = "recommended",
                title = "Recommended on ${platform.name}",
                sortMode = "popular",
                minVoteAverage = 7.2
            ),
            StreamingPlatformRowSpec(
                id = "top_rated",
                title = "Top Rated",
                sortMode = "top_rated"
            ),
            StreamingPlatformRowSpec(
                id = "popular",
                title = "Trending & Popular",
                sortMode = "popular"
            ),
            StreamingPlatformRowSpec(
                id = "action",
                title = "Action & Adventure",
                sortMode = "popular",
                movieGenreIds = "28",
                tvGenreIds = "10759"
            ),
            StreamingPlatformRowSpec(
                id = "drama",
                title = "Drama",
                sortMode = "popular",
                movieGenreIds = "18",
                tvGenreIds = "18"
            ),
            StreamingPlatformRowSpec(
                id = "comedy",
                title = "Comedy",
                sortMode = "popular",
                movieGenreIds = "35",
                tvGenreIds = "35"
            ),
            StreamingPlatformRowSpec(
                id = "scifi",
                title = "Sci-Fi & Fantasy",
                sortMode = "popular",
                movieGenreIds = "878|14",
                tvGenreIds = "10765"
            ),
            StreamingPlatformRowSpec(
                id = "thriller",
                title = "Crime & Thrillers",
                sortMode = "popular",
                movieGenreIds = "53|80",
                tvGenreIds = "80|9648"
            ),
            StreamingPlatformRowSpec(
                id = "animation",
                title = "Animation & Anime",
                sortMode = "popular",
                movieGenreIds = "16",
                tvGenreIds = "16"
            )
        )

        val fetchedRows = coroutineScope {
            // Share page 1 popular fetch between Top 10 (first 10) and Trending & Popular (remaining + page 2).
            val deferred = specs.map { spec ->
                spec to async {
                    runCatching {
                        val pageToLoad = if (spec.id == "popular") 2 else 1
                        discoverPaged(
                            mediaType = normalizedType,
                            movieGenreIds = spec.movieGenreIds,
                            tvGenreIds = spec.tvGenreIds,
                            sortMode = spec.sortMode,
                            page = pageToLoad,
                            watchProviderIds = platform.providerIds,
                            watchRegion = region,
                            monetizationTypes = platform.monetizationTypes,
                            minVoteAverage = spec.minVoteAverage
                        )
                    }.getOrNull()
                }
            }
            deferred.mapNotNull { (spec, def) ->
                val paged = def.await() ?: return@mapNotNull null
                if (paged.items.isEmpty()) return@mapNotNull null
                val rowItems = if (spec.isRanked) paged.items.take(10) else paged.items
                StreamingPlatformRow(
                    spec = spec,
                    items = rowItems,
                    currentPage = paged.page,
                    canLoadMore = !spec.isRanked && paged.hasMore
                )
            }
        }

        val feed = StreamingPlatformFeed(
            platform = platform,
            mediaType = normalizedType,
            region = region,
            rows = fetchedRows
        )
        if (fetchedRows.isNotEmpty()) {
            platformFeedCache.put(cacheKey, feed)
        }
        feed
        }
    }

    suspend fun fetchStreamingPlatformRowPage(
        platform: StreamingPlatform,
        spec: StreamingPlatformRowSpec,
        mediaType: String,
        region: String,
        page: Int
    ): PagedMediaResult = discoverPaged(
        mediaType = mediaType,
        movieGenreIds = spec.movieGenreIds,
        tvGenreIds = spec.tvGenreIds,
        sortMode = spec.sortMode,
        page = page,
        watchProviderIds = platform.providerIds,
        watchRegion = region,
        monetizationTypes = platform.monetizationTypes,
        minVoteAverage = spec.minVoteAverage
    )

    suspend fun fetchMovieDetail(id: Int): MovieDetailBundle {
        movieDetailCache.get(id)?.let { return it }
        return coalesceInFlight("movie_detail:$id") {
            movieDetailCache.get(id)?.let { return@coalesceInFlight it }
            val payload = tmdbGet<MovieAppendPayload>(
            endpoint = "/movie/$id",
            params = mapOf(
                "append_to_response" to "videos,credits,external_ids,images,release_dates,keywords",
                "include_image_language" to "en,null"
            )
        )
        val detail = MovieDetail(
            id = payload.id,
            title = payload.title,
            tagline = payload.tagline,
            overview = payload.overview,
            posterPath = payload.posterPath,
            backdropPath = payload.backdropPath,
            releaseDate = payload.releaseDate,
            runtime = payload.runtime,
            voteAverage = payload.voteAverage,
            voteCount = payload.voteCount,
            genres = payload.genres,
            status = payload.status,
            budget = payload.budget,
            revenue = payload.revenue,
            imdbId = payload.imdbId,
            externalIds = payload.externalIds,
            logoPath = selectBestLogoPath(payload.images?.logos),
            certification = selectMovieCertification(payload.releaseDates?.results),
            keywords = payload.keywords?.names.orEmpty(),
            contentWarnings = selectMovieContentWarnings(payload.releaseDates?.results),
            productionCompanies = payload.productionCompanies.orEmpty(),
            spokenLanguages = payload.spokenLanguages.orEmpty(),
            originalLanguage = payload.originalLanguage
        )
        val allVideos = payload.videos?.results.orEmpty()
        val trailer = selectBestTrailer(allVideos)
        val bundle = MovieDetailBundle(
            detail = detail,
            cast = payload.credits?.cast.orEmpty(),
            trailer = trailer,
            recommendations = recommendationsCache.get("movie:$id").orEmpty(),
            videos = allVideos,
            crew = selectKeyCrew(payload.credits?.crew)
        )
        movieDetailCache.put(id, bundle)
        if (detail.formattedRuntime.isNotEmpty()) {
            runtimeLabelCache.put("movie:$id", detail.formattedRuntime)
        }
        bundle
        }
    }

    suspend fun fetchTVDetail(id: Int): TVDetailBundle {
        tvDetailCache.get(id)?.let { return it }
        return coalesceInFlight("tv_detail:$id") {
            tvDetailCache.get(id)?.let { return@coalesceInFlight it }
            val payload = tmdbGet<TVAppendPayload>(
            endpoint = "/tv/$id",
            params = mapOf(
                "append_to_response" to "videos,credits,external_ids,images,content_ratings,keywords",
                "include_image_language" to "en,null"
            )
        )
        val detail = ShowDetail(
            id = payload.id,
            name = payload.name,
            tagline = payload.tagline,
            overview = payload.overview,
            posterPath = payload.posterPath,
            backdropPath = payload.backdropPath,
            firstAirDate = payload.firstAirDate,
            numberOfSeasons = payload.numberOfSeasons,
            numberOfEpisodes = payload.numberOfEpisodes,
            voteAverage = payload.voteAverage,
            voteCount = payload.voteCount,
            genres = payload.genres,
            status = payload.status,
            seasons = payload.seasons,
            externalIds = payload.externalIds,
            logoPath = selectBestLogoPath(payload.images?.logos),
            certification = selectTVCertification(payload.contentRatings?.results),
            keywords = payload.keywords?.names.orEmpty(),
            contentWarnings = selectTVContentWarnings(payload.contentRatings?.results),
            lastEpisodeToAir = payload.lastEpisodeToAir,
            productionCompanies = payload.productionCompanies.orEmpty(),
            networks = payload.networks.orEmpty(),
            spokenLanguages = payload.spokenLanguages.orEmpty(),
            originalLanguage = payload.originalLanguage
        )
        val allVideos = payload.videos?.results.orEmpty()
        val trailer = selectBestTrailer(allVideos)
        val creatorsAsCrew = payload.createdBy.orEmpty().map { creator ->
            CrewMember(
                id = creator.id,
                name = creator.name,
                job = "Creator",
                department = "Directing",
                profilePath = creator.profilePath
            )
        }
        val combinedCrew = selectKeyCrew(creatorsAsCrew + payload.credits?.crew.orEmpty())
        val bundle = TVDetailBundle(
            detail = detail,
            cast = payload.credits?.cast.orEmpty(),
            trailer = trailer,
            recommendations = recommendationsCache.get("tv:$id").orEmpty(),
            videos = allVideos,
            crew = combinedCrew
        )
        tvDetailCache.put(id, bundle)
        detail.numberOfSeasons?.takeIf { it > 0 }?.let { count ->
            runtimeLabelCache.put("tv:$id", if (count == 1) "1 Season" else "$count Seasons")
        }
        bundle
        }
    }

    suspend fun fetchRecommendations(id: Int, mediaType: MediaType): List<MediaItem> =
        fetchRecommendationsPage(id = id, mediaType = mediaType, page = 1).items

    /**
     * Paginated "More Like This" recommendations: fetches `/recommendations?page=N` and also
     * blends `/similar?page=N` when recommendations are sparse or exhausted, enabling deep infinite scroll.
     */
    suspend fun fetchRecommendationsPage(
        id: Int,
        mediaType: MediaType,
        page: Int = 1
    ): PagedMediaResult {
        if (mediaType == MediaType.PERSON || id <= 0 || !hasKey) {
            return PagedMediaResult(emptyList(), page, page)
        }
        val safePage = page.coerceAtLeast(1)
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:$id"
        if (safePage == 1) {
            val primary = runCatching {
                tmdbGet<PagedMedia>("/$type/$id/recommendations", mapOf("page" to "1"))
            }.getOrNull()
            val primaryItems = primary?.results.orEmpty()
            val combined = if (primaryItems.size >= 10) {
                primaryItems
            } else {
                val similar = runCatching {
                    tmdbGet<PagedMedia>("/$type/$id/similar", mapOf("page" to "1"))
                }.getOrNull()
                primaryItems + similar?.results.orEmpty()
            }
            val unique = tagMediaType(combined.distinctBy { it.id }.filter { it.id != id }, type)
            if (unique.isNotEmpty()) {
                recommendationsCache.put(cacheKey, unique)
            }
            val totalPages = maxOf(primary?.totalPages ?: 1, if (unique.isNotEmpty()) 5 else 1).coerceAtMost(20)
            return PagedMediaResult(items = unique, page = 1, totalPages = totalPages)
        }

        // Pages 2+: try recommendations first, then blend similar titles so infinite scroll stays rich.
        val recRes = runCatching {
            tmdbGet<PagedMedia>("/$type/$id/recommendations", mapOf("page" to safePage.toString()))
        }.getOrNull()
        val recItems = recRes?.results.orEmpty()
        val simRes = if (recItems.size < 12) {
            runCatching {
                tmdbGet<PagedMedia>("/$type/$id/similar", mapOf("page" to safePage.toString()))
            }.getOrNull()
        } else {
            null
        }
        val combined = tagMediaType(
            (recItems + simRes?.results.orEmpty())
                .distinctBy { it.id }
                .filter { it.id != id },
            type
        )
        val totalPages = maxOf(recRes?.totalPages ?: 1, simRes?.totalPages ?: 1).coerceAtMost(20)
        return PagedMediaResult(
            items = combined,
            page = safePage,
            totalPages = totalPages
        )
    }

    fun cachedReviews(id: Int, mediaType: MediaType): List<TitleReview>? {
        if (mediaType == MediaType.PERSON || id <= 0) return null
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        return reviewsCache.get("$type:$id")
    }

    suspend fun fetchReviewsPage(
        id: Int,
        mediaType: MediaType,
        page: Int = 1
    ): PagedReviewsResult {
        if (mediaType == MediaType.PERSON || id <= 0 || !hasKey) {
            return PagedReviewsResult(emptyList(), page, page)
        }
        val safePage = page.coerceAtLeast(1)
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:$id"

        val response = runCatching {
            tmdbGet<ReviewsResponse>(
                endpoint = "/$type/$id/reviews",
                params = mapOf("language" to "en-US", "page" to safePage.toString())
            )
        }.getOrNull()

        val rawReviews = response?.results.orEmpty()
        val cleaned = rawReviews.mapIndexedNotNull { index, review ->
            val body = cleanReviewText(review.content)
            if (body.isBlank()) return@mapIndexedNotNull null
            val author = review.authorDetails?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: review.author?.trim()?.takeIf { it.isNotEmpty() }
                ?: review.authorDetails?.username?.trim()?.takeIf { it.isNotEmpty() }
                ?: "TMDB User"
            val rating = review.authorDetails?.rating?.takeIf { it > 0.0 }
            TitleReview(
                id = review.id.ifBlank { "${cacheKey}_rev_${safePage}_$index" },
                author = author,
                rating = rating,
                content = body,
                createdAt = review.createdAt?.takeIf { it.isNotBlank() },
                source = ReviewSource.TMDB
            )
        }
            .sortedWith(
                compareByDescending<TitleReview> { it.rating != null }
                    .thenByDescending { it.rating ?: 0.0 }
            )

        if (safePage == 1) {
            reviewsCache.put(cacheKey, cleaned)
        }
        return PagedReviewsResult(
            items = cleaned,
            page = (response?.page ?: safePage).coerceAtLeast(safePage),
            totalPages = (response?.totalPages ?: safePage).coerceAtLeast(safePage).coerceAtMost(20)
        )
    }

    private fun cleanReviewText(input: String): String {
        val normalized = input
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(HTML_TAG_REGEX, " ")
            .replace(MD_LINK_REGEX, "$1")
            .replace(MD_FORMAT_REGEX, "")
        return normalized
            .split('\n')
            .joinToString("\n") { line ->
                line.replace(MULTI_SPACE_REGEX, " ").trim()
            }
            .replace(MULTI_NEWLINE_REGEX, "\n\n")
            .trim()
    }

    suspend fun fetchRuntimeOrSeasons(id: Int, mediaType: MediaType): String? {
        if (mediaType == MediaType.PERSON || id <= 0 || !hasKey) return null
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:$id"
        cachedRuntimeOrSeasons(id, mediaType)?.let { return it }
        if (runtimeLabelCache.get(cacheKey) == "") return null
        val payload = runCatching { tmdbGet<RuntimePayload>("/$type/$id") }.getOrNull() ?: return null
        val label = if (mediaType == MediaType.TV) {
            payload.numberOfSeasons?.takeIf { it > 0 }?.let { if (it == 1) "1 Season" else "$it Seasons" }
        } else {
            payload.runtime?.takeIf { it > 0 }?.let { r ->
                val h = r / 60
                val m = r % 60
                if (h > 0) "${h}h ${m}m" else "${m}m"
            }
        }
        runtimeLabelCache.put(cacheKey, label ?: "")
        return label
    }

    suspend fun fetchVideos(tmdbId: Int, mediaType: MediaType): List<VideoItem> {
        if (mediaType == MediaType.PERSON || tmdbId <= 0 || !hasKey) return emptyList()
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:$tmdbId"
        videosCache.get(cacheKey)?.let { return it }
        return coalesceInFlight("videos:$cacheKey") {
            videosCache.get(cacheKey)?.let { return@coalesceInFlight it }
            val results = tmdbGet<VideosBlock>("/$type/$tmdbId/videos").results
            videosCache.put(cacheKey, results)
            results
        }
    }

    @Immutable
    data class QuickCardEnrichment(
        val logoUrl: String?,
        val backdropUrl: String?,
        val certification: String?,
        val runtimeOrSeasons: String?,
        val genres: List<String>,
        val overview: String? = null
    )

    fun cachedQuickCardEnrichment(tmdbId: Int, mediaType: MediaType): QuickCardEnrichment? {
        if (mediaType == MediaType.PERSON || tmdbId <= 0) return null
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        return quickEnrichmentCache.get("$type:$tmdbId")
    }

    suspend fun fetchQuickCardEnrichment(tmdbId: Int, mediaType: MediaType): QuickCardEnrichment? {
        if (mediaType == MediaType.PERSON || tmdbId <= 0 || !hasKey) return null
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:$tmdbId"
        quickEnrichmentCache.get(cacheKey)?.let { return it }
        val result = if (mediaType == MediaType.TV) {
            val payload = tmdbGet<TVAppendPayload>(
                endpoint = "/tv/$tmdbId",
                params = mapOf(
                    "append_to_response" to "images,content_ratings",
                    "include_image_language" to "en,null"
                )
            )
            val seasons = payload.numberOfSeasons ?: 0
            val episodes = payload.numberOfEpisodes ?: 0
            val seasonText = when {
                seasons == 1 && episodes > 0 -> if (episodes == 1) "1 Episode" else "$episodes Episodes"
                seasons > 1 -> "$seasons Seasons"
                seasons == 1 -> "1 Season"
                episodes > 0 -> if (episodes == 1) "1 Episode" else "$episodes Episodes"
                else -> null
            }
            QuickCardEnrichment(
                logoUrl = selectBestLogoPath(payload.images?.logos)?.let { "https://image.tmdb.org/t/p/w500$it" },
                backdropUrl = payload.backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" },
                certification = selectTVCertification(payload.contentRatings?.results),
                runtimeOrSeasons = seasonText,
                genres = payload.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }.take(3),
                overview = payload.overview?.takeIf { it.isNotBlank() }
            )
        } else {
            val payload = tmdbGet<MovieAppendPayload>(
                endpoint = "/movie/$tmdbId",
                params = mapOf(
                    "append_to_response" to "images,release_dates",
                    "include_image_language" to "en,null"
                )
            )
            val runtimeText = payload.runtime?.takeIf { it > 0 }?.let { r ->
                val h = r / 60
                val m = r % 60
                if (h > 0) "${h}h ${m}m" else "${m}m"
            }
            QuickCardEnrichment(
                logoUrl = selectBestLogoPath(payload.images?.logos)?.let { "https://image.tmdb.org/t/p/w500$it" },
                backdropUrl = payload.backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" },
                certification = selectMovieCertification(payload.releaseDates?.results),
                runtimeOrSeasons = runtimeText,
                genres = payload.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }.take(3),
                overview = payload.overview?.takeIf { it.isNotBlank() }
            )
        }
        quickEnrichmentCache.put(cacheKey, result)
        return result
    }

    /**
     * Lazily loads non-rank info chips (NEW, QUOTE, FANS) for an expanded showcase card.
     * Runs TMDB calls in parallel with per-call fault isolation and caches results (including empty lists).
     */
    suspend fun loadCardChips(item: MediaItem): List<CardChip> = withContext(Dispatchers.IO) {
        val mediaType = item.resolvedMediaType
        if (mediaType == MediaType.PERSON || item.id <= 0 || !hasKey) return@withContext emptyList()
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:${item.id}"
        cardChipsCache.get(cacheKey)?.let { return@withContext it }

        val keySnapshot = effectiveKey
        coroutineScope {
            val metaDeferred = async(Dispatchers.IO) {
                try {
                    if (mediaType == MediaType.TV) {
                        val cached = tvDetailCache.get(item.id)?.detail
                        if (cached != null) {
                            ChipMetaPayload(
                                tagline = cached.tagline,
                                lastEpisodeToAir = cached.lastEpisodeToAir
                            )
                        } else {
                            tmdbGet<ChipMetaPayload>("/tv/${item.id}")
                        }
                    } else {
                        val cached = movieDetailCache.get(item.id)?.detail
                        if (cached != null) {
                            ChipMetaPayload(
                                releaseDate = cached.releaseDate,
                                tagline = cached.tagline
                            )
                        } else {
                            tmdbGet<ChipMetaPayload>("/movie/${item.id}")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            }

            val reviewsDeferred = async(Dispatchers.IO) {
                try {
                    tmdbGet<ReviewsResponse>("/$type/${item.id}/reviews").results
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    emptyList()
                }
            }

            val recsDeferred = async(Dispatchers.IO) {
                try {
                    val cached = recommendationsCache.get(cacheKey)
                    val list = if (cached != null) {
                        cached
                    } else {
                        val primary = tmdbGet<PagedMedia>("/$type/${item.id}/recommendations").results
                        val tagged = tagMediaType(primary.distinctBy { it.id }.filter { it.id != item.id }, type)
                        if (tagged.size >= 10 && recommendationsCache.get(cacheKey) == null) {
                            recommendationsCache.put(cacheKey, tagged.take(16))
                        }
                        tagged
                    }
                    list.filter { it.resolvedMediaType == mediaType && it.id != item.id }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    emptyList()
                }
            }

            val meta = metaDeferred.await()
            val reviews = reviewsDeferred.await()
            val recs = recsDeferred.await()

            val chips = ArrayList<CardChip>(3)

            buildNewChip(mediaType = mediaType, meta = meta, fallbackReleaseDate = item.releaseDate)?.let {
                chips.add(it)
            }

            buildQuoteChip(reviews = reviews, tagline = meta?.tagline)?.let {
                chips.add(it)
            }

            buildFansChip(recs)?.let {
                chips.add(it)
            }

            if (effectiveKey == keySnapshot) {
                cardChipsCache.put(cacheKey, chips)
            }
            chips
        }
    }

    private fun buildNewChip(
        mediaType: MediaType,
        meta: ChipMetaPayload?,
        fallbackReleaseDate: String?
    ): CardChip? {
        if (mediaType == MediaType.TV) {
            val lastEp = meta?.lastEpisodeToAir ?: return null
            val daysAgo = daysSinceIsoDate(lastEp.airDate) ?: return null
            return when {
                lastEp.episodeNumber == 1 && daysAgo in 0L..60L -> CardChip(ChipType.NEW, "New Season")
                daysAgo in 0L..21L -> CardChip(ChipType.NEW, "New Episodes")
                else -> null
            }
        } else {
            val releaseDate = meta?.releaseDate?.takeIf { it.isNotBlank() } ?: fallbackReleaseDate
            val daysAgo = daysSinceIsoDate(releaseDate) ?: return null
            return if (daysAgo in 0L..45L) CardChip(ChipType.NEW, "New") else null
        }
    }

    private fun daysSinceIsoDate(dateStr: String?): Long? {
        val raw = dateStr?.trim()?.takeIf { it.length >= 10 }?.substring(0, 10) ?: return null
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val parsed = sdf.parse(raw) ?: return null
            val diffMs = System.currentTimeMillis() - parsed.time
            if (diffMs < -TimeUnit.DAYS.toMillis(1)) return null
            TimeUnit.MILLISECONDS.toDays(diffMs).coerceAtLeast(0L)
        }.getOrNull()
    }

    private fun buildQuoteChip(reviews: List<TMDBReview>, tagline: String?): CardChip? {
        val eligible = reviews
            .filter { review ->
                val rating = review.authorDetails?.rating
                (rating == null || rating >= 7.0) &&
                    !review.content.contains("spoiler", ignoreCase = true)
            }
            .sortedByDescending { it.authorDetails?.rating ?: 0.0 }

        for (review in eligible) {
            val sentence = extractPraiseSentence(review.content) ?: continue
            val rawName = review.authorDetails?.username?.trim()?.takeIf { it.isNotEmpty() }
                ?: review.author?.trim()?.takeIf { it.isNotEmpty() }
                ?: "TMDB reviewer"
            val shortName = if (rawName.length > 16) rawName.take(15).trimEnd() + "…" else rawName
            return CardChip(
                type = ChipType.QUOTE,
                text = "\"$sentence\"",
                source = " - $shortName"
            )
        }

        val cleanTagline = tagline?.let { cleanChipText(it) }?.trim()?.trim('"')
        if (!cleanTagline.isNullOrEmpty() && cleanTagline.length in 10..70) {
            return CardChip(
                type = ChipType.QUOTE,
                text = cleanTagline,
                source = null
            )
        }
        return null
    }

    private fun extractPraiseSentence(rawContent: String): String? {
        val cleaned = cleanChipText(rawContent)
        if (cleaned.isEmpty()) return null
        val sentences = cleaned.split(Regex("(?<=[.!?])\\s+"))
        for (rawSentence in sentences) {
            val s = rawSentence.trim().trim('"').trim()
            if (s.length in 15..70 && PRAISE_WORD_REGEX.containsMatchIn(s)) {
                return s
            }
        }
        return null
    }

    private fun cleanChipText(input: String): String {
        var text = input
        // Remove HTML tags
        text = text.replace(HTML_TAG_REGEX, " ")
        // Remove URLs
        text = text.replace(URL_REGEX, " ")
        // Unwrap markdown links [label](url) -> label
        text = text.replace(MD_LINK_REGEX, "$1")
        // Remove common markdown formatting tokens
        text = text.replace(MD_FORMAT_REGEX, "")
        // Remove emoji / surrogate symbols
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val type = Character.getType(cp)
            if (type != Character.OTHER_SYMBOL.toInt() && type != Character.FORMAT.toInt()) {
                sb.appendCodePoint(cp)
            }
            i += charCount
        }
        return sb.toString()
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun buildFansChip(recs: List<MediaItem>): CardChip? {
        val titles = recs
            .map { it.displayTitle.trim() }
            .filter { it.isNotEmpty() && !it.equals("Untitled", ignoreCase = true) }
            .distinct()
        if (titles.size < 2) return null
        val first = truncateChipTitle(titles[0], 18)
        val second = truncateChipTitle(titles[1], 18)
        return CardChip(
            type = ChipType.FANS,
            text = "Fans of \"$first\" and \"$second\""
        )
    }

    private fun truncateChipTitle(title: String, maxChars: Int): String =
        if (title.length > maxChars) title.take(maxChars - 1).trimEnd() + "…" else title

    private companion object {
        val PRAISE_WORD_REGEX = Regex(
            "\\b(great|brilliant|funny|moving|stunning|gripping|hilarious|beautiful|superb|excellent|charming)\\b",
            RegexOption.IGNORE_CASE
        )
        val HTML_TAG_REGEX = Regex("<[^>]+>")
        val URL_REGEX = Regex("https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)
        val MD_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]*\\)")
        val MD_FORMAT_REGEX = Regex("[*_~`>#]+")
        val MULTI_SPACE_REGEX = Regex("\\s+")
        val MULTI_NEWLINE_REGEX = Regex("\\n{3,}")
    }

    fun selectBestTrailer(
        videos: List<VideoItem>,
        preferredLang: String = Locale.getDefault().language.ifBlank { "en" }
    ): VideoItem? {
        val youtubeVideos = videos.filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
        if (youtubeVideos.isEmpty()) return null
        return youtubeVideos.sortedWith(
            compareByDescending<VideoItem> { it.type.equals("Trailer", ignoreCase = true) }
                .thenByDescending { it.official == true }
                .thenByDescending {
                    val lang = it.iso6391?.lowercase(Locale.US)
                    when {
                        lang == preferredLang.lowercase(Locale.US) -> 3
                        lang == "en" -> 2
                        lang.isNullOrBlank() -> 1
                        else -> 0
                    }
                }
                .thenByDescending { it.publishedAt.orEmpty() }
        ).firstOrNull()
    }

    suspend fun fetchSeasonEpisodes(tvId: Int, season: Int): List<EpisodeItem> {
        val cacheKey = "$tvId:$season"
        seasonEpisodesCache.get(cacheKey)?.let { return it }
        return coalesceInFlight("season_episodes:$cacheKey") {
            seasonEpisodesCache.get(cacheKey)?.let { return@coalesceInFlight it }
            val episodes = tmdbGet<SeasonResponse>("/tv/$tvId/season/$season").episodes
            seasonEpisodesCache.put(cacheKey, episodes)
            episodes
        }
    }

    suspend fun fetchPersonDetail(id: Int): PersonDetailBundle {
        personDetailCache.get(id)?.let { return it }
        val payload = tmdbGet<PersonPayload>(
            endpoint = "/person/$id",
            params = mapOf("append_to_response" to "combined_credits")
        )
        val person = PersonDetail(
            id = payload.id,
            name = payload.name,
            biography = payload.biography,
            birthday = payload.birthday,
            deathday = payload.deathday,
            placeOfBirth = payload.placeOfBirth,
            knownForDepartment = payload.knownForDepartment,
            profilePath = payload.profilePath
        )
        val castItems = payload.combinedCredits?.cast.orEmpty()
        val crewRaw = payload.combinedCredits?.crew.orEmpty()
        val crewItems = crewRaw.map { it.toMediaItem() }

        fun dedupeAndSort(source: List<MediaItem>, limit: Int): List<MediaItem> {
            val seen = HashSet<String>()
            val out = mutableListOf<MediaItem>()
            for (item in source) {
                if (item.posterPath == null) continue
                val type = item.mediaType ?: if (item.title != null) "movie" else "tv"
                val key = "$type:${item.id}"
                if (seen.add(key)) {
                    out.add(item)
                }
            }
            out.sortByDescending { it.voteAverage ?: 0.0 }
            return out.take(limit)
        }

        val all = castItems + crewItems
        val credits = dedupeAndSort(all, 24)
        val movies = dedupeAndSort(
            all.filter { (it.mediaType ?: if (it.title != null) "movie" else "tv") == "movie" },
            36
        )
        val shows = dedupeAndSort(
            all.filter { (it.mediaType ?: if (it.title != null) "movie" else "tv") == "tv" },
            36
        )
        val directing = dedupeAndSort(
            crewRaw.filter { credit ->
                credit.department.equals("Directing", ignoreCase = true) ||
                    credit.job.equals("Director", ignoreCase = true) ||
                    credit.job.equals("Creator", ignoreCase = true) ||
                    credit.job.equals("Showrunner", ignoreCase = true)
            }.map { it.toMediaItem() },
            36
        )

        val bundle = PersonDetailBundle(
            person = person,
            credits = credits,
            movies = movies,
            shows = shows,
            directing = directing
        )
        personDetailCache.put(id, bundle)
        return bundle
    }

    private suspend fun fetchTextForFallback(url: String): String? = withContext(Dispatchers.IO) {
        val fallbackClient = client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "CineVaultTV/1.0")
            .header("Accept", "application/json")
            .build()
        val call = fallbackClient.newCall(req)
        val cancelHandle = kotlin.coroutines.coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { call.cancel() }
            }
        }
        try {
            call.execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            cancelHandle?.dispose()
        }
    }

    suspend fun resolveImdbId(
        tmdbId: Int,
        mediaType: MediaType,
        title: String? = null,
        year: String? = null
    ): String? {
        if (mediaType == MediaType.PERSON || tmdbId <= 0) return null
        val type = if (mediaType == MediaType.TV) "tv" else "movie"
        val cacheKey = "$type:$tmdbId"
        imdbIdCache.get(cacheKey)?.let { return it.takeIf { id -> id.isNotEmpty() } }

        var detailTitle: String? = null
        var detailYear: String? = null
        var wikidataId: String? = null
        val fromDetail = if (mediaType == MediaType.TV) {
            val detail = tvDetailCache.get(tmdbId)?.detail
            detailTitle = detail?.name
            detailYear = detail?.firstAirDate?.take(4)
            wikidataId = detail?.externalIds?.wikidataId
            detail?.resolvedImdbId
        } else {
            val detail = movieDetailCache.get(tmdbId)?.detail
            detailTitle = detail?.title
            detailYear = detail?.year
            wikidataId = detail?.externalIds?.wikidataId
            detail?.resolvedImdbId
        }
        ImdbIdFallbackHelper.normalizeImdbId(fromDetail)?.let { normalized ->
            imdbIdCache.put(cacheKey, normalized)
            return normalized
        }

        return coalesceInFlight("imdb_id:$cacheKey") {
            imdbIdCache.get(cacheKey)?.let { return@coalesceInFlight it.takeIf { id -> id.isNotEmpty() } }
            val extPath = "/$type/$tmdbId/external_ids"

            // Tier 2: TMDB /external_ids with 1 fresh-network retry on transient failure or blank imdb_id
            var ext = runCatching { tmdbGet<ExternalIDs>(extPath) }.getOrNull()
            var resolved = ImdbIdFallbackHelper.normalizeImdbId(ext?.imdbId)
            if (ext?.wikidataId?.isNotBlank() == true) {
                wikidataId = ext.wikidataId
            }
            if (resolved == null) {
                delay(300L)
                val retryExt = runCatching {
                    tmdbGet<ExternalIDs>(extPath, bypassHttpCache = true)
                }.getOrNull()
                if (retryExt != null) {
                    ext = retryExt
                    resolved = ImdbIdFallbackHelper.normalizeImdbId(retryExt.imdbId)
                    if (!retryExt.wikidataId.isNullOrBlank()) {
                        wikidataId = retryExt.wikidataId
                    }
                }
            }

            // Tier 3 (Movies): /movie/{id} directly sometimes carries imdb_id when /external_ids is stale/empty
            if (resolved == null && mediaType == MediaType.MOVIE) {
                val movie = runCatching {
                    tmdbGet<MovieDetail>("/movie/$tmdbId", bypassHttpCache = true)
                }.getOrNull()
                if (movie != null) {
                    if (detailTitle.isNullOrBlank()) detailTitle = movie.title
                    if (detailYear.isNullOrBlank()) detailYear = movie.year
                    if (wikidataId.isNullOrBlank()) wikidataId = movie.externalIds?.wikidataId
                    resolved = ImdbIdFallbackHelper.normalizeImdbId(movie.resolvedImdbId)
                }
            }

            // Tier 4: Wikidata P345 (IMDb ID claim) lookup when TMDB provides a wikidata_id
            if (resolved == null && !wikidataId.isNullOrBlank()) {
                val wdUrl = ImdbIdFallbackHelper.buildWikidataImdbUrl(wikidataId)
                if (wdUrl != null) {
                    val wdBody = fetchTextForFallback(wdUrl)
                    if (wdBody != null) {
                        resolved = ImdbIdFallbackHelper.extractWikidataImdbId(wdBody)
                    }
                }
            }

            // Tier 5: Public IMDb suggestion endpoint matched strictly by title, year, and mediaType
            if (resolved == null) {
                val lookupTitle = title?.takeIf { it.isNotBlank() } ?: detailTitle
                val lookupYear = year?.takeIf { it.isNotBlank() } ?: detailYear
                if (!lookupTitle.isNullOrBlank()) {
                    val suggestionUrls = ImdbIdFallbackHelper.buildImdbSuggestionUrls(lookupTitle, lookupYear)
                    for (url in suggestionUrls) {
                        val body = fetchTextForFallback(url) ?: continue
                        val matched = ImdbIdFallbackHelper.matchImdbSuggestionJson(
                            jsonBody = body,
                            title = lookupTitle,
                            year = lookupYear,
                            mediaType = mediaType
                        )
                        if (matched != null) {
                            resolved = matched
                            break
                        }
                    }
                }
            }

            if (!resolved.isNullOrBlank()) {
                imdbIdCache.put(cacheKey, resolved)
            }
            resolved
        }
    }

    suspend fun testKey(candidateKey: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val key = candidateKey.trim()
        if (key.isEmpty()) return@withContext false to "Enter a TMDB API key or token."

        val isBearer = key.startsWith("ey") || key.length > 40
        val urlBuilder = "$baseUrl/authentication".toHttpUrl().newBuilder()
        if (!isBearer) {
            urlBuilder.addQueryParameter("api_key", key)
        }
        val reqBuilder = Request.Builder().url(urlBuilder.build())
        if (isBearer) {
            reqBuilder.header("Authorization", "Bearer $key")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (res.isSuccessful) {
                    true to "Valid TMDB Key · Connected successfully!"
                } else {
                    false to "Invalid TMDB API Key (HTTP ${res.code})."
                }
            }
        } catch (e: Exception) {
            false to "Network error: ${e.localizedMessage ?: "Connection failed"}"
        }
    }

    private fun selectKeyCrew(raw: List<CrewMember>?): List<CrewMember> {
        if (raw.isNullOrEmpty()) return emptyList()
        return raw.asSequence()
            .filter { member ->
                when (member.job?.trim()?.lowercase(Locale.US)) {
                    "director", "creator", "showrunner", "writer", "screenplay", "executive producer" -> true
                    else -> false
                }
            }
            .sortedBy { member ->
                when (member.job?.trim()?.lowercase(Locale.US)) {
                    "director", "creator", "showrunner" -> 0
                    "writer", "screenplay" -> 1
                    else -> 2
                }
            }
            .distinctBy { it.id }
            .take(6)
            .toList()
    }

    private fun selectBestLogoPath(logos: List<TMDBLogoAsset>?): String? {
        if (logos.isNullOrEmpty()) return null
        val pngs = logos.filter { asset ->
            val lower = asset.filePath.lowercase(Locale.US)
            lower.isNotEmpty() && lower.endsWith(".png")
        }
        val candidates = if (pngs.isNotEmpty()) {
            pngs
        } else {
            logos.filter { asset ->
                val lower = asset.filePath.lowercase(Locale.US)
                lower.isNotEmpty() && !lower.endsWith(".svg")
            }
        }
        if (candidates.isEmpty()) return null
        return candidates.sortedWith(
            compareByDescending<TMDBLogoAsset> {
                when (it.iso6391) {
                    "en" -> 2
                    null, "" -> 1
                    else -> 0
                }
            }
                .thenByDescending { it.voteAverage ?: 0.0 }
                .thenByDescending { it.voteCount ?: 0 }
                .thenByDescending { it.aspectRatio ?: 1.0 }
        ).firstOrNull()?.filePath
    }

    private fun selectMovieCertification(results: List<TMDBCountryRelease>?): String? {
        if (results.isNullOrEmpty()) return null
        val us = results.firstOrNull { it.iso31661 == "US" }
        val usCert = us?.releaseDates?.mapNotNull { it.certification?.trim() }?.firstOrNull { it.isNotEmpty() }
        if (usCert != null) return usCert
        for (country in results) {
            val cert = country.releaseDates.mapNotNull { it.certification?.trim() }.firstOrNull { it.isNotEmpty() }
            if (cert != null) return cert
        }
        return null
    }

    private fun selectTVCertification(results: List<TMDBContentRatingEntry>?): String? {
        if (results.isNullOrEmpty()) return null
        val us = results.firstOrNull { it.iso31661 == "US" }?.rating?.trim()
        if (!us.isNullOrEmpty()) return us
        return results.map { it.rating.trim() }.firstOrNull { it.isNotEmpty() }
    }

    private fun selectMovieContentWarnings(results: List<TMDBCountryRelease>?): List<String> {
        if (results.isNullOrEmpty()) return emptyList()
        val us = results.firstOrNull { it.iso31661 == "US" }
            ?.releaseDates.orEmpty()
            .flatMap { it.descriptors.orEmpty() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (us.isNotEmpty()) return us.take(4)
        return results.asSequence()
            .flatMap { it.releaseDates.asSequence() }
            .flatMap { it.descriptors.orEmpty().asSequence() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)
            .toList()
    }

    private fun selectTVContentWarnings(results: List<TMDBContentRatingEntry>?): List<String> {
        if (results.isNullOrEmpty()) return emptyList()
        val us = results.firstOrNull { it.iso31661 == "US" }
            ?.descriptors.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (us.isNotEmpty()) return us.take(4)
        return results.asSequence()
            .flatMap { it.descriptors.orEmpty().asSequence() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)
            .toList()
    }
}
