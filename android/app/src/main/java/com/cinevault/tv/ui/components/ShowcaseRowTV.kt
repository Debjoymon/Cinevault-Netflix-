package com.cinevault.tv.ui.components

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalActiveSharedCardKey
import com.cinevault.tv.LocalAnimatedVisibilityScope
import com.cinevault.tv.LocalSharedTransitionScope
import com.cinevault.tv.data.TrailerMetadata
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.theme.cineAccent
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.InterFontFamily
import com.cinevault.tv.viewmodel.HomeRow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Critically damped spring shared across horizontal card gliding and vertical row transitions.
 * Preserves live velocity across rapid D-pad presses with zero bounce or overshoot.
 */
val SHOWCASE_SPRING = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 680f,
    visibilityThreshold = 0.004f
)

val CARD_CORNER = 8.dp
val SHOWCASE_ROW_TITLE_HEIGHT = 36.dp
val SHOWCASE_META_HEIGHT = 88.dp
val SHOWCASE_ROW_SPACING = 22.dp
val SHOWCASE_CARD_SPACING = 18.dp

private const val POSTER_DECODE_W = 342
private const val POSTER_DECODE_H = 513
private const val BACKDROP_DECODE_W = 780
private const val BACKDROP_DECODE_H = 439

private val ProgressTrackColor = Color.White.copy(alpha = 0.24f)

