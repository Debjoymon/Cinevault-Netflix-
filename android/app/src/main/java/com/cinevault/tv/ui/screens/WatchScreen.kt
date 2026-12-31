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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.StreamItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.FailedAddonInfo
import com.cinevault.tv.network.ImdbIdFallbackHelper
import com.cinevault.tv.player.FilteredSourcesResult
import com.cinevault.tv.player.LastPlayedStreamMatcher
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.player.ExoPlayerScreen
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineWarning
import com.cinevault.tv.ui.theme.DisplayFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun WatchScreen(
    target: WatchTarget,
    onBack: () -> Unit,
    isRouteActive: Boolean = true
) {
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val sourceFilterStore = app.sourceFilterStore
    val scope = rememberCoroutineScope()

    val addons by store.addons.collectAsState()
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
    val initialLastPlayedRecord = remember(target.id, selectedSeason, selectedEpisode) {
        store.lastPlayedStream(
            tmdbId = target.tmdbId,
            mediaType = target.mediaType,
            season = if (target.mediaType == MediaType.TV) selectedSeason else null,
            episode = if (target.mediaType == MediaType.TV) selectedEpisode else null
        )
    }
    val initialCachedFilterResult = remember(target.id) {
        val direct = initialCachedResult?.streams.orEmpty().filter { it.isDirectInAppPlayable }
        if (direct.isEmpty()) {
            null
        } else {
            val base = SourceFilterEngine.filterAndSort(direct, initialFilterConfig)
            val prioritized = LastPlayedStreamMatcher.prioritizeForResume(base.matched, initialLastPlayedRecord)
            base.copy(matched = prioritized)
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
                isHLS = url.lowercase(Locale.ROOT).contains(".m3u8")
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
    var failedAddons by remember(target.id) { mutableStateOf<List<FailedAddonInfo>>(emptyList()) }
    var pendingAddonCount by remember(target.id) { mutableIntStateOf(0) }
    var streamsFromCache by remember(target.id) { mutableStateOf(initialCachedResult != null) }
    var didForceRefreshAfterCacheFailure by remember(target.id) { mutableStateOf(false) }
    var streamSessionNonce by remember(target.id) { mutableIntStateOf(0) }
    var streamSessionForceRefresh by remember(target.id) { mutableStateOf(false) }
    var retryFailedKeys by remember(target.id) { mutableStateOf<Set<String>>(emptySet()) }
    var subtitleRefreshNonce by remember(target.id) { mutableIntStateOf(0) }
    var isLoadingStreams by remember(target.id) { mutableStateOf(false) }
    var isRefreshingSubtitles by remember(target.id) { mutableStateOf(false) }
    var bypassSourceFilters by remember(target.id) { mutableStateOf(false) }

    var activeStream by remember(target.id) { mutableStateOf(initialAutoStream) }
    var activeParsedStream by remember(target.id) {
        mutableStateOf(
            if (initialResumeStream != null) {
                LastPlayedStreamMatcher.findMatchingStream(
                    initialCachedFilterResult?.matched.orEmpty(),
                    initialLastPlayedRecord
                )
            } else {
                initialCachedPlayable
            }
        )
    }
    var lastPlayedRecordForDrawer by remember(target.id, selectedSeason, selectedEpisode) {
        mutableStateOf(initialLastPlayedRecord)
    }
    var activeStreamSeason by remember(target.id) { mutableIntStateOf(selectedSeason) }
    var activeStreamEpisode by remember(target.id) { mutableIntStateOf(selectedEpisode) }
    var activeStreamEpisodeTitle by remember(target.id) { mutableStateOf(target.episodeTitle) }
    val subtitleSyncSeasonKey = if (target.mediaType == MediaType.TV) activeStreamSeason else 0
    val subtitleSyncEpisodeKey = if (target.mediaType == MediaType.TV) activeStreamEpisode else 0
    var subtitleOffsetMs by remember(target.id, subtitleSyncSeasonKey, subtitleSyncEpisodeKey) {
        mutableLongStateOf(0L)
    }
    var resumeSecondsForPlayer by remember(target.id) { mutableStateOf(initialResumeSeconds) }
    var showPlayer by remember(target.id) { mutableStateOf(initialAutoStream != null) }
    var playbackError by remember(target.id) { mutableStateOf<String?>(null) }
    var didAutoLaunchInitial by remember(target.id) { mutableStateOf(initialAutoStream != null) }
    var isAutoSelectingFirstSource by remember(target.id) {
        mutableStateOf(
            initialAutoStream == null &&
                target.initialStreamURL.isNullOrBlank() &&
                initialHasStreamAddon
        )
    }
    var autoLaunchedSession by remember(target.id) {
        mutableStateOf(initialAutoStream != null || (target.initialStreamURL.isNullOrBlank() && initialHasStreamAddon))
    }
    var didCompleteInitialReveal by remember(target.id) { mutableStateOf(false) }

    var drawerSeason by remember(target.id) { mutableIntStateOf(selectedSeason) }
    var drawerEpisodes by remember(target.id) { mutableStateOf<List<EpisodeItem>>(emptyList()) }
    var isLoadingDrawerEpisodes by remember(target.id) { mutableStateOf(false) }
    var switchingEpisodeLabel by remember(target.id) { mutableStateOf<String?>(null) }
    var failedStreamUrls by remember(target.id) { mutableStateOf<Set<String>>(emptySet()) }
    var failoverQueue by remember(target.id) {
        mutableStateOf(initialCachedFilterResult?.matched.orEmpty())
    }
    var failoverJob by remember(target.id) { mutableStateOf<Job?>(null) }
    var drawerLoadJob by remember(target.id) { mutableStateOf<Job?>(null) }
    var awaitingBackupSource by remember(target.id) { mutableStateOf(false) }
    var pendingFailoverError by remember(target.id) { mutableStateOf<String?>(null) }
    var isInitialStreamFetchInFlight by remember(target.id) {
        mutableStateOf(initialHasStreamAddon)
    }
    var isEpisodeSwitchInFlight by remember(target.id) { mutableStateOf(false) }

    val primaryActionFocus = remember(target.id) { FocusRequester() }
    val secondaryActionFocus = remember(target.id) { FocusRequester() }
    val backActionFocus = remember(target.id) { FocusRequester() }

    val initialFilterResult = remember(target.id) {
        initialCachedFilterResult ?: FilteredSourcesResult(emptyList(), 0)
    }
    val filterResult by produceState(
        initialValue = initialFilterResult,
        key1 = streams,
        key2 = sourceFilterConfig,
        key3 = bypassSourceFilters
    ) {
        if (streams === initialCachedResult?.streams &&
            !bypassSourceFilters &&
            initialCachedFilterResult != null &&
            sourceFilterConfig == initialFilterConfig
        ) {
            value = initialCachedFilterResult
            return@produceState
        }
        if (streams.isEmpty()) {
            value = FilteredSourcesResult(emptyList(), 0)
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            val direct = streams.filter { it.isDirectInAppPlayable }
            if (bypassSourceFilters) {
                SourceFilterEngine.filterAndSort(
                    direct,
                    sourceFilterConfig.copy(
                        excludedTags = emptySet(),
                        excludedSources = emptySet(),
                        hideUnknownFormatSources = false
                    )
                )
            } else {
                SourceFilterEngine.filterAndSort(direct, sourceFilterConfig)
            }
        }
    }
    val playableStreams = filterResult.matched
    val excludedSourceCount = filterResult.excludedCount
    val directPlayableCount = playableStreams.size + excludedSourceCount

    val currentEpisodeName = episodes.firstOrNull { it.episodeNumber == selectedEpisode }?.name
        ?: if (selectedEpisode == target.episode) target.episodeTitle else null

    val playerSubtitleLabel = if (target.mediaType == MediaType.TV) {
        val epPart = "S%02dE%02d".format(Locale.US, selectedSeason, selectedEpisode)
        if (!currentEpisodeName.isNullOrBlank()) "$epPart · $currentEpisodeName" else epPart
    } else {
        target.year.takeIf { it.isNotEmpty() }
    }

    val resolvedBackdropUrl = target.backdropURL
        ?: target.posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w1280$it" }

    val nextEpisodeItem: EpisodeItem? = remember(target, episodes, selectedEpisode) {
        if (target.mediaType != MediaType.TV || episodes.isEmpty()) null
        else {
            val idx = episodes.indexOfFirst { it.episodeNumber == selectedEpisode }
            if (idx >= 0 && idx + 1 < episodes.size) episodes[idx + 1] else null
        }
    }

    val nextEpisodeCandidate: Triple<Int, Int, String>? = remember(
        target,
        loadedSeasons,
        episodes,
        nextEpisodeItem,
        selectedSeason,
        selectedEpisode
    ) {
        if (target.mediaType != MediaType.TV) null
        else if (nextEpisodeItem != null) {
            Triple(
                selectedSeason,
                nextEpisodeItem.episodeNumber,
                "S%02dE%02d · %s".format(Locale.US, selectedSeason, nextEpisodeItem.episodeNumber, nextEpisodeItem.name)
            )
        } else if (episodes.isNotEmpty()) {
            val nextSeason = loadedSeasons.map { it.seasonNumber }.filter { it > selectedSeason }.sorted().firstOrNull()
            nextSeason?.let { Triple(it, 1, "S%02dE01".format(Locale.US, it)) }
        } else {
            Triple(selectedSeason, selectedEpisode + 1, "S%02dE%02d".format(Locale.US, selectedSeason, selectedEpisode + 1))
        }
    }

    suspend fun filterPlayable(
        rawStreams: List<ParsedStream>,
        bypassFilters: Boolean = bypassSourceFilters
    ): FilteredSourcesResult = withContext(Dispatchers.Default) {
        val direct = rawStreams.filter { it.isDirectInAppPlayable }
        if (bypassFilters) {
            SourceFilterEngine.filterAndSort(
                direct,
                sourceFilterConfig.copy(
                    excludedTags = emptySet(),
                    excludedSources = emptySet(),
                    hideUnknownFormatSources = false
                )
            )
        } else {
            SourceFilterEngine.filterAndSort(direct, sourceFilterConfig)
        }
    }

    fun orderedFailoverCandidates(
        primary: List<ParsedStream>,
        secondary: List<ParsedStream>
    ): List<ParsedStream> = buildList {
        val seenUrls = HashSet<String>()
        primary.forEach { candidate ->
            val cUrl = candidate.url
            if (!cUrl.isNullOrBlank() && seenUrls.add(cUrl)) {
                add(candidate)
            }
        }
        secondary.forEach { candidate ->
            val cUrl = candidate.url
            if (!cUrl.isNullOrBlank() && seenUrls.add(cUrl)) {
                add(candidate)
            }
        }
    }

    suspend fun fetchAddonStreams(
        resolvedImdb: String?,
        seasonOverride: Int? = if (target.mediaType == MediaType.TV) selectedSeason else null,
        episodeOverride: Int? = if (target.mediaType == MediaType.TV) selectedEpisode else null,
        forceRefresh: Boolean = false,
        bypassFilters: Boolean = bypassSourceFilters
    ): List<ParsedStream> {
        if (addons.none { it.enabled && it.supportsStreams }) return emptyList()
        isLoadingStreams = true
        return try {
            var idToUse = resolvedImdb?.takeIf { it.isNotBlank() }
            if (idToUse == null && target.tmdbId > 0) {
                idToUse = tmdb.resolveImdbId(
                    tmdbId = target.tmdbId,
                    mediaType = target.mediaType,
                    title = target.title,
                    year = target.year
                ) ?: ImdbIdFallbackHelper.resolveFallbackTmdbContentId(target.tmdbId, addons)
                if (!idToUse.isNullOrBlank()) {
                    imdbId = idToUse
                }
            }
            if (idToUse.isNullOrBlank()) {
                addonErrors = listOf("No IMDb ID found for this title, and installed add-ons require an IMDb ID.")
                isLoadingStreams = false
                return emptyList()
            }
            // Wait only until the first matching playable stream arrives OR all add-ons finish
            val flow = AddonService.observeStreams(
                mediaType = target.mediaType,
                imdbId = idToUse,
                season = seasonOverride,
                episode = episodeOverride,
                addons = addons,
                forceRefresh = forceRefresh,
                mediaKey = "${target.mediaType.rawValue}:${target.tmdbId}"
            )
            var matchedNow: List<ParsedStream> = emptyList()
            val snapshot = flow.first { state ->
                matchedNow = filterPlayable(state.streams, bypassFilters = bypassFilters).matched
                matchedNow.isNotEmpty() || state.isComplete
            }
            streams = snapshot.streams
            addonErrors = snapshot.errors
            failedAddons = snapshot.failedAddons
            pendingAddonCount = snapshot.pendingAddonCount
            streamsFromCache = snapshot.fromCache
            isLoadingStreams = !snapshot.isComplete
            matchedNow
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            isLoadingStreams = false
            throw e
        }
    }

    fun launchParsedStream(
        stream: ParsedStream,
        queue: List<ParsedStream>,
        season: Int = selectedSeason,
        episode: Int = selectedEpisode,
        episodeTitle: String? = currentEpisodeName,
        resetResume: Boolean = false,
        preserveFailedUrls: Boolean = false,
        resumeOverrideSeconds: Double? = null
    ) {
        val url = stream.url ?: return
        failoverJob?.cancel()
        switchingEpisodeLabel = null
        playbackError = null
        if (!preserveFailedUrls) {
            failedStreamUrls = emptySet()
        }
        failoverQueue = queue
        resumeSecondsForPlayer = if (resetResume) {
            null
        } else {
            resumeOverrideSeconds ?: store.savedProgress(
                tmdbId = target.tmdbId,
                mediaType = target.mediaType,
                season = if (target.mediaType == MediaType.TV) season else null,
                episode = if (target.mediaType == MediaType.TV) episode else null
            )?.positionSeconds
        }
        activeStreamSeason = season
        activeStreamEpisode = episode
        activeStreamEpisodeTitle = episodeTitle
        activeParsedStream = stream
        activeStream = StreamItem(
            title = target.title,
            providerName = stream.addonName,
            url = url,
            quality = stream.resolution ?: "Auto",
            isHLS = stream.isHLS,
            requestHeaders = stream.requestHeaders
        )
        autoLaunchedSession = true
        isAutoSelectingFirstSource = false
        awaitingBackupSource = false
        pendingFailoverError = null
        didCompleteInitialReveal = false
        showPlayer = true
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

    // Independent background subtitles collector (never blocks streams or playback)
    LaunchedEffect(
        target.id,
        imdbId,
        activeStreamSeason,
        activeStreamEpisode,
        addons,
        subtitleRefreshNonce
    ) {
        if (addons.none { it.enabled && it.supportsSubtitles }) {
            isRefreshingSubtitles = false
            return@LaunchedEffect
        }
        var currentImdb = imdbId?.takeIf { it.isNotBlank() }
        if (currentImdb == null && target.tmdbId > 0) {
            currentImdb = runCatching {
                tmdb.resolveImdbId(
                    tmdbId = target.tmdbId,
                    mediaType = target.mediaType,
                    title = target.title,
                    year = target.year
                )
            }.getOrNull() ?: ImdbIdFallbackHelper.resolveFallbackTmdbContentId(target.tmdbId, addons)
            if (!currentImdb.isNullOrBlank()) {
                imdbId = currentImdb
            }
        }
        val resolvedImdb = currentImdb?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val seasonArg = if (target.mediaType == MediaType.TV) activeStreamSeason else null
        val episodeArg = if (target.mediaType == MediaType.TV) activeStreamEpisode else null
        val forceSub = subtitleRefreshNonce > 0
        AddonService.observeSubtitles(
            mediaType = target.mediaType,
            imdbId = resolvedImdb,
            season = seasonArg,
            episode = episodeArg,
            addons = addons,
            forceRefresh = forceSub,
            mediaKey = "${target.mediaType.rawValue}:${target.tmdbId}"
        ).collect { subState ->
            subtitles = subState.subtitles
            isRefreshingSubtitles = subState.isLoading
        }
    }

    // Primary progressive streams collector (reuses running/finished Detail preload)
    LaunchedEffect(target.id, selectedSeason, selectedEpisode, addons, streamSessionNonce) {
        val enabledStreamAddons = addons.any { it.enabled && it.supportsStreams }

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
                isHLS = target.initialStreamURL.lowercase(Locale.ROOT).contains(".m3u8")
            )
            showPlayer = true
        }

        if (!enabledStreamAddons) {
            isInitialStreamFetchInFlight = false
            isLoadingStreams = false
            pendingAddonCount = 0
            isAutoSelectingFirstSource = false
            awaitingBackupSource = false
            if (!showPlayer) {
                autoLaunchedSession = false
                didCompleteInitialReveal = true
            }
            return@LaunchedEffect
        }

        isInitialStreamFetchInFlight = true
        isLoadingStreams = true
        val forceThisSession = streamSessionForceRefresh
        val retryKeysThisSession = retryFailedKeys
        streamSessionForceRefresh = false
        retryFailedKeys = emptySet()
        try {
            var currentImdb = imdbId
            if (currentImdb.isNullOrBlank() && target.tmdbId > 0) {
                currentImdb = runCatching {
                    tmdb.resolveImdbId(
                        tmdbId = target.tmdbId,
                        mediaType = target.mediaType,
                        title = target.title,
                        year = target.year
                    )
                }.getOrNull() ?: ImdbIdFallbackHelper.resolveFallbackTmdbContentId(target.tmdbId, addons)
                if (!currentImdb.isNullOrBlank()) {
                    imdbId = currentImdb
                }
            }
            val resolvedImdb = currentImdb?.takeIf { it.isNotBlank() }
            if (resolvedImdb == null) {
                addonErrors = listOf("No IMDb ID found for this title, and installed add-ons require an IMDb ID.")
                isLoadingStreams = false
                isInitialStreamFetchInFlight = false
                pendingAddonCount = 0
                if (!didAutoLaunchInitial || awaitingBackupSource) {
                    isAutoSelectingFirstSource = false
                    autoLaunchedSession = false
                    awaitingBackupSource = false
                    didCompleteInitialReveal = true
                    playbackError = "No IMDb ID found for this title, and installed add-ons require an IMDb ID."
                }
                return@LaunchedEffect
            }

            val mediaKey = "${target.mediaType.rawValue}:${target.tmdbId}"
            val seasonArg = if (target.mediaType == MediaType.TV) selectedSeason else null
            val episodeArg = if (target.mediaType == MediaType.TV) selectedEpisode else null
            val flow = if (retryKeysThisSession.isNotEmpty()) {
                AddonService.retryFailedAddons(
                    mediaType = target.mediaType,
                    imdbId = resolvedImdb,
                    season = seasonArg,
                    episode = episodeArg,
                    addons = addons,
                    failedInstallKeys = retryKeysThisSession,
                    mediaKey = mediaKey
                )
            } else {
                AddonService.observeStreams(
                    mediaType = target.mediaType,
                    imdbId = resolvedImdb,
                    season = seasonArg,
                    episode = episodeArg,
                    addons = addons,
                    forceRefresh = forceThisSession,
                    mediaKey = mediaKey
                )
            }

            flow.collect { state ->
                streams = state.streams
                addonErrors = state.errors
                failedAddons = state.failedAddons
                pendingAddonCount = state.pendingAddonCount
                streamsFromCache = state.fromCache
                isLoadingStreams = !state.isComplete
                isInitialStreamFetchInFlight = !state.isComplete

                val rawSortedMatches = filterPlayable(state.streams).matched
                val currentLastPlayed = store.lastPlayedStream(
                    tmdbId = target.tmdbId,
                    mediaType = target.mediaType,
                    season = seasonArg,
                    episode = episodeArg
                )
                val sortedMatches = LastPlayedStreamMatcher.prioritizeForResume(rawSortedMatches, currentLastPlayed)
                if (sortedMatches.isNotEmpty()) {
                    failoverQueue = orderedFailoverCandidates(failoverQueue, sortedMatches)
                }

                if ((!didAutoLaunchInitial || awaitingBackupSource) && !isEpisodeSwitchInFlight) {
                    val candidates = orderedFailoverCandidates(failoverQueue, sortedMatches)
                    val firstBest = candidates.firstOrNull { !it.url.isNullOrBlank() && it.url !in failedStreamUrls }
                    if (firstBest?.url != null) {
                        didAutoLaunchInitial = true
                        awaitingBackupSource = false
                        launchParsedStream(
                            firstBest,
                            queue = candidates,
                            preserveFailedUrls = true,
                            resumeOverrideSeconds = resumeSecondsForPlayer
                        )
                    } else if (!state.isComplete) {
                        switchingEpisodeLabel = if (state.pendingAddonCount > 0) {
                            "Finding sources · ${state.pendingAddonCount} add-on${if (state.pendingAddonCount == 1) "" else "s"} loading"
                        } else {
                            "Finding sources…"
                        }
                    } else {
                        didAutoLaunchInitial = true
                        awaitingBackupSource = false
                        isAutoSelectingFirstSource = false
                        autoLaunchedSession = false
                        switchingEpisodeLabel = null
                        didCompleteInitialReveal = true
                        playbackError = pendingFailoverError?.let { err ->
                            if (failedStreamUrls.size > 1) {
                                "All ${failedStreamUrls.size} available source(s) failed to play. Try again or adjust your source filters in Settings."
                            } else {
                                err
                            }
                        }
                        pendingFailoverError = null
                        showPlayer = false
                    }
                } else if (state.isComplete) {
                    isAutoSelectingFirstSource = false
                    if (!showPlayer) {
                        autoLaunchedSession = false
                        didCompleteInitialReveal = true
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            isAutoSelectingFirstSource = false
            awaitingBackupSource = false
            isLoadingStreams = false
            isInitialStreamFetchInFlight = false
            if (!showPlayer) {
                autoLaunchedSession = false
                didCompleteInitialReveal = true
                playbackError = pendingFailoverError ?: e.message ?: "Unable to load streams for this title."
                pendingFailoverError = null
            }
        }
    }

    LaunchedEffect(awaitingBackupSource, isLoadingStreams, isInitialStreamFetchInFlight, isEpisodeSwitchInFlight) {
        if (!awaitingBackupSource || isLoadingStreams || isInitialStreamFetchInFlight || isEpisodeSwitchInFlight) {
            return@LaunchedEffect
        }
        val candidates = orderedFailoverCandidates(failoverQueue, playableStreams)
        val nextBest = candidates.firstOrNull { !it.url.isNullOrBlank() && it.url !in failedStreamUrls }
        if (nextBest?.url != null) {
            awaitingBackupSource = false
            launchParsedStream(
                nextBest,
                queue = candidates,
                preserveFailedUrls = true,
                resumeOverrideSeconds = resumeSecondsForPlayer
            )
        } else if (streamsFromCache && !didForceRefreshAfterCacheFailure) {
            // Auto-reload once if cached links all failed (e.g., expired Debrid URLs)
            didForceRefreshAfterCacheFailure = true
            failedStreamUrls = emptySet()
            failoverQueue = emptyList()
            switchingEpisodeLabel = "Cached links failed · Refreshing sources…"
            playbackError = null
            didCompleteInitialReveal = false
            isAutoSelectingFirstSource = true
            autoLaunchedSession = true
            streamSessionForceRefresh = true
            retryFailedKeys = emptySet()
            streamSessionNonce += 1
            showPlayer = false
        } else {
            awaitingBackupSource = false
            isAutoSelectingFirstSource = false
            autoLaunchedSession = false
            switchingEpisodeLabel = null
            didCompleteInitialReveal = true
            playbackError = if (failedStreamUrls.size > 1) {
                "All ${failedStreamUrls.size} available source(s) failed to play. Try again or adjust your source filters in Settings."
            } else {
                pendingFailoverError ?: playbackError ?: "No playable backup sources found."
            }
            pendingFailoverError = null
            showPlayer = false
        }
    }

    val isPlayerMounted = showPlayer && activeStream != null
    val showNetflixLaunchCurtain = !didCompleteInitialReveal &&
        playbackError == null &&
        (isAutoSelectingFirstSource || (autoLaunchedSession && isPlayerMounted))

    val enabledAddons = addons.filter { it.enabled && it.supportsStreams }
    val canShowAllAndPlay = directPlayableCount > 0 && !bypassSourceFilters &&
        (playableStreams.isEmpty() || excludedSourceCount > 0)

    LaunchedEffect(isPlayerMounted, showNetflixLaunchCurtain, isRouteActive, canShowAllAndPlay, enabledAddons.size) {
        if (isPlayerMounted || showNetflixLaunchCurtain || !isRouteActive) return@LaunchedEffect
        val targetRequester = if (enabledAddons.isEmpty()) backActionFocus else primaryActionFocus
        val focused = requestFocusWithRetry(
            focusRequester = targetRequester,
            maxAttempts = 12,
            isStillValid = { isRouteActive && !isPlayerMounted && !showNetflixLaunchCurtain }
        )
        if (!focused) {
            runCatching { backActionFocus.requestFocus() }
        }
    }

    BackHandler(enabled = isRouteActive) {
        failoverJob?.cancel()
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
                    val epPart = "S%02dE%02d".format(Locale.US, activeStreamSeason, activeStreamEpisode)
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

                val mergedExternalSubtitles = remember(subtitles, activeParsedStream) {
                    val inlineSubs = activeParsedStream?.subtitles.orEmpty()
                    if (inlineSubs.isEmpty()) {
                        subtitles
                    } else {
                        val seen = HashSet<String>(inlineSubs.size + subtitles.size)
                        buildList(inlineSubs.size + subtitles.size) {
                            for (sub in inlineSubs) {
                                if (seen.add(sub.url.trim())) add(sub)
                            }
                            for (sub in subtitles) {
                                if (seen.add(sub.url.trim())) add(sub)
                            }
                        }
                    }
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
                    externalSubtitles = mergedExternalSubtitles,
                    subtitleOffsetMs = subtitleOffsetMs,
                    onSubtitleOffsetChange = { subtitleOffsetMs = it },
                    initialZoomedFill = store.isTitleZoomedFill(target.tmdbId, target.mediaType),
                    onZoomFillChanged = { zoomed ->
                        store.setTitleZoomedFill(target.tmdbId, target.mediaType, zoomed)
                    },
                    backdropUrl = resolvedBackdropUrl,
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
                                } catch (e: CancellationException) {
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
                        val epLabel = "S%02dE%02d".format(Locale.US, ep.seasonNumber, ep.episodeNumber)
                        switchingEpisodeLabel = "Loading $epLabel..."
                        isEpisodeSwitchInFlight = true
                        scope.launch {
                            try {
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
                                val freshPlayableRaw = fetchAddonStreams(
                                    resolvedImdb = imdbId,
                                    seasonOverride = ep.seasonNumber,
                                    episodeOverride = ep.episodeNumber
                                )
                                val epLastPlayed = store.lastPlayedStream(
                                    tmdbId = target.tmdbId,
                                    mediaType = target.mediaType,
                                    season = ep.seasonNumber,
                                    episode = ep.episodeNumber
                                )
                                lastPlayedRecordForDrawer = epLastPlayed
                                val freshPlayable = LastPlayedStreamMatcher.prioritizeForResume(freshPlayableRaw, epLastPlayed)
                                val nextParsed = freshPlayable.firstOrNull()
                                switchingEpisodeLabel = null
                                failedStreamUrls = emptySet()
                                failoverQueue = freshPlayable
                                failoverJob?.cancel()
                                selectedSeason = ep.seasonNumber
                                selectedEpisode = ep.episodeNumber
                                if (seasonChanged) {
                                    episodes = fetchedSeasonEps
                                }
                                if (nextParsed?.url != null) {
                                    launchParsedStream(
                                        stream = nextParsed,
                                        queue = freshPlayable,
                                        season = ep.seasonNumber,
                                        episode = ep.episodeNumber,
                                        episodeTitle = ep.name
                                    )
                                } else {
                                    playbackError = "No direct stream returned for $epLabel · ${ep.name}."
                                    isAutoSelectingFirstSource = false
                                    autoLaunchedSession = false
                                    awaitingBackupSource = false
                                    pendingFailoverError = null
                                    didCompleteInitialReveal = true
                                    showPlayer = false
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                switchingEpisodeLabel = null
                                playbackError = e.message ?: "Unable to load $epLabel · ${ep.name}."
                                isAutoSelectingFirstSource = false
                                autoLaunchedSession = false
                                awaitingBackupSource = false
                                pendingFailoverError = null
                                didCompleteInitialReveal = true
                                showPlayer = false
                            } finally {
                                isEpisodeSwitchInFlight = false
                            }
                        }
                    },
                    onSaveProgress = { pos, dur ->
                        val snapshot = target.copy(
                            imdbId = (imdbId ?: target.imdbId)?.takeIf { it.startsWith("tt", ignoreCase = true) },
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
                            switchingEpisodeLabel = "Loading S%02dE%02d...".format(Locale.US, next.first, next.second)
                            isEpisodeSwitchInFlight = true
                            scope.launch {
                                try {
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
                                    failedStreamUrls = emptySet()
                                    failoverQueue = freshPlayable
                                    failoverJob?.cancel()
                                    selectedSeason = next.first
                                    selectedEpisode = next.second
                                    if (seasonChanged) {
                                        episodes = fetchedSeasonEps
                                    }
                                    if (nextParsed?.url != null) {
                                        val nextTitle = fetchedSeasonEps.firstOrNull { it.episodeNumber == next.second }?.name
                                        launchParsedStream(
                                            stream = nextParsed,
                                            queue = freshPlayable,
                                            season = next.first,
                                            episode = next.second,
                                            episodeTitle = nextTitle,
                                            resetResume = true
                                        )
                                    } else {
                                        playbackError = "No direct stream returned for ${next.third}."
                                        isAutoSelectingFirstSource = false
                                        autoLaunchedSession = false
                                        awaitingBackupSource = false
                                        pendingFailoverError = null
                                        didCompleteInitialReveal = true
                                        showPlayer = false
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    switchingEpisodeLabel = null
                                    playbackError = e.message ?: "Unable to load ${next.third}."
                                    isAutoSelectingFirstSource = false
                                    autoLaunchedSession = false
                                    awaitingBackupSource = false
                                    pendingFailoverError = null
                                    didCompleteInitialReveal = true
                                    showPlayer = false
                                } finally {
                                    isEpisodeSwitchInFlight = false
                                }
                            }
                        }
                    },
                    onPlaybackFailedAt = { posSec ->
                        if (posSec > 0.0) {
                            resumeSecondsForPlayer = posSec
                        }
                    },
                    onCloseWithError = { err ->
                        failoverJob?.cancel()
                        if (!err.isNullOrBlank()) {
                            val failedUrl = activeStream?.url
                            val updatedFailed = if (!failedUrl.isNullOrBlank()) {
                                failedStreamUrls + failedUrl
                            } else {
                                failedStreamUrls
                            }
                            failedStreamUrls = updatedFailed

                            val orderedCandidates = orderedFailoverCandidates(failoverQueue, playableStreams)
                            val uniqueCandidateCount = orderedCandidates.size
                            val nextStream = orderedCandidates.firstOrNull { candidate ->
                                val cUrl = candidate.url
                                !cUrl.isNullOrBlank() && cUrl !in updatedFailed
                            }

                            if (isEpisodeSwitchInFlight) {
                                playbackError = null
                                didCompleteInitialReveal = false
                                isAutoSelectingFirstSource = true
                                autoLaunchedSession = true
                                showPlayer = false
                            } else if (nextStream?.url != null) {
                                val nextUrl = nextStream.url
                                val attemptNumber = (updatedFailed.size + 1).coerceAtMost(maxOf(1, uniqueCandidateCount))
                                val nextQuality = nextStream.resolution?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                                switchingEpisodeLabel = "Link unavailable · Trying source $attemptNumber/$uniqueCandidateCount (${nextStream.addonName}$nextQuality)"
                                playbackError = null
                                awaitingBackupSource = false
                                pendingFailoverError = null
                                failoverJob = scope.launch {
                                    delay(250L)
                                    if (!showPlayer) return@launch
                                    activeParsedStream = nextStream
                                    activeStream = StreamItem(
                                        title = target.title,
                                        providerName = nextStream.addonName,
                                        url = nextUrl,
                                        quality = nextStream.resolution ?: "Auto",
                                        isHLS = nextStream.isHLS,
                                        requestHeaders = nextStream.requestHeaders
                                    )
                                }
                            } else if (isLoadingStreams || isInitialStreamFetchInFlight) {
                                switchingEpisodeLabel = "Finding backup sources..."
                                pendingFailoverError = err
                                playbackError = null
                                didCompleteInitialReveal = false
                                isAutoSelectingFirstSource = true
                                autoLaunchedSession = true
                                awaitingBackupSource = true
                                showPlayer = false
                            } else if (streamsFromCache && !didForceRefreshAfterCacheFailure) {
                                // Auto-reload once if cached links all failed (e.g., expired Debrid URLs)
                                didForceRefreshAfterCacheFailure = true
                                failedStreamUrls = emptySet()
                                failoverQueue = emptyList()
                                pendingFailoverError = err
                                playbackError = null
                                switchingEpisodeLabel = "Cached links failed · Refreshing sources…"
                                didCompleteInitialReveal = false
                                isAutoSelectingFirstSource = true
                                autoLaunchedSession = true
                                awaitingBackupSource = true
                                streamSessionForceRefresh = true
                                retryFailedKeys = emptySet()
                                streamSessionNonce += 1
                                showPlayer = false
                            } else {
                                awaitingBackupSource = false
                                pendingFailoverError = null
                                didCompleteInitialReveal = true
                                isAutoSelectingFirstSource = false
                                playbackError = if (updatedFailed.size > 1) {
                                    "All ${updatedFailed.size} available source(s) failed to play. Try again or adjust your source filters in Settings."
                                } else {
                                    err
                                }
                                autoLaunchedSession = false
                                switchingEpisodeLabel = null
                                showPlayer = false
                            }
                        } else {
                            switchingEpisodeLabel = null
                            onBack()
                        }
                    },
                    availableSources = playableStreams,
                    activeSourceId = activeParsedStream?.id,
                    lastPlayedRecord = lastPlayedRecordForDrawer,
                    isLoadingSources = isLoadingStreams,
                    pendingAddonCount = pendingAddonCount,
                    failedAddons = failedAddons,
                    excludedBySettingsCount = excludedSourceCount,
                    bypassSourceFilters = bypassSourceFilters,
                    onShowAllSources = { bypassSourceFilters = true },
                    onRetryFailedAddons = {
                        if (failedAddons.isNotEmpty()) {
                            retryFailedKeys = failedAddons.map { it.installKey }.toSet()
                            streamSessionForceRefresh = false
                            streamSessionNonce += 1
                        }
                    },
                    onSelectSource = { selected, currentPosSec ->
                        val newUrl = selected.url ?: return@ExoPlayerScreen
                        if (newUrl != stream.url) {
                            failoverJob?.cancel()
                            switchingEpisodeLabel = null
                            playbackError = null
                            failedStreamUrls = failedStreamUrls - newUrl
                            resumeSecondsForPlayer = currentPosSec.takeIf { it > 0.0 } ?: resumeSecondsForPlayer
                            activeParsedStream?.let { previous ->
                                lastPlayedRecordForDrawer = LastPlayedStreamMatcher.recordFromStream(previous)
                            }
                            activeParsedStream = selected
                            store.recordLastPlayedStream(
                                tmdbId = target.tmdbId,
                                mediaType = target.mediaType,
                                season = if (target.mediaType == MediaType.TV) activeStreamSeason else null,
                                episode = if (target.mediaType == MediaType.TV) activeStreamEpisode else null,
                                record = LastPlayedStreamMatcher.recordFromStream(selected)
                            )
                            activeStream = StreamItem(
                                title = target.title,
                                providerName = selected.addonName,
                                url = newUrl,
                                quality = selected.resolution ?: "Auto",
                                isHLS = selected.isHLS,
                                requestHeaders = selected.requestHeaders
                            )
                            autoLaunchedSession = true
                            showPlayer = true
                        }
                    },
                    isLoadingExternalSubtitlesList = isRefreshingSubtitles,
                    onRefreshExternalSubtitles = {
                        if (!isRefreshingSubtitles) {
                            subtitleRefreshNonce += 1
                        }
                    },
                    initialShowControls = !autoLaunchedSession,
                    showInitialCurtain = !showNetflixLaunchCurtain,
                    onFirstFrameRendered = {
                        switchingEpisodeLabel = null
                        didCompleteInitialReveal = true
                        val playedStream = activeParsedStream ?: playableStreams.firstOrNull {
                            it.url?.trim() == stream.url.trim()
                        }
                        if (playedStream != null) {
                            activeParsedStream = playedStream
                            val rec = LastPlayedStreamMatcher.recordFromStream(playedStream)
                            if (lastPlayedRecordForDrawer == null) {
                                lastPlayedRecordForDrawer = rec
                            }
                            store.recordLastPlayedStream(
                                tmdbId = target.tmdbId,
                                mediaType = target.mediaType,
                                season = if (target.mediaType == MediaType.TV) activeStreamSeason else null,
                                episode = if (target.mediaType == MediaType.TV) activeStreamEpisode else null,
                                record = rec
                            )
                        }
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
                    statusText = switchingEpisodeLabel,
                    backdropUrl = resolvedBackdropUrl,
                    logoUrl = target.logoURL,
                    accentColor = CineAccentRed
                )
            }
        }
        return
    }

    val excludedLabels = remember(sourceFilterConfig.excludedTags, sourceFilterConfig.excludedSources) {
        buildList {
            addAll(sourceFilterConfig.excludedTags.map { it.label })
            addAll(sourceFilterConfig.excludedSources)
        }
    }
    val terminalHeadline: String
    val terminalMessage: String
    val isFilterBlocked = enabledAddons.isNotEmpty() && directPlayableCount > 0 && playableStreams.isEmpty() && !bypassSourceFilters

    when {
        enabledAddons.isEmpty() -> {
            terminalHeadline = "No stream addons installed"
            terminalMessage = "Install a Stremio stream addon manifest URL in Settings to play movies and episodes directly."
        }
        playbackError != null -> {
            terminalHeadline = "Unable to play this title"
            terminalMessage = playbackError!!
        }
        isFilterBlocked -> {
            terminalHeadline = "All $directPlayableCount source(s) hidden by filters"
            terminalMessage = if (excludedLabels.isNotEmpty()) {
                "Excluded in Settings: ${excludedLabels.joinToString(", ")}"
            } else {
                "Adjust your source filter rules in Settings or show all available sources to play."
            }
        }
        else -> {
            terminalHeadline = "No direct streams found"
            terminalMessage = addonErrors.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: "None of your enabled addons returned a playable link right now."
        }
    }

    fun triggerShowAllAndPlay() {
        bypassSourceFilters = true
        failedStreamUrls = emptySet()
        playbackError = null
        isAutoSelectingFirstSource = true
        autoLaunchedSession = true
        didCompleteInitialReveal = false
        scope.launch {
            val allStreams = filterPlayable(streams, bypassFilters = true).matched
            val firstBest = allStreams.firstOrNull()
            if (firstBest?.url != null) {
                launchParsedStream(firstBest, queue = allStreams)
            } else {
                isAutoSelectingFirstSource = false
                autoLaunchedSession = false
                didCompleteInitialReveal = true
                playbackError = "No playable sources found even with filters bypassed."
            }
        }
    }

    fun triggerRetry() {
        failedStreamUrls = emptySet()
        failoverQueue = emptyList()
        playbackError = null
        awaitingBackupSource = true
        isAutoSelectingFirstSource = true
        autoLaunchedSession = true
        didCompleteInitialReveal = false
        didForceRefreshAfterCacheFailure = false
        switchingEpisodeLabel = "Refreshing sources…"
        streamSessionForceRefresh = true
        retryFailedKeys = emptySet()
        streamSessionNonce += 1
    }

    WatchTerminalStateOverlay(
        title = target.title,
        subtitle = playerSubtitleLabel,
        backdropUrl = resolvedBackdropUrl,
        logoUrl = target.logoURL,
        headline = terminalHeadline,
        message = terminalMessage,
        primaryLabel = when {
            enabledAddons.isEmpty() -> null
            isFilterBlocked -> "Show All & Play"
            else -> "Retry"
        },
        primaryIcon = if (isFilterBlocked) Icons.Default.PlayArrow else Icons.Default.Refresh,
        onPrimaryClick = if (isFilterBlocked) ::triggerShowAllAndPlay else ::triggerRetry,
        secondaryLabel = if (enabledAddons.isNotEmpty() && !isFilterBlocked && canShowAllAndPlay) {
            "Show All & Play"
        } else {
            null
        },
        secondaryIcon = Icons.Default.PlayArrow,
        onSecondaryClick = ::triggerShowAllAndPlay,
        onBack = onBack,
        primaryFocus = primaryActionFocus,
        secondaryFocus = secondaryActionFocus,
        backFocus = backActionFocus
    )
}

@Composable
private fun WatchTerminalStateOverlay(
    title: String,
    subtitle: String?,
    backdropUrl: String?,
    logoUrl: String?,
    headline: String,
    message: String,
    primaryLabel: String?,
    primaryIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String?,
    secondaryIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onSecondaryClick: () -> Unit,
    onBack: () -> Unit,
    primaryFocus: FocusRequester,
    secondaryFocus: FocusRequester,
    backFocus: FocusRequester
) {
    val context = LocalContext.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val logoHeight = (maxHeight * 0.16f).coerceIn(64.dp, 120.dp)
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
                        scaleX = 1.04f
                        scaleY = 1.04f
                        alpha = 0.42f
                    }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            CineAccentRed.copy(alpha = 0.10f),
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.94f)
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
                            0.0f to Color.Black.copy(alpha = 0.68f),
                            0.45f to Color.Transparent,
                            0.82f to Color.Black.copy(alpha = 0.84f),
                            1.0f to Color.Black.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.68f)
                .padding(horizontal = 32.dp)
        ) {
            var logoFailed by remember(logoUrl) { mutableStateOf(false) }
            if (!logoUrl.isNullOrBlank() && !logoFailed) {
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
                    onError = { logoFailed = true },
                    modifier = Modifier
                        .height(logoHeight)
                        .fillMaxWidth(0.65f)
                )
            } else {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 34.sp,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = sub,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = CineWarning,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = headline,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = message,
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (primaryLabel != null) {
                    CineTVButton(
                        text = primaryLabel,
                        icon = primaryIcon,
                        isPrimary = true,
                        onClick = onPrimaryClick,
                        modifier = Modifier
                            .focusRequester(primaryFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                right = if (secondaryLabel != null) secondaryFocus else backFocus
                            }
                    )
                }
                if (secondaryLabel != null) {
                    CineTVButton(
                        text = secondaryLabel,
                        icon = secondaryIcon,
                        onClick = onSecondaryClick,
                        modifier = Modifier
                            .focusRequester(secondaryFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = if (primaryLabel != null) primaryFocus else FocusRequester.Cancel
                                right = backFocus
                            }
                    )
                }
                CineTVButton(
                    text = "Back",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    isPrimary = primaryLabel == null,
                    onClick = onBack,
                    modifier = Modifier
                        .focusRequester(backFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = when {
                                secondaryLabel != null -> secondaryFocus
                                primaryLabel != null -> primaryFocus
                                else -> FocusRequester.Cancel
                            }
                            right = FocusRequester.Cancel
                        }
                )
            }
        }
    }
}

@Composable
private fun NetflixLaunchOverlay(
    title: String,
    subtitle: String?,
    backdropUrl: String?,
    logoUrl: String?,
    accentColor: Color,
    statusText: String? = null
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
                    fontFamily = DisplayFontFamily,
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

            statusText?.takeIf { it.isNotBlank() }?.let { status ->
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = status,
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.56f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
