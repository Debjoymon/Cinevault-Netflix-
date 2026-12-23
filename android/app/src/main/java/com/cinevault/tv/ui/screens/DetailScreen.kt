@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalAnimatedVisibilityScope
import com.cinevault.tv.LocalSharedTransitionScope
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.model.CrewMember
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.ImdbMetaSummary
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.MovieDetail
import com.cinevault.tv.model.ShowDetail
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.util.PerfLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

internal val detailTrailerKeyCounter = AtomicLong(0L)

private val WHITESPACE_REGEX = Regex("\\s+")

private data class HeroPlayPlan(
    val label: String,
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?,
    val resumeSeconds: Double?
)

@OptIn(
    ExperimentalComposeUiApi::class,
    ExperimentalLayoutApi::class,
    ExperimentalSharedTransitionApi::class
)
@Composable
fun DetailScreen(
    item: MediaItem,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit,
    onOpenPerson: (Int) -> Unit = {},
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
    var recs by remember(uniqueMediaKey) {
        mutableStateOf(tmdb.cachedRecommendations(item.id, item.resolvedMediaType).orEmpty())
    }
    var isRecsLoaded by remember(uniqueMediaKey) { mutableStateOf(recs.isNotEmpty()) }
    var isDetailLoaded by remember(uniqueMediaKey) {
        mutableStateOf(initialMovieBundle != null || initialTVBundle != null)
    }
    var loadError by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var selectedSeason by remember(uniqueMediaKey) { mutableIntStateOf(1) }
    var episodes by remember(uniqueMediaKey) { mutableStateOf<List<EpisodeItem>>(emptyList()) }
    var loadingEpisodes by remember(uniqueMediaKey) { mutableStateOf(false) }
    var showEpisodesMoreOverlay by remember(uniqueMediaKey) { mutableStateOf(false) }
    var episodesMoreInitialPane by remember(uniqueMediaKey) {
        mutableStateOf(if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS)
    }
    var showMoreLikeThisOverlay by remember(uniqueMediaKey) { mutableStateOf(false) }

    var reviews by remember(uniqueMediaKey) {
        mutableStateOf(tmdb.cachedReviews(item.id, item.resolvedMediaType).orEmpty())
    }
    var isReviewsLoaded by remember(uniqueMediaKey) { mutableStateOf(reviews.isNotEmpty()) }
    var imdbSummary by remember(uniqueMediaKey) { mutableStateOf<ImdbMetaSummary?>(null) }
    var isImdbLoading by remember(uniqueMediaKey) { mutableStateOf(true) }
    var activeReview by remember(uniqueMediaKey) { mutableStateOf<TitleReview?>(null) }

    var sourcePreviewState by remember(uniqueMediaKey) { mutableStateOf(SourcePreviewState.HIDDEN) }
    var sourcePreviewText by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var prefetchedQualityBadge by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }
    var prefetchedAudioBadge by remember(uniqueMediaKey) { mutableStateOf<String?>(null) }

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

    val detailListState = rememberLazyListState()
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    val sharedPosterModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState(key = "poster-${item.id}"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = { _, _ -> tween(durationMillis = 210, easing = FastOutSlowInEasing) }
            )
        }
    } else {
        Modifier
    }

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
                val firstSeason = activeProgress?.season
                    ?: bundle.detail.seasons?.firstOrNull { it.seasonNumber > 0 }?.seasonNumber
                    ?: 1
                selectedSeason = firstSeason
                loadingEpisodes = true
                episodes = runCatching { tmdb.fetchSeasonEpisodes(item.id, firstSeason) }.getOrDefault(emptyList())
                loadingEpisodes = false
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
        activeProgress,
        isPartlyWatched,
        isTitleWatched,
        selectedSeason,
        episodes,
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
            when {
                isPartlyWatched && progSeason != null && progEp != null -> HeroPlayPlan(
                    label = "Resume S${progSeason}E${progEp}",
                    season = progSeason,
                    episode = progEp,
                    episodeTitle = activeProgress.episodeTitle
                        ?: episodes.firstOrNull { it.seasonNumber == progSeason && it.episodeNumber == progEp }?.name,
                    resumeSeconds = activeProgress.positionSeconds
                )
                activeProgress != null && activeProgress.progressFraction > 0.92 && progSeason != null && progEp != null -> {
                    val nextInSeason = episodes.firstOrNull {
                        it.seasonNumber == progSeason && it.episodeNumber == progEp + 1
                    }
                    val nextSeason = seasonNumbers.firstOrNull { it > progSeason }
                    when {
                        nextInSeason != null -> HeroPlayPlan(
                            label = "Play S${progSeason}E${nextInSeason.episodeNumber}",
                            season = progSeason,
                            episode = nextInSeason.episodeNumber,
                            episodeTitle = nextInSeason.name,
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
            return@LaunchedEffect
        }
        if (!isDetailLoaded && prefetchImdbId.isNullOrBlank()) return@LaunchedEffect
        sourcePreviewState = SourcePreviewState.LOADING
        sourcePreviewText = "Checking sources…"
        delay(60L)
        val resolvedImdb = prefetchImdbId?.takeIf { it.isNotBlank() }
            ?: runCatching { tmdb.resolveImdbId(item.id, item.resolvedMediaType) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        if (resolvedImdb == null) {
            sourcePreviewState = SourcePreviewState.HIDDEN
            sourcePreviewText = null
            return@LaunchedEffect
        }
        resolvedPrefetchImdbId = resolvedImdb
        val fetched = runCatching {
            AddonService.fetchStreamsCached(
                mediaType = item.resolvedMediaType,
                imdbId = resolvedImdb,
                season = prefetchSeason,
                episode = prefetchEpisode,
                addons = addons,
                mediaKey = uniqueMediaKey
            )
        }.getOrNull()
        if (fetched == null) {
            sourcePreviewState = SourcePreviewState.HIDDEN
            sourcePreviewText = null
            return@LaunchedEffect
        }
        val playable = fetched.streams.filter { it.isDirectInAppPlayable }
        val filtered = SourceFilterEngine.filterAndSort(playable, sourceFilterConfig).matched
        if (filtered.isEmpty()) {
            sourcePreviewState = SourcePreviewState.NONE
            sourcePreviewText = if (playable.isNotEmpty()) "All sources excluded by filters" else "No sources found"
            prefetchedQualityBadge = null
            prefetchedAudioBadge = null
        } else {
            val bestRes = when {
                filtered.any {
                    val text = "${it.resolution.orEmpty()} ${it.title}".uppercase(Locale.US)
                    text.contains("2160P") || text.contains("4K") || text.contains("UHD")
                } -> "4K"
                filtered.any {
                    val text = "${it.resolution.orEmpty()} ${it.title}".uppercase(Locale.US)
                    text.contains("1080P")
                } -> "1080p"
                filtered.any {
                    val text = "${it.resolution.orEmpty()} ${it.title}".uppercase(Locale.US)
                    text.contains("720P")
                } -> "720p"
                else -> null
            }
            val bestAudio = filtered.firstNotNullOfOrNull { stream ->
                val meta = "${stream.audioTags.joinToString(" ")} ${stream.title} ${stream.subtitle}".uppercase(Locale.US)
                detectAudioBadge(meta)
            }
            prefetchedQualityBadge = if (bestRes == "4K") "4K" else null
            prefetchedAudioBadge = bestAudio
            sourcePreviewState = SourcePreviewState.READY
            sourcePreviewText = listOfNotNull("Sources ready", bestRes, bestAudio).joinToString(" · ")
        }
    }

    // Lazily load "More Like This" after the page appears
    LaunchedEffect(uniqueMediaKey, reloadNonce) {
        if (recs.isNotEmpty() && reloadNonce == 0) {
            isRecsLoaded = true
            return@LaunchedEffect
        }
        isRecsLoaded = false
        withFrameNanos { }
        delay(60L)
        try {
            val fetched = tmdb.fetchRecommendations(item.id, item.resolvedMediaType)
            if (fetched.isNotEmpty() || reloadNonce > 0) {
                recs = fetched
            }
        } finally {
            isRecsLoaded = true
        }
    }

    // Lazily load TMDB written reviews for the bottom Ratings & Reviews section
    LaunchedEffect(uniqueMediaKey, reloadNonce) {
        if (reviews.isNotEmpty() && reloadNonce == 0) {
            isReviewsLoaded = true
            return@LaunchedEffect
        }
        isReviewsLoaded = false
        withFrameNanos { }
        delay(80L)
        try {
            val fetched = tmdb.fetchReviews(item.id, item.resolvedMediaType)
            if (fetched.isNotEmpty() || reloadNonce > 0) {
                reviews = fetched
            }
        } finally {
            isReviewsLoaded = true
        }
    }

    // Load IMDb rating & awards via Cinemeta once IMDb ID is known
    LaunchedEffect(uniqueMediaKey, isDetailLoaded, prefetchImdbId, resolvedPrefetchImdbId, reloadNonce) {
        val candidateImdbId = prefetchImdbId?.takeIf { it.isNotBlank() }
            ?: resolvedPrefetchImdbId?.takeIf { it.isNotBlank() }
        if (candidateImdbId == null && !isDetailLoaded) {
            isImdbLoading = true
            return@LaunchedEffect
        }
        val cleanId = candidateImdbId
            ?: runCatching { tmdb.resolveImdbId(item.id, item.resolvedMediaType) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        if (cleanId == null) {
            isImdbLoading = false
            return@LaunchedEffect
        }
        resolvedPrefetchImdbId = cleanId
        val cached = tmdb.cachedImdbSummary(cleanId, item.resolvedMediaType)
        if (cached != null && reloadNonce == 0) {
            imdbSummary = cached
            isImdbLoading = false
            return@LaunchedEffect
        }
        isImdbLoading = true
        try {
            imdbSummary = tmdb.fetchImdbSummary(cleanId, item.resolvedMediaType)
        } finally {
            isImdbLoading = false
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

    fun launchWatch(season: Int?, episode: Int?, episodeTitle: String?, resumeSeconds: Double?) {
        isLaunchingWatch = true
        playerHolder.stopAndDetach(detailCardKey)
        onOpenWatch(
            WatchTarget(
                tmdbId = item.id,
                mediaType = if (isTV) MediaType.TV else MediaType.MOVIE,
                title = movieDetail?.title ?: showDetail?.name ?: item.displayTitle,
                year = movieDetail?.year ?: showDetail?.year ?: item.year,
                posterPath = movieDetail?.posterPath ?: showDetail?.posterPath ?: item.posterPath,
                backdropURL = movieDetail?.backdropURL ?: showDetail?.backdropURL ?: item.backdropURL,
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
                logoURL = movieDetail?.logoURL ?: showDetail?.logoURL,
                overview = movieDetail?.overview ?: showDetail?.overview ?: item.overview
            )
        )
    }

    val youtubeVideos = remember(allVideos, trailer) {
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

    val activeTrailerVideo = manualTrailerVideo ?: trailer
    val trailerSource: TrailerSource? = remember(activeTrailerVideo) {
        activeTrailerVideo?.takeIf { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            ?.let { TrailerSource.YouTube(it.key) }
    }
    val activePlayerKey by playerHolder.activeCardKey.collectAsState()
    val isVideoReady by playerHolder.isVideoReady.collectAsState()
    val hasPlayerError by playerHolder.hasError.collectAsState()

    val isLowRam = remember(context) { TrailerRepository.isLowRamDevice(context) }
    val canAutoplayTrailer = remember(
        isRouteActive,
        isLifecycleResumed,
        isDetailLoaded,
        isLaunchingWatch,
        autoplayPreviews,
        manualTrailerVideo,
        networkConnected,
        isLowRam
    ) {
        isRouteActive &&
            isLifecycleResumed &&
            isDetailLoaded &&
            !isLaunchingWatch &&
            (autoplayPreviews || manualTrailerVideo != null) &&
            networkConnected &&
            !isLowRam &&
            (!app.networkMonitor.isMeteredOrDataSaver() || manualTrailerVideo != null)
    }

    val resolvedTitle = movieDetail?.title ?: showDetail?.name ?: item.displayTitle
    val resolvedOverview = (movieDetail?.overview ?: showDetail?.overview ?: item.overview)?.trim()?.takeIf { it.isNotEmpty() }
    val resolvedArt = movieDetail?.backdropURL ?: showDetail?.backdropURL ?: item.backdropURL ?: item.posterURL
    val resolvedLogo = movieDetail?.logoURL ?: showDetail?.logoURL
    val resolvedYear = movieDetail?.year ?: showDetail?.year ?: item.year
    val resolvedRuntime = movieDetail?.formattedRuntime?.takeIf { it.isNotEmpty() }
        ?: showDetail?.numberOfSeasons?.takeIf { it > 0 }?.let { "$it Season${if (it == 1) "" else "s"}" }
        ?: ""
    val resolvedGenres = remember(movieDetail, showDetail, item.genreIds) {
        val loaded = (movieDetail?.genres ?: showDetail?.genres).orEmpty()
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
        if (loaded.isNotEmpty()) loaded else TrailerRepository.genreNamesFor(item.genreIds)
    }
    val resolvedCert = (movieDetail?.certification ?: showDetail?.certification)?.trim()?.takeIf { it.isNotEmpty() }
    val contentWarnings = (movieDetail?.contentWarnings ?: showDetail?.contentWarnings).orEmpty()
    val moodTags = remember(movieDetail, showDetail) {
        (movieDetail?.keywords ?: showDetail?.keywords).orEmpty()
            .take(5)
            .map(::formatMoodTag)
    }
    val resolvedRating = (movieDetail?.voteAverage ?: showDetail?.voteAverage ?: item.voteAverage)?.takeIf { it > 0.0 }
    val resolvedVoteCount = (movieDetail?.voteCount ?: showDetail?.voteCount)?.takeIf { it > 0 }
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
    val castAndCrewPeople = remember(cast, crew) {
        buildList {
            val seenIds = HashSet<Int>()
            cast.take(14).forEach { member ->
                if (seenIds.add(member.id)) {
                    add(
                        DetailPersonEntry(
                            id = member.id,
                            name = member.name,
                            role = member.character?.takeIf { it.isNotBlank() } ?: "Cast",
                            photoUrl = member.photoURL,
                            initials = member.initials
                        )
                    )
                }
            }
            crew.forEach { member ->
                if (seenIds.add(member.id)) {
                    add(
                        DetailPersonEntry(
                            id = member.id,
                            name = member.name,
                            role = member.job?.takeIf { it.isNotBlank() } ?: "Crew",
                            photoUrl = member.photoURL,
                            initials = member.initials
                        )
                    )
                }
            }
        }
    }
    val keyDirectorLine = remember(crew) {
        crew.filter {
            val j = it.job?.trim()?.lowercase(Locale.US)
            j == "director" || j == "creator" || j == "showrunner"
        }.take(2).joinToString(", ") { it.name }.takeIf { it.isNotEmpty() }
    }

    val playFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val episodesMoreFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val moreLikeFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val addFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val likeFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val watchedFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val muteFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val firstCastFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val firstReviewFocusRequester = remember(uniqueMediaKey) { FocusRequester() }

    var isHeroComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isCastComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isReviewsComposed by remember(uniqueMediaKey) { mutableStateOf(false) }

    val hasMuteButton = trailerSource != null && !hasPlayerError
    val showSeasonsSection = isTV && seasonNumbers.isNotEmpty()
    val showEpisodesOrTrailersButton = (isTV && showSeasonsSection) || (!isTV && youtubeVideos.isNotEmpty())
    val hasActiveOverlay = showEpisodesMoreOverlay || showMoreLikeThisOverlay || activeReview != null

    val heroOrDefault = if (isHeroComposed) moreLikeFocusRequester else FocusRequester.Default
    val firstBelowHero = when {
        castAndCrewPeople.isNotEmpty() && isCastComposed -> firstCastFocusRequester
        reviews.isNotEmpty() && isReviewsComposed -> firstReviewFocusRequester
        else -> FocusRequester.Cancel
    }
    val belowCast = if (reviews.isNotEmpty() && isReviewsComposed) firstReviewFocusRequester else FocusRequester.Cancel
    val aboveReviews = if (castAndCrewPeople.isNotEmpty() && isCastComposed) firstCastFocusRequester else heroOrDefault

    var hasHeroFocus by remember(uniqueMediaKey) { mutableStateOf(false) }

    // Place initial focus on Play whenever this Details page opens or returns to foreground at the top.
    // Retries across the AnimatedContent enter window until focus actually attaches inside the hero.
    LaunchedEffect(uniqueMediaKey, isRouteActive, isHeroComposed) {
        if (!isRouteActive || !isHeroComposed) return@LaunchedEffect
        if (detailListState.firstVisibleItemIndex > 0) return@LaunchedEffect
        for (attempt in 0 until 15) {
            withFrameNanos { }
            if (hasHeroFocus) break
            if (detailListState.firstVisibleItemIndex > 0) break
            runCatching { playFocusRequester.requestFocus() }
            delay(40L)
        }
    }

    val isDetailScrolled by remember(detailListState) {
        derivedStateOf {
            detailListState.firstVisibleItemIndex > 0 ||
                detailListState.firstVisibleItemScrollOffset > 0
        }
    }
    BackHandler(enabled = isRouteActive && isDetailScrolled && !hasActiveOverlay) {
        scope.launch {
            detailListState.animateScrollToItem(0)
            withFrameNanos { }
            runCatching { playFocusRequester.requestFocus() }
        }
    }
    BackHandler(enabled = isRouteActive && showEpisodesMoreOverlay) {
        showEpisodesMoreOverlay = false
        scope.launch {
            withFrameNanos { }
            runCatching { episodesMoreFocusRequester.requestFocus() }
        }
    }
    BackHandler(enabled = isRouteActive && showMoreLikeThisOverlay) {
        showMoreLikeThisOverlay = false
        scope.launch {
            withFrameNanos { }
            runCatching { moreLikeFocusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        val hPad = 48.dp
        val vPad = 27.dp
        val heroHeight = maxHeight
        val heroActionWidth = (maxWidth * 0.30f).coerceIn(228.dp, 340.dp)
        val heroHeightPx = with(LocalDensity.current) { heroHeight.toPx() }

        val isScrolledPastHero by remember(heroHeightPx) {
            derivedStateOf {
                detailListState.firstVisibleItemIndex > 0 ||
                    detailListState.firstVisibleItemScrollOffset > heroHeightPx * 0.65f
            }
        }

        // Start trailer ~1s after backdrop is shown (or immediately when selected from Trailers overlay)
        LaunchedEffect(detailCardKey, canAutoplayTrailer, isScrolledPastHero, hasActiveOverlay, trailerSource, manualTrailerVideo) {
            val source = trailerSource
            if (!canAutoplayTrailer || source == null) {
                if (isLaunchingWatch || (!autoplayPreviews && manualTrailerVideo == null) || source == null) {
                    playerHolder.stopAndDetach(detailCardKey)
                } else {
                    playerHolder.pause(detailCardKey)
                }
                return@LaunchedEffect
            }
            if (isScrolledPastHero || hasActiveOverlay) {
                playerHolder.pause(detailCardKey)
                return@LaunchedEffect
            }
            if (playerHolder.activeCardKey.value == detailCardKey && manualTrailerVideo == null) {
                playerHolder.resume(detailCardKey, muted = isMuted)
            } else {
                if (manualTrailerVideo == null) delay(650L)
                if (!isScrolledPastHero && !hasActiveOverlay && isLifecycleResumed && isRouteActive && !isLaunchingWatch) {
                    playerHolder.play(cardKey = detailCardKey, source = source, muted = isMuted)
                }
            }
        }

        LaunchedEffect(activePlayerKey, isMuted) {
            if (activePlayerKey == detailCardKey) {
                playerHolder.setMuted(isMuted)
            }
        }

        val shouldAttachVideo = isRouteActive &&
            isDetailLoaded &&
            !isLaunchingWatch &&
            (autoplayPreviews || manualTrailerVideo != null) &&
            trailerSource != null &&
            !hasPlayerError &&
            activePlayerKey == detailCardKey
        val isVideoShowing = shouldAttachVideo && isVideoReady && !isScrolledPastHero && canAutoplayTrailer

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

        val backdropRequest = remember(resolvedArt) {
            resolvedArt?.let { url ->
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(false)
                    .allowRgb565(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1280, 720)
                    .scale(Scale.FILL)
                    .build()
            }
        }
        val logoRequest = remember(resolvedLogo) {
            resolvedLogo?.let { url ->
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(640, 220)
                    .build()
            }
        }

        fun scrollHeroIntoViewIfNeeded() {
            if (detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 0) {
                scope.launch { detailListState.animateScrollToItem(0) }
            }
        }

        val reviewColumns = 2
        val reviewRows = remember(reviews) { reviews.chunked(reviewColumns) }

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(bottom = vPad + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = !hasActiveOverlay }
        ) {
            // 1. Hero
            item(key = "hero", contentType = "hero") {
                DisposableEffect(Unit) {
                    isHeroComposed = true
                    onDispose { isHeroComposed = false }
                }
                val primaryGenre = resolvedGenres.firstOrNull()?.takeIf { it.isNotBlank() }
                DetailHeroSection(
                    heroHeight = heroHeight,
                    heroActionWidth = heroActionWidth,
                    hPad = hPad,
                    vPad = vPad,
                    sharedPosterModifier = sharedPosterModifier,
                    backdropRequest = backdropRequest,
                    logoRequest = logoRequest,
                    stillZoomProvider = { stillZoom.value },
                    shouldAttachVideo = shouldAttachVideo,
                    trailerSource = trailerSource,
                    playerHolder = playerHolder,
                    videoAlphaProvider = { videoAlphaState.value },
                    isTV = isTV,
                    resolvedTitle = resolvedTitle,
                    resolvedYear = resolvedYear,
                    primaryGenre = primaryGenre,
                    resolvedRuntime = resolvedRuntime,
                    qualityBadge = qualityBadge,
                    resolvedRating = resolvedRating,
                    resolvedCert = resolvedCert,
                    contentWarnings = contentWarnings,
                    resolvedOverview = resolvedOverview,
                    isDetailLoaded = isDetailLoaded,
                    loadError = loadError,
                    cast = cast,
                    inWatchlist = currentEntry?.isWatchlist == true,
                    isLiked = currentEntry?.isFavorite == true,
                    isWatched = isTitleWatched,
                    hasMuteButton = hasMuteButton,
                    isMuted = isMuted,
                    ctaText = heroPlayPlan.label,
                    sourcePreviewText = sourcePreviewText,
                    sourcePreviewState = sourcePreviewState,
                    showEpisodesOrTrailersButton = showEpisodesOrTrailersButton,
                    addFocusRequester = addFocusRequester,
                    likeFocusRequester = likeFocusRequester,
                    watchedFocusRequester = watchedFocusRequester,
                    muteFocusRequester = muteFocusRequester,
                    playFocusRequester = playFocusRequester,
                    episodesMoreFocusRequester = episodesMoreFocusRequester,
                    moreLikeFocusRequester = moreLikeFocusRequester,
                    firstBelowHero = firstBelowHero,
                    onHeroFocusChanged = { focused ->
                        hasHeroFocus = focused
                        if (focused) scrollHeroIntoViewIfNeeded()
                    },
                    onToggleWatchlist = { store.toggleWatchlist(item) },
                    onToggleFavorite = { store.toggleFavorite(item) },
                    onToggleWatched = { store.toggleWatched(item) },
                    onToggleMute = { layoutStore.setTrailerMuted(!isMuted) },
                    onPlayClick = {
                        launchWatch(
                            season = heroPlayPlan.season,
                            episode = heroPlayPlan.episode,
                            episodeTitle = heroPlayPlan.episodeTitle,
                            resumeSeconds = heroPlayPlan.resumeSeconds
                        )
                    },
                    onEpisodesOrTrailersClick = {
                        episodesMoreInitialPane = if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS
                        showEpisodesMoreOverlay = true
                    },
                    onMoreLikeThisClick = {
                        showMoreLikeThisOverlay = true
                    }
                )
            }

            // 2. Compact metadata strip directly below hero (Genres, Moods, Content Warnings, Cast expansion, Error/Retry)
            item(key = "info", contentType = "info") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = hPad, end = hPad, top = 6.dp)
                        .animateContentSize(
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                        )
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (resolvedGenres.isNotEmpty()) {
                            DetailLabeledLine(
                                label = "Genres: ",
                                value = resolvedGenres.joinToString(", ")
                            )
                        }
                        if (moodTags.isNotEmpty()) {
                            DetailLabeledLine(
                                label = if (isTV) "This show is: " else "This film is: ",
                                value = moodTags.joinToString(", ")
                            )
                        }
                        if (keyDirectorLine != null) {
                            DetailLabeledLine(
                                label = if (isTV) "Created by: " else "Director: ",
                                value = keyDirectorLine
                            )
                        }
                        if (contentWarnings.isNotEmpty()) {
                            DetailLabeledLine(
                                label = "Advisories: ",
                                value = contentWarnings.joinToString(", ")
                            )
                        }
                        DetailSpecBadge(
                            text = qualityBadge,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        if (audioBadge != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = CineTextPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = audioBadge,
                                    color = CineTextPrimary.copy(alpha = 0.88f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Inline error/retry if network failed with no cached metadata
                    if (loadError != null && movieDetail == null && showDetail == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CineCard)
                                .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = CineAccentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = loadError ?: "Unable to load details.",
                                color = CineTextSecondary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            CineTVButton(
                                text = "Retry",
                                isPrimary = false,
                                onClick = { reloadNonce++ }
                            )
                        }
                    }
                }
            }

            // 3. Cast & Crew Rail
            if (castAndCrewPeople.isNotEmpty()) {
                item(key = "cast_crew_rail", contentType = "cast_crew_rail") {
                    DisposableEffect(Unit) {
                        isCastComposed = true
                        onDispose { isCastComposed = false }
                    }
                    DetailCastCrewSection(
                        people = castAndCrewPeople,
                        firstItemFocusRequester = firstCastFocusRequester,
                        upRequester = heroOrDefault,
                        downRequester = belowCast,
                        hPad = hPad,
                        onSelectPerson = onOpenPerson,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            // 4. IMDb & TMDB Ratings & Reviews
            item(key = "ratings_reviews_header", contentType = "ratings_reviews_header") {
                DetailRatingsSummarySection(
                    imdbSummary = imdbSummary,
                    isImdbLoading = isImdbLoading,
                    tmdbRating = resolvedRating,
                    tmdbVoteCount = resolvedVoteCount,
                    reviewCount = reviews.size,
                    modifier = Modifier.padding(start = hPad, end = hPad, top = 8.dp)
                )
            }

            if (!isReviewsLoaded && reviews.isEmpty()) {
                item(key = "reviews_skeleton", contentType = "reviews_skeleton") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad)
                    ) {
                        repeat(reviewColumns) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CineCard)
                                    .border(1.dp, CineBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 18.dp, vertical = 16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.45f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(CineSurface)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.95f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.82f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                )
                            }
                        }
                    }
                }
            } else if (reviewRows.isNotEmpty()) {
                itemsIndexed(
                    items = reviewRows,
                    key = { _, row -> "review_row_${item.id}_${row.joinToString("_") { it.id }}" },
                    contentType = { _, _ -> "review_row" }
                ) { rowIndex, row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad)
                    ) {
                        row.forEachIndexed { colIndex, review ->
                            val isFirstCard = rowIndex == 0 && colIndex == 0
                            val isFirstRow = rowIndex == 0
                            val isLastRow = rowIndex == reviewRows.lastIndex
                            val isFirstCol = colIndex == 0
                            val isLastCol = colIndex == row.lastIndex

                            key("review_${review.id}") {
                                if (isFirstCard) {
                                    DisposableEffect(Unit) {
                                        isReviewsComposed = true
                                        onDispose { isReviewsComposed = false }
                                    }
                                }
                                DetailReviewCard(
                                    review = review,
                                    onClick = { activeReview = review },
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (isFirstCard) Modifier.focusRequester(firstReviewFocusRequester)
                                            else Modifier
                                        )
                                        .focusProperties {
                                            if (isFirstRow) up = aboveReviews
                                            if (isLastRow) down = FocusRequester.Cancel
                                            if (isFirstCol) left = FocusRequester.Cancel
                                            if (isLastCol) right = FocusRequester.Cancel
                                        }
                                )
                            }
                        }
                        repeat(reviewColumns - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                item(key = "reviews_empty", contentType = "reviews_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CineCard)
                            .border(1.dp, CineBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = if (isDetailLoaded) {
                                "No written TMDB reviews yet for this title."
                            } else {
                                "Loading reviews…"
                            },
                            color = CineTextSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showMoreLikeThisOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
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
                onOpenDetail = { rec ->
                    showMoreLikeThisOverlay = false
                    onOpenDetail(rec)
                }
            )
        }

        activeReview?.let { review ->
            ReviewReaderDialog(
                review = review,
                onDismiss = { activeReview = null }
            )
        }

        AnimatedVisibility(
            visible = showEpisodesMoreOverlay,
            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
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
                onSelectSeason = { seasonNum ->
                    selectedSeason = seasonNum
                    scope.launch {
                        loadingEpisodes = true
                        episodes = runCatching {
                            tmdb.fetchSeasonEpisodes(item.id, seasonNum)
                        }.getOrDefault(emptyList())
                        loadingEpisodes = false
                    }
                },
                onPlayEpisode = { ep, epProgress ->
                    showEpisodesMoreOverlay = false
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
                    showEpisodesMoreOverlay = false
                    manualTrailerVideo = video
                    layoutStore.setTrailerMuted(false)
                    scope.launch {
                        detailListState.animateScrollToItem(0)
                        withFrameNanos { }
                        runCatching { playFocusRequester.requestFocus() }
                    }
                }
            )
        }
    }
}
internal fun formatMoodTag(raw: String): String =
    raw.trim()
        .split(WHITESPACE_REGEX)
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word ->
            word.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
            }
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
