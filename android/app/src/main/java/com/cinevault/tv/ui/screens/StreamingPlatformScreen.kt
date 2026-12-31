package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.PlatformGenreOption
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.StreamingPlatformCatalog
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.StreamingPlatformFeed
import com.cinevault.tv.network.StreamingPlatformRow
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.CinematicHeroBanner
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PagedMediaSnapshot
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.PlatformHubSessionSnapshot
import com.cinevault.tv.ui.components.ProvideTVStableScroll
import com.cinevault.tv.ui.components.SHOWCASE_META_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_ROW_SPACING
import com.cinevault.tv.ui.components.SHOWCASE_ROW_TITLE_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_SPRING
import com.cinevault.tv.ui.components.ScreenSessionCache
import com.cinevault.tv.ui.components.ShowcaseRowTV
import com.cinevault.tv.ui.components.cineShimmer
import com.cinevault.tv.ui.components.prefetchPosterCards
import com.cinevault.tv.ui.components.rememberCineShimmerPhase
import com.cinevault.tv.ui.components.rememberHeroAutoRotate
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.viewmodel.HeroSelectionHelper
import com.cinevault.tv.viewmodel.HomeRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val platformMediaTypeFilters = listOf(
    "all" to "All",
    "movie" to "Movies",
    "tv" to "TV Shows"
)

