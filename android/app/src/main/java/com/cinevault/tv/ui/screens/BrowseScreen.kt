package com.cinevault.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.imageLoader
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.ALL_BROWSE_TOPICS
import com.cinevault.tv.model.BROWSE_TOPIC_CATALOG
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.model.filterEligibleTopicGroups
import com.cinevault.tv.model.findBrowseTopicById
import com.cinevault.tv.model.mergeDiscoverGenres
import com.cinevault.tv.ui.components.BrowseTopicDropdown
import com.cinevault.tv.ui.components.CineFilterDropdown
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PagedMediaSnapshot
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.PosterQuickMenuDialog
import com.cinevault.tv.ui.components.ScreenSessionCache
import com.cinevault.tv.ui.components.cineShimmer
import com.cinevault.tv.ui.components.prefetchPosterCards
import com.cinevault.tv.ui.components.rememberCineShimmerPhase
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineCrispWhite
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineTextBody
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.util.PosterColorExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

@Immutable
private data class LanguageOption(
    val code: String?,
    val label: String
)

@Immutable
private data class BrowseGenreOption(
    val id: String,
    val label: String,
    val movieGenres: String,
    val tvGenres: String
)

@Immutable
private data class BrowseYearOption(
    val id: String?,
    val label: String,
    val displayLabel: String,
    val dateGte: String?,
    val dateLte: String?
)

private fun buildBrowseYearOptions(): List<BrowseYearOption> {
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val prevYear = currentYear - 1
    return listOf(
        BrowseYearOption(null, "All Years", "All", null, null),
        BrowseYearOption("$currentYear", "$currentYear", "$currentYear", "$currentYear-01-01", "$currentYear-12-31"),
        BrowseYearOption("$prevYear", "$prevYear", "$prevYear", "$prevYear-01-01", "$prevYear-12-31"),
        BrowseYearOption("2020s", "2020s", "2020s", "2020-01-01", "2029-12-31"),
        BrowseYearOption("2010s", "2010s", "2010s", "2010-01-01", "2019-12-31"),
        BrowseYearOption("2000s", "2000s", "2000s", "2000-01-01", "2009-12-31"),
        BrowseYearOption("1990s", "1990s", "1990s", "1990-01-01", "1999-12-31"),
        BrowseYearOption("classic", "Classic (<1990)", "Classic", null, "1989-12-31")
    )
}

private val languageOptions = listOf(
    LanguageOption(null, "All Languages"),
    LanguageOption("en", "English"),
    LanguageOption("hi", "Hindi"),
    LanguageOption("ml", "Malayalam"),
    LanguageOption("ko", "Korean"),
    LanguageOption("ja", "Japanese"),
    LanguageOption("es", "Spanish"),
    LanguageOption("fr", "French"),
    LanguageOption("ta", "Tamil"),
    LanguageOption("bn", "Bengali"),
    LanguageOption("te", "Telugu"),
    LanguageOption("de", "German"),
    LanguageOption("zh", "Mandarin"),
    LanguageOption("it", "Italian"),
    LanguageOption("tr", "Turkish")
)

private val browseGenreOptions = listOf(
    BrowseGenreOption("action", "Action", "28", "10759"),
    BrowseGenreOption("comedy", "Comedy", "35", "35"),
    BrowseGenreOption("scifi", "Sci-Fi", "878", "10765"),
    BrowseGenreOption("suspense", "Suspense", "53", "80|9648"),
    BrowseGenreOption("drama", "Drama", "18", "18"),
    BrowseGenreOption("animation", "Animation", "16", "16"),
    BrowseGenreOption("horror", "Horror", "27", "9648|10765"),
    BrowseGenreOption("crime", "Crime", "80|9648", "80|9648"),
    BrowseGenreOption("romance", "Romance", "10749", "10749|18"),
    BrowseGenreOption("documentary", "Documentary", "99", "99"),
    BrowseGenreOption("family", "Family", "10751", "10751"),
    BrowseGenreOption("history", "History & War", "36|10752", "10768")
)

private val browseTypes = listOf(
    "all" to "All",
    "movie" to "Movies",
    "tv" to "Series"
)

private val browseSorts = listOf(
    "popular" to "Popular",
    "top_rated" to "Top Rated",
    "newest" to "Newest"
)

internal fun shouldAnimateBrowseGridToTop(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int
): Boolean = firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

