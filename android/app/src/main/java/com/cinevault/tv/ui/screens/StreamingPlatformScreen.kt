package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.LibraryEntry
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.PlatformGenreOption
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.StreamingPlatformCatalog
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.network.StreamingPlatformFeed
import com.cinevault.tv.network.StreamingPlatformRow
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.CinematicHeroBanner
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.components.SHOWCASE_SPRING
import com.cinevault.tv.ui.components.prefetchPosterCards
import com.cinevault.tv.ui.components.rememberHeroAutoRotate
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.LocalTVViewport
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

@Composable
fun StreamingPlatformScreen(
    platform: StreamingPlatform,
    initialMediaType: String = "all",
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit,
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
    val progressById = remember(continueWatching) { continueWatching.associateBy { it.tmdbId } }
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }

    var selectedMediaType by remember(platform.id, initialMediaType) {
        mutableStateOf(
            when (initialMediaType) {
                "movie", "tv" -> initialMediaType
                else -> "all"
            }
        )
    }
    var selectedGenreId by remember(platform.id) { mutableStateOf<String?>(null) }
    var browseMode by remember(platform.id) { mutableStateOf("hub") }
    var retryNonce by remember(platform.id) { mutableIntStateOf(0) }

    var providerLogoUrl by remember(platform.id) { mutableStateOf<String?>(null) }
    var resolvedRegion by remember(platform.id) { mutableStateOf(tmdb.defaultWatchRegion()) }

    // Hub mode state (curated Home-like horizontal rows)
    var hubFeed by remember(platform.id, selectedMediaType) {
        mutableStateOf<StreamingPlatformFeed?>(tmdb.cachedStreamingPlatformHub(platform.id, selectedMediaType))
    }
    var hubRows by remember(platform.id, selectedMediaType) {
        mutableStateOf<List<StreamingPlatformRow>>(hubFeed?.rows.orEmpty())
    }
    var isHubLoading by remember(platform.id, selectedMediaType) { mutableStateOf(hubFeed == null) }
    var hubError by remember(platform.id, selectedMediaType) { mutableStateOf<String?>(null) }
    val loadingRowIds = remember(platform.id, selectedMediaType) { mutableStateMapOf<String, Boolean>() }

    // Filtered / Explore-All infinite grid state
    val isGridMode = selectedGenreId != null || browseMode != "hub"
    val selectedGenre: PlatformGenreOption? = remember(selectedGenreId) {
        StreamingPlatformCatalog.genres.firstOrNull { it.id == selectedGenreId }
    }
    val effectiveGridSort = if (browseMode == "hub") "popular" else browseMode

    var gridItems by remember(platform.id) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var gridPage by remember(platform.id) { mutableIntStateOf(1) }
    var gridCanLoadMore by remember(platform.id) { mutableStateOf(false) }
    var isGridLoading by remember(platform.id) { mutableStateOf(false) }
    var isGridLoadingMore by remember(platform.id) { mutableStateOf(false) }
    var gridError by remember(platform.id) { mutableStateOf<String?>(null) }

    val gridState = rememberLazyGridState()
    val initialFocusRequester = remember { FocusRequester() }
    var hasRequestedInitialFocus by remember(platform.id) { mutableStateOf(false) }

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
        if (isRouteActive && !hasRequestedInitialFocus && isGridMode) {
            withFrameNanos { }
            if (runCatching { initialFocusRequester.requestFocus(); true }.getOrDefault(false)) {
                hasRequestedInitialFocus = true
            }
        }
    }

    // Load Hub curated rows when in Hub mode (or on media type change)
    LaunchedEffect(platform.id, selectedMediaType, retryNonce) {
        val cached = tmdb.cachedStreamingPlatformHub(platform.id, selectedMediaType)
        if (cached != null && retryNonce == 0) {
            hubFeed = cached
            hubRows = cached.rows
            resolvedRegion = cached.region
            isHubLoading = false
            hubError = null
            return@LaunchedEffect
        }
        isHubLoading = true
        hubError = null
        loadingRowIds.clear()
        try {
            val loaded = tmdb.fetchStreamingPlatformHub(platform = platform, mediaType = selectedMediaType)
            hubFeed = loaded
            hubRows = loaded.rows
            resolvedRegion = loaded.region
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
                monetizationTypes = "flatrate"
            )
            gridItems = paged.items
            gridPage = paged.page
            gridCanLoadMore = paged.hasMore
            if (gridState.firstVisibleItemIndex > 0) {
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

    fun loadMoreGridPage() {
        if (!isGridMode || isGridLoading || isGridLoadingMore || !gridCanLoadMore) return
        val nextPage = gridPage + 1
        val typeSnap = selectedMediaType
        val genreSnap = selectedGenre
        val sortSnap = effectiveGridSort
        val regionSnap = resolvedRegion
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
                    monetizationTypes = "flatrate"
                )
                if (selectedMediaType == typeSnap && selectedGenreId == genreSnap?.id && effectiveGridSort == sortSnap) {
                    val existingKeys = gridItems.mapTo(HashSet(gridItems.size)) { "${it.mediaType ?: "m"}:${it.id}" }
                    val uniqueMore = paged.items.filter { existingKeys.add("${it.mediaType ?: "m"}:${it.id}") }
                    if (uniqueMore.isNotEmpty()) {
                        gridItems = gridItems + uniqueMore
                    }
                    gridPage = paged.page
                    gridCanLoadMore = paged.hasMore && uniqueMore.isNotEmpty()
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
                    hubRows = hubRows.map { row ->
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
    val heroTrailerRepo = remember(tmdb) { TrailerRepository(tmdb) }
    val heroItems = remember(hubRows) {
        hubRows
            .flatMap { it.items }
            .distinctBy { "${it.resolvedMediaType.rawValue}:${it.id}" }
            .filter { !it.backdropURL.isNullOrBlank() || !it.posterURL.isNullOrBlank() }
            .take(6)
    }
    var platformHeroIndex by remember(platform.id, selectedMediaType) { mutableIntStateOf(0) }
    val safePlatformHeroIndex = if (heroItems.isEmpty()) 0 else platformHeroIndex.coerceIn(0, heroItems.lastIndex)
    val spotlightItem = heroItems.getOrNull(safePlatformHeroIndex)

    rememberHeroAutoRotate(
        isRunning = isRouteActive && !isGridMode && heroItems.size > 1,
        intervalMs = 7000L,
        resetKey = Pair(safePlatformHeroIndex, selectedMediaType),
        onElapsed = {
            if (heroItems.size > 1) {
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
                    onSelectHeroIndex = { platformHeroIndex = it },
                    hubRows = hubRows,
                    selectedMediaType = selectedMediaType,
                    selectedGenreId = selectedGenreId,
                    hasActiveFilter = hasActiveFilter,
                    isGenreDrawerOpen = isGenreDrawerOpen,
                    isRouteActive = isRouteActive,
                    activeRow = hubActiveRow,
                    onActiveRowChange = { hubActiveRow = it },
                    isHeroActive = hubIsHeroActive,
                    onHeroActiveChange = { hubIsHeroActive = it },
                    rowSelectedCols = rowSelectedCols,
                    entries = entries,
                    progressById = progressById,
                    progressByKey = progressByKey,
                    loadingRowIds = loadingRowIds,
                    heroTrailerRepo = heroTrailerRepo,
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
                        withFrameNanos { }
                        runCatching { initialFocusRequester.requestFocus() }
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
                modifier = Modifier.fillMaxSize()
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
                                    .background(CineCard)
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
                        items(
                            items = gridItems,
                            key = { "pgrid_${platform.id}_${it.mediaType ?: "m"}_${it.id}" },
                            contentType = { "poster_card" }
                        ) { item ->
                            val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                            MoviePosterCardTV(
                                item = item,
                                cardKey = "pgrid_${platform.id}_${typeKey}_${item.id}",
                                accentColor = accentColor,
                                libraryEntry = entries["$typeKey:${item.id}"],
                                progressItem = progressById[item.id],
                                onClick = { onOpenDetail(item) }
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
            contentPadding = PaddingValues(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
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
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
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



@Composable
private fun PlatformShowcaseStage(
    platform: StreamingPlatform,
    logoUrl: String?,
    accentColor: Color,
    darkTint: Color,
    heroItems: List<MediaItem>,
    heroIndex: Int,
    onSelectHeroIndex: (Int) -> Unit,
    hubRows: List<StreamingPlatformRow>,
    selectedMediaType: String,
    selectedGenreId: String?,
    hasActiveFilter: Boolean,
    isGenreDrawerOpen: Boolean,
    isRouteActive: Boolean,
    activeRow: Int,
    onActiveRowChange: (Int) -> Unit,
    isHeroActive: Boolean,
    onHeroActiveChange: (Boolean) -> Unit,
    rowSelectedCols: MutableMap<String, Int>,
    entries: Map<String, LibraryEntry>,
    progressById: Map<Int, PlaybackProgressItem>,
    progressByKey: Map<String, PlaybackProgressItem>,
    loadingRowIds: Map<String, Boolean>,
    heroTrailerRepo: TrailerRepository,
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
    val density = LocalDensity.current
    val viewport = LocalTVViewport.current
    val stageFocusRequester = remember { FocusRequester() }
    val topBarFocusRequester = remember { FocusRequester() }
    val genreBarFocusRequester = remember { FocusRequester() }

    var isStageFocused by remember { mutableStateOf(false) }
    var heroButtonIndex by remember(platform.id) { mutableIntStateOf(0) } // 0 = Play, 1 = My List, 2 = Details
    val safeActiveRow = activeRow.coerceIn(0, hubRows.lastIndex)
    val safeHeroIndex = heroIndex.coerceIn(0, heroItems.lastIndex)
    val heroItem = heroItems[safeHeroIndex]
    val heroKey = "${heroItem.resolvedMediaType.rawValue}:${heroItem.id}"

    val vPosAnim = remember(platform.id, selectedMediaType) { Animatable(safeActiveRow.toFloat()) }
    val heroExpandAnim = remember(platform.id, selectedMediaType) { Animatable(if (isHeroActive) 1f else 0f) }

    LaunchedEffect(safeActiveRow, platform.id, selectedMediaType) {
        val target = safeActiveRow.toFloat()
        if (abs(vPosAnim.value - target) > 0.0005f) {
            vPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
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
            withFrameNanos { }
            runCatching { stageFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(isGenreDrawerOpen) {
        if (isGenreDrawerOpen) {
            withFrameNanos { }
            runCatching { genreBarFocusRequester.requestFocus() }
        } else if (isRouteActive) {
            withFrameNanos { }
            runCatching { stageFocusRequester.requestFocus() }
        }
    }

    val activeRowObj = hubRows[safeActiveRow]
    val activeCol = (rowSelectedCols[activeRowObj.spec.id] ?: 0)
        .coerceIn(0, (activeRowObj.items.lastIndex).coerceAtLeast(0))
    val activeFocusedItem = activeRowObj.items.getOrNull(activeCol)

    // Preload & trigger infinite scroll when browsing the active row
    LaunchedEffect(safeActiveRow, activeCol, activeRowObj.items.size, activeRowObj.canLoadMore, loadingRowIds[activeRowObj.spec.id]) {
        if (!isHeroActive && activeRowObj.items.isNotEmpty()) {
            prefetchPosterCards(context, activeRowObj.items, activeCol + 1, count = 6)
            if (activeRowObj.canLoadMore &&
                loadingRowIds[activeRowObj.spec.id] != true &&
                activeCol >= (activeRowObj.items.size - 7).coerceAtLeast(0)
            ) {
                onLoadMoreRow(activeRowObj.spec.id)
            }
        }
    }

    val ambientBackdropUrl = if (!isHeroActive) {
        activeFocusedItem?.backdropURL?.replace("/t/p/w780/", "/t/p/w1280/")
            ?: activeFocusedItem?.cardBackdropURL
            ?: activeFocusedItem?.posterURL
    } else {
        null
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
    val rowBackdropLeftScrim = remember {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to CineObsidian,
                0.34f to CineObsidian.copy(alpha = 0.90f),
                0.68f to CineObsidian.copy(alpha = 0.38f),
                1.0f to Color.Transparent
            )
        )
    }
    val rowBackdropBottomScrim = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to CineObsidian.copy(alpha = 0.55f),
                0.32f to Color.Transparent,
                0.68f to CineObsidian.copy(alpha = 0.78f),
                1.0f to CineObsidian
            )
        )
    }
    val platformAmbientBrush = remember(platform.id) {
        Brush.radialGradient(
            colors = listOf(darkTint.copy(alpha = 0.82f), CineObsidian),
            radius = 1200f
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .clipToBounds()
    ) {
        val screenH = maxHeight
        val isCompact = viewport.isCompactHeight || screenH <= 480.dp
        val topBarH = if (isCompact) 52.dp else 60.dp
        val heroHeight = (screenH * 0.78f).coerceIn(290.dp, 620.dp)
        val heroRowStartY = (screenH * if (isCompact) 0.69f else 0.67f).coerceIn(250.dp, 500.dp)
        val rowsActiveTopY = (topBarH + if (isCompact) 118.dp else 154.dp).coerceIn(168.dp, 240.dp)
        val heroContentBottomInset = (heroHeight - heroRowStartY + if (isCompact) 12.dp else 18.dp).coerceAtLeast(18.dp)

        val cardWidth = (viewport.gridCardMinWidth * 0.92f).coerceIn(118.dp, 158.dp)
        val cardHeight = cardWidth * 1.5f
        val rowTitleHeight = 30.dp
        val rowLiftPad = 10.dp
        val captionHeight = 44.dp
        val rowTotalHeight = rowTitleHeight + rowLiftPad + cardHeight + captionHeight + rowLiftPad
        val rowSpacing = if (isCompact) 10.dp else 14.dp

        val rowsActiveTopYPx = with(density) { rowsActiveTopY.toPx() }
        val heroShiftPx = with(density) { (heroRowStartY - rowsActiveTopY).coerceAtLeast(0.dp).toPx() }
        val rowPitchPx = with(density) { (rowTotalHeight + rowSpacing).toPx() }
        val rowHeightInt = with(density) { rowTotalHeight.roundToPx() }.coerceAtLeast(1)
        val viewportWInt = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val fixedRowConstraints = remember(viewportWInt, rowHeightInt) {
            Constraints.fixed(viewportWInt, rowHeightInt)
        }

        // Compose only the active row, one above, and two below for silky TV memory & frame rate.
        val visibleRowRange by remember(hubRows.size) {
            derivedStateOf {
                val vp = vPosAnim.value
                val start = (floor(vp).toInt() - 1).coerceIn(0, hubRows.lastIndex)
                val end = (ceil(vp).toInt() + 2).coerceIn(start, hubRows.lastIndex)
                start..end
            }
        }
        val visibleRowIndices = remember(visibleRowRange.first, visibleRowRange.last) {
            (visibleRowRange.first..visibleRowRange.last).toList()
        }

        // 1. Ambient platform brand atmosphere
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(platformAmbientBrush)
        )

        // 2. Dynamic focused-title ambient backdrop when browsing sub-catalogue rows
        if (ambientBackdropUrl != null) {
            Crossfade(
                targetState = ambientBackdropUrl,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                label = "platformAmbientBackdrop",
                modifier = Modifier
                    .fillMaxWidth()
                    .height((screenH * 0.72f).coerceIn(280.dp, 540.dp))
                    .graphicsLayer {
                        alpha = (1f - heroExpandAnim.value).coerceIn(0f, 1f) * 0.42f
                    }
            ) { url ->
                val req = remember(url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(1280, 720)
                        .scale(Scale.FILL)
                        .build()
                }
                val painter = rememberAsyncImagePainter(model = req)
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((screenH * 0.72f).coerceIn(280.dp, 540.dp))
                    .background(rowBackdropLeftScrim)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((screenH * 0.72f).coerceIn(280.dp, 540.dp))
                    .background(rowBackdropBottomScrim)
            )
        }

        // 3. Full-bleed edge-to-edge Hero Canvas driven by heroExpandAnim (GPU fade + subtle lift)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .graphicsLayer {
                    val he = heroExpandAnim.value.coerceIn(0f, 1f)
                    alpha = he
                    translationY = -(1f - he) * heroShiftPx * 0.45f
                }
        ) {
            if (heroExpandAnim.value > 0.01f) {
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
                    onClickPlay = {
                        onOpenWatch(heroItem.toWatchTarget(progressByKey[heroKey]))
                    },
                    onClickToggleWatchlist = { onToggleWatchlist(heroItem) },
                    onClickDetails = { onOpenDetail(heroItem) },
                    modifier = Modifier.fillMaxSize()
                )

                // Subtle minimalist slide dots (no timer bars or noisy widgets)
                if (heroItems.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = hPad, bottom = heroContentBottomInset + 18.dp)
                    ) {
                        for (i in heroItems.indices) {
                            val selected = i == safeHeroIndex
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 20.dp else 7.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (selected) Color.White else Color.White.copy(alpha = 0.32f)
                                    )
                            )
                        }
                    }
                }
            }
        }

        // 4. Live editorial spotlight panel when browsing sub-catalogue rows
        if (activeFocusedItem != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = hPad, end = hPad, top = topBarH + if (isCompact) 8.dp else 14.dp)
                    .graphicsLayer {
                        val show = (1f - heroExpandAnim.value).coerceIn(0f, 1f)
                        alpha = show
                        translationY = (1f - show) * 14f
                    }
            ) {
                AnimatedContent(
                    targetState = Triple(activeRowObj.spec.title, activeFocusedItem.id, activeFocusedItem),
                    transitionSpec = {
                        fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(110, easing = FastOutSlowInEasing))
                    },
                    label = "platformFocusedMeta"
                ) { (rowTitle, _, item) ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 5.dp),
                        modifier = Modifier.fillMaxWidth(0.62f).widthIn(max = 580.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 3.dp, height = 12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(accentColor)
                            )
                            Text(
                                text = "${platform.name.uppercase(Locale.US)}  •  ${rowTitle.uppercase(Locale.US)}",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = item.displayTitle,
                            color = Color.White,
                            fontSize = if (isCompact) 22.sp else 28.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.85f),
                                    offset = Offset(0f, 2f),
                                    blurRadius = 10f
                                )
                            )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if ((item.voteAverage ?: 0.0) > 0.0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFF5C518),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = item.formattedRating,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            val metaLabel = buildList {
                                if (item.year.isNotBlank()) add(item.year)
                                add(if (item.resolvedMediaType == MediaType.TV) "Series" else "Film")
                            }.joinToString("  •  ")
                            Text(
                                text = metaLabel,
                                color = Color.White.copy(alpha = 0.84f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        val synopsis = item.overview.orEmpty().trim()
                        if (synopsis.isNotEmpty() && !isCompact) {
                            Text(
                                text = synopsis,
                                color = Color.White.copy(alpha = 0.74f),
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 5. GPU-layered single focusable stage hosting both Hero D-pad controls & smooth sub-catalogue rows
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(stageFocusRequester)
                .onFocusChanged { state ->
                    isStageFocused = state.hasFocus
                }
                .onPreviewKeyEvent { event ->
                    if (isHeroActive) {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (event.type == KeyEventType.KeyDown) {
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
                        val row = hubRows[safeActiveRow]
                        val col = (rowSelectedCols[row.spec.id] ?: 0)
                            .coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (event.type == KeyEventType.KeyDown && col > 0) {
                                    rowSelectedCols[row.spec.id] = col - 1
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (event.type == KeyEventType.KeyDown && col < row.items.lastIndex) {
                                    rowSelectedCols[row.spec.id] = col + 1
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                if (event.type == KeyEventType.KeyDown) {
                                    if (safeActiveRow > 0) {
                                        onActiveRowChange(safeActiveRow - 1)
                                    } else {
                                        onHeroActiveChange(true)
                                    }
                                }
                                true
                            }
                            Key.DirectionDown -> {
                                if (event.type == KeyEventType.KeyDown && safeActiveRow < hubRows.lastIndex) {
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
                        val row = hubRows[rowIdx]
                        key("pstage_row_${platform.id}_${selectedMediaType}_${row.spec.id}") {
                            val selectedCol = (rowSelectedCols[row.spec.id] ?: 0)
                                .coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))
                            val isRowActive = !isHeroActive && rowIdx == safeActiveRow
                            PlatformHorizontalRow(
                                row = row,
                                accentColor = accentColor,
                                hPad = hPad,
                                cardWidth = cardWidth,
                                selectedColIndex = selectedCol,
                                isRowFocused = isRowActive && isStageFocused,
                                isRowActive = isRowActive,
                                entries = entries,
                                progressById = progressById,
                                isLoadingMore = loadingRowIds[row.spec.id] == true,
                                onTapCard = { idx ->
                                    onHeroActiveChange(false)
                                    onActiveRowChange(rowIdx)
                                    rowSelectedCols[row.spec.id] = idx
                                    row.items.getOrNull(idx)?.let { onOpenDetail(it) }
                                }
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { measurables, constraints ->
                val placeables = ArrayList<Placeable>(measurables.size)
                for (i in measurables.indices) {
                    placeables.add(measurables[i].measure(fixedRowConstraints))
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    for (i in placeables.indices) {
                        val rowIdx = visibleRowIndices[i]
                        val isActive = !isHeroActive && rowIdx == safeActiveRow
                        placeables[i].placeRelativeWithLayer(
                            x = 0,
                            y = 0,
                            zIndex = if (isActive) 10f else 1f
                        ) {
                            val vp = vPosAnim.value
                            val he = heroExpandAnim.value.coerceIn(0f, 1f)
                            val y = rowsActiveTopYPx + he * heroShiftPx + (rowIdx - vp) * rowPitchPx
                            translationY = y
                            val dist = abs(rowIdx - vp)
                            alpha = when {
                                he > 0.5f -> (1f - (dist * 0.45f)).coerceIn(0.25f, 1f)
                                dist < 0.01f -> 1f
                                rowIdx < vp -> (1f - dist * 0.85f).coerceIn(0f, 1f)
                                else -> (1f - dist * 0.30f).coerceIn(0.35f, 0.82f)
                            }
                        }
                    }
                }
            }
        }

        // 6. Floating Brand Top Bar + Collapsible Genre Ribbon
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
                        .onPreviewKeyEvent { event ->
                            when (event.key) {
                                Key.DirectionUp -> {
                                    if (event.type == KeyEventType.KeyDown) {
                                        runCatching { topBarFocusRequester.requestFocus() }
                                    }
                                    true
                                }
                                Key.DirectionDown -> {
                                    if (event.type == KeyEventType.KeyDown) {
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

@Composable
private fun PlatformShowcaseTopBar(
    platform: StreamingPlatform,
    logoUrl: String?,
    accentColor: Color,
    selectedMediaType: String,
    hasActiveFilter: Boolean,
    isGenreDrawerOpen: Boolean,
    topBarFocusRequester: FocusRequester,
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
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                onClick = onToggleGenreDrawer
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
private fun PlatformHorizontalRow(
    row: StreamingPlatformRow,
    accentColor: Color,
    hPad: Dp,
    cardWidth: Dp,
    selectedColIndex: Int,
    isRowFocused: Boolean,
    isRowActive: Boolean,
    entries: Map<String, LibraryEntry>,
    progressById: Map<Int, PlaybackProgressItem>,
    isLoadingMore: Boolean,
    onTapCard: (Int) -> Unit
) {
    val items = row.items
    if (items.isEmpty()) return

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val latestOnTapCard by rememberUpdatedState(onTapCard)

    val isRanked = row.spec.isRanked
    val rankLead = if (isRanked) 38.dp else 0.dp
    val cardSpacing = if (isRanked) 16.dp else 14.dp
    val verticalLiftPad = 10.dp
    val captionHeight = 44.dp
    val hPadPx = with(density) { hPad.toPx() }
    val rankLeadPx = with(density) { rankLead.toPx() }
    val cardWPx = with(density) { cardWidth.toPx() }
    val cardHPx = cardWPx * 1.5f
    val itemWPx = cardWPx + rankLeadPx
    val spacingPx = with(density) { cardSpacing.toPx() }
    val topPadPx = with(density) { verticalLiftPad.toPx() }
    val bottomPadPx = with(density) { verticalLiftPad.toPx() }
    val captionHPx = with(density) { captionHeight.toPx() }
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val focusStrokePx = with(density) { 2.5.dp.toPx() }
    val slot = itemWPx + spacingPx
    val itemWInt = itemWPx.roundToInt().coerceAtLeast(1)
    val cardTotalHInt = (cardHPx + captionHPx).roundToInt().coerceAtLeast(1)
    val rowLayoutHInt = (topPadPx + cardHPx + captionHPx + bottomPadPx).roundToInt().coerceAtLeast(1)
    val rowLayoutHDp = with(density) { rowLayoutHInt.toDp() }
    val fallbackViewportWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val viewportWidthRef = remember { FloatArray(1) }

    val safeSelectedCol = selectedColIndex.coerceIn(0, items.lastIndex)
    val hPosAnim = remember(row.spec.id) { Animatable(safeSelectedCol.toFloat()) }
    LaunchedEffect(safeSelectedCol, row.spec.id) {
        val target = safeSelectedCol.toFloat()
        if (abs(hPosAnim.value - target) > 0.0005f) {
            hPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
        }
    }

    val focusBoostState = animateFloatAsState(
        targetValue = if (isRowFocused) 1f else 0f,
        animationSpec = SHOWCASE_SPRING,
        label = "platformRowFocusBoost"
    )
    val focusBoostProvider = remember(focusBoostState) { { focusBoostState.value } }

    // Window derived from clamped scrollOffset so visible left-side cards are never culled.
    val visibleRange by remember(items.size, hPadPx, itemWPx, spacingPx, fallbackViewportWidthPx) {
        derivedStateOf {
            val viewW = if (viewportWidthRef[0] > 0f) viewportWidthRef[0] else fallbackViewportWidthPx
            val maxShift = ((items.size * slot - spacingPx) - (viewW - hPadPx * 2f)).coerceAtLeast(0f)
            val scrollOffset = (hPosAnim.value * slot - slot).coerceIn(0f, maxShift)
            val start = (floor((scrollOffset - hPadPx - itemWPx) / slot).toInt() - 2)
                .coerceIn(0, items.lastIndex)
            val end = (ceil((scrollOffset + viewW - hPadPx) / slot).toInt() + 3)
                .coerceIn(start, items.lastIndex)
            start..end
        }
    }
    val visibleCols = remember(visibleRange.first, visibleRange.last) {
        (visibleRange.first..visibleRange.last).toList()
    }
    val fixedCardConstraints = remember(itemWInt, cardTotalHInt) {
        Constraints(minWidth = itemWInt, maxWidth = itemWInt, minHeight = 0, maxHeight = cardTotalHInt)
    }

    fun hitTestCard(tapX: Float): Int? {
        val viewW = if (viewportWidthRef[0] > 0f) viewportWidthRef[0] else fallbackViewportWidthPx
        val maxShift = ((items.size * slot - spacingPx) - (viewW - hPadPx * 2f)).coerceAtLeast(0f)
        val scrollOffset = (hPosAnim.value * slot - slot).coerceIn(0f, maxShift)
        for (idx in visibleRange) {
            val x = hPadPx + idx * slot - scrollOffset
            if (tapX >= x && tapX <= x + itemWPx) return idx
        }
        return null
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isRowActive) 10f else 0f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(horizontal = hPad)
        ) {
            if (isRanked) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "TOP 10",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = row.spec.title,
                color = if (isRowActive) Color.White else CineTextPrimary.copy(alpha = 0.86f),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isLoadingMore) {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowLayoutHDp)
                .pointerInput(row.spec.id, items.size) {
                    detectTapGestures(
                        onTap = { offset ->
                            val idx = hitTestCard(offset.x)
                            if (idx != null) latestOnTapCard(idx)
                        }
                    )
                }
        ) {
            Layout(
                content = {
                    for (colIndex in visibleCols) {
                        val item = items[colIndex]
                        val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                        val cardKey = "prow_${row.spec.id}_${typeKey}_${item.id}"
                        key(cardKey) {
                            val cardFocusProvider = remember(colIndex, hPosAnim) {
                                {
                                    (1f - abs(colIndex - hPosAnim.value)).coerceIn(0f, 1f)
                                }
                            }
                            PlatformCarouselPosterTile(
                                item = item,
                                cardWidth = cardWidth,
                                rankLead = rankLead,
                                rank = if (isRanked && colIndex < 10) colIndex + 1 else null,
                                accentColor = accentColor,
                                cornerRadiusPx = cornerRadiusPx,
                                focusStrokePx = focusStrokePx,
                                libraryEntry = entries["$typeKey:${item.id}"],
                                progressItem = progressById[item.id],
                                focusFactorProvider = cardFocusProvider,
                                focusBoostProvider = focusBoostProvider,
                                isSelectedAndFocused = isRowFocused && colIndex == safeSelectedCol
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { measurables, constraints ->
                val placeables = ArrayList<Placeable>(measurables.size)
                for (i in measurables.indices) {
                    placeables.add(measurables[i].measure(fixedCardConstraints))
                }
                val viewW = constraints.maxWidth.toFloat()
                viewportWidthRef[0] = viewW
                val maxShift = ((items.size * slot - spacingPx) - (viewW - hPadPx * 2f)).coerceAtLeast(0f)
                val yPx = topPadPx.roundToInt()
                layout(constraints.maxWidth, rowLayoutHInt) {
                    for (i in placeables.indices) {
                        val colIndex = visibleCols[i]
                        val zIdx = if (isRowFocused && colIndex == safeSelectedCol) 10f else 0f
                        placeables[i].placeRelativeWithLayer(x = 0, y = yPx, zIndex = zIdx) {
                            val scrollOffset = (hPosAnim.value * slot - slot).coerceIn(0f, maxShift)
                            translationX = hPadPx + colIndex * slot - scrollOffset
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformCarouselPosterTile(
    item: MediaItem,
    cardWidth: Dp,
    rankLead: Dp,
    rank: Int?,
    accentColor: Color,
    cornerRadiusPx: Float,
    focusStrokePx: Float,
    libraryEntry: LibraryEntry?,
    progressItem: PlaybackProgressItem?,
    focusFactorProvider: () -> Float,
    focusBoostProvider: () -> Float,
    isSelectedAndFocused: Boolean
) {
    val context = LocalContext.current
    val progressFraction = progressItem?.progressFraction ?: 0.0
    val isCompleted = libraryEntry?.isWatched == true || progressFraction >= 0.92
    val cardShape = remember { RoundedCornerShape(8.dp) }
    val cornerRadius = remember(cornerRadiusPx) { CornerRadius(cornerRadiusPx, cornerRadiusPx) }
    val focusStroke = remember(focusStrokePx) { Stroke(width = focusStrokePx) }
    val posterUrl = item.cardPosterURL

    val posterRequest = remember(posterUrl) {
        posterUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(342, 513)
                .scale(Scale.FILL)
                .build()
        }
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.width(cardWidth + rankLead)
    ) {
        if (rankLead > 0.dp) {
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier
                    .width(rankLead)
                    .height(cardWidth * 1.5f)
                    .padding(end = 2.dp, bottom = 2.dp)
            ) {
                if (rank != null) {
                    Text(
                        text = "$rank",
                        color = if (isSelectedAndFocused) Color.White else Color.White.copy(alpha = 0.28f),
                        fontSize = if (rank == 10) 40.sp else 58.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-3).sp,
                        maxLines = 1,
                        style = TextStyle(
                            shadow = Shadow(
                                color = if (isSelectedAndFocused) accentColor.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.7f),
                                offset = Offset(0f, 3f),
                                blurRadius = 12f
                            )
                        )
                    )
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.width(cardWidth)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .graphicsLayer {
                        val f = focusFactorProvider().coerceIn(0f, 1f)
                        val boost = focusBoostProvider().coerceIn(0f, 1f)
                        val scale = 1f + 0.06f * f * boost
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawWithContent {
                        drawContent()
                        val highlight = focusFactorProvider().coerceIn(0f, 1f) * focusBoostProvider().coerceIn(0f, 1f)
                        if (highlight > 0.08f) {
                            val half = focusStrokePx * 0.5f
                            drawRoundRect(
                                color = Color.White.copy(alpha = highlight),
                                topLeft = Offset(half, half),
                                size = Size(
                                    (size.width - focusStrokePx).coerceAtLeast(0f),
                                    (size.height - focusStrokePx).coerceAtLeast(0f)
                                ),
                                cornerRadius = cornerRadius,
                                style = focusStroke
                            )
                        }
                    }
                    .clip(cardShape)
                    .background(CineCard)
                    .border(1.dp, CineBorder, cardShape)
            ) {
                if (posterRequest != null) {
                    val painter = rememberAsyncImagePainter(model = posterRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        PosterFallbackBox(title = item.displayTitle)
                    } else {
                        Image(
                            painter = painter,
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(CineCard)
                        )
                    }
                } else {
                    PosterFallbackBox(title = item.displayTitle)
                }

                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Watched",
                        tint = accentColor,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(CineObsidian.copy(alpha = 0.85f))
                    )
                }

                if ((item.voteAverage ?: 0.0) > 0.0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CineObsidian.copy(alpha = 0.84f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFF5C518),
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = item.formattedRating,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                if (!isCompleted && progressFraction > 0.04) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.72f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction.toFloat())
                                .clip(RoundedCornerShape(50))
                                .background(accentColor)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.displayTitle,
                    color = if (isSelectedAndFocused) Color.White else CineTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.year.ifEmpty { " " },
                        color = if (isSelectedAndFocused) Color.White.copy(alpha = 0.90f) else CineTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                    if (isSelectedAndFocused) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(accentColor)
                        )
                    }
                }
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
