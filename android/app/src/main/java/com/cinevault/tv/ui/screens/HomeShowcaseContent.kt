@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.CinematicHeroBanner
import com.cinevault.tv.ui.components.ContinueWatchingRowTV
import com.cinevault.tv.ui.components.PLATFORM_ROW_TITLE_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_META_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_ROW_SPACING
import com.cinevault.tv.ui.components.SHOWCASE_ROW_TITLE_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_SPRING
import com.cinevault.tv.ui.components.ShowcaseRowTV
import com.cinevault.tv.ui.components.StreamingPlatformRowTV
import com.cinevault.tv.ui.components.rememberHeroAutoRotate
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.showcaseCardKeyFor
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.viewmodel.HomeCategory
import com.cinevault.tv.viewmodel.HomeRow
import com.cinevault.tv.viewmodel.HomeShowcaseState
import com.cinevault.tv.viewmodel.HomeViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private const val HERO_MAX_ROTATION_ITEMS = 6
private const val HERO_AUTO_ROTATE_MS = 9000L

private data class ShowcasePersistSignal(
    val category: HomeCategory,
    val isHeroActive: Boolean,
    val heroIndex: Int,
    val heroButtonIndex: Int,
    val activeRowIndex: Int,
    val activeRowId: String?,
    val activeCol: Int,
    val activeCardKey: String?
)

