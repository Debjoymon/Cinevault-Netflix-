package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.LocalTVViewport

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SeeAllScreen(
    title: String,
    items: List<MediaItem>,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    isRouteActive: Boolean = true
) {
    BackHandler(enabled = isRouteActive, onBack = onBack)
    val store = CineVaultApplication.instance.libraryStore
    val entries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }
    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding

    val gridState = rememberLazyGridState()
    var lastFocusedKey by rememberSaveable(title) { mutableStateOf<String?>(null) }
    val targetCardFocus = remember(title) { FocusRequester() }
    val backFocus = remember(title) { FocusRequester() }
    var hasRestoredFocus by remember(title) { mutableStateOf(false) }
    val focusGuard = remember(title) { PendingFocusRestoreGuard(lastFocusedKey) }

    val uniqueItems = remember(items) {
        items.distinctBy { "${it.mediaType ?: "m"}-${it.id}" }
    }

    val targetIndex = remember(uniqueItems, lastFocusedKey) {
        val key = lastFocusedKey
        if (key != null) {
            uniqueItems.indexOfFirst { "${it.mediaType ?: "m"}-${it.id}" == key }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }
    }

    LaunchedEffect(isRouteActive, uniqueItems.size) {
        if (!isRouteActive) {
            hasRestoredFocus = false
            return@LaunchedEffect
        }
        if (hasRestoredFocus) return@LaunchedEffect
        focusGuard.arm(lastFocusedKey)
        if (uniqueItems.isNotEmpty()) {
            gridState.scrollIfNeededForFocus(targetIndex)
            val focused = requestFocusWithRetry(
                focusRequester = targetCardFocus,
                isStillValid = { isRouteActive }
            )
            if (focused) {
                hasRestoredFocus = true
            } else if (isRouteActive) {
                hasRestoredFocus = requestFocusWithRetry(
                    focusRequester = backFocus,
                    maxAttempts = 6,
                    isStillValid = { isRouteActive }
                )
            }
        } else {
            hasRestoredFocus = requestFocusWithRetry(
                focusRequester = backFocus,
                maxAttempts = 8,
                isStillValid = { isRouteActive }
            )
        }
        focusGuard.markRestored()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(if (viewport.isCompactHeight) 14.dp else 18.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .padding(horizontal = hPad, vertical = viewport.verticalPadding)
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
                modifier = Modifier.focusRequester(backFocus)
            )
            Text(
                text = title,
                color = CineTextPrimary,
                fontSize = 26.sp,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold
            )
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing + 2.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer()
        ) {
            itemsIndexed(
                items = uniqueItems,
                key = { _, it -> "${it.mediaType ?: "m"}-${it.id}" },
                contentType = { _, _ -> "poster_grid_item" }
            ) { index, item ->
                val itemKey = "${item.mediaType ?: "m"}-${item.id}"
                val typeKey = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
                MoviePosterCardTV(
                    item = item,
                    cardKey = "seeall_${title}_${typeKey}_${item.id}",
                    focusRequester = if (index == targetIndex) targetCardFocus else null,
                    surfaceModifier = Modifier.onFocusChanged {
                        if (it.hasFocus && focusGuard.shouldRecordFocus(itemKey)) {
                            lastFocusedKey = itemKey
                        }
                    },
                    libraryEntry = entries["$typeKey:${item.id}"],
                    progressItem = progressByKey["$typeKey:${item.id}"],
                    onClick = {
                        lastFocusedKey = itemKey
                        focusGuard.markRestored()
                        onOpenDetail(item)
                    }
                )
            }
        }
    }
}