internal fun computeAdaptiveGridColumns(
    availableWidthPx: Float,
    minCellWidthPx: Float,
    spacingPx: Float
): Int {
    if (availableWidthPx <= 0f || minCellWidthPx <= 0f) return 1
    val safeSpacing = spacingPx.coerceAtLeast(0f)
    return ((availableWidthPx + safeSpacing) / (minCellWidthPx + safeSpacing))
        .toInt()
        .coerceAtLeast(1)
}

internal fun isBrowseFirstPosterRow(
    gridItemIndex: Int,
    visibleItemRow: Int?,
    fallbackColumns: Int
): Boolean {
    if (gridItemIndex <= 0) return false
    if (visibleItemRow != null && visibleItemRow >= 0) return visibleItemRow == 1
    return gridItemIndex in 1..fallbackColumns.coerceAtLeast(1)
}

internal fun calculateBrowseBringIntoViewDistance(
    offset: Float,
    size: Float,
    containerSize: Float,
    topClearancePx: Float,
    bottomPaddingPx: Float
): Float {
    if (containerSize <= 0f) return 0f
    val safeTop = topClearancePx.coerceIn(0f, (containerSize * 0.45f).coerceAtLeast(0f))
    val safeBottom = bottomPaddingPx.coerceIn(0f, (containerSize * 0.15f).coerceAtLeast(0f))
    val safeEnd = (containerSize - safeBottom).coerceAtLeast(safeTop)
    val trailingEdge = offset + size
    if (offset >= safeTop && trailingEdge <= safeEnd) return 0f
    return when {
        size >= (safeEnd - safeTop) -> offset - safeTop
        offset < safeTop -> offset - safeTop
        trailingEdge > safeEnd -> trailingEdge - safeEnd
        else -> 0f
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun BrowseScreen(
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit = {},
    onMoveToTopNav: () -> Boolean = { false },
    focusContentTrigger: Int = 0,
    isRouteActive: Boolean = true,
    topNavBarHeight: Dp = 0.dp,
    onFocusRestored: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val scope = rememberCoroutineScope()

    val entries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }

    var selectedType by rememberSaveable { mutableStateOf("all") }
    var selectedSort by rememberSaveable { mutableStateOf("popular") }
    var selectedLang by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedHubId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTopicId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedYearId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastLoadedFilterKey by rememberSaveable { mutableStateOf("") }
    var lastFocusedCardKey by rememberSaveable { mutableStateOf<String?>(null) }
    var quickMenuItem by remember { mutableStateOf<MediaItem?>(null) }
    var quickMenuRestoreToken by remember { mutableIntStateOf(0) }

    var resolvedTopicsMap by remember { mutableStateOf(tmdb.cachedBrowseTopicsSnapshot()) }
    var isResolvingTopics by remember { mutableStateOf(resolvedTopicsMap.size < ALL_BROWSE_TOPICS.size) }

    LaunchedEffect(Unit) {
        val loaded = runCatching { tmdb.loadEligibleBrowseTopics(BROWSE_TOPIC_CATALOG) }.getOrNull()
        if (loaded != null) {
            resolvedTopicsMap = loaded
        }
        isResolvingTopics = false
    }

    val initialFilterKey = remember {
        "$selectedType|$selectedSort|${selectedLang.orEmpty()}|${selectedHubId.orEmpty()}|${selectedTopicId.orEmpty()}|${selectedYearId.orEmpty()}"
    }
    val initialCached = remember { ScreenSessionCache.getPagedMedia("browse_screen") }
    val cacheMatchesInitial = initialCached != null && initialCached.filterKey == initialFilterKey

    var results by remember {
        mutableStateOf(if (cacheMatchesInitial) initialCached!!.items else emptyList())
    }
    var currentPage by remember {
        mutableIntStateOf(if (cacheMatchesInitial) initialCached!!.page else 1)
    }
    var canLoadMore by remember {
        mutableStateOf(if (cacheMatchesInitial) initialCached!!.canLoadMore else false)
    }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }

    val gridState = rememberLazyGridState()
    val firstFilterFocus = remember { FocusRequester() }
    val targetCardFocus = remember { FocusRequester() }
    val focusGuard = remember { PendingFocusRestoreGuard(lastFocusedCardKey) }
    var hasRestoredCardFocus by remember { mutableStateOf(false) }
    val viewport = LocalTVViewport.current
    val density = LocalDensity.current
    var scrollToTopJob by remember { mutableStateOf<Job?>(null) }
    var pinScrollToTop by remember { mutableStateOf(false) }

    val fallbackFirstRowColumns = remember(viewport.screenWidth, viewport.horizontalPadding, viewport.gridCardMinWidth, viewport.gridSpacing, density) {
        with(density) {
            val availablePx = (viewport.screenWidth - viewport.horizontalPadding * 2).toPx()
            computeAdaptiveGridColumns(
                availableWidthPx = availablePx,
                minCellWidthPx = viewport.gridCardMinWidth.toPx(),
                spacingPx = viewport.gridSpacing.toPx()
            )
        }
    }

    fun cancelPinToTop() {
        pinScrollToTop = false
        scrollToTopJob?.cancel()
        scrollToTopJob = null
    }

    fun requestAnimateToTop() {
        pinScrollToTop = true
        if (!shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
            return
        }
        scrollToTopJob?.cancel()
        scrollToTopJob = scope.launch {
            withFrameNanos { }
            if (!pinScrollToTop) return@launch
            if (shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
                gridState.animateScrollToItem(0, 0)
            }
        }
    }

    fun onFilterFocused() {
        if (focusGuard.isRestoring) return
        requestAnimateToTop()
    }

    fun onPosterCardFocused(resultIndex: Int) {
        val gridItemIndex = resultIndex + 1
        val visibleRow = gridState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == gridItemIndex }
            ?.row
        if (isBrowseFirstPosterRow(gridItemIndex, visibleRow, fallbackFirstRowColumns)) {
            requestAnimateToTop()
        } else {
            cancelPinToTop()
        }
    }

    val typeLabels = remember { browseTypes.map { it.second } }
    val genreLabels = remember { listOf("All Genres") + browseGenreOptions.map { it.label } }
    val languageLabels = remember { languageOptions.map { it.label } }
    val yearOptions = remember { buildBrowseYearOptions() }
    val yearLabels = remember(yearOptions) { yearOptions.map { it.label } }
    val sortLabels = remember { browseSorts.map { it.second } }

    val selectedTypeLabel = remember(selectedType) {
        browseTypes.firstOrNull { it.first == selectedType }?.second ?: "All"
    }
    val selectedLangLabel = remember(selectedLang) {
        languageOptions.firstOrNull { it.code == selectedLang }?.label ?: "All Languages"
    }
    val selectedSortLabel = remember(selectedSort) {
        browseSorts.firstOrNull { it.first == selectedSort }?.second ?: "Popular"
    }
    val selectedGenre = remember(selectedHubId) {
        browseGenreOptions.firstOrNull { it.id == selectedHubId }
    }
    val selectedGenreLabel = selectedGenre?.label ?: "All Genres"
    val selectedTopic = remember(selectedTopicId) {
        findBrowseTopicById(selectedTopicId)
    }
    val selectedTopicDisplay = selectedTopic?.label ?: "Any"
    val visibleTopicGroups = remember(resolvedTopicsMap, selectedTopicId) {
        filterEligibleTopicGroups(BROWSE_TOPIC_CATALOG, resolvedTopicsMap, selectedTopicId)
    }
    val selectedYearOption = remember(selectedYearId, yearOptions) {
        yearOptions.firstOrNull { it.id == selectedYearId }
    }
    val selectedYearLabel = selectedYearOption?.label ?: "All Years"
    val selectedYearDisplay = selectedYearOption?.displayLabel ?: "All"
    val hasActiveFilters = selectedType != "all" || selectedSort != "popular" || selectedLang != null || selectedHubId != null || selectedTopicId != null || selectedYearId != null

    LaunchedEffect(focusContentTrigger) {
        if (focusContentTrigger > 0) {
            focusGuard.markRestored()
            pinScrollToTop = true
            if (shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
                gridState.animateScrollToItem(0, 0)
            }
            requestFocusWithRetry(firstFilterFocus, isStillValid = { isRouteActive })
            onFocusRestored()
        }
    }

    LaunchedEffect(quickMenuRestoreToken) {
        if (quickMenuRestoreToken > 0) {
            withFrameNanos { }
            requestFocusWithRetry(
                focusRequester = targetCardFocus,
                maxAttempts = 8,
                isStillValid = { isRouteActive }
            )
        }
    }

    LaunchedEffect(selectedType, selectedSort, selectedLang, selectedHubId, selectedTopicId, selectedYearId, retryToken) {
        val filterKey = "$selectedType|$selectedSort|${selectedLang.orEmpty()}|${selectedHubId.orEmpty()}|${selectedTopicId.orEmpty()}|${selectedYearId.orEmpty()}"
        val filterChanged = lastLoadedFilterKey.isNotEmpty() && lastLoadedFilterKey != filterKey
        lastLoadedFilterKey = filterKey
        if (filterChanged) {
            lastFocusedCardKey = null
            focusGuard.markRestored()
        }

        // Reuse session-cached paginated results on Back so page 2+ items stay mounted on frame 0.
        val cached = ScreenSessionCache.getPagedMedia("browse_screen")
        if (retryToken == 0 && !filterChanged && cached != null && cached.filterKey == filterKey && cached.items.isNotEmpty()) {
            results = cached.items.distinctBy { "${it.mediaType ?: "m"}_${it.id}" }
            currentPage = cached.page
            canLoadMore = cached.canLoadMore
            errorMessage = null
            isLoading = false
            return@LaunchedEffect
        }

        isLoading = true
        isLoadingMore = false
        errorMessage = null
        currentPage = 1
        try {
            val activeTopic = selectedTopic
            val resolvedKeywords = if (activeTopic != null) {
                val resolvedTopic = resolvedTopicsMap[activeTopic.id]
                    ?: tmdb.resolveSingleBrowseTopic(activeTopic).also { fresh ->
                        resolvedTopicsMap = resolvedTopicsMap + (activeTopic.id to fresh)
                    }
                resolvedTopic.withKeywords
            } else {
                null
            }
            if (activeTopic != null && resolvedKeywords == null) {
                results = emptyList()
                canLoadMore = false
                if (filterChanged && shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
                    gridState.scrollToItem(0, 0)
                }
                isLoading = false
                return@LaunchedEffect
            }
            val fetched = tmdb.discoverPaged(
                mediaType = selectedType,
                languageCode = selectedLang,
                movieGenreIds = mergeDiscoverGenres(selectedGenre?.movieGenres, activeTopic?.movieGenreIds),
                tvGenreIds = mergeDiscoverGenres(selectedGenre?.tvGenres, activeTopic?.tvGenreIds),
                sortMode = selectedSort,
                page = 1,
                releaseDateGte = selectedYearOption?.dateGte,
                releaseDateLte = selectedYearOption?.dateLte,
                withKeywords = resolvedKeywords
            )
            val uniqueItems = fetched.items.distinctBy { "${it.mediaType ?: "m"}_${it.id}" }
            results = uniqueItems
            currentPage = fetched.page
            canLoadMore = fetched.hasMore
            ScreenSessionCache.putPagedMedia(
                "browse_screen",
                PagedMediaSnapshot(filterKey, uniqueItems, fetched.page, fetched.hasMore)
            )
            if (filterChanged && shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
                gridState.scrollToItem(0, 0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            results = emptyList()
            canLoadMore = false
            errorMessage = e.localizedMessage ?: "Unable to load titles."
        }
        isLoading = false
    }

    LaunchedEffect(isRouteActive, isLoading, results.size) {
        if (!isRouteActive) {
            hasRestoredCardFocus = false
            cancelPinToTop()
            return@LaunchedEffect
        }
        if (hasRestoredCardFocus || isLoading) return@LaunchedEffect
        val targetKey = lastFocusedCardKey
        if (targetKey == null) {
            onFocusRestored()
            return@LaunchedEffect
        }
        if (results.isEmpty()) return@LaunchedEffect
        val targetIdx = results.indexOfFirst { item ->
            val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
            "${typeKey}_${item.id}" == targetKey
        }
        if (targetIdx >= 0) {
            focusGuard.arm(targetKey)
            gridState.scrollIfNeededForFocus(targetIdx + 1)
            val ok = requestFocusWithRetry(
                focusRequester = targetCardFocus,
                isStillValid = { isRouteActive }
            )
            if (ok) {
                hasRestoredCardFocus = true
            }
            focusGuard.markRestored()
            onFocusRestored()
        } else {
            focusGuard.markRestored()
            if (shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
                gridState.scrollToItem(0, 0)
            }
            requestFocusWithRetry(firstFilterFocus, isStillValid = { isRouteActive })
            hasRestoredCardFocus = true
            onFocusRestored()
        }
    }

    fun loadNextPage() {
        if (isLoading || isLoadingMore || !canLoadMore) return
        val nextPage = currentPage + 1
        val typeSnap = selectedType
        val sortSnap = selectedSort
        val langSnap = selectedLang
        val genreSnap = selectedGenre
        val topicSnap = selectedTopic
        val yearSnap = selectedYearOption
        isLoadingMore = true
        scope.launch {
            try {
                val resolvedKeywords = if (topicSnap != null) {
                    val resolvedTopic = resolvedTopicsMap[topicSnap.id]
                        ?: tmdb.resolveSingleBrowseTopic(topicSnap).also { fresh ->
                            resolvedTopicsMap = resolvedTopicsMap + (topicSnap.id to fresh)
                        }
                    resolvedTopic.withKeywords
                } else {
                    null
                }
                if (topicSnap != null && resolvedKeywords == null) {
                    canLoadMore = false
                    isLoadingMore = false
                    return@launch
                }
                val more = tmdb.discoverPaged(
                    mediaType = typeSnap,
                    languageCode = langSnap,
                    movieGenreIds = mergeDiscoverGenres(genreSnap?.movieGenres, topicSnap?.movieGenreIds),
                    tvGenreIds = mergeDiscoverGenres(genreSnap?.tvGenres, topicSnap?.tvGenreIds),
                    sortMode = sortSnap,
                    page = nextPage,
                    releaseDateGte = yearSnap?.dateGte,
                    releaseDateLte = yearSnap?.dateLte,
                    withKeywords = resolvedKeywords
                )
                if (selectedType == typeSnap && selectedSort == sortSnap && selectedLang == langSnap && selectedHubId == genreSnap?.id && selectedTopicId == topicSnap?.id && selectedYearId == yearSnap?.id) {
                    val existingKeys = results.mapTo(HashSet(results.size)) { "${it.mediaType ?: "m"}:${it.id}" }
                    val uniqueMore = more.items.filter { existingKeys.add("${it.mediaType ?: "m"}:${it.id}") }
                    val updated = results + uniqueMore
                    results = updated
                    currentPage = more.page
                    canLoadMore = more.hasMore && uniqueMore.isNotEmpty()
                    val filterKey = "$typeSnap|$sortSnap|${langSnap.orEmpty()}|${genreSnap?.id.orEmpty()}|${topicSnap?.id.orEmpty()}|${yearSnap?.id.orEmpty()}"
                    ScreenSessionCache.putPagedMedia(
                        "browse_screen",
                        PagedMediaSnapshot(filterKey, updated, currentPage, canLoadMore)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                canLoadMore = false
            }
            isLoadingMore = false
        }
    }

    // Automatic infinite scroll + debounced lookahead poster prefetching so held D-pad scrolling glides smoothly
    LaunchedEffect(gridState, results, canLoadMore, isLoading, isLoadingMore) {
        if (isLoading || results.isEmpty()) return@LaunchedEffect
        var prefetchJob: Job? = null
        snapshotFlow {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalCount) ->
                if (lastVisible >= 1) {
                    prefetchJob?.cancel()
                    prefetchJob = launch {
                        delay(120L)
                        prefetchPosterCards(context, results, lastVisible, count = 8)
                    }
                }
                if (canLoadMore && !isLoadingMore && totalCount > 1 && lastVisible >= (totalCount - 8).coerceAtLeast(1)) {
                    loadNextPage()
                }
            }
    }

    val liveFocusedCardKey = remember { arrayOf(lastFocusedCardKey) }
    val focusedAmbientItemState = remember { mutableStateOf<MediaItem?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            liveFocusedCardKey[0]?.let { lastFocusedCardKey = it }
        }
    }

    fun resetFilters() {
        selectedType = "all"
        selectedSort = "popular"
        selectedLang = null
        selectedHubId = null
        selectedTopicId = null
        selectedYearId = null
        liveFocusedCardKey[0] = null
        lastFocusedCardKey = null
        focusedAmbientItemState.value = null
        scope.launch {
            if (shouldAnimateBrowseGridToTop(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)) {
                gridState.animateScrollToItem(0, 0)
            }
            withFrameNanos { }
            requestFocusWithRetry(firstFilterFocus, isStillValid = { isRouteActive })
        }
    }

    LaunchedEffect(results, lastFocusedCardKey) {
        val current = focusedAmbientItemState.value
        val stillInResults = current != null && results.any {
            it.id == current.id && it.resolvedMediaType == current.resolvedMediaType
        }
        if (!stillInResults) {
            val restored = lastFocusedCardKey?.let { key ->
                results.firstOrNull { item ->
                    val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                    "${typeKey}_${item.id}" == key
                }
            }
            focusedAmbientItemState.value = restored ?: results.firstOrNull()
        }
    }

    val isGridScrolled by remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 16
        }
    }
    val scrollVeilAlphaState = animateFloatAsState(
        targetValue = if (isGridScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "browseScrollVeilAlpha"
    )

    val hPad = viewport.horizontalPadding
    val browseShimmerPhase = if (isLoading) rememberCineShimmerPhase() else null
    val dockShape = CineShapes.Dialog
    val browseBringIntoViewSpec = remember(density, topNavBarHeight) {
        val topClearancePx = with(density) { (topNavBarHeight + 16.dp).toPx() }
        val bottomPaddingPx = with(density) { 16.dp.toPx() }
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float
            ): Float = calculateBrowseBringIntoViewDistance(
                offset = offset,
                size = size,
                containerSize = containerSize,
                topClearancePx = topClearancePx,
                bottomPaddingPx = bottomPaddingPx
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        // Isolated draw-phase ambient cinema glow so poster focus/color animations NEVER recompose BrowseScreen.
        BrowseAmbientGlowLayer(
            focusedItemState = focusedAmbientItemState,
            gridState = gridState,
            modifier = Modifier.fillMaxSize()
        )

        CompositionLocalProvider(
            LocalOverscrollFactory provides null,
            LocalBringIntoViewSpec provides browseBringIntoViewSpec
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
                contentPadding = PaddingValues(
                    start = hPad,
                    end = hPad,
                    top = topNavBarHeight + 12.dp,
                    bottom = viewport.verticalPadding + 8.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
                verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRestorer()
            ) {
                item(key = "browse_header", span = { GridItemSpan(maxLineSpan) }, contentType = "browse_header") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 0.dp, bottom = 6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(dockShape)
                                .background(CineSurfaceElevated.copy(alpha = 0.78f), dockShape)
                                .border(1.dp, Color.White.copy(alpha = 0.10f), dockShape)
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        color = Color.White.copy(alpha = 0.14f),
                                        topLeft = Offset.Zero,
                                        size = Size(size.width, 1.dp.toPx())
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .focusGroup()
                                .focusRestorer()
                                .onFocusChanged { if (it.hasFocus) onFilterFocused() }
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                        onMoveToTopNav()
                                    } else {
                                        false
                                    }
                                }
                        ) {
                            CineFilterDropdown(
                                label = "Type",
                                selectedOption = selectedTypeLabel,
                                options = typeLabels,
                                onSelectOption = { label ->
                                    browseTypes.firstOrNull { it.second == label }?.first?.let { selectedType = it }
                                },
                                triggerModifier = Modifier.onFocusChanged { if (it.hasFocus) onFilterFocused() },
                                triggerFocusRequester = firstFilterFocus,
                                isActive = isRouteActive,
                                isFiltered = selectedType != "all",
                                accentColor = CineAccentRed
                            )
                            CineFilterDropdown(
                                label = "Genre",
                                selectedOption = selectedGenreLabel,
                                selectedDisplayText = selectedGenre?.label ?: "All",
                                options = genreLabels,
                                onSelectOption = { label ->
                                    selectedHubId = browseGenreOptions.firstOrNull { it.label == label }?.id
                                },
                                triggerModifier = Modifier.onFocusChanged { if (it.hasFocus) onFilterFocused() },
                                isActive = isRouteActive,
                                isFiltered = selectedHubId != null,
                                accentColor = CineAccentRed
                            )
                            BrowseTopicDropdown(
                                selectedTopicId = selectedTopicId,
                                selectedDisplayText = selectedTopicDisplay,
                                groups = visibleTopicGroups,
                                isLoadingTopics = isResolvingTopics,
                                onSelectTopic = { selectedTopicId = it },
                                modifier = Modifier.onFocusChanged { if (it.hasFocus) onFilterFocused() },
                                isActive = isRouteActive,
                                accentColor = CineAccentRed
                            )
                            CineFilterDropdown(
                                label = "Language",
                                selectedOption = selectedLangLabel,
                                selectedDisplayText = if (selectedLang == null) "All" else selectedLangLabel,
                                options = languageLabels,
                                onSelectOption = { label ->
                                    languageOptions.firstOrNull { it.label == label }?.let { selectedLang = it.code }
                                },
                                triggerModifier = Modifier.onFocusChanged { if (it.hasFocus) onFilterFocused() },
                                isActive = isRouteActive,
                                isFiltered = selectedLang != null,
                                accentColor = CineAccentRed
                            )
                            CineFilterDropdown(
                                label = "Year",
                                selectedOption = selectedYearLabel,
                                selectedDisplayText = selectedYearDisplay,
                                options = yearLabels,
                                onSelectOption = { label ->
                                    selectedYearId = yearOptions.firstOrNull { it.label == label }?.id
                                },
                                triggerModifier = Modifier.onFocusChanged { if (it.hasFocus) onFilterFocused() },
                                isActive = isRouteActive,
                                isFiltered = selectedYearId != null,
                                accentColor = CineAccentRed
                            )
                            CineFilterDropdown(
                                label = "Sort",
                                selectedOption = selectedSortLabel,
                                options = sortLabels,
                                onSelectOption = { label ->
                                    browseSorts.firstOrNull { it.second == label }?.first?.let { selectedSort = it }
                                },
                                triggerModifier = Modifier.onFocusChanged { if (it.hasFocus) onFilterFocused() },
                                isActive = isRouteActive,
                                isFiltered = selectedSort != "popular",
                                accentColor = CineAccentRed
                            )
                            if (hasActiveFilters) {
                                BrowseResetChip(
                                    onClick = ::resetFilters,
                                    onFocused = ::onFilterFocused
                                )
                            }
                        }
                    }
                }

            when {
                isLoading -> {
                    items(
                        count = 12,
                        key = { "browse_skeleton_$it" },
                        contentType = { "browse_skeleton" }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(8.dp))
                                .cineShimmer(
                                    phaseProvider = { browseShimmerPhase?.value ?: 0f },
                                    baseColor = CineCard
                                )
                                .border(1.dp, CineBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        )
                    }
                }

                errorMessage != null -> {
                    item(key = "browse_error", span = { GridItemSpan(maxLineSpan) }, contentType = "browse_state") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = CineAccentRed,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                            CineTVButton(
                                text = "Retry",
                                isPrimary = true,
                                accentColor = CineCrispWhite,
                                onClick = { retryToken++ }
                            )
                        }
                    }
                }

                results.isEmpty() -> {
                    item(key = "browse_empty", span = { GridItemSpan(maxLineSpan) }, contentType = "browse_state") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                        ) {
                            Text(
                                text = "No titles for this combination",
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                            if (hasActiveFilters) {
                                CineTVButton(
                                    text = "Reset",
                                    isPrimary = true,
                                    accentColor = CineCrispWhite,
                                    onClick = ::resetFilters
                                )
                            }
                        }
                    }
                }

                else -> {
                    itemsIndexed(
                        items = results,
                        key = { _, it -> "browse_${it.mediaType ?: "m"}_${it.id}" },
                        contentType = { _, it -> "browse_poster_${it.mediaType ?: "m"}" }
                    ) { index, item ->
                        val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                        val cardFocusKey = "${typeKey}_${item.id}"
                        MoviePosterCardTV(
                            item = item,
                            cardKey = "browse_${typeKey}_${item.id}",
                            focusRequester = if (cardFocusKey == lastFocusedCardKey) targetCardFocus else null,
                            surfaceModifier = Modifier.onFocusChanged {
                                if (it.hasFocus && focusGuard.shouldRecordFocus(cardFocusKey)) {
                                    liveFocusedCardKey[0] = cardFocusKey
                                    focusedAmbientItemState.value = item
                                    onPosterCardFocused(index)
                                }
                            },
                            libraryEntry = entries["$typeKey:${item.id}"],
                            progressItem = progressByKey["$typeKey:${item.id}"],
                            onClick = {
                                liveFocusedCardKey[0] = cardFocusKey
                                lastFocusedCardKey = cardFocusKey
                                onOpenDetail(item)
                            },
                            onLongClick = {
                                liveFocusedCardKey[0] = cardFocusKey
                                lastFocusedCardKey = cardFocusKey
                                quickMenuItem = item
                            }
                        )
                    }

                    if (isLoadingMore) {
                        item(key = "browse_loading_more", span = { GridItemSpan(maxLineSpan) }, contentType = "browse_footer") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CineAccentRed,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        // Smooth top-edge fade veil so scrolled posters melt cleanly below the top navigation
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topNavBarHeight)
                .fillMaxWidth()
                .height(36.dp)
                .graphicsLayer { alpha = scrollVeilAlphaState.value }
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to CineObsidian,
                            0.55f to CineObsidian.copy(alpha = 0.65f),
                            1.0f to Color.Transparent
                        )
                    )
                )
        )
    }

    quickMenuItem?.let { item ->
        val mediaKey = "${item.resolvedMediaType.rawValue}:${item.id}"
        val entry = entries[mediaKey]
        val progress = progressByKey[mediaKey]
        PosterQuickMenuDialog(
            item = item,
            isInWatchlist = entry?.isWatchlist == true,
            isWatched = entry?.isWatched == true,
            progressItem = progress,
            onPlay = {
                quickMenuItem = null
                onOpenWatch(item.toWatchTarget(progress))
            },
            onToggleWatchlist = {
                store.toggleWatchlist(item)
                quickMenuItem = null
                quickMenuRestoreToken++
            },
            onToggleWatched = {
                store.toggleWatched(item)
                quickMenuItem = null
                quickMenuRestoreToken++
            },
            onRemoveContinueWatching = if (progress != null) {
                {
                    store.removeContinueWatching(progress.id)
                    quickMenuItem = null
                    quickMenuRestoreToken++
                }
            } else {
                null
            },
            onDismissRequest = {
                quickMenuItem = null
                quickMenuRestoreToken++
            }
        )
    }
}

