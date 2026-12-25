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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.model.CardChip
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.components.SHOWCASE_META_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_ROW_SPACING
import com.cinevault.tv.ui.components.SHOWCASE_ROW_TITLE_HEIGHT
import com.cinevault.tv.ui.components.SHOWCASE_SPRING
import com.cinevault.tv.ui.components.ShowcaseCardChipsRow
import com.cinevault.tv.ui.components.ShowcaseRowTV
import com.cinevault.tv.ui.components.showcaseCardKeyFor
import com.cinevault.tv.ui.components.showcaseRowOffsetPx
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.LocalTVViewport
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.util.PosterColorExtractor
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

private val HomeAmbientHorizontalScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian.copy(alpha = 0.94f),
        0.38f to CineObsidian.copy(alpha = 0.58f),
        0.76f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val HomeAmbientVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian.copy(alpha = 0.72f),
        0.32f to Color.Transparent,
        0.74f to CineObsidian.copy(alpha = 0.70f),
        1.0f to CineObsidian
    )
)

private const val HERO_MAX_ROTATION_ITEMS = 6
private const val HERO_AUTO_ROTATE_MS = 7000L

@Composable
internal fun TVShowcaseHomeContent(
    category: HomeCategory,
    isCategorySynced: Boolean,
    rows: List<HomeRow>,
    progressByKey: Map<String, PlaybackProgressItem>,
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
    onRequestMoreRows: () -> Unit,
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
        rows.firstOrNull { !it.isContinueWatching && it.items.isNotEmpty() } ?: rows.firstOrNull { it.items.isNotEmpty() }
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
    // Pause auto-rotation whenever the user explicitly focuses/interacts with the hero buttons,
    // scrolls down to rows, or leaves the Home screen.
    var heroButtonsExplicitlyFocused by remember { mutableStateOf(false) }
    var heroButtonIndex by remember { mutableIntStateOf(0) } // 0 = Play, 1 = More Info
    val heroExpandAnim = remember { Animatable(if (isHeroActive) 1f else 0f) }

    val safeActiveRow = if (rows.isEmpty()) 0 else (activeRowByCategory[category] ?: 0).coerceIn(0, rows.lastIndex)

    LaunchedEffect(isHeroActive, heroItem == null) {
        val target = if (isHeroActive && heroItem != null) 1f else 0f
        if (abs(heroExpandAnim.value - target) > 0.001f) {
            heroExpandAnim.animateTo(target, animationSpec = SHOWCASE_SPRING)
        }
    }

    val shouldAutoRotateHero = isRouteActive &&
        isHeroActive &&
        !heroButtonsExplicitlyFocused &&
        heroItems.size > 1
    LaunchedEffect(shouldAutoRotateHero, heroItems.size, category) {
        if (!shouldAutoRotateHero) return@LaunchedEffect
        while (true) {
            delay(HERO_AUTO_ROTATE_MS)
            heroIndex = (heroIndex + 1) % heroItems.size
        }
    }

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

    // Soft ambient radial tint derived from the focused title's poster palette.
    val activeRowObj = rows.getOrNull(safeActiveRow)
    val activeColIdx = if (activeRowObj != null && activeRowObj.items.isNotEmpty()) {
        (selectedColByRowId[activeRowObj.id] ?: 0).coerceIn(0, activeRowObj.items.lastIndex)
    } else {
        0
    }
    val activeTitleItem = activeRowObj?.items?.getOrNull(activeColIdx)
    val activeTintKey = activeTitleItem?.let { "${it.resolvedMediaType.rawValue}:${it.id}" }
    val activeTintUrl = activeTitleItem?.cardPosterURL ?: activeTitleItem?.cardBackdropURL
    var targetAmbientColor by remember {
        mutableStateOf(
            activeTintKey?.let { key ->
                PosterColorExtractor.cachedPalette(key)?.let { p ->
                    lerp(p.primaryColor, p.accentColor, 0.55f).copy(alpha = 0.30f)
                }
            } ?: Color.Transparent
        )
    }
    val ambientColorState = animateColorAsState(
        targetValue = targetAmbientColor,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "homeAmbientBackdropTint"
    )
    LaunchedEffect(activeTintKey, activeTintUrl) {
        val key = activeTintKey
        if (key == null) {
            targetAmbientColor = Color.Transparent
            return@LaunchedEffect
        }
        val cached = PosterColorExtractor.cachedPalette(key)
        if (cached != null) {
            targetAmbientColor = lerp(cached.primaryColor, cached.accentColor, 0.55f).copy(alpha = 0.30f)
            return@LaunchedEffect
        }
        val url = activeTintUrl
        if (url.isNullOrBlank()) {
            targetAmbientColor = Color.Transparent
            return@LaunchedEffect
        }
        delay(80L)
        val extracted = PosterColorExtractor.extractPalette(
            context = context,
            imageLoader = context.imageLoader,
            cacheKey = key,
            url = url
        )
        targetAmbientColor = if (extracted != null) {
            lerp(extracted.primaryColor, extracted.accentColor, 0.55f).copy(alpha = 0.30f)
        } else {
            Color.Transparent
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
    val latestOnStopHomePreviews by rememberUpdatedState(onStopHomePreviews)
    val latestProgressByKey by rememberUpdatedState(progressByKey)
    val latestOnRemove by rememberUpdatedState(onRequestRemoveContinue)
    val latestHeroItem by rememberUpdatedState(heroItem)
    val latestHeroCardKey by rememberUpdatedState(heroCardKey)

    var selectPressed by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var pendingSelectRow by remember { mutableStateOf<HomeRow?>(null) }
    var pendingSelectItem by remember { mutableStateOf<MediaItem?>(null) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }

    fun activateCard(row: HomeRow, item: MediaItem) {
        val cardKey = showcaseCardKeyFor(row.id, item)
        if (row.isContinueWatching) {
            latestOnResume(item, cardKey)
        } else {
            latestOnOpenDetail(item, cardKey)
        }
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
            .drawBehind {
                drawRect(CineObsidian)
                val ambient = ambientColorState.value
                if (ambient.alpha > 0.005f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to ambient,
                                0.50f to ambient.copy(alpha = ambient.alpha * 0.34f),
                                1.0f to Color.Transparent
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.06f),
                            radius = maxOf(size.width, size.height) * 0.92f
                        )
                    )
                }
            }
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
        val expandedWidth = (cardHeight * (16f / 9f)).coerceAtMost(viewportWidth * 0.49f)
        val posterWidth = (cardHeight * 0.65f).coerceIn(98.dp, 174.dp)

        // Reuse the exact w780 URL and decode size as ShowcaseRowTV so the ambient wash is a 100% Coil memory hit.
        val rowAmbientBackdropUrl = activeTitleItem?.cardBackdropURL
        val rowAmbientRequest = remember(rowAmbientBackdropUrl) {
            rowAmbientBackdropUrl?.let { url ->
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(780, 439)
                    .scale(Scale.FILL)
                    .build()
            }
        }

        val viewportWInt = with(density) { viewportWidth.roundToPx() }.coerceAtLeast(1)
        val viewportHInt = with(density) { viewportHeight.roundToPx() }.coerceAtLeast(1)
        val topPadPx = with(density) { topPadding.toPx() }
        val collapsedRowHPx = with(density) { (SHOWCASE_ROW_TITLE_HEIGHT + cardHeight).toPx() }
        val metaHPx = with(density) { SHOWCASE_META_HEIGHT.toPx() }
        val rowSpacingPx = with(density) { SHOWCASE_ROW_SPACING.toPx() }
        val expandedRowHInt = (collapsedRowHPx + metaHPx).roundToInt().coerceAtLeast(1)

        // Compose only the active row, one row above, and up to two peeking rows below.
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
                                            if (heroButtonIndex == 0) {
                                                latestOnStopHomePreviews()
                                                val key = "${targetHero.resolvedMediaType.rawValue}:${targetHero.id}"
                                                latestOnOpenWatch(targetHero.toWatchTarget(latestProgressByKey[key]))
                                            } else {
                                                latestOnOpenDetail(targetHero, latestHeroCardKey)
                                            }
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionLeft -> {
                                        heroButtonsExplicitlyFocused = true
                                        heroButtonIndex = 0
                                        return@onPreviewKeyEvent true
                                    }
                                    event.key == Key.DirectionRight -> {
                                        heroButtonsExplicitlyFocused = true
                                        heroButtonIndex = 1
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
                                if (event.nativeKeyEvent.repeatCount == 0 && curRow.items.isNotEmpty()) {
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, curRow.items.lastIndex)
                                    val item = curRow.items[cIdx]
                                    selectPressed = true
                                    longPressTriggered = false
                                    pendingSelectRow = curRow
                                    pendingSelectItem = item
                                    longPressJob?.cancel()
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
                                true
                            }
                            KeyEventType.KeyUp -> {
                                longPressJob?.cancel()
                                val wasPressed = selectPressed
                                val wasLong = longPressTriggered
                                val rowToOpen = pendingSelectRow
                                val itemToOpen = pendingSelectItem
                                selectPressed = false
                                longPressTriggered = false
                                if (wasPressed && !wasLong && rowToOpen != null && itemToOpen != null) {
                                    activateCard(rowToOpen, itemToOpen)
                                }
                                true
                            }
                            else -> false
                        }
                    } else if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (curRow.items.isNotEmpty()) {
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, curRow.items.lastIndex)
                                    if (cIdx > 0) {
                                        selectedColByRowId[curRow.id] = cIdx - 1
                                    }
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (curRow.items.isNotEmpty()) {
                                    val cIdx = (selectedColByRowId[curRow.id] ?: 0).coerceIn(0, curRow.items.lastIndex)
                                    if (cIdx < curRow.items.lastIndex) {
                                        selectedColByRowId[curRow.id] = cIdx + 1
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
            // Atmospheric full-bleed backdrop wash behind rows so sparse rows (like a 1-item Continue Watching)
            // never leave an empty black void on the right side of the screen.
            if (rowAmbientRequest != null && heroExpandAnim.value < 0.99f) {
                val ambientPainter = rememberAsyncImagePainter(model = rowAmbientRequest)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewportHeight * 0.76f)
                        .graphicsLayer {
                            alpha = (1f - heroExpandAnim.value.coerceIn(0f, 1f)) * 0.34f
                        }
                ) {
                    if (ambientPainter.state !is AsyncImagePainter.State.Error) {
                        Image(
                            painter = ambientPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(HomeAmbientHorizontalScrim)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(HomeAmbientVerticalScrim)
                    )
                }
            }

            if (heroItem != null && heroExpandAnim.value > 0.01f) {
                // Full-bleed edge-to-edge hero backdrop rendered behind the peeking Row 0.
                SpotlightHeroBanner(
                    item = heroItem,
                    heroIndex = safeHeroIndex,
                    heroCount = heroItems.size,
                    progressItem = progressByKey["${heroItem.resolvedMediaType.rawValue}:${heroItem.id}"],
                    trailerRepository = trailerRepository,
                    focusedButtonIndex = heroButtonIndex,
                    isHeroFocused = isContentFocused && isHeroActive,
                    horizontalPadding = horizontalPadding,
                    topClearance = topPadding,
                    contentBottomInset = (heroCanvasHeight - heroRowStartY + 18.dp).coerceAtLeast(24.dp),
                    isCompactHeight = viewport.isCompactHeight,
                    onClickPlay = {
                        runCatching { stageFocusRequester.requestFocus() }
                        isHeroActive = true
                        heroButtonsExplicitlyFocused = true
                        heroButtonIndex = 0
                        onStopHomePreviews()
                        val key = "${heroItem.resolvedMediaType.rawValue}:${heroItem.id}"
                        latestOnOpenWatch(heroItem.toWatchTarget(progressByKey[key]))
                    },
                    onClickMoreInfo = {
                        runCatching { stageFocusRequester.requestFocus() }
                        isHeroActive = true
                        heroButtonsExplicitlyFocused = true
                        heroButtonIndex = 1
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
                        val selectedCol = (selectedColByRowId[row.id] ?: 0).coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))

                        key(row.id) {
                            val rowExpandProvider = remember(rowIndex, vPosAnim, heroExpandAnim) {
                                {
                                    val rowFactor = (1f - abs(rowIndex - vPosAnim.value)).coerceIn(0f, 1f)
                                    rowFactor * (1f - heroExpandAnim.value.coerceIn(0f, 1f))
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
                },
                modifier = Modifier.fillMaxSize()
            ) { measurables, _ ->
                val placeables = ArrayList<Placeable>(measurables.size)
                for (i in measurables.indices) {
                    placeables.add(measurables[i].measure(fixedRowConstraints))
                }
                layout(viewportWInt, viewportHInt) {
                    for (i in placeables.indices) {
                        val rowIndex = visibleRowIndices[i]
                        placeables[i].placeRelativeWithLayer(x = 0, y = 0) {
                            val vp = vPosAnim.value
                            val heroOffset = heroExpandAnim.value.coerceIn(0f, 1f) * heroShiftPx
                            translationY = topPadPx + heroOffset + showcaseRowOffsetPx(
                                dv = rowIndex - vp,
                                collapsedH = collapsedRowHPx,
                                metaH = metaHPx * (1f - heroExpandAnim.value.coerceIn(0f, 1f)),
                                spacing = rowSpacingPx
                            )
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
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                1.0f to CineObsidian
                            )
                        )
                    )
            )
        }
    }
}

