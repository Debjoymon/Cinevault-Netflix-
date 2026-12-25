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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.viewmodel.HomeRow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * High-speed GPU horizontal showcase row for the Streaming Platforms catalogue on Home.
 * Shares the exact row height, spring physics, and metadata collapse geometry as [ShowcaseRowTV].
 */
@Composable
fun StreamingPlatformRowTV(
    row: HomeRow,
    providerLogos: Map<Int, String>,
    mediaType: String = "all",
    isRowActive: Boolean,
    rowExpandProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean,
    isContentFocused: Boolean,
    isRouteActive: Boolean = true,
    selectedColIndex: Int,
    snapToken: Int,
    horizontalPadding: Dp,
    cardHeight: Dp,
    onTapPlatform: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val platforms = row.platforms
    if (platforms.isEmpty()) return

    val density = LocalDensity.current
    val cardWidth = (cardHeight * 1.44f).coerceIn(196.dp, 300.dp)
    val hPadPx = with(density) { horizontalPadding.toPx() }
    val cardWPx = with(density) { cardWidth.toPx() }
    val cardHPx = with(density) { cardHeight.toPx() }
    val spacingPx = with(density) { (SHOWCASE_CARD_SPACING + 2.dp).toPx() }
    val cardWInt = cardWPx.roundToInt().coerceAtLeast(1)
    val cardHInt = cardHPx.roundToInt().coerceAtLeast(1)
    val cornerRadiusPx = with(density) { 10.dp.toPx() }
    val focusStrokePx = with(density) { 3.dp.toPx() }

    val safeSelectedCol = selectedColIndex.coerceIn(0, platforms.lastIndex)
    val activePlatform = platforms[safeSelectedCol]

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

    // Silently pre-warm the focused streaming platform hub after a short dwell so clicking OK opens instantaneously.
    LaunchedEffect(activePlatform.id, mediaType, isRowActive, isContentFocused, isRouteActive) {
        if (!isRowActive || !isContentFocused || !isRouteActive) return@LaunchedEffect
        val tmdb = CineVaultApplication.instance.tmdbService
        if (!tmdb.hasKey || tmdb.cachedStreamingPlatformHub(activePlatform.id, mediaType) != null) return@LaunchedEffect
        delay(350L)
        runCatching { tmdb.fetchStreamingPlatformHub(activePlatform, mediaType) }
    }

    val visibleRange by remember(platforms.size, isRowActive) {
        derivedStateOf {
            val pos = hPosAnim.value
            val lead = if (isRowActive) 1 else 0
            val trail = 5
            val start = (floor(pos).toInt() - lead).coerceIn(0, platforms.lastIndex)
            val end = (ceil(pos).toInt() + trail).coerceIn(start, platforms.lastIndex)
            start..end
        }
    }
    val visibleCols = remember(visibleRange.first, visibleRange.last) {
        (visibleRange.first..visibleRange.last).toList()
    }
    val fixedCardConstraints = remember(cardWInt, cardHInt) {
        Constraints.fixed(cardWInt, cardHInt)
    }
    val showMetadataPanel by remember(isRowActive, rowExpandProvider) {
        derivedStateOf { isRowActive || rowExpandProvider() > 0.01f }
    }
    val focusBoostState = animateFloatAsState(
        targetValue = if (isContentFocused) 1f else 0f,
        animationSpec = SHOWCASE_SPRING,
        label = "platformFocusBoost"
    )
    val focusBoostProvider = remember(focusBoostState) { { focusBoostState.value } }
    val latestOnTap by rememberUpdatedState(onTapPlatform)

    fun hitTestPlatform(tapX: Float): Int? {
        val localX = tapX - hPadPx
        val pos = hPosAnim.value
        val slot = cardWPx + spacingPx
        for (idx in visibleRange) {
            val x = (idx - pos) * slot
            if (localX >= x && localX <= x + cardWPx) return idx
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = 0.72f + 0.28f * rowExpandProvider().coerceIn(0f, 1f)
                }
            ) {
                Icon(
                    imageVector = Icons.Default.LiveTv,
                    contentDescription = null,
                    tint = CineAccentRed,
                    modifier = Modifier.size(18.dp)
                )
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

        Layout(
            content = {
                for (colIndex in visibleCols) {
                    val platform = platforms[colIndex]
                    val logoUrl = providerLogos[platform.primaryProviderId]
                    key("platform_card_${platform.id}") {
                        val cardFocusProvider = remember(colIndex, hPosAnim, rowExpandProvider) {
                            {
                                val d = colIndex - hPosAnim.value
                                (1f - abs(d)).coerceIn(0f, 1f) * rowExpandProvider().coerceIn(0f, 1f)
                            }
                        }
                        StreamingPlatformTile(
                            platform = platform,
                            logoUrl = logoUrl,
                            cardWidth = cardWidth,
                            cardHeight = cardHeight,
                            cornerRadiusPx = cornerRadiusPx,
                            focusStrokePx = focusStrokePx,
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
                .pointerInput(row.id, platforms.size) {
                    detectTapGestures(
                        onTap = { offset ->
                            val idx = hitTestPlatform(offset.x)
                            if (idx != null) latestOnTap(idx)
                        }
                    )
                }
        ) { measurables, constraints ->
            val placeables = ArrayList<Placeable>(measurables.size)
            for (i in measurables.indices) {
                placeables.add(measurables[i].measure(fixedCardConstraints))
            }
            val slot = cardWPx + spacingPx
            layout(constraints.maxWidth, cardHInt) {
                for (i in placeables.indices) {
                    val colIndex = visibleCols[i]
                    val zIdx = if (isRowActive && colIndex == safeSelectedCol) 10f else 0f
                    placeables[i].placeRelativeWithLayer(x = 0, y = 0, zIndex = zIdx) {
                        translationX = hPadPx + (colIndex - hPosAnim.value) * slot
                    }
                }
            }
        }

        if (showMetadataPanel) {
            val accentColor = Color(activePlatform.accentHex)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SHOWCASE_META_HEIGHT)
                    .graphicsLayer {
                        val re = rowExpandProvider().coerceIn(0f, 1f)
                        alpha = ((re - 0.28f) / 0.64f).coerceIn(0f, 1f)
                        translationY = (1f - re) * -10f
                    }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .padding(horizontal = horizontalPadding, vertical = 8.dp)
                        .fillMaxWidth(0.74f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accentColor)
                        )
                        Text(
                            text = "${activePlatform.name} Hub",
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "•",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp
                        )
                        Text(
                            text = "New • Top 10 • Recommended • Filter by Genre, Movies & TV Shows",
                            color = CineTextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = activePlatform.tagline,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingPlatformTile(
    platform: StreamingPlatform,
    logoUrl: String?,
    cardWidth: Dp,
    cardHeight: Dp,
    cornerRadiusPx: Float,
    focusStrokePx: Float,
    focusFactorProvider: () -> Float,
    rowExpandProvider: () -> Float,
    focusBoostProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean
) {
    val context = LocalContext.current
    val accent = Color(platform.accentHex)
    val secondary = Color(platform.secondaryHex)
    val darkSurface = Color(platform.darkSurfaceHex)
    val shape = RoundedCornerShape(10.dp)
    val cornerRadius = remember(cornerRadiusPx) { CornerRadius(cornerRadiusPx, cornerRadiusPx) }
    val focusStroke = remember(focusStrokePx) { Stroke(width = focusStrokePx) }
    val unfocusedStroke = remember(focusStrokePx) { Stroke(width = focusStrokePx * 0.4f) }

    val cardBrush = remember(platform.id) {
        Brush.linearGradient(
            colors = listOf(
                darkSurface,
                secondary.copy(alpha = 0.34f),
                accent.copy(alpha = 0.20f)
            )
        )
    }
    val accentGlowBrush = remember(platform.id) {
        Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent)
        )
    }

    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(160, 160)
                .scale(Scale.FIT)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .size(cardWidth, cardHeight)
            .graphicsLayer {
                val f = focusFactorProvider().coerceIn(0f, 1f)
                val boost = focusBoostProvider().coerceIn(0f, 1f)
                val scale = 1f + 0.055f * f * boost
                transformOrigin = TransformOrigin(0.5f, 0.5f)
                scaleX = scale
                scaleY = scale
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
                if (f > 0.45f) {
                    val focused = isContentFocusedProvider()
                    val strokeW = if (focused) focusStrokePx else focusStrokePx * 0.4f
                    val half = strokeW * 0.5f
                    val borderColor = if (focused) {
                        Color.White.copy(alpha = f)
                    } else {
                        Color.White.copy(alpha = 0.30f * f)
                    }
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(half, half),
                        size = Size((size.width - strokeW).coerceAtLeast(0f), (size.height - strokeW).coerceAtLeast(0f)),
                        cornerRadius = cornerRadius,
                        style = if (focused) focusStroke else unfocusedStroke
                    )
                }
            }
            .clip(shape)
            .background(cardBrush)
            .border(1.dp, accent.copy(alpha = 0.36f), shape)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        // Subtle top-right accent glow orb
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(96.dp)
                .background(accentGlowBrush)
        )

        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
                    Image(
                        painter = logoPainter,
                        contentDescription = platform.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.22f))
                            .border(1.5.dp, accent.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = platform.shortBadge,
                            color = Color.White,
                            fontSize = if (platform.shortBadge.length <= 2) 17.sp else 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "HUB",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = platform.name,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = "Explore Catalogue →",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}
