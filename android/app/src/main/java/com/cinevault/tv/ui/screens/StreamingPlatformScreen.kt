package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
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
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.prefetchPosterCards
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

private val HubHeroLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.94f),
        0.48f to Color.Black.copy(alpha = 0.72f),
        0.78f to Color.Black.copy(alpha = 0.28f),
        1.0f to Color.Transparent
    )
)

private val HubHeroBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.65f to Color.Black.copy(alpha = 0.35f),
        1.0f to CineObsidian
    )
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
    BackHandler(enabled = isRouteActive, onBack = onBack)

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

    val hubListState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val initialFocusRequester = remember { FocusRequester() }
    var hasRequestedInitialFocus by remember(platform.id) { mutableStateOf(false) }

    LaunchedEffect(platform.id) {
        val logos = tmdb.fetchWatchProviderLogos()
        providerLogoUrl = logos[platform.primaryProviderId]
        resolvedRegion = tmdb.resolveWatchRegionForPlatform(platform)
    }

    LaunchedEffect(isRouteActive, hasRequestedInitialFocus) {
        if (isRouteActive && !hasRequestedInitialFocus) {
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
    val spotlightItem = remember(hubRows) {
        hubRows.firstOrNull()?.items?.firstOrNull()
    }

    val headerGradient = remember(platform.id) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to darkTint.copy(alpha = 0.85f),
                0.32f to CineObsidian,
                1.0f to CineObsidian
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(headerGradient)
    ) {
        if (!isGridMode) {
            // Home-Style Streaming Platform Hub with Spotlight + Infinite Horizontal Rows
            LazyColumn(
                state = hubListState,
                verticalArrangement = Arrangement.spacedBy(22.dp),
                contentPadding = PaddingValues(top = 18.dp, bottom = viewport.verticalPadding + 20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "platform_header_and_filters", contentType = "platform_header") {
                    PlatformHeaderAndFilters(
                        platform = platform,
                        logoUrl = providerLogoUrl,
                        accentColor = accentColor,
                        selectedMediaType = selectedMediaType,
                        selectedGenreId = selectedGenreId,
                        browseMode = browseMode,
                        hasActiveFilter = hasActiveFilter,
                        hPad = hPad,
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
                    isHubLoading && hubRows.isEmpty() -> {
                        item(key = "platform_hub_loading", contentType = "loading") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp)
                            ) {
                                CircularProgressIndicator(color = accentColor, strokeWidth = 3.dp)
                            }
                        }
                    }

                    hubError != null && hubRows.isEmpty() -> {
                        item(key = "platform_hub_error", contentType = "error") {
                            PlatformStateMessage(
                                message = hubError.orEmpty(),
                                actionLabel = "Retry",
                                onAction = { retryNonce++ }
                            )
                        }
                    }

                    hubRows.isEmpty() -> {
                        item(key = "platform_hub_empty", contentType = "empty") {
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

                    else -> {
                        if (spotlightItem != null) {
                            item(key = "platform_spotlight_${spotlightItem.id}", contentType = "spotlight") {
                                PlatformSpotlightCard(
                                    platform = platform,
                                    item = spotlightItem,
                                    accentColor = accentColor,
                                    progressItem = progressByKey["${spotlightItem.resolvedMediaType.rawValue}:${spotlightItem.id}"],
                                    hPad = hPad,
                                    onPlay = {
                                        val prog = progressByKey["${spotlightItem.resolvedMediaType.rawValue}:${spotlightItem.id}"]
                                        onOpenWatch(spotlightItem.toWatchTarget(prog))
                                    },
                                    onMoreInfo = { onOpenDetail(spotlightItem) }
                                )
                            }
                        }

                        items(
                            items = hubRows,
                            key = { "platform_row_${platform.id}_${selectedMediaType}_${it.spec.id}" },
                            contentType = { "platform_horizontal_row" }
                        ) { row ->
                            PlatformHorizontalRow(
                                row = row,
                                accentColor = accentColor,
                                hPad = hPad,
                                cardWidth = (viewport.gridCardMinWidth * 0.94f).coerceIn(124.dp, 162.dp),
                                entries = entries,
                                progressById = progressById,
                                isLoadingMore = loadingRowIds[row.spec.id] == true,
                                onLoadMore = { loadMoreHubRow(row.spec.id) },
                                onOpenDetail = onOpenDetail
                            )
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

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = hPad)
    ) {
        // Branded Top Bar: Back + Platform Badge/Logo + Name & Tagline + Reset
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CineTVIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                size = 44.dp,
                onClick = onBack
            )

            val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
            if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
                Image(
                    painter = logoPainter,
                    contentDescription = platform.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.22f))
                        .border(1.5.dp, accentColor.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = platform.shortBadge,
                        color = Color.White,
                        fontSize = if (platform.shortBadge.length <= 2) 17.sp else 12.sp,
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
                        fontSize = 26.sp,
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
                Text(
                    text = platform.tagline,
                    color = CineTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasActiveFilter) {
                CineTVButton(
                    text = "Reset",
                    onClick = onResetFilters
                )
            }
        }

        // Row 1: Media Type (All / Movies / TV Shows) + View/Sort Mode (Hub / Popular / New / Top Rated)
        LazyRow(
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
private fun PlatformSpotlightCard(
    platform: StreamingPlatform,
    item: MediaItem,
    accentColor: Color,
    progressItem: PlaybackProgressItem?,
    hPad: Dp,
    onPlay: () -> Unit,
    onMoreInfo: () -> Unit
) {
    val context = LocalContext.current
    val backdropUrl = item.backdropURL?.replace("/t/p/w780/", "/t/p/w1280/") ?: item.posterURL
    val backdropRequest = remember(backdropUrl) {
        backdropUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 720)
                .scale(Scale.FILL)
                .build()
        }
    }
    val hasResume = progressItem != null && progressItem.progressFraction in 0.02..0.92
    val ratingText = item.voteAverage?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .padding(horizontal = hPad)
            .fillMaxWidth()
            .height(228.dp)
            .clip(shape)
            .background(CineCard)
            .border(1.dp, accentColor.copy(alpha = 0.34f), shape)
    ) {
        if (backdropRequest != null) {
            val painter = rememberAsyncImagePainter(model = backdropRequest)
            if (painter.state !is AsyncImagePainter.State.Error) {
                Image(
                    painter = painter,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize().background(HubHeroLeftScrim))
        Box(modifier = Modifier.fillMaxSize().background(HubHeroBottomScrim))

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.62f)
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
                Text(
                    text = "#1 ON ${platform.name.uppercase(Locale.US)}",
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp,
                    maxLines = 1
                )
                if (item.year.isNotBlank()) {
                    Text(
                        text = "•  ${item.year}",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                if (ratingText != null) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFF5C518),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = ratingText,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = item.displayTitle,
                color = Color.White,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val overview = item.overview.orEmpty().trim()
            if (overview.isNotEmpty()) {
                Text(
                    text = overview,
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CineTVButton(
                    text = if (hasResume) "Resume" else "Play",
                    icon = Icons.Default.PlayArrow,
                    isPrimary = true,
                    accentColor = accentColor,
                    onClick = onPlay
                )
                CineTVButton(
                    text = "More Info",
                    icon = Icons.Default.Info,
                    isPrimary = false,
                    onClick = onMoreInfo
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
    entries: Map<String, LibraryEntry>,
    progressById: Map<Int, PlaybackProgressItem>,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    val rowListState = rememberLazyListState()
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)

    // Automatic horizontal infinite scroll + lookahead poster prefetching
    LaunchedEffect(rowListState, row.items, row.canLoadMore, isLoadingMore) {
        if (row.items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val layout = rowListState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalCount) ->
                if (lastVisible >= 0) {
                    prefetchPosterCards(context, row.items, lastVisible + 1, count = 6)
                }
                if (row.canLoadMore && !isLoadingMore && totalCount > 0 && lastVisible >= (totalCount - 5).coerceAtLeast(0)) {
                    latestOnLoadMore()
                }
            }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = hPad)
        ) {
            if (row.spec.isRanked) {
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
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = row.spec.title,
                color = CineTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LazyRow(
            state = rowListState,
            contentPadding = PaddingValues(horizontal = hPad),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = row.items,
                key = { _, item -> "prow_${row.spec.id}_${item.mediaType ?: "m"}_${item.id}" },
                contentType = { _, _ -> "platform_poster" }
            ) { index, item ->
                val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                Box(modifier = Modifier.width(cardWidth)) {
                    MoviePosterCardTV(
                        item = item,
                        cardKey = "prow_${row.spec.id}_${typeKey}_${item.id}",
                        cardWidth = cardWidth,
                        accentColor = accentColor,
                        libraryEntry = entries["$typeKey:${item.id}"],
                        progressItem = progressById[item.id],
                        onClick = { onOpenDetail(item) }
                    )
                    if (row.spec.isRanked) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.82f))
                                .border(1.dp, accentColor.copy(alpha = 0.78f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "#${index + 1}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (isLoadingMore) {
                item(key = "prow_loading_${row.spec.id}", contentType = "row_footer") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(72.dp)
                            .height(160.dp)
                    ) {
                        CircularProgressIndicator(
                            color = accentColor,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp)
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