fun showcaseCardKeyFor(rowId: String, item: MediaItem): String =
    "${rowId}_${item.resolvedMediaType.rawValue}_${item.id}"

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun buildPosterRequest(context: Context, url: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(url)
        .size(POSTER_DECODE_W, POSTER_DECODE_H)
        .scale(Scale.FILL)
        .crossfade(false)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .build()

private fun buildBackdropRequest(context: Context, url: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(url)
        .size(BACKDROP_DECODE_W, BACKDROP_DECODE_H)
        .scale(Scale.FILL)
        .crossfade(false)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .build()

/**
 * Center-snapping carousel (viewAligned) with interactive scroll transitions,
 * prominent center poster, dimmer tilted side posters, and inner image parallax.
 */
@Composable
fun ShowcaseRowTV(
    row: HomeRow,
    isRowActive: Boolean,
    isAdjacentRow: Boolean,
    rowExpandProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean,
    isContentFocused: Boolean,
    isRouteActive: Boolean,
    selectedColIndex: Int,
    snapToken: Int,
    horizontalPadding: Dp,
    expandedWidth: Dp,
    posterWidth: Dp,
    cardHeight: Dp,
    progressByKey: Map<String, PlaybackProgressItem>,
    autoplayAllowed: Boolean,
    trailerRepository: TrailerRepository,
    trailerPlayerHolder: TrailerPreviewPlayerHolder,
    onTapCard: (Int) -> Unit,
    onLongPressCard: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val items = row.items
    if (items.isEmpty()) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current

    val posterWPx = with(density) { posterWidth.toPx() }
    val cardHPx = with(density) { cardHeight.toPx() }
    val spacingPx = with(density) { SHOWCASE_CARD_SPACING.toPx() }
    val rankSlotWidth = if (row.isRanked) (cardHeight * 0.28f).coerceIn(52.dp, 72.dp) else 0.dp
    val rankOverlap = if (row.isRanked) 16.dp else 0.dp
    val rankLeadPx = with(density) { rankSlotWidth.toPx() }
    val nodeWInt = (rankLeadPx + posterWPx).roundToInt().coerceAtLeast(1)
    val cardHInt = cardHPx.roundToInt().coerceAtLeast(1)

    val safeSelectedCol = selectedColIndex.coerceIn(0, items.lastIndex)
    val activeItem = items[safeSelectedCol]
    val activeItemKey = "${activeItem.resolvedMediaType.rawValue}:${activeItem.id}"

    // Respect system Reduce Motion setting
    val isReduceMotion = remember {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    // Single continuous cursor driving horizontal carousel glide with sub-pixel smoothness.
    val hPosAnim = remember(row.id) { Animatable(safeSelectedCol.toFloat()) }
    var lastSnapToken by remember(row.id) { mutableIntStateOf(snapToken) }

    LaunchedEffect(safeSelectedCol, snapToken, row.id) {
        val target = safeSelectedCol.toFloat()
        if (isReduceMotion || lastSnapToken != snapToken) {
            lastSnapToken = snapToken
            hPosAnim.snapTo(target)
        } else if (abs(hPosAnim.value - target) > 0.0005f) {
            hPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
        }
    }

    // Light haptic feedback on each snap (skip initial mount)
    var didInitialHaptic by remember(row.id) { mutableStateOf(false) }
    LaunchedEffect(safeSelectedCol, isRowActive) {
        if (!isRowActive) {
            didInitialHaptic = false
            return@LaunchedEffect
        }
        if (didInitialHaptic) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else {
            didInitialHaptic = true
        }
    }

    val prefetchedLogos = remember(row.id) { mutableStateMapOf<String, String>() }
    val prefetchedBackdrops = remember(row.id) { mutableStateMapOf<String, String>() }

    var activeMetadata by remember(activeItemKey) {
        mutableStateOf(trailerRepository.quickFallbackMetadata(activeItem))
    }
    LaunchedEffect(activeItemKey, isRowActive, isRouteActive) {
        val quick = trailerRepository.quickFallbackMetadata(activeItem)
        activeMetadata = quick
        quick.logoUrl?.let { if (prefetchedLogos[activeItemKey] != it) prefetchedLogos[activeItemKey] = it }
        quick.backdropUrl?.let { if (prefetchedBackdrops[activeItemKey] != it) prefetchedBackdrops[activeItemKey] = it }
        if (!isRowActive || !isRouteActive) return@LaunchedEffect
        delay(220L)
        val resolved = trailerRepository.resolvePreviewMetadata(activeItem, allowNetwork = true)
        activeMetadata = resolved
        resolved.logoUrl?.let { if (prefetchedLogos[activeItemKey] != it) prefetchedLogos[activeItemKey] = it }
        resolved.backdropUrl?.let { if (prefetchedBackdrops[activeItemKey] != it) prefetchedBackdrops[activeItemKey] = it }

        // Prefetch DetailScreen assets
        delay(120L)
        val detailHeroUrl = activeItem.backdropURL ?: resolved.backdropUrl
        if (!detailHeroUrl.isNullOrBlank()) {
            context.imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(detailHeroUrl)
                    .crossfade(false)
                    .allowRgb565(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1280, 720)
                    .scale(Scale.FILL)
                    .build()
            )
        }
    }

    // Lookahead prefetching for nearby posters so fast navigation stays 100% fluid.
    LaunchedEffect(safeSelectedCol, isRowActive, isAdjacentRow, isRouteActive, items.size) {
        if (!isRouteActive || (!isRowActive && !isAdjacentRow)) return@LaunchedEffect
        delay(100L)
        val loader = context.imageLoader
        val posterRange = (safeSelectedCol - 4).coerceAtLeast(0)..(safeSelectedCol + 6).coerceAtMost(items.lastIndex)
        for (idx in posterRange) {
            val it = items.getOrNull(idx) ?: continue
            it.cardPosterURL?.let { url -> loader.enqueue(buildPosterRequest(context, url)) }
        }
    }

    // Inline trailer playback after settling on center poster
    var settledOnCard by remember(activeItemKey) { mutableStateOf(false) }
    var dwellForTrailer by remember(activeItemKey) { mutableStateOf(false) }
    LaunchedEffect(activeItemKey, isRowActive, isContentFocused, isRouteActive, autoplayAllowed) {
        settledOnCard = false
        dwellForTrailer = false
        if (!isRowActive || !isContentFocused || !isRouteActive) return@LaunchedEffect
        delay(260L)
        settledOnCard = true
        if (!autoplayAllowed) return@LaunchedEffect
        delay(800L)
        dwellForTrailer = true
    }
    val shouldPlayActiveVideo = dwellForTrailer &&
        isRowActive &&
        isContentFocused &&
        isRouteActive &&
        autoplayAllowed &&
        activeMetadata.source != null

    // Generous view window with 5 cards lead and 6 cards trail:
    // Guarantees left side never goes black when scrolling right.
    val visibleRange by remember(items.size, isRowActive) {
        derivedStateOf {
            val pos = hPosAnim.value
            val lead = 5
            val trail = 6
            val start = (floor(pos).toInt() - lead).coerceIn(0, items.lastIndex)
            val end = (ceil(pos).toInt() + trail).coerceIn(start, items.lastIndex)
            start..end
        }
    }

    val showMetadataPanel by remember(isRowActive, rowExpandProvider) {
        derivedStateOf { isRowActive || rowExpandProvider() > 0.01f }
    }
    val latestOnTapCard by rememberUpdatedState(onTapCard)
    val latestOnLongPressCard by rememberUpdatedState(onLongPressCard)

    fun hitTestCard(tapX: Float, viewportW: Float): Int? {
        val pos = hPosAnim.value
        val centerTargetX = (viewportW - (posterWPx + rankLeadPx)) / 2f
        val slot = posterWPx + rankLeadPx + spacingPx
        for (idx in visibleRange) {
            val d = idx - pos
            val x = centerTargetX + d * slot
            val w = rankLeadPx + posterWPx
            if (tapX >= x && tapX <= x + w) return idx
        }
        return null
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Row Title (Left-aligned with horizontalPadding)
        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(SHOWCASE_ROW_TITLE_HEIGHT)
                .padding(horizontal = horizontalPadding)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = 0.76f + 0.24f * rowExpandProvider().coerceIn(0f, 1f)
                }
            ) {
                if (row.isRanked) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(cineAccent)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "TOP 10",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = row.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val visibleCols = remember(visibleRange.first, visibleRange.last) {
            (visibleRange.first..visibleRange.last).toList()
        }
        val fixedCardConstraints = remember(nodeWInt, cardHInt) {
            Constraints.fixed(nodeWInt, cardHInt)
        }

        // Center-snapping Carousel Layout
        Layout(
            content = {
                for (colIndex in visibleCols) {
                    val item = items[colIndex]
                    val cardKey = showcaseCardKeyFor(row.id, item)
                    val itemKey = "${item.resolvedMediaType.rawValue}:${item.id}"
                    val isSelected = colIndex == safeSelectedCol
                    val progressFraction = progressByKey[itemKey]
                        ?.progressFraction
                        ?.toFloat()
                        ?.coerceIn(0f, 1f)
                        ?: 0f

                    key(cardKey) {
                        val currentPosProvider = remember(hPosAnim) { { hPosAnim.value } }
                        ShowcaseCarouselCard(
                            item = item,
                            cardKey = cardKey,
                            colIndex = colIndex,
                            posterWidth = posterWidth,
                            cardHeight = cardHeight,
                            currentPosProvider = currentPosProvider,
                            isRowActive = isRowActive,
                            isContentFocusedProvider = isContentFocusedProvider,
                            rowExpandProvider = rowExpandProvider,
                            isSettledActive = isRowActive && isSelected && settledOnCard,
                            isReduceMotion = isReduceMotion,
                            progressFraction = progressFraction,
                            trailerSource = if (isRowActive && isSelected && shouldPlayActiveVideo) activeMetadata.source else null,
                            playerHolder = trailerPlayerHolder,
                            rank = if (row.isRanked) colIndex + 1 else null,
                            rankSlotWidth = rankSlotWidth,
                            rankOverlap = rankOverlap
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .pointerInput(row.id, items.size, onLongPressCard != null) {
                    detectTapGestures(
                        onTap = { offset ->
                            val idx = hitTestCard(offset.x, size.width.toFloat())
                            if (idx != null) latestOnTapCard(idx)
                        },
                        onLongPress = if (onLongPressCard != null) {
                            { offset ->
                                val idx = hitTestCard(offset.x, size.width.toFloat())
                                if (idx != null) latestOnLongPressCard?.invoke(idx)
                            }
                        } else {
                            null
                        }
                    )
                }
        ) { measurables, constraints ->
            val placeables = ArrayList<Placeable>(measurables.size)
            for (i in measurables.indices) {
                placeables.add(measurables[i].measure(fixedCardConstraints))
            }
            layout(constraints.maxWidth, cardHInt) {
                val viewportW = constraints.maxWidth.toFloat()
                val totalCardW = posterWPx + rankLeadPx
                val centerTargetX = (viewportW - totalCardW) / 2f
                val slot = totalCardW + spacingPx
                val pos = hPosAnim.value

                for (i in placeables.indices) {
                    val colIndex = visibleCols[i]
                    val d = colIndex - pos
                    val absD = abs(d)
                    // High z-index on center poster so it scales cleanly above tilted side posters
                    val cardZIndex = if (isRowActive && colIndex == safeSelectedCol) {
                        10f
                    } else {
                        (5f - absD.coerceAtMost(4f)).coerceAtLeast(0f)
                    }
                    placeables[i].placeRelativeWithLayer(x = 0, y = 0, zIndex = cardZIndex) {
                        translationX = centerTargetX + d * slot
                    }
                }
            }
        }

        // Title and info below the center poster that animate when selection changes
        if (showMetadataPanel) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SHOWCASE_META_HEIGHT)
                    .graphicsLayer {
                        val re = rowExpandProvider().coerceIn(0f, 1f)
                        alpha = smoothStep(0.28f, 0.92f, re)
                        translationY = (1f - re) * -8f
                    }
            ) {
                AnimatedContent(
                    targetState = activeItem,
                    transitionSpec = {
                        if (isReduceMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 6 }) togetherWith
                                (fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                    slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 8 })
                        }
                    },
                    label = "carouselMetaAnimated"
                ) { currentItem ->
                    ShowcaseMetadataPanel(
                        item = currentItem,
                        metadata = if (currentItem.id == activeItem.id) activeMetadata else null,
                        progressItem = if (row.isContinueWatching) {
                            progressByKey["${currentItem.resolvedMediaType.rawValue}:${currentItem.id}"]
                        } else {
                            null
                        },
                        isContinueWatching = row.isContinueWatching,
                        horizontalPadding = horizontalPadding,
                        maxWidth = 640.dp
                    )
                }
            }
        }
    }
}

