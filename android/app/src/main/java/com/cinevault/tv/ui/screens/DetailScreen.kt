@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.model.CrewMember
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.MovieDetail
import com.cinevault.tv.model.ProductionCompany
import com.cinevault.tv.model.ShowDetail
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.ImdbIdFallbackHelper
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.PagedMediaSnapshot
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.ReviewsSessionSnapshot
import com.cinevault.tv.ui.components.ScreenSessionCache
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.util.PerfLogger
import com.cinevault.tv.util.PosterColorExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

internal val detailTrailerKeyCounter = AtomicLong(0L)

private val DETAIL_LANGUAGE_PRIORITY = listOf(
    "Hindi",
    "English",
    "Multi",
    "Dual Audio",
    "Tamil",
    "Telugu",
    "Malayalam",
    "Kannada",
    "Bengali",
    "Punjabi",
    "Marathi",
    "Japanese",
    "Korean",
    "Spanish",
    "French",
    "German",
    "Italian",
    "Portuguese",
    "Russian",
    "Arabic",
    "Chinese"
)
private val DETAIL_LANGUAGE_PRIORITY_SET = DETAIL_LANGUAGE_PRIORITY.toHashSet()

private data class HeroPlayPlan(
    val label: String,
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?,
    val resumeSeconds: Double?
)

