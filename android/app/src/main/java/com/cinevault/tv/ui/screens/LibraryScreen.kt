package com.cinevault.tv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.LibrarySortMode
import com.cinevault.tv.data.LibraryTabKind
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.OfflineDownloadItem
import com.cinevault.tv.model.OfflineDownloadState
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.components.tvDialogButtonFocusHighlight
import com.cinevault.tv.ui.player.ExoPlayerScreen
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun LibraryScreen(
    onOpenDetail: (MediaItem) -> Unit,
    isRouteActive: Boolean = true,
    onFocusRestored: () -> Unit = {},
    libraryViewModel: LibraryViewModel = viewModel()
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val store = app.libraryStore
    val downloadManager = app.downloadManager
    val scope = rememberCoroutineScope()

    val uiState by libraryViewModel.uiState.collectAsState()
    val downloads by downloadManager.downloads.collectAsState()
    val selectedTab = uiState.selectedTab
    val sortMode = uiState.sortMode

    var showClearDialog by remember { mutableStateOf(false) }
    var offlinePlayItem by remember { mutableStateOf<OfflineDownloadItem?>(null) }
    var offlineError by remember { mutableStateOf<String?>(null) }
    var lastFocusedCardKey by rememberSaveable { mutableStateOf<String?>(null) }
    var lastFocusedCardIndex by rememberSaveable { mutableIntStateOf(0) }
    var lastFocusedDownloadId by rememberSaveable { mutableStateOf<String?>(null) }
    var hasRestoredCardFocus by remember { mutableStateOf(false) }

    val downloadsListState = rememberLazyListState()
    val recentGridState = rememberLazyGridState()
    val filteredGridState = rememberLazyGridState()
    val targetCardFocus = remember { FocusRequester() }
    val targetDownloadFocus = remember { FocusRequester() }
    val clearButtonFocus = remember { FocusRequester() }
    val focusGuard = remember { PendingFocusRestoreGuard(lastFocusedCardKey ?: lastFocusedDownloadId) }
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

    val effectiveDownloadTargetId = remember(downloads, lastFocusedDownloadId) {
        if (downloads.isEmpty()) null
        else lastFocusedDownloadId?.takeIf { id -> downloads.any { it.id == id } }
    }

    LaunchedEffect(isRouteActive, selectedTab, uiState.recentCards.size, uiState.filteredCards.size, downloads.size, offlinePlayItem) {
        if (!isRouteActive || offlinePlayItem != null) {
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
                            isStillValid = { isRouteActive && offlinePlayItem == null }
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
            LibraryTabKind.DOWNLOADS -> {
                val targetDlId = effectiveDownloadTargetId
                if (targetDlId != null) {
                    val idx = downloads.indexOfFirst { it.id == targetDlId }
                    if (idx >= 0) {
                        focusGuard.arm("dl_$targetDlId")
                        downloadsListState.scrollIfNeededForFocus(idx)
                        val ok = requestFocusWithRetry(
                            focusRequester = targetDownloadFocus,
                            isStillValid = { isRouteActive && offlinePlayItem == null }
                        )
                        if (ok) hasRestoredCardFocus = true
                        focusGuard.markRestored()
                        onFocusRestored()
                        return@LaunchedEffect
                    }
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
                            isStillValid = { isRouteActive && offlinePlayItem == null }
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

    if (offlinePlayItem != null) {
        val dl = offlinePlayItem!!
        val dlMediaType = if (dl.mediaType == "tv") MediaType.TV else MediaType.MOVIE
        val savedResume = if (dl.tmdbId > 0) {
            store.savedProgress(dl.tmdbId, dlMediaType, null, null)?.positionSeconds
        } else null
        ExoPlayerScreen(
            streamUrl = dl.localUriString ?: dl.sourceURLString,
            title = dl.title,
            subtitle = dl.subtitle ?: "Offline Media3 Cache",
            resumeTimeSeconds = savedResume,
            nextEpisodeLabel = null,
            externalSubtitles = emptyList(),
            onSaveProgress = { pos, dur ->
                if (dl.tmdbId > 0) {
                    store.savePlaybackProgress(
                        target = WatchTarget(
                            tmdbId = dl.tmdbId,
                            mediaType = dlMediaType,
                            title = dl.title,
                            year = "",
                            posterPath = dl.posterPath
                        ),
                        streamURL = dl.localUriString ?: dl.sourceURLString,
                        streamTitle = "Offline Cache",
                        positionSeconds = pos,
                        durationSeconds = dur
                    )
                }
            },
            onPlayNextEpisode = null,
            onCloseWithError = { err ->
                if (!err.isNullOrBlank()) offlineError = err
                offlinePlayItem = null
            }
        )
        return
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
            LibraryTabKind.DOWNLOADS -> {
                if (downloads.isEmpty()) {
                    LibraryEmptyTV(
                        title = "No Offline Downloads Yet",
                        subtitle = "Press the Download button next to any stream in Watch to cache it via Media3 for offline TV playback."
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${downloads.size} cached media item(s)", color = CineTextSecondary, fontSize = 14.sp)
                        CineTVButton(
                            text = "Clear Downloads",
                            onClick = { showClearDialog = true },
                            modifier = Modifier.focusRequester(clearButtonFocus)
                        )
                    }

                    offlineError?.let {
                        Text(it, color = Color(0xFFFF9800), fontSize = 13.sp)
                    }

                    LazyColumn(
                        state = downloadsListState,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRestorer()
                    ) {
                        items(downloads, key = { it.id }, contentType = { "download_card" }) { dl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CineCard)
                                    .border(1.dp, CineBorder, RoundedCornerShape(8.dp))
                                    .padding(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(94.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    val posterRequest = remember(dl.cardPosterURL) {
                                        dl.cardPosterURL?.let { url ->
                                            ImageRequest.Builder(context)
                                                .data(url)
                                                .crossfade(true)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .size(160, 240)
                                                .scale(Scale.FILL)
                                                .build()
                                        }
                                    }
                                    if (posterRequest != null) {
                                        val painter = rememberAsyncImagePainter(model = posterRequest)
                                        if (painter.state is AsyncImagePainter.State.Error) {
                                            PosterFallbackBox(title = dl.title)
                                        } else {
                                            Image(
                                                painter = painter,
                                                contentDescription = dl.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(CineCard)
                                            )
                                        }
                                    } else {
                                        PosterFallbackBox(title = dl.title)
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dl.title,
                                        color = CineTextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    dl.subtitle?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, color = CineTextSecondary, fontSize = 13.sp)
                                    }
                                    when (dl.state) {
                                        OfflineDownloadState.DOWNLOADING -> {
                                            LinearProgressIndicator(
                                                progress = { dl.progress.toFloat().coerceIn(0f, 1f) },
                                                color = CineAccentRed,
                                                trackColor = CineObsidian,
                                                modifier = Modifier.fillMaxWidth(0.75f)
                                            )
                                            Text("Caching Media3 · ${(dl.progress * 100).toInt()}%", color = CineTextSecondary, fontSize = 12.sp)
                                        }
                                        OfflineDownloadState.COMPLETED -> {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(16.dp))
                                                Text("Ready Offline", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OfflineDownloadState.FAILED -> {
                                            Text(dl.errorMessage ?: "Download failed", color = Color(0xFFFF9800), fontSize = 12.sp)
                                        }
                                    }

                                }

                                if (dl.state == OfflineDownloadState.COMPLETED) {
                                        CineTVButton(
                                            text = "Play Offline",
                                            icon = Icons.Default.PlayArrow,
                                            isPrimary = true,
                                            onClick = {
                                                lastFocusedDownloadId = dl.id
                                                offlineError = null
                                                offlinePlayItem = dl
                                            },
                                            modifier = Modifier
                                                .then(if (dl.id == effectiveDownloadTargetId) Modifier.focusRequester(targetDownloadFocus) else Modifier)
                                                .onFocusChanged {
                                                    if (it.hasFocus && focusGuard.shouldRecordFocus("dl_${dl.id}")) {
                                                        lastFocusedDownloadId = dl.id
                                                    }
                                                }
                                        )
                                    }

                                    CineTVIconButton(
                                        icon = Icons.Default.Delete,
                                        contentDescription = "Delete download",
                                        onClick = { downloadManager.cancelOrDelete(dl.id) },
                                        modifier = Modifier
                                            .then(
                                                if (dl.state != OfflineDownloadState.COMPLETED && dl.id == effectiveDownloadTargetId) {
                                                    Modifier.focusRequester(targetDownloadFocus)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .onFocusChanged {
                                                if (it.hasFocus && focusGuard.shouldRecordFocus("dl_${dl.id}")) {
                                                    lastFocusedDownloadId = dl.id
                                                }
                                            }
                                    )
                            }
                        }
                    }
                }
            }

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
                        items(uiState.recentCards, key = { it.id }, contentType = { "recent_card" }) { card ->
                            val cardFocusKey = "recent_${card.id}"
                            val cardIdx = uiState.recentCards.indexOf(card).coerceAtLeast(0)
                            MoviePosterCardTV(
                                item = card.mediaItem,
                                cardKey = "lib_recent_${card.id}",
                                focusRequester = if (cardFocusKey == effectiveRecentTargetKey) targetCardFocus else null,
                                surfaceModifier = Modifier.onFocusChanged {
                                    if (it.hasFocus && focusGuard.shouldRecordFocus(cardFocusKey)) {
                                        lastFocusedCardKey = cardFocusKey
                                        lastFocusedCardIndex = cardIdx
                                    }
                                },
                                libraryEntry = card.libraryEntry,
                                progressItem = card.progressItem,
                                onClick = {
                                    lastFocusedCardKey = cardFocusKey
                                    lastFocusedCardIndex = cardIdx
                                    onOpenDetail(card.mediaItem)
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
                        items(uiState.filteredCards, key = { it.id }, contentType = { "library_card" }) { card ->
                            val cardFocusKey = "${selectedTab.name}_${card.id}"
                            val cardIdx = uiState.filteredCards.indexOf(card).coerceAtLeast(0)
                            MoviePosterCardTV(
                                item = card.mediaItem,
                                cardKey = "lib_${selectedTab.name}_${card.id}",
                                focusRequester = if (cardFocusKey == effectiveFilteredTargetKey) targetCardFocus else null,
                                surfaceModifier = Modifier.onFocusChanged {
                                    if (it.hasFocus && focusGuard.shouldRecordFocus(cardFocusKey)) {
                                        lastFocusedCardKey = cardFocusKey
                                        lastFocusedCardIndex = cardIdx
                                    }
                                },
                                libraryEntry = card.libraryEntry,
                                progressItem = card.progressItem,
                                personalRating = card.personalRating,
                                onClick = {
                                    lastFocusedCardKey = cardFocusKey
                                    lastFocusedCardIndex = cardIdx
                                    onOpenDetail(card.mediaItem)
                                }
                            )
                        }
                    }
                }
            }
        }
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
        AlertDialog(
            onDismissRequest = { dismissAndRestore() },
            containerColor = CineCard,
            titleContentColor = CineTextPrimary,
            textContentColor = CineTextSecondary,
            title = { Text("Clear ${selectedTab.label}?") },
            text = { Text("This removes all items from your ${selectedTab.label} tab on this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (selectedTab == LibraryTabKind.DOWNLOADS) {
                            downloadManager.clearAll()
                        } else {
                            store.clearTab(selectedTab)
                        }
                        lastFocusedCardKey = null
                        showClearDialog = false
                        scope.launch {
                            withFrameNanos { }
                            runCatching { tabFocusRequesters.getValue(selectedTab).requestFocus() }
                        }
                    },
                    modifier = Modifier.tvDialogButtonFocusHighlight()
                ) {
                    Text("Clear", color = CineAccentRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { dismissAndRestore() },
                    modifier = Modifier
                        .focusRequester(cancelDialogFocus)
                        .tvDialogButtonFocusHighlight()
                ) {
                    Text("Cancel", color = Color.White)
                }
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