/**
 * Individual carousel poster card featuring:
 * - Center poster at full size (1.05x on focus) with crisp white border.
 * - Side posters slightly smaller (0.88x) and dimmer (0.65x) with a subtle 3D tilt.
 * - Parallax translation on the image inside each poster as it scrolls.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ShowcaseCarouselCard(
    item: MediaItem,
    cardKey: String,
    colIndex: Int,
    posterWidth: Dp,
    cardHeight: Dp,
    currentPosProvider: () -> Float,
    isRowActive: Boolean,
    isContentFocusedProvider: () -> Boolean,
    rowExpandProvider: () -> Float,
    isSettledActive: Boolean,
    isReduceMotion: Boolean,
    progressFraction: Float,
    trailerSource: TrailerSource?,
    playerHolder: TrailerPreviewPlayerHolder,
    rank: Int? = null,
    rankSlotWidth: Dp = 0.dp,
    rankOverlap: Dp = 0.dp
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val parallaxStepPx = with(density) { 10.dp.toPx() }
    val parallaxMaxPx = with(density) { 16.dp.toPx() }
    val posterUrl = item.cardPosterURL
    val posterRequest = remember(posterUrl) { posterUrl?.let { buildPosterRequest(context, it) } }

    val stillZoom = remember(cardKey) { Animatable(1.0f) }
    var isVideoShowing by remember(cardKey) { mutableStateOf(false) }

    LaunchedEffect(cardKey, isSettledActive, isVideoShowing, isReduceMotion) {
        if (isSettledActive && !isVideoShowing && !isReduceMotion) {
            stillZoom.animateTo(
                targetValue = 1.05f,
                animationSpec = tween(durationMillis = 8000, easing = FastOutSlowInEasing)
            )
        } else if (!isSettledActive || isReduceMotion) {
            if (stillZoom.value != 1.0f) stillZoom.snapTo(1.0f)
        } else {
            stillZoom.stop()
        }
    }

    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val activeSharedCardKey = LocalActiveSharedCardKey.current
    val isSharedActive = activeSharedCardKey?.value == cardKey

    val sharedArtModifier = if (isSharedActive && sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState(key = "poster-${item.id}"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = { _, _ -> tween(durationMillis = 220, easing = FastOutSlowInEasing) }
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = if (rank != null) {
            Modifier.size(rankSlotWidth + posterWidth, cardHeight)
        } else {
            Modifier.size(posterWidth, cardHeight)
        }
    ) {
        // Top 10 Rank Number if present
        if (rank != null) {
            Top10RankNumber(
                rank = rank,
                isCompact = false,
                outlineAlphaProvider = {
                    val pos = currentPosProvider()
                    val absD = abs(colIndex - pos)
                    (1f - (absD * 0.30f).coerceAtMost(0.55f))
                },
                modifier = Modifier
                    .width(rankSlotWidth + rankOverlap)
                    .align(Alignment.BottomStart)
            )
        }

        // Poster Box with 3D tilt, dynamic scale, dimming, and focus elevation
        Box(
            modifier = Modifier
                .size(posterWidth, cardHeight)
                .align(if (rank != null) Alignment.TopEnd else Alignment.TopStart)
                .then(sharedArtModifier)
                .graphicsLayer {
                    val pos = currentPosProvider()
                    val d = colIndex - pos
                    val absD = abs(d)
                    val isCenter = absD < 0.35f
                    val focused = isContentFocusedProvider()

                    // Requirement 2: Center poster at full size, side posters slightly smaller and dimmer
                    val s = if (isCenter && isRowActive && focused) {
                        1.05f
                    } else {
                        (1f - (absD * 0.08f).coerceAtMost(0.18f))
                    }
                    scaleX = s
                    scaleY = s

                    // Dimmer side posters
                    val rowAlpha = rowExpandProvider().coerceIn(0.55f, 1f)
                    val dimAlpha = (1f - (absD * 0.22f).coerceAtMost(0.42f))
                    alpha = dimAlpha * rowAlpha

                    // Subtle 3D tilt (disabled when Reduce Motion is active)
                    rotationY = if (isReduceMotion) 0f else (-d * 6.5f).coerceIn(-14f, 14f)
                    cameraDistance = 16f * density.density
                    shadowElevation = if (isCenter && isRowActive && focused) 16f else 0f
                }
                .clip(RoundedCornerShape(CARD_CORNER))
                .background(CineCard)
                .drawWithContent {
                    drawContent()
                    val pos = currentPosProvider()
                    val d = colIndex - pos
                    val isCenter = abs(d) < 0.35f
                    val focused = isContentFocusedProvider()

                    if (isCenter && isRowActive && focused) {
                        val strokeW = 2.5.dp.toPx()
                        val half = strokeW * 0.5f
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(half, half),
                            size = Size((size.width - strokeW).coerceAtLeast(0f), (size.height - strokeW).coerceAtLeast(0f)),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                (CARD_CORNER.toPx() - half).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = strokeW)
                        )
                    } else {
                        val strokeW = 1.dp.toPx()
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.12f),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(CARD_CORNER.toPx()),
                            style = Stroke(width = strokeW)
                        )
                    }
                }
        ) {
            // Poster Artwork with Light Parallax Shift
            if (posterRequest != null) {
                val posterPainter = rememberAsyncImagePainter(model = posterRequest)
                if (posterPainter.state is AsyncImagePainter.State.Error) {
                    PosterFallbackBox(title = item.displayTitle)
                } else {
                    Image(
                        painter = posterPainter,
                        contentDescription = item.displayTitle,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // Light parallax effect on the image inside each poster (dp-scaled, Reduce Motion aware)
                                val pos = currentPosProvider()
                                val d = colIndex - pos
                                if (isReduceMotion) {
                                    translationX = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                } else {
                                    translationX = (-d * parallaxStepPx).coerceIn(-parallaxMaxPx, parallaxMaxPx)
                                    val s = 1.12f * stillZoom.value
                                    scaleX = s
                                    scaleY = s
                                }
                            }
                    )
                }
            } else {
                PosterFallbackBox(title = item.displayTitle)
            }

            // Inline Trailer Preview when dwelling on center card
            if (trailerSource != null) {
                ShowcaseVideoOverlay(
                    cardKey = cardKey,
                    trailerSource = trailerSource,
                    playerHolder = playerHolder,
                    onVideoShowingChanged = { isVideoShowing = it }
                )
            } else if (isVideoShowing) {
                SideEffect { isVideoShowing = false }
            }

            // Watched Progress Bar
            if (progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(ProgressTrackColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction.coerceIn(0.04f, 1f))
                            .background(cineAccent)
                    )
                }
            }
        }
    }
}

@Composable
fun Top10RankNumber(
    rank: Int,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
    outlineAlphaProvider: () -> Float = { 0.80f }
) {
    val density = LocalDensity.current
    val isDoubleDigit = rank >= 10
    val fontSizeSp = when {
        isCompact && isDoubleDigit -> 76.sp
        isCompact -> 98.sp
        isDoubleDigit -> 96.sp
        else -> 122.sp
    }
    val letterSpacingSp = when {
        isCompact && isDoubleDigit -> (-8).sp
        isCompact -> (-3).sp
        isDoubleDigit -> (-10).sp
        else -> (-4).sp
    }
    val strokeWidthPx = with(density) { (if (isCompact) 2.5.dp else 3.dp).toPx() }
    val label = rank.toString()

    val baseStyle = remember(fontSizeSp, letterSpacingSp) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontSize = fontSizeSp,
            lineHeight = fontSizeSp,
            fontWeight = FontWeight.Black,
            letterSpacing = letterSpacingSp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
    }
    val strokeStyle = remember(baseStyle, strokeWidthPx) {
        baseStyle.copy(
            drawStyle = Stroke(
                miter = 6f,
                width = strokeWidthPx,
                join = StrokeJoin.Round
            )
        )
    }

    Box(
        contentAlignment = Alignment.BottomEnd,
        modifier = modifier
    ) {
        Text(
            text = label,
            color = Color(0xFF141414),
            style = baseStyle,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            color = Color(0xFFD6D6D6),
            style = strokeStyle,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.graphicsLayer {
                alpha = outlineAlphaProvider().coerceIn(0f, 1f)
            }
        )
    }
}

@Composable
private fun ShowcaseVideoOverlay(
    cardKey: String,
    trailerSource: TrailerSource,
    playerHolder: TrailerPreviewPlayerHolder,
    onVideoShowingChanged: (Boolean) -> Unit
) {
    val activeVideoKey by playerHolder.activeCardKey.collectAsState()
    val isVideoReady by playerHolder.isVideoReady.collectAsState()
    val hasPlayerError by playerHolder.hasError.collectAsState()
    val showVideoLayer = activeVideoKey == cardKey && isVideoReady && !hasPlayerError

    val videoAlpha by animateFloatAsState(
        targetValue = if (showVideoLayer) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "showcaseVideoAlpha"
    )

    LaunchedEffect(showVideoLayer) {
        onVideoShowingChanged(showVideoLayer)
    }

    LaunchedEffect(cardKey, trailerSource) {
        playerHolder.play(cardKey = cardKey, source = trailerSource, muted = true)
    }

    DisposableEffect(cardKey, playerHolder) {
        onDispose {
            onVideoShowingChanged(false)
            playerHolder.stopAndDetach(cardKey)
        }
    }

    if (!hasPlayerError) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (trailerSource) {
                is TrailerSource.DirectStream -> {
                    AndroidView(
                        factory = { ctx -> playerHolder.getOrCreateExoPlayerView(ctx) },
                        onRelease = { view -> (view.parent as? ViewGroup)?.removeView(view) },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = videoAlpha }
                    )
                }
                is TrailerSource.YouTube -> {
                    AndroidView(
                        factory = { ctx -> playerHolder.getOrCreateYouTubePlayerView(ctx) },
                        onRelease = { view -> (view.parent as? ViewGroup)?.removeView(view) },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = videoAlpha }
                    )
                }
            }
            if (showVideoLayer) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 8.dp, top = 8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Preview muted",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Centered metadata and synopsis displayed smoothly below the center poster.
 */
