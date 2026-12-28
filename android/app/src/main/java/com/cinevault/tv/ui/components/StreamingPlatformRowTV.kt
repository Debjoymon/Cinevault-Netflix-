package com.cinevault.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import com.cinevault.tv.viewmodel.HomeRow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

val PLATFORM_ROW_TITLE_HEIGHT = SHOWCASE_ROW_TITLE_HEIGHT
val PLATFORM_ICON_SPACING = 14.dp

private val UnfocusedTileBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF212121), Color(0xFF151515))
)

private val FocusedTileSheenBrush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.White.copy(alpha = 0.18f),
        0.42f to Color.White.copy(alpha = 0.04f),
        1.0f to Color.Transparent
    )
)

private val MonoLogoPrimary = Color(0xFFD6D6D6)
private val MonoLogoSecondary = Color(0xFFA0A0A0)

/**
 * Wide 16:9 streaming platform row for Home, matching Continue Watching's tile rhythm
 * and corner radius. Unfocused tiles stay calm dark grey with monochrome centered logos;
 * focusing a tile smoothly animates into its brand colour background, original logo,
 * subtle lift, and crisp white focus border.
 */
@Composable
fun StreamingPlatformRowTV(
    row: HomeRow,
    providerLogos: Map<Int, String> = emptyMap(),
    mediaType: String = "all",
    isRowActive: Boolean,
    rowExpandProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean,
    isContentFocused: Boolean,
    isRouteActive: Boolean = true,
    selectedColIndex: Int,
    snapToken: Int,
    horizontalPadding: Dp,
    tileWidth: Dp = 224.dp,
    tileHeight: Dp = 126.dp,
    onTapPlatform: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val platforms = row.platforms
    if (platforms.isEmpty()) return

    val density = LocalDensity.current
    val safeTileHeight = tileHeight.coerceIn(104.dp, 160.dp)
    val safeTileWidth = tileWidth.coerceAtLeast(safeTileHeight * (16f / 9f) * 0.9f)
    val hPadPx = with(density) { horizontalPadding.toPx() }
    val cardWPx = with(density) { safeTileWidth.toPx() }
    val cardHPx = with(density) { safeTileHeight.toPx() }
    val spacingPx = with(density) { PLATFORM_ICON_SPACING.toPx() }
    val cardWInt = cardWPx.roundToInt().coerceAtLeast(1)
    val cardHInt = cardHPx.roundToInt().coerceAtLeast(1)
    val cornerRadiusPx = with(density) { CARD_CORNER.toPx() }
    val focusStrokePx = with(density) { 3.dp.toPx() }
    val restingStrokePx = with(density) { 1.dp.toPx() }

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

    // Silently pre-warm the focused streaming platform hub after a short dwell so OK opens instantly.
    LaunchedEffect(activePlatform.id, mediaType, isRowActive, isContentFocused, isRouteActive) {
        if (!isRowActive || !isContentFocused || !isRouteActive) return@LaunchedEffect
        val tmdb = CineVaultApplication.instance.tmdbService
        if (!tmdb.hasKey || tmdb.cachedStreamingPlatformHub(activePlatform.id, mediaType) != null) return@LaunchedEffect
        delay(350L)
        runCatching { tmdb.fetchStreamingPlatformHub(activePlatform, mediaType) }
    }

    // Keep all platform tiles composed because scrollOffset is clamped to viewport width;
    // culling by focus index would hide left-side tiles still visible near the end of the row.
    val visibleCols = remember(platforms.size) {
        platforms.indices.toList()
    }
    val viewportWidthRef = remember { FloatArray(1) }
    val fixedCardConstraints = remember(cardWInt, cardHInt) {
        Constraints.fixed(cardWInt, cardHInt)
    }
    val latestOnTap by rememberUpdatedState(onTapPlatform)

    fun hitTestPlatform(tapX: Float): Int? {
        val viewportWidth = viewportWidthRef[0]
        if (viewportWidth <= 0f) return null
        val slot = cardWPx + spacingPx
        val maxShift = ((platforms.size * slot - spacingPx) - (viewportWidth - hPadPx * 2f)).coerceAtLeast(0f)
        val scrollOffset = (hPosAnim.value * slot - slot * 0.35f).coerceIn(0f, maxShift)
        for (idx in platforms.indices) {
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
                .height(PLATFORM_ROW_TITLE_HEIGHT)
                .padding(horizontal = horizontalPadding)
        ) {
            Text(
                text = "Streaming Platforms",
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
                    val platform = platforms[colIndex]
                    val isSelectedTile = colIndex == safeSelectedCol
                    val isTileFocused = isRowActive && isContentFocused && isSelectedTile
                    val logoUrl = providerLogos[platform.primaryProviderId]
                    key("platform_tile_${platform.id}") {
                        StreamingPlatformTile(
                            platform = platform,
                            logoUrl = logoUrl,
                            tileWidth = safeTileWidth,
                            tileHeight = safeTileHeight,
                            cornerRadiusPx = cornerRadiusPx,
                            focusStrokePx = focusStrokePx,
                            restingStrokePx = restingStrokePx,
                            isTileFocused = isTileFocused,
                            isRowSelectedIdle = isRowActive && !isContentFocused && isSelectedTile,
                            rowExpandProvider = rowExpandProvider,
                            isContentFocusedProvider = isContentFocusedProvider
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(safeTileHeight)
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
            val maxShift = ((platforms.size * slot - spacingPx) - (constraints.maxWidth - hPadPx * 2f)).coerceAtLeast(0f)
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
private fun StreamingPlatformTile(
    platform: StreamingPlatform,
    logoUrl: String?,
    tileWidth: Dp,
    tileHeight: Dp,
    cornerRadiusPx: Float,
    focusStrokePx: Float,
    restingStrokePx: Float,
    isTileFocused: Boolean,
    isRowSelectedIdle: Boolean,
    rowExpandProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean
) {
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

    val focusProgress by animateFloatAsState(
        targetValue = if (isTileFocused) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "platformTileFocus"
    )
    val brandBrush = remember(platform.id, platform.accentHex, platform.secondaryHex) {
        platformBrandBrush(platform)
    }
    val logoScale = remember(tileHeight) {
        (tileHeight.value / 132f).coerceIn(0.84f, 1.15f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(tileWidth, tileHeight)
            .graphicsLayer {
                val p = focusProgress.coerceIn(0f, 1f)
                val scale = 1f + 0.055f * p
                transformOrigin = TransformOrigin(0.5f, 0.5f)
                scaleX = scale
                scaleY = scale
            }
            .drawWithContent {
                drawContent()
                val re = rowExpandProvider().coerceIn(0f, 1f)
                val dimAlpha = (1f - re) * 0.24f
                if (dimAlpha > 0.01f) {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = dimAlpha),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = cornerRadius
                    )
                }
                val p = focusProgress.coerceIn(0f, 1f)
                val restingHalf = restingStrokePx * 0.5f
                if (p < 0.99f) {
                    val restingAlpha = if (isRowSelectedIdle && !isContentFocusedProvider()) 0.26f else 0.09f
                    drawRoundRect(
                        color = Color.White.copy(alpha = restingAlpha * (1f - p)),
                        topLeft = Offset(restingHalf, restingHalf),
                        size = Size(
                            (size.width - restingStrokePx).coerceAtLeast(0f),
                            (size.height - restingStrokePx).coerceAtLeast(0f)
                        ),
                        cornerRadius = restingInnerCorner,
                        style = restingStroke
                    )
                }
                if (p > 0.01f) {
                    val focusHalf = focusStrokePx * 0.5f
                    drawRoundRect(
                        color = Color.White.copy(alpha = p),
                        topLeft = Offset(focusHalf, focusHalf),
                        size = Size(
                            (size.width - focusStrokePx).coerceAtLeast(0f),
                            (size.height - focusStrokePx).coerceAtLeast(0f)
                        ),
                        cornerRadius = focusInnerCorner,
                        style = focusStroke
                    )
                }
            }
            .clip(shape)
            .background(UnfocusedTileBrush)
    ) {
        // Brand-coloured background smoothly fades in over the neutral dark grey tile on focus.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = focusProgress.coerceIn(0f, 1f) }
                .background(brandBrush)
        )

        // Subtle glossy top sheen appears with the focused brand state.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = focusProgress.coerceIn(0f, 1f) }
                .background(FocusedTileSheenBrush)
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            PlatformCenteredLogo(
                platform = platform,
                logoUrl = logoUrl,
                focusProgress = focusProgress.coerceIn(0f, 1f),
                logoScale = logoScale
            )
        }
    }
}

private fun platformBrandBrush(platform: StreamingPlatform): Brush = when (platform.id) {
    "netflix" -> Brush.linearGradient(listOf(Color(0xFFE50914), Color(0xFF96060D)))
    "prime_video" -> Brush.linearGradient(listOf(Color(0xFF00A8E1), Color(0xFF005B8F)))
    "disney_plus" -> Brush.linearGradient(listOf(Color(0xFF1446D9), Color(0xFF061652)))
    "apple_tv" -> Brush.linearGradient(listOf(Color(0xFF32343A), Color(0xFF141518)))
    "max" -> Brush.linearGradient(listOf(Color(0xFF002BE7), Color(0xFF0A1459)))
    "hulu" -> Brush.linearGradient(listOf(Color(0xFF1CE783), Color(0xFF0DB563)))
    "paramount_plus" -> Brush.linearGradient(listOf(Color(0xFF0064FF), Color(0xFF002478)))
    "crunchyroll" -> Brush.linearGradient(listOf(Color(0xFFF47521), Color(0xFFC24A00)))
    "peacock" -> Brush.linearGradient(listOf(Color(0xFF202536), Color(0xFF0D1019)))
    "mubi" -> Brush.linearGradient(listOf(Color(0xFF22277A), Color(0xFF0D0F3B)))
    "jiohotstar" -> Brush.linearGradient(listOf(Color(0xFFE11D74), Color(0xFF1D4ED8)))
    "sonyliv" -> Brush.linearGradient(listOf(Color(0xFFD97706), Color(0xFF78350F)))
    "zee5" -> Brush.linearGradient(listOf(Color(0xFF9333EA), Color(0xFF4C1D95)))
    "hoichoi" -> Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)))
    "viki" -> Brush.linearGradient(listOf(Color(0xFF00A8E8), Color(0xFF0369A1)))
    "starz" -> Brush.linearGradient(listOf(Color(0xFF0E7490), Color(0xFF083344)))
    "amc_plus" -> Brush.linearGradient(listOf(Color(0xFF0284C7), Color(0xFF0C4A6E)))
    "mgm_plus" -> Brush.linearGradient(listOf(Color(0xFFB47B09), Color(0xFF6B4504)))
    "discovery_plus" -> Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1E3A8A)))
    "shudder" -> Brush.linearGradient(listOf(Color(0xFFB91C1C), Color(0xFF5C0B0B)))
    "criterion" -> Brush.linearGradient(listOf(Color(0xFF37393F), Color(0xFF17181C)))
    "britbox" -> Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF115E59)))
    "bbc_iplayer" -> Brush.linearGradient(listOf(Color(0xFFF54997), Color(0xFF9D174D)))
    "tubi" -> Brush.linearGradient(listOf(Color(0xFF7E22CE), Color(0xFF4C1D95)))
    "pluto_tv" -> Brush.linearGradient(listOf(Color(0xFFFACC15), Color(0xFFD9A700)))
    "roku_channel" -> Brush.linearGradient(listOf(Color(0xFF6D28D9), Color(0xFF4C1D95)))
    "plex" -> Brush.linearGradient(listOf(Color(0xFFE5A00D), Color(0xFFBA7804)))
    else -> Brush.linearGradient(listOf(Color(platform.accentHex), Color(platform.secondaryHex)))
}

