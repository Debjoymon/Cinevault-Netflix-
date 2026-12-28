package com.cinevault.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.viewmodel.HomeRow
import kotlin.math.abs
import kotlin.math.roundToInt

private const val CONTINUE_BACKDROP_W = 780
private const val CONTINUE_BACKDROP_H = 439
private val CONTINUE_PROGRESS_HEIGHT = 4.dp
private val ContinueCardSpacing = 14.dp
private val ContinueTrackColor = Color.White.copy(alpha = 0.24f)

private val ContinueCardBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.34f to Color.Transparent,
        0.58f to CineObsidian.copy(alpha = 0.34f),
        0.78f to CineObsidian.copy(alpha = 0.74f),
        0.92f to CineObsidian.copy(alpha = 0.90f),
        1.0f to CineObsidian.copy(alpha = 0.96f)
    )
)

/**
 * Landscape (16:9) Continue Watching row for Home.
 * Every card keeps a wide cinematic frame with its title, resume detail, and bottom
 * progress bar visible at rest and when focused, matching Android TV D-pad navigation.
 */
@Composable
fun ContinueWatchingRowTV(
    row: HomeRow,
    progressByKey: Map<String, PlaybackProgressItem>,
    isRowActive: Boolean,
    rowExpandProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean,
    isContentFocused: Boolean,
    selectedColIndex: Int,
    snapToken: Int,
    horizontalPadding: Dp,
    cardWidth: Dp,
    cardHeight: Dp,
    onTapCard: (Int) -> Unit,
    onLongPressCard: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val items = row.items
    if (items.isEmpty()) return

    val density = LocalDensity.current
    val hPadPx = with(density) { horizontalPadding.toPx() }
    val cardWPx = with(density) { cardWidth.toPx() }
    val cardHPx = with(density) { cardHeight.toPx() }
    val spacingPx = with(density) { ContinueCardSpacing.toPx() }
    val cardWInt = cardWPx.roundToInt().coerceAtLeast(1)
    val cardHInt = cardHPx.roundToInt().coerceAtLeast(1)
    val cornerRadiusPx = with(density) { CARD_CORNER.toPx() }
    val focusStrokePx = with(density) { 3.dp.toPx() }
    val restingStrokePx = with(density) { 1.dp.toPx() }

    val safeSelectedCol = selectedColIndex.coerceIn(0, items.lastIndex)

    val hPosAnim = remember(row.id) { Animatable(safeSelectedCol.toFloat()) }
    var lastSnapToken by remember(row.id) { mutableIntStateOf(snapToken) }
    LaunchedEffect(safeSelectedCol, snapToken, row.id) {
        val target = safeSelectedCol.toFloat()
        if (lastSnapToken != snapToken) {
            lastSnapToken = snapToken
            hPosAnim.snapTo(target)
        } else if (abs(hPosAnim.value - target) > 0.0005f) {
            hPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
        }
    }

    // Keep all continue-watching cards composed because scrollOffset clamps to viewport width;
    // culling by focus index would hide left-side cards still visible near the end of the row.
    val visibleCols = remember(items.size) { items.indices.toList() }
    val viewportWidthRef = remember { FloatArray(1) }
    val fixedCardConstraints = remember(cardWInt, cardHInt) {
        Constraints.fixed(cardWInt, cardHInt)
    }
    val focusBoostState = animateFloatAsState(
        targetValue = if (isContentFocused) 1f else 0f,
        animationSpec = SHOWCASE_SPRING,
        label = "continueFocusBoost"
    )
    val focusBoostProvider = remember(focusBoostState) { { focusBoostState.value } }
    val latestOnTap by rememberUpdatedState(onTapCard)
    val latestOnLongPress by rememberUpdatedState(onLongPressCard)

    fun hitTestCard(tapX: Float): Int? {
        val viewportWidth = viewportWidthRef[0]
        if (viewportWidth <= 0f) return null
        val slot = cardWPx + spacingPx
        val maxShift = ((items.size * slot - spacingPx) - (viewportWidth - hPadPx * 2f)).coerceAtLeast(0f)
        val scrollOffset = (hPosAnim.value * slot - slot * 0.35f).coerceIn(0f, maxShift)
        for (idx in items.indices) {
            val x = hPadPx + idx * slot - scrollOffset
            if (tapX >= x && tapX <= x + cardWPx) return idx
        }
        return null
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            contentAlignment = Alignment.TopStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(SHOWCASE_ROW_TITLE_HEIGHT)
                .padding(horizontal = horizontalPadding)
        ) {
            Text(
                text = row.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    alpha = 0.72f + 0.28f * rowExpandProvider().coerceIn(0f, 1f)
                }
            )
        }

        Layout(
            content = {
                for (colIndex in visibleCols) {
                    val item = items[colIndex]
                    val cardKey = showcaseCardKeyFor(row.id, item)
                    val itemKey = "${item.resolvedMediaType.rawValue}:${item.id}"
                    val progressItem = progressByKey[itemKey]
                    key(cardKey) {
                        val cardFocusProvider = remember(colIndex, hPosAnim, rowExpandProvider) {
                            {
                                val d = colIndex - hPosAnim.value
                                (1f - abs(d)).coerceIn(0f, 1f) * rowExpandProvider().coerceIn(0f, 1f)
                            }
                        }
                        ContinueWatchingLandscapeCard(
                            item = item,
                            progressItem = progressItem,
                            cardWidth = cardWidth,
                            cardHeight = cardHeight,
                            cornerRadiusPx = cornerRadiusPx,
                            focusStrokePx = focusStrokePx,
                            restingStrokePx = restingStrokePx,
                            focusFactorProvider = cardFocusProvider,
                            rowExpandProvider = rowExpandProvider,
                            focusBoostProvider = focusBoostProvider,
                            isContentFocusedProvider = isContentFocusedProvider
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
                            val idx = hitTestCard(offset.x)
                            if (idx != null) latestOnTap(idx)
                        },
                        onLongPress = if (onLongPressCard != null) {
                            { offset ->
                                val idx = hitTestCard(offset.x)
                                if (idx != null) latestOnLongPress?.invoke(idx)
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
            val slot = cardWPx + spacingPx
            val maxShift = ((items.size * slot - spacingPx) - (constraints.maxWidth - hPadPx * 2f)).coerceAtLeast(0f)
            viewportWidthRef[0] = constraints.maxWidth.toFloat()
            layout(constraints.maxWidth, cardHInt) {
                for (i in placeables.indices) {
                    val colIndex = visibleCols[i]
                    val zIdx = if (isRowActive && colIndex == safeSelectedCol) 10f else 0f
                    placeables[i].placeRelativeWithLayer(x = 0, y = 0, zIndex = zIdx) {
                        val scrollOffset = (hPosAnim.value * slot - slot * 0.35f).coerceIn(0f, maxShift)
                        translationX = hPadPx + colIndex * slot - scrollOffset
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingLandscapeCard(
    item: MediaItem,
    progressItem: PlaybackProgressItem?,
    cardWidth: Dp,
    cardHeight: Dp,
    cornerRadiusPx: Float,
    focusStrokePx: Float,
    restingStrokePx: Float,
    focusFactorProvider: () -> Float,
    rowExpandProvider: () -> Float,
    focusBoostProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean
) {
    val context = LocalContext.current
    val shape = remember { RoundedCornerShape(CARD_CORNER) }
    val cornerRadius = remember(cornerRadiusPx) { CornerRadius(cornerRadiusPx, cornerRadiusPx) }
    val focusStroke = remember(focusStrokePx) { Stroke(width = focusStrokePx) }
    val restingStroke = remember(restingStrokePx) { Stroke(width = restingStrokePx) }
    val focusInnerCorner = remember(cornerRadiusPx, focusStrokePx) {
        val r = (cornerRadiusPx - focusStrokePx * 0.5f).coerceAtLeast(0f)
        CornerRadius(r, r)
    }
    val restingInnerCorner = remember(cornerRadiusPx, restingStrokePx) {
        val r = (cornerRadiusPx - restingStrokePx * 0.5f).coerceAtLeast(0f)
        CornerRadius(r, r)
    }

    val title = progressItem?.title?.takeIf { it.isNotBlank() } ?: item.displayTitle
    val subtitle = remember(progressItem?.season, progressItem?.episode, progressItem?.formattedRemaining, item.year) {
        if (progressItem != null) {
            val epLabel = if (progressItem.season != null && progressItem.episode != null) {
                "S${progressItem.season} E${progressItem.episode}"
            } else {
                null
            }
            val remaining = progressItem.formattedRemaining.takeIf { it.isNotBlank() }
            listOfNotNull(epLabel, remaining).joinToString("  •  ").ifBlank { item.year }
        } else {
            item.year
        }
    }
    val progressFraction = progressItem?.progressFraction?.toFloat()?.coerceIn(0f, 1f) ?: 0f
    val fillFraction = when {
        progressFraction <= 0.005f -> 0f
        else -> progressFraction.coerceAtLeast(0.03f)
    }

    val imageUrl = progressItem?.cardBackdropURL
        ?: item.cardBackdropURL
        ?: progressItem?.backdropURL
        ?: item.backdropURL
        ?: progressItem?.posterURL
        ?: item.posterURL

    val imageRequest = remember(imageUrl) {
        imageUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(CONTINUE_BACKDROP_W, CONTINUE_BACKDROP_H)
                .scale(Scale.FILL)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .size(cardWidth, cardHeight)
            .graphicsLayer {
                val f = focusFactorProvider().coerceIn(0f, 1f)
                val boost = focusBoostProvider().coerceIn(0f, 1f)
                val s = 1f + 0.055f * f * boost
                transformOrigin = TransformOrigin(0.5f, 0.5f)
                scaleX = s
                scaleY = s
            }
            .drawWithContent {
                drawContent()
                val re = rowExpandProvider().coerceIn(0f, 1f)
                val dimAlpha = (1f - re) * 0.28f
                if (dimAlpha > 0.01f) {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = dimAlpha),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = cornerRadius
                    )
                }
                val f = focusFactorProvider().coerceIn(0f, 1f)
                if (f > 0.42f) {
                    val focused = isContentFocusedProvider()
                    val strokeW = if (focused) focusStrokePx else restingStrokePx
                    val half = strokeW * 0.5f
                    val color = if (focused) {
                        Color.White.copy(alpha = f)
                    } else {
                        Color.White.copy(alpha = 0.28f * f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(half, half),
                        size = Size((size.width - strokeW).coerceAtLeast(0f), (size.height - strokeW).coerceAtLeast(0f)),
                        cornerRadius = if (focused) focusInnerCorner else restingInnerCorner,
                        style = if (focused) focusStroke else restingStroke
                    )
                }
            }
            .clip(shape)
            .background(CineCard)
    ) {
        if (imageRequest != null) {
            val painter = rememberAsyncImagePainter(model = imageRequest)
            if (painter.state is AsyncImagePainter.State.Error) {
                PosterFallbackBox(title = title)
            } else {
                Image(
                    painter = painter,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            PosterFallbackBox(title = title)
        }

        // Smooth bottom scrim ensures the card title and remaining time stay sharp over bright scenes.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ContinueCardBottomScrim)
        )

        // Subtle centered play indicator appears only on the focused card to signal resume action.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 20.dp)
                .graphicsLayer {
                    val f = focusFactorProvider().coerceIn(0f, 1f)
                    val boost = focusBoostProvider().coerceIn(0f, 1f)
                    alpha = f * boost
                    val badgeScale = 0.88f + 0.12f * f * boost
                    scaleX = badgeScale
                    scaleY = badgeScale
                }
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .border(1.5.dp, Color.White.copy(alpha = 0.90f), CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        // Title and resume subtitle anchored cleanly above the bottom progress bar.
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = CONTINUE_PROGRESS_HEIGHT + 8.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom playback progress bar flush inside the rounded card frame.
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(CONTINUE_PROGRESS_HEIGHT)
                .background(ContinueTrackColor)
        ) {
            if (fillFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction)
                        .height(CONTINUE_PROGRESS_HEIGHT)
                        .background(CineAccentRed)
                )
            }
        }
    }
}