@Composable
private fun BrowseAmbientGlowLayer(
    focusedItemState: androidx.compose.runtime.State<MediaItem?>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusedItem = focusedItemState.value
    val ambientItemKey = focusedItem?.let { "${it.resolvedMediaType.rawValue}:${it.id}" }
    val ambientImageUrl = focusedItem?.cardPosterURL
        ?: focusedItem?.posterURL
        ?: focusedItem?.cardBackdropURL
    var activeAmbientColor by remember { mutableStateOf(Color.Transparent) }

    LaunchedEffect(ambientItemKey, ambientImageUrl) {
        if (ambientItemKey == null) {
            activeAmbientColor = Color.Transparent
            return@LaunchedEffect
        }
        if (gridState.isScrollInProgress) {
            snapshotFlow { gridState.isScrollInProgress }.first { !it }
        }
        delay(240L)
        val cached = PosterColorExtractor.cachedPalette(ambientItemKey)
        if (cached != null) {
            activeAmbientColor = cached.accentColor
        } else if (!ambientImageUrl.isNullOrBlank()) {
            val extracted = PosterColorExtractor.extractPalette(
                context = context,
                imageLoader = context.imageLoader,
                cacheKey = ambientItemKey,
                url = ambientImageUrl
            )
            if (extracted != null) {
                activeAmbientColor = extracted.accentColor
            }
        }
    }

    val animatedAmbientColorState = animateColorAsState(
        targetValue = activeAmbientColor,
        animationSpec = tween(durationMillis = 640, easing = FastOutSlowInEasing),
        label = "browseAmbientGlow"
    )

    Box(
        modifier = modifier.drawBehind {
            val glow = animatedAmbientColorState.value
            if (glow.alpha > 0.005f) {
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to glow.copy(alpha = 0.16f),
                            0.45f to glow.copy(alpha = 0.06f),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.50f, size.height * 0.12f),
                        radius = size.maxDimension * 0.58f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to glow.copy(alpha = 0.07f),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.25f),
                        radius = size.maxDimension * 0.42f
                    )
                )
            }
        }
    )
}

@Composable
private fun BrowseResetChip(
    onClick: () -> Unit,
    onFocused: () -> Unit = {}
) {
    var isFocused by remember { mutableStateOf(false) }

    CineInteractiveSurface(
        onClick = onClick,
        shape = CineShapes.Control,
        containerColor = CineSurfaceElevated,
        focusedContainerColor = CineSurfaceHover,
        borderWidth = 1.dp,
        borderColor = CineBorder,
        focusedBorderColor = Color.White,
        glowColor = Color.White,
        focusedScale = 1.04f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { focused ->
            isFocused = focused
            if (focused) onFocused()
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(CineAccentRed)
            )
            Text(
                text = "Reset",
                color = if (isFocused) Color.White else CineTextBody,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
