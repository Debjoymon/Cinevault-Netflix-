@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalActiveSharedCardKey
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.showcaseCardKeyFor
import com.cinevault.tv.ui.components.tvDialogButtonFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.util.PerfLogger
import com.cinevault.tv.viewmodel.HomeCategory
import com.cinevault.tv.viewmodel.HomeRow
import com.cinevault.tv.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    category: HomeCategory = HomeCategory.HOME,
    onSelectCategory: (HomeCategory) -> Unit = {},
    onOpenDetail: (MediaItem) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit,
    onOpenPlatform: (StreamingPlatform, String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenMyList: () -> Unit = {},
    onMoveToTopNav: () -> Boolean = { false },
    onHasRowsChanged: (Boolean) -> Unit = {},
    focusContentTrigger: Int = 0,
    suppressInitialFocus: Boolean = false,
    sharedTrailerPlayerHolder: TrailerPreviewPlayerHolder? = null,
    isRouteActive: Boolean = true,
    onFocusRestored: () -> Unit = {},
    homeViewModel: HomeViewModel = viewModel()
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val store = app.libraryStore
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(category) {
        homeViewModel.selectCategory(category)
    }

    val uiState by homeViewModel.uiState.collectAsState()
    val hasRows = uiState.feed != null && uiState.rows.isNotEmpty()
    LaunchedEffect(hasRows) {
        onHasRowsChanged(hasRows)
    }
    LaunchedEffect(hasRows, uiState.isFromCache) {
        if (hasRows) {
            withFrameNanos { }
            if (PerfLogger.markHomeRowsVisible(uiState.rows.size, uiState.isFromCache)) {
                (context as? Activity)?.reportFullyDrawn()
            }
        }
    }
    val pendingFocusRestoreKey by homeViewModel.pendingFocusRestoreKey.collectAsState()
    val autoplayPreviews by app.layoutModeStore.autoplayPreviews.collectAsState()
    val networkConnected by app.networkMonitor.isConnected.collectAsState()

    var pendingRemoveContinue by remember { mutableStateOf<PlaybackProgressItem?>(null) }
    var dialogRestoreFocusTrigger by remember { mutableIntStateOf(0) }

    val trailerRepository = app.trailerRepository
    val localTrailerPlayerHolder = if (sharedTrailerPlayerHolder == null) {
        remember(context.applicationContext) {
            TrailerPreviewPlayerHolder(context.applicationContext) { app.baseOkHttpClient }
        }
    } else {
        null
    }
    val trailerPlayerHolder = sharedTrailerPlayerHolder ?: localTrailerPlayerHolder!!
    val isSharedHolder = sharedTrailerPlayerHolder != null
    val activeSharedCardKey = LocalActiveSharedCardKey.current

    fun stopHomePreviews() {
        trailerPlayerHolder.stopAndDetachIf { !it.startsWith("detail_") }
    }

    fun openDetailFromHome(item: MediaItem, cardKey: String) {
        stopHomePreviews()
        activeSharedCardKey?.value = cardKey
        homeViewModel.recordCardSelection(cardKey)
        onOpenDetail(item)
    }

    fun openDetailFromHero(item: MediaItem, heroIdx: Int, buttonIdx: Int) {
        stopHomePreviews()
        activeSharedCardKey?.value = null
        homeViewModel.recordHeroSelection(uiState.category, heroIdx, buttonIdx)
        onOpenDetail(item)
    }

    fun openWatchFromHero(target: WatchTarget, heroIdx: Int, buttonIdx: Int) {
        stopHomePreviews()
        homeViewModel.recordHeroSelection(uiState.category, heroIdx, buttonIdx)
        onOpenWatch(target)
    }

    fun resumeContinueWatching(item: MediaItem, cardKey: String) {
        val key = "${item.resolvedMediaType.rawValue}:${item.id}"
        val progress = uiState.progressByKey[key]
        if (progress != null) {
            stopHomePreviews()
            homeViewModel.recordCardSelection(cardKey)
            onOpenWatch(progress.toWatchTarget())
        } else {
            openDetailFromHome(item, cardKey)
        }
    }

    LaunchedEffect(isRouteActive) {
        if (!isRouteActive) {
            stopHomePreviews()
        }
    }

    DisposableEffect(lifecycleOwner, trailerPlayerHolder, isSharedHolder, isRouteActive) {
        val observer = LifecycleEventObserver { _, event ->
            if (isRouteActive && (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP)) {
                trailerPlayerHolder.pauseForLifecycle()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isSharedHolder) {
                stopHomePreviews()
            }
        }
    }

    DisposableEffect(localTrailerPlayerHolder) {
        onDispose {
            localTrailerPlayerHolder?.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        when {
            uiState.isLoading && uiState.feed == null -> HomeSkeletonTV()
            uiState.errorMessage != null && uiState.feed == null -> HomeErrorTV(
                message = uiState.errorMessage ?: "Unable to load feed",
                isKeyMissing = uiState.isKeyMissing,
                onOpenSettings = onOpenSettings,
                onRetry = { homeViewModel.loadFeed(forceRefresh = true) }
            )
            uiState.feed != null -> {
                TVShowcaseHomeContent(
                    category = uiState.category,
                    isCategorySynced = uiState.category == category,
                    rows = uiState.rows,
                    progressByKey = uiState.progressByKey,
                    providerLogos = uiState.providerLogos,
                    pendingFocusRestoreKey = pendingFocusRestoreKey,
                    autoplayPreviews = autoplayPreviews,
                    networkConnected = networkConnected,
                    isRouteActive = isRouteActive,
                    focusContentTrigger = focusContentTrigger + dialogRestoreFocusTrigger,
                    suppressInitialFocus = suppressInitialFocus,
                    trailerRepository = trailerRepository,
                    trailerPlayerHolder = trailerPlayerHolder,
                    onClearPendingFocusRestore = { homeViewModel.clearPendingFocusRestore() },
                    onFocusRestored = onFocusRestored,
                    getShowcaseState = { homeViewModel.getShowcaseState(it) },
                    onSaveShowcaseState = { cat, state -> homeViewModel.saveShowcaseState(cat, state) },
                    onStopHomePreviews = ::stopHomePreviews,
                    onMoveToTopNav = onMoveToTopNav,
                    onOpenDetail = ::openDetailFromHome,
                    onOpenHeroDetail = ::openDetailFromHero,
                    onOpenHeroWatch = ::openWatchFromHero,
                    onResumeContinueWatching = ::resumeContinueWatching,
                    onOpenWatch = { target ->
                        stopHomePreviews()
                        onOpenWatch(target)
                    },
                    onOpenPlatform = { platform, cardKey ->
                        stopHomePreviews()
                        homeViewModel.recordCardSelection(cardKey)
                        val initialType = when (uiState.category) {
                            HomeCategory.SHOWS -> "tv"
                            HomeCategory.MOVIES -> "movie"
                            HomeCategory.HOME -> "all"
                        }
                        onOpenPlatform(platform, initialType)
                    },
                    onRequestMoreRows = { homeViewModel.requestRemainingRows() },
                    onLoadMoreRow = { slug -> homeViewModel.loadMoreForRow(slug) },
                    onRequestRemoveContinue = { item ->
                        val key = "${item.resolvedMediaType.rawValue}:${item.id}"
                        pendingRemoveContinue = uiState.progressByKey[key]
                    }
                )
            }
        }
    }

    pendingRemoveContinue?.let { item ->
        val cancelFocus = remember(item.id) { FocusRequester() }
        LaunchedEffect(item.id) {
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = {
                pendingRemoveContinue = null
                dialogRestoreFocusTrigger++
            },
            containerColor = CineCard,
            titleContentColor = CineTextPrimary,
            textContentColor = CineTextSecondary,
            title = { Text("Remove from Continue Watching?") },
            text = { Text("Remove ${item.title} from your Continue Watching row?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.removeContinueWatching(item.id)
                        pendingRemoveContinue = null
                        dialogRestoreFocusTrigger++
                    },
                    modifier = Modifier.tvDialogButtonFocusHighlight()
                ) {
                    Text("Remove", color = CineAccentRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRemoveContinue = null
                        dialogRestoreFocusTrigger++
                    },
                    modifier = Modifier
                        .focusRequester(cancelFocus)
                        .tvDialogButtonFocusHighlight()
                ) {
                    Text("Cancel", color = Color.White)
                }
            }
        )
    }
}

internal fun findCardPosition(rows: List<HomeRow>, cardKey: String?): Pair<Int, Int>? {
    if (cardKey == null) return null
    for (rIdx in rows.indices) {
        val row = rows[rIdx]
        if (row.isPlatformRow) {
            val cIdx = row.platforms.indexOfFirst { "${row.id}_platform_${it.id}" == cardKey }
            if (cIdx >= 0) return rIdx to cIdx
        } else {
            val cIdx = row.items.indexOfFirst { showcaseCardKeyFor(row.id, it) == cardKey }
            if (cIdx >= 0) return rIdx to cIdx
        }
    }
    return null
}

