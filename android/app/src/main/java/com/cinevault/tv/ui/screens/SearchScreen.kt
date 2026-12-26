package com.cinevault.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SpaceBar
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.components.RestoreGridFocusEffect
import com.cinevault.tv.ui.components.prefetchPosterCards
import com.cinevault.tv.ui.components.rememberItemFocusRequesters
import com.cinevault.tv.ui.components.rememberPosterFocusMemory
import com.cinevault.tv.ui.components.requesterFor
import com.cinevault.tv.ui.components.stableMediaKey
import com.cinevault.tv.ui.theme.cineAccent
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.LocalTVViewport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val searchGenreShortcuts = listOf(
    Triple("35", "Comedies", "movie"),
    Triple("28", "Action", "movie"),
    Triple("10751", "Kids & Family", "movie"),
    Triple("27", "Horror", "movie"),
    Triple("99", "Documentaries", "movie"),
    Triple("878", "Sci-Fi", "movie"),
    Triple("18", "Dramas", "movie"),
    Triple("53", "Thrillers", "movie"),
    Triple("16", "Animation", "movie")
)

private val keyboardRows = listOf(
    listOf("a", "b", "c", "d", "e", "f"),
    listOf("g", "h", "i", "j", "k", "l"),
    listOf("m", "n", "o", "p", "q", "r"),
    listOf("s", "t", "u", "v", "w", "x"),
    listOf("y", "z", "1", "2", "3", "4"),
    listOf("5", "6", "7", "8", "9", "0")
)

private val KEY_BG_UNFOCUSED = Color(0xFF1F1F1F)
private val KEY_TEXT_UNFOCUSED = Color(0xFFC4C4C4)
private val KEY_DIVIDER = Color.Black
private val SEARCH_CARD_CORNER = 6.dp
private const val SEARCH_POSTER_W = 342
private const val SEARCH_POSTER_H = 513