@Composable
private fun PlatformCenteredLogo(
    platform: StreamingPlatform,
    logoUrl: String?,
    focusProgress: Float,
    logoScale: Float
) {
    val lightInk = lerp(MonoLogoPrimary, Color.White, focusProgress)
    val darkInk = lerp(MonoLogoPrimary, Color(0xFF080A0C), focusProgress)
    val logoAlpha = 0.84f + 0.16f * focusProgress

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer { alpha = logoAlpha }
    ) {
        when (platform.id) {
            "netflix" -> {
                Text(
                    text = "NETFLIX",
                    color = lightInk,
                    fontSize = (28f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (2.4f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            "prime_video" -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "prime video",
                        color = lightInk,
                        fontSize = (21f * logoScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Canvas(modifier = Modifier.size(width = (74f * logoScale).dp, height = (13f * logoScale).dp)) {
                        val strokeW = 3.2f * logoScale
                        val smile = Path().apply {
                            moveTo(size.width * 0.08f, size.height * 0.18f)
                            quadraticTo(
                                size.width * 0.50f,
                                size.height * 1.12f,
                                size.width * 0.90f,
                                size.height * 0.24f
                            )
                        }
                        drawPath(
                            path = smile,
                            color = lightInk,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        val tip = Path().apply {
                            moveTo(size.width * 0.82f, size.height * 0.14f)
                            lineTo(size.width * 0.93f, size.height * 0.22f)
                            lineTo(size.width * 0.85f, size.height * 0.58f)
                        }
                        drawPath(
                            path = tip,
                            color = lightInk,
                            style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            "disney_plus" -> {
                val arcColor = lerp(MonoLogoSecondary, Color(0xFF7BE8FF), focusProgress)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(modifier = Modifier.size(width = (86f * logoScale).dp, height = (18f * logoScale).dp)) {
                        val arc = Path().apply {
                            moveTo(size.width * 0.06f, size.height * 0.95f)
                            quadraticTo(
                                size.width * 0.48f,
                                -size.height * 0.35f,
                                size.width * 0.92f,
                                size.height * 0.65f
                            )
                        }
                        drawPath(
                            path = arc,
                            color = arcColor,
                            style = Stroke(width = 3.2f * logoScale, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = "Disney+",
                        color = lightInk,
                        fontSize = (26f * logoScale).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            "apple_tv" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((4f * logoScale).dp)
                ) {
                    Text(
                        text = "Apple",
                        color = lerp(MonoLogoSecondary, Color.White.copy(alpha = 0.82f), focusProgress),
                        fontSize = (20f * logoScale).sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.3f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "tv+",
                        color = lightInk,
                        fontSize = (28f * logoScale).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            "max" -> {
                Text(
                    text = "max",
                    color = lightInk,
                    fontSize = (34f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (1.4f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "hulu" -> {
                Text(
                    text = "hulu",
                    color = darkInk,
                    fontSize = (32f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "paramount_plus" -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Canvas(modifier = Modifier.size(width = (42f * logoScale).dp, height = (16f * logoScale).dp)) {
                        val peak = Path().apply {
                            moveTo(size.width * 0.08f, size.height)
                            lineTo(size.width * 0.50f, size.height * 0.08f)
                            lineTo(size.width * 0.92f, size.height)
                            close()
                        }
                        drawPath(peak, color = lightInk.copy(alpha = 0.92f))
                    }
                    Text(
                        text = "Paramount+",
                        color = lightInk,
                        fontSize = (19f * logoScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            "crunchyroll" -> {
                val cutoutColor = lerp(Color(0xFF1A1A1A), Color(0xFFE05E0B), focusProgress)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((8f * logoScale).dp)
                ) {
                    Canvas(modifier = Modifier.size((28f * logoScale).dp)) {
                        drawCircle(color = lightInk, radius = size.minDimension * 0.48f)
                        drawCircle(
                            color = cutoutColor,
                            radius = size.minDimension * 0.30f,
                            center = Offset(size.width * 0.57f, size.height * 0.54f)
                        )
                        drawCircle(
                            color = lightInk,
                            radius = size.minDimension * 0.11f,
                            center = Offset(size.width * 0.63f, size.height * 0.42f)
                        )
                    }
                    Text(
                        text = "Crunchyroll",
                        color = lightInk,
                        fontSize = (18f * logoScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            "peacock" -> {
                val brandDots = remember {
                    listOf(
                        Color(0xFFF5C518),
                        Color(0xFFFF7A00),
                        Color(0xFFE63946),
                        Color(0xFF9B5DE5),
                        Color(0xFF0096FF),
                        Color(0xFF1CE783)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((7f * logoScale).dp)
                ) {
                    Text(
                        text = "peacock",
                        color = lightInk,
                        fontSize = (23f * logoScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Canvas(modifier = Modifier.size(width = (14f * logoScale).dp, height = (34f * logoScale).dp)) {
                        brandDots.forEachIndexed { idx, brandColor ->
                            val dotColor = lerp(MonoLogoSecondary, brandColor, focusProgress)
                            val cx = size.width * if (idx % 2 == 0) 0.32f else 0.72f
                            val cy = size.height * (0.11f + idx * 0.155f)
                            drawCircle(
                                color = dotColor,
                                radius = size.width * 0.25f,
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }

            "mubi" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((10f * logoScale).dp)
                ) {
                    Canvas(modifier = Modifier.size(width = (32f * logoScale).dp, height = (22f * logoScale).dp)) {
                        val r = size.height * 0.155f
                        val pts = listOf(
                            0.18f to 0.20f, 0.50f to 0.20f,
                            0.18f to 0.50f, 0.50f to 0.50f, 0.82f to 0.50f,
                            0.18f to 0.80f, 0.50f to 0.80f
                        )
                        pts.forEach { (fx, fy) ->
                            drawCircle(
                                color = lightInk,
                                radius = r,
                                center = Offset(size.width * fx, size.height * fy)
                            )
                        }
                    }
                    Text(
                        text = "MUBI",
                        color = lightInk,
                        fontSize = (22f * logoScale).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (2.4f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            "jiohotstar" -> {
                val starColor = lerp(MonoLogoSecondary, Color(0xFFFFD166), focusProgress)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((7f * logoScale).dp)
                ) {
                    Canvas(modifier = Modifier.size((20f * logoScale).dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = size.minDimension * 0.48f
                        val inner = r * 0.30f
                        val star = Path().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + inner, cy - inner)
                            lineTo(cx + r, cy)
                            lineTo(cx + inner, cy + inner)
                            lineTo(cx, cy + r)
                            lineTo(cx - inner, cy + inner)
                            lineTo(cx - r, cy)
                            lineTo(cx - inner, cy - inner)
                            close()
                        }
                        drawPath(star, color = starColor)
                    }
                    Text(
                        text = "JioHotstar",
                        color = lightInk,
                        fontSize = (20f * logoScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            "sonyliv" -> {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append("Sony") }
                        withStyle(SpanStyle(fontWeight = FontWeight.Black)) { append("LIV") }
                    },
                    color = lightInk,
                    fontSize = (24f * logoScale).sp,
                    letterSpacing = (0.4f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "zee5" -> {
                Text(
                    text = "ZEE5",
                    color = lightInk,
                    fontSize = (27f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (2.0f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "hoichoi" -> {
                Text(
                    text = "hoichoi",
                    color = lightInk,
                    fontSize = (26f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "viki" -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Rakuten",
                        color = lerp(MonoLogoSecondary, Color.White.copy(alpha = 0.78f), focusProgress),
                        fontSize = (11f * logoScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (0.8f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "VIKI",
                        color = lightInk,
                        fontSize = (25f * logoScale).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (2.2f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            "starz" -> {
                Text(
                    text = "STARZ",
                    color = lightInk,
                    fontSize = (27f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (3.0f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "amc_plus" -> {
                Text(
                    text = "AMC+",
                    color = lightInk,
                    fontSize = (27f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (1.2f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "mgm_plus" -> {
                Text(
                    text = "MGM+",
                    color = lightInk,
                    fontSize = (27f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (1.4f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "discovery_plus" -> {
                Text(
                    text = "discovery+",
                    color = lightInk,
                    fontSize = (21f * logoScale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            "shudder" -> {
                Text(
                    text = "SHUDDER",
                    color = lightInk,
                    fontSize = (22f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (2.6f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "criterion" -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "CRITERION",
                        color = lightInk,
                        fontSize = (19f * logoScale).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (2.8f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "CHANNEL",
                        color = lerp(MonoLogoSecondary, Color.White.copy(alpha = 0.72f), focusProgress),
                        fontSize = (10f * logoScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (3.4f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            "britbox" -> {
                Text(
                    text = "BritBox",
                    color = lightInk,
                    fontSize = (25f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.3f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "bbc_iplayer" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((6f * logoScale).dp)
                ) {
                    Text(
                        text = "BBC",
                        color = lightInk,
                        fontSize = (17f * logoScale).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (1.4f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "iPlayer",
                        color = lightInk,
                        fontSize = (20f * logoScale).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            "tubi" -> {
                Text(
                    text = "tubi",
                    color = lightInk,
                    fontSize = (32f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.8f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "pluto_tv" -> {
                Text(
                    text = "pluto tv",
                    color = darkInk,
                    fontSize = (24f * logoScale).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.4f * logoScale).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            "roku_channel" -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Roku",
                        color = lightInk,
                        fontSize = (26f * logoScale).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (0.4f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "CHANNEL",
                        color = lerp(MonoLogoSecondary, Color.White.copy(alpha = 0.78f), focusProgress),
                        fontSize = (9.5f * logoScale).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (2.6f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            "plex" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((3f * logoScale).dp)
                ) {
                    Text(
                        text = "plex",
                        color = darkInk,
                        fontSize = (30f * logoScale).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.6f * logoScale).sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Canvas(modifier = Modifier.size(width = (12f * logoScale).dp, height = (18f * logoScale).dp)) {
                        val chevron = Path().apply {
                            moveTo(size.width * 0.15f, size.height * 0.12f)
                            lineTo(size.width * 0.88f, size.height * 0.50f)
                            lineTo(size.width * 0.15f, size.height * 0.88f)
                        }
                        drawPath(
                            path = chevron,
                            color = darkInk,
                            style = Stroke(
                                width = 3.4f * logoScale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }

            else -> {
                // Fallback for any future platform: prefer centered undistorted image at reduced
                // opacity when unfocused, otherwise a crisp monochrome-to-brand wordmark.
                val context = LocalContext.current
                val imageRequest = remember(logoUrl) {
                    logoUrl?.let { url ->
                        ImageRequest.Builder(context)
                            .data(url)
                            .crossfade(false)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .size(220, 220)
                            .scale(Scale.FIT)
                            .build()
                    }
                }
                val painter = imageRequest?.let { rememberAsyncImagePainter(model = it) }
                if (painter != null && painter.state is AsyncImagePainter.State.Success) {
                    Image(
                        painter = painter,
                        contentDescription = platform.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size((64f * logoScale).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .graphicsLayer { alpha = 0.52f + 0.48f * focusProgress }
                    )
                } else {
                    val useDarkInk = Color(platform.accentHex).luminance() > 0.55f
                    Text(
                        text = platform.name,
                        color = if (useDarkInk) darkInk else lightInk,
                        fontSize = (20f * logoScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
