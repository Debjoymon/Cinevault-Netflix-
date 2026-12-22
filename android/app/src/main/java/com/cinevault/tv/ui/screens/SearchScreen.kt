package com.cinevault.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val movieGenres = listOf(
    "28" to "Action",
    "878" to "Sci-Fi",
    "16" to "Animation",
    "53" to "Thriller",
    "35" to "Comedy",
    "18" to "Drama",
    "27" to "Horror"
)

private val tvGenres = listOf(
    "10759" to "Action & Adv",
    "10765" to "Sci-Fi & Fantasy",
    "16" to "Animation",
    "80" to "Crime",
    "35" to "Comedy",
    "18" to "Drama"
)

private val keyboardRows = listOf(
    listOf("a", "b", "c", "d", "e", "f"),
    listOf("g", "h", "i", "j", "k", "l"),
    listOf("m", "n", "o", "p", "q", "r"),
    listOf("s", "t", "u", "v", "w", "x"),
    listOf("y", "z", "1", "2", "3", "4"),
    listOf("5", "6", "7", "8", "9", "0")
)

@Composable
fun SearchScreen(
    onOpenDetail: (MediaItem) -> Unit,
    onOpenPerson: (Int) -> Unit,
    onOpenBrowse: () -> Unit = {}
) {
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val scope = rememberCoroutineScope()

    val entries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val progressById = remember(continueWatching) { continueWatching.associateBy { it.tmdbId } }
    val recentSearches by store.recentSearches.collectAsState()
    val searchCategories = remember {
        listOf(
            "all" to "All",
            "movie" to "Movies",
            "tv" to "Series",
            "person" to "People"
        )
    }

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var recommendations by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // Preload default recommendations so the right pane is populated immediately on blank query.
    LaunchedEffect(Unit) {
        if (recommendations.isEmpty()) {
            runCatching { tmdb.search("", "movie", null) }
                .onSuccess { recommendations = it }
        }
    }

    LaunchedEffect(query, category, selectedGenre) {
        val trimmed = query.trim()
        val isDefaultRecommendations = trimmed.isEmpty() && category == "all" && selectedGenre == null
        if (isDefaultRecommendations) {
            searchError = null
            if (recommendations.isNotEmpty()) {
                results = recommendations
                isSearching = false
            } else {
                isSearching = true
                try {
                    val loaded = tmdb.search("", "movie", null)
                    recommendations = loaded
                    results = loaded
                } catch (e: Exception) {
                    results = emptyList()
                    searchError = e.localizedMessage ?: "Unable to load recommendations."
                }
                isSearching = false
            }
            return@LaunchedEffect
        }
        if (trimmed.isEmpty() && category == "person") {
            results = emptyList()
            searchError = null
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        searchError = null
        if (trimmed.isNotEmpty()) {
            delay(260L)
        }
        try {
            val effectiveCategory = if (trimmed.isEmpty() && category == "all" && selectedGenre != null) {
                "movie"
            } else {
                category
            }
            results = tmdb.search(trimmed, effectiveCategory, selectedGenre)
        } catch (e: Exception) {
            results = emptyList()
            searchError = e.localizedMessage ?: "Search failed."
        }
        isSearching = false
    }

    val activeGenreList = if (category == "tv") tvGenres else movieGenres
    val activeGenreLabel = activeGenreList.firstOrNull { it.first == selectedGenre }?.second
    val rightPaneTitle = when {
        query.trim().isNotEmpty() -> "Results for \"${query.trim()}\""
        category == "movie" && activeGenreLabel != null -> "$activeGenreLabel Movies"
        category == "movie" -> "Popular Movies"
        category == "tv" && activeGenreLabel != null -> "$activeGenreLabel Series"
        category == "tv" -> "Popular Series"
        category == "person" -> "Search People"
        activeGenreLabel != null -> "$activeGenreLabel Titles"
        else -> "Your Search Recommendations"
    }

    val hPad = 48.dp

    Row(
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .padding(
                start = hPad,
                end = hPad,
                top = 14.dp,
                bottom = 27.dp
            )
    ) {
        // Left rail: query input, Space/Delete/Clear, 6x6 TV keyboard grid, and quick shortcuts
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .width(264.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
        ) {
            var searchFocused by remember { mutableStateOf(false) }
            val searchShape = RoundedCornerShape(8.dp)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Search titles, people...",
                        color = CineTextSecondary,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = if (searchFocused) Color.White else CineAccentRed,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        val trimmed = query.trim()
                        if (trimmed.isNotEmpty()) {
                            store.addRecentSearch(trimmed)
                            scope.launch {
                                isSearching = true
                                searchError = null
                                try {
                                    results = tmdb.search(trimmed, category, selectedGenre)
                                } catch (e: Exception) {
                                    results = emptyList()
                                    searchError = e.localizedMessage ?: "Search failed."
                                }
                                isSearching = false
                            }
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CineCard,
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    focusedTextColor = CineTextPrimary,
                    unfocusedTextColor = CineTextPrimary,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = CineBorder,
                    cursorColor = CineAccentRed
                ),
                shape = searchShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { searchFocused = it.isFocused }
            )

            // Action row: Space / Backspace / Clear
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvSearchKey(
                    label = "Space",
                    onClick = { query += " " },
                    modifier = Modifier.weight(1.4f)
                )
                TvSearchIconKey(
                    icon = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    onClick = {
                        if (query.isNotEmpty()) query = query.dropLast(1)
                    },
                    modifier = Modifier.weight(1f)
                )
                TvSearchKey(
                    label = "Clear",
                    onClick = {
                        query = ""
                        selectedGenre = null
                        searchError = null
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // 6x6 A-Z + 0-9 D-pad keyboard grid
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                keyboardRows.forEach { rowKeys ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowKeys.forEach { keyChar ->
                            TvSearchKey(
                                label = keyChar,
                                onClick = { query += keyChar },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Quick category & browse shortcuts
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvShortcutItem(
                    text = "Browse Categories",
                    icon = Icons.Default.Explore,
                    isSelected = false,
                    onClick = onOpenBrowse
                )

                searchCategories.forEach { (id, label) ->
                    TvShortcutItem(
                        text = label,
                        isSelected = category == id && selectedGenre == null,
                        onClick = {
                            category = id
                            selectedGenre = null
                        }
                    )
                }

                if (recentSearches.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = "Recent",
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Clear",
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { store.clearRecentSearches() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    recentSearches.take(3).forEach { recent ->
                        TvShortcutItem(
                            text = recent,
                            icon = Icons.Default.History,
                            isSelected = false,
                            onClick = { query = recent }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Genres",
                    color = CineTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
                activeGenreList.forEach { (id, label) ->
                    TvShortcutItem(
                        text = label,
                        isSelected = selectedGenre == id,
                        onClick = {
                            if (category == "all" || category == "person") {
                                category = "movie"
                            }
                            selectedGenre = if (selectedGenre == id) null else id
                        }
                    )
                }
            }
        }

        // Right pane: Recommendations / Live search results in a 4-column poster grid
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = rightPaneTitle,
                    color = CineTextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSearching) {
                    CircularProgressIndicator(
                        color = CineAccentRed,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when {
                isSearching && results.isEmpty() -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = CineAccentRed)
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
                                tint = CineAccentRed,
                                modifier = Modifier.size(40.dp)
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
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No titles matching \"${query.trim()}\"",
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
                results.isEmpty() && category == "person" -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = "Type a name using the keyboard to find actors and directors.",
                            color = CineTextSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = results,
                            key = { "${it.mediaType ?: "m"}-${it.id}" },
                            contentType = { "search_result_${it.mediaType ?: "item"}" }
                        ) { item ->
                            if (item.resolvedMediaType == MediaType.PERSON) {
                                MoviePosterCardTV(
                                    item = item,
                                    cardKey = "search_person_${item.id}",
                                    showRatingBadge = false,
                                    onClick = { onOpenPerson(item.id) }
                                )
                            } else {
                                val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                                MoviePosterCardTV(
                                    item = item,
                                    cardKey = "search_${typeKey}_${item.id}",
                                    libraryEntry = entries["$typeKey:${item.id}"],
                                    progressItem = progressById[item.id],
                                    onClick = {
                                        if (query.trim().isNotEmpty()) {
                                            store.addRecentSearch(query.trim())
                                        }
                                        onOpenDetail(item)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSearchKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(durationMillis = 120),
        label = "tvSearchKeyBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isFocused) Color.Black else Color.White,
        animationSpec = tween(durationMillis = 120),
        label = "tvSearchKeyFg"
    )
    val shape = RoundedCornerShape(6.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                val s = if (isFocused) 1.06f else 1f
                scaleX = s
                scaleY = s
            }
            .height(32.dp)
            .clip(shape)
            .background(bgColor, shape)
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
            fontSize = 13.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun TvSearchIconKey(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(durationMillis = 120),
        label = "tvSearchIconKeyBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isFocused) Color.Black else Color.White,
        animationSpec = tween(durationMillis = 120),
        label = "tvSearchIconKeyFg"
    )
    val shape = RoundedCornerShape(6.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                val s = if (isFocused) 1.06f else 1f
                scaleX = s
                scaleY = s
            }
            .height(32.dp)
            .clip(shape)
            .background(bgColor, shape)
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
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun TvShortcutItem(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> Color.White.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "tvShortcutBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.Black
            isSelected -> Color.White
            else -> Color.White.copy(alpha = 0.80f)
        },
        animationSpec = tween(durationMillis = 120),
        label = "tvShortcutFg"
    )
    val shape = RoundedCornerShape(8.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(shape)
            .background(bgColor, shape)
            .then(
                if (isSelected && !isFocused) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), shape)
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
            .padding(horizontal = 10.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = text,
            color = fgColor,
            fontSize = 13.5.sp,
            fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