private data class PrefetchedSourceBadges(
    val matchedCount: Int,
    val playableCount: Int,
    val qualityBadge: String?,
    val audioBadge: String?,
    val hasDV: Boolean,
    val hdrBadge: String?,
    val languages: List<String>
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DetailScreen(
    item: MediaItem,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit,
    onOpenPerson: (Int) -> Unit = {},
    onOpenStudio: (ProductionCompany, Boolean) -> Unit = { _, _ -> },
    sharedTrailerPlayerHolder: TrailerPreviewPlayerHolder? = null,
    isRouteActive: Boolean = true
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val layoutStore = app.layoutModeStore
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val autoplayPreviews by layoutStore.autoplayPreviews.collectAsState()
    val detailsTrailerEnabled by layoutStore.detailsTrailerEnabled.collectAsState()
    val isMuted by layoutStore.trailerMuted.collectAsState()
    val networkConnected by app.networkMonitor.isConnected.collectAsState()
    val addons by store.addons.collectAsState()
    val sourceFilterConfig by app.sourceFilterStore.config.collectAsState()
    val watchedEpisodes by store.watchedEpisodes.collectAsState()

    val localTrailerPlayerHolder = if (sharedTrailerPlayerHolder == null) {
        remember(context.applicationContext) {
            TrailerPreviewPlayerHolder(context.applicationContext) { app.baseOkHttpClient }
        }
    } else {
        null
    }
    val playerHolder = sharedTrailerPlayerHolder ?: localTrailerPlayerHolder!!
    DisposableEffect(localTrailerPlayerHolder) {
        onDispose { localTrailerPlayerHolder?.release() }
    }

    val isTV = item.resolvedMediaType == MediaType.TV
    val uniqueMediaKey = "${item.resolvedMediaType.rawValue}:${item.id}"
    val detailCardKey = remember(uniqueMediaKey) {
        "detail_${uniqueMediaKey}_${detailTrailerKeyCounter.incrementAndGet()}"
    }

    val initialMovieBundle = remember(uniqueMediaKey) { if (!isTV) tmdb.cachedMovieDetail(item.id) else null }
    val initialHeroMovie = remember(uniqueMediaKey) {
        if (!isTV && initialMovieBundle == null) tmdb.cachedHeroDetail(item.id) else null
    }
    val initialTVBundle = remember(uniqueMediaKey) { if (isTV) tmdb.cachedTVDetail(item.id) else null }

    var movieDetail by remember(uniqueMediaKey) {
        mutableStateOf<MovieDetail?>(initialMovieBundle?.detail ?: initialHeroMovie)
    }
    var showDetail by remember(uniqueMediaKey) { mutableStateOf<ShowDetail?>(initialTVBundle?.detail) }
    var cast by remember(uniqueMediaKey) {
        mutableStateOf<List<CastMember>>(initialMovieBundle?.cast ?: initialTVBundle?.cast ?: emptyList())
    }
    var crew by remember(uniqueMediaKey) {
        mutableStateOf<List<CrewMember>>(initialMovieBundle?.crew ?: initialTVBundle?.crew ?: emptyList())
    }
    var trailer by remember(uniqueMediaKey) {
        mutableStateOf<VideoItem?>(initialMovieBundle?.trailer ?: initialTVBundle?.trailer)
    }
    var allVideos by remember(uniqueMediaKey) {
        mutableStateOf<List<VideoItem>>(initialMovieBundle?.videos ?: initialTVBundle?.videos ?: emptyList())
    }
    var manualTrailerVideo by remember(uniqueMediaKey) { mutableStateOf<VideoItem?>(null) }
    var activeFullScreenTrailer by remember(uniqueMediaKey) { mutableStateOf<VideoItem?>(null) }
    val recsCacheKey = "detail_recs_$uniqueMediaKey"
    val cachedRecsSnapshot = remember(recsCacheKey) { ScreenSessionCache.getPagedMedia(recsCacheKey) }
    var recs by remember(uniqueMediaKey) {
        mutableStateOf(
            cachedRecsSnapshot?.items
                ?: tmdb.cachedRecommendations(item.id, item.resolvedMediaType).orEmpty()
        )
    }
    var recsPage by remember(uniqueMediaKey) { mutableIntStateOf(cachedRecsSnapshot?.page ?: 1) }
    var recsHasMore by remember(uniqueMediaKey) { mutableStateOf(cachedRecsSnapshot?.canLoadMore ?: true) }
    var isLoadingMoreRecs by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isRecsLoaded by remember(uniqueMediaKey) { mutableStateOf(recs.isNotEmpty()) }
    var isDetailLoaded by remember(uniqueMediaKey) {
        mutableStateOf(initialMovieBundle != null || initialTVBundle != null)
    }
    var loadError by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var selectedSeason by rememberSaveable(uniqueMediaKey) { mutableIntStateOf(1) }
    var hasInitializedSeason by rememberSaveable(uniqueMediaKey) { mutableStateOf(false) }
    var episodes by remember(uniqueMediaKey) {
        mutableStateOf(
            ScreenSessionCache.getEpisodes(uniqueMediaKey, selectedSeason).orEmpty()
        )
    }
    var loadingEpisodes by remember(uniqueMediaKey) { mutableStateOf(false) }
    var seasonFetchJob by remember(uniqueMediaKey) { mutableStateOf<Job?>(null) }
    var showEpisodesMoreOverlay by rememberSaveable(uniqueMediaKey) { mutableStateOf(false) }
    var episodesMoreInitialPaneName by rememberSaveable(uniqueMediaKey) {
        mutableStateOf((if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS).name)
    }
    val episodesMoreInitialPane = remember(episodesMoreInitialPaneName) {
        EpisodesMorePane.entries.firstOrNull { it.name == episodesMoreInitialPaneName }
            ?: if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS
    }
    var showMoreLikeThisOverlay by rememberSaveable(uniqueMediaKey) { mutableStateOf(false) }
    var showCastCrewStudiosOverlay by rememberSaveable(uniqueMediaKey) { mutableStateOf(false) }
    var showReviewsOverlay by rememberSaveable(uniqueMediaKey) { mutableStateOf(false) }
    var showRatingsMapOverlay by rememberSaveable(uniqueMediaKey) { mutableStateOf(false) }
    var ratingsMapSeasons by remember(uniqueMediaKey) {
        mutableStateOf<Map<Int, List<com.cinevault.tv.model.EpisodeItem>>>(emptyMap())
    }
    var isLoadingRatingsMap by remember(uniqueMediaKey) { mutableStateOf(false) }

    val cachedReviewsSnapshot = remember(uniqueMediaKey) { ScreenSessionCache.getReviews(uniqueMediaKey) }
    var reviews by remember(uniqueMediaKey) {
        mutableStateOf(
            cachedReviewsSnapshot?.reviews
                ?: tmdb.cachedReviews(item.id, item.resolvedMediaType).orEmpty()
        )
    }
    var reviewsPage by remember(uniqueMediaKey) { mutableIntStateOf(cachedReviewsSnapshot?.page ?: 1) }
    var reviewsHasMore by remember(uniqueMediaKey) { mutableStateOf(cachedReviewsSnapshot?.hasMore ?: false) }
    var isLoadingMoreReviews by remember(uniqueMediaKey) { mutableStateOf(false) }
    var activeReview by remember(uniqueMediaKey) { mutableStateOf<TitleReview?>(null) }

    var sourcePreviewState by remember(uniqueMediaKey) { mutableStateOf(SourcePreviewState.HIDDEN) }
    var sourcePreviewText by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var prefetchedQualityBadge by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var prefetchedAudioBadge by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var prefetchedHasDV by remember(uniqueMediaKey) { mutableStateOf(false) }
    var prefetchedHdrBadge by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var prefetchedLanguages by remember(uniqueMediaKey) { mutableStateOf<List<String>>(emptyList()) }

    var isLifecycleResumed by remember { mutableStateOf(true) }
    var isLaunchingWatch by remember(uniqueMediaKey) { mutableStateOf(false) }

    val entryKey = store.keyFor(item)
    val targetTypeStr = if (isTV) "tv" else "movie"
    val currentEntryState = remember(store, entryKey) {
        store.entries.map { it[entryKey] }.distinctUntilChanged()
    }.collectAsState(initial = store.entryFor(item))
    val currentEntry = currentEntryState.value
    val activeProgressState = remember(store, item.id, targetTypeStr) {
        store.continueWatching
            .map { list -> list.firstOrNull { it.tmdbId == item.id && it.mediaType == targetTypeStr } }
            .distinctUntilChanged()
    }.collectAsState(
        initial = store.continueWatching.value.firstOrNull {
            it.tmdbId == item.id && it.mediaType == targetTypeStr
        }
    )
    val activeProgress = activeProgressState.value
    val isPartlyWatched = activeProgress != null && activeProgress.progressFraction in 0.02..0.92

    // Load core title metadata progressively (no full-screen blocking spinner)
    LaunchedEffect(uniqueMediaKey, reloadNonce) {
        loadError = null
        store.recordViewed(item)
        try {
            if (!isTV) {
                val bundle = tmdb.fetchMovieDetail(item.id)
                movieDetail = bundle.detail
                cast = bundle.cast
                crew = bundle.crew
                trailer = bundle.trailer
                allVideos = bundle.videos
            } else {
                val bundle = tmdb.fetchTVDetail(item.id)
                showDetail = bundle.detail
                cast = bundle.cast
                crew = bundle.crew
                trailer = bundle.trailer
                allVideos = bundle.videos
                val targetSeason = if (hasInitializedSeason) {
                    selectedSeason
                } else {
                    hasInitializedSeason = true
                    (activeProgress?.season
                        ?: bundle.detail.seasons?.firstOrNull { it.seasonNumber > 0 }?.seasonNumber
                        ?: 1).also { selectedSeason = it }
                }
                val cachedSeasonEps = ScreenSessionCache.getEpisodes(uniqueMediaKey, targetSeason)
                if (cachedSeasonEps != null && reloadNonce == 0) {
                    if (selectedSeason == targetSeason) {
                        episodes = cachedSeasonEps
                        loadingEpisodes = false
                    }
                } else {
                    if (selectedSeason == targetSeason) {
                        loadingEpisodes = episodes.isEmpty()
                    }
                    val loaded = try {
                        tmdb.fetchSeasonEpisodes(item.id, targetSeason)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                    if (loaded.isNotEmpty()) {
                        ScreenSessionCache.putEpisodes(uniqueMediaKey, targetSeason, loaded)
                    }
                    if (selectedSeason == targetSeason) {
                        episodes = loaded
                        loadingEpisodes = false
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.localizedMessage ?: "Failed to load details."
        }
        isDetailLoaded = true
    }

    LaunchedEffect(uniqueMediaKey, isDetailLoaded) {
        withFrameNanos { }
        PerfLogger.markDetailsVisible(item.id, item.resolvedMediaType.rawValue, loaded = isDetailLoaded)
    }

    // Clear previous movie/show sources immediately and cancel its in-flight requests
    LaunchedEffect(uniqueMediaKey, isRouteActive) {
        if (isRouteActive) {
            AddonService.focusTitle(uniqueMediaKey)
        }
    }

    // Background source & subtitle preloading so pressing Play starts instantly
    val prefetchImdbId = movieDetail?.resolvedImdbId ?: showDetail?.resolvedImdbId
    var resolvedPrefetchImdbId by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    val seasonNumbers = remember(showDetail) {
        showDetail?.seasons.orEmpty()
            .map { it.seasonNumber }
            .filter { it > 0 }
            .distinct()
            .sorted()
            .ifEmpty {
                (showDetail?.numberOfSeasons ?: 0).takeIf { it > 0 }?.let { (1..it).toList() } ?: emptyList()
            }
    }
    val isTitleWatched = currentEntry?.isWatched == true
    val heroPlayPlan = remember(
        isTV,
        item.id,
        uniqueMediaKey,
        activeProgress,
        isPartlyWatched,
        isTitleWatched,
        selectedSeason,
        episodes,
        showDetail,
        seasonNumbers,
        watchedEpisodes
    ) {
        if (!isTV) {
            when {
                isPartlyWatched && activeProgress != null -> HeroPlayPlan(
                    label = "Resume",
                    season = null,
                    episode = null,
                    episodeTitle = null,
                    resumeSeconds = activeProgress.positionSeconds
                )
                isTitleWatched || (activeProgress?.progressFraction ?: 0.0) > 0.92 -> HeroPlayPlan(
                    label = "Play Again",
                    season = null,
                    episode = null,
                    episodeTitle = null,
                    resumeSeconds = null
                )
                else -> HeroPlayPlan(
                    label = "Play",
                    season = null,
                    episode = null,
                    episodeTitle = null,
                    resumeSeconds = null
                )
            }
        } else {
            val progSeason = activeProgress?.season
            val progEp = activeProgress?.episode
            val progSeasonEpisodes = if (progSeason != null) {
                if (episodes.any { it.seasonNumber == progSeason }) {
                    episodes
                } else {
                    ScreenSessionCache.getEpisodes(uniqueMediaKey, progSeason)
                }
            } else {
                null
            }
            when {
                isPartlyWatched && progSeason != null && progEp != null -> HeroPlayPlan(
                    label = "Resume S${progSeason}E${progEp}",
                    season = progSeason,
                    episode = progEp,
                    episodeTitle = activeProgress.episodeTitle
                        ?: progSeasonEpisodes?.firstOrNull { it.seasonNumber == progSeason && it.episodeNumber == progEp }?.name,
                    resumeSeconds = activeProgress.positionSeconds
                )
                activeProgress != null && activeProgress.progressFraction > 0.92 && progSeason != null && progEp != null -> {
                    val nextInSeason = progSeasonEpisodes?.firstOrNull {
                        it.seasonNumber == progSeason && it.episodeNumber == progEp + 1
                    }
                    val progSeasonEpisodeCount = showDetail?.seasons
                        ?.firstOrNull { it.seasonNumber == progSeason }
                        ?.episodeCount
                    val hasNextInProgSeasonByCount = progSeasonEpisodes == null &&
                        progSeasonEpisodeCount != null &&
                        progEp < progSeasonEpisodeCount
                    val nextSeason = seasonNumbers.firstOrNull { it > progSeason }
                    when {
                        nextInSeason != null -> HeroPlayPlan(
                            label = "Play S${progSeason}E${nextInSeason.episodeNumber}",
                            season = progSeason,
                            episode = nextInSeason.episodeNumber,
                            episodeTitle = nextInSeason.name,
                            resumeSeconds = null
                        )
                        hasNextInProgSeasonByCount -> HeroPlayPlan(
                            label = "Play S${progSeason}E${progEp + 1}",
                            season = progSeason,
                            episode = progEp + 1,
                            episodeTitle = null,
                            resumeSeconds = null
                        )
                        nextSeason != null -> HeroPlayPlan(
                            label = "Play S${nextSeason}E1",
                            season = nextSeason,
                            episode = 1,
                            episodeTitle = null,
                            resumeSeconds = null
                        )
                        else -> HeroPlayPlan(
                            label = "Play Again",
                            season = seasonNumbers.firstOrNull() ?: 1,
                            episode = 1,
                            episodeTitle = null,
                            resumeSeconds = null
                        )
                    }
                }
                episodes.isNotEmpty() && episodes.any {
                    watchedEpisodes.contains("${item.id}:S${it.seasonNumber}E${it.episodeNumber}")
                } -> {
                    val nextUnwatched = episodes.firstOrNull {
                        !watchedEpisodes.contains("${item.id}:S${it.seasonNumber}E${it.episodeNumber}")
                    }
                    if (nextUnwatched != null) {
                        HeroPlayPlan(
                            label = "Play S${nextUnwatched.seasonNumber}E${nextUnwatched.episodeNumber}",
                            season = nextUnwatched.seasonNumber,
                            episode = nextUnwatched.episodeNumber,
                            episodeTitle = nextUnwatched.name,
                            resumeSeconds = null
                        )
                    } else {
                        val nextSeason = seasonNumbers.firstOrNull { it > selectedSeason }
                        if (nextSeason != null) {
                            HeroPlayPlan(
                                label = "Play S${nextSeason}E1",
                                season = nextSeason,
                                episode = 1,
                                episodeTitle = null,
                                resumeSeconds = null
                            )
                        } else {
                            HeroPlayPlan(
                                label = "Play Again",
                                season = seasonNumbers.firstOrNull() ?: 1,
                                episode = 1,
                                episodeTitle = null,
                                resumeSeconds = null
                            )
                        }
                    }
                }
                else -> {
                    val firstEp = episodes.firstOrNull()
                    HeroPlayPlan(
                        label = if (selectedSeason > 1) "Play S${selectedSeason}E1" else "Play Episode 1",
                        season = selectedSeason,
                        episode = firstEp?.episodeNumber ?: 1,
                        episodeTitle = firstEp?.name,
                        resumeSeconds = null
                    )
                }
            }
        }
    }
    val prefetchSeason = if (isTV) heroPlayPlan.season ?: selectedSeason else null
    val prefetchEpisode = if (isTV) heroPlayPlan.episode ?: 1 else null
    val hasEnabledStreamAddon = remember(addons) {
        addons.any { it.enabled && it.supportsStreams }
    }
    LaunchedEffect(
        isRouteActive,
        isDetailLoaded,
        prefetchImdbId,
        isTV,
        prefetchSeason,
        prefetchEpisode,
        sourceFilterConfig,
        hasEnabledStreamAddon,
        addons
    ) {
        if (!isRouteActive || !sourceFilterConfig.preloadSourcesOnDetail || !hasEnabledStreamAddon) {
            sourcePreviewState = SourcePreviewState.HIDDEN
            sourcePreviewText = null
            prefetchedQualityBadge = null
            prefetchedAudioBadge = null
            prefetchedHasDV = false
            prefetchedHdrBadge = null
            prefetchedLanguages = emptyList()
            return@LaunchedEffect
        }
        if (!isDetailLoaded && prefetchImdbId.isNullOrBlank()) return@LaunchedEffect
        sourcePreviewState = SourcePreviewState.LOADING
        sourcePreviewText = "Checking sources…"
        delay(60L)
        val resolvedImdb = prefetchImdbId?.takeIf { it.isNotBlank() }
            ?: runCatching {
                tmdb.resolveImdbId(
                    tmdbId = item.id,
                    mediaType = item.resolvedMediaType,
                    title = movieDetail?.title ?: showDetail?.name ?: item.displayTitle,
                    year = movieDetail?.year ?: showDetail?.year ?: item.year
                )
            }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
            ?: ImdbIdFallbackHelper.resolveFallbackTmdbContentId(item.id, addons)
        if (resolvedImdb == null) {
            sourcePreviewState = SourcePreviewState.HIDDEN
            sourcePreviewText = null
            return@LaunchedEffect
        }
        resolvedPrefetchImdbId = resolvedImdb
        // Start subtitles independently in the background so they never delay sources or playback
        AddonService.prefetchSubtitles(
            mediaType = item.resolvedMediaType,
            imdbId = resolvedImdb,
            season = prefetchSeason,
            episode = prefetchEpisode,
            addons = addons,
            mediaKey = uniqueMediaKey
        )
        AddonService.observeStreams(
            mediaType = item.resolvedMediaType,
            imdbId = resolvedImdb,
            season = prefetchSeason,
            episode = prefetchEpisode,
            addons = addons,
            mediaKey = uniqueMediaKey
        ).collect { state ->
            val summary = withContext(Dispatchers.Default) {
                val playable = state.streams.filter { it.isDirectInAppPlayable }
                val filtered = SourceFilterEngine.filterAndSort(playable, sourceFilterConfig).matched
                if (filtered.isEmpty()) {
                    PrefetchedSourceBadges(
                        matchedCount = 0,
                        playableCount = playable.size,
                        qualityBadge = null,
                        audioBadge = null,
                        hasDV = false,
                        hdrBadge = null,
                        languages = emptyList()
                    )
                } else {
                    var has4K = false
                    var has1080 = false
                    var has720 = false
                    var hasDV = false
                    var hasHdr10Plus = false
                    var hasHdr10 = false
                    var hasHdr = false
                    var bestAudio: String? = null
                    val detectedLangs = HashSet<String>(12)

                    for (i in 0 until filtered.size) {
                        val stream = filtered[i]
                        when (stream.resolution) {
                            "4K" -> has4K = true
                            "1080p" -> has1080 = true
                            "720p" -> has720 = true
                        }
                        val fmtTags = stream.videoFormatTags
                        for (j in 0 until fmtTags.size) {
                            when (fmtTags[j]) {
                                "DV" -> hasDV = true
                                "HDR10+" -> hasHdr10Plus = true
                                "HDR10" -> hasHdr10 = true
                                "HDR" -> hasHdr = true
                            }
                        }
                        val aTags = stream.audioTags
                        for (j in 0 until aTags.size) {
                            detectedLangs.add(aTags[j])
                        }
                        if (bestAudio == null) {
                            val meta = "${stream.title} ${stream.subtitle}".uppercase(Locale.US)
                            bestAudio = detectAudioBadge(meta)
                        }
                    }

                    val bestRes = when {
                        has4K -> "4K"
                        has1080 -> "1080p"
                        has720 -> "720p"
                        else -> null
                    }
                    val prioritizedLangs = DETAIL_LANGUAGE_PRIORITY.filter { it in detectedLangs } +
                        detectedLangs.filter { it !in DETAIL_LANGUAGE_PRIORITY_SET }.sorted()

                    PrefetchedSourceBadges(
                        matchedCount = filtered.size,
                        playableCount = playable.size,
                        qualityBadge = if (bestRes == "4K") "4K" else null,
                        audioBadge = bestAudio,
                        hasDV = hasDV,
                        hdrBadge = when {
                            hasHdr10Plus -> "HDR10+"
                            hasHdr10 -> "HDR10"
                            hasHdr -> "HDR"
                            else -> null
                        },
                        languages = prioritizedLangs
                    )
                }
            }

            if (summary.matchedCount > 0) {
                prefetchedQualityBadge = summary.qualityBadge
                prefetchedAudioBadge = summary.audioBadge
                prefetchedHasDV = summary.hasDV
                prefetchedHdrBadge = summary.hdrBadge
                prefetchedLanguages = summary.languages
            } else if (state.isComplete) {
                prefetchedQualityBadge = null
                prefetchedAudioBadge = null
                prefetchedHasDV = false
                prefetchedHdrBadge = null
                prefetchedLanguages = emptyList()
            }

            val pending = state.pendingAddonCount
            when {
                !state.isComplete && summary.matchedCount > 0 -> {
                    sourcePreviewState = SourcePreviewState.PARTIAL
                    sourcePreviewText = "${summary.matchedCount} source${if (summary.matchedCount == 1) "" else "s"} · $pending add-on${if (pending == 1) "" else "s"} loading"
                }
                !state.isComplete -> {
                    sourcePreviewState = SourcePreviewState.LOADING
                    sourcePreviewText = if (pending > 0) {
                        "Checking sources · $pending add-on${if (pending == 1) "" else "s"} loading"
                    } else {
                        "Checking sources…"
                    }
                }
                summary.matchedCount > 0 -> {
                    sourcePreviewState = SourcePreviewState.READY
                    sourcePreviewText = "${summary.matchedCount} source${if (summary.matchedCount == 1) "" else "s"} ready"
                }
                else -> {
                    sourcePreviewState = SourcePreviewState.NONE
                    sourcePreviewText = if (summary.playableCount > 0) {
                        "All ${summary.playableCount} source${if (summary.playableCount == 1) "" else "s"} hidden by filters"
                    } else {
                        "No sources found"
                    }
                }
            }
        }
    }

    // Lazily load "More Like This" after the page appears
    LaunchedEffect(uniqueMediaKey, reloadNonce) {
        if (recs.isNotEmpty() && reloadNonce == 0) {
            isRecsLoaded = true
            if (cachedRecsSnapshot == null) {
                recsPage = 1
                recsHasMore = true
                ScreenSessionCache.putPagedMedia(
                    recsCacheKey,
                    PagedMediaSnapshot(uniqueMediaKey, recs, recsPage, recsHasMore)
                )
            }
            return@LaunchedEffect
        }
        isRecsLoaded = false
        recsPage = 1
        withFrameNanos { }
        delay(60L)
        try {
            val paged = tmdb.fetchRecommendationsPage(item.id, item.resolvedMediaType, page = 1)
            if (paged.items.isNotEmpty() || reloadNonce > 0) {
                recs = paged.items
            }
            recsPage = paged.page
            recsHasMore = paged.hasMore
            if (recs.isNotEmpty()) {
                ScreenSessionCache.putPagedMedia(
                    recsCacheKey,
                    PagedMediaSnapshot(uniqueMediaKey, recs, recsPage, recsHasMore)
                )
            }
        } finally {
            isRecsLoaded = true
        }
    }

    fun loadMoreRecs() {
        if (isLoadingMoreRecs || !recsHasMore || !isRecsLoaded) return
        val nextPage = recsPage + 1
        val mediaKeySnap = uniqueMediaKey
        isLoadingMoreRecs = true
        scope.launch {
            try {
                val paged = tmdb.fetchRecommendationsPage(item.id, item.resolvedMediaType, page = nextPage)
                if (uniqueMediaKey == mediaKeySnap) {
                    val existingKeys = recs.mapTo(HashSet(recs.size)) { "${it.resolvedMediaType.rawValue}:${it.id}" }
                    val uniqueMore = paged.items.filter { existingKeys.add("${it.resolvedMediaType.rawValue}:${it.id}") }
                    if (uniqueMore.isNotEmpty()) {
                        recs = recs + uniqueMore
                    }
                    recsPage = paged.page
                    recsHasMore = paged.hasMore && uniqueMore.isNotEmpty()
                    ScreenSessionCache.putPagedMedia(
                        recsCacheKey,
                        PagedMediaSnapshot(uniqueMediaKey, recs, recsPage, recsHasMore)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                recsHasMore = false
            } finally {
                isLoadingMoreRecs = false
            }
        }
    }

    // Lazily load TMDB written reviews
    LaunchedEffect(uniqueMediaKey, reloadNonce) {
        if (reviews.isNotEmpty() && reloadNonce == 0) {
            if (cachedReviewsSnapshot == null) {
                reviewsPage = 1
                reviewsHasMore = reviews.size >= 18
                ScreenSessionCache.putReviews(
                    uniqueMediaKey,
                    ReviewsSessionSnapshot(reviews, reviewsPage, reviewsHasMore)
                )
            }
            return@LaunchedEffect
        }
        reviewsPage = 1
        withFrameNanos { }
        delay(80L)
        val paged = tmdb.fetchReviewsPage(item.id, item.resolvedMediaType, page = 1)
        if (paged.items.isNotEmpty() || reloadNonce > 0) {
            reviews = paged.items
        }
        reviewsPage = paged.page
        reviewsHasMore = paged.hasMore
        if (reviews.isNotEmpty()) {
            ScreenSessionCache.putReviews(
                uniqueMediaKey,
                ReviewsSessionSnapshot(reviews, reviewsPage, reviewsHasMore)
            )
        }
    }

    fun loadMoreReviews() {
        if (isLoadingMoreReviews || !reviewsHasMore) return
        val nextPage = reviewsPage + 1
        val mediaKeySnap = uniqueMediaKey
        isLoadingMoreReviews = true
        scope.launch {
            try {
                val paged = tmdb.fetchReviewsPage(item.id, item.resolvedMediaType, page = nextPage)
                if (uniqueMediaKey == mediaKeySnap) {
                    val existingIds = reviews.mapTo(HashSet(reviews.size)) { it.id }
                    val uniqueMore = paged.items.filter { existingIds.add(it.id) }
                    if (uniqueMore.isNotEmpty()) {
                        reviews = reviews + uniqueMore
                    }
                    reviewsPage = paged.page
                    reviewsHasMore = paged.hasMore && uniqueMore.isNotEmpty()
                    ScreenSessionCache.putReviews(
                        uniqueMediaKey,
                        ReviewsSessionSnapshot(reviews, reviewsPage, reviewsHasMore)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                reviewsHasMore = false
            } finally {
                isLoadingMoreReviews = false
            }
        }
    }

    // Pause trailer on lifecycle background and resume cleanly when returning
    DisposableEffect(lifecycleOwner, detailCardKey, playerHolder) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumed = true
                    isLaunchingWatch = false
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isLifecycleResumed = false
                    playerHolder.pause(detailCardKey)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerHolder.stopAndDetach(detailCardKey)
        }
    }

    LaunchedEffect(isRouteActive) {
        if (isRouteActive) {
            isLaunchingWatch = false
        } else {
            playerHolder.pause(detailCardKey)
        }
    }

    val quickMeta = remember(uniqueMediaKey) {
        app.trailerRepository.quickFallbackMetadata(item)
    }

    fun launchWatch(season: Int?, episode: Int?, episodeTitle: String?, resumeSeconds: Double?) {
        isLaunchingWatch = true
        playerHolder.stopAndDetach(
            cardKey = detailCardKey,
            releaseExoPlayer = true,
            releaseYouTubePlayer = true
        )
        val watchBackdrop = movieDetail?.backdropURL
            ?: showDetail?.backdropURL
            ?: item.backdropURL
            ?: quickMeta.backdropUrl
            ?: item.posterURL
        val watchLogo = movieDetail?.logoURL ?: showDetail?.logoURL ?: quickMeta.logoUrl
        onOpenWatch(
            WatchTarget(
                tmdbId = item.id,
                mediaType = if (isTV) MediaType.TV else MediaType.MOVIE,
                title = movieDetail?.title ?: showDetail?.name ?: item.displayTitle,
                year = movieDetail?.year ?: showDetail?.year ?: item.year,
                posterPath = movieDetail?.posterPath ?: showDetail?.posterPath ?: item.posterPath,
                backdropURL = watchBackdrop,
                imdbId = movieDetail?.resolvedImdbId ?: showDetail?.resolvedImdbId ?: resolvedPrefetchImdbId,
                season = season,
                episode = episode,
                episodeTitle = episodeTitle,
                seasons = showDetail?.seasons.orEmpty(),
                initialStreamURL = activeProgress?.streamURLString?.takeIf {
                    resumeSeconds != null && it.isNotBlank()
                },
                initialStreamTitle = activeProgress?.streamTitle?.takeIf { resumeSeconds != null },
                resumeTimeSeconds = resumeSeconds,
                logoURL = watchLogo,
                overview = movieDetail?.overview ?: showDetail?.overview ?: item.overview
            )
        )
    }

    val youtubeVideos = remember(allVideos, trailer, detailsTrailerEnabled) {
        if (!detailsTrailerEnabled) return@remember emptyList()
        val combined = if (allVideos.isNotEmpty()) allVideos else listOfNotNull(trailer)
        combined.asSequence()
            .filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            .distinctBy { it.key }
            .sortedWith(
                compareByDescending<VideoItem> { it.official == true }
                    .thenBy {
                        when (it.type.lowercase(Locale.US)) {
                            "trailer" -> 0
                            "teaser" -> 1
                            "clip" -> 2
                            "featurette" -> 3
                            else -> 4
                        }
                    }
            )
            .take(12)
            .toList()
    }

    val activeTrailerVideo = if (detailsTrailerEnabled) (manualTrailerVideo ?: trailer) else null
    val trailerSource: TrailerSource? = remember(activeTrailerVideo, detailsTrailerEnabled) {
        if (!detailsTrailerEnabled) return@remember null
        activeTrailerVideo?.takeIf { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            ?.let { TrailerSource.YouTube(it.key) }
    }
    val activePlayerKey by playerHolder.activeCardKey.collectAsState()
    val isVideoReady by playerHolder.isVideoReady.collectAsState()
    val isPlayerPlaying by playerHolder.isPlaying.collectAsState()
    val playbackEndedCount by playerHolder.playbackEndedCount.collectAsState()
    val hasPlayerError by playerHolder.hasError.collectAsState()
    var trailerAutoplayCancelledByNav by remember(uniqueMediaKey) { mutableStateOf(false) }

    val canAutoplayTrailer = remember(
        detailsTrailerEnabled,
        isRouteActive,
        isLifecycleResumed,
        isDetailLoaded,
        isLaunchingWatch,
        activeFullScreenTrailer,
        autoplayPreviews,
        manualTrailerVideo,
        trailerAutoplayCancelledByNav,
        networkConnected
    ) {
        shouldAutoplayDetailTrailer(
            detailsTrailerEnabled = detailsTrailerEnabled,
            autoplayPreviews = autoplayPreviews,
            isRouteActive = isRouteActive,
            isLifecycleResumed = isLifecycleResumed,
            isDetailLoaded = isDetailLoaded,
            isLaunchingWatch = isLaunchingWatch,
            hasFullScreenTrailer = activeFullScreenTrailer != null,
            hasManualTrailer = manualTrailerVideo != null,
            cancelledByNavigation = trailerAutoplayCancelledByNav,
            networkConnected = networkConnected
        )
    }

    val resolvedTitle = movieDetail?.title ?: showDetail?.name ?: item.displayTitle
    val resolvedOverview = (movieDetail?.overview ?: showDetail?.overview ?: item.overview ?: quickMeta.overview)?.trim()?.takeIf { it.isNotEmpty() }
    val resolvedArt = movieDetail?.backdropURL ?: showDetail?.backdropURL ?: item.backdropURL ?: quickMeta.backdropUrl ?: item.posterURL
    val resolvedLogo = movieDetail?.logoURL ?: showDetail?.logoURL ?: quickMeta.logoUrl
    val resolvedYear = movieDetail?.year ?: showDetail?.year ?: item.year
    val resolvedRuntime = movieDetail?.formattedRuntime?.takeIf { it.isNotEmpty() }
        ?: showDetail?.numberOfSeasons?.takeIf { it > 0 }?.let { "$it Season${if (it == 1) "" else "s"}" }
        ?: quickMeta.runtimeOrSeasons?.takeIf { it.isNotBlank() }
        ?: ""
    val resolvedGenres = remember(movieDetail, showDetail, item.genreIds) {
        val loaded = (movieDetail?.genres ?: showDetail?.genres).orEmpty()
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
        if (loaded.isNotEmpty()) loaded else TrailerRepository.genreNamesFor(item.genreIds)
    }
    val resolvedCert = (movieDetail?.certification ?: showDetail?.certification ?: quickMeta.certification)?.trim()?.takeIf { it.isNotEmpty() }
    val contentWarnings = (movieDetail?.contentWarnings ?: showDetail?.contentWarnings).orEmpty()
    val resolvedRating = (movieDetail?.voteAverage ?: showDetail?.voteAverage ?: item.voteAverage)?.takeIf { it > 0.0 }
    val qualityBadge = remember(activeProgress?.streamTitle, prefetchedQualityBadge) {
        if (activeProgress?.streamTitle != null) {
            detectQualityBadge(activeProgress.streamTitle)
        } else {
            prefetchedQualityBadge ?: "HD"
        }
    }
    val audioBadge = remember(activeProgress?.streamTitle, prefetchedAudioBadge) {
        detectAudioBadge(activeProgress?.streamTitle) ?: prefetchedAudioBadge
    }
    val activeStreamFormatTags = remember(activeProgress?.streamTitle) {
        activeProgress?.streamTitle?.let { SourceFilterEngine.extractVideoFormatTags(it.lowercase(Locale.US)) }.orEmpty()
    }
    val hasDolbyVision = prefetchedHasDV || "DV" in activeStreamFormatTags
    val hdrBadge = prefetchedHdrBadge ?: activeStreamFormatTags.firstOrNull { it.startsWith("HDR") }
    val resolvedLanguageSummary = remember(prefetchedLanguages, movieDetail, showDetail) {
        val fromStreams = prefetchedLanguages
        val names = if (fromStreams.isNotEmpty()) {
            fromStreams
        } else {
            val spoken = (movieDetail?.spokenLanguages ?: showDetail?.spokenLanguages).orEmpty()
                .map { it.displayName.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            if (spoken.isNotEmpty()) {
                spoken
            } else {
                val origCode = (movieDetail?.originalLanguage ?: showDetail?.originalLanguage)?.trim().orEmpty()
                if (origCode.isNotEmpty()) {
                    val display = Locale(origCode).getDisplayLanguage(Locale.ENGLISH)
                        .takeIf { it.isNotBlank() } ?: origCode.uppercase(Locale.US)
                    listOf(display)
                } else {
                    emptyList()
                }
            }
        }
        when {
            names.isEmpty() -> null
            names.size <= 2 -> names.joinToString(", ")
            else -> "${names[0]}, ${names[1]} +${names.size - 2}"
        }
    }
    val resolvedStudios = remember(movieDetail, showDetail) {
        (movieDetail?.productionCompanies ?: showDetail?.productionCompanies).orEmpty()
    }
    val resolvedNetworks = remember(showDetail) {
        showDetail?.networks.orEmpty()
    }

    val playFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val castCrewStudiosFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val episodesMoreFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val moreLikeFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val reviewsFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val addFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val likeFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val watchedFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val muteFocusRequester = remember(uniqueMediaKey) { FocusRequester() }

    val hasMuteButton = trailerSource != null && !hasPlayerError
    val showSeasonsSection = isTV && seasonNumbers.isNotEmpty()
    val showEpisodesOrTrailersButton = (isTV && showSeasonsSection) || (!isTV && youtubeVideos.isNotEmpty())
    val hasActiveOverlay = showEpisodesMoreOverlay ||
        showRatingsMapOverlay ||
        showMoreLikeThisOverlay ||
        showCastCrewStudiosOverlay ||
        showReviewsOverlay ||
        activeReview != null ||
        activeFullScreenTrailer != null

    // Fetch all season episodes in parallel when Ratings Map opens (reusing cached seasons immediately).
    LaunchedEffect(showRatingsMapOverlay, uniqueMediaKey, seasonNumbers) {
        if (!showRatingsMapOverlay || !isTV || seasonNumbers.isEmpty()) return@LaunchedEffect
        val initialMap = LinkedHashMap<Int, List<com.cinevault.tv.model.EpisodeItem>>(seasonNumbers.size)
        seasonNumbers.forEach { sNum ->
            val cached = if (sNum == selectedSeason && episodes.isNotEmpty()) {
                episodes
            } else {
                ScreenSessionCache.getEpisodes(uniqueMediaKey, sNum)
            }
            if (!cached.isNullOrEmpty()) {
                initialMap[sNum] = cached
            }
        }
        if (initialMap.isNotEmpty()) {
            ratingsMapSeasons = ratingsMapSeasons + initialMap
        }
        val missing = seasonNumbers.filter { ratingsMapSeasons[it].isNullOrEmpty() }
        if (missing.isEmpty()) {
            isLoadingRatingsMap = false
            return@LaunchedEffect
        }
        isLoadingRatingsMap = true
        try {
            val fetchedPairs = coroutineScope {
                missing.map { sNum ->
                    async {
                        val loaded = try {
                            tmdb.fetchSeasonEpisodes(item.id, sNum)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                        if (loaded.isNotEmpty()) {
                            ScreenSessionCache.putEpisodes(uniqueMediaKey, sNum, loaded)
                        }
                        sNum to loaded
                    }
                }.awaitAll()
            }
            val merged = LinkedHashMap<Int, List<com.cinevault.tv.model.EpisodeItem>>(ratingsMapSeasons)
            fetchedPairs.forEach { (sNum, eps) -> merged[sNum] = eps }
            ratingsMapSeasons = merged
        } finally {
            isLoadingRatingsMap = false
        }
    }

    var hasHeroFocus by remember(uniqueMediaKey) { mutableStateOf(false) }
    var lastFocusedHeroSlot by rememberSaveable(uniqueMediaKey) { mutableStateOf("play") }
    val heroFocusGuard = remember(uniqueMediaKey) { PendingFocusRestoreGuard(lastFocusedHeroSlot) }

    // Restore focus to the last focused hero action (defaulting to Play) whenever this Details page opens or returns.
    LaunchedEffect(
        uniqueMediaKey,
        isRouteActive,
        hasActiveOverlay,
        isDetailLoaded,
        showEpisodesOrTrailersButton,
        hasMuteButton
    ) {
        if (!isRouteActive || hasActiveOverlay) return@LaunchedEffect
        if (lastFocusedHeroSlot == "episodes" && !showEpisodesOrTrailersButton && !isDetailLoaded) {
            return@LaunchedEffect
        }
        val expectedSlot = when (lastFocusedHeroSlot) {
            "mute" -> if (hasMuteButton) "mute" else "play"
            "episodes" -> if (showEpisodesOrTrailersButton) "episodes" else "play"
            else -> lastFocusedHeroSlot
        }
        val targetRequester = when (expectedSlot) {
            "add" -> addFocusRequester
            "like" -> likeFocusRequester
            "watched" -> watchedFocusRequester
            "mute" -> muteFocusRequester
            "cast" -> castCrewStudiosFocusRequester
            "episodes" -> episodesMoreFocusRequester
            "moreLike" -> moreLikeFocusRequester
            "reviews" -> reviewsFocusRequester
            else -> playFocusRequester
        }
        heroFocusGuard.arm(expectedSlot)
        val ok = requestFocusWithRetry(
            focusRequester = targetRequester,
            isStillValid = { isRouteActive && !hasActiveOverlay }
        )
        if (!ok && targetRequester != playFocusRequester && isRouteActive && !hasActiveOverlay) {
            heroFocusGuard.arm("play")
            requestFocusWithRetry(
                focusRequester = playFocusRequester,
                maxAttempts = 8,
                isStillValid = { isRouteActive && !hasActiveOverlay }
            )
        }
        heroFocusGuard.markRestored()
    }

    var isCinematicFaded by remember(uniqueMediaKey) { mutableStateOf(false) }
    val remoteActivityEvents = remember(uniqueMediaKey) { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

    fun handleDetailBack() {
        isCinematicFaded = false
        when {
            activeFullScreenTrailer != null -> activeFullScreenTrailer = null
            activeReview != null -> activeReview = null
            showReviewsOverlay -> {
                lastFocusedHeroSlot = "reviews"
                heroFocusGuard.arm("reviews")
                showReviewsOverlay = false
            }
            showCastCrewStudiosOverlay -> {
                lastFocusedHeroSlot = "cast"
                heroFocusGuard.arm("cast")
                showCastCrewStudiosOverlay = false
            }
            showRatingsMapOverlay -> {
                showRatingsMapOverlay = false
            }
            showEpisodesMoreOverlay -> {
                lastFocusedHeroSlot = "episodes"
                heroFocusGuard.arm("episodes")
                showEpisodesMoreOverlay = false
            }
            showMoreLikeThisOverlay -> {
                lastFocusedHeroSlot = "moreLike"
                heroFocusGuard.arm("moreLike")
                showMoreLikeThisOverlay = false
            }
            else -> {
                playerHolder.stopAndDetach(detailCardKey)
                onBack()
            }
        }
    }

    BackHandler(enabled = isRouteActive) {
        handleDetailBack()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    val isBackLike = keyEvent.key == Key.Back ||
                        keyEvent.key == Key.Escape ||
                        keyEvent.key == Key.ButtonB
                    if (isBackLike && keyEvent.nativeKeyEvent.repeatCount > 0) {
                        return@onPreviewKeyEvent true
                    }
                    isCinematicFaded = false
                    if (!hasActiveOverlay) {
                        remoteActivityEvents.tryEmit(Unit)
                    }
                    val isDpadNavKey = keyEvent.key == Key.DirectionUp ||
                        keyEvent.key == Key.DirectionDown ||
                        keyEvent.key == Key.DirectionLeft ||
                        keyEvent.key == Key.DirectionRight
                    if (isDpadNavKey && !hasActiveOverlay && manualTrailerVideo == null && !(activePlayerKey == detailCardKey && isPlayerPlaying)) {
                        trailerAutoplayCancelledByNav = true
                    }
                    if (hasActiveOverlay && (keyEvent.key == Key.Escape || keyEvent.key == Key.ButtonB)) {
                        handleDetailBack()
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        val viewport = LocalTVViewport.current
        val hPad = viewport.horizontalPadding
        val vPad = viewport.verticalPadding
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val topSafePad = maxOf(vPad, statusBarTop + 12.dp)
        val heroHeight = maxHeight
        val heroActionWidth = (maxWidth * 0.32f).coerceIn(240.dp, 380.dp)

        // Start trailer after dwell (or immediately when selected from Trailers overlay).
        // When Details trailers are disabled in Playback settings, zero YouTube/Chromium work runs.
        LaunchedEffect(detailCardKey, detailsTrailerEnabled, canAutoplayTrailer, hasActiveOverlay, trailerSource, manualTrailerVideo, activeFullScreenTrailer) {
            val source = trailerSource
            if (!detailsTrailerEnabled) {
                if (activePlayerKey == detailCardKey) {
                    playerHolder.stopAndDetach(detailCardKey, releaseYouTubePlayer = true)
                }
                return@LaunchedEffect
            }
            if (!canAutoplayTrailer || source == null) {
                if (isLaunchingWatch || activeFullScreenTrailer != null || (!autoplayPreviews && manualTrailerVideo == null) || source == null) {
                    val releaseWebView = isLaunchingWatch || activeFullScreenTrailer != null
                    playerHolder.stopAndDetach(detailCardKey, releaseYouTubePlayer = releaseWebView)
                } else {
                    playerHolder.pause(detailCardKey)
                }
                return@LaunchedEffect
            }
            if (hasActiveOverlay) {
                playerHolder.pause(detailCardKey)
                return@LaunchedEffect
            }
            if (playerHolder.activeCardKey.value == detailCardKey && manualTrailerVideo == null) {
                playerHolder.resume(detailCardKey, muted = isMuted, disableCaptions = true)
            } else {
                if (manualTrailerVideo == null) delay(850L)
                if (!hasActiveOverlay &&
                    isLifecycleResumed &&
                    isRouteActive &&
                    !isLaunchingWatch &&
                    detailsTrailerEnabled &&
                    (!trailerAutoplayCancelledByNav || manualTrailerVideo != null)
                ) {
                    playerHolder.play(
                        cardKey = detailCardKey,
                        source = source,
                        muted = isMuted,
                        disableCaptions = true
                    )
                }
            }
        }

        LaunchedEffect(activePlayerKey, isMuted) {
            if (activePlayerKey == detailCardKey) {
                playerHolder.setMuted(isMuted)
            }
        }

        val shouldAttachVideo = detailsTrailerEnabled &&
            isRouteActive &&
            isDetailLoaded &&
            !isLaunchingWatch &&
            (autoplayPreviews || manualTrailerVideo != null) &&
            trailerSource != null &&
            !hasPlayerError &&
            activePlayerKey == detailCardKey
        val isVideoShowing = shouldAttachVideo && isVideoReady && !hasActiveOverlay && canAutoplayTrailer
        val isTrailerActuallyPlaying = isVideoShowing && isPlayerPlaying

        // Enter cinematic fade 5s after the background trailer actually starts playing
        // with no remote input; restore immediately on remote key, trailer end/error/pause, or overlay.
        LaunchedEffect(
            uniqueMediaKey,
            isTrailerActuallyPlaying,
            hasActiveOverlay,
            hasPlayerError,
            playbackEndedCount
        ) {
            isCinematicFaded = false
            if (!isTrailerActuallyPlaying || hasActiveOverlay || hasPlayerError) {
                return@LaunchedEffect
            }
            remoteActivityEvents
                .onStart { emit(Unit) }
                .collectLatest {
                    isCinematicFaded = false
                    delay(5_000L)
                    isCinematicFaded = true
                }
        }

        val cinematicFadeState = animateFloatAsState(
            targetValue = if (isCinematicFaded) 1f else 0f,
            animationSpec = if (isCinematicFaded) {
                tween(durationMillis = 600, easing = FastOutSlowInEasing)
            } else {
                tween(durationMillis = 120, easing = FastOutSlowInEasing)
            },
            label = "detailCinematicFade"
        )

        val videoAlphaState = animateFloatAsState(
            targetValue = if (isVideoShowing) 1f else 0f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "detailHeroVideoAlpha"
        )

        // Slow zoom on the backdrop while there is no active trailer video
        val stillZoom = remember(uniqueMediaKey) { Animatable(1.0f) }
        LaunchedEffect(uniqueMediaKey, isVideoShowing, isRouteActive, isLifecycleResumed) {
            if (!isVideoShowing && isRouteActive && isLifecycleResumed) {
                stillZoom.animateTo(
                    targetValue = 1.07f,
                    animationSpec = tween(durationMillis = 10_000, easing = FastOutSlowInEasing)
                )
            } else {
                stillZoom.stop()
            }
        }

        // Exact match to ShowcaseRowTV / MoviePosterCardTV's Coil RAM cache key so frame 0 is painted instantly.
        val previewBackdropUrl = item.cardBackdropURL
        val previewBackdropRequest = remember(previewBackdropUrl) {
            previewBackdropUrl?.let { url ->
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(780, 439)
                    .scale(Scale.FILL)
                    .build()
            }
        }
        val backdropRequest = remember(resolvedArt) {
            resolvedArt?.let { rawUrl ->
                val hiResUrl = rawUrl
                    .replace("/t/p/w780/", "/t/p/original/")
                    .replace("/t/p/w1280/", "/t/p/original/")
                ImageRequest.Builder(context)
                    .data(hiResUrl)
                    .crossfade(false)
                    .allowRgb565(CineVaultApplication.instance.isLowRamTv)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1920, 1080)
                    .precision(Precision.INEXACT)
                    .scale(Scale.FILL)
                    .build()
            }
        }
        val logoRequest = remember(resolvedLogo) {
            resolvedLogo?.let { rawUrl ->
                val hiResLogo = rawUrl
                    .replace("/t/p/w300/", "/t/p/original/")
                    .replace("/t/p/w500/", "/t/p/original/")
                ImageRequest.Builder(context)
                    .data(hiResLogo)
                    .crossfade(false)
                    .allowRgb565(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1200, 420)
                    .precision(Precision.INEXACT)
                    .build()
            }
        }

        val primaryGenre = resolvedGenres.firstOrNull()?.takeIf { it.isNotBlank() }
        val resumeProgressFraction = if (isPartlyWatched && activeProgress != null) {
            activeProgress.progressFraction.toFloat().coerceIn(0.02f, 0.98f)
        } else {
            null
        }
        val remainingTimeText = remember(isPartlyWatched, activeProgress) {
            if (!isPartlyWatched || activeProgress == null) return@remember null
            val remainingSec = (activeProgress.durationSeconds - activeProgress.positionSeconds).coerceAtLeast(0.0)
            val remainingMin = (remainingSec / 60.0).toInt()
            when {
                remainingMin <= 0 -> null
                remainingMin >= 60 -> "${remainingMin / 60}h ${remainingMin % 60}m left"
                else -> "${remainingMin}m left"
            }
        }

        val ambientImageUrl = item.posterURL ?: item.cardBackdropURL ?: item.backdropURL
        var detailAmbientColor by remember(uniqueMediaKey) {
            mutableStateOf(PosterColorExtractor.cachedPalette(uniqueMediaKey)?.accentColor)
        }
        LaunchedEffect(uniqueMediaKey, ambientImageUrl) {
            if (detailAmbientColor == null && !ambientImageUrl.isNullOrBlank()) {
                val extracted = PosterColorExtractor.extractPalette(
                    context = context,
                    imageLoader = context.imageLoader,
                    cacheKey = uniqueMediaKey,
                    url = ambientImageUrl
                )
                if (extracted != null) {
                    detailAmbientColor = extracted.accentColor
                }
            }
        }

        DetailHeroSection(
            heroHeight = heroHeight,
            ambientGlowColor = detailAmbientColor,
            heroActionWidth = heroActionWidth,
            hPad = hPad,
            vPad = vPad,
            topSafePad = topSafePad,
            previewBackdropRequest = previewBackdropRequest,
            backdropRequest = backdropRequest,
            logoRequest = logoRequest,
            stillZoomProvider = { stillZoom.value },
            shouldAttachVideo = shouldAttachVideo,
            trailerSource = trailerSource,
            playerHolder = playerHolder,
            videoAlphaProvider = { videoAlphaState.value },
            cinematicFadeProvider = { cinematicFadeState.value },
            isTV = isTV,
            resolvedTitle = resolvedTitle,
            resolvedYear = resolvedYear,
            primaryGenre = primaryGenre,
            resolvedRuntime = resolvedRuntime,
            qualityBadge = qualityBadge,
            hasDolbyVision = hasDolbyVision,
            hdrBadge = hdrBadge,
            audioBadge = audioBadge,
            languageSummary = resolvedLanguageSummary,
            resolvedRating = resolvedRating,
            resolvedCert = resolvedCert,
            contentWarnings = contentWarnings,
            resolvedOverview = resolvedOverview,
            isDetailLoaded = isDetailLoaded,
            loadError = if (movieDetail == null && showDetail == null) loadError else null,
            inWatchlist = currentEntry?.isWatchlist == true,
            isLiked = currentEntry?.isFavorite == true,
            isWatched = isTitleWatched,
            hasMuteButton = hasMuteButton,
            isMuted = isMuted,
            ctaText = heroPlayPlan.label,
            resumeProgressFraction = resumeProgressFraction,
            remainingTimeText = remainingTimeText,
            sourcePreviewText = sourcePreviewText,
            sourcePreviewState = sourcePreviewState,
            showEpisodesOrTrailersButton = showEpisodesOrTrailersButton,
            addFocusRequester = addFocusRequester,
            likeFocusRequester = likeFocusRequester,
            watchedFocusRequester = watchedFocusRequester,
            muteFocusRequester = muteFocusRequester,
            playFocusRequester = playFocusRequester,
            castCrewStudiosFocusRequester = castCrewStudiosFocusRequester,
            episodesMoreFocusRequester = episodesMoreFocusRequester,
            moreLikeFocusRequester = moreLikeFocusRequester,
            reviewsFocusRequester = reviewsFocusRequester,
            onHeroFocusChanged = { focused -> hasHeroFocus = focused },
            onHeroSlotFocused = { slot ->
                if (heroFocusGuard.shouldRecordFocus(slot)) {
                    lastFocusedHeroSlot = slot
                }
            },
            onToggleWatchlist = { store.toggleWatchlist(item) },
            onToggleFavorite = { store.toggleFavorite(item) },
            onToggleWatched = { store.toggleWatched(item) },
            onToggleMute = { layoutStore.setTrailerMuted(!isMuted) },
            onPlayClick = {
                lastFocusedHeroSlot = "play"
                launchWatch(
                    season = heroPlayPlan.season,
                    episode = heroPlayPlan.episode,
                    episodeTitle = heroPlayPlan.episodeTitle,
                    resumeSeconds = heroPlayPlan.resumeSeconds
                )
            },
            onCastCrewStudiosClick = {
                lastFocusedHeroSlot = "cast"
                showCastCrewStudiosOverlay = true
            },
            onEpisodesOrTrailersClick = {
                lastFocusedHeroSlot = "episodes"
                episodesMoreInitialPaneName = (if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS).name
                showEpisodesMoreOverlay = true
            },
            onMoreLikeThisClick = {
                lastFocusedHeroSlot = "moreLike"
                showMoreLikeThisOverlay = true
            },
            onReviewsClick = {
                lastFocusedHeroSlot = "reviews"
                showReviewsOverlay = true
            },
            onRetryLoad = if (loadError != null && movieDetail == null && showDetail == null) {
                { reloadNonce++ }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = !hasActiveOverlay }
        )

        AnimatedVisibility(
            visible = showCastCrewStudiosOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = isRouteActive && showCastCrewStudiosOverlay }
        ) {
            CompositionLocalProvider(LocalDetailAccent provides resolveDetailActionAccent(detailAmbientColor)) {
            CastCrewStudiosOverlay(
                title = resolvedTitle,
                isTV = isTV,
                year = resolvedYear,
                runtimeOrSeasons = resolvedRuntime,
                certification = resolvedCert,
                backdropUrl = resolvedArt,
                logoUrl = resolvedLogo,
                cast = cast,
                crew = crew,
                studios = resolvedStudios,
                networks = resolvedNetworks,
                isRouteActive = isRouteActive && showCastCrewStudiosOverlay,
                onSelectPerson = { personId ->
                    onOpenPerson(personId)
                },
                onSelectStudio = { company, isNetwork ->
                    onOpenStudio(company, isNetwork)
                }
            )
            }
        }

        AnimatedVisibility(
            visible = showMoreLikeThisOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = isRouteActive && showMoreLikeThisOverlay }
        ) {
            CompositionLocalProvider(LocalDetailAccent provides resolveDetailActionAccent(detailAmbientColor)) {
            MoreLikeThisOverlay(
                parentMediaId = item.id,
                title = resolvedTitle,
                isTV = isTV,
                year = resolvedYear,
                runtimeOrSeasons = resolvedRuntime,
                certification = resolvedCert,
                backdropUrl = resolvedArt,
                logoUrl = resolvedLogo,
                recs = recs,
                isRecsLoaded = isRecsLoaded,
                isRouteActive = isRouteActive && showMoreLikeThisOverlay,
                canLoadMore = recsHasMore,
                isLoadingMore = isLoadingMoreRecs,
                onLoadMore = ::loadMoreRecs,
                onOpenDetail = { rec ->
                    onOpenDetail(rec)
                }
            )
            }
        }

        AnimatedVisibility(
            visible = showReviewsOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = isRouteActive && showReviewsOverlay && activeReview == null }
        ) {
            CompositionLocalProvider(LocalDetailAccent provides resolveDetailActionAccent(detailAmbientColor)) {
            ReviewsOverlay(
                title = resolvedTitle,
                isTV = isTV,
                year = resolvedYear,
                runtimeOrSeasons = resolvedRuntime,
                certification = resolvedCert,
                rating = resolvedRating,
                backdropUrl = resolvedArt,
                logoUrl = resolvedLogo,
                reviews = reviews,
                isRouteActive = isRouteActive && showReviewsOverlay,
                isReaderOpen = activeReview != null,
                canLoadMore = reviewsHasMore,
                isLoadingMore = isLoadingMoreReviews,
                onLoadMore = ::loadMoreReviews,
                onSelectReview = { activeReview = it }
            )
            }
        }

        activeReview?.let { review ->
            CompositionLocalProvider(LocalDetailAccent provides resolveDetailActionAccent(detailAmbientColor)) {
                ReviewReaderDialog(
                    review = review,
                    onDismiss = { activeReview = null }
                )
            }
        }

        AnimatedVisibility(
            visible = showEpisodesMoreOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = isRouteActive && showEpisodesMoreOverlay && activeFullScreenTrailer == null && !showRatingsMapOverlay }
        ) {
            CompositionLocalProvider(LocalDetailAccent provides resolveDetailActionAccent(detailAmbientColor)) {
            EpisodesMoreOverlay(
                title = resolvedTitle,
                isTV = isTV,
                year = resolvedYear,
                certification = resolvedCert,
                backdropUrl = resolvedArt,
                logoUrl = resolvedLogo,
                seasonNumbers = seasonNumbers,
                seasonsInfo = showDetail?.seasons.orEmpty(),
                selectedSeason = selectedSeason,
                episodes = episodes,
                loadingEpisodes = loadingEpisodes,
                activeProgress = activeProgress,
                videos = youtubeVideos,
                initialPane = episodesMoreInitialPane,
                watchedEpisodeKeys = watchedEpisodes,
                isShowWatched = isTitleWatched,
                tmdbId = item.id,
                isRouteActive = isRouteActive && showEpisodesMoreOverlay && activeFullScreenTrailer == null && !showRatingsMapOverlay,
                onMarkSeasonWatched = { seasonNum, watched ->
                    store.markSeasonWatched(
                        tmdbId = item.id,
                        season = seasonNum,
                        episodeNumbers = episodes
                            .filter { it.seasonNumber == seasonNum }
                            .map { it.episodeNumber },
                        watched = watched
                    )
                },
                onOpenRatingsMap = if (isTV && seasonNumbers.isNotEmpty()) {
                    { showRatingsMapOverlay = true }
                } else {
                    null
                },
                onSelectSeason = { seasonNum ->
                    seasonFetchJob?.cancel()
                    seasonFetchJob = null
                    selectedSeason = seasonNum
                    val cached = ScreenSessionCache.getEpisodes(uniqueMediaKey, seasonNum)
                    if (cached != null) {
                        episodes = cached
                        loadingEpisodes = false
                    } else {
                        loadingEpisodes = true
                        episodes = emptyList()
                        seasonFetchJob = scope.launch {
                            try {
                                val loaded = try {
                                    tmdb.fetchSeasonEpisodes(item.id, seasonNum)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    emptyList()
                                }
                                if (loaded.isNotEmpty()) {
                                    ScreenSessionCache.putEpisodes(uniqueMediaKey, seasonNum, loaded)
                                }
                                if (selectedSeason == seasonNum) {
                                    episodes = loaded
                                    loadingEpisodes = false
                                }
                            } finally {
                                if (selectedSeason == seasonNum && loadingEpisodes) {
                                    loadingEpisodes = false
                                }
                            }
                        }
                    }
                },
                onPlayEpisode = { ep, epProgress ->
                    launchWatch(
                        season = ep.seasonNumber,
                        episode = ep.episodeNumber,
                        episodeTitle = ep.name,
                        resumeSeconds = if (epProgress in 0.02..0.92) {
                            activeProgress?.positionSeconds
                        } else {
                            null
                        }
                    )
                },
                onPlayVideo = { video ->
                    // Release the background hero WebView before opening the full-screen trailer player so
                    // two YouTube Chromium WebViews never coexist in TV RAM, and keep Trailers & More underneath.
                    playerHolder.stopAndDetach(detailCardKey, releaseYouTubePlayer = true)
                    activeFullScreenTrailer = video
                }
            )
            }
        }

        AnimatedVisibility(
            visible = showRatingsMapOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = isRouteActive && showRatingsMapOverlay }
        ) {
            CompositionLocalProvider(LocalDetailAccent provides resolveDetailActionAccent(detailAmbientColor)) {
                RatingsMapOverlay(
                    title = resolvedTitle,
                    year = resolvedYear,
                    backdropUrl = resolvedArt,
                    seasonNumbers = seasonNumbers,
                    seasonEpisodes = ratingsMapSeasons,
                    isLoading = isLoadingRatingsMap,
                    watchedEpisodeKeys = watchedEpisodes,
                    isShowWatched = isTitleWatched,
                    tmdbId = item.id,
                    isRouteActive = isRouteActive && showRatingsMapOverlay,
                    onPlayEpisode = { ep ->
                        val matchesProgress = activeProgress?.season == ep.seasonNumber &&
                            activeProgress.episode == ep.episodeNumber &&
                            activeProgress.progressFraction in 0.02..0.92
                        launchWatch(
                            season = ep.seasonNumber,
                            episode = ep.episodeNumber,
                            episodeTitle = ep.name,
                            resumeSeconds = if (matchesProgress) activeProgress?.positionSeconds else null
                        )
                    }
                )
            }
        }

        activeFullScreenTrailer?.let { selectedVideo ->
            FullScreenTrailerPlayerOverlay(
                mediaTitle = resolvedTitle,
                video = selectedVideo,
                onClose = { activeFullScreenTrailer = null },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

internal fun shouldAutoplayDetailTrailer(
    detailsTrailerEnabled: Boolean,
    autoplayPreviews: Boolean,
    isRouteActive: Boolean,
    isLifecycleResumed: Boolean,
    isDetailLoaded: Boolean,
    isLaunchingWatch: Boolean,
    hasFullScreenTrailer: Boolean,
    hasManualTrailer: Boolean,
    cancelledByNavigation: Boolean,
    networkConnected: Boolean
): Boolean {
    if (!detailsTrailerEnabled) return false
    if (!isRouteActive || !isLifecycleResumed || !isDetailLoaded || isLaunchingWatch || hasFullScreenTrailer) {
        return false
    }
    if (!networkConnected) return false
    if (hasManualTrailer) return true
    return autoplayPreviews && !cancelledByNavigation
}

internal fun detectQualityBadge(streamTitle: String?): String {
    val upper = streamTitle?.uppercase(Locale.US) ?: return "HD"
    return if (upper.contains("2160P") || upper.contains("4K") || upper.contains("UHD")) "4K" else "HD"
}

internal fun detectAudioBadge(streamTitle: String?): String? {
    val upper = streamTitle?.uppercase(Locale.US) ?: return null
    return when {
        upper.contains("ATMOS") -> "Atmos"
        upper.contains("7.1") -> "7.1"
        upper.contains("5.1") || upper.contains("DDP5") || upper.contains("DD5") ||
            upper.contains("EAC3") || upper.contains("E-AC-3") || upper.contains("AC3") -> "5.1"
        upper.contains("2.0") -> "2.0"
        else -> null
    }
}
