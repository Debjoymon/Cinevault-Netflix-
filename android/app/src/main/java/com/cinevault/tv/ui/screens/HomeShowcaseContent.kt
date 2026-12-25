@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.model.CardChip
import com.cinevault.tv.ui.components.CinematicHeroBanner
import com.cinevault.tv.ui.components.PLATFORM_ROW_TITLE_HEIGHT
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.components.SHOWCASE_META_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_ROW_SPACING
import com.cinevault.tv.ui.components.SHOWCASE_ROW_TITLE_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_SPRING
import com.cinevault.tv.ui.components.ShowcaseCardChipsRow
import com.cinevault.tv.ui.components.ShowcaseRowTV
import com.cinevault.tv.ui.components.StreamingPlatformRowTV
import com.cinevault.tv.ui.components.rememberHeroRotationProgress
import com.cinevault.tv.ui.components.showcaseCardKeyFor
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.viewmodel.HomeCategory
import com.cinevault.tv.viewmodel.HomeRow
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

private const val HERO_MAX_ROTATION_ITEMS = 6
private const val HERO_AUTO_ROTATE_MS = 6000L

@Composable
internal fun TVShowcaseHomeContent(
    category: HomeCategory,
    isCategorySynced: Boolean,
    rows: List<HomeRow>,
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
    onStopHomePreviews: () -> Unit,
    onMoveToTopNav: () -> Boolean,
    onOpenDetail: (MediaItem, String) -> Unit,
    onResumeContinueWatching: (MediaItem, String) -> Unit,
    onOpenWatch: (WatchTarget) -> Unit = {},
    onOpenPlatform: (StreamingPlatform, String) -> Unit = { _, _ -> },
    onRequestMoreRows: () -> Unit,
    onLoadMoreRow: (String) -> Unit = {},
    onRequestRemoveContinue: (MediaItem) -> Unit,
    suppressInitialFocus: Boolean = false
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val scope = rememberCoroutineScope()
    val stageFocusRequester = remember { FocusRequester() }

    // Resolve any pending Back-from-Details position synchronously on frame 0 so the shared
    // element transition and resting showcase slot align immediately without a sweep.
    val initialRestore = remember { findCardPosition(rows, pendingFocusRestoreKey) }
    val activeRowByCategory = remember {
        mutableStateMapOf<HomeCategory, Int>().apply {
            if (initialRestore != null) put(category, initialRestore.first)
        }
    }
    val selectedColByRowId = remember {
        mutableStateMapOf<String, Int>().apply {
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

    val heroSourceRow = remember(rows) {
        rows.firstOrNull { !it.isContinueWatching && !it.isPlatformRow && it.items.isNotEmpty() }
            ?: rows.firstOrNull { !it.isPlatformRow && it.items.isNotEmpty() }
    }
    val heroItems = remember(heroSourceRow) {
        heroSourceRow?.items
            ?.distinctBy { "${it.resolvedMediaType.rawValue}:${it.id}" }
            ?.take(HERO_MAX_ROTATION_ITEMS)
            .orEmpty()
    }
    var heroIndex by remember { mutableIntStateOf(0) }
    val safeHeroIndex = if (heroItems.isEmpty()) 0 else heroIndex.coerceIn(0, heroItems.lastIndex)
    val heroItem = heroItems.getOrNull(safeHeroIndex)
    val heroCardKey = if (heroSourceRow != null && heroItem != null) {
        showcaseCardKeyFor(heroSourceRow.id, heroItem)
    } else {
        ""
    }
    var isHeroActive by remember {
        mutableStateOf(initialRestore == null && heroItem != null)
    }
    val libraryStore = app.libraryStore
    val libraryEntries by libraryStore.entries.collectAsState()
    var isHeroAutoPlaying by remember { mutableStateOf(true) }
    var isHeroRandomRotation by remember { mutableStateOf(true) }
    var heroResetNonce by remember { mutableIntStateOf(0) }
    var heroButtonsExplicitlyFocused by remember { mutableStateOf(false) }
    var heroButtonIndex by remember { mutableIntStateOf(0) } // 0 = Watch Now, 1 = My List, 2 = Details
    val heroExpandAnim = remember { Animatable(if (isHeroActive) 1f else 0f) }
    val showHeroBanner by remember {
        derivedStateOf { heroExpandAnim.value > 0.01f }
    }

    val safeActiveRow = if (rows.isEmpty()) 0 else (activeRowByCategory[category] ?: 0).coerceIn(0, rows.lastIndex)

    fun advanceHeroSlide(direction: Int = 1) {
        val count = heroItems.size
        if (count <= 1) return
        heroResetNonce++
        heroIndex = when {
            direction > 0 && isHeroRandomRotation && count > 2 -> {
                var candidate = Random.nextInt(count)
                if (candidate == safeHeroIndex) candidate = (candidate + 1) % count
                candidate
            }
            direction < 0 -> (safeHeroIndex - 1 + count) % count
            else -> (safeHeroIndex + 1) % count
        }
    }

    LaunchedEffect(isHeroActive, heroItem == null) {
        val target = if (isHeroActive && heroItem != null) 1f else 0f
        if (abs(heroExpandAnim.value - target) > 0.001f) {
            heroExpandAnim.animateTo(target, animationSpec = SHOWCASE_SPRING)
        }
    }

    val shouldAutoRotateHero = isRouteActive &&
        isHeroActive &&
        isHeroAutoPlaying &&
        heroItems.size > 1
    val heroRotationProgress = rememberHeroRotationProgress(
        isRunning = shouldAutoRotateHero,
        durationMs = HERO_AUTO_ROTATE_MS,
        resetKey = Triple(safeHeroIndex, heroResetNonce, category),
        onElapsed = { advanceHeroSlide(1) }
    )

    LaunchedEffect(safeHeroIndex, heroItems) {
        if (heroItems.size <= 1) return@LaunchedEffect
        val nextItem = heroItems[(safeHeroIndex + 1) % heroItems.size]
        val nextUrl = nextItem.backdropURL?.replace("/t/p/w780/", "/t/p/w1280/") ?: nextItem.posterURL
        if (!nextUrl.isNullOrBlank()) {
            val req = ImageRequest.Builder(context)
                .data(nextUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 720)
                .scale(Scale.FILL)
                .build()
            context.imageLoader.enqueue(req)
        }
    }

    LaunchedEffect(safeActiveRow) {
        if (safeActiveRow >= 1) {
            onRequestMoreRows()
        }
    }

    // Single continuous vertical cursor driving BOTH row scrolling and row expansion in lockstep.
    val vPosAnim = remember { Animatable((initialRestore?.first ?: 0).toFloat()) }
    var lastAppliedSnap by remember { mutableIntStateOf(0) }

    LaunchedEffect(safeActiveRow, category, snapToken, rows.isEmpty()) {
        if (rows.isEmpty()) return@LaunchedEffect
        val target = safeActiveRow.toFloat()
        if (lastCategory != category || lastAppliedSnap != snapToken) {
            if (lastCategory != category) {
                onStopHomePreviews()
                lastCategory = category
                heroIndex = 0
                heroButtonsExplicitlyFocused = false
                isHeroActive = heroItem != null
                heroButtonIndex = 0
                heroExpandAnim.snapTo(if (isHeroActive) 1f else 0f)
            }
            lastAppliedSnap = snapToken
            vPosAnim.snapTo(target)
        } else if (abs(vPosAnim.value - target) > 0.0005f) {
            vPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
        }
    }

    val autoplayAllowed = remember(autoplayPreviews, isRouteActive, networkConnected) {
        TrailerRepository.canAutoplay(
            context = context,
            autoplaySettingEnabled = autoplayPreviews && isRouteActive,
            networkMonitor = app.networkMonitor,
            isScrollingFast = false,
            isHeroTrailerPlaying = false
        )
    }

    // Drop focus from the top navigation bar (or Back-to-Home) straight onto the showcase stage.
    LaunchedEffect(focusContentTrigger, isCategorySynced, rows.isNotEmpty(), isStageAttached) {
        if (focusContentTrigger > handledFocusTrigger && isCategorySynced && rows.isNotEmpty() && isStageAttached) {
            handledFocusTrigger = focusContentTrigger
            if (isHeroActive) heroButtonsExplicitlyFocused = true
            withFrameNanos { }
            runCatching { stageFocusRequester.requestFocus() }
        }
    }

    // Focus the showcase stage once on initial launch (when no restore is pending).
    LaunchedEffect(rows.isNotEmpty(), isRouteActive, pendingFocusRestoreKey, isStageAttached, suppressInitialFocus) {
        if (!hasRequestedInitialFocus && rows.isNotEmpty() && isRouteActive && pendingFocusRestoreKey == null && isStageAttached) {
            if (suppressInitialFocus) {
                hasRequestedInitialFocus = true
                return@LaunchedEffect
            }
            withFrameNanos { }
            val focused = runCatching {
                stageFocusRequester.requestFocus()
                true
            }.getOrDefault(false)
            if (focused) hasRequestedInitialFocus = true
        }
    }

    // Restore exact row, card, and focus after returning from Details or the player.
    LaunchedEffect(pendingFocusRestoreKey, rows, isRouteActive, isStageAttached) {
        val restoreKey = pendingFocusRestoreKey ?: return@LaunchedEffect
        if (!isRouteActive || rows.isEmpty() || !isStageAttached) return@LaunchedEffect
        val match = findCardPosition(rows, restoreKey)
        if (match != null) {
            val matchedRow = rows[match.first]
            isHeroActive = false
            heroExpandAnim.snapTo(0f)
            activeRowByCategory[category] = match.first
            selectedColByRowId[matchedRow.id] = match.second
            hasRequestedInitialFocus = true
            snapToken++
            withFrameNanos { }
            runCatching { stageFocusRequester.requestFocus() }
        }
        onClearPendingFocusRestore()
    }

    // Keep D-pad key handler state current without re-allocating focus modifiers per step.
    val latestRows by rememberUpdatedState(rows)
    val latestCategory by rememberUpdatedState(category)
    val latestActiveRow by rememberUpdatedState(safeActiveRow)
    val latestOnMoveToTopNav by rememberUpdatedState(onMoveToTopNav)
    val latestOnOpenDetail by rememberUpdatedState(onOpenDetail)
    val latestOnResume by rememberUpdatedState(onResumeContinueWatching)
    val latestOnOpenWatch by rememberUpdatedState(onOpenWatch)
    val latestOnOpenPlatform by rememberUpdatedState(onOpenPlatform)
    val latestOnLoadMoreRow by rememberUpdatedState(onLoadMoreRow)
    val latestOnStopHomePreviews by rememberUpdatedState(onStopHomePreviews)
    val latestProgressByKey by rememberUpdatedState(progressByKey)
    val latestOnRemove by rememberUpdatedState(onRequestRemoveContinue)
    val latestHeroItem by rememberUpdatedState(heroItem)
    val latestHeroCardKey by rememberUpdatedState(heroCardKey)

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
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        // Full-bleed edge-to-edge hero backdrop spans top of screen down behind the peeking first row.
        val heroCanvasHeight = (viewportHeight * 0.78f).coerceIn(290.dp, 640.dp)
        // First content row peeks cleanly in the lower third over the hero's bottom fade.
        val heroRowStartY = (viewportHeight * 0.67f).coerceIn(248.dp, 500.dp)
        val heroShiftPx = with(density) { (heroRowStartY - topPadding).coerceAtLeast(0.dp).toPx() }
        val cardHeight = (viewportHeight * 0.42f).coerceIn(148.dp, 260.dp)
        val platformTileHeight = (viewportHeight * 0.145f).coerceIn(66.dp, 82.dp)
        val expandedWidth = (cardHeight * (16f / 9f)).coerceAtMost(viewportWidth * 0.49f)
        val posterWidth = (cardHeight * 0.65f).coerceIn(98.dp, 174.dp)

        val viewportWInt = with(density) { viewportWidth.roundToPx() }.coerceAtLeast(1)
        val viewportHInt = with(density) { viewportHeight.roundToPx() }.coerceAtLeast(1)
        val topPadPx = with(density) { topPadding.toPx() }
        val collapsedRowHPx = with(density) { (SHOWCASE_ROW_TITLE_HEIGHT + cardHeight).toPx() }
        val platformRowHPx = with(density) { (PLATFORM_ROW_TITLE_HEIGHT + platformTileHeight + 4.dp).toPx() }
        val metaHPx = with(density) { SHOWCASE_META_HEIGHT.toPx() }
        val rowSpacingPx = with(density) { SHOWCASE_ROW_SPACING.toPx() }
        val expandedRowHInt = (collapsedRowHPx + metaHPx).roundToInt().coerceAtLeast(1)

        // Compose only the active row, one above, and up to two below (handles compact icon strip cleanly).
        val visibleRowRange by remember(rows.size) {
            derivedStateOf {
                val vp = vPosAnim.value
                val start = (floor(vp).toInt() - 1).coerceIn(0, rows.lastIndex)
                val end = (ceil(vp).toInt() + 2).coerceIn(start, rows.lastIndex)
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
                                                    latestOnOpenWatch(targetHero.toWatchTarget(latestProgressByKey[key]))
                                                }
                                                1 -> {
                                                    libraryStore.toggleWatchlist(targetHero)
                                                }
                                                else -> {
                                                    latestOnOpenDetail(targetHero, latestHeroCardKey)
                                                }
                                            }
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionLeft -> {
                                        heroButtonsExplicitlyFocused = true
                                        heroButtonIndex = (heroButtonIndex - 1).coerceAtLeast(0)
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionRight -> {
                                        heroButtonsExplicitlyFocused = true
                                        heroButtonIndex = (heroButtonIndex + 1).coerceAtMost(2)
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
                                        if (curRow.isContinueWatching) {
                                            longPressJob = scope.launch {
                                                delay(550L)
                                                if (selectPressed) {
                                                    longPressTriggered = true
                                                    selectPressed = false
                                                    latestOnRemove(item)
                                                }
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
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (curRow.itemCount > 0) {
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, curRow.itemCount - 1)
                                    if (cIdx > 0) {
                                        selectedColByRowId[curRow.id] = cIdx - 1
                                    }
                                }
                                true
                            }
                            Key.DirectionRight -> {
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
                val heroEyebrow = when (category) {
                    HomeCategory.SHOWS -> "TOP SERIES"
                    HomeCategory.MOVIES -> "TOP FILM"
                    HomeCategory.HOME -> "TRENDING"
                }
                CinematicHeroBanner(
                    heroItems = heroItems,
                    heroIndex = safeHeroIndex,
                    eyebrowPrefix = heroEyebrow,
                    progressItem = progressByKey[activeHeroKey],
                    inWatchlist = libraryEntries[activeHeroKey]?.isWatchlist == true,
                    trailerRepository = trailerRepository,
                    rotationProgress = heroRotationProgress,
                    rotationDurationMs = HERO_AUTO_ROTATE_MS,
                    isAutoPlaying = isHeroAutoPlaying,
                    isRandomRotation = isHeroRandomRotation,
                    focusedButtonIndex = heroButtonIndex,
                    isHeroFocused = isContentFocused && isHeroActive,
                    horizontalPadding = horizontalPadding,
                    topClearance = topPadding,
                    contentBottomInset = (heroCanvasHeight - heroRowStartY + 18.dp).coerceAtLeast(24.dp),
                    isCompactHeight = viewport.isCompactHeight,
                    showRightRail = true,
                    onSelectSlide = { idx ->
                        heroIndex = idx.coerceIn(0, (heroItems.size - 1).coerceAtLeast(0))
                        heroResetNonce++
                    },
                    onPrevSlide = { advanceHeroSlide(-1) },
                    onNextSlide = { advanceHeroSlide(1) },
                    onToggleAutoPlay = { isHeroAutoPlaying = !isHeroAutoPlaying },
                    onToggleRandom = { isHeroRandomRotation = !isHeroRandomRotation },
                    onClickPlay = {
                        runCatching { stageFocusRequester.requestFocus() }
                        isHeroActive = true
                        heroButtonsExplicitlyFocused = true
                        heroButtonIndex = 0
                        onStopHomePreviews()
                        latestOnOpenWatch(heroItem.toWatchTarget(progressByKey[activeHeroKey]))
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
                        latestOnOpenDetail(heroItem, heroCardKey)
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
                        val isAdjacentRow = abs(rowIndex - safeActiveRow) == 1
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
                                    HomeCategory.HOME -> "all"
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
                                    tileHeight = platformTileHeight,
                                    onTapPlatform = { col ->
                                        runCatching { stageFocusRequester.requestFocus() }
                                        isHeroActive = false
                                        val curCol = (selectedColByRowId[row.id] ?: 0).coerceIn(0, (row.platforms.lastIndex).coerceAtLeast(0))
                                        if (rowIndex == latestActiveRow && col == curCol) {
                                            row.platforms.getOrNull(col)?.let { activatePlatform(row, it) }
                                        } else {
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[row.id] = col
                                        }
                                    }
                                )
                            } else {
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
                                    trailerRepository = trailerRepository,
                                    trailerPlayerHolder = trailerPlayerHolder,
                                    onTapCard = { col ->
                                        runCatching { stageFocusRequester.requestFocus() }
                                        isHeroActive = false
                                        val curCol = (selectedColByRowId[row.id] ?: 0).coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))
                                        if (rowIndex == latestActiveRow && col == curCol) {
                                            row.items.getOrNull(col)?.let { activateCard(row, it) }
                                        } else {
                                            activeRowByCategory[latestCategory] = rowIndex
                                            selectedColByRowId[row.id] = col
                                            if (row.slotSlug != null &&
                                                row.canLoadMore &&
                                                col >= (row.items.lastIndex - 4).coerceAtLeast(0)
                                            ) {
                                                latestOnLoadMoreRow(row.slotSlug)
                                            }
                                        }
                                    },
                                    onLongPressCard = if (row.isContinueWatching) {
                                        { col: Int ->
                                            val target = row.items.getOrNull(col)
                                            if (target != null) latestOnRemove(target)
                                        }
                                    } else {
                                        null
                                    }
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
                                val baseH = if (isPlat) platformRowHPx else collapsedRowHPx
                                val rowFactor = (1f - abs(k - vp)).coerceIn(0f, 1f)
                                val extraMeta = if (isPlat) 0f else activeMetaH * rowFactor
                                acc += baseH + extraMeta + rowSpacingPx
                            }
                            val frac = (vp - k0).coerceIn(0f, 1f)
                            val camY = camY0 + (camY1 - camY0) * frac
                            translationY = topPadPx + heroOffset + (targetY - camY)
                        }
                    }
                }
            }

            // Soft 56dp bottom fade so peeking lower rows dissolve cleanly into obsidian.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(StageBottomFadeBrush)
            )
        }
    }
}

private val StageBottomFadeBrush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        1.0f to CineObsidian
    )
)



