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
import androidx.compose.material.icons.filled.Business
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.ProductionCompany
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PagedMediaSnapshot
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.ScreenSessionCache
import com.cinevault.tv.ui.components.cineShimmer
import com.cinevault.tv.ui.components.prefetchPosterCards
import com.cinevault.tv.ui.components.rememberCineShimmerPhase
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineLogoPlate
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.LocalTVViewport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val studioMediaTypes = listOf(
    "all" to "All",
    "movie" to "Movies",
    "tv" to "TV Shows"
)

private val studioSorts = listOf(
    "popular" to "Popular",
    "top_rated" to "Top Rated",
    "newest" to "Newest"
)

private val StudioBackdropOverlay = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian.copy(alpha = 0.72f),
        0.30f to CineObsidian.copy(alpha = 0.90f),
        0.65f to CineObsidian,
        1.0f to CineObsidian
    )
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StudioScreen(
    company: ProductionCompany,
    isNetwork: Boolean,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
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
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }

    var selectedType by rememberSaveable(company.id, isNetwork) {
        mutableStateOf(if (isNetwork) "tv" else "all")
    }
    var selectedSort by rememberSaveable(company.id, isNetwork) { mutableStateOf("popular") }
    var lastLoadedFilterKey by rememberSaveable(company.id, isNetwork) { mutableStateOf("") }
    var lastFocusedMediaKey by rememberSaveable(company.id, isNetwork) { mutableStateOf<String?>(null) }

    val cacheKey = remember(company.id, isNetwork) { "studio_${company.id}_$isNetwork" }
    val initialFilterKey = "$selectedType|$selectedSort"
    val initialCache = remember(cacheKey) {
        ScreenSessionCache.getPagedMedia(cacheKey)?.takeIf { it.filterKey == initialFilterKey && it.items.isNotEmpty() }
    }
    var results by remember(company.id, isNetwork) { mutableStateOf<List<MediaItem>>(initialCache?.items.orEmpty()) }
    var currentPage by remember(company.id, isNetwork) { mutableIntStateOf(initialCache?.page ?: 1) }
    var canLoadMore by remember(company.id, isNetwork) { mutableStateOf(initialCache?.canLoadMore ?: false) }
    var isLoading by remember(company.id, isNetwork) { mutableStateOf(initialCache == null) }
    var isLoadingMore by remember(company.id, isNetwork) { mutableStateOf(false) }
    var errorMessage by remember(company.id, isNetwork) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val gridState = rememberLazyGridState()
    val backFocusRequester = remember(company.id) { FocusRequester() }
    val targetCardFocus = remember(company.id) { FocusRequester() }
    var hasRestoredFocus by remember(company.id) { mutableStateOf(false) }
    val focusGuard = remember(company.id, isNetwork) { PendingFocusRestoreGuard(lastFocusedMediaKey) }

    val availableTypes = remember(isNetwork) {
        if (isNetwork) listOf("tv" to "TV Shows") else studioMediaTypes
    }

    LaunchedEffect(company.id, isNetwork, selectedType, selectedSort, reloadNonce) {
        val filterKey = "$selectedType|$selectedSort"
        val filterChanged = lastLoadedFilterKey.isNotEmpty() && lastLoadedFilterKey != filterKey
        lastLoadedFilterKey = filterKey
        if (filterChanged) {
            lastFocusedMediaKey = null
            focusGuard.markRestored()
        }

        val cached = if (reloadNonce == 0 && !filterChanged) {
            ScreenSessionCache.getPagedMedia(cacheKey)?.takeIf { it.filterKey == filterKey && it.items.isNotEmpty() }
        } else {
            null
        }
        if (cached != null) {
            results = cached.items.distinctBy { "${it.mediaType ?: "m"}_${it.id}" }
            currentPage = cached.page
            canLoadMore = cached.canLoadMore
            errorMessage = null
            isLoading = false
            isLoadingMore = false
            return@LaunchedEffect
        }

        isLoading = true
        isLoadingMore = false
        errorMessage = null
        currentPage = 1
        canLoadMore = false
        try {
            val paged = tmdb.discoverPaged(
                mediaType = if (isNetwork) "tv" else selectedType,
                sortMode = selectedSort,
                page = 1,
                companyId = if (isNetwork) null else company.id,
                networkId = if (isNetwork) company.id else null
            )
            val uniqueItems = paged.items.distinctBy { "${it.mediaType ?: "m"}_${it.id}" }
            results = uniqueItems
            currentPage = paged.page
            canLoadMore = paged.hasMore
            ScreenSessionCache.putPagedMedia(
                cacheKey,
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
            results = emptyList()
            canLoadMore = false
            errorMessage = e.localizedMessage ?: "Unable to load titles for ${company.name}."
        } finally {
            isLoading = false
        }
    }

    fun loadNextPage() {
        if (isLoading || isLoadingMore || !canLoadMore) return
        val nextPage = currentPage + 1
        val typeSnap = if (isNetwork) "tv" else selectedType
        val sortSnap = selectedSort
        val filterSnap = "$selectedType|$sortSnap"
        isLoadingMore = true
        scope.launch {
            try {
                val more = tmdb.discoverPaged(
                    mediaType = typeSnap,
                    sortMode = sortSnap,
                    page = nextPage,
                    companyId = if (isNetwork) null else company.id,
                    networkId = if (isNetwork) company.id else null
                )
                if ((isNetwork || selectedType == typeSnap) && selectedSort == sortSnap) {
                    val existingKeys = results.mapTo(HashSet(results.size)) { "${it.mediaType ?: "m"}:${it.id}" }
                    val uniqueMore = more.items.filter { existingKeys.add("${it.mediaType ?: "m"}:${it.id}") }
                    val updatedResults = if (uniqueMore.isNotEmpty()) results + uniqueMore else results
                    results = updatedResults
                    currentPage = more.page
                    val updatedCanLoadMore = more.hasMore && uniqueMore.isNotEmpty()
                    canLoadMore = updatedCanLoadMore
                    ScreenSessionCache.putPagedMedia(
                        cacheKey,
                        PagedMediaSnapshot(
                            filterKey = filterSnap,
                            items = updatedResults,
                            page = more.page,
                            canLoadMore = updatedCanLoadMore
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                canLoadMore = false
            } finally {
                isLoadingMore = false
            }
        }
    }

    LaunchedEffect(gridState, results, canLoadMore, isLoading, isLoadingMore) {
        if (isLoading || results.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalCount) ->
                if (lastVisible >= 1) {
                    prefetchPosterCards(context, results, lastVisible, count = 8)
                }
                if (canLoadMore && !isLoadingMore && totalCount > 1 && lastVisible >= (totalCount - 8).coerceAtLeast(1)) {
                    loadNextPage()
                }
            }
    }

    val targetResultIndex = remember(results, lastFocusedMediaKey) {
        val key = lastFocusedMediaKey
        if (key != null) {
            results.indexOfFirst { "${it.mediaType ?: "m"}-${it.id}" == key }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }
    }

    LaunchedEffect(isRouteActive, isLoading, results.size) {
        if (!isRouteActive) {
            hasRestoredFocus = false
            return@LaunchedEffect
        }
        if (isLoading || hasRestoredFocus) return@LaunchedEffect
        focusGuard.arm(lastFocusedMediaKey)
        if (results.isNotEmpty()) {
            gridState.scrollIfNeededForFocus(targetResultIndex + 1)
            val focused = requestFocusWithRetry(
                focusRequester = targetCardFocus,
                isStillValid = { isRouteActive }
            )
            if (focused) {
                hasRestoredFocus = true
            } else if (isRouteActive) {
                hasRestoredFocus = requestFocusWithRetry(
                    focusRequester = backFocusRequester,
                    maxAttempts = 6,
                    isStillValid = { isRouteActive }
                )
            }
        } else {
            hasRestoredFocus = requestFocusWithRetry(
                focusRequester = backFocusRequester,
                maxAttempts = 8,
                isStillValid = { isRouteActive }
            )
        }
        focusGuard.markRestored()
    }

    val logoRequest = remember(company.logoURL) {
        company.logoURL?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(280, 120)
                .scale(Scale.FIT)
                .build()
        }
    }
    val heroBackdropUrl = remember(results) {
        results.firstOrNull { !it.backdropURL.isNullOrBlank() }?.backdropURL
    }
    val backdropRequest = remember(heroBackdropUrl) {
        heroBackdropUrl?.let { url ->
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
    val subtitleText = remember(isNetwork, company.originCountry) {
        buildList {
            add(if (isNetwork) "TV Network" else "Production Studio")
            company.originCountry?.takeIf { it.isNotBlank() }?.let(::add)
        }.joinToString(" · ")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        if (backdropRequest != null) {
            val bgPainter = rememberAsyncImagePainter(model = backdropRequest)
            if (bgPainter.state !is AsyncImagePainter.State.Error) {
                Image(
                    painter = bgPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.28f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(StudioBackdropOverlay)
            )
        }

        val studioShimmerPhase = if (isLoading) rememberCineShimmerPhase() else null

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
            contentPadding = PaddingValues(
                start = hPad,
                end = hPad,
                top = viewport.verticalPadding,
                bottom = viewport.verticalPadding + 16.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing + 2.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer()
        ) {
            item(
                key = "studio_header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "studio_header"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CineTVIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack,
                            modifier = Modifier.focusRequester(backFocusRequester)
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(54.dp)
                                .width(108.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (logoRequest != null) CineLogoPlate else Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            if (logoRequest != null) {
                                val painter = rememberAsyncImagePainter(model = logoRequest)
                                if (painter.state is AsyncImagePainter.State.Error) {
                                    Icon(
                                        imageVector = Icons.Default.Business,
                                        contentDescription = null,
                                        tint = Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                } else {
                                    Image(
                                        painter = painter,
                                        contentDescription = company.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Business,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = company.name,
                                color = CineTextPrimary,
                                fontSize = 26.sp,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                color = CineTextSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.focusRestorer()
                        ) {
                            if (availableTypes.size > 1) {
                                items(availableTypes, key = { "stype_${it.first}" }) { (id, label) ->
                                    CineChip(
                                        text = label,
                                        isSelected = selectedType == id,
                                        onClick = { selectedType = id }
                                    )
                                }
                                item(key = "studio_filter_sep") {
                                    Spacer(
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .width(1.dp)
                                            .height(20.dp)
                                            .background(CineBorder)
                                    )
                                }
                            }
                            items(studioSorts, key = { "ssort_${it.first}" }) { (id, label) ->
                                CineChip(
                                    text = label,
                                    isSelected = selectedSort == id,
                                    onClick = { selectedSort = id }
                                )
                            }
                        }
                    }
                }
            }

            when {
                isLoading -> {
                    items(count = 12, key = { "studio_skel_$it" }, contentType = { "skeleton" }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(8.dp))
                                .cineShimmer(
                                    phaseProvider = { studioShimmerPhase?.value ?: 0f },
                                    baseColor = CineCard
                                )
                                .border(1.dp, CineBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        )
                    }
                }

                errorMessage != null -> {
                    item(
                        key = "studio_error",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "state"
                    ) {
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
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                color = CineTextSecondary,
                                fontSize = 14.sp
                            )
                            CineTVButton(
                                text = "Retry",
                                isPrimary = true,
                                onClick = { reloadNonce++ }
                            )
                        }
                    }
                }

                results.isEmpty() -> {
                    item(
                        key = "studio_empty",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "state"
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                        ) {
                            Text(
                                text = "No titles found for ${company.name}.",
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                            if (selectedType != "all" && !isNetwork) {
                                CineTVButton(
                                    text = "Show All",
                                    isPrimary = true,
                                    onClick = { selectedType = "all" }
                                )
                            }
                        }
                    }
                }

                else -> {
                    itemsIndexed(
                        items = results,
                        key = { _, it -> "studio_${company.id}_${it.mediaType ?: "m"}_${it.id}" },
                        contentType = { _, _ -> "poster_card" }
                    ) { index, media ->
                        val mediaKey = "${media.mediaType ?: "m"}-${media.id}"
                        val typeKey = if (media.resolvedMediaType == MediaType.TV) "tv" else "movie"
                        MoviePosterCardTV(
                            item = media,
                            cardKey = "studio_${company.id}_${typeKey}_${media.id}",
                            focusRequester = if (index == targetResultIndex) targetCardFocus else null,
                            surfaceModifier = Modifier.onFocusChanged {
                                if (it.hasFocus && focusGuard.shouldRecordFocus(mediaKey)) {
                                    lastFocusedMediaKey = mediaKey
                                }
                            },
                            libraryEntry = entries["$typeKey:${media.id}"],
                            progressItem = progressByKey["$typeKey:${media.id}"],
                            onClick = {
                                lastFocusedMediaKey = mediaKey
                                focusGuard.markRestored()
                                onOpenDetail(media)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (isLoadingMore) {
                        item(
                            key = "studio_loading_more",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "loading_more"
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CineAccentRed,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
