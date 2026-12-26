package com.cinevault.tv.ui.components

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import com.cinevault.tv.ui.theme.cineAccent
import com.cinevault.tv.viewmodel.HomeRow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

val PLATFORM_ROW_TITLE_HEIGHT = 30.dp
val PLATFORM_ICON_SPACING = 14.dp

/**
 * Compact icon-only streaming platform launcher dock for Home.
 * Renders crisp, catchy squircle icons with a subtle focus lift, white ring,
 * and inline active platform label next to the row header.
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
    tileHeight: Dp = 76.dp,
    onTapPlatform: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val platforms = row.platforms
    if (platforms.isEmpty()) return

    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val safeTileHeight = tileHeight.coerceIn(60.dp, 88.dp)
    val tileWidth = (safeTileHeight * 1.18f).coerceIn(72.dp, 104.dp)
    val hPadPx = with(density) { horizontalPadding.toPx() }
    val cardWPx = with(density) { tileWidth.toPx() }
    val cardHPx = with(density) { safeTileHeight.toPx() }
    val containerHPx = with(density) { (safeTileHeight + 12.dp).toPx() }.roundToInt().coerceAtLeast(1)
    val spacingPx = with(density) { PLATFORM_ICON_SPACING.toPx() }
    val cardWInt = cardWPx.roundToInt().coerceAtLeast(1)
    val cardHInt = cardHPx.roundToInt().coerceAtLeast(1)
    val cornerRadiusPx = with(density) { 16.dp.toPx() }
    val focusStrokePx = with(density) { 2.5.dp.toPx() }

    val safeSelectedCol = selectedColIndex.coerceIn(0, platforms.lastIndex)
    val activePlatform = platforms[safeSelectedCol]

    val isReduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val hPosAnim = remember(row.id) { Animatable(safeSelectedCol.toFloat()) }
    var lastSnapToken by remember(row.id) { mutableIntStateOf(snapToken) }
    var didInitialHaptic by remember(row.id) { mutableStateOf(false) }
    LaunchedEffect(safeSelectedCol, snapToken, row.id) {
        val target = safeSelectedCol.toFloat()
        if (isReduceMotion || lastSnapToken != snapToken) {
            lastSnapToken = snapToken
            hPosAnim.snapTo(target)
        } else if (abs(hPosAnim.value - target) > 0.0005f) {
            hPosAnim.animateTo(targetValue = target, animationSpec = SHOWCASE_SPRING)
        }
    }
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

    // Silently pre-warm the focused streaming platform hub after a short dwell so OK opens instantly.
    LaunchedEffect(activePlatform.id, mediaType, isRowActive, isContentFocused, isRouteActive) {
        if (!isRowActive || !isContentFocused || !isRouteActive) return@LaunchedEffect
        val tmdb = CineVaultApplication.instance.tmdbService
        if (!tmdb.hasKey || tmdb.cachedStreamingPlatformHub(activePlatform.id, mediaType) != null) return@LaunchedEffect
        delay(350L)
        runCatching { tmdb.fetchStreamingPlatformHub(activePlatform, mediaType) }
    }

    val visibleRange = 0..platforms.lastIndex
    val visibleCols = remember(platforms.size) {
        platforms.indices.toList()
    }
    var lastViewportWidthPx by remember { mutableIntStateOf(0) }
    val fixedCardConstraints = remember(cardWInt, cardHInt) {
        Constraints.fixed(cardWInt, cardHInt)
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
        val slot = cardWPx + spacingPx
        val vw = if (lastViewportWidthPx > 0) lastViewportWidthPx.toFloat() else (hPadPx * 2f + slot * 4f)
        val maxShift = ((platforms.size * slot - spacingPx) - (vw - hPadPx * 2f)).coerceAtLeast(0f)
        val scrollOffset = (hPosAnim.value * slot - slot * 2f).coerceIn(0f, maxShift)
        for (idx in visibleRange) {
            val x = idx * slot - scrollOffset
            if (localX >= x && localX <= x + cardWPx) return idx
        }
        return null
    }

    val showActiveLabel by remember(isRowActive, rowExpandProvider) {
        derivedStateOf { isRowActive && rowExpandProvider() > 0.35f }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(PLATFORM_ROW_TITLE_HEIGHT)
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
                    tint = cineAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = row.title,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showActiveLabel) {
                    Text(
                        text = "·",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activePlatform.name,
                        color = Color(activePlatform.accentHex),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Layout(
            content = {
                for (colIndex in visibleCols) {
                    val platform = platforms[colIndex]
                    val logoUrl = providerLogos[platform.primaryProviderId]
                    key("platform_icon_${platform.id}") {
                        val cardFocusProvider = remember(colIndex, hPosAnim, rowExpandProvider) {
                            {
                                val d = colIndex - hPosAnim.value
                                (1f - abs(d)).coerceIn(0f, 1f) * rowExpandProvider().coerceIn(0f, 1f)
                            }
                        }
                        StreamingPlatformIconTile(
                            platform = platform,
                            logoUrl = logoUrl,
                            tileWidth = tileWidth,
                            tileHeight = safeTileHeight,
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
                .height(safeTileHeight + 12.dp)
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
            val vw = constraints.maxWidth
            lastViewportWidthPx = vw
            val slot = cardWPx + spacingPx
            val maxShift = ((platforms.size * slot - spacingPx) - (vw - hPadPx * 2f)).coerceAtLeast(0f)
            val verticalOffset = ((containerHPx - cardHInt) / 2).coerceAtLeast(0)
            layout(vw, containerHPx) {
                for (i in placeables.indices) {
                    val colIndex = visibleCols[i]
                    val zIdx = if (isRowActive && colIndex == safeSelectedCol) 10f else 0f
                    placeables[i].placeRelativeWithLayer(x = 0, y = verticalOffset, zIndex = zIdx) {
                        val scrollOffset = (hPosAnim.value * slot - slot * 2f).coerceIn(0f, maxShift)
                        translationX = hPadPx + colIndex * slot - scrollOffset
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingPlatformIconTile(
    platform: StreamingPlatform,
    logoUrl: String?,
    tileWidth: Dp,
    tileHeight: Dp,
    cornerRadiusPx: Float,
    focusStrokePx: Float,
    focusFactorProvider: () -> Float,
    rowExpandProvider: () -> Float,
    focusBoostProvider: () -> Float,
    isContentFocusedProvider: () -> Boolean
) {
    val context = LocalContext.current
    val accent = Color(platform.accentHex)
    val shape = remember { RoundedCornerShape(16.dp) }
    val cornerRadius = remember(cornerRadiusPx) { CornerRadius(cornerRadiusPx, cornerRadiusPx) }
    val focusStroke = remember(focusStrokePx) { Stroke(width = focusStrokePx) }
    val unfocusedStroke = remember(focusStrokePx) { Stroke(width = focusStrokePx * 0.45f) }

    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(200, 200)
                .scale(Scale.FILL)
                .build()
        }
    }

    val topSheenBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.22f),
                0.35f to Color.White.copy(alpha = 0.04f),
                1.0f to Color.Transparent
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(tileWidth, tileHeight)
            .graphicsLayer {
                val f = focusFactorProvider().coerceIn(0f, 1f)
                val boost = focusBoostProvider().coerceIn(0f, 1f)
                val scale = 1f + 0.12f * f * boost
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
                val f = focusFactorProvider().coerceIn(0f, 1f)
                if (f > 0.45f) {
                    val focused = isContentFocusedProvider()
                    val strokeW = if (focused) focusStrokePx else focusStrokePx * 0.45f
                    val half = strokeW * 0.5f
                    val borderColor = if (focused) {
                        Color.White.copy(alpha = f)
                    } else {
                        Color.White.copy(alpha = 0.35f * f)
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
            .border(1.dp, accent.copy(alpha = 0.38f), shape)
    ) {
        val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
        if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
            Image(
                painter = logoPainter,
                contentDescription = platform.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CatchyPlatformFallbackIcon(platform = platform)
        }

        // Subtle glossy top rim so every tile pops like a crisp TV launcher icon.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(topSheenBrush)
        )
    }
}

@Composable
private fun CatchyPlatformFallbackIcon(platform: StreamingPlatform) {
    val accent = Color(platform.accentHex)
    val bgBrush = remember(platform.id) {
        when (platform.id) {
            "netflix" -> Brush.linearGradient(listOf(Color(0xFF181818), Color(0xFF0A0A0A)))
            "prime_video" -> Brush.linearGradient(listOf(Color(0xFF00A8E1), Color(0xFF006196)))
            "disney_plus" -> Brush.linearGradient(listOf(Color(0xFF061B59), Color(0xFF113CCF)))
            "apple_tv" -> Brush.linearGradient(listOf(Color(0xFF2B2D31), Color(0xFF0E0F12)))
            "max" -> Brush.linearGradient(listOf(Color(0xFF0231E8), Color(0xFF0B144A)))
            "hulu" -> Brush.linearGradient(listOf(Color(0xFF0E1713), Color(0xFF07110C)))
            "paramount_plus" -> Brush.linearGradient(listOf(Color(0xFF0064FF), Color(0xFF00216E)))
            "crunchyroll" -> Brush.linearGradient(listOf(Color(0xFFFF7A18), Color(0xFFD95300)))
            "peacock" -> Brush.linearGradient(listOf(Color(0xFF171717), Color(0xFF090909)))
            "mubi" -> Brush.linearGradient(listOf(Color(0xFF1C1C3C), Color(0xFF0D0D1F)))
            else -> Brush.linearGradient(listOf(Color(platform.secondaryHex), Color(platform.darkSurfaceHex)))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
    ) {
        when (platform.id) {
            "netflix" -> {
                Text(
                    text = "N",
                    color = Color(0xFFE50914),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                    maxLines = 1
                )
            }
            "prime_video" -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "prime",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp,
                        maxLines = 1
                    )
                    Canvas(modifier = Modifier.size(width = 46.dp, height = 10.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.08f, size.height * 0.25f)
                            quadraticTo(size.width * 0.50f, size.height * 1.15f, size.width * 0.92f, size.height * 0.20f)
                        }
                        drawPath(path, color = Color.White, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                    }
                }
            }
            "disney_plus" -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.size(width = 62.dp, height = 38.dp)) {
                        val arc = Path().apply {
                            moveTo(size.width * 0.06f, size.height * 0.62f)
                            quadraticTo(size.width * 0.52f, -size.height * 0.18f, size.width * 0.94f, size.height * 0.30f)
                        }
                        drawPath(arc, color = Color(0xFF4CC9F0), style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                    }
                    Text(
                        text = "D+",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1
                    )
                }
            }
            "apple_tv" -> {
                Text(
                    text = "tv+",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                    maxLines = 1
                )
            }
            "max" -> {
                Text(
                    text = "max",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
            }
            "hulu" -> {
                Text(
                    text = "hulu",
                    color = Color(0xFF1CE783),
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1
                )
            }
            "paramount_plus" -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(modifier = Modifier.size(width = 38.dp, height = 14.dp)) {
                        val peak = Path().apply {
                            moveTo(size.width * 0.08f, size.height)
                            lineTo(size.width * 0.50f, size.height * 0.10f)
                            lineTo(size.width * 0.92f, size.height)
                            close()
                        }
                        drawPath(peak, color = Color.White.copy(alpha = 0.85f))
                    }
                    Text(
                        text = "P+",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
            "crunchyroll" -> {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.size(40.dp)) {
                        drawCircle(color = Color.White, radius = size.minDimension * 0.44f)
                        drawCircle(
                            color = Color(0xFFF47521),
                            radius = size.minDimension * 0.27f,
                            center = Offset(size.width * 0.56f, size.height * 0.54f)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = size.minDimension * 0.10f,
                            center = Offset(size.width * 0.62f, size.height * 0.43f)
                        )
                    }
                }
            }
            "peacock" -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Canvas(modifier = Modifier.size(width = 16.dp, height = 34.dp)) {
                        val colors = listOf(
                            Color(0xFFF5C518),
                            Color(0xFFFF7A00),
                            Color(0xFFE63946),
                            Color(0xFF9B5DE5),
                            Color(0xFF0096FF),
                            Color(0xFF1CE783)
                        )
                        colors.forEachIndexed { i, c ->
                            drawCircle(
                                color = c,
                                radius = size.minDimension * 0.16f,
                                center = Offset(size.width * 0.5f, size.height * (0.10f + i * 0.16f))
                            )
                        }
                    }
                    Text(
                        text = "PCK",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
            "mubi" -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Canvas(modifier = Modifier.size(width = 34.dp, height = 22.dp)) {
                        val r = 4.2f
                        val pts = listOf(
                            0.20f to 0.22f, 0.50f to 0.22f,
                            0.20f to 0.52f, 0.50f to 0.52f, 0.80f to 0.52f,
                            0.20f to 0.82f, 0.50f to 0.82f
                        )
                        pts.forEach { (fx, fy) ->
                            drawCircle(color = Color.White, radius = r, center = Offset(size.width * fx, size.height * fy))
                        }
                    }
                    Text(
                        text = "MUBI",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        maxLines = 1
                    )
                }
            }
            else -> {
                Text(
                    text = platform.shortBadge,
                    color = accent,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }
    }
}
