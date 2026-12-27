package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.OfflineDownloadState
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.StreamItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.player.FilteredSourcesResult
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.player.ExoPlayerScreen
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class WatchSourceIndex(
    val filterResult: FilteredSourcesResult = FilteredSourcesResult(emptyList(), 0),
    val availableResolutions: List<String> = emptyList(),
    val availableLanguages: List<String> = emptyList(),
    val availableSources: List<String> = emptyList()
)

private fun buildWatchSourceIndex(filterResult: FilteredSourcesResult): WatchSourceIndex {
    val matched = filterResult.matched
    if (matched.isEmpty()) return WatchSourceIndex(filterResult = filterResult)
    val presentRes = HashSet<String>(8)
    val presentLangs = HashSet<String>(16)
    val presentSources = LinkedHashSet<String>(8)
    for (i in 0 until matched.size) {
        val s = matched[i]
        s.resolution?.let { presentRes.add(it) }
        val tags = s.audioTags
        for (j in 0 until tags.size) {
            presentLangs.add(tags[j])
        }
        presentSources.add(SourceFilterEngine.extractSourceName(s))
    }
    val resList = listOf("4K", "1080p", "720p", "480p").filter { it in presentRes }
    val langList = presentLangs.sorted()
    return WatchSourceIndex(
        filterResult = filterResult,
        availableResolutions = resList,
        availableLanguages = langList,
        availableSources = presentSources.toList()
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun WatchScreen(
    target: WatchTarget,
    onBack: () -> Unit,
    isRouteActive: Boolean = true
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val downloadManager = app.downloadManager
    val sourceFilterStore = app.sourceFilterStore
    val scope = rememberCoroutineScope()

    val addons by store.addons.collectAsState()
    val downloads by downloadManager.downloads.collectAsState()
    val sourceFilterConfig by sourceFilterStore.config.collectAsState()

    var imdbId by remember(target.id) { mutableStateOf(target.imdbId) }
    var selectedSeason by remember(target.id) {
        mutableIntStateOf(
            target.season ?: target.seasons.firstOrNull { it.seasonNumber > 0 }?.seasonNumber ?: 1
        )
    }
    var selectedEpisode by remember(target.id) { mutableIntStateOf(target.episode ?: 1) }
    var loadedSeasons by remember(target.id) { mutableStateOf(target.seasons) }
    var episodes by remember(target.id) { mutableStateOf<List<EpisodeItem>>(emptyList()) }

    val initialHasStreamAddon = remember(target.id) {
        addons.any { it.enabled && it.supportsStreams }
    }
    val initialCachedResult = remember(target.id) {
        val resolvedImdb = target.imdbId?.takeIf { it.isNotBlank() }
        if (target.initialStreamURL.isNullOrBlank() &&
            sourceFilterConfig.autoPlayFirstSource &&
            initialHasStreamAddon &&
            resolvedImdb != null
        ) {
            AddonService.getCachedStreams(
                mediaType = target.mediaType,
                imdbId = resolvedImdb,
                season = if (target.mediaType == MediaType.TV) selectedSeason else null,
                episode = if (target.mediaType == MediaType.TV) selectedEpisode else null,
                addons = addons
            )
        } else {
            null
        }
    }
    val initialFilterConfig = remember(target.id) { sourceFilterConfig }
    val initialCachedFilterResult = remember(target.id) {
        val direct = initialCachedResult?.streams.orEmpty().filter { it.isDirectInAppPlayable }
        if (direct.isEmpty()) {
            null
        } else {
            SourceFilterEngine.filterAndSort(direct, initialFilterConfig)
        }
    }
    val initialCachedPlayable = initialCachedFilterResult?.matched?.firstOrNull()
    val initialResumeStream = remember(target.id) {
        target.initialStreamURL?.takeIf { it.isNotBlank() }?.let { url ->
            StreamItem(
                title = target.title,
                providerName = target.initialStreamTitle ?: "Continue Watching",
                url = url,
                quality = "Resume",
                isHLS = url.lowercase().contains(".m3u8")
            )
        }
    }
    val initialAutoStream = remember(target.id) {
        initialResumeStream ?: initialCachedPlayable?.url?.let { url ->
            StreamItem(
                title = target.title,
                providerName = initialCachedPlayable.addonName,
                url = url,
                quality = initialCachedPlayable.resolution ?: "Auto",
                isHLS = initialCachedPlayable.isHLS,
                requestHeaders = initialCachedPlayable.requestHeaders
            )
        }
    }
    val initialResumeSeconds = remember(target.id) {
        when {
            initialResumeStream != null -> target.resumeTimeSeconds
            initialCachedPlayable != null -> store.savedProgress(
                tmdbId = target.tmdbId,
                mediaType = target.mediaType,
                season = if (target.mediaType == MediaType.TV) selectedSeason else null,
                episode = if (target.mediaType == MediaType.TV) selectedEpisode else null
            )?.positionSeconds
            else -> null
        }
    }

    var streams by remember(target.id) { mutableStateOf(initialCachedResult?.streams.orEmpty()) }
    var subtitles by remember(target.id) { mutableStateOf(initialCachedResult?.subtitles.orEmpty()) }
    var addonErrors by remember(target.id) { mutableStateOf(initialCachedResult?.errors.orEmpty()) }
    var isLoadingStreams by remember(target.id) { mutableStateOf(false) }
    var isRefreshingSubtitles by remember(target.id) { mutableStateOf(false) }

    var selectedResolution by remember { mutableStateOf("All") }
    var selectedLanguage by remember { mutableStateOf("All") }
    var selectedSource by remember { mutableStateOf("All") }
    var bypassSourceFilters by remember(target.id) { mutableStateOf(false) }

    var activeStream by remember(target.id) { mutableStateOf(initialAutoStream) }
    var activeStreamSeason by remember(target.id) { mutableIntStateOf(selectedSeason) }
    var activeStreamEpisode by remember(target.id) { mutableIntStateOf(selectedEpisode) }
    var activeStreamEpisodeTitle by remember(target.id) { mutableStateOf(target.episodeTitle) }
    var resumeSecondsForPlayer by remember(target.id) { mutableStateOf(initialResumeSeconds) }
    var showPlayer by remember(target.id) { mutableStateOf(initialAutoStream != null) }
    var playbackError by remember(target.id) { mutableStateOf<String?>(null) }
    var didAutoLaunchInitial by remember(target.id) { mutableStateOf(initialAutoStream != null) }
    var isAutoSelectingFirstSource by remember(target.id) {
        mutableStateOf(
            initialAutoStream == null &&
                sourceFilterConfig.autoPlayFirstSource &&
                target.initialStreamURL.isNullOrBlank() &&
                initialHasStreamAddon
        )
    }
    var autoLaunchedSession by remember(target.id) { mutableStateOf(initialAutoStream != null) }
    var didCompleteInitialReveal by remember(target.id) { mutableStateOf(false) }
    var drawerSeason by remember(target.id) { mutableIntStateOf(selectedSeason) }
    var drawerEpisodes by remember(target.id) { mutableStateOf<List<EpisodeItem>>(emptyList()) }
    var isLoadingDrawerEpisodes by remember(target.id) { mutableStateOf(false) }
    var switchingEpisodeLabel by remember(target.id) { mutableStateOf<String?>(null) }
    var drawerLoadJob by remember(target.id) { mutableStateOf<Job?>(null) }
    val sourceListState = rememberLazyListState()
    var lastFocusedStreamId by rememberSaveable(target.id) { mutableStateOf<String?>(null) }
    val targetStreamFocus = remember(target.id) { FocusRequester() }
    val emptyActionFocus = remember(target.id) { FocusRequester() }
    val backButtonFocus = remember(target.id) { FocusRequester() }
    val streamFocusGuard = remember(target.id) { PendingFocusRestoreGuard(lastFocusedStreamId) }
    var wasPlayerMounted by remember(target.id) { mutableStateOf(false) }
    var hasFocusedStreamList by remember(target.id) { mutableStateOf(false) }

    val initialSourceIndex = remember(target.id) {
        initialCachedFilterResult?.let { buildWatchSourceIndex(it) } ?: WatchSourceIndex()
    }
    val sourceIndex by produceState(
        initialValue = initialSourceIndex,
        key1 = streams,
        key2 = sourceFilterConfig,
        key3 = bypassSourceFilters
    ) {
        if (streams === initialCachedResult?.streams &&
            !bypassSourceFilters &&
            initialCachedFilterResult != null &&
            sourceFilterConfig == initialFilterConfig
        ) {
            value = initialSourceIndex
            return@produceState
        }
        if (streams.isEmpty()) {
            value = WatchSourceIndex()
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            val direct = streams.filter { it.isDirectInAppPlayable }
            val result = if (bypassSourceFilters) {
                SourceFilterEngine.filterAndSort(
                    direct,
                    sourceFilterConfig.copy(
                        excludedTags = emptySet(),
                        excludedSources = emptySet()
                    )
                )
            } else {
                SourceFilterEngine.filterAndSort(direct, sourceFilterConfig)
            }
            buildWatchSourceIndex(result)
        }
    }
    val playableStreams = sourceIndex.filterResult.matched
    val excludedSourceCount = sourceIndex.filterResult.excludedCount
    val directPlayableCount = playableStreams.size + excludedSourceCount
    val availableResolutions = sourceIndex.availableResolutions
    val availableLanguages = sourceIndex.availableLanguages
    val availableSources = sourceIndex.availableSources
    LaunchedEffect(availableSources) {
        if (selectedSource != "All" && selectedSource !in availableSources) {
            selectedSource = "All"
        }
    }
    val filteredStreams = remember(playableStreams, selectedResolution, selectedLanguage, selectedSource) {
        if (selectedResolution == "All" && selectedLanguage == "All" && selectedSource == "All") {
            playableStreams
        } else {
            playableStreams.filter { s ->
                (selectedResolution == "All" || s.resolution == selectedResolution) &&
                    (selectedLanguage == "All" || selectedLanguage in s.audioTags) &&
                    (selectedSource == "All" || SourceFilterEngine.extractSourceName(s) == selectedSource)
            }
        }
    }
    val resOptions = remember(availableResolutions) { listOf("All") + availableResolutions }
    val langOptions = remember(availableLanguages) { listOf("All") + availableLanguages }
    val sourceOptions = remember(availableSources) { listOf("All") + availableSources }
    val downloadsById = remember(downloads) { downloads.associateBy { it.id } }

    val currentEpisodeName = episodes.firstOrNull { it.episodeNumber == selectedEpisode }?.name
        ?: if (selectedEpisode == target.episode) target.episodeTitle else null

    val playerSubtitleLabel = if (target.mediaType == MediaType.TV) {
        val epPart = "S%02dE%02d".format(selectedSeason, selectedEpisode)
        if (!currentEpisodeName.isNullOrBlank()) "$epPart · $currentEpisodeName" else epPart
    } else {
        target.year.takeIf { it.isNotEmpty() }
    }

    val nextEpisodeItem: EpisodeItem? = remember(target, episodes, selectedEpisode) {
        if (target.mediaType != MediaType.TV || episodes.isEmpty()) null
        else {
            val idx = episodes.indexOfFirst { it.episodeNumber == selectedEpisode }
            if (idx >= 0 && idx + 1 < episodes.size) episodes[idx + 1] else null
        }
    }

    val nextEpisodeCandidate: Triple<Int, Int, String>? = remember(target, loadedSeasons, episodes, nextEpisodeItem, selectedSeason, selectedEpisode) {
        if (target.mediaType != MediaType.TV) null
        else if (nextEpisodeItem != null) {
            Triple(selectedSeason, nextEpisodeItem.episodeNumber, "S%02dE%02d · %s".format(java.util.Locale.US, selectedSeason, nextEpisodeItem.episodeNumber, nextEpisodeItem.name))
        } else if (episodes.isNotEmpty()) {
            val nextSeason = loadedSeasons.map { it.seasonNumber }.filter { it > selectedSeason }.sorted().firstOrNull()
            nextSeason?.let { Triple(it, 1, "S%02dE01".format(java.util.Locale.US, it)) }
        } else {
            Triple(selectedSeason, selectedEpisode + 1, "S%02dE%02d".format(java.util.Locale.US, selectedSeason, selectedEpisode + 1))
        }
    }

    suspend fun fetchAddonStreams(
        resolvedImdb: String?,
        seasonOverride: Int? = if (target.mediaType == MediaType.TV) selectedSeason else null,
        episodeOverride: Int? = if (target.mediaType == MediaType.TV) selectedEpisode else null,
        forceRefresh: Boolean = false
    ): List<ParsedStream> {
        if (addons.none { it.enabled }) return emptyList()
        isLoadingStreams = true
        return try {
            var idToUse = resolvedImdb?.takeIf { it.isNotBlank() }
            if (idToUse == null && target.tmdbId > 0) {
                idToUse = tmdb.resolveImdbId(target.tmdbId, target.mediaType)
                if (!idToUse.isNullOrBlank()) {
                    imdbId = idToUse
                }
            }
            if (idToUse.isNullOrBlank()) {
                addonErrors = listOf("Unable to resolve IMDb ID for this title")
                return emptyList()
            }
            val res = AddonService.fetchStreamsCached(
                mediaType = target.mediaType,
                imdbId = idToUse,
                season = seasonOverride,
                episode = episodeOverride,
                addons = addons,
                forceRefresh = forceRefresh,
                mediaKey = "${target.mediaType.rawValue}:${target.tmdbId}"
            )
            streams = res.streams
            subtitles = res.subtitles
            addonErrors = res.errors
            withContext(Dispatchers.Default) {
                val direct = res.streams.filter { it.isDirectInAppPlayable }
                SourceFilterEngine.filterAndSort(direct, sourceFilterConfig).matched
            }
        } finally {
            isLoadingStreams = false
        }
    }

    LaunchedEffect(target.id) {
        if (target.mediaType == MediaType.TV && target.tmdbId > 0) {
            if (loadedSeasons.isEmpty()) {
                runCatching { tmdb.fetchTVDetail(target.tmdbId) }.getOrNull()?.let { bundle ->
                    loadedSeasons = bundle.detail.seasons.orEmpty()
                }
            }
            episodes = runCatching { tmdb.fetchSeasonEpisodes(target.tmdbId, selectedSeason) }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(target.id) {
        if (!didAutoLaunchInitial && !target.initialStreamURL.isNullOrBlank()) {
            didAutoLaunchInitial = true
            autoLaunchedSession = true
            isAutoSelectingFirstSource = false
            resumeSecondsForPlayer = target.resumeTimeSeconds
            activeStreamSeason = selectedSeason
            activeStreamEpisode = selectedEpisode
            activeStreamEpisodeTitle = currentEpisodeName
            activeStream = StreamItem(
                title = target.title,
                providerName = target.initialStreamTitle ?: "Continue Watching",
                url = target.initialStreamURL,
                quality = "Resume",
                isHLS = target.initialStreamURL.lowercase().contains(".m3u8")
            )
            showPlayer = true
        }

        var currentImdb = imdbId
        if (currentImdb.isNullOrBlank() && target.tmdbId > 0) {
            currentImdb = tmdb.resolveImdbId(target.tmdbId, target.mediaType)
            imdbId = currentImdb
        }

        val sortedMatches = if (didAutoLaunchInitial && streams.isNotEmpty()) {
            val direct = streams.filter { it.isDirectInAppPlayable }
            SourceFilterEngine.filterAndSort(direct, sourceFilterConfig).matched
        } else {
            fetchAddonStreams(currentImdb)
        }

        if (!didAutoLaunchInitial && sourceFilterConfig.autoPlayFirstSource && target.initialStreamURL.isNullOrBlank()) {
            didAutoLaunchInitial = true
            val firstBest = sortedMatches.firstOrNull()
            if (firstBest?.url != null) {
                val saved = store.savedProgress(
                    tmdbId = target.tmdbId,
                    mediaType = target.mediaType,
                    season = if (target.mediaType == MediaType.TV) selectedSeason else null,
                    episode = if (target.mediaType == MediaType.TV) selectedEpisode else null
                )
                autoLaunchedSession = true
                resumeSecondsForPlayer = saved?.positionSeconds
                activeStreamSeason = selectedSeason
                activeStreamEpisode = selectedEpisode
                activeStreamEpisodeTitle = currentEpisodeName
                activeStream = StreamItem(
                    title = target.title,
                    providerName = firstBest.addonName,
                    url = firstBest.url,
                    quality = firstBest.resolution ?: "Auto",
                    isHLS = firstBest.isHLS,
                    requestHeaders = firstBest.requestHeaders
                )
                isAutoSelectingFirstSource = false
                showPlayer = true
            } else {
                isAutoSelectingFirstSource = false
                didCompleteInitialReveal = true
                if (streams.any { it.isDirectInAppPlayable }) {
                    playbackError = "All available sources were excluded by your Source Filtering settings. Tap \"Show All\" below to view them."
                }
            }
        } else {
            isAutoSelectingFirstSource = false
            if (!showPlayer) {
                didCompleteInitialReveal = true
            }
        }
    }

    val isPlayerMounted = showPlayer && activeStream != null
    val showNetflixLaunchCurtain = !didCompleteInitialReveal &&
        playbackError == null &&
        (isAutoSelectingFirstSource || (autoLaunchedSession && isPlayerMounted))
    val bgPrimary = CineObsidian

    val targetStreamIndex = remember(filteredStreams, lastFocusedStreamId) {
        if (filteredStreams.isEmpty()) -1
        else lastFocusedStreamId?.let { id -> filteredStreams.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(
        isPlayerMounted,
        showNetflixLaunchCurtain,
        isRouteActive,
        isLoadingStreams,
        filteredStreams.size,
        playableStreams.size
    ) {
        if (isPlayerMounted || showNetflixLaunchCurtain) {
            if (isPlayerMounted) {
                wasPlayerMounted = true
            }
            return@LaunchedEffect
        }
        if (isLoadingStreams) {
            hasFocusedStreamList = false
            return@LaunchedEffect
        }
        if (!isRouteActive) return@LaunchedEffect

        if (filteredStreams.isNotEmpty()) {
            if (!hasFocusedStreamList || wasPlayerMounted) {
                val returningFromPlayer = wasPlayerMounted
                wasPlayerMounted = false
                hasFocusedStreamList = true
                val safeIdx = targetStreamIndex.coerceIn(0, filteredStreams.lastIndex)
                val targetStream = filteredStreams[safeIdx]
                var headerCount = 0
                if (playbackError != null) headerCount++
                if (target.mediaType == MediaType.TV) headerCount++
                if (excludedSourceCount > 0 || bypassSourceFilters) headerCount++
                if (availableResolutions.isNotEmpty()) headerCount++
                if (availableLanguages.isNotEmpty()) headerCount++
                if (availableSources.isNotEmpty()) headerCount++
                streamFocusGuard.arm(targetStream.id)
                if (returningFromPlayer || safeIdx > 0) {
                    sourceListState.scrollIfNeededForFocus(headerCount + safeIdx)
                }
                requestFocusWithRetry(
                    focusRequester = targetStreamFocus,
                    maxAttempts = 14,
                    isStillValid = { isRouteActive && !isPlayerMounted && !showNetflixLaunchCurtain }
                )
                streamFocusGuard.markRestored()
            }
        } else if (playableStreams.isEmpty()) {
            val ok = requestFocusWithRetry(
                focusRequester = emptyActionFocus,
                maxAttempts = 8,
                isStillValid = { isRouteActive && !isPlayerMounted && !showNetflixLaunchCurtain && playableStreams.isEmpty() }
            )
            if (!ok) {
                runCatching { backButtonFocus.requestFocus() }
            }
        }
    }

    BackHandler(enabled = isRouteActive && showNetflixLaunchCurtain) {
        didAutoLaunchInitial = true
        onBack()
    }

    if (isPlayerMounted || showNetflixLaunchCurtain) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CineObsidian)
        ) {
            if (isPlayerMounted) {
                val stream = activeStream!!
                val seasonNumsForPlayer = remember(loadedSeasons, selectedSeason) {
                    loadedSeasons.map { it.seasonNumber }.filter { it > 0 }.distinct().sorted()
                        .ifEmpty { (1..maxOf(1, selectedSeason)).toList() }
                }
                val activePlayerSubtitle = if (target.mediaType == MediaType.TV) {
                    val epPart = "S%02dE%02d".format(activeStreamSeason, activeStreamEpisode)
                    if (!activeStreamEpisodeTitle.isNullOrBlank()) "$epPart · $activeStreamEpisodeTitle" else epPart
                } else {
                    target.year.takeIf { it.isNotEmpty() }
                }
                val activeEpisodeSynopsis = if (target.mediaType == MediaType.TV) {
                    episodes.firstOrNull {
                        it.seasonNumber == activeStreamSeason && it.episodeNumber == activeStreamEpisode
                    }?.overview?.takeIf { it.isNotBlank() } ?: target.overview?.takeIf { it.isNotBlank() }
                } else {
                    target.overview?.takeIf { it.isNotBlank() }
                }
                ExoPlayerScreen(
                    streamUrl = stream.url,
                    isRouteActive = isRouteActive,
                    title = target.title,
                    subtitle = activePlayerSubtitle,
                    resumeTimeSeconds = resumeSecondsForPlayer,
                    nextEpisodeLabel = nextEpisodeCandidate?.third,
                    nextEpisodeStillUrl = nextEpisodeItem?.stillURL,
                    nextEpisodeOverview = nextEpisodeItem?.overview?.takeIf { it.isNotBlank() },
                    externalSubtitles = subtitles,
                    backdropUrl = target.backdropURL
                        ?: target.posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" },
                    logoUrl = target.logoURL,
                    synopsis = activeEpisodeSynopsis,
                    requestHeaders = stream.requestHeaders,
                    isSeries = target.mediaType == MediaType.TV,
                    seasonNumbers = seasonNumsForPlayer,
                    currentSeason = activeStreamSeason,
                    currentEpisode = activeStreamEpisode,
                    drawerSeason = drawerSeason,
                    drawerEpisodes = if (drawerSeason == selectedSeason && drawerEpisodes.isEmpty()) episodes else drawerEpisodes,
                    isLoadingDrawerEpisodes = isLoadingDrawerEpisodes,
                    switchingEpisodeLabel = switchingEpisodeLabel,
                    onSelectDrawerSeason = { s ->
                        drawerSeason = s
                        drawerLoadJob?.cancel()
                        if (s == selectedSeason && episodes.isNotEmpty()) {
                            drawerEpisodes = episodes
                            isLoadingDrawerEpisodes = false
                        } else {
                            isLoadingDrawerEpisodes = true
                            drawerLoadJob = scope.launch {
                                val fetched = try {
                                    tmdb.fetchSeasonEpisodes(target.tmdbId, s)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    emptyList()
                                }
                                if (drawerSeason == s) {
                                    drawerEpisodes = fetched
                                    isLoadingDrawerEpisodes = false
                                }
                            }
                        }
                    },
                    onSelectEpisode = { ep ->
                        val epLabel = "S%02dE%02d".format(java.util.Locale.US, ep.seasonNumber, ep.episodeNumber)
                        switchingEpisodeLabel = "Loading $epLabel..."
                        scope.launch {
                            val seasonChanged = ep.seasonNumber != activeStreamSeason
                            val cachedDrawerEps = if (drawerSeason == ep.seasonNumber && drawerEpisodes.isNotEmpty()) {
                                drawerEpisodes
                            } else {
                                null
                            }
                            val fetchedSeasonEps = if (seasonChanged) {
                                cachedDrawerEps ?: runCatching {
                                    tmdb.fetchSeasonEpisodes(target.tmdbId, ep.seasonNumber)
                                }.getOrDefault(emptyList())
                            } else {
                                episodes
                            }
                            val freshPlayable = fetchAddonStreams(
                                resolvedImdb = imdbId,
                                seasonOverride = ep.seasonNumber,
                                episodeOverride = ep.episodeNumber
                            )
                            val nextParsed = freshPlayable.firstOrNull()
                            switchingEpisodeLabel = null
                            selectedSeason = ep.seasonNumber
                            selectedEpisode = ep.episodeNumber
                            selectedResolution = "All"
                            selectedLanguage = "All"
                            if (seasonChanged) {
                                episodes = fetchedSeasonEps
                            }
                            if (nextParsed?.url != null) {
                                val saved = store.savedProgress(
                                    tmdbId = target.tmdbId,
                                    mediaType = target.mediaType,
                                    season = ep.seasonNumber,
                                    episode = ep.episodeNumber
                                )
                                resumeSecondsForPlayer = saved?.positionSeconds
                                activeStreamSeason = ep.seasonNumber
                                activeStreamEpisode = ep.episodeNumber
                                activeStreamEpisodeTitle = ep.name
                                activeStream = StreamItem(
                                    title = target.title,
                                    providerName = nextParsed.addonName,
                                    url = nextParsed.url,
                                    quality = nextParsed.resolution ?: "Auto",
                                    isHLS = nextParsed.isHLS,
                                    requestHeaders = nextParsed.requestHeaders
                                )
                                showPlayer = true
                            } else {
                                playbackError = "No direct stream returned for $epLabel · ${ep.name}. Select a stream below."
                                didCompleteInitialReveal = true
                                showPlayer = false
                            }
                        }
                    },
                    onSaveProgress = { pos, dur ->
                        val snapshot = target.copy(
                            imdbId = imdbId ?: target.imdbId,
                            season = if (target.mediaType == MediaType.TV) activeStreamSeason else null,
                            episode = if (target.mediaType == MediaType.TV) activeStreamEpisode else null,
                            episodeTitle = activeStreamEpisodeTitle
                        )
                        store.savePlaybackProgress(
                            target = snapshot,
                            streamURL = stream.url,
                            streamTitle = stream.providerName,
                            positionSeconds = pos,
                            durationSeconds = dur
                        )
                    },
                    onPlayNextEpisode = nextEpisodeCandidate?.let { next ->
                        {
                            switchingEpisodeLabel = "Loading S%02dE%02d...".format(java.util.Locale.US, next.first, next.second)
                            scope.launch {
                                val seasonChanged = next.first != activeStreamSeason
                                val fetchedSeasonEps = if (seasonChanged && target.tmdbId > 0) {
                                    runCatching { tmdb.fetchSeasonEpisodes(target.tmdbId, next.first) }.getOrDefault(emptyList())
                                } else {
                                    episodes
                                }
                                val freshPlayable = fetchAddonStreams(
                                    resolvedImdb = imdbId,
                                    seasonOverride = next.first,
                                    episodeOverride = next.second
                                )
                                val nextParsed = freshPlayable.firstOrNull()
                                switchingEpisodeLabel = null
                                selectedSeason = next.first
                                selectedEpisode = next.second
                                selectedResolution = "All"
                                selectedLanguage = "All"
                                if (seasonChanged) {
                                    episodes = fetchedSeasonEps
                                }
                                resumeSecondsForPlayer = null
                                if (nextParsed?.url != null) {
                                    val nextTitle = fetchedSeasonEps.firstOrNull { it.episodeNumber == next.second }?.name
                                    activeStreamSeason = next.first
                                    activeStreamEpisode = next.second
                                    activeStreamEpisodeTitle = nextTitle
                                    activeStream = StreamItem(
                                        title = target.title,
                                        providerName = nextParsed.addonName,
                                        url = nextParsed.url,
                                        quality = nextParsed.resolution ?: "Auto",
                                        isHLS = nextParsed.isHLS,
                                        requestHeaders = nextParsed.requestHeaders
                                    )
                                    showPlayer = true
                                } else {
                                    playbackError = "No direct stream returned for ${next.third}. Select a stream below."
                                    didCompleteInitialReveal = true
                                    showPlayer = false
                                }
                            }
                        }
                    },
                    onCloseWithError = { err ->
                        if (!err.isNullOrBlank()) {
                            didCompleteInitialReveal = true
                            playbackError = err
                            autoLaunchedSession = false
                            switchingEpisodeLabel = null
                            showPlayer = false
                        } else if (autoLaunchedSession) {
                            switchingEpisodeLabel = null
                            onBack()
                        } else {
                            didCompleteInitialReveal = true
                            switchingEpisodeLabel = null
                            showPlayer = false
                        }
                    },
                    availableSources = playableStreams,
                    isLoadingSources = isLoadingStreams,
                    onSelectSource = { selected, currentPosSec ->
                        val newUrl = selected.url ?: return@ExoPlayerScreen
                        if (newUrl != stream.url) {
                            playbackError = null
                            resumeSecondsForPlayer = currentPosSec.takeIf { it > 0.0 } ?: resumeSecondsForPlayer
                            activeStream = StreamItem(
                                title = target.title,
                                providerName = selected.addonName,
                                url = newUrl,
                                quality = selected.resolution ?: "Auto",
                                isHLS = selected.isHLS,
                                requestHeaders = selected.requestHeaders
                            )
                            showPlayer = true
                        }
                    },
                    isLoadingExternalSubtitlesList = isLoadingStreams || isRefreshingSubtitles,
                    onRefreshExternalSubtitles = {
                        if (isRefreshingSubtitles) return@ExoPlayerScreen
                        isRefreshingSubtitles = true
                        scope.launch {
                            try {
                                var idToUse = imdbId?.takeIf { it.isNotBlank() }
                                if (idToUse == null && target.tmdbId > 0) {
                                    idToUse = tmdb.resolveImdbId(target.tmdbId, target.mediaType)
                                    if (!idToUse.isNullOrBlank()) imdbId = idToUse
                                }
                                if (!idToUse.isNullOrBlank()) {
                                    subtitles = AddonService.fetchSubtitles(
                                        mediaType = target.mediaType,
                                        imdbId = idToUse,
                                        season = if (target.mediaType == MediaType.TV) selectedSeason else null,
                                        episode = if (target.mediaType == MediaType.TV) selectedEpisode else null,
                                        addons = addons
                                    )
                                }
                            } finally {
                                isRefreshingSubtitles = false
                            }
                        }
                    },
                    initialShowControls = !autoLaunchedSession,
                    showInitialCurtain = !showNetflixLaunchCurtain,
                    onFirstFrameRendered = {
                        didCompleteInitialReveal = true
                    }
                )
            }

            AnimatedVisibility(
                visible = showNetflixLaunchCurtain,
                enter = EnterTransition.None,
                exit = fadeOut(tween(380, easing = FastOutSlowInEasing)) +
                    scaleOut(targetScale = 1.04f, animationSpec = tween(380, easing = FastOutSlowInEasing)),
                modifier = Modifier.fillMaxSize()
            ) {
                NetflixLaunchOverlay(
                    title = target.title,
                    subtitle = playerSubtitleLabel,
                    backdropUrl = target.backdropURL
                        ?: target.posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" },
                    logoUrl = target.logoURL,
                    accentColor = CineAccentRed
                )
            }
        }
        return
    }

    val hPad = 42.dp
    val vPad = 28.dp

    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .background(Brush.verticalGradient(listOf(bgPrimary.copy(alpha = 0.45f), CineObsidian)))
            .padding(horizontal = hPad, vertical = vPad)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CineTVIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                size = 46.dp,
                onClick = onBack,
                modifier = Modifier
                    .focusRequester(backButtonFocus)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = target.title,
                    color = CineTextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                playerSubtitleLabel?.let {
                    Text(it, color = CineAccentRed, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        LazyColumn(
            state = sourceListState,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {

            playbackError?.let { err ->
                item(key = "error") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CineCard)
                            .border(1.dp, Color(0xFFFF9800).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF9800))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Playback Notice", color = CineTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(err, color = CineTextSecondary, fontSize = 13.sp)
                        }
                        CineTVIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            size = 38.dp,
                            onClick = { playbackError = null }
                        )
                    }
                }
            }

            if (target.mediaType == MediaType.TV) {
                item(key = "episode_selector") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CineCard)
                            .border(1.dp, CineBorder, RoundedCornerShape(16.dp))
                            .padding(18.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Season $selectedSeason · Episode $selectedEpisode",
                                color = CineTextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (selectedEpisode > 1) {
                                    CineTVButton(
                                        text = "Prev Ep",
                                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        onClick = {
                                            selectedEpisode -= 1
                                            selectedResolution = "All"
                                            selectedLanguage = "All"
                                            selectedSource = "All"
                                            scope.launch { fetchAddonStreams(imdbId) }
                                        }
                                    )
                                }
                                if (episodes.isEmpty() || selectedEpisode < (episodes.lastOrNull()?.episodeNumber ?: selectedEpisode + 1)) {
                                    CineTVButton(
                                        text = "Next Ep",
                                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        onClick = {
                                            selectedEpisode += 1
                                            selectedResolution = "All"
                                            selectedLanguage = "All"
                                            selectedSource = "All"
                                            scope.launch { fetchAddonStreams(imdbId) }
                                        }
                                    )
                                }
                            }
                        }

                        val seasonNums = remember(loadedSeasons, selectedSeason) {
                            loadedSeasons.map { it.seasonNumber }.filter { it > 0 }.distinct().sorted()
                                .ifEmpty { (1..maxOf(1, selectedSeason)).toList() }
                        }
                        CineSeasonDropdown(
                            seasonNumbers = seasonNums,
                            selectedSeason = selectedSeason,
                            onSelectSeason = { s ->
                                selectedSeason = s
                                selectedEpisode = 1
                                selectedResolution = "All"
                                selectedLanguage = "All"
                                selectedSource = "All"
                                scope.launch {
                                    episodes = runCatching { tmdb.fetchSeasonEpisodes(target.tmdbId, s) }.getOrDefault(emptyList())
                                    fetchAddonStreams(imdbId)
                                }
                            },
                            isActive = !showPlayer
                        )

                        val epNums = remember(episodes) {
                            if (episodes.isEmpty()) (1..24).toList() else episodes.map { it.episodeNumber }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(epNums, key = { it }, contentType = { "episode_chip" }) { ep ->
                                CineChip(
                                    text = "E$ep",
                                    isSelected = selectedEpisode == ep,
                                    onClick = {
                                        selectedEpisode = ep
                                        selectedResolution = "All"
                                        selectedLanguage = "All"
                                        selectedSource = "All"
                                        scope.launch { fetchAddonStreams(imdbId) }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val enabledAddons = addons.filter { it.enabled && it.supportsStreams }
            when {
                enabledAddons.isEmpty() -> {
                    item(key = "no_addons") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CineCard)
                                .border(1.dp, CineBorder, RoundedCornerShape(14.dp))
                                .padding(20.dp)
                        ) {
                            Text("No Stremio stream addons installed", color = CineTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Install a Stremio addon manifest URL in Settings to stream MKV, MP4, DASH, and HLS directly inside ExoPlayer.",
                                color = CineTextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                isLoadingStreams -> {
                    item(key = "loading_streams") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CineCard)
                                .padding(20.dp)
                        ) {
                            CircularProgressIndicator(color = CineAccentRed, modifier = Modifier.size(28.dp))
                            Text("Querying ${enabledAddons.size} addon(s)...", color = CineTextSecondary, fontSize = 15.sp)
                        }
                    }
                }
                playableStreams.isEmpty() -> {
                    item(key = "no_streams") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CineCard)
                                .border(1.dp, CineBorder, RoundedCornerShape(14.dp))
                                .padding(20.dp)
                        ) {
                            if (directPlayableCount > 0 && !bypassSourceFilters) {
                                Text(
                                    text = "All $directPlayableCount source(s) hidden by your Settings filter",
                                    color = CineTextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val excludedLabels = buildList {
                                    addAll(sourceFilterConfig.excludedTags.map { it.label })
                                    addAll(sourceFilterConfig.excludedSources)
                                }
                                Text(
                                    text = "Excluded: ${excludedLabels.joinToString(", ")}",
                                    color = CineTextSecondary,
                                    fontSize = 13.sp
                                )
                                CineTVButton(
                                    text = "Show All Sources",
                                    isPrimary = true,
                                    onClick = { bypassSourceFilters = true },
                                    modifier = Modifier.focusRequester(emptyActionFocus)
                                )
                            } else {
                                Text("No direct streams returned for this title", color = CineTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                addonErrors.forEach { err ->
                                    Text(err, color = CineTextSecondary, fontSize = 13.sp)
                                }
                                CineTVButton(
                                    text = "Retry",
                                    isPrimary = true,
                                    onClick = { scope.launch { fetchAddonStreams(imdbId) } },
                                    modifier = Modifier.focusRequester(emptyActionFocus)
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (excludedSourceCount > 0 || bypassSourceFilters) {
                        item(key = "filter_status_banner") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CineSurface)
                                    .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (bypassSourceFilters) {
                                        "Showing all ${playableStreams.size} direct sources (Settings exclusions bypassed)"
                                    } else {
                                        "$excludedSourceCount source(s) hidden by Settings filter · ${sourceFilterConfig.sortPriority.label}"
                                    },
                                    color = CineTextSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                CineChip(
                                    text = if (bypassSourceFilters) "Apply Filter" else "Show All",
                                    isSelected = bypassSourceFilters,
                                    onClick = { bypassSourceFilters = !bypassSourceFilters }
                                )
                            }
                        }
                    }
                    if (availableResolutions.isNotEmpty()) {
                        item(key = "res_filters", contentType = "filter_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(resOptions, key = { it }, contentType = { "resolution_chip" }) { res ->
                                    CineChip(
                                        text = res,
                                        isSelected = selectedResolution == res,
                                        onClick = { selectedResolution = res }
                                    )
                                }
                            }
                        }
                    }
                    if (availableLanguages.isNotEmpty()) {
                        item(key = "lang_filters", contentType = "filter_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(langOptions, key = { it }, contentType = { "language_chip" }) { lang ->
                                    CineChip(
                                        text = lang,
                                        isSelected = selectedLanguage == lang,
                                        onClick = { selectedLanguage = lang }
                                    )
                                }
                            }
                        }
                    }
                    if (availableSources.isNotEmpty()) {
                        item(key = "source_filters", contentType = "filter_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(sourceOptions, key = { "src_$it" }, contentType = { "source_chip" }) { src ->
                                    CineChip(
                                        text = if (src == "All") "All Sources" else src,
                                        isSelected = selectedSource == src,
                                        onClick = { selectedSource = src }
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(filteredStreams, key = { _, it -> it.id }, contentType = { _, _ -> "stream_card" }) { idx, stream ->
                        val url = stream.url ?: return@itemsIndexed
                        val dlKey = remember(target.tmdbId, target.mediaType, selectedSeason, selectedEpisode, url) {
                            downloadManager.downloadKey(
                                tmdbId = target.tmdbId,
                                mediaType = target.mediaType,
                                season = if (target.mediaType == MediaType.TV) selectedSeason else null,
                                episode = if (target.mediaType == MediaType.TV) selectedEpisode else null,
                                sourceUrl = url
                            )
                        }
                        val existingDl = downloadsById[dlKey]
                        val isCompleted = existingDl?.state == OfflineDownloadState.COMPLETED
                        val canDownload = existingDl == null || existingDl.state == OfflineDownloadState.FAILED

                        WatchStreamRow(
                            stream = stream,
                            isDownloaded = isCompleted,
                            rowFocusModifier = Modifier
                                .then(
                                    if (idx == targetStreamIndex) Modifier.focusRequester(targetStreamFocus)
                                    else Modifier
                                )
                                .focusProperties {
                                    if (idx == filteredStreams.lastIndex) {
                                        down = FocusRequester.Cancel
                                    }
                                },
                            onFocused = {
                                if (streamFocusGuard.shouldRecordFocus(stream.id)) {
                                    lastFocusedStreamId = stream.id
                                }
                            },
                            onPlay = {
                                lastFocusedStreamId = stream.id
                                playbackError = null
                                val saved = store.savedProgress(
                                    tmdbId = target.tmdbId,
                                    mediaType = target.mediaType,
                                    season = if (target.mediaType == MediaType.TV) selectedSeason else null,
                                    episode = if (target.mediaType == MediaType.TV) selectedEpisode else null
                                )
                                resumeSecondsForPlayer = saved?.positionSeconds
                                activeStreamSeason = selectedSeason
                                activeStreamEpisode = selectedEpisode
                                activeStreamEpisodeTitle = currentEpisodeName
                                activeStream = StreamItem(
                                    title = target.title,
                                    providerName = stream.addonName,
                                    url = url,
                                    quality = stream.resolution ?: "Auto",
                                    isHLS = stream.isHLS,
                                    requestHeaders = stream.requestHeaders
                                )
                                didCompleteInitialReveal = false
                                showPlayer = true
                            },
                            onDownload = {
                                if (canDownload) {
                                    downloadManager.startDownload(
                                        id = dlKey,
                                        tmdbId = target.tmdbId,
                                        mediaType = target.mediaType,
                                        title = target.title,
                                        subtitle = playerSubtitleLabel,
                                        posterPath = target.posterPath,
                                        sourceUrl = url
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private val WATCH_STREAM_CARD_SHAPE = RoundedCornerShape(8.dp)
private val WATCH_STREAM_BADGE_SHAPE = RoundedCornerShape(4.dp)

@Composable
private fun WatchStreamRow(
    stream: ParsedStream,
    isDownloaded: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    rowFocusModifier: Modifier = Modifier,
    onFocused: () -> Unit = {}
) {
    var streamFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val audioTagsText = remember(stream.id) {
        if (stream.audioTags.isEmpty()) "" else stream.audioTags.joinToString(" · ")
    }
    val hasSubtitle = remember(stream.id) {
        stream.subtitle.isNotBlank() &&
            stream.subtitle != stream.title &&
            stream.subtitle != stream.addonName
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = rowFocusModifier
                .weight(1f)
                .clip(WATCH_STREAM_CARD_SHAPE)
                .background(if (streamFocused) CineSurface else CineCard)
                .border(
                    width = if (streamFocused) 2.dp else 1.dp,
                    color = if (streamFocused) Color.White else CineBorder,
                    shape = WATCH_STREAM_CARD_SHAPE
                )
                .onFocusChanged {
                    streamFocused = it.hasFocus
                    if (it.hasFocus) onFocused()
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onPlay
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    stream.resolution?.let { res ->
                        Text(
                            text = res,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(WATCH_STREAM_BADGE_SHAPE)
                                .background(CineAccentRed)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    for (i in 0 until stream.videoFormatTags.size) {
                        val fmtTag = stream.videoFormatTags[i]
                        val isDv = fmtTag == "DV"
                        val badgeAccent = if (isDv) Color(0xFFF5C518) else Color(0xFF9BE7FF)
                        Text(
                            text = fmtTag,
                            color = badgeAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(WATCH_STREAM_BADGE_SHAPE)
                                .background(badgeAccent.copy(alpha = 0.16f))
                                .border(0.75.dp, badgeAccent.copy(alpha = 0.65f), WATCH_STREAM_BADGE_SHAPE)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    stream.codec?.let { codec ->
                        Text(
                            text = codec,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(WATCH_STREAM_BADGE_SHAPE)
                                .background(CineObsidian)
                                .border(1.dp, Color.White.copy(alpha = 0.25f), WATCH_STREAM_BADGE_SHAPE)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = stream.title,
                        color = CineTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    stream.sizeLabel?.let { size ->
                        Text(
                            text = size,
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }

                if (hasSubtitle) {
                    Text(
                        text = stream.subtitle,
                        color = CineTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (audioTagsText.isNotEmpty()) {
                    Text(
                        text = audioTagsText,
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = "Play in ExoPlayer",
                tint = if (streamFocused) Color.White else CineAccentRed,
                modifier = Modifier.size(34.dp)
            )
        }

        // Offline Download Action via Media3 DownloadManager
        CineTVIconButton(
            icon = if (isDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,
            contentDescription = "Save Offline",
            isActive = isDownloaded,
            size = 54.dp,
            onClick = onDownload
        )
    }
}

@Composable
private fun NetflixLaunchOverlay(
    title: String,
    subtitle: String?,
    backdropUrl: String?,
    logoUrl: String?,
    accentColor: Color
) {
    val context = LocalContext.current
    val infiniteTransition = rememberInfiniteTransition(label = "netflixLaunch")
    val backdropScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "launchBackdropScale"
    )
    val spinnerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "launchSpinnerRotation"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val spinnerSize = (maxHeight * 0.12f).coerceIn(52.dp, 84.dp)
        val launchLogoHeight = (maxHeight * 0.19f).coerceIn(72.dp, 140.dp)
        if (!backdropUrl.isNullOrBlank()) {
            val backdropRequest = remember(backdropUrl) {
                ImageRequest.Builder(context)
                    .data(backdropUrl)
                    .crossfade(false)
                    .allowRgb565(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1280, 720)
                    .scale(Scale.FILL)
                    .build()
            }
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = backdropScale
                        scaleY = backdropScale
                        alpha = 0.62f
                    }
            )
        }

        // Rich cinematic vignette blending dominant artwork color into deep obsidian
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.16f),
                            Color.Black.copy(alpha = 0.62f),
                            Color.Black.copy(alpha = 0.92f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.65f),
                            0.42f to Color.Transparent,
                            0.78f to Color.Black.copy(alpha = 0.78f),
                            1.0f to Color.Black.copy(alpha = 0.95f)
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 64.dp)
        ) {
            // Sleek Netflix-style crimson rotating arc
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(spinnerSize)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spinnerRotation }
                ) {
                    val strokePx = 4.5.dp.toPx()
                    drawArc(
                        color = Color.White.copy(alpha = 0.14f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokePx)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.55f to CineAccentRed.copy(alpha = 0.35f),
                                1.0f to CineAccentRed
                            )
                        ),
                        startAngle = 0f,
                        sweepAngle = 290f,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            var launchLogoFailed by remember(logoUrl) { mutableStateOf(false) }
            if (!logoUrl.isNullOrBlank() && !launchLogoFailed) {
                val logoRequest = remember(logoUrl) {
                    ImageRequest.Builder(context)
                        .data(logoUrl)
                        .crossfade(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(640, 220)
                        .build()
                }
                AsyncImage(
                    model = logoRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    onError = { launchLogoFailed = true },
                    modifier = Modifier
                        .height(launchLogoHeight)
                        .fillMaxWidth(0.55f)
                )
            } else {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = sub,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