private val platformBrowseModes = listOf(
    "hub" to "Hub",
    "popular" to "Popular",
    "newest" to "New",
    "top_rated" to "Top Rated"
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StreamingPlatformScreen(
    platform: StreamingPlatform,
    initialMediaType: String = "all",
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit,
    sharedTrailerPlayerHolder: TrailerPreviewPlayerHolder? = null,
    isRouteActive: Boolean = true
) {
    // BackHandler is wired after hub showcase state is declared below.

    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val scope = rememberCoroutineScope()
    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding

    val entries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val autoplayPreviews by app.layoutModeStore.autoplayPreviews.collectAsState()
    val networkConnected by app.networkMonitor.isConnected.collectAsState()
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }

    val ownsTrailerHolder = sharedTrailerPlayerHolder == null
    val trailerPlayerHolder = remember(sharedTrailerPlayerHolder) {
        sharedTrailerPlayerHolder ?: TrailerPreviewPlayerHolder(context.applicationContext) { app.baseOkHttpClient }
    }
    val ownsPlatformPreviewKey: (String) -> Boolean = remember(platform.id) {
        { key ->
            key.startsWith("plat_${platform.id}_") ||
                key.startsWith("poster_preview_pgrid_${platform.id}_")
        }
    }
    DisposableEffect(trailerPlayerHolder, ownsTrailerHolder, platform.id) {
        onDispose {
            if (ownsTrailerHolder) {
                trailerPlayerHolder.release()
            } else {
                trailerPlayerHolder.stopAndDetachIf(ownsPlatformPreviewKey)
            }
        }
    }

    var selectedMediaType by rememberSaveable(platform.id, initialMediaType) {
        mutableStateOf(
            when (initialMediaType) {
                "movie", "tv" -> initialMediaType
                else -> "all"
            }
        )
    }
    var selectedGenreId by rememberSaveable(platform.id) { mutableStateOf<String?>(null) }
    var browseMode by rememberSaveable(platform.id) { mutableStateOf("hub") }
    var lastLoadedGridFilterKey by rememberSaveable(platform.id) { mutableStateOf("") }
    var lastFocusedGridKey by rememberSaveable(platform.id) { mutableStateOf<String?>(null) }
    val liveFocusedGridKey = remember(platform.id) { arrayOf(lastFocusedGridKey) }
    DisposableEffect(platform.id) {
        onDispose {
            val latest = liveFocusedGridKey[0]
            if (latest != lastFocusedGridKey) {
                lastFocusedGridKey = latest
            }
        }
    }
    var retryNonce by remember(platform.id) { mutableIntStateOf(0) }

    val hubCacheKey = remember(platform.id, selectedMediaType) { "platform_hub_${platform.id}_$selectedMediaType" }
    val initialHubSession = remember(hubCacheKey) { ScreenSessionCache.getPlatformHub(hubCacheKey) }

    var providerLogoUrl by remember(platform.id) { mutableStateOf<String?>(null) }
    var resolvedRegion by remember(platform.id) {
        mutableStateOf(initialHubSession?.region ?: tmdb.defaultWatchRegion())
    }

    // Hub mode state (curated Home-like horizontal rows)
    var hubFeed by remember(platform.id, selectedMediaType) {
        mutableStateOf<StreamingPlatformFeed?>(
            initialHubSession?.feed ?: tmdb.cachedStreamingPlatformHub(platform.id, selectedMediaType)
        )
    }
    var hubRows by remember(platform.id, selectedMediaType) {
        mutableStateOf<List<StreamingPlatformRow>>(initialHubSession?.rows ?: hubFeed?.rows.orEmpty())
    }
    var isHubLoading by remember(platform.id, selectedMediaType) { mutableStateOf(hubFeed == null && hubRows.isEmpty()) }
    var hubError by remember(platform.id, selectedMediaType) { mutableStateOf<String?>(null) }
    val loadingRowIds = remember(platform.id, selectedMediaType) { mutableStateMapOf<String, Boolean>() }

    // Filtered / Explore-All infinite grid state
    val isGridMode = selectedGenreId != null || browseMode != "hub"
    val selectedGenre: PlatformGenreOption? = remember(selectedGenreId) {
        StreamingPlatformCatalog.genres.firstOrNull { it.id == selectedGenreId }
    }
    val effectiveGridSort = if (browseMode == "hub") "popular" else browseMode

    val gridCacheKey = remember(platform.id) { "platform_grid_${platform.id}" }
    val currentGridFilterKey = "$selectedMediaType|${selectedGenreId.orEmpty()}|$effectiveGridSort"
    val initialGridCache = remember(gridCacheKey) {
        ScreenSessionCache.getPagedMedia(gridCacheKey)?.takeIf {
            it.filterKey == currentGridFilterKey && it.items.isNotEmpty()
        }
    }
    var gridItems by remember(platform.id) { mutableStateOf<List<MediaItem>>(initialGridCache?.items.orEmpty()) }
    var gridPage by remember(platform.id) { mutableIntStateOf(initialGridCache?.page ?: 1) }
    var gridCanLoadMore by remember(platform.id) { mutableStateOf(initialGridCache?.canLoadMore ?: false) }
    var isGridLoading by remember(platform.id) { mutableStateOf(false) }
    var isGridLoadingMore by remember(platform.id) { mutableStateOf(false) }
    var gridError by remember(platform.id) { mutableStateOf<String?>(null) }

    val gridState = rememberLazyGridState()
    val initialFocusRequester = remember { FocusRequester() }
    val targetGridCardFocus = remember(platform.id) { FocusRequester() }
    var hasRequestedInitialFocus by remember(platform.id) { mutableStateOf(false) }
    var hasRestoredGridCardFocus by remember(platform.id) { mutableStateOf(false) }
    val gridFocusGuard = remember(platform.id) { PendingFocusRestoreGuard(lastFocusedGridKey) }

    // Persistent hub showcase stage state across DetailScreen navigation
    var hubActiveRow by rememberSaveable(platform.id, selectedMediaType) { mutableIntStateOf(0) }
    var hubIsHeroActive by rememberSaveable(platform.id, selectedMediaType) { mutableStateOf(true) }
    var isGenreDrawerOpen by remember(platform.id) { mutableStateOf(false) }
    val rowSelectedCols = rememberSaveable(
        platform.id,
        selectedMediaType,
        saver = listSaver(
            save = { map -> map.entries.flatMap { listOf(it.key, it.value.toString()) } },
            restore = { list ->
                mutableStateMapOf<String, Int>().apply {
                    var i = 0
                    while (i + 1 < list.size) {
                        val key = list[i]
                        val v = list[i + 1].toIntOrNull()
                        if (v != null) put(key, v)
                        i += 2
                    }
                }
            }
        )
    ) { mutableStateMapOf<String, Int>() }

    LaunchedEffect(platform.id) {
        val logos = tmdb.fetchWatchProviderLogos()
        providerLogoUrl = logos[platform.primaryProviderId]
        resolvedRegion = tmdb.resolveWatchRegionForPlatform(platform)
    }

    LaunchedEffect(isRouteActive, hasRequestedInitialFocus, isGridMode) {
        if (!isRouteActive) {
            hasRequestedInitialFocus = false
            return@LaunchedEffect
        }
        if (!hasRequestedInitialFocus && isGridMode && lastFocusedGridKey == null) {
            val focused = requestFocusWithRetry(
                focusRequester = initialFocusRequester,
                maxAttempts = 12,
                isStillValid = { isRouteActive && isGridMode && lastFocusedGridKey == null }
            )
            if (focused) {
                hasRequestedInitialFocus = true
            }
        }
    }

    // Load Hub curated rows when in Hub mode (or on media type change)
    LaunchedEffect(platform.id, selectedMediaType, retryNonce) {
        if (retryNonce == 0) {
            val sessionCached = ScreenSessionCache.getPlatformHub(hubCacheKey)
            if (sessionCached != null) {
                hubFeed = sessionCached.feed
                hubRows = sessionCached.rows
                resolvedRegion = sessionCached.region
                isHubLoading = false
                hubError = null
                return@LaunchedEffect
            }
            val cached = tmdb.cachedStreamingPlatformHub(platform.id, selectedMediaType)
            if (cached != null) {
                hubFeed = cached
                hubRows = cached.rows
                resolvedRegion = cached.region
                ScreenSessionCache.putPlatformHub(
                    hubCacheKey,
                    PlatformHubSessionSnapshot(feed = cached, rows = cached.rows, region = cached.region)
                )
                isHubLoading = false
                hubError = null
                return@LaunchedEffect
            }
        }
        isHubLoading = true
        hubError = null
        loadingRowIds.clear()
        try {
            val loaded = tmdb.fetchStreamingPlatformHub(platform = platform, mediaType = selectedMediaType)
            hubFeed = loaded
            hubRows = loaded.rows
            resolvedRegion = loaded.region
            ScreenSessionCache.putPlatformHub(
                hubCacheKey,
                PlatformHubSessionSnapshot(feed = loaded, rows = loaded.rows, region = loaded.region)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            hubError = e.localizedMessage ?: "Failed to load ${platform.name} catalogue."
        }
        isHubLoading = false
    }

    // Load Filtered / Full Catalogue infinite grid when Genre or Sort mode is active
    LaunchedEffect(platform.id, isGridMode, selectedMediaType, selectedGenreId, effectiveGridSort, retryNonce) {
        if (!isGridMode) return@LaunchedEffect
        val filterKey = "$selectedMediaType|${selectedGenreId.orEmpty()}|$effectiveGridSort"
        val filterChanged = lastLoadedGridFilterKey.isNotEmpty() && lastLoadedGridFilterKey != filterKey
        lastLoadedGridFilterKey = filterKey
        if (filterChanged) {
            lastFocusedGridKey = null
            gridFocusGuard.markRestored()
        }

        val cached = if (retryNonce == 0 && !filterChanged) {
            ScreenSessionCache.getPagedMedia(gridCacheKey)?.takeIf {
                it.filterKey == filterKey && it.items.isNotEmpty()
            }
        } else {
            null
        }
        if (cached != null) {
            gridItems = cached.items.distinctBy { "${it.mediaType ?: "m"}_${it.id}" }
            gridPage = cached.page
            gridCanLoadMore = cached.canLoadMore
            gridError = null
            isGridLoading = false
            isGridLoadingMore = false
            return@LaunchedEffect
        }

        isGridLoading = true
        isGridLoadingMore = false
        gridError = null
        gridPage = 1
        try {
            val region = tmdb.resolveWatchRegionForPlatform(platform)
            resolvedRegion = region
            val paged = tmdb.discoverPaged(
                mediaType = selectedMediaType,
                movieGenreIds = selectedGenre?.movieGenreId,
                tvGenreIds = selectedGenre?.tvGenreId,
                sortMode = effectiveGridSort,
                page = 1,
                watchProviderIds = platform.providerIds,
                watchRegion = region,
                monetizationTypes = platform.monetizationTypes
            )
            val uniqueItems = paged.items.distinctBy { "${it.mediaType ?: "m"}_${it.id}" }
            gridItems = uniqueItems
            gridPage = paged.page
            gridCanLoadMore = paged.hasMore
            ScreenSessionCache.putPagedMedia(
                gridCacheKey,
                PagedMediaSnapshot(
                    filterKey = filterKey,
                    items = uniqueItems,
                    page = paged.page,
                    canLoadMore = paged.hasMore
                )
            )
            if (filterChanged && gridState.firstVisibleItemIndex > 0) {
                gridState.scrollToItem(0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            gridItems = emptyList()
            gridCanLoadMore = false
            gridError = e.localizedMessage ?: "Unable to load filtered titles."
        }
        isGridLoading = false
    }

    LaunchedEffect(isRouteActive, isGridMode, isGridLoading, gridItems.size) {
        if (!isRouteActive) {
            hasRestoredGridCardFocus = false
            return@LaunchedEffect
        }
        if (!isGridMode || isGridLoading || hasRestoredGridCardFocus || gridItems.isEmpty()) {
            return@LaunchedEffect
        }
        val targetKey = lastFocusedGridKey ?: return@LaunchedEffect
        val targetIdx = gridItems.indexOfFirst { item ->
            val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
            "${typeKey}_${item.id}" == targetKey
        }
        if (targetIdx >= 0) {
            gridFocusGuard.arm(targetKey)
            gridState.scrollIfNeededForFocus(targetIdx + 1)
            val focused = requestFocusWithRetry(
                focusRequester = targetGridCardFocus,
                isStillValid = { isRouteActive && isGridMode }
            )
            if (focused) {
                hasRestoredGridCardFocus = true
                hasRequestedInitialFocus = true
            }
            gridFocusGuard.markRestored()
        }
    }

    fun loadMoreGridPage() {
        if (!isGridMode || isGridLoading || isGridLoadingMore || !gridCanLoadMore) return
        val nextPage = gridPage + 1
        val typeSnap = selectedMediaType
        val genreSnap = selectedGenre
        val sortSnap = effectiveGridSort
        val regionSnap = resolvedRegion
        val filterSnap = "$typeSnap|${genreSnap?.id.orEmpty()}|$sortSnap"
        isGridLoadingMore = true
        scope.launch {
            try {
                val paged = tmdb.discoverPaged(
                    mediaType = typeSnap,
                    movieGenreIds = genreSnap?.movieGenreId,
                    tvGenreIds = genreSnap?.tvGenreId,
                    sortMode = sortSnap,
                    page = nextPage,
                    watchProviderIds = platform.providerIds,
                    watchRegion = regionSnap,
                    monetizationTypes = platform.monetizationTypes
                )
                if (selectedMediaType == typeSnap && selectedGenreId == genreSnap?.id && effectiveGridSort == sortSnap) {
                    val existingKeys = gridItems.mapTo(HashSet(gridItems.size)) { "${it.mediaType ?: "m"}:${it.id}" }
                    val uniqueMore = paged.items.filter { existingKeys.add("${it.mediaType ?: "m"}:${it.id}") }
                    val updatedItems = if (uniqueMore.isNotEmpty()) gridItems + uniqueMore else gridItems
                    gridItems = updatedItems
                    gridPage = paged.page
                    val updatedCanLoadMore = paged.hasMore && uniqueMore.isNotEmpty()
                    gridCanLoadMore = updatedCanLoadMore
                    ScreenSessionCache.putPagedMedia(
                        gridCacheKey,
                        PagedMediaSnapshot(
                            filterKey = filterSnap,
                            items = updatedItems,
                            page = paged.page,
                            canLoadMore = updatedCanLoadMore
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                gridCanLoadMore = false
            } finally {
                isGridLoadingMore = false
            }
        }
    }

    // Automatic vertical infinite scroll + lookahead poster prefetching in Filtered Grid mode
    LaunchedEffect(gridState, isGridMode, gridItems, gridCanLoadMore, isGridLoading, isGridLoadingMore) {
        if (!isGridMode || isGridLoading || gridItems.isEmpty()) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalCount) ->
                if (lastVisible >= 1) {
                    prefetchPosterCards(context, gridItems, lastVisible, count = 8)
                }
                if (gridCanLoadMore && !isGridLoadingMore && totalCount > 1 && lastVisible >= (totalCount - 8).coerceAtLeast(1)) {
                    loadMoreGridPage()
                }
            }
    }

    // Automatic horizontal infinite scroll for any curated row in Hub mode
    fun loadMoreHubRow(rowId: String) {
        if (loadingRowIds[rowId] == true) return
        val targetRow = hubRows.firstOrNull { it.spec.id == rowId } ?: return
        if (!targetRow.canLoadMore) return
        val nextPage = targetRow.currentPage + 1
        val typeSnap = selectedMediaType
        val regionSnap = resolvedRegion
        loadingRowIds[rowId] = true
        scope.launch {
            try {
                val paged = tmdb.fetchStreamingPlatformRowPage(
                    platform = platform,
                    spec = targetRow.spec,
                    mediaType = typeSnap,
                    region = regionSnap,
                    page = nextPage
                )
                if (selectedMediaType == typeSnap) {
                    val updatedRows = hubRows.map { row ->
                        if (row.spec.id != rowId) {
                            row
                        } else {
                            val existingKeys = row.items.mapTo(HashSet(row.items.size)) {
                                "${it.resolvedMediaType.rawValue}:${it.id}"
                            }
                            val uniqueMore = paged.items.filter {
                                existingKeys.add("${it.resolvedMediaType.rawValue}:${it.id}")
                            }
                            row.copy(
                                items = if (uniqueMore.isNotEmpty()) row.items + uniqueMore else row.items,
                                currentPage = paged.page,
                                canLoadMore = paged.hasMore && uniqueMore.isNotEmpty()
                            )
                        }
                    }
                    hubRows = updatedRows
                    val currentFeed = hubFeed
                    if (currentFeed != null) {
                        ScreenSessionCache.putPlatformHub(
                            "platform_hub_${platform.id}_$typeSnap",
                            PlatformHubSessionSnapshot(
                                feed = currentFeed,
                                rows = updatedRows,
                                region = regionSnap
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                hubRows = hubRows.map { row ->
                    if (row.spec.id == rowId) row.copy(canLoadMore = false) else row
                }
            } finally {
                loadingRowIds[rowId] = false
            }
        }
    }

    val accentColor = Color(platform.accentHex)
    val darkTint = Color(platform.darkSurfaceHex)
    val hasActiveFilter = selectedMediaType != "all" || selectedGenreId != null || browseMode != "hub"
    val heroTrailerRepo = app.trailerRepository
    val heroRowSeeds = remember(hubRows) {
        hubRows.take(3).map { it.items.take(8) }
    }
    val heroItems = remember(platform.id, selectedMediaType, heroRowSeeds) {
        HeroSelectionHelper.selectPlatformHeroItems(
            platformId = platform.id,
            mediaType = selectedMediaType,
            rowItemGroups = heroRowSeeds
        )
    }
    var platformHeroIndex by rememberSaveable(platform.id, selectedMediaType) { mutableIntStateOf(0) }
    var platformHeroResetNonce by remember { mutableIntStateOf(0) }
    val safePlatformHeroIndex = if (heroItems.isEmpty()) 0 else platformHeroIndex.coerceIn(0, heroItems.lastIndex)
    val spotlightItem = heroItems.getOrNull(safePlatformHeroIndex)
    val platformHeroAutoRotateRunning = isRouteActive && !isGridMode && hubIsHeroActive && heroItems.size > 1
    val platformHeroResetKey = Triple(safePlatformHeroIndex, platformHeroResetNonce, selectedMediaType)

    rememberHeroAutoRotate(
        isRunning = platformHeroAutoRotateRunning,
        intervalMs = 9000L,
        resetKey = platformHeroResetKey,
        onElapsed = {
            if (heroItems.size > 1) {
                platformHeroResetNonce++
                platformHeroIndex = (safePlatformHeroIndex + 1) % heroItems.size
            }
        }
    )

    val headerGradient = remember(platform.id) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to darkTint.copy(alpha = 0.85f),
                0.32f to CineObsidian,
                1.0f to CineObsidian
            )
        )
    }

    BackHandler(enabled = isRouteActive) {
        when {
            isGenreDrawerOpen -> isGenreDrawerOpen = false
            !isGridMode && hubRows.isNotEmpty() && !hubIsHeroActive -> {
                hubIsHeroActive = true
                hubActiveRow = 0
            }
            else -> onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(headerGradient)
    ) {
        if (!isGridMode) {
            val hasShowcase = spotlightItem != null && hubRows.isNotEmpty()
            if (hasShowcase && spotlightItem != null) {
                PlatformShowcaseStage(
                    platform = platform,
                    logoUrl = providerLogoUrl,
                    accentColor = accentColor,
                    darkTint = darkTint,
                    heroItems = heroItems,
                    heroIndex = safePlatformHeroIndex,
                    isHeroAutoRotateRunning = platformHeroAutoRotateRunning,
                    heroAutoRotateResetKey = platformHeroResetKey,
                    onHeroInteract = { platformHeroResetNonce++ },
                    onSelectHeroIndex = {
                        platformHeroResetNonce++
                        platformHeroIndex = it
                    },
                    hubRows = hubRows,
                    selectedMediaType = selectedMediaType,
                    selectedGenreId = selectedGenreId,
                    hasActiveFilter = hasActiveFilter,
                    isGenreDrawerOpen = isGenreDrawerOpen,
                    isRouteActive = isRouteActive,
                    autoplayPreviews = autoplayPreviews,
                    networkConnected = networkConnected,
                    activeRow = hubActiveRow,
                    onActiveRowChange = { hubActiveRow = it },
                    isHeroActive = hubIsHeroActive,
                    onHeroActiveChange = { hubIsHeroActive = it },
                    rowSelectedCols = rowSelectedCols,
                    entries = entries,
                    progressByKey = progressByKey,
                    loadingRowIds = loadingRowIds,
                    heroTrailerRepo = heroTrailerRepo,
                    trailerPlayerHolder = trailerPlayerHolder,
                    hPad = hPad,
                    onBack = onBack,
                    onSelectMediaType = {
                        isGenreDrawerOpen = false
                        selectedMediaType = it
                        hubActiveRow = 0
                        hubIsHeroActive = true
                    },
                    onToggleGenreDrawer = { isGenreDrawerOpen = !isGenreDrawerOpen },
                    onSelectGenre = { genreId ->
                        isGenreDrawerOpen = false
                        selectedGenreId = genreId
                    },
                    onOpenExplore = {
                        isGenreDrawerOpen = false
                        browseMode = "popular"
                    },
                    onResetFilters = {
                        isGenreDrawerOpen = false
                        selectedMediaType = "all"
                        selectedGenreId = null
                        browseMode = "hub"
                        hubActiveRow = 0
                        hubIsHeroActive = true
                    },
                    onLoadMoreRow = { loadMoreHubRow(it) },
                    onToggleWatchlist = { store.toggleWatchlist(it) },
                    onOpenDetail = onOpenDetail,
                    onOpenWatch = onOpenWatch
                )
            } else {
                // Loading / Error / Empty state with floating top bar intact
                LaunchedEffect(isRouteActive) {
                    if (isRouteActive) {
                        requestFocusWithRetry(
                            focusRequester = initialFocusRequester,
                            maxAttempts = 8,
                            isStillValid = { isRouteActive && !isGridMode }
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp, bottom = viewport.verticalPadding)
                ) {
                    PlatformShowcaseTopBar(
                        platform = platform,
                        logoUrl = providerLogoUrl,
                        accentColor = accentColor,
                        selectedMediaType = selectedMediaType,
                        hasActiveFilter = hasActiveFilter,
                        isGenreDrawerOpen = isGenreDrawerOpen,
                        topBarFocusRequester = initialFocusRequester,
                        onBack = onBack,
                        onSelectMediaType = { selectedMediaType = it },
                        onToggleGenreDrawer = { isGenreDrawerOpen = !isGenreDrawerOpen },
                        onOpenExplore = { browseMode = "popular" },
                        onResetFilters = {
                            selectedMediaType = "all"
                            selectedGenreId = null
                            browseMode = "hub"
                        },
                        onMoveDown = null,
                        modifier = Modifier.padding(horizontal = hPad)
                    )

                    when {
                        isHubLoading && hubRows.isEmpty() -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                CircularProgressIndicator(color = accentColor, strokeWidth = 3.dp)
                            }
                        }

                        hubError != null && hubRows.isEmpty() -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                PlatformStateMessage(
                                    message = hubError.orEmpty(),
                                    actionLabel = "Retry",
                                    onAction = { retryNonce++ }
                                )
                            }
                        }

                        else -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                PlatformStateMessage(
                                    message = "No titles available on ${platform.name} for this selection.",
                                    actionLabel = if (hasActiveFilter) "Reset Filters" else "Retry",
                                    onAction = {
                                        if (hasActiveFilter) {
                                            selectedMediaType = "all"
                                            selectedGenreId = null
                                            browseMode = "hub"
                                        } else {
                                            retryNonce++
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Filtered / Browse-All Infinite-Scroll Poster Grid
            val platformShimmerPhase = if (isGridLoading) rememberCineShimmerPhase() else null
            ProvideTVStableScroll {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
                    contentPadding = PaddingValues(
                        start = hPad,
                        end = hPad,
                        top = 18.dp,
                        bottom = viewport.verticalPadding + 16.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
                    verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing + 2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer()
                ) {
                item(
                    key = "platform_grid_header",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "platform_header"
                ) {
                    PlatformHeaderAndFilters(
                        platform = platform,
                        logoUrl = providerLogoUrl,
                        accentColor = accentColor,
                        selectedMediaType = selectedMediaType,
                        selectedGenreId = selectedGenreId,
                        browseMode = browseMode,
                        hasActiveFilter = hasActiveFilter,
                        hPad = 0.dp,
                        initialFocusRequester = initialFocusRequester,
                        onBack = onBack,
                        onSelectMediaType = { selectedMediaType = it },
                        onSelectBrowseMode = { browseMode = it },
                        onSelectGenre = { genreId ->
                            selectedGenreId = if (selectedGenreId == genreId) null else genreId
                        },
                        onResetFilters = {
                            selectedMediaType = "all"
                            selectedGenreId = null
                            browseMode = "hub"
                        }
                    )
                }

                when {
                    isGridLoading -> {
                        items(
                            count = 12,
                            key = { "platform_grid_skeleton_$it" },
                            contentType = { "skeleton" }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .cineShimmer(
                                        phaseProvider = { platformShimmerPhase?.value ?: 0f },
                                        baseColor = CineCard
                                    )
                                    .border(1.dp, CineBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            )
                        }
                    }

                    gridError != null -> {
                        item(
                            key = "platform_grid_error",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "state"
                        ) {
                            PlatformStateMessage(
                                message = gridError.orEmpty(),
                                actionLabel = "Retry",
                                onAction = { retryNonce++ }
                            )
                        }
                    }

                    gridItems.isEmpty() -> {
                        item(
                            key = "platform_grid_empty",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "state"
                        ) {
                            PlatformStateMessage(
                                message = "No matching titles found on ${platform.name}.",
                                actionLabel = "Back to ${platform.name} Hub",
                                onAction = {
                                    selectedMediaType = "all"
                                    selectedGenreId = null
                                    browseMode = "hub"
                                }
                            )
                        }
                    }

                    else -> {
                        itemsIndexed(
                            items = gridItems,
                            key = { _, it -> "pgrid_${platform.id}_${it.mediaType ?: "m"}_${it.id}" },
                            contentType = { _, _ -> "poster_card" }
                        ) { _, item ->
                            val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                            val gridFocusKey = "${typeKey}_${item.id}"
                            MoviePosterCardTV(
                                item = item,
                                cardKey = "pgrid_${platform.id}_${typeKey}_${item.id}",
                                accentColor = accentColor,
                                focusRequester = if (gridFocusKey == lastFocusedGridKey) targetGridCardFocus else null,
                                surfaceModifier = Modifier.onFocusChanged {
                                    if (it.hasFocus && gridFocusGuard.shouldRecordFocus(gridFocusKey)) {
                                        liveFocusedGridKey[0] = gridFocusKey
                                    }
                                },
                                libraryEntry = entries["$typeKey:${item.id}"],
                                progressItem = progressByKey["$typeKey:${item.id}"],
                                onClick = {
                                    liveFocusedGridKey[0] = gridFocusKey
                                    lastFocusedGridKey = gridFocusKey
                                    gridFocusGuard.markRestored()
                                    onOpenDetail(item)
                                }
                            )
                        }

                        if (isGridLoadingMore) {
                            item(
                                key = "platform_grid_loading_more",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "footer"
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = accentColor,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun PlatformBrandBar(
    platform: StreamingPlatform,
    logoUrl: String?,
    accentColor: Color,
    hasActiveFilter: Boolean,
    backFocusRequester: FocusRequester? = null,
    showTagline: Boolean = true,
    onBack: () -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(160, 160)
                .scale(Scale.FIT)
                .build()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        CineTVIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            size = if (showTagline) 44.dp else 40.dp,
            onClick = onBack,
            modifier = if (backFocusRequester != null) Modifier.focusRequester(backFocusRequester) else Modifier
        )

        val badgeSize = if (showTagline) 44.dp else 36.dp
        val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
        if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
            Image(
                painter = logoPainter,
                contentDescription = platform.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(badgeSize)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(badgeSize)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.22f))
                    .border(1.5.dp, accentColor.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
            ) {
                Text(
                    text = platform.shortBadge,
                    color = Color.White,
                    fontSize = if (platform.shortBadge.length <= 2) 15.sp else 12.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = platform.name,
                    color = Color.White,
                    fontSize = if (showTagline) 26.sp else 21.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor.copy(alpha = 0.20f))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "STREAMING HUB",
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        maxLines = 1
                    )
                }
            }
            if (showTagline) {
                Text(
                    text = platform.tagline,
                    color = CineTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (hasActiveFilter) {
            CineTVButton(
                text = "Reset",
                onClick = onResetFilters
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlatformHeaderAndFilters(
    platform: StreamingPlatform,
    logoUrl: String?,
    accentColor: Color,
    selectedMediaType: String,
    selectedGenreId: String?,
    browseMode: String,
    hasActiveFilter: Boolean,
    hPad: Dp,
    initialFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onSelectMediaType: (String) -> Unit,
    onSelectBrowseMode: (String) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onResetFilters: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = hPad)
    ) {
        PlatformBrandBar(
            platform = platform,
            logoUrl = logoUrl,
            accentColor = accentColor,
            hasActiveFilter = hasActiveFilter,
            showTagline = true,
            onBack = onBack,
            onResetFilters = onResetFilters
        )

        // Row 1: Media Type (All / Movies / TV Shows) + View/Sort Mode (Hub / Popular / New / Top Rated)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.focusRestorer()
        ) {
            items(platformMediaTypeFilters, key = { "ptype_${it.first}" }) { (id, label) ->
                CineChip(
                    text = label,
                    isSelected = selectedMediaType == id,
                    accentColor = accentColor,
                    onClick = { onSelectMediaType(id) },
                    modifier = if (id == "all") Modifier.focusRequester(initialFocusRequester) else Modifier
                )
            }
            item(key = "pmode_divider") {
                Text(
                    text = "•",
                    color = CineTextSecondary.copy(alpha = 0.55f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            items(platformBrowseModes, key = { "pmode_${it.first}" }) { (id, label) ->
                val isSelected = if (id == "hub") {
                    browseMode == "hub" && selectedGenreId == null
                } else {
                    browseMode == id
                }
                CineChip(
                    text = label,
                    isSelected = isSelected,
                    accentColor = accentColor,
                    onClick = {
                        if (id == "hub") {
                            onSelectGenre(null)
                        }
                        onSelectBrowseMode(id)
                    }
                )
            }
        }

        // Row 2: Genre Filters
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .focusRestorer()
            ) {
                item(key = "pgenre_all") {
                    CineChip(
                        text = "All Genres",
                        isSelected = selectedGenreId == null,
                        accentColor = accentColor,
                        onClick = { onSelectGenre(null) }
                    )
                }
                items(StreamingPlatformCatalog.genres, key = { "pgenre_${it.id}" }) { genre ->
                    CineChip(
                        text = genre.label,
                        isSelected = selectedGenreId == genre.id,
                        accentColor = accentColor,
                        onClick = { onSelectGenre(genre.id) }
                    )
                }
            }
        }
    }
}



@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlatformShowcaseStage(
    platform: StreamingPlatform,
    logoUrl: String?,
    accentColor: Color,
    darkTint: Color,
    heroItems: List<MediaItem>,
    heroIndex: Int,
    isHeroAutoRotateRunning: Boolean,
    heroAutoRotateResetKey: Any?,
    onHeroInteract: () -> Unit,
    onSelectHeroIndex: (Int) -> Unit,
    hubRows: List<StreamingPlatformRow>,
    selectedMediaType: String,
    selectedGenreId: String?,
    hasActiveFilter: Boolean,
    isGenreDrawerOpen: Boolean,
    isRouteActive: Boolean,
    autoplayPreviews: Boolean,
    networkConnected: Boolean,
    activeRow: Int,
    onActiveRowChange: (Int) -> Unit,
    isHeroActive: Boolean,
    onHeroActiveChange: (Boolean) -> Unit,
    rowSelectedCols: MutableMap<String, Int>,
    entries: Map<String, com.cinevault.tv.model.LibraryEntry>,
    progressByKey: Map<String, PlaybackProgressItem>,
    loadingRowIds: Map<String, Boolean>,
    heroTrailerRepo: TrailerRepository,
    trailerPlayerHolder: TrailerPreviewPlayerHolder,
    hPad: Dp,
    onBack: () -> Unit,
    onSelectMediaType: (String) -> Unit,
    onToggleGenreDrawer: () -> Unit,
    onSelectGenre: (String?) -> Unit,
    onOpenExplore: () -> Unit,
    onResetFilters: () -> Unit,
    onLoadMoreRow: (String) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val density = LocalDensity.current
    val viewport = LocalTVViewport.current
    val stageFocusRequester = remember { FocusRequester() }
    val topBarFocusRequester = remember { FocusRequester() }
    val genresChipFocusRequester = remember { FocusRequester() }
    val genreBarFocusRequester = remember { FocusRequester() }
    var wasGenreDrawerOpen by remember { mutableStateOf(false) }
    var closeDrawerToStage by remember { mutableStateOf(false) }

    val homeRows = remember(hubRows, platform.id, selectedMediaType) {
        hubRows.map { r ->
            HomeRow(
                id = "plat_${platform.id}_${selectedMediaType}_${r.spec.id}",
                title = r.spec.title,
                items = r.items,
                isRanked = r.spec.isRanked,
                slotSlug = r.spec.id,
                canLoadMore = r.canLoadMore
            )
        }
    }

    var isStageFocused by remember { mutableStateOf(false) }
    var heroButtonIndex by rememberSaveable(platform.id) { mutableIntStateOf(0) } // 0 = Play, 1 = My List, 2 = Details
    val safeActiveRow = activeRow.coerceIn(0, homeRows.lastIndex)
    val safeHeroIndex = heroIndex.coerceIn(0, heroItems.lastIndex)
    val heroItem = heroItems[safeHeroIndex]
    val heroKey = "${heroItem.resolvedMediaType.rawValue}:${heroItem.id}"

    val vPosAnim = remember(platform.id, selectedMediaType) { Animatable(safeActiveRow.toFloat()) }
    var settledRowWindowCenter by remember(platform.id, selectedMediaType) { mutableIntStateOf(safeActiveRow) }
    val heroExpandAnim = remember(platform.id, selectedMediaType) { Animatable(if (isHeroActive) 1f else 0f) }

    LaunchedEffect(safeActiveRow, platform.id, selectedMediaType) {
        val target = safeActiveRow.toFloat()
        if (abs(vPosAnim.value - target) > 0.0005f) {
            vPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
            settledRowWindowCenter = safeActiveRow
        } else {
            settledRowWindowCenter = safeActiveRow
        }
    }

    LaunchedEffect(isHeroActive, platform.id, selectedMediaType) {
        val target = if (isHeroActive) 1f else 0f
        if (abs(heroExpandAnim.value - target) > 0.001f) {
            heroExpandAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
        }
    }

    LaunchedEffect(isRouteActive, platform.id) {
        if (isRouteActive && !isGenreDrawerOpen) {
            requestFocusWithRetry(
                focusRequester = stageFocusRequester,
                isStillValid = { isRouteActive && !isGenreDrawerOpen }
            )
        }
    }

    LaunchedEffect(isGenreDrawerOpen) {
        if (isGenreDrawerOpen) {
            wasGenreDrawerOpen = true
            closeDrawerToStage = false
            requestFocusWithRetry(
                focusRequester = genreBarFocusRequester,
                maxAttempts = 10,
                isStillValid = { isRouteActive && isGenreDrawerOpen }
            )
        } else if (wasGenreDrawerOpen) {
            wasGenreDrawerOpen = false
            val moveToStage = closeDrawerToStage
            closeDrawerToStage = false
            if (isRouteActive) {
                requestFocusWithRetry(
                    focusRequester = if (moveToStage) stageFocusRequester else genresChipFocusRequester,
                    maxAttempts = 10,
                    isStillValid = { isRouteActive && !isGenreDrawerOpen }
                )
            }
        }
    }

    val autoplayAllowed = remember(autoplayPreviews, isRouteActive, networkConnected) {
        TrailerRepository.canAutoplay(
            context = context,
            autoplaySettingEnabled = autoplayPreviews && isRouteActive,
            networkMonitor = app.networkMonitor,
            isScrollingFast = false,
            isHeroTrailerPlaying = false
        )
    }

    val activeRowObj = homeRows[safeActiveRow]
    val activeCol = (rowSelectedCols[activeRowObj.id] ?: 0)
        .coerceIn(0, (activeRowObj.items.lastIndex).coerceAtLeast(0))

    // Preload & trigger infinite scroll when browsing the active row
    LaunchedEffect(safeActiveRow, activeCol, activeRowObj.items.size, activeRowObj.canLoadMore, activeRowObj.slotSlug, loadingRowIds[activeRowObj.slotSlug]) {
        val slug = activeRowObj.slotSlug
        if (!isHeroActive && activeRowObj.items.isNotEmpty() && slug != null) {
            prefetchPosterCards(context, activeRowObj.items, activeCol + 1, count = 6)
            if (activeRowObj.canLoadMore &&
                loadingRowIds[slug] != true &&
                activeCol >= (activeRowObj.items.size - 5).coerceAtLeast(0)
            ) {
                onLoadMoreRow(slug)
            }
        }
    }

    val topScrimBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Black.copy(alpha = 0.80f),
                0.55f to Color.Black.copy(alpha = 0.36f),
                1.0f to Color.Transparent
            )
        )
    }
    val platformAmbientBrush = remember(platform.id) {
        Brush.radialGradient(
            colors = listOf(darkTint.copy(alpha = 0.72f), CineObsidian),
            radius = 1200f
        )
    }
    val stageBottomFadeBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                1.0f to CineObsidian
            )
        )
    }

    val isStageFocusedProvider = remember { { isStageFocused } }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .clipToBounds()
    ) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val isCompact = viewport.isCompactHeight || viewportHeight <= 480.dp
        val topBarH = if (isCompact) 52.dp else 60.dp

        // Exact HomeShowcaseContent.kt geometry so every row & expanded 16:9 card matches Home 1:1.
        val topPadding = topBarH + (if (isCompact) 20.dp else 30.dp)
        val heroCanvasHeight = (viewportHeight * 0.78f).coerceIn(290.dp, 640.dp)
        val heroRowStartY = (viewportHeight * 0.67f).coerceIn(248.dp, 500.dp)
        val heroShiftPx = with(density) { (heroRowStartY - topPadding).coerceAtLeast(0.dp).toPx() }
        val heroContentBottomInset = (heroCanvasHeight - heroRowStartY + if (isCompact) 14.dp else 20.dp).coerceAtLeast(18.dp)

        val cardHeight = (viewportHeight * 0.42f).coerceIn(148.dp, 260.dp)
        val expandedWidth = (cardHeight * (16f / 9f)).coerceAtMost(viewportWidth * 0.49f)
        val posterWidth = (cardHeight * 0.65f).coerceIn(98.dp, 174.dp)

        val viewportWInt = with(density) { viewportWidth.roundToPx() }.coerceAtLeast(1)
        val viewportHInt = with(density) { viewportHeight.roundToPx() }.coerceAtLeast(1)
        val topPadPx = with(density) { topPadding.toPx() }
        val collapsedRowHPx = with(density) { (SHOWCASE_ROW_TITLE_HEIGHT + cardHeight).toPx() }
        val metaHPx = with(density) { SHOWCASE_META_HEIGHT.toPx() }
        val rowSpacingPx = with(density) { SHOWCASE_ROW_SPACING.toPx() }
        val expandedRowHInt = (collapsedRowHPx + metaHPx).roundToInt().coerceAtLeast(1)

        val visibleRowRange by remember(homeRows.size) {
            derivedStateOf {
                val vp = vPosAnim.value
                val anchor = if (abs(vp - settledRowWindowCenter) >= 1.45f) {
                    vp.roundToInt()
                } else {
                    settledRowWindowCenter
                }
                val start = (anchor - 1).coerceIn(0, homeRows.lastIndex)
                val end = (anchor + 2).coerceIn(start, homeRows.lastIndex)
                start..end
            }
        }
        val showPlatformHeroBanner by remember(heroExpandAnim) {
            derivedStateOf { heroExpandAnim.value > 0.02f }
        }
        val visibleRowIndices = remember(visibleRowRange.first, visibleRowRange.last) {
            (visibleRowRange.first..visibleRowRange.last).toList()
        }
        val fixedRowConstraints = remember(viewportWInt, expandedRowHInt) {
            Constraints.fixed(viewportWInt, expandedRowHInt)
        }

        // 1. Subtle platform brand ambient wash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(platformAmbientBrush)
        )

        // 2. Full-bleed edge-to-edge Hero Canvas driven by heroExpandAnim (GPU fade + subtle lift)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroCanvasHeight)
                .graphicsLayer {
                    val he = heroExpandAnim.value.coerceIn(0f, 1f)
                    alpha = he
                    translationY = -(1f - he) * heroShiftPx * 0.45f
                }
        ) {
            if (showPlatformHeroBanner) {
                CinematicHeroBanner(
                    heroItems = heroItems,
                    heroIndex = safeHeroIndex,
                    eyebrowLabel = platform.name.uppercase(Locale.US),
                    progressItem = progressByKey[heroKey],
                    inWatchlist = entries[heroKey]?.isWatchlist == true,
                    trailerRepository = heroTrailerRepo,
                    focusedButtonIndex = heroButtonIndex,
                    isHeroFocused = isHeroActive && isStageFocused,
                    horizontalPadding = hPad,
                    topClearance = topBarH + 12.dp,
                    contentBottomInset = heroContentBottomInset,
                    isCompactHeight = isCompact,
                    allowNativeFocus = false,
                    isHeroExpanded = isHeroActive,
                    isAutoRotateRunning = isHeroAutoRotateRunning,
                    autoRotateDurationMs = 9000L,
                    autoRotateResetKey = heroAutoRotateResetKey,
                    onSelectHeroIndex = onSelectHeroIndex,
                    onClickPlay = {
                        onOpenWatch(heroItem.toWatchTarget(progressByKey[heroKey]))
                    },
                    onClickToggleWatchlist = { onToggleWatchlist(heroItem) },
                    onClickDetails = { onOpenDetail(heroItem) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 3. GPU-layered single focusable stage hosting Hero D-pad controls + exact Home ShowcaseRowTV rows
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(stageFocusRequester)
                .onFocusChanged { state ->
                    isStageFocused = state.hasFocus
                    if (!state.hasFocus) {
                        trailerPlayerHolder.stopAndDetachIf { key ->
                            key.startsWith("plat_${platform.id}_") ||
                                key.startsWith("poster_preview_pgrid_${platform.id}_")
                        }
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (isHeroActive) {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    onHeroInteract()
                                    if (heroButtonIndex > 0) {
                                        heroButtonIndex--
                                    } else if (heroItems.size > 1) {
                                        onSelectHeroIndex((safeHeroIndex - 1 + heroItems.size) % heroItems.size)
                                    }
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    onHeroInteract()
                                    if (heroButtonIndex < 2) {
                                        heroButtonIndex++
                                    } else if (heroItems.size > 1) {
                                        onSelectHeroIndex((safeHeroIndex + 1) % heroItems.size)
                                    }
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    runCatching { topBarFocusRequester.requestFocus() }
                                }
                                true
                            }
                            Key.DirectionDown -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    onHeroActiveChange(false)
                                    onActiveRowChange(0)
                                }
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                    when (heroButtonIndex) {
                                        0 -> onOpenWatch(heroItem.toWatchTarget(progressByKey[heroKey]))
                                        1 -> onToggleWatchlist(heroItem)
                                        else -> onOpenDetail(heroItem)
                                    }
                                }
                                true
                            }
                            else -> false
                        }
                    } else {
                        val row = homeRows[safeActiveRow]
                        val col = (rowSelectedCols[row.id] ?: 0)
                            .coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (event.type == KeyEventType.KeyDown && col > 0) {
                                    rowSelectedCols[row.id] = col - 1
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (event.type == KeyEventType.KeyDown && col < row.items.lastIndex) {
                                    rowSelectedCols[row.id] = col + 1
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    if (safeActiveRow > 0) {
                                        onActiveRowChange(safeActiveRow - 1)
                                    } else {
                                        trailerPlayerHolder.stopAndDetachIf { key ->
                                            key.startsWith("plat_${platform.id}_") ||
                                                key.startsWith("poster_preview_pgrid_${platform.id}_")
                                        }
                                        onHeroActiveChange(true)
                                    }
                                }
                                true
                            }
                            Key.DirectionDown -> {
                                if (event.type == KeyEventType.KeyDown && safeActiveRow < homeRows.lastIndex) {
                                    onActiveRowChange(safeActiveRow + 1)
                                }
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                    row.items.getOrNull(col)?.let { onOpenDetail(it) }
                                }
                                true
                            }
                            else -> false
                        }
                    }
                }
                .focusable()
        ) {
            Layout(
                content = {
                    for (rowIdx in visibleRowIndices) {
                        val row = homeRows[rowIdx]
                        key(row.id) {
                            val selectedCol = (rowSelectedCols[row.id] ?: 0)
                                .coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))
                            val isRowActive = !isHeroActive && rowIdx == safeActiveRow
                            val isAdjacentRow = if (isHeroActive) {
                                rowIdx == safeActiveRow
                            } else {
                                abs(rowIdx - safeActiveRow) == 1
                            }
                            val rowExpandProvider = remember(rowIdx, vPosAnim, heroExpandAnim) {
                                {
                                    (1f - abs(rowIdx - vPosAnim.value)).coerceIn(0f, 1f) *
                                        (1f - heroExpandAnim.value).coerceIn(0f, 1f)
                                }
                            }
                            val latestHomeRows by rememberUpdatedState(homeRows)
                            val latestSafeActiveRow by rememberUpdatedState(safeActiveRow)
                            val onTapPlatformRowCard: (Int) -> Unit = remember(row.id, rowIdx) {
                                { col: Int ->
                                    runCatching { stageFocusRequester.requestFocus() }
                                    onHeroActiveChange(false)
                                    val liveRow = latestHomeRows.getOrNull(rowIdx) ?: row
                                    val curCol = (rowSelectedCols[liveRow.id] ?: 0)
                                        .coerceIn(0, (liveRow.items.lastIndex).coerceAtLeast(0))
                                    if (rowIdx == latestSafeActiveRow && col == curCol) {
                                        liveRow.items.getOrNull(col)?.let { onOpenDetail(it) }
                                    } else {
                                        onActiveRowChange(rowIdx)
                                        rowSelectedCols[liveRow.id] = col
                                        val slug = liveRow.slotSlug
                                        if (slug != null && liveRow.canLoadMore && col >= (liveRow.items.lastIndex - 4).coerceAtLeast(0)) {
                                            onLoadMoreRow(slug)
                                        }
                                    }
                                    Unit
                                }
                            }
                            ShowcaseRowTV(
                                row = row,
                                isRowActive = isRowActive,
                                isAdjacentRow = isAdjacentRow,
                                rowExpandProvider = rowExpandProvider,
                                isContentFocusedProvider = isStageFocusedProvider,
                                isContentFocused = isStageFocused,
                                isRouteActive = isRouteActive,
                                selectedColIndex = selectedCol,
                                snapToken = 0,
                                horizontalPadding = hPad,
                                expandedWidth = expandedWidth,
                                posterWidth = posterWidth,
                                cardHeight = cardHeight,
                                progressByKey = progressByKey,
                                autoplayAllowed = autoplayAllowed,
                                trailerRepository = heroTrailerRepo,
                                trailerPlayerHolder = trailerPlayerHolder,
                                onTapCard = onTapPlatformRowCard
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { measurables, _ ->
                val placeables = ArrayList<Placeable>(measurables.size)
                for (i in measurables.indices) {
                    placeables.add(measurables[i].measure(fixedRowConstraints))
                }
                layout(viewportWInt, viewportHInt) {
                    val rowCount = homeRows.size
                    val lastRow = (rowCount - 1).coerceAtLeast(0)
                    for (i in placeables.indices) {
                        val rowIdx = visibleRowIndices[i]
                        placeables[i].placeRelativeWithLayer(x = 0, y = 0) {
                            if (rowCount == 0) return@placeRelativeWithLayer
                            val vp = vPosAnim.value
                            val heroExp = heroExpandAnim.value.coerceIn(0f, 1f)
                            val heroOffset = heroExp * heroShiftPx
                            val activeMetaH = metaHPx * (1f - heroExp)
                            val k0 = floor(vp).toInt().coerceIn(0, lastRow)
                            val k1 = (k0 + 1).coerceIn(0, lastRow)
                            var acc = 0f
                            var targetY = 0f
                            var camY0 = 0f
                            var camY1 = 0f
                            val maxK = maxOf(rowIdx, k1)
                            for (k in 0..maxK) {
                                if (k == rowIdx) targetY = acc
                                if (k == k0) camY0 = acc
                                if (k == k1) camY1 = acc
                                val rowFactor = (1f - abs(k - vp)).coerceIn(0f, 1f)
                                acc += collapsedRowHPx + activeMetaH * rowFactor + rowSpacingPx
                            }
                            val frac = (vp - k0).coerceIn(0f, 1f)
                            val camY = camY0 + (camY1 - camY0) * frac
                            translationY = topPadPx + heroOffset + (targetY - camY)
                        }
                    }
                }
            }

            // Soft 56dp bottom fade so peeking lower rows dissolve cleanly into obsidian.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(stageBottomFadeBrush)
            )
        }

        // 4. Floating Brand Top Bar + Collapsible Genre Ribbon
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topScrimBrush)
                    .padding(horizontal = hPad, vertical = if (isCompact) 8.dp else 12.dp)
            ) {
                PlatformShowcaseTopBar(
                    platform = platform,
                    logoUrl = logoUrl,
                    accentColor = accentColor,
                    selectedMediaType = selectedMediaType,
                    hasActiveFilter = hasActiveFilter,
                    isGenreDrawerOpen = isGenreDrawerOpen,
                    topBarFocusRequester = topBarFocusRequester,
                    genresChipFocusRequester = genresChipFocusRequester,
                    onBack = onBack,
                    onSelectMediaType = onSelectMediaType,
                    onToggleGenreDrawer = onToggleGenreDrawer,
                    onOpenExplore = onOpenExplore,
                    onResetFilters = onResetFilters,
                    onMoveDown = {
                        if (isGenreDrawerOpen) {
                            runCatching { genreBarFocusRequester.requestFocus() }
                        } else {
                            runCatching { stageFocusRequester.requestFocus() }
                        }
                    }
                )
            }

            AnimatedVisibility(
                visible = isGenreDrawerOpen,
                enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing))
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CineObsidian.copy(alpha = 0.94f))
                        .focusRestorer()
                        .onPreviewKeyEvent { event ->
                            when (event.key) {
                                Key.DirectionUp -> {
                                    if (event.type == KeyEventType.KeyDown) {
                                        runCatching { genresChipFocusRequester.requestFocus() }
                                    }
                                    true
                                }
                                Key.DirectionDown -> {
                                    if (event.type == KeyEventType.KeyDown) {
                                        closeDrawerToStage = true
                                        onToggleGenreDrawer()
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                ) {
                    item(key = "drawer_genre_all") {
                        CineChip(
                            text = "All Genres",
                            isSelected = selectedGenreId == null,
                            accentColor = accentColor,
                            onClick = { onSelectGenre(null) },
                            modifier = Modifier.focusRequester(genreBarFocusRequester)
                        )
                    }
                    items(StreamingPlatformCatalog.genres, key = { "drawer_genre_${it.id}" }) { genre ->
                        CineChip(
                            text = genre.label,
                            isSelected = selectedGenreId == genre.id,
                            accentColor = accentColor,
                            onClick = { onSelectGenre(genre.id) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlatformShowcaseTopBar(
    platform: StreamingPlatform,
    logoUrl: String?,
    accentColor: Color,
    selectedMediaType: String,
    hasActiveFilter: Boolean,
    isGenreDrawerOpen: Boolean,
    topBarFocusRequester: FocusRequester,
    genresChipFocusRequester: FocusRequester? = null,
    onBack: () -> Unit,
    onSelectMediaType: (String) -> Unit,
    onToggleGenreDrawer: () -> Unit,
    onOpenExplore: () -> Unit,
    onResetFilters: () -> Unit,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(160, 160)
                .scale(Scale.FIT)
                .build()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && onMoveDown != null) {
                    onMoveDown()
                    true
                } else {
                    false
                }
            }
    ) {
        CineTVIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            size = 38.dp,
            onClick = onBack
        )

        val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
        if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
            Image(
                painter = logoPainter,
                contentDescription = platform.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.24f))
                    .border(1.5.dp, accentColor.copy(alpha = 0.80f), RoundedCornerShape(8.dp))
            ) {
                Text(
                    text = platform.shortBadge,
                    color = Color.White,
                    fontSize = if (platform.shortBadge.length <= 2) 14.sp else 12.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }

        Text(
            text = platform.name,
            color = Color.White,
            fontSize = 20.sp,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.focusRestorer()
        ) {
            for ((id, label) in platformMediaTypeFilters) {
                CineChip(
                    text = label,
                    isSelected = selectedMediaType == id,
                    accentColor = accentColor,
                    onClick = { onSelectMediaType(id) },
                    modifier = if (id == "all") Modifier.focusRequester(topBarFocusRequester) else Modifier
                )
            }
            CineChip(
                text = if (isGenreDrawerOpen) "Genres ▴" else "Genres ▾",
                isSelected = isGenreDrawerOpen,
                accentColor = accentColor,
                onClick = onToggleGenreDrawer,
                modifier = if (genresChipFocusRequester != null) {
                    Modifier.focusRequester(genresChipFocusRequester)
                } else {
                    Modifier
                }
            )
            CineChip(
                text = "Explore",
                isSelected = false,
                accentColor = accentColor,
                onClick = onOpenExplore
            )
            if (hasActiveFilter) {
                CineTVButton(
                    text = "Reset",
                    onClick = onResetFilters
                )
            }
        }
    }
}

@Composable
private fun PlatformStateMessage(
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp, horizontal = 24.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = CineAccentRed,
            modifier = Modifier.size(38.dp)
        )
        Text(
            text = message,
            color = CineTextSecondary,
            fontSize = 15.sp
        )
        CineTVButton(
            text = actionLabel,
            isPrimary = true,
            onClick = onAction
        )
    }
}