private val HeroLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.96f),
        0.26f to Color.Black.copy(alpha = 0.84f),
        0.48f to Color.Black.copy(alpha = 0.42f),
        0.68f to Color.Black.copy(alpha = 0.10f),
        1.0f to Color.Transparent
    )
)

private val HeroBottomDissolveScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.56f),
        0.18f to Color.Black.copy(alpha = 0.14f),
        0.34f to Color.Transparent,
        0.58f to Color.Transparent,
        0.78f to CineObsidian.copy(alpha = 0.62f),
        0.92f to CineObsidian.copy(alpha = 0.94f),
        1.0f to CineObsidian
    )
)

@Composable
private fun SpotlightHeroBanner(
    item: MediaItem,
    heroIndex: Int,
    heroCount: Int,
    progressItem: PlaybackProgressItem?,
    trailerRepository: TrailerRepository,
    focusedButtonIndex: Int,
    isHeroFocused: Boolean,
    horizontalPadding: Dp,
    topClearance: Dp,
    contentBottomInset: Dp,
    isCompactHeight: Boolean,
    onClickPlay: () -> Unit,
    onClickMoreInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasResume = progressItem != null && progressItem.progressFraction in 0.02..0.92
    val activeItemKey = "${item.resolvedMediaType.rawValue}:${item.id}"
    var chips by remember(activeItemKey) { mutableStateOf<List<CardChip>>(emptyList()) }
    var activeMeta by remember(activeItemKey) { mutableStateOf(trailerRepository.quickFallbackMetadata(item)) }

    LaunchedEffect(activeItemKey) {
        activeMeta = trailerRepository.quickFallbackMetadata(item)
        activeMeta = trailerRepository.resolvePreviewMetadata(item, allowNetwork = true)
    }

    LaunchedEffect(activeItemKey) {
        val loaded = trailerRepository.loadCardChips(item)
        chips = loaded.take(1)
    }

    val activeCert = activeMeta.certification?.takeIf { it.isNotBlank() }

    Box(
        modifier = modifier
            .background(CineObsidian)
            .clipToBounds()
    ) {
        Crossfade(
            targetState = item,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            label = "heroBackdropCrossfade",
            modifier = Modifier.fillMaxSize()
        ) { currentItem ->
            val currentKey = "${currentItem.resolvedMediaType.rawValue}:${currentItem.id}"
            var meta by remember(currentKey) { mutableStateOf(trailerRepository.quickFallbackMetadata(currentItem)) }

            LaunchedEffect(currentKey) {
                meta = trailerRepository.quickFallbackMetadata(currentItem)
                meta = trailerRepository.resolvePreviewMetadata(currentItem, allowNetwork = true)
            }

            val backdropUrl = (currentItem.backdropURL ?: meta.backdropUrl)
                ?.replace("/t/p/w780/", "/t/p/w1280/")
                ?: currentItem.posterURL
            val backdropRequest = remember(backdropUrl) {
                backdropUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .allowRgb565(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(1280, 720)
                        .scale(Scale.FILL)
                        .build()
                }
            }
            val logoRequest = remember(meta.logoUrl) {
                meta.logoUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(640, 200)
                        .build()
                }
            }

            val isSeries = currentItem.resolvedMediaType == MediaType.TV
            val genresLine = remember(meta.genres) {
                meta.genres.filter { it.isNotBlank() }.take(3).joinToString("  •  ")
            }
            val runtimeOrSeasons = meta.runtimeOrSeasons?.takeIf { it.isNotBlank() }
            val cert = meta.certification?.takeIf { it.isNotBlank() }
            val synopsis = (meta.overview ?: currentItem.overview).orEmpty().trim()
            val vote = currentItem.voteAverage?.takeIf { it > 0.0 }
            val matchPercent = vote?.let { ((it * 10.0).roundToInt()).coerceIn(60, 99) }
            val ratingLabel = vote?.let { String.format(Locale.US, "%.1f", it) }

            val logoMaxHeight = when {
                isCompactHeight && hasResume -> 44.dp
                isCompactHeight -> 52.dp
                else -> 72.dp
            }
            val buttonRowReserve = if (hasResume) 70.dp else 56.dp

            Box(modifier = Modifier.fillMaxSize()) {
                // Full-bleed widescreen artwork slightly right-weighted like Netflix TV.
                if (backdropRequest != null) {
                    val painter = rememberAsyncImagePainter(model = backdropRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        PosterFallbackBox(title = currentItem.displayTitle)
                    } else {
                        Image(
                            painter = painter,
                            contentDescription = currentItem.displayTitle,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopEnd,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    PosterFallbackBox(title = currentItem.displayTitle)
                }

                // Multi-layer cinematic scrims: rich left editorial readability + top nav + bottom obsidian dissolve.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(HeroLeftScrim)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(HeroBottomDissolveScrim)
                )

                // Left-aligned Netflix-style editorial stack, cleanly bounded between top nav and peeking Row 0.
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 5.dp else 8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.50f)
                        .padding(
                            start = horizontalPadding,
                            top = topClearance,
                            bottom = contentBottomInset + buttonRowReserve,
                            end = 16.dp
                        )
                ) {
                    // Signature crimson accent eyebrow (CINEVAULT SERIES / FILM)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(15.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(CineAccentRed)
                        )
                        Text(
                            text = if (isSeries) "CINEVAULT  SERIES" else "CINEVAULT  FILM",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.4.sp,
                            maxLines = 1
                        )
                    }

                    // Crisp display logo or cinema typography fallback
                    Box(
                        contentAlignment = Alignment.BottomStart,
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .heightIn(max = logoMaxHeight)
                    ) {
                        val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                        if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
                            Image(
                                painter = logoPainter,
                                contentDescription = currentItem.displayTitle,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = logoMaxHeight)
                            )
                        } else {
                            Text(
                                text = currentItem.displayTitle,
                                color = Color.White,
                                fontSize = if (isCompactHeight) 30.sp else 38.sp,
                                lineHeight = if (isCompactHeight) 34.sp else 42.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.6).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.75f),
                                        offset = Offset(0f, 3f),
                                        blurRadius = 10f
                                    )
                                )
                            )
                        }
                    }

                    // Netflix-style metadata strip: Match % · Year · Maturity · Runtime/Seasons · HD
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        if (matchPercent != null && vote >= 6.2) {
                            Text(
                                text = "${matchPercent}% Match",
                                color = Color(0xFF46D369),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        } else if (ratingLabel != null) {
                            Text(
                                text = "★ $ratingLabel",
                                color = Color(0xFFF5C518),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        if (currentItem.year.isNotEmpty()) {
                            Text(
                                text = currentItem.year,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        if (cert != null) {
                            Text(
                                text = cert,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        if (runtimeOrSeasons != null) {
                            Text(
                                text = runtimeOrSeasons,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "HD",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }

                    if (genresLine.isNotEmpty()) {
                        Text(
                            text = genresLine,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (synopsis.isNotEmpty()) {
                        Text(
                            text = synopsis,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = if (isCompactHeight) 13.5.sp else 14.5.sp,
                            lineHeight = if (isCompactHeight) 18.5.sp else 20.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.70f),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 6f
                                )
                            )
                        )
                    }
                }
            }
        }

        // Action buttons & optional resume bar kept outside the crossfade so D-pad focus never flickers.
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = horizontalPadding, bottom = contentBottomInset)
        ) {
            if (hasResume && progressItem != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressItem.progressFraction.toFloat().coerceIn(0.04f, 1f))
                                .background(CineAccentRed)
                        )
                    }
                    val remainingMin = (((progressItem.durationSeconds - progressItem.positionSeconds).coerceAtLeast(0.0)) / 60.0).roundToInt()
                    if (remainingMin > 0) {
                        Text(
                            text = "${remainingMin}m left",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroActionButton(
                    text = if (hasResume) "Resume" else "Play",
                    icon = Icons.Default.PlayArrow,
                    isPrimary = true,
                    isFocused = isHeroFocused && focusedButtonIndex == 0,
                    onClick = onClickPlay
                )
                HeroActionButton(
                    text = "More Info",
                    icon = Icons.Default.Info,
                    isPrimary = false,
                    isFocused = isHeroFocused && focusedButtonIndex == 1,
                    onClick = onClickMoreInfo
                )
            }
        }

        // Optional editorial chip cleanly below top nav on the upper-right.
        if (chips.isNotEmpty()) {
            ShowcaseCardChipsRow(
                chips = chips,
                maxWidth = 320.dp,
                spacing = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = horizontalPadding, top = topClearance)
            )
        }

        // Right-edge Netflix-style Maturity Rating Slab + sleek horizontal slide indicator bars.
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = contentBottomInset + 4.dp)
        ) {
            if (activeCert != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(34.dp)
                        .background(Color(0x99141414))
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                    Text(
                        text = activeCert,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 12.dp, end = horizontalPadding)
                    )
                }
            }

            if (heroCount > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = horizontalPadding)
                ) {
                    for (i in 0 until heroCount) {
                        val isSelected = i == heroIndex
                        val barWidth by animateDpAsState(
                            targetValue = if (isSelected) 22.dp else 8.dp,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            label = "heroSlideBarWidth"
                        )
                        Box(
                            modifier = Modifier
                                .width(barWidth)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (isSelected) Color.White else Color.White.copy(alpha = 0.34f)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isPrimary: Boolean,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val buttonShape = RoundedCornerShape(6.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isPrimary -> Color.White.copy(alpha = 0.86f)
            else -> Color(0xB82E2E2E)
        },
        animationSpec = tween(durationMillis = 110),
        label = "heroActionBg"
    )
    val fgColor = if (isFocused || isPrimary) Color.Black else Color.White
    val borderMod = when {
        isFocused -> Modifier.border(2.5.dp, Color.White, buttonShape)
        !isPrimary -> Modifier.border(1.dp, Color.White.copy(alpha = 0.24f), buttonShape)
        else -> Modifier
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                val s = if (isFocused) 1.06f else 1f
                scaleX = s
                scaleY = s
            }
            .height(44.dp)
            .clip(buttonShape)
            .background(bgColor)
            .then(borderMod)
            .focusProperties { canFocus = false }
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(22.dp))
        Text(
            text = text,
            color = fgColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

