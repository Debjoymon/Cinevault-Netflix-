@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ThumbUp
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalActiveSharedCardKey
import com.cinevault.tv.LocalAnimatedVisibilityScope
import com.cinevault.tv.LocalSharedTransitionScope
import com.cinevault.tv.R
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.MovieDetail
import com.cinevault.tv.model.ShowDetail
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.PosterFallbackBox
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

private val DetailHeroHorizontalScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.96f),
        0.30f to Color.Black.copy(alpha = 0.78f),
        0.50f to Color.Black.copy(alpha = 0.30f),
        0.66f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val DetailHeroVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.52f to Color.Transparent,
        0.82f to CineObsidian.copy(alpha = 0.76f),
        1.0f to CineObsidian
    )
)

private val WHITESPACE_REGEX = Regex("\\s+")

internal enum class DetailSectionTab(val label: String) {
    EPISODES("EPISODES"),
    MORE_LIKE_THIS("MORE LIKE THIS"),
    TRAILERS("TRAILERS & MORE")
}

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
    @Suppress("UNUSED_PARAMETER") onOpenPerson: (Int) -> Unit = {},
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

    var selectedTab by remember(uniqueMediaKey) {
        mutableStateOf(if (isTV) DetailSectionTab.EPISODES else DetailSectionTab.MORE_LIKE_THIS)
    }
    var selectedSeason by remember(uniqueMediaKey) { mutableIntStateOf(1) }
    var episodes by remember(uniqueMediaKey) { mutableStateOf<List<EpisodeItem>>(emptyList()) }
    var loadingEpisodes by remember(uniqueMediaKey) { mutableStateOf(false) }
    var showEpisodesMoreOverlay by remember(uniqueMediaKey) { mutableStateOf(false) }
    var episodesMoreInitialPane by remember(uniqueMediaKey) {
        mutableStateOf(if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS)
    }

    var isCastExpanded by remember(uniqueMediaKey) { mutableStateOf(false) }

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
    val activeSharedCardKey = LocalActiveSharedCardKey.current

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
                trailer = bundle.trailer
                allVideos = bundle.videos
            } else {
                val bundle = tmdb.fetchTVDetail(item.id)
                showDetail = bundle.detail
                cast = bundle.cast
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
    val prefetchSeason = if (isTV) {
        activeProgress?.season
            ?: showDetail?.seasons?.firstOrNull { it.seasonNumber > 0 }?.seasonNumber
            ?: 1
    } else {
        null
    }
    val prefetchEpisode = if (isTV) activeProgress?.episode ?: 1 else null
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
        sourceFilterConfig.preloadSourcesOnDetail,
        hasEnabledStreamAddon,
        addons
    ) {
        if (!isRouteActive || !sourceFilterConfig.preloadSourcesOnDetail || !hasEnabledStreamAddon) {
            return@LaunchedEffect
        }
        if (!isDetailLoaded && prefetchImdbId.isNullOrBlank()) return@LaunchedEffect
        delay(60L)
        val resolvedImdb = prefetchImdbId?.takeIf { it.isNotBlank() }
            ?: runCatching { tmdb.resolveImdbId(item.id, item.resolvedMediaType) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
            ?: return@LaunchedEffect
        resolvedPrefetchImdbId = resolvedImdb
        AddonService.prefetchStreams(
            mediaType = item.resolvedMediaType,
            imdbId = resolvedImdb,
            season = prefetchSeason,
            episode = prefetchEpisode,
            addons = addons,
            mediaKey = uniqueMediaKey
        )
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
    val qualityBadge = remember(activeProgress?.streamTitle) {
        detectQualityBadge(activeProgress?.streamTitle)
    }
    val audioBadge = remember(activeProgress?.streamTitle) {
        detectAudioBadge(activeProgress?.streamTitle)
    }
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

    val playFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val episodesMoreFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val moreLikeFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val addFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val likeFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val muteFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val castMoreFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val tabFocusRequesters = remember(uniqueMediaKey) { DetailSectionTab.entries.associateWith { FocusRequester() } }
    val firstSeasonFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val firstRecFocusRequester = remember(uniqueMediaKey) { FocusRequester() }
    val firstTrailerFocusRequester = remember(uniqueMediaKey) { FocusRequester() }

    var isHeroComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isCastMoreComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isTabsComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isSeasonsComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isRecsComposed by remember(uniqueMediaKey) { mutableStateOf(false) }
    var isTrailersComposed by remember(uniqueMediaKey) { mutableStateOf(false) }

    val hasMuteButton = trailerSource != null && !hasPlayerError
    val showCastMoreButton = cast.size > 3
    val showSeasonsSection = isTV && seasonNumbers.isNotEmpty()
    val showEpisodesOrTrailersButton = (isTV && showSeasonsSection) || (!isTV && youtubeVideos.isNotEmpty())
    val availableTabs = remember(isTV, showSeasonsSection, youtubeVideos, isDetailLoaded) {
        buildList {
            if (isTV && (showSeasonsSection || !isDetailLoaded)) add(DetailSectionTab.EPISODES)
            add(DetailSectionTab.MORE_LIKE_THIS)
            if (youtubeVideos.isNotEmpty() || !isDetailLoaded) add(DetailSectionTab.TRAILERS)
        }
    }
    LaunchedEffect(availableTabs) {
        if (selectedTab !in availableTabs) {
            selectedTab = availableTabs.firstOrNull() ?: DetailSectionTab.MORE_LIKE_THIS
        }
    }

    val activeTabFocusRequester = tabFocusRequesters.getValue(selectedTab)
    val heroOrDefault = if (isHeroComposed) moreLikeFocusRequester else FocusRequester.Default
    val firstContentBelowTabs = when (selectedTab) {
        DetailSectionTab.EPISODES -> if (showSeasonsSection && isSeasonsComposed) firstSeasonFocusRequester else FocusRequester.Default
        DetailSectionTab.MORE_LIKE_THIS -> if (recs.isNotEmpty() && isRecsComposed) firstRecFocusRequester else FocusRequester.Default
        DetailSectionTab.TRAILERS -> if (youtubeVideos.isNotEmpty() && isTrailersComposed) firstTrailerFocusRequester else FocusRequester.Default
    }
    val firstBelowHero = when {
        showCastMoreButton && isCastMoreComposed -> castMoreFocusRequester
        isTabsComposed -> activeTabFocusRequester
        else -> firstContentBelowTabs
    }
    val belowInfo = when {
        isTabsComposed -> activeTabFocusRequester
        else -> firstContentBelowTabs
    }
    val aboveTabs = when {
        showCastMoreButton && isCastMoreComposed -> castMoreFocusRequester
        else -> heroOrDefault
    }
    val aboveTabContent = when {
        isTabsComposed -> activeTabFocusRequester
        showCastMoreButton && isCastMoreComposed -> castMoreFocusRequester
        else -> heroOrDefault
    }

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
    BackHandler(enabled = isRouteActive && isDetailScrolled && !showEpisodesMoreOverlay) {
        scope.launch {
            detailListState.animateScrollToItem(0)
            withFrameNanos { }
            val targetRequester = if (selectedTab == DetailSectionTab.EPISODES && showEpisodesOrTrailersButton) {
                episodesMoreFocusRequester
            } else {
                playFocusRequester
            }
            val focused = runCatching {
                targetRequester.requestFocus()
                true
            }.getOrDefault(false)
            if (!focused) {
                runCatching { playFocusRequester.requestFocus() }
            }
        }
    }
    BackHandler(enabled = isRouteActive && showEpisodesMoreOverlay) {
        showEpisodesMoreOverlay = false
        scope.launch {
            withFrameNanos { }
            runCatching { episodesMoreFocusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        val isCompactPhone = false
        val isTwoColumn = true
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

        // Start trailer ~1s after backdrop is shown (or immediately when selected from Trailers tab)
        LaunchedEffect(detailCardKey, canAutoplayTrailer, isScrolledPastHero, showEpisodesMoreOverlay, trailerSource, manualTrailerVideo) {
            val source = trailerSource
            if (!canAutoplayTrailer || source == null) {
                if (isLaunchingWatch || (!autoplayPreviews && manualTrailerVideo == null) || source == null) {
                    playerHolder.stopAndDetach(detailCardKey)
                } else {
                    playerHolder.pause(detailCardKey)
                }
                return@LaunchedEffect
            }
            if (isScrolledPastHero || showEpisodesMoreOverlay) {
                playerHolder.pause(detailCardKey)
                return@LaunchedEffect
            }
            if (playerHolder.activeCardKey.value == detailCardKey && manualTrailerVideo == null) {
                playerHolder.resume(detailCardKey, muted = isMuted)
            } else {
                if (manualTrailerVideo == null) delay(650L)
                if (!isScrolledPastHero && !showEpisodesMoreOverlay && isLifecycleResumed && isRouteActive && !isLaunchingWatch) {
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

        val recColumns = if (isCompactPhone) 2 else 3
        val recRows = remember(recs, recColumns) { recs.chunked(recColumns) }
        val trailerColumns = if (isCompactPhone) 1 else 2
        val trailerRows = remember(youtubeVideos, trailerColumns) { youtubeVideos.chunked(trailerColumns) }

        LazyColumn(
            state = detailListState,
            contentPadding = PaddingValues(bottom = vPad + 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactPhone) 12.dp else 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Hero (~45% height)
            item(key = "hero", contentType = "hero") {
                DisposableEffect(Unit) {
                    isHeroComposed = true
                    onDispose { isHeroComposed = false }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = heroHeight)
                        .clipToBounds()
                ) {
                    // Backdrop with shared element transition and slow zoom
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .then(sharedPosterModifier)
                    ) {
                        if (backdropRequest != null) {
                            val painter = rememberAsyncImagePainter(model = backdropRequest)
                            if (painter.state is AsyncImagePainter.State.Error) {
                                PosterFallbackBox(title = resolvedTitle)
                            } else {
                                Image(
                                    painter = painter,
                                    contentDescription = resolvedTitle,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = stillZoom.value
                                            scaleY = stillZoom.value
                                        }
                                )
                            }
                        } else {
                            PosterFallbackBox(title = resolvedTitle)
                        }
                    }

                    // Shared trailer preview layer (crossfades in after ~1s once ready)
                    if (shouldAttachVideo && trailerSource != null) {
                        when (trailerSource) {
                            is TrailerSource.DirectStream -> {
                                AndroidView(
                                    factory = { ctx ->
                                        playerHolder.getOrCreateExoPlayerView(ctx).apply {
                                            isFocusable = false
                                            isFocusableInTouchMode = false
                                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                        }
                                    },
                                    onRelease = { view -> (view.parent as? ViewGroup)?.removeView(view) },
                                    modifier = Modifier
                                        .matchParentSize()
                                        .focusProperties { canFocus = false }
                                        .graphicsLayer { alpha = videoAlphaState.value }
                                )
                            }
                            is TrailerSource.YouTube -> {
                                AndroidView(
                                    factory = { ctx ->
                                        playerHolder.getOrCreateYouTubePlayerView(ctx).apply {
                                            isFocusable = false
                                            isFocusableInTouchMode = false
                                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                        }
                                    },
                                    onRelease = { view -> (view.parent as? ViewGroup)?.removeView(view) },
                                    modifier = Modifier
                                        .matchParentSize()
                                        .focusProperties { canFocus = false }
                                        .graphicsLayer { alpha = videoAlphaState.value }
                                )
                            }
                        }
                    }

                    // Rich left-to-right scrim for crisp logo, synopsis, and vertical action menu readability
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(DetailHeroHorizontalScrim)
                    )

                    // Smooth bottom dark gradient blending directly into CineObsidian
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(DetailHeroVerticalScrim)
                    )

                    // Left-column hero layout: SERIES/FILM eyebrow, title logo, 2-line metadata, synopsis, cast, borderless icons, vertical ghost menu
                    val isShortHero = heroHeight <= 560.dp
                    val primaryGenre = resolvedGenres.firstOrNull()?.takeIf { it.isNotBlank() }
                    val ctaText = if (isPartlyWatched && activeProgress != null) {
                        if (isTV && activeProgress.season != null && activeProgress.episode != null) {
                            "Resume S${activeProgress.season}E${activeProgress.episode}"
                        } else {
                            "Resume"
                        }
                    } else if (isTV) {
                        if (selectedSeason > 1) "Play S${selectedSeason}E1" else "Play Episode 1"
                    } else {
                        "Play"
                    }
                    val inWatchlist = currentEntry?.isWatchlist == true
                    val isLiked = currentEntry?.isFavorite == true

                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isShortHero) 8.dp else 11.dp),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth(0.46f)
                            .widthIn(max = 460.dp)
                            .padding(
                                start = hPad,
                                end = 20.dp,
                                top = vPad,
                                bottom = vPad
                            )
                            .onFocusChanged {
                                hasHeroFocus = it.hasFocus
                                if (it.hasFocus) scrollHeroIntoViewIfNeeded()
                            }
                    ) {
                        // Branded SERIES / FILM eyebrow above title logo
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_cinevault_mark),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isTV) "SERIES" else "FILM",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.6.sp,
                                maxLines = 1
                            )
                        }

                        // Title logo with crisp fallback
                        val logoMaxH = if (isShortHero) 88.dp else 108.dp
                        Box(
                            contentAlignment = Alignment.BottomStart,
                            modifier = Modifier
                                .fillMaxWidth(0.90f)
                                .heightIn(max = logoMaxH)
                        ) {
                            if (logoRequest != null) {
                                val logoPainter = rememberAsyncImagePainter(model = logoRequest)
                                val isLogoReady = logoPainter.state is AsyncImagePainter.State.Success
                                val logoAlphaState = animateFloatAsState(
                                    targetValue = if (isLogoReady) 1f else 0f,
                                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                    label = "detailLogoAlpha"
                                )
                                if (!isLogoReady) {
                                    DetailFallbackTitle(title = resolvedTitle, isCompact = isCompactPhone)
                                }
                                if (logoPainter.state !is AsyncImagePainter.State.Error) {
                                    Image(
                                        painter = logoPainter,
                                        contentDescription = resolvedTitle,
                                        contentScale = ContentScale.Fit,
                                        alignment = Alignment.BottomStart,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = logoMaxH)
                                            .graphicsLayer { alpha = logoAlphaState.value }
                                    )
                                }
                            } else {
                                DetailFallbackTitle(title = resolvedTitle, isCompact = isCompactPhone)
                            }
                        }

                        // Metadata Block (Line 1: Year • Genre • Runtime/Episodes • [HD] • ★; Line 2: [16+] Advisories)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                var hasPrevMeta = false
                                if (resolvedYear.isNotEmpty()) {
                                    Text(
                                        text = resolvedYear,
                                        color = Color.White.copy(alpha = 0.90f),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    hasPrevMeta = true
                                }
                                if (primaryGenre != null) {
                                    if (hasPrevMeta) {
                                        Text(
                                            text = "•",
                                            color = Color.White.copy(alpha = 0.48f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                    Text(
                                        text = primaryGenre,
                                        color = Color.White.copy(alpha = 0.90f),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    hasPrevMeta = true
                                }
                                if (resolvedRuntime.isNotEmpty()) {
                                    if (hasPrevMeta) {
                                        Text(
                                            text = "•",
                                            color = Color.White.copy(alpha = 0.48f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                    Text(
                                        text = resolvedRuntime,
                                        color = Color.White.copy(alpha = 0.90f),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }
                                DetailSpecBadge(
                                    text = qualityBadge,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                if (resolvedRating != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFF5C518),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.1f", resolvedRating),
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (resolvedCert != null || contentWarnings.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (resolvedCert != null) {
                                        DetailSpecBadge(
                                            text = resolvedCert.uppercase(Locale.US),
                                            filled = true,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                    if (contentWarnings.isNotEmpty()) {
                                        Text(
                                            text = contentWarnings.joinToString(", "),
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                }
                            }
                        }

                        // Synopsis preview (3 readable lines)
                        if (resolvedOverview != null) {
                            Text(
                                text = resolvedOverview,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 14.5.sp,
                                lineHeight = 20.5.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (!isDetailLoaded && loadError == null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.95f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(CineSurface)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.76f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(CineCard)
                                )
                            }
                        }

                        // One-line cast preview
                        if (cast.isNotEmpty()) {
                            val topCastText = remember(cast) { cast.take(3).joinToString(", ") { it.name } }
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.56f), fontWeight = FontWeight.Medium)) {
                                        append("Cast: ")
                                    }
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.84f))) {
                                        append(topCastText)
                                    }
                                },
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Clean borderless icon action row directly above vertical menu
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            DetailHeroCircleButton(
                                icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                                contentDescription = if (inWatchlist) "Remove from list" else "Add to list",
                                isActive = inWatchlist,
                                ghostResting = true,
                                size = 38.dp,
                                onClick = { store.toggleWatchlist(item) },
                                modifier = Modifier
                                    .focusRequester(addFocusRequester)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = likeFocusRequester
                                        down = playFocusRequester
                                    }
                            )

                            DetailHeroCircleButton(
                                icon = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = if (isLiked) "Remove like" else "Like",
                                isActive = isLiked,
                                ghostResting = true,
                                size = 38.dp,
                                onClick = { store.toggleFavorite(item) },
                                modifier = Modifier
                                    .focusRequester(likeFocusRequester)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        left = addFocusRequester
                                        right = if (hasMuteButton) muteFocusRequester else FocusRequester.Cancel
                                        down = playFocusRequester
                                    }
                            )

                            if (hasMuteButton) {
                                DetailHeroCircleButton(
                                    icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute trailer" else "Mute trailer",
                                    isActive = false,
                                    subtle = true,
                                    ghostResting = true,
                                    size = 38.dp,
                                    onClick = { layoutStore.setTrailerMuted(!isMuted) },
                                    modifier = Modifier
                                        .focusRequester(muteFocusRequester)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            left = likeFocusRequester
                                            right = FocusRequester.Cancel
                                            down = playFocusRequester
                                        }
                                )
                            }
                        }

                        // Vertical ghost action menu (only the focused item shows the solid white pill bar)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            DetailActionButton(
                                text = ctaText,
                                icon = Icons.Default.PlayArrow,
                                onClick = {
                                    if (isTV) {
                                        val s = activeProgress?.season ?: selectedSeason
                                        val e = activeProgress?.episode
                                            ?: episodes.firstOrNull()?.episodeNumber
                                            ?: 1
                                        val epTitle = activeProgress?.episodeTitle
                                            ?: episodes.firstOrNull { it.episodeNumber == e }?.name
                                        launchWatch(
                                            season = s,
                                            episode = e,
                                            episodeTitle = epTitle,
                                            resumeSeconds = if (isPartlyWatched) activeProgress?.positionSeconds else null
                                        )
                                    } else {
                                        launchWatch(
                                            season = null,
                                            episode = null,
                                            episodeTitle = null,
                                            resumeSeconds = if (isPartlyWatched) activeProgress?.positionSeconds else null
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .width(heroActionWidth)
                                    .focusRequester(playFocusRequester)
                                    .focusProperties {
                                        up = addFocusRequester
                                        left = FocusRequester.Cancel
                                        right = if (hasMuteButton) muteFocusRequester else FocusRequester.Cancel
                                        down = if (showEpisodesOrTrailersButton) episodesMoreFocusRequester else moreLikeFocusRequester
                                    }
                            )

                            if (showEpisodesOrTrailersButton) {
                                val targetPane = if (isTV) EpisodesMorePane.EPISODES else EpisodesMorePane.TRAILERS
                                val buttonLabel = if (isTV) "Episodes & More" else "Trailers & More"
                                DetailActionButton(
                                    text = buttonLabel,
                                    icon = Icons.Default.VideoLibrary,
                                    onClick = {
                                        episodesMoreInitialPane = targetPane
                                        showEpisodesMoreOverlay = true
                                    },
                                    modifier = Modifier
                                        .width(heroActionWidth)
                                        .focusRequester(episodesMoreFocusRequester)
                                        .focusProperties {
                                            up = playFocusRequester
                                            left = FocusRequester.Cancel
                                            right = if (hasMuteButton) muteFocusRequester else FocusRequester.Cancel
                                            down = moreLikeFocusRequester
                                        }
                                )
                            }

                            DetailActionButton(
                                text = "More Like This",
                                icon = Icons.Default.GridView,
                                onClick = {
                                    selectedTab = DetailSectionTab.MORE_LIKE_THIS
                                    scope.launch {
                                        detailListState.animateScrollToItem(2)
                                        withFrameNanos { }
                                        runCatching { tabFocusRequesters.getValue(DetailSectionTab.MORE_LIKE_THIS).requestFocus() }
                                    }
                                },
                                modifier = Modifier
                                    .width(heroActionWidth)
                                    .focusRequester(moreLikeFocusRequester)
                                    .focusProperties {
                                        up = if (showEpisodesOrTrailersButton) episodesMoreFocusRequester else playFocusRequester
                                        left = FocusRequester.Cancel
                                        right = if (hasMuteButton) muteFocusRequester else FocusRequester.Cancel
                                        down = firstBelowHero
                                    }
                            )
                        }
                    }
                }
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

                    // Expandable cast line (keeps full cast accessible with D-pad)
                    if (showCastMoreButton) {
                        val visibleActors = remember(cast, isCastExpanded) {
                            cast.take(if (isCastExpanded) 12 else 3)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.Start,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Cast: ",
                                color = CineTextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            visibleActors.forEachIndexed { idx, member ->
                                val needsComma = idx < visibleActors.lastIndex || showCastMoreButton
                                Text(
                                    text = if (needsComma) "${member.name}, " else member.name,
                                    color = CineTextPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                            DisposableEffect(Unit) {
                                isCastMoreComposed = true
                                onDispose { isCastMoreComposed = false }
                            }
                            DetailInlineItalicToggle(
                                text = if (isCastExpanded) "less" else "more",
                                onClick = { isCastExpanded = !isCastExpanded },
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .focusRequester(castMoreFocusRequester)
                                    .focusProperties {
                                        up = heroOrDefault
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                        down = belowInfo
                                    }
                            )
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

            // 3. Netflix-style Section Tabs (Episodes / More Like This / Trailers & More)
            item(key = "detail_section_tabs", contentType = "detail_tabs") {
                DisposableEffect(Unit) {
                    isTabsComposed = true
                    onDispose { isTabsComposed = false }
                }
                DetailSectionTabsBar(
                    tabs = availableTabs,
                    selectedTab = selectedTab,
                    tabFocusRequesters = tabFocusRequesters,
                    onSelectTab = { selectedTab = it },
                    upRequester = aboveTabs,
                    downRequester = firstContentBelowTabs,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 4.dp)
                )
            }

            when (selectedTab) {
                DetailSectionTab.EPISODES -> {
                    if (showSeasonsSection) {
                        item(key = "episodes_header", contentType = "episodes_header") {
                            DisposableEffect(Unit) {
                                isSeasonsComposed = true
                                onDispose { isSeasonsComposed = false }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad, vertical = 4.dp)
                            ) {
                                CineSeasonDropdown(
                                    seasonNumbers = seasonNumbers,
                                    selectedSeason = selectedSeason,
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
                                    triggerFocusRequester = firstSeasonFocusRequester,
                                    isActive = isRouteActive,
                                    accentColor = CineAccentRed,
                                    triggerModifier = Modifier.focusProperties {
                                        up = aboveTabContent
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                    }
                                )
                                if (!loadingEpisodes && episodes.isNotEmpty()) {
                                    Text(
                                        text = "${episodes.size} Episode${if (episodes.size == 1) "" else "s"}",
                                        color = CineTextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (loadingEpisodes) {
                            item(key = "episodes_skeleton", contentType = "episodes_skeleton") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = hPad, vertical = 4.dp)
                                ) {
                                    repeat(3) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(if (isCompactPhone) 132.dp else 176.dp)
                                                    .aspectRatio(16f / 9f)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(CineCard)
                                            )
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.55f)
                                                        .height(14.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(CineSurface)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.90f)
                                                        .height(12.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(CineCard)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (episodes.isNotEmpty()) {
                            itemsIndexed(
                                items = episodes,
                                key = { _, ep -> "ep_${item.id}_${ep.seasonNumber}_${ep.episodeNumber}" },
                                contentType = { _, _ -> "episode_row" }
                            ) { epIndex, ep ->
                                val epProgress = if (
                                    activeProgress?.season == ep.seasonNumber &&
                                    activeProgress.episode == ep.episodeNumber
                                ) {
                                    activeProgress.progressFraction
                                } else {
                                    0.0
                                }
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = hPad)) {
                                    EpisodeRowNetflix(
                                        ep = ep,
                                        progressFraction = epProgress,
                                        isCompact = isCompactPhone,
                                        onClick = {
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
                                        modifier = Modifier.focusProperties {
                                            if (epIndex == 0 && isSeasonsComposed) {
                                                up = firstSeasonFocusRequester
                                            }
                                            left = FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                        }
                                    )
                                    if (epIndex < episodes.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(0.5.dp)
                                                .background(Color.White.copy(alpha = 0.08f))
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "episodes_empty", contentType = "episodes_empty") {
                                Text(
                                    text = "No episode details available for Season $selectedSeason.",
                                    color = CineTextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = hPad, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }

                DetailSectionTab.MORE_LIKE_THIS -> {
                    if (recRows.isNotEmpty()) {
                        itemsIndexed(
                            items = recRows,
                            key = { _, row ->
                                "rec_row_${item.id}_${row.joinToString("_") { "${it.resolvedMediaType.rawValue}_${it.id}" }}"
                            },
                            contentType = { _, _ -> "more_like_this_row" }
                        ) { rowIndex, row ->
                            val rowVisibleState = remember(uniqueMediaKey, rowIndex) {
                                MutableTransitionState(false).apply { targetState = true }
                            }
                            AnimatedVisibility(
                                visibleState = rowVisibleState,
                                enter = fadeIn(tween(durationMillis = 320, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(180))
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 10.dp else 14.dp),
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = hPad)
                                ) {
                                    row.forEachIndexed { colIndex, rec ->
                                        val stableKey = "rec_${item.id}_${rec.resolvedMediaType.rawValue}_${rec.id}"
                                        val recCardKey = "detail_$stableKey"
                                        val isFirstCard = rowIndex == 0 && colIndex == 0
                                        val isFirstRow = rowIndex == 0
                                        val isFirstCol = colIndex == 0
                                        val isLastInRow = colIndex == row.lastIndex

                                        key(stableKey) {
                                            if (isFirstCard) {
                                                DisposableEffect(Unit) {
                                                    isRecsComposed = true
                                                    onDispose { isRecsComposed = false }
                                                }
                                            }
                                            MoreLikeThisCardTV(
                                                item = rec,
                                                cardKey = recCardKey,
                                                onClick = {
                                                    activeSharedCardKey?.value = recCardKey
                                                    onOpenDetail(rec)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .then(
                                                        if (isFirstCard) Modifier.focusRequester(firstRecFocusRequester)
                                                        else Modifier
                                                    )
                                                    .focusProperties {
                                                        if (isFirstRow) {
                                                            up = aboveTabContent
                                                        }
                                                        if (isFirstCol) left = FocusRequester.Cancel
                                                        if (isLastInRow) right = FocusRequester.Cancel
                                                    }
                                            )
                                        }
                                    }
                                    repeat(recColumns - row.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else if (!isRecsLoaded && loadError == null && item.resolvedMediaType != MediaType.PERSON && tmdb.hasKey) {
                        item(key = "more_like_this_skeleton", contentType = "more_like_this_skeleton") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 10.dp else 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad, vertical = 4.dp)
                            ) {
                                repeat(recColumns) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(CineCard)
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "more_like_this_empty", contentType = "more_like_this_empty") {
                            Text(
                                text = "No similar titles found.",
                                color = CineTextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = hPad, vertical = 12.dp)
                            )
                        }
                    }
                }

                DetailSectionTab.TRAILERS -> {
                    if (trailerRows.isNotEmpty()) {
                        itemsIndexed(
                            items = trailerRows,
                            key = { _, row -> "trailer_row_${item.id}_${row.joinToString("_") { it.id }}" },
                            contentType = { _, _ -> "trailer_row" }
                        ) { rowIndex, row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(if (isCompactPhone) 10.dp else 16.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = hPad)
                            ) {
                                row.forEachIndexed { colIndex, video ->
                                    val isFirstCard = rowIndex == 0 && colIndex == 0
                                    val isFirstRow = rowIndex == 0
                                    val isFirstCol = colIndex == 0
                                    val isLastInRow = colIndex == row.lastIndex

                                    key("trailer_${video.id}") {
                                        if (isFirstCard) {
                                            DisposableEffect(Unit) {
                                                isTrailersComposed = true
                                                onDispose { isTrailersComposed = false }
                                            }
                                        }
                                        TrailerCardNetflix(
                                            video = video,
                                            isPlaying = activeTrailerVideo?.key == video.key && isVideoShowing,
                                            onClick = {
                                                manualTrailerVideo = video
                                                layoutStore.setTrailerMuted(false)
                                                scope.launch { detailListState.animateScrollToItem(0) }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(
                                                    if (isFirstCard) Modifier.focusRequester(firstTrailerFocusRequester)
                                                    else Modifier
                                                )
                                                .focusProperties {
                                                    if (isFirstRow) up = aboveTabContent
                                                    if (isFirstCol) left = FocusRequester.Cancel
                                                    if (isLastInRow) right = FocusRequester.Cancel
                                                }
                                        )
                                    }
                                }
                                repeat(trailerColumns - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        item(key = "trailers_empty", contentType = "trailers_empty") {
                            Text(
                                text = if (isDetailLoaded) "No trailers available for this title." else "Loading trailers…",
                                color = CineTextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = hPad, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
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