@Composable
internal fun TVShowcaseHomeContent(
    category: HomeCategory,
    isCategorySynced: Boolean,
    rows: List<HomeRow>,
    heroItems: List<MediaItem> = emptyList(),
    progressByKey: Map<String, PlaybackProgressItem>,
    providerLogos: Map<Int, String> = emptyMap(),
    pendingFocusRestoreKey: String?,
    autoplayPreviews: Boolean,
    networkConnected: Boolean,
    isRouteActive: Boolean,
    focusContentTrigger: Int,
    trailerRepository: TrailerRepository,
    trailerPlayerHolder: TrailerPreviewPlayerHolder,
    onClearPendingFocusRestore: () -> Unit,
    onFocusRestored: () -> Unit = {},
    getShowcaseState: (HomeCategory) -> HomeShowcaseState? = { null },
    onSaveShowcaseState: (HomeCategory, HomeShowcaseState) -> Unit = { _, _ -> },
    onStopHomePreviews: () -> Unit,
    onMoveToTopNav: () -> Boolean,
    onOpenDetail: (MediaItem, String) -> Unit,
    onOpenHeroDetail: (MediaItem, Int, Int) -> Unit = { item, _, _ -> onOpenDetail(item, "") },
    onOpenHeroWatch: (WatchTarget, Int, Int) -> Unit = { target, _, _ -> },
    onResumeContinueWatching: (MediaItem, String) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit = {},
    onOpenPlatform: (StreamingPlatform, String) -> Unit = { _, _ -> },
    onRequestMoreRows: () -> Unit,
    onLoadMoreRow: (String) -> Unit = {},
    onLongPressItem: (HomeRow, MediaItem) -> Unit,
    onScrolledPastHeroChanged: (Boolean) -> Unit = {},
    suppressInitialFocus: Boolean = false
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val scope = rememberCoroutineScope()
    val stageFocusRequester = remember { FocusRequester() }

    // Resolve any pending Back-from-Details or saved showcase position synchronously on frame 0
    // so the resting showcase slot and hero state align immediately without a sweep or jump.
    val initialSavedState = remember { getShowcaseState(category) }
    val initialHeroRestore = remember { HomeViewModel.parseHeroRestoreKey(pendingFocusRestoreKey) }
    val initialRestore = remember {
        if (initialHeroRestore != null) {
            null
        } else {
            val lookupKey = pendingFocusRestoreKey
                ?: initialSavedState?.lastSelectedCardKey?.takeIf { !initialSavedState.isHeroActive }
            findCardPosition(rows, lookupKey)
        }
    }
    val initialFallbackRow = remember {
        when {
            initialRestore != null -> initialRestore.first
            initialSavedState != null && !initialSavedState.isHeroActive && rows.isNotEmpty() -> {
                val byId = initialSavedState.activeRowId?.let { id -> rows.indexOfFirst { it.id == id } } ?: -1
                if (byId >= 0) byId else initialSavedState.activeRowIndex.coerceIn(0, rows.lastIndex)
            }
            else -> 0
        }
    }
    val activeRowByCategory = remember {
        mutableStateMapOf<HomeCategory, Int>().apply {
            if (initialRestore != null) {
                put(category, initialRestore.first)
            } else if (initialSavedState != null && !initialSavedState.isHeroActive) {
                put(category, initialFallbackRow)
            }
        }
    }
    val selectedColByRowId = remember {
        mutableStateMapOf<String, Int>().apply {
            initialSavedState?.selectedColByRowId?.forEach { (rowId, col) ->
                put(rowId, col)
            }
            if (initialRestore != null) {
                rows.getOrNull(initialRestore.first)?.let { put(it.id, initialRestore.second) }
            }
        }
    }

    var isContentFocused by remember { mutableStateOf(false) }
    var isStageAttached by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }
    var handledFocusTrigger by remember { mutableIntStateOf(focusContentTrigger) }
    var snapToken by remember { mutableIntStateOf(0) }
    var lastCategory by remember { mutableStateOf(category) }
    var isRapidScrolling by remember { mutableStateOf(false) }
    var navGlideNonce by remember { mutableIntStateOf(0) }
    var lastNavKeyUptimeMs by remember { mutableStateOf(0L) }

    LaunchedEffect(navGlideNonce) {
        if (navGlideNonce == 0) return@LaunchedEffect
        delay(260L)
        isRapidScrolling = false
    }

    fun noteDirectionalNavKey(repeatCount: Int) {
        val now = SystemClock.uptimeMillis()
        val delta = now - lastNavKeyUptimeMs
        lastNavKeyUptimeMs = now
        if (repeatCount > 0 || delta in 1L..190L) {
            isRapidScrolling = true
            navGlideNonce++
        }
    }

    val resolvedHeroItems = remember(heroItems, rows) {
        if (heroItems.isNotEmpty()) {
            heroItems.take(HERO_MAX_ROTATION_ITEMS)
        } else {
            val fallbackRow = rows.firstOrNull {
                !it.isContinueWatching && !it.isPersonalRow && !it.isPlatformRow && it.items.isNotEmpty()
            } ?: rows.firstOrNull { !it.isPlatformRow && it.items.isNotEmpty() }
            fallbackRow?.items
                ?.distinctBy { "${it.resolvedMediaType.rawValue}:${it.id}" }
                ?.take(HERO_MAX_ROTATION_ITEMS)
                .orEmpty()
        }
    }
    var heroIndex by remember {
        mutableIntStateOf(initialHeroRestore?.first ?: initialSavedState?.heroIndex ?: 0)
    }
    val safeHeroIndex = if (resolvedHeroItems.isEmpty()) 0 else heroIndex.coerceIn(0, resolvedHeroItems.lastIndex)
    val heroItem = resolvedHeroItems.getOrNull(safeHeroIndex)
    var isHeroActive by remember {
        val shouldStartOnHero = when {
            initialHeroRestore != null -> heroItem != null
            initialRestore != null -> false
            initialSavedState != null -> initialSavedState.isHeroActive && heroItem != null
            else -> heroItem != null
        }
        mutableStateOf(shouldStartOnHero)
    }
    val libraryStore = app.libraryStore
    var heroResetNonce by remember { mutableIntStateOf(0) }
    var heroButtonsExplicitlyFocused by remember {
        mutableStateOf(initialHeroRestore != null || (initialSavedState?.isHeroActive == true && initialSavedState.wasHeroSelected))
    }
    var heroButtonIndex by remember {
        mutableIntStateOf((initialHeroRestore?.second ?: initialSavedState?.heroButtonIndex ?: 0).coerceIn(0, 2))
    } // 0 = Play, 1 = My List, 2 = More Info
    val heroExpandAnim = remember { Animatable(if (isHeroActive) 1f else 0f) }
    val showHeroBanner by remember {
        derivedStateOf { heroExpandAnim.value > 0.02f }
    }

    val safeActiveRow = if (rows.isEmpty()) 0 else (activeRowByCategory[category] ?: 0).coerceIn(0, rows.lastIndex)
    val isScrolledPastHero = !isHeroActive && rows.isNotEmpty()
    LaunchedEffect(isScrolledPastHero) {
        onScrolledPastHeroChanged(isScrolledPastHero)
    }

    fun advanceHeroSlide() {
        val count = resolvedHeroItems.size
        if (count <= 1) return
        heroResetNonce++
        heroIndex = (safeHeroIndex + 1) % count
    }

    LaunchedEffect(isHeroActive, heroItem == null) {
        val target = if (isHeroActive && heroItem != null) 1f else 0f
        if (abs(heroExpandAnim.value - target) > 0.001f) {
            heroExpandAnim.animateTo(target, animationSpec = SHOWCASE_SPRING)
        }
    }

    val shouldAutoRotateHero = isRouteActive &&
        isHeroActive &&
        resolvedHeroItems.size > 1
    rememberHeroAutoRotate(
        isRunning = shouldAutoRotateHero,
        intervalMs = HERO_AUTO_ROTATE_MS,
        resetKey = Triple(safeHeroIndex, heroResetNonce, category),
        onElapsed = { advanceHeroSlide() }
    )

    LaunchedEffect(safeActiveRow) {
        if (safeActiveRow >= 1) {
            onRequestMoreRows()
        }
    }

    // Single continuous vertical cursor driving BOTH row scrolling and row expansion in lockstep.
    val vPosAnim = remember { Animatable(initialFallbackRow.toFloat()) }
    var settledRowWindowCenter by remember { mutableIntStateOf(initialFallbackRow) }
    var lastAppliedSnap by remember { mutableIntStateOf(0) }

    // Restore saved showcase state for the newly selected category BEFORE persisting,
    // and only once rows match that category (isCategorySynced).
    LaunchedEffect(safeActiveRow, category, isCategorySynced, snapToken, rows.isEmpty()) {
        if (!isCategorySynced || rows.isEmpty()) return@LaunchedEffect
        var target = safeActiveRow.toFloat()
        if (lastCategory != category || lastAppliedSnap != snapToken) {
            if (lastCategory != category) {
                onStopHomePreviews()
                lastCategory = category
                val saved = getShowcaseState(category)
                if (saved != null) {
                    saved.selectedColByRowId.forEach { (rId, cIdx) -> selectedColByRowId[rId] = cIdx }
                    val restoredRow = saved.activeRowId?.let { id -> rows.indexOfFirst { it.id == id } }
                        ?.takeIf { it >= 0 }
                        ?: saved.activeRowIndex.coerceIn(0, rows.lastIndex)
                    activeRowByCategory[category] = restoredRow
                    target = restoredRow.toFloat()
                    heroIndex = saved.heroIndex
                    heroButtonIndex = saved.heroButtonIndex.coerceIn(0, 2)
                    isHeroActive = saved.isHeroActive && heroItem != null
                    heroButtonsExplicitlyFocused = isHeroActive && saved.wasHeroSelected
                } else {
                    heroIndex = 0
                    heroButtonsExplicitlyFocused = false
                    isHeroActive = heroItem != null
                    heroButtonIndex = 0
                }
                heroExpandAnim.snapTo(if (isHeroActive) 1f else 0f)
            }
            lastAppliedSnap = snapToken
            vPosAnim.snapTo(target)
            settledRowWindowCenter = target.roundToInt().coerceIn(0, rows.lastIndex)
        } else if (abs(vPosAnim.value - target) > 0.0005f) {
            vPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
            settledRowWindowCenter = safeActiveRow.coerceIn(0, rows.lastIndex)
        } else {
            settledRowWindowCenter = safeActiveRow.coerceIn(0, rows.lastIndex)
        }
    }

    // Continuously persist showcase position per category via snapshotFlow + collectLatest
    // so rapid D-pad scrolling never allocates per-frame maps or restarts LaunchedEffects.
    val latestPersistCategoryState = rememberUpdatedState(category)
    val latestPersistSyncedState = rememberUpdatedState(isCategorySynced)
    val latestPersistRowsState = rememberUpdatedState(rows)
    val latestPersistHeroIndexState = rememberUpdatedState(safeHeroIndex)
    val latestOnSaveShowcaseState = rememberUpdatedState(onSaveShowcaseState)
    LaunchedEffect(Unit) {
        var pendingSignal: ShowcasePersistSignal? = null
        fun commitSignal(target: ShowcasePersistSignal) {
            latestOnSaveShowcaseState.value(
                target.category,
                HomeShowcaseState(
                    isHeroActive = target.isHeroActive,
                    heroIndex = target.heroIndex,
                    heroButtonIndex = target.heroButtonIndex,
                    activeRowIndex = target.activeRowIndex,
                    activeRowId = target.activeRowId,
                    selectedColByRowId = selectedColByRowId.toMap(),
                    lastSelectedCardKey = target.activeCardKey,
                    wasHeroSelected = target.isHeroActive
                )
            )
        }
        snapshotFlow {
            val cat = latestPersistCategoryState.value
            val synced = latestPersistSyncedState.value
            val currentRows = latestPersistRowsState.value
            if (!synced || lastCategory != cat || currentRows.isEmpty()) {
                return@snapshotFlow null
            }
            val rowIdx = (activeRowByCategory[cat] ?: 0).coerceIn(0, currentRows.lastIndex)
            val activeRow = currentRows.getOrNull(rowIdx)
            val col = activeRow?.let {
                (selectedColByRowId[it.id] ?: 0).coerceIn(0, (it.itemCount - 1).coerceAtLeast(0))
            } ?: 0
            val activeKey = if (!isHeroActive && activeRow != null && activeRow.itemCount > 0) {
                if (activeRow.isPlatformRow) {
                    activeRow.platforms.getOrNull(col)?.let { "${activeRow.id}_platform_${it.id}" }
                } else {
                    activeRow.items.getOrNull(col)?.let { showcaseCardKeyFor(activeRow.id, it) }
                }
            } else {
                null
            }
            ShowcasePersistSignal(
                category = cat,
                isHeroActive = isHeroActive,
                heroIndex = latestPersistHeroIndexState.value,
                heroButtonIndex = heroButtonIndex,
                activeRowIndex = rowIdx,
                activeRowId = activeRow?.id,
                activeCol = col,
                activeCardKey = activeKey
            )
        }
            .distinctUntilChanged()
            .collectLatest { signal ->
                val unsaved = pendingSignal
                if (unsaved != null && unsaved.category != signal?.category) {
                    commitSignal(unsaved)
                    pendingSignal = null
                }
                if (signal == null) return@collectLatest
                pendingSignal = signal
                if (isRapidScrolling) {
                    delay(200L)
                }
                commitSignal(signal)
                pendingSignal = null
            }
    }

    val autoplayAllowed = remember(autoplayPreviews, isRouteActive, networkConnected, isRapidScrolling) {
        TrailerRepository.canAutoplay(
            context = context,
            autoplaySettingEnabled = autoplayPreviews && isRouteActive,
            networkMonitor = app.networkMonitor,
            isScrollingFast = isRapidScrolling,
            isHeroTrailerPlaying = false
        )
    }

    // Drop focus from the top navigation bar (or Back-to-Home) straight onto the showcase stage.
    LaunchedEffect(focusContentTrigger, isCategorySynced, rows.isNotEmpty(), isStageAttached) {
        if (focusContentTrigger > handledFocusTrigger && isCategorySynced && rows.isNotEmpty() && isStageAttached) {
            handledFocusTrigger = focusContentTrigger
            if (isHeroActive) heroButtonsExplicitlyFocused = true
            requestFocusWithRetry(
                focusRequester = stageFocusRequester,
                isStillValid = { isRouteActive && isStageAttached }
            )
            onFocusRestored()
        }
    }

    // Focus the showcase stage once on initial launch (when no restore is pending).
    LaunchedEffect(rows.isNotEmpty(), isRouteActive, pendingFocusRestoreKey, isStageAttached, suppressInitialFocus) {
        if (!hasRequestedInitialFocus && rows.isNotEmpty() && isRouteActive && pendingFocusRestoreKey == null && isStageAttached) {
            if (suppressInitialFocus) {
                hasRequestedInitialFocus = true
                return@LaunchedEffect
            }
            val focused = requestFocusWithRetry(
                focusRequester = stageFocusRequester,
                isStillValid = { isRouteActive && isStageAttached }
            )
            if (focused) {
                hasRequestedInitialFocus = true
                onFocusRestored()
            }
        }
    }

    // Restore exact hero button or row/card and focus after returning from Details, Watch, or Platform.
    LaunchedEffect(pendingFocusRestoreKey, rows, isRouteActive, isStageAttached) {
        val restoreKey = pendingFocusRestoreKey ?: return@LaunchedEffect
        if (!isRouteActive || rows.isEmpty() || !isStageAttached) return@LaunchedEffect
        val heroRestore = HomeViewModel.parseHeroRestoreKey(restoreKey)
        if (heroRestore != null) {
            heroIndex = heroRestore.first
            heroButtonIndex = heroRestore.second.coerceIn(0, 2)
            isHeroActive = heroItem != null
            heroButtonsExplicitlyFocused = isHeroActive
            heroExpandAnim.snapTo(if (isHeroActive) 1f else 0f)
            hasRequestedInitialFocus = true
            snapToken++
            requestFocusWithRetry(
                focusRequester = stageFocusRequester,
                isStillValid = { isRouteActive && isStageAttached }
            )
            onFocusRestored()
            onClearPendingFocusRestore()
            return@LaunchedEffect
        }

        val match = findCardPosition(rows, restoreKey)
        if (match != null) {
            val matchedRow = rows[match.first]
            isHeroActive = false
            heroExpandAnim.snapTo(0f)
            activeRowByCategory[category] = match.first
            selectedColByRowId[matchedRow.id] = match.second
            hasRequestedInitialFocus = true
            snapToken++
        } else {
            // Card was removed while away (e.g. finished Continue Watching or removed from My List):
            // stay on the saved row and nearest valid column instead of jumping back to the top.
            val saved = getShowcaseState(category)
            val fallbackRowIdx = saved?.activeRowId?.let { id -> rows.indexOfFirst { it.id == id } }
                ?.takeIf { it >= 0 }
                ?: (saved?.activeRowIndex ?: safeActiveRow).coerceIn(0, rows.lastIndex)
            val fallbackRow = rows[fallbackRowIdx]
            val prevCol = saved?.selectedColByRowId?.get(fallbackRow.id) ?: selectedColByRowId[fallbackRow.id] ?: 0
            isHeroActive = false
            heroExpandAnim.snapTo(0f)
            activeRowByCategory[category] = fallbackRowIdx
            if (fallbackRow.itemCount > 0) {
                selectedColByRowId[fallbackRow.id] = prevCol.coerceIn(0, fallbackRow.itemCount - 1)
            }
            hasRequestedInitialFocus = true
            snapToken++
        }
        requestFocusWithRetry(
            focusRequester = stageFocusRequester,
            isStillValid = { isRouteActive && isStageAttached }
        )
        onFocusRestored()
        onClearPendingFocusRestore()
    }

    // Keep D-pad key handler state current without re-allocating focus modifiers per step.
    val latestRows by rememberUpdatedState(rows)
    val latestCategory by rememberUpdatedState(category)
    val latestActiveRow by rememberUpdatedState(safeActiveRow)
    val latestOnMoveToTopNav by rememberUpdatedState(onMoveToTopNav)
    val latestOnOpenDetail by rememberUpdatedState(onOpenDetail)
    val latestOnOpenHeroDetail by rememberUpdatedState(onOpenHeroDetail)
    val latestOnOpenHeroWatch by rememberUpdatedState(onOpenHeroWatch)
    val latestOnResume by rememberUpdatedState(onResumeContinueWatching)
    val latestOnOpenWatch by rememberUpdatedState(onOpenWatch)
    val latestOnOpenPlatform by rememberUpdatedState(onOpenPlatform)
    val latestOnLoadMoreRow by rememberUpdatedState(onLoadMoreRow)
    val latestOnStopHomePreviews by rememberUpdatedState(onStopHomePreviews)
    val latestProgressByKey by rememberUpdatedState(progressByKey)
    val latestOnLongPressItem by rememberUpdatedState(onLongPressItem)
    val latestHeroItem by rememberUpdatedState(heroItem)
    val latestHeroIndex by rememberUpdatedState(safeHeroIndex)
    val latestHeroCount by rememberUpdatedState(resolvedHeroItems.size)

    var selectPressed by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var pendingSelectRow by remember { mutableStateOf<HomeRow?>(null) }
    var pendingSelectItem by remember { mutableStateOf<MediaItem?>(null) }
    var pendingSelectPlatform by remember { mutableStateOf<StreamingPlatform?>(null) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }

    fun activateCard(row: HomeRow, item: MediaItem) {
        val cardKey = showcaseCardKeyFor(row.id, item)
        if (row.isContinueWatching) {
            latestOnResume(item, cardKey)
        } else {
            latestOnOpenDetail(item, cardKey)
        }
    }

    fun activatePlatform(row: HomeRow, platform: StreamingPlatform) {
        val cardKey = "${row.id}_platform_${platform.id}"
        latestOnOpenPlatform(platform, cardKey)
    }

    if (rows.isEmpty()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = "Nothing to show in ${category.label} yet.",
                color = CineTextSecondary,
                fontSize = 16.sp
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        DisposableEffect(Unit) {
            isStageAttached = true
            onDispose {
                isStageAttached = false
                selectPressed = false
                longPressJob?.cancel()
            }
        }

        val density = LocalDensity.current
        val viewport = LocalTVViewport.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val horizontalPadding = viewport.horizontalPadding
        val topPadding = statusBarTop + viewport.topNavHeight + (if (viewport.isCompactHeight) 22.dp else 36.dp)
        val heroTopClearance = statusBarTop +
            (if (viewport.isCompactHeight) 10.dp else 16.dp) +
            viewport.topNavHeight +
            (if (viewport.isCompactHeight) 8.dp else 10.dp)
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        // Full-bleed edge-to-edge hero backdrop spans top of screen down behind the peeking first row.
        val heroCanvasHeight = (viewportHeight * 0.78f).coerceIn(290.dp, 640.dp)
        val cardHeight = (viewportHeight * 0.42f).coerceIn(148.dp, 260.dp)
        val continueCardHeight = (cardHeight * 0.58f).coerceIn(104.dp, 146.dp)
        val continueCardWidth = (continueCardHeight * (16f / 9f)).coerceAtMost(viewportWidth * 0.42f)
        // First content row peeks cleanly in the lower third over the hero's bottom fade.
        val firstRowIsContinue = rows.firstOrNull()?.isContinueWatching == true
        val continueRowTotalHeight = SHOWCASE_ROW_TITLE_HEIGHT + continueCardHeight
        val continueBottomClearance = if (viewport.isCompactHeight) 18.dp else 24.dp
        val maxStartForContinueFit = (viewportHeight - continueRowTotalHeight - continueBottomClearance)
            .coerceAtLeast(248.dp)
        val heroRowStartY = if (firstRowIsContinue) {
            minOf(viewportHeight * 0.65f, maxStartForContinueFit).coerceIn(248.dp, 500.dp)
        } else {
            (viewportHeight * 0.67f).coerceIn(248.dp, 500.dp)
        }
        val heroShiftPx = with(density) { (heroRowStartY - topPadding).coerceAtLeast(0.dp).toPx() }
        val platformTileHeight = continueCardHeight
        val platformTileWidth = continueCardWidth
        val expandedWidth = (cardHeight * (16f / 9f)).coerceAtMost(viewportWidth * 0.49f)
        val posterWidth = (cardHeight * 0.65f).coerceIn(98.dp, 174.dp)

        val viewportWInt = with(density) { viewportWidth.roundToPx() }.coerceAtLeast(1)
        val viewportHInt = with(density) { viewportHeight.roundToPx() }.coerceAtLeast(1)
        val topPadPx = with(density) { topPadding.toPx() }
        val collapsedRowHPx = with(density) { (SHOWCASE_ROW_TITLE_HEIGHT + cardHeight).toPx() }
        val continueRowHPx = with(density) { (SHOWCASE_ROW_TITLE_HEIGHT + continueCardHeight).toPx() }
        val platformRowHPx = with(density) { (PLATFORM_ROW_TITLE_HEIGHT + platformTileHeight).toPx() }
        val metaHPx = with(density) { SHOWCASE_META_HEIGHT.toPx() }
        val rowSpacingPx = with(density) { SHOWCASE_ROW_SPACING.toPx() }
        val expandedRowHInt = (collapsedRowHPx + metaHPx).roundToInt().coerceAtLeast(1)

        // Hold the mounted 4-row window steady during single-step vertical springs so zero new
        // offscreen rows mount or dispose mid-animation; update immediately if jumping 2+ rows.
        val visibleRowRange by remember(rows.size) {
            derivedStateOf {
                val vp = vPosAnim.value
                val anchor = if (abs(vp - settledRowWindowCenter) >= 1.45f) {
                    vp.roundToInt()
                } else {
                    settledRowWindowCenter
                }
                val start = (anchor - 1).coerceIn(0, rows.lastIndex)
                val end = (anchor + 2).coerceIn(start, rows.lastIndex)
                start..end
            }
        }
        val visibleRowIndices = remember(visibleRowRange.first, visibleRowRange.last) {
            (visibleRowRange.first..visibleRowRange.last).toList()
        }
        val fixedRowConstraints = remember(viewportWInt, expandedRowHInt) {
            Constraints.fixed(viewportWInt, expandedRowHInt)
        }
        val isContentFocusedProvider = remember { { isContentFocused } }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .focusRequester(stageFocusRequester)
                .onFocusChanged { state ->
                    isContentFocused = state.hasFocus
                    if (!state.hasFocus) {
                        heroButtonsExplicitlyFocused = false
                        selectPressed = false
                        longPressJob?.cancel()
                    }
                }
                .onPreviewKeyEvent { event ->
                    val currentRows = latestRows
                    if (currentRows.isEmpty()) return@onPreviewKeyEvent false
                    val rIdx = latestActiveRow.coerceIn(0, currentRows.lastIndex)
                    val curRow = currentRows[rIdx]
                    val isSelectKey = event.key == Key.DirectionCenter ||
                        event.key == Key.Enter ||
                        event.key == Key.NumPadEnter

                    if (isHeroActive && latestHeroItem != null) {
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                when {
                                    isSelectKey -> {
                                        if (event.nativeKeyEvent.repeatCount == 0) {
                                            val targetHero = latestHeroItem!!
                                            when (heroButtonIndex) {
                                                0 -> {
                                                    latestOnStopHomePreviews()
                                                    val key = "${targetHero.resolvedMediaType.rawValue}:${targetHero.id}"
                                                    latestOnOpenHeroWatch(
                                                        targetHero.toWatchTarget(latestProgressByKey[key]),
                                                        latestHeroIndex,
                                                        0
                                                    )
                                                }
                                                1 -> {
                                                    libraryStore.toggleWatchlist(targetHero)
                                                }
                                                else -> {
                                                    latestOnOpenHeroDetail(targetHero, latestHeroIndex, 2)
                                                }
                                            }
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionLeft -> {
                                        heroButtonsExplicitlyFocused = true
                                        heroResetNonce++
                                        if (heroButtonIndex > 0) {
                                            heroButtonIndex--
                                        } else if (latestHeroCount > 1) {
                                            heroIndex = (latestHeroIndex - 1 + latestHeroCount) % latestHeroCount
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionRight -> {
                                        heroButtonsExplicitlyFocused = true
                                        heroResetNonce++
                                        if (heroButtonIndex < 2) {
                                            heroButtonIndex++
                                        } else if (latestHeroCount > 1) {
                                            heroIndex = (latestHeroIndex + 1) % latestHeroCount
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionUp -> {
                                        return@onPreviewKeyEvent latestOnMoveToTopNav()
                                    }
                                    event.key == Key.DirectionDown -> {
                                        heroButtonsExplicitlyFocused = false
                                        isHeroActive = false
                                        return@onPreviewKeyEvent true
                                    }
                                    else -> return@onPreviewKeyEvent false
                                }
                            }
                            else -> return@onPreviewKeyEvent isSelectKey
                        }
                    }

                    if (isSelectKey) {
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                if (event.nativeKeyEvent.repeatCount == 0 && curRow.itemCount > 0) {
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, curRow.itemCount - 1)
                                    selectPressed = true
                                    longPressTriggered = false
                                    pendingSelectRow = curRow
                                    longPressJob?.cancel()
                                    if (curRow.isPlatformRow) {
                                        pendingSelectItem = null
                                        pendingSelectPlatform = curRow.platforms[cIdx]
                                    } else {
                                        val item = curRow.items[cIdx]
                                        pendingSelectItem = item
                                        pendingSelectPlatform = null
                                        longPressJob = scope.launch {
                                            delay(550L)
                                            if (selectPressed) {
                                                longPressTriggered = true
                                                selectPressed = false
                                                latestOnLongPressItem(curRow, item)
                                            }
                                        }
                                    }
                                }
                                true
                            }
                            KeyEventType.KeyUp -> {
                                longPressJob?.cancel()
                                val wasPressed = selectPressed
                                val wasLong = longPressTriggered
                                val rowToOpen = pendingSelectRow
                                val itemToOpen = pendingSelectItem
                                val platformToOpen = pendingSelectPlatform
                                selectPressed = false
                                longPressTriggered = false
                                if (wasPressed && !wasLong && rowToOpen != null) {
                                    if (platformToOpen != null) {
                                        activatePlatform(rowToOpen, platformToOpen)
                                    } else if (itemToOpen != null) {
                                        activateCard(rowToOpen, itemToOpen)
                                    }
                                }
                                true
                            }
                            else -> false
                        }
                    } else if (event.type == KeyEventType.KeyDown) {
                        val repeat = event.nativeKeyEvent.repeatCount
                        when (event.key) {
                            Key.DirectionLeft -> {
                                noteDirectionalNavKey(repeat)
                                if (curRow.itemCount > 0) {
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, curRow.itemCount - 1)
                                    if (cIdx > 0) {
                                        selectedColByRowId[curRow.id] = cIdx - 1
                                    }
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                noteDirectionalNavKey(repeat)
                                if (curRow.itemCount > 0) {
                                    val maxIdx = curRow.itemCount - 1
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, maxIdx)
                                    val nextIdx = (cIdx + 1).coerceAtMost(maxIdx)
                                    if (cIdx < maxIdx) {
                                        selectedColByRowId[curRow.id] = nextIdx
                                    }
                                    if (!curRow.isPlatformRow &&
                                        curRow.slotSlug != null &&
                                        curRow.canLoadMore &&
                                        nextIdx >= (maxIdx - 4).coerceAtLeast(0)
                                    ) {
                                        latestOnLoadMoreRow(curRow.slotSlug)
                                    }
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                noteDirectionalNavKey(repeat)
                                if (rIdx == 0) {
                                    if (latestHeroItem != null) {
                                        isHeroActive = true
                                        heroButtonsExplicitlyFocused = true
                                        true
                                    } else {
                                        latestOnMoveToTopNav()
                                    }
                                } else {
                                    activeRowByCategory[latestCategory] = rIdx - 1
                                    true
                                }
                            }
                            Key.DirectionDown -> {
                                noteDirectionalNavKey(repeat)
                                if (rIdx < currentRows.lastIndex) {
                                    activeRowByCategory[latestCategory] = rIdx + 1
                                }
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .focusable()
        ) {
            if (heroItem != null && showHeroBanner) {
                val activeHeroKey = "${heroItem.resolvedMediaType.rawValue}:${heroItem.id}"
                val heroInWatchlist by remember(libraryStore, activeHeroKey) {
                    libraryStore.entries
                        .map { entries -> entries[activeHeroKey]?.isWatchlist == true }
                        .distinctUntilChanged()
                }.collectAsState(initial = libraryStore.entries.value[activeHeroKey]?.isWatchlist == true)
                val heroEyebrow = when (category) {
                    HomeCategory.SHOWS -> "SERIES"
                    HomeCategory.MOVIES -> "FILM"
                    HomeCategory.ANIME -> if (heroItem.resolvedMediaType == MediaType.MOVIE) "ANIME FILM" else "ANIME"
                    HomeCategory.HOME -> if (heroItem.resolvedMediaType == MediaType.TV) "SERIES" else "FILM"
                }
                CinematicHeroBanner(
                    heroItems = resolvedHeroItems,
                    heroIndex = safeHeroIndex,
                    eyebrowLabel = heroEyebrow,
                    progressItem = progressByKey[activeHeroKey],
                    inWatchlist = heroInWatchlist,
                    trailerRepository = trailerRepository,
                    focusedButtonIndex = heroButtonIndex,
                    isHeroFocused = isContentFocused && isHeroActive,
                    horizontalPadding = horizontalPadding,
                    topClearance = heroTopClearance,
                    contentBottomInset = (heroCanvasHeight - heroRowStartY + 14.dp).coerceAtLeast(20.dp),
                    isCompactHeight = viewport.isCompactHeight,
                    isHeroExpanded = isHeroActive,
                    isAutoRotateRunning = shouldAutoRotateHero,
                    autoRotateDurationMs = HERO_AUTO_ROTATE_MS,
                    autoRotateResetKey = Triple(safeHeroIndex, heroResetNonce, category),
                    onSelectHeroIndex = { idx ->
                        heroResetNonce++
                        heroIndex = idx.coerceIn(0, (resolvedHeroItems.lastIndex).coerceAtLeast(0))
                    },
                    onClickPlay = {
                        runCatching { stageFocusRequester.requestFocus() }
                        isHeroActive = true
                        heroButtonsExplicitlyFocused = true
                        heroButtonIndex = 0
                        onStopHomePreviews()
                        latestOnOpenHeroWatch(heroItem.toWatchTarget(progressByKey[activeHeroKey]), safeHeroIndex, 0)
                    },
                    onClickToggleWatchlist = {
                        runCatching { stageFocusRequester.requestFocus() }
                        isHeroActive = true
                        heroButtonsExplicitlyFocused = true
                        heroButtonIndex = 1
                        libraryStore.toggleWatchlist(heroItem)
                    },
                    onClickDetails = {
                        runCatching { stageFocusRequester.requestFocus() }
                        isHeroActive = true
                        heroButtonsExplicitlyFocused = true
                        heroButtonIndex = 2
                        latestOnOpenHeroDetail(heroItem, safeHeroIndex, 2)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroCanvasHeight)
                        .graphicsLayer {
                            val he = heroExpandAnim.value.coerceIn(0f, 1f)
                            alpha = he
                            translationY = (1f - he) * -40f
                        }
                )
            }

            Layout(
                content = {
                    for (rowIndex in visibleRowIndices) {
                        val row = rows[rowIndex]
                        val isRowActive = !isHeroActive && rowIndex == safeActiveRow
                        val isAdjacentRow = if (isHeroActive) {
                            rowIndex == safeActiveRow
                        } else {
                            abs(rowIndex - safeActiveRow) == 1
                        }
                        val selectedCol = (selectedColByRowId[row.id] ?: 0).coerceIn(0, (row.itemCount - 1).coerceAtLeast(0))

                        key(row.id) {
                            val rowExpandProvider = remember(rowIndex, vPosAnim, heroExpandAnim) {
                                {
                                    val rowFactor = (1f - abs(rowIndex - vPosAnim.value)).coerceIn(0f, 1f)
                                    rowFactor * (1f - heroExpandAnim.value.coerceIn(0f, 1f))
                                }
                            }
                            if (row.isPlatformRow) {
                                val platformMediaType = when (category) {
                                    HomeCategory.SHOWS -> "tv"
                                    HomeCategory.MOVIES -> "movie"
                                    HomeCategory.ANIME -> "all"
                                    HomeCategory.HOME -> "all"
                                }
                                val onTapPlatformStable: (Int) -> Unit = remember(row.id, rowIndex) {
                                    { col: Int ->
                                        runCatching { stageFocusRequester.requestFocus() }
                                        isHeroActive = false
                                        val liveRow = latestRows.getOrNull(rowIndex) ?: row
                                        val curCol = (selectedColByRowId[liveRow.id] ?: 0).coerceIn(0, (liveRow.platforms.lastIndex).coerceAtLeast(0))
                                        if (rowIndex == latestActiveRow && col == curCol) {
                                            liveRow.platforms.getOrNull(col)?.let { activatePlatform(liveRow, it) }
                                        } else {
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[liveRow.id] = col
                                        }
                                        Unit
                                    }
                                }
                                StreamingPlatformRowTV(
                                    row = row,
                                    providerLogos = providerLogos,
                                    mediaType = platformMediaType,
                                    isRowActive = isRowActive,
                                    rowExpandProvider = rowExpandProvider,
                                    isContentFocusedProvider = isContentFocusedProvider,
                                    isContentFocused = isContentFocused,
                                    isRouteActive = isRouteActive,
                                    selectedColIndex = selectedCol,
                                    snapToken = snapToken,
                                    horizontalPadding = horizontalPadding,
                                    tileWidth = platformTileWidth,
                                    tileHeight = platformTileHeight,
                                    onTapPlatform = onTapPlatformStable
                                )
                            } else if (row.isContinueWatching) {
                                val onTapContinueStable: (Int) -> Unit = remember(row.id, rowIndex) {
                                    { col: Int ->
                                        runCatching { stageFocusRequester.requestFocus() }
                                        isHeroActive = false
                                        val liveRow = latestRows.getOrNull(rowIndex) ?: row
                                        val curCol = (selectedColByRowId[liveRow.id] ?: 0).coerceIn(0, (liveRow.items.lastIndex).coerceAtLeast(0))
                                        if (rowIndex == latestActiveRow && col == curCol) {
                                            liveRow.items.getOrNull(col)?.let { activateCard(liveRow, it) }
                                        } else {
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[liveRow.id] = col
                                        }
                                        Unit
                                    }
                                }
                                val onLongPressContinueStable = remember(row.id, rowIndex) {
                                    { col: Int ->
                                        val liveRow = latestRows.getOrNull(rowIndex) ?: row
                                        val target = liveRow.items.getOrNull(col)
                                        if (target != null) {
                                            isHeroActive = false
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[liveRow.id] = col
                                            latestOnLongPressItem(liveRow, target)
                                        }
                                    }
                                }
                                ContinueWatchingRowTV(
                                    row = row,
                                    progressByKey = progressByKey,
                                    isRowActive = isRowActive,
                                    rowExpandProvider = rowExpandProvider,
                                    isContentFocusedProvider = isContentFocusedProvider,
                                    isContentFocused = isContentFocused,
                                    selectedColIndex = selectedCol,
                                    snapToken = snapToken,
                                    horizontalPadding = horizontalPadding,
                                    cardWidth = continueCardWidth,
                                    cardHeight = continueCardHeight,
                                    onTapCard = onTapContinueStable,
                                    onLongPressCard = onLongPressContinueStable
                                )
                            } else {
                                val onTapShowcaseStable: (Int) -> Unit = remember(row.id, rowIndex) {
                                    { col: Int ->
                                        runCatching { stageFocusRequester.requestFocus() }
                                        isHeroActive = false
                                        val liveRow = latestRows.getOrNull(rowIndex) ?: row
                                        val curCol = (selectedColByRowId[liveRow.id] ?: 0).coerceIn(0, (liveRow.items.lastIndex).coerceAtLeast(0))
                                        if (rowIndex == latestActiveRow && col == curCol) {
                                            liveRow.items.getOrNull(col)?.let { activateCard(liveRow, it) }
                                        } else {
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[liveRow.id] = col
                                            if (liveRow.slotSlug != null &&
                                                liveRow.canLoadMore &&
                                                col >= (liveRow.items.lastIndex - 4).coerceAtLeast(0)
                                            ) {
                                                latestOnLoadMoreRow(liveRow.slotSlug)
                                            }
                                        }
                                        Unit
                                    }
                                }
                                val onLongPressShowcaseStable = remember(row.id, rowIndex) {
                                    { col: Int ->
                                        val liveRow = latestRows.getOrNull(rowIndex) ?: row
                                        val target = liveRow.items.getOrNull(col)
                                        if (target != null) {
                                            isHeroActive = false
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[liveRow.id] = col
                                            latestOnLongPressItem(liveRow, target)
                                        }
                                    }
                                }
                                ShowcaseRowTV(
                                    row = row,
                                    isRowActive = isRowActive,
                                    isAdjacentRow = isAdjacentRow,
                                    rowExpandProvider = rowExpandProvider,
                                    isContentFocusedProvider = isContentFocusedProvider,
                                    isContentFocused = isContentFocused,
                                    isRouteActive = isRouteActive,
                                    selectedColIndex = selectedCol,
                                    snapToken = snapToken,
                                    horizontalPadding = horizontalPadding,
                                    expandedWidth = expandedWidth,
                                    posterWidth = posterWidth,
                                    cardHeight = cardHeight,
                                    progressByKey = progressByKey,
                                    autoplayAllowed = autoplayAllowed,
                                    isRapidScrolling = isRapidScrolling,
                                    trailerRepository = trailerRepository,
                                    trailerPlayerHolder = trailerPlayerHolder,
                                    onTapCard = onTapShowcaseStable,
                                    onLongPressCard = onLongPressShowcaseStable
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { measurables, _ ->
                val placeables = ArrayList<Placeable>(measurables.size)
                for (i in measurables.indices) {
                    placeables.add(measurables[i].measure(fixedRowConstraints))
                }
                layout(viewportWInt, viewportHInt) {
                    val rowCount = rows.size
                    val lastRow = (rowCount - 1).coerceAtLeast(0)
                    for (i in placeables.indices) {
                        val rowIndex = visibleRowIndices[i]
                        placeables[i].placeRelativeWithLayer(x = 0, y = 0) {
                            if (rowCount == 0) return@placeRelativeWithLayer
                            val vp = vPosAnim.value
                            val heroExp = heroExpandAnim.value.coerceIn(0f, 1f)
                            val heroOffset = heroExp * heroShiftPx
                            val activeMetaH = metaHPx * (1f - heroExp)
                            val k0 = floor(vp).toInt().coerceIn(0, lastRow)
                            val k1 = (k0 + 1).coerceIn(0, lastRow)
                            var acc = 0f
                            var targetY = 0f
                            var camY0 = 0f
                            var camY1 = 0f
                            val maxK = maxOf(rowIndex, k1)
                            for (k in 0..maxK) {
                                if (k == rowIndex) targetY = acc
                                if (k == k0) camY0 = acc
                                if (k == k1) camY1 = acc
                                val isPlat = rows[k].isPlatformRow
                                val isContinue = rows[k].isContinueWatching
                                val baseH = when {
                                    isPlat -> platformRowHPx
                                    isContinue -> continueRowHPx
                                    else -> collapsedRowHPx
                                }
                                val rowFactor = (1f - abs(k - vp)).coerceIn(0f, 1f)
                                val extraMeta = if (isPlat || isContinue) 0f else activeMetaH * rowFactor
                                acc += baseH + extraMeta + rowSpacingPx
                            }
                            val frac = (vp - k0).coerceIn(0f, 1f)
                            val camY = camY0 + (camY1 - camY0) * frac
                            translationY = topPadPx + heroOffset + (targetY - camY)
                        }
                    }
                }
            }

            // Soft bottom fade so peeking lower rows dissolve cleanly into obsidian without clipping Continue Watching.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(if (isHeroActive && firstRowIsContinue) 28.dp else 56.dp)
                    .background(StageBottomFadeBrush)
            )
        }
    }
}

private val StageBottomFadeBrush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.35f to CineObsidian.copy(alpha = 0.18f),
        0.65f to CineObsidian.copy(alpha = 0.54f),
        0.86f to CineObsidian.copy(alpha = 0.86f),
        1.0f to CineObsidian
    )
)