@Composable
fun SearchScreen(
    onOpenDetail: (MediaItem) -> Unit,
    onOpenPerson: (Int) -> Unit,
    onOpenBrowse: () -> Unit = {},
    isRouteActive: Boolean = true
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore

    val recentSearches by store.recentSearches.collectAsState()
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var selectedGenreLabel by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var recommendations by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var recommendationsPage by remember { mutableIntStateOf(1) }
    var recommendationsHasMore by remember { mutableStateOf(true) }
    var currentPage by remember { mutableIntStateOf(1) }
    var canLoadMore by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val initialKeyRequester = remember { FocusRequester() }
    val focusMemory = rememberPosterFocusMemory("search")
    val posterRequesters = rememberItemFocusRequesters("search")
    val resultKeys = remember(results) { results.map(::stableMediaKey) }

    LaunchedEffect(Unit) {
        if (!focusMemory.hasPendingRestore) {
            runCatching { initialKeyRequester.requestFocus() }
        }
    }

    RestoreGridFocusEffect(
        isActive = isRouteActive,
        memory = focusMemory,
        gridState = gridState,
        itemKeys = resultKeys,
        requesters = posterRequesters,
        gridIndexOffset = 0
    )

    LaunchedEffect(query, category, selectedGenre) {
        val trimmed = query.trim()
        val isDefault = trimmed.isEmpty() && category == "all" && selectedGenre == null
        isLoadingMore = false
        if (isDefault) {
            searchError = null
            if (recommendations.isNotEmpty()) {
                results = recommendations
                currentPage = recommendationsPage
                canLoadMore = recommendationsHasMore
                isSearching = false
            } else {
                isSearching = true
                try {
                    val paged = tmdb.searchPaged("", "all", null, page = 1)
                    recommendations = paged.items
                    recommendationsPage = paged.page
                    recommendationsHasMore = paged.hasMore
                    results = paged.items
                    currentPage = paged.page
                    canLoadMore = paged.hasMore
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    results = emptyList()
                    canLoadMore = false
                    searchError = e.localizedMessage ?: "Unable to load recommendations."
                }
                isSearching = false
            }
            if (gridState.firstVisibleItemIndex > 0) {
                gridState.scrollToItem(0)
            }
            return@LaunchedEffect
        }
        isSearching = true
        searchError = null
        currentPage = 1
        canLoadMore = false
        if (trimmed.isNotEmpty()) {
            delay(160L)
        }
        try {
            val effectiveCategory = if (trimmed.isEmpty() && category == "all" && selectedGenre != null) {
                "movie"
            } else {
                category
            }
            val paged = tmdb.searchPaged(trimmed, effectiveCategory, selectedGenre, page = 1)
            results = paged.items
            currentPage = paged.page
            canLoadMore = paged.hasMore
            if (gridState.firstVisibleItemIndex > 0) {
                gridState.scrollToItem(0)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            results = emptyList()
            canLoadMore = false
            searchError = e.localizedMessage ?: "Search failed."
        }
        isSearching = false
    }

    fun loadNextPage() {
        if (isSearching || isLoadingMore || !canLoadMore) return
        val nextPage = currentPage + 1
        val querySnap = query
        val trimmed = querySnap.trim()
        val categorySnap = category
        val genreSnap = selectedGenre
        val isDefault = trimmed.isEmpty() && categorySnap == "all" && genreSnap == null
        isLoadingMore = true
        scope.launch {
            try {
                val effectiveCategory = if (trimmed.isEmpty() && categorySnap == "all" && genreSnap != null) {
                    "movie"
                } else {
                    categorySnap
                }
                val paged = tmdb.searchPaged(trimmed, effectiveCategory, genreSnap, page = nextPage)
                if (query == querySnap && category == categorySnap && selectedGenre == genreSnap) {
                    val existingKeys = results.mapTo(HashSet(results.size)) { "${it.mediaType ?: "m"}-${it.id}" }
                    val uniqueMore = paged.items.filter { existingKeys.add("${it.mediaType ?: "m"}-${it.id}") }
                    val updated = if (uniqueMore.isNotEmpty()) results + uniqueMore else results
                    results = updated
                    currentPage = paged.page
                    canLoadMore = paged.hasMore && uniqueMore.isNotEmpty()
                    if (isDefault) {
                        recommendations = updated
                        recommendationsPage = paged.page
                        recommendationsHasMore = canLoadMore
                    }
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

    LaunchedEffect(gridState, results, canLoadMore, isSearching, isLoadingMore) {
        if (isSearching || results.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, totalCount) ->
                if (lastVisible >= 0) {
                    prefetchPosterCards(context, results, lastVisible + 1, count = 8)
                }
                if (canLoadMore && !isLoadingMore && totalCount > 0 && lastVisible >= (totalCount - 8).coerceAtLeast(0)) {
                    loadNextPage()
                }
            }
    }

    val rightPaneTitle = when {
        query.trim().isNotEmpty() -> query
        selectedGenreLabel != null -> selectedGenreLabel.orEmpty()
        category == "movie" -> "Movies"
        category == "tv" -> "Series"
        else -> "Your Search Recommendations"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding
    val leftRailWidth = (maxWidth * 0.22f).coerceIn(164.dp, 280.dp)
    val paneGap = (maxWidth * 0.030f).coerceIn(16.dp, 40.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(paneGap),
        modifier = Modifier
            .fillMaxSize()
            .padding(start = hPad, end = hPad, top = 12.dp, bottom = 0.dp)
            .onPreviewKeyEvent { event ->
                // Allow hardware keyboard typing seamlessly even without a visible text box.
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Backspace -> {
                        if (query.isNotEmpty()) {
                            query = query.dropLast(1)
                            true
                        } else {
                            false
                        }
                    }
                    Key.Spacebar -> {
                        if (query.isNotEmpty()) {
                            query += " "
                            true
                        } else {
                            false
                        }
                    }
                    else -> {
                        val ch = event.nativeKeyEvent.unicodeChar
                        if (ch in 32..126 && !event.nativeKeyEvent.isCtrlPressed && !event.nativeKeyEvent.isAltPressed) {
                            query += ch.toChar().lowercaseChar()
                            selectedGenre = null
                            selectedGenreLabel = null
                            true
                        } else {
                            false
                        }
                    }
                }
            }
    ) {
        // Left rail: connected sharp-edge TV keypad + plain genre shortcut list
        Column(
            modifier = Modifier
                .width(leftRailWidth)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(bottom = viewport.verticalPadding)
        ) {
            // Connected keypad grid (black 1.5dp dividers between flush charcoal cells)
            Column(
                verticalArrangement = Arrangement.spacedBy(1.5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KEY_DIVIDER)
            ) {
                // Top row: EXACTLY 2 wide equal keys (Space bar icon + Backspace icon)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ConnectedIconKey(
                        icon = Icons.Default.SpaceBar,
                        contentDescription = "Space",
                        onClick = { query += " " },
                        modifier = Modifier.weight(1f)
                    )
                    ConnectedIconKey(
                        icon = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        onClick = {
                            if (query.isNotEmpty()) query = query.dropLast(1)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // 6x6 A-Z + 1-9,0 grid
                keyboardRows.forEachIndexed { rowIdx, rowKeys ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowKeys.forEachIndexed { colIdx, keyChar ->
                            val reqModifier = if (rowIdx == 0 && colIdx == 0) {
                                Modifier.focusRequester(initialKeyRequester)
                            } else {
                                Modifier
                            }
                            ConnectedCharKey(
                                label = keyChar,
                                onClick = {
                                    query += keyChar
                                    selectedGenre = null
                                    selectedGenreLabel = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .then(reqModifier)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Plain left-aligned genre/category shortcuts (zero icons, zero borders, zero pill clutter)
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (query.isNotEmpty()) {
                    PlainSearchLinkRow(
                        text = "Clear Search",
                        isSelected = false,
                        onClick = {
                            query = ""
                            selectedGenre = null
                            selectedGenreLabel = null
                            category = "all"
                            searchError = null
                        }
                    )
                }

                searchGenreShortcuts.forEach { (id, label, mediaCat) ->
                    PlainSearchLinkRow(
                        text = label,
                        isSelected = selectedGenre == id && query.isEmpty(),
                        onClick = {
                            query = ""
                            if (selectedGenre == id) {
                                selectedGenre = null
                                selectedGenreLabel = null
                                category = "all"
                            } else {
                                category = mediaCat
                                selectedGenre = id
                                selectedGenreLabel = label
                            }
                        }
                    )
                }

                PlainSearchLinkRow(
                    text = "Series",
                    isSelected = category == "tv" && selectedGenre == null && query.isEmpty(),
                    onClick = {
                        query = ""
                        selectedGenre = null
                        selectedGenreLabel = null
                        category = if (category == "tv") "all" else "tv"
                    }
                )

                PlainSearchLinkRow(
                    text = "Movies",
                    isSelected = category == "movie" && selectedGenre == null && query.isEmpty(),
                    onClick = {
                        query = ""
                        selectedGenre = null
                        selectedGenreLabel = null
                        category = if (category == "movie") "all" else "movie"
                    }
                )

                PlainSearchLinkRow(
                    text = "Browse Categories",
                    isSelected = false,
                    onClick = onOpenBrowse
                )

                if (recentSearches.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Recent",
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                    recentSearches.take(4).forEach { recent ->
                        PlainSearchLinkRow(
                            text = recent,
                            isSelected = query == recent,
                            onClick = {
                                selectedGenre = null
                                selectedGenreLabel = null
                                query = recent
                            }
                        )
                    }
                }
            }
        }

        // Right pane: Heading + clean 4-column pure poster wall (no rating badges, no titles/years below)
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (query.trim().isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = rightPaneTitle,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSearching) {
                    CircularProgressIndicator(
                        color = cineAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when {
                isSearching && results.isEmpty() -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = cineAccent)
                    }
                }
                searchError != null -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = cineAccent,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = searchError.orEmpty(),
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
                results.isEmpty() && query.trim().isNotEmpty() -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = CineTextSecondary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = "No titles matching \"${query.trim()}\"",
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(viewport.searchColumns),
                        contentPadding = PaddingValues(top = 2.dp, bottom = viewport.verticalPadding),
                        horizontalArrangement = Arrangement.spacedBy((viewport.gridSpacing * 0.65f).coerceIn(8.dp, 14.dp)),
                        verticalArrangement = Arrangement.spacedBy((viewport.gridSpacing * 0.65f).coerceIn(8.dp, 14.dp)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = results,
                            key = { _, it -> "${it.mediaType ?: "m"}-${it.id}" },
                            contentType = { _, it -> "search_poster_${it.mediaType ?: "item"}" }
                        ) { index, item ->
                            val stableKey = stableMediaKey(item)
                            SearchPosterTile(
                                item = item,
                                focusRequester = posterRequesters.requesterFor(stableKey),
                                onClick = {
                                    focusMemory.recordSelection(item, index)
                                    if (item.resolvedMediaType == MediaType.PERSON) {
                                        onOpenPerson(item.id)
                                    } else {
                                        if (query.trim().isNotEmpty()) {
                                            store.addRecentSearch(query.trim())
                                        }
                                        onOpenDetail(item)
                                    }
                                }
                            )
                        }
                        if (isLoadingMore) {
                            item(
                                key = "search_loading_more",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "search_footer"
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = cineAccent,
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
private fun ConnectedCharKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else KEY_BG_UNFOCUSED,
        animationSpec = tween(durationMillis = 70),
        label = "connectedCharKeyBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isFocused) Color.Black else KEY_TEXT_UNFOCUSED,
        animationSpec = tween(durationMillis = 70),
        label = "connectedCharKeyFg"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(33.dp)
            .background(bgColor)
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 15.5.sp,
            fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun ConnectedIconKey(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else KEY_BG_UNFOCUSED,
        animationSpec = tween(durationMillis = 70),
        label = "connectedIconKeyBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isFocused) Color.Black else KEY_TEXT_UNFOCUSED,
        animationSpec = tween(durationMillis = 70),
        label = "connectedIconKeyFg"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(33.dp)
            .background(bgColor)
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fgColor,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun PlainSearchLinkRow(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.Transparent,
        animationSpec = tween(durationMillis = 75),
        label = "plainSearchLinkBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.Black
            isSelected -> Color.White
            else -> Color.White.copy(alpha = 0.78f)
        },
        animationSpec = tween(durationMillis = 75),
        label = "plainSearchLinkFg"
    )

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = text,
            color = fgColor,
            fontSize = 14.5.sp,
            fontWeight = if (isFocused || isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchPosterTile(
    item: MediaItem,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val isPerson = item.resolvedMediaType == MediaType.PERSON
    val imageUrl = item.cardPosterURL ?: item.posterURL
    val shape = RoundedCornerShape(SEARCH_CARD_CORNER)

    val request = remember(imageUrl) {
        imageUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(SEARCH_POSTER_W, SEARCH_POSTER_H)
                .scale(Scale.FILL)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(CineCard)
            .then(
                if (isFocused) {
                    Modifier.border(2.5.dp, Color.White, shape)
                } else {
                    Modifier
                }
            )
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        if (request != null) {
            val painter = rememberAsyncImagePainter(model = request)
            if (painter.state is AsyncImagePainter.State.Error) {
                PosterFallbackBox(title = item.displayTitle)
            } else {
                Image(
                    painter = painter,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            PosterFallbackBox(title = item.displayTitle)
        }

        // Only show a bottom name gradient for person headshots (posters are pure art like the target UI).
        if (isPerson) {
            Box(
                contentAlignment = Alignment.BottomStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text(
                    text = item.displayTitle,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