@Composable
fun ShowcaseMetadataPanel(
    item: MediaItem,
    metadata: TrailerMetadata?,
    progressItem: PlaybackProgressItem?,
    isContinueWatching: Boolean,
    horizontalPadding: Dp,
    maxWidth: Dp
) {
    val primaryGenre = metadata?.genres?.firstOrNull()?.takeIf { it.isNotBlank() }
    val runtimeOrSeasons = metadata?.runtimeOrSeasons?.takeIf { it.isNotBlank() }
    val certification = metadata?.certification?.takeIf { it.isNotBlank() }
    val rating = item.voteAverage?.takeIf { it > 0.0 }

    val synopsis = metadata?.overview?.takeIf { it.isNotBlank() }
        ?: item.overview?.takeIf { it.isNotBlank() }
        ?: if (isContinueWatching && progressItem?.episodeTitle?.isNotBlank() == true) {
            progressItem.episodeTitle
        } else {
            ""
        }

    val hasContinueProgress = isContinueWatching && progressItem != null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        // Title (Centered, prominent)
        Text(
            text = item.displayTitle,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        // Metadata line
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (hasContinueProgress) {
                val resumeLabel = if (progressItem!!.season != null && progressItem.episode != null) {
                    "S${progressItem.season} E${progressItem.episode}"
                } else {
                    "Resume"
                }
                Text(
                    text = resumeLabel,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                ShowcaseMetaDot()
                Text(
                    text = progressItem.formattedRemaining,
                    color = CineTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            } else {
                if (item.year.isNotEmpty()) {
                    Text(
                        text = item.year,
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                if (primaryGenre != null) {
                    if (item.year.isNotEmpty()) ShowcaseMetaDot()
                    Text(
                        text = primaryGenre,
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (runtimeOrSeasons != null) {
                    if (item.year.isNotEmpty() || primaryGenre != null) ShowcaseMetaDot()
                    Text(
                        text = runtimeOrSeasons,
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                if (certification != null) {
                    ShowcaseMetaTag(text = certification, highlighted = true)
                }
                if (rating != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFF5C518),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = item.formattedRating,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Synopsis (2 lines max, centered)
        if (synopsis.isNotEmpty()) {
            Text(
                text = synopsis,
                color = CineTextSecondary,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 18.dp, max = 38.dp)
            )
        }
    }
}

@Composable
private fun ShowcaseMetaDot() {
    Text(
        text = "•",
        color = Color.White.copy(alpha = 0.42f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
    )
}

@Composable
private fun ShowcaseMetaTag(
    text: String,
    highlighted: Boolean = false
) {
    Text(
        text = text,
        color = if (highlighted) Color.White else CineTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .border(
                width = 1.dp,
                color = if (highlighted) Color.White.copy(alpha = 0.40f) else Color.White.copy(alpha = 0.20f),
                shape = RoundedCornerShape(3.dp)
            )
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}
