package com.cinevault.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.LibrarySortMode
import com.cinevault.tv.data.LibraryTabKind
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVButtonRole
import com.cinevault.tv.ui.components.CineTVDialog
import com.cinevault.tv.ui.components.CineTVDialogButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.PosterQuickMenuDialog
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.viewmodel.LibraryViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun LibraryScreen(
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit = {},
    isRouteActive: Boolean = true,
    onFocusRestored: () -> Unit = {},
    libraryViewModel: LibraryViewModel = viewModel()
) {
    val app = CineVaultApplication.instance
    val store = app.libraryStore
    val scope = rememberCoroutineScope()

    val uiState by libraryViewModel.uiState.collectAsState()
    val libraryEntries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }
    val selectedTab = uiState.selectedTab
    val sortMode = uiState.sortMode

    var showClearDialog by remember { mutableStateOf(false) }
    var quickMenuItem by remember { mutableStateOf<MediaItem?>(null) }
    var quickMenuRestoreToken by remember { mutableIntStateOf(0) }
    var lastFocusedCardKey by rememberSaveable { mutableStateOf<String?>(null) }
    var lastFocusedCardIndex by rememberSaveable { mutableIntStateOf(0) }
    val liveFocusedCardKey = remember { arrayOf(lastFocusedCardKey) }
    val liveFocusedCardIndex = remember { intArrayOf(lastFocusedCardIndex) }
    DisposableEffect(Unit) {
        onDispose {
            val latestKey = liveFocusedCardKey[0]
            if (latestKey != lastFocusedCardKey) lastFocusedCardKey = latestKey
            val latestIdx = liveFocusedCardIndex[0]
            if (latestIdx != lastFocusedCardIndex) lastFocusedCardIndex = latestIdx
        }
    }
    var hasRestoredCardFocus by remember { mutableStateOf(false) }
    val latestUiState by rememberUpdatedState(uiState)

    val recentGridState = rememberLazyGridState()
    val filteredGridState = rememberLazyGridState()
    val targetCardFocus = remember { FocusRequester() }
    val clearButtonFocus = remember { FocusRequester() }
    val focusGuard = remember { PendingFocusRestoreGuard(lastFocusedCardKey) }
    val tabFocusRequesters = remember {
        LibraryTabKind.entries.associateWith { FocusRequester() }
    }

    val effectiveRecentTargetKey = remember(uiState.recentCards, lastFocusedCardKey, lastFocusedCardIndex) {
        if (uiState.recentCards.isEmpty()) null
        else {
            val exact = lastFocusedCardKey?.takeIf { k -> uiState.recentCards.any { "recent_${it.id}" == k } }
            exact ?: if (lastFocusedCardKey?.startsWith("recent_") == true) {
                "recent_${uiState.recentCards[lastFocusedCardIndex.coerceIn(0, uiState.recentCards.lastIndex)].id}"
            } else null
        }
    }

    val effectiveFilteredTargetKey = remember(uiState.filteredCards, selectedTab, lastFocusedCardKey, lastFocusedCardIndex) {
        if (uiState.filteredCards.isEmpty()) null
        else {
            val prefix = "${selectedTab.name}_"
            val exact = lastFocusedCardKey?.takeIf { k -> uiState.filteredCards.any { "$prefix${it.id}" == k } }
            exact ?: if (lastFocusedCardKey?.startsWith(prefix) == true) {
                "$prefix${uiState.filteredCards[lastFocusedCardIndex.coerceIn(0, uiState.filteredCards.lastIndex)].id}"
            } else null
        }
    }

    LaunchedEffect(isRouteActive, selectedTab, uiState.recentCards.size, uiState.filteredCards.size) {
        if (!isRouteActive) {
            hasRestoredCardFocus = false
            return@LaunchedEffect
        }
        if (hasRestoredCardFocus) return@LaunchedEffect

        when (selectedTab) {
            LibraryTabKind.RECENT -> {
                val targetKey = effectiveRecentTargetKey
                if (targetKey != null) {
                    val idx = uiState.recentCards.indexOfFirst { "recent_${it.id}" == targetKey }
                    if (idx >= 0) {
                        focusGuard.arm(targetKey)
                        recentGridState.scrollIfNeededForFocus(idx)
                        val ok = requestFocusWithRetry(
                            focusRequester = targetCardFocus,
                            isStillValid = { isRouteActive }
                        )
                        if (ok) hasRestoredCardFocus = true
                        focusGuard.markRestored()
                        onFocusRestored()
                        return@LaunchedEffect
                    }
                } else if (lastFocusedCardKey?.startsWith("recent_") == true) {
                    // Item was removed leaving the list empty; return focus cleanly to active tab.
                    focusGuard.markRestored()
                    requestFocusWithRetry(tabFocusRequesters.getValue(selectedTab), isStillValid = { isRouteActive })
                    hasRestoredCardFocus = true
                    onFocusRestored()
                    return@LaunchedEffect
                }
            }
            else -> {
                val targetKey = effectiveFilteredTargetKey
                if (targetKey != null) {
                    val idx = uiState.filteredCards.indexOfFirst { "${selectedTab.name}_${it.id}" == targetKey }
                    if (idx >= 0) {
                        focusGuard.arm(targetKey)
                        filteredGridState.scrollIfNeededForFocus(idx)
                        val ok = requestFocusWithRetry(
                            focusRequester = targetCardFocus,
                            isStillValid = { isRouteActive }
                        )
                        if (ok) hasRestoredCardFocus = true
                        focusGuard.markRestored()
                        onFocusRestored()
                        return@LaunchedEffect
                    }
                } else if (lastFocusedCardKey?.startsWith("${selectedTab.name}_") == true) {
                    // User removed the last saved item from this tab on Details; focus active tab.
                    focusGuard.markRestored()
                    requestFocusWithRetry(tabFocusRequesters.getValue(selectedTab), isStillValid = { isRouteActive })
                    hasRestoredCardFocus = true
                    onFocusRestored()
                    return@LaunchedEffect
                }
            }
        }
        focusGuard.markRestored()
        onFocusRestored()
    }

    LaunchedEffect(quickMenuRestoreToken) {
        if (quickMenuRestoreToken > 0) {
            withFrameNanos { }
            delay(35L)
            withFrameNanos { }
            val curState = latestUiState
            val hasCards = if (curState.selectedTab == LibraryTabKind.RECENT) {
                curState.recentCards.isNotEmpty()
            } else {
                curState.filteredCards.isNotEmpty()
            }
            if (hasCards) {
                val ok = requestFocusWithRetry(
                    focusRequester = targetCardFocus,
                    maxAttempts = 8,
                    isStillValid = { isRouteActive }
                )
                if (!ok) {
                    requestFocusWithRetry(
                        focusRequester = tabFocusRequesters.getValue(curState.selectedTab),
                        maxAttempts = 6,
                        isStillValid = { isRouteActive }
                    )
                }
            } else {
                requestFocusWithRetry(
                    focusRequester = tabFocusRequesters.getValue(curState.selectedTab),
                    maxAttempts = 6,
                    isStillValid = { isRouteActive }
                )
            }
        }
    }

    val viewport = LocalTVViewport.current
    val hPad = viewport.horizontalPadding

    Column(
        verticalArrangement = Arrangement.spacedBy(if (viewport.isCompactHeight) 12.dp else 16.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
            .padding(
                start = hPad,
                end = hPad,
                top = 12.dp,
                bottom = viewport.verticalPadding
            )
    ) {
        Text(
            text = "Library",
            color = CineTextPrimary,
            fontSize = 28.sp,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold
        )

        // Library Tab Switcher
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.focusRestorer()
        ) {
            items(LibraryTabKind.entries, key = { it.name }, contentType = { "tab_chip" }) { tab ->
                CineChip(
                    text = tab.label,
                    isSelected = selectedTab == tab,
                    onClick = { libraryViewModel.selectTab(tab) },
                    modifier = Modifier.focusRequester(tabFocusRequesters.getValue(tab))
                )
            }
        }

        when (selectedTab) {
            LibraryTabKind.RECENT -> {
                if (uiState.recentCards.isEmpty()) {
                    LibraryEmptyTV(
                        title = "No Recently Viewed Titles",
                        subtitle = "Movies and TV shows you inspect appear here for quick resuming."
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CineTVButton(
                            text = "Clear History",
                            onClick = { showClearDialog = true },
                            modifier = Modifier.focusRequester(clearButtonFocus)
                        )
                    }

                    LazyVerticalGrid(
                        state = recentGridState,
                        columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
                        verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing + 2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRestorer()
                    ) {
                        itemsIndexed(
                            items = uiState.recentCards,
                            key = { _, card -> card.id },
                            contentType = { _, _ -> "recent_card" }
                        ) { cardIdx, card ->
                            val cardFocusKey = "recent_${card.id}"
                            MoviePosterCardTV(
                                item = card.mediaItem,
                                cardKey = "lib_recent_${card.id}",
                                focusRequester = if (cardFocusKey == effectiveRecentTargetKey) targetCardFocus else null,
                                surfaceModifier = Modifier.onFocusChanged {
                                    if (it.hasFocus && focusGuard.shouldRecordFocus(cardFocusKey)) {
                                        liveFocusedCardKey[0] = cardFocusKey
                                        liveFocusedCardIndex[0] = cardIdx
                                    }
                                },
                                libraryEntry = card.libraryEntry,
                                progressItem = card.progressItem,
                                onClick = {
                                    liveFocusedCardKey[0] = cardFocusKey
                                    liveFocusedCardIndex[0] = cardIdx
                                    lastFocusedCardKey = cardFocusKey
                                    lastFocusedCardIndex = cardIdx
                                    onOpenDetail(card.mediaItem)
                                },
                                onLongClick = {
                                    liveFocusedCardKey[0] = cardFocusKey
                                    liveFocusedCardIndex[0] = cardIdx
                                    lastFocusedCardKey = cardFocusKey
                                    lastFocusedCardIndex = cardIdx
                                    quickMenuItem = card.mediaItem
                                }
                            )
                        }
                    }
                }
            }

            else -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRestorer()
                    ) {
                        items(LibrarySortMode.entries, key = { it.name }, contentType = { "sort_chip" }) { mode ->
                            CineChip(
                                text = mode.label,
                                isSelected = sortMode == mode,
                                onClick = { libraryViewModel.selectSortMode(mode) }
                            )
                        }
                    }
                    if (uiState.filteredCards.isNotEmpty()) {
                        CineTVButton(
                            text = "Clear ${selectedTab.label}",
                            onClick = { showClearDialog = true },
                            modifier = Modifier.focusRequester(clearButtonFocus)
                        )
                    }
                }

                if (uiState.filteredCards.isEmpty()) {
                    LibraryEmptyTV(
                        title = "No ${selectedTab.label} Titles Yet",
                        subtitle = "Select ${selectedTab.label} on any movie or TV series to save it here on your device."
                    )
                } else {
                    LazyVerticalGrid(
                        state = filteredGridState,
                        columns = GridCells.Adaptive(minSize = viewport.gridCardMinWidth),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(viewport.gridSpacing),
                        verticalArrangement = Arrangement.spacedBy(viewport.gridSpacing + 2.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRestorer()
                    ) {
                        itemsIndexed(
                            items = uiState.filteredCards,
                            key = { _, card -> card.id },
                            contentType = { _, _ -> "library_card" }
                        ) { cardIdx, card ->
                            val cardFocusKey = "${selectedTab.name}_${card.id}"
                            MoviePosterCardTV(
                                item = card.mediaItem,
                                cardKey = "lib_${selectedTab.name}_${card.id}",
                                focusRequester = if (cardFocusKey == effectiveFilteredTargetKey) targetCardFocus else null,
                                surfaceModifier = Modifier.onFocusChanged {
                                    if (it.hasFocus && focusGuard.shouldRecordFocus(cardFocusKey)) {
                                        liveFocusedCardKey[0] = cardFocusKey
                                        liveFocusedCardIndex[0] = cardIdx
                                    }
                                },
                                libraryEntry = card.libraryEntry,
                                progressItem = card.progressItem,
                                personalRating = card.personalRating,
                                onClick = {
                                    liveFocusedCardKey[0] = cardFocusKey
                                    liveFocusedCardIndex[0] = cardIdx
                                    lastFocusedCardKey = cardFocusKey
                                    lastFocusedCardIndex = cardIdx
                                    onOpenDetail(card.mediaItem)
                                },
                                onLongClick = {
                                    liveFocusedCardKey[0] = cardFocusKey
                                    liveFocusedCardIndex[0] = cardIdx
                                    lastFocusedCardKey = cardFocusKey
                                    lastFocusedCardIndex = cardIdx
                                    quickMenuItem = card.mediaItem
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    quickMenuItem?.let { item ->
        val mediaKey = "${item.resolvedMediaType.rawValue}:${item.id}"
        val entry = libraryEntries[mediaKey]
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

    if (showClearDialog) {
        val cancelDialogFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { cancelDialogFocus.requestFocus() }
        }
        val dismissAndRestore = {
            showClearDialog = false
            scope.launch {
                withFrameNanos { }
                runCatching { clearButtonFocus.requestFocus() }
            }
        }
        CineTVDialog(
            title = "Clear ${selectedTab.label}?",
            subtitle = "This removes all items from your ${selectedTab.label} tab on this device.",
            destructiveAccent = true,
            onDismissRequest = { dismissAndRestore() },
            actions = {
                CineTVDialogButton(
                    text = "Cancel",
                    role = CineTVButtonRole.SECONDARY,
                    onClick = { dismissAndRestore() },
                    modifier = Modifier.focusRequester(cancelDialogFocus)
                )
                CineTVDialogButton(
                    text = "Clear",
                    role = CineTVButtonRole.DESTRUCTIVE,
                    onClick = {
                        store.clearTab(selectedTab)
                        lastFocusedCardKey = null
                        showClearDialog = false
                        scope.launch {
                            withFrameNanos { }
                            runCatching { tabFocusRequesters.getValue(selectedTab).requestFocus() }
                        }
                    }
                )
            }
        )
    }
}

@Composable
private fun LibraryEmptyTV(title: String, subtitle: String) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 480.dp)
                .padding(horizontal = 16.dp)
        ) {
            Icon(Icons.Default.Bookmark, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(52.dp))
            Text(title, color = CineTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(subtitle, color = CineTextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}
