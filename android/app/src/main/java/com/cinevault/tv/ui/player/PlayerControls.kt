package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.formatMediaTime
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineOverlayScrim
import com.cinevault.tv.ui.theme.CineOverlayScrimStrong
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceControl
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun NetflixTransportIconButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    iconSize: Dp,
    tint: Color = Color.White,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    CineInteractiveSurface(
        onClick = onClick,
        shape = CircleShape,
        containerColor = Color.Transparent,
        focusedContainerColor = Color.White.copy(alpha = 0.16f),
        borderWidth = if (isFocused) 2.dp else 0.dp,
        borderColor = if (isFocused) Color.White else Color.Transparent,
        glowColor = Color.Transparent,
        focusedScale = 1.08f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        isCircle = true,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
internal fun NetflixActionButton(
    text: String,
    icon: ImageVector,
    isHighlighted: Boolean = false,
    isCompact: Boolean = false,
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val buttonSize = if (isCompact) 40.dp else 46.dp
    val iconSize = if (isCompact) 20.dp else 23.dp
    CineInteractiveSurface(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (isHighlighted) {
            Color.White.copy(alpha = 0.12f)
        } else {
            Color.White.copy(alpha = 0.06f)
        },
        focusedContainerColor = Color.White.copy(alpha = 0.22f),
        borderWidth = when {
            isFocused -> 1.5.dp
            isHighlighted -> 1.dp
            else -> 0.dp
        },
        borderColor = when {
            isFocused -> Color.White
            isHighlighted -> CineAccentRed.copy(alpha = 0.70f)
            else -> Color.Transparent
        },
        glowColor = Color.Transparent,
        focusedScale = 1.12f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        isCircle = true,
        pulseGlow = false,
        onFocusStateChange = { focused ->
            isFocused = focused
            if (focused) onFocused?.invoke()
        },
        modifier = modifier.size(buttonSize)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = if (isHighlighted && !isFocused) CineAccentRed else Color.White,
                modifier = Modifier.size(iconSize)
            )
            if (isHighlighted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (isCompact) 4.dp else 5.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(CineAccentRed)
                )
            }
        }
    }
}

@Composable
internal fun PlayPauseHeroButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    buttonSize: Dp = 88.dp,
    focusRequester: FocusRequester,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    CineInteractiveSurface(
        onClick = onClick,
        shape = CircleShape,
        containerColor = Color.Transparent,
        focusedContainerColor = Color.White.copy(alpha = 0.16f),
        borderWidth = if (isFocused) 2.5.dp else 0.dp,
        borderColor = if (isFocused) Color.White else Color.Transparent,
        glowColor = Color.Transparent,
        focusedScale = 1.08f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        isCircle = true,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = Modifier
            .size(buttonSize)
            .focusRequester(focusRequester)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (isBuffering) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.5.dp, modifier = Modifier.size(buttonSize * 0.48f))
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(buttonSize * 0.68f)
                )
            }
        }
    }
}

@Composable
internal fun TVSeekBarSection(
    currentTime: Double,
    duration: Double,
    isPlaying: Boolean,
    playbackSpeed: Float,
    isCompact: Boolean,
    onSeekDelta: (Double) -> Unit,
    onSeekToSeconds: (Double) -> Unit,
    onUserInteraction: () -> Unit = {},
    focusRequester: FocusRequester = remember { FocusRequester() },
    onMoveUp: (() -> Boolean)? = null,
    onMoveDown: (() -> Boolean)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var barFocused by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var isHovered by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableIntStateOf(1) }

    val playbackFraction = if (duration > 0.0) (currentTime / duration).toFloat().coerceIn(0f, 1f) else 0f
    val activeFraction = if (isDragging) dragFraction else playbackFraction
    val shownTime = if (isDragging && duration > 0.0) dragFraction * duration else currentTime
    val remainingTime = if (duration > 0.0) (duration - shownTime).coerceAtLeast(0.0) else 0.0
    val endsAtBucket = ((remainingTime / playbackSpeed.coerceAtLeast(0.5f)) / 15.0).toInt()
    val endsAtFormatter = remember(Locale.getDefault()) {
        SimpleDateFormat("h:mm a", Locale.getDefault())
    }
    val endsAtLabel = remember(duration > 0.0, endsAtBucket, isDragging, endsAtFormatter) {
        if (duration <= 0.0) null
        else {
            val remainingMs = ((remainingTime / playbackSpeed.coerceAtLeast(0.5f)) * 1000.0).toLong()
            endsAtFormatter.format(Date(System.currentTimeMillis() + remainingMs))
        }
    }

    val barHeight by animateDpAsState(
        targetValue = if (barFocused || isDragging || isHovered) 5.dp else 3.dp,
        animationSpec = tween(durationMillis = 160),
        label = "seekBarHeight"
    )
    val thumbSize by animateDpAsState(
        targetValue = if (barFocused || isDragging || isHovered) 20.dp else 16.dp,
        animationSpec = tween(durationMillis = 140),
        label = "seekThumbSize"
    )
    val density = LocalDensity.current
    val thumbRadiusPx = with(density) { (thumbSize / 2).toPx() }
    val previewHalfWidthPx = with(density) { 28.dp.toPx() }
    val previewWidthPx = with(density) { 56.dp.toPx() }
    val previewOffsetYPx = with(density) { (-32).dp.roundToPx() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        if (duration > 0.0) {
            Text(
                text = formatMediaTime(shownTime),
                color = Color.White.copy(alpha = 0.85f),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = if (isCompact) 12.sp else 13.sp
            )
        }

        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Enter, PointerEventType.Move -> {
                                    isHovered = true
                                    onUserInteraction()
                                }
                                PointerEventType.Exit -> {
                                    isHovered = false
                                }
                                PointerEventType.Scroll -> {
                                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (delta < -0.1f) {
                                        onSeekDelta(5.0)
                                    } else if (delta > 0.1f) {
                                        onSeekDelta(-5.0)
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(duration) {
                    if (duration <= 0.0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (down.position.x / width).coerceIn(0f, 1f)
                        isDragging = true
                        dragFraction = frac
                        onSeekToSeconds(frac * duration)
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUp()) {
                                change.consume()
                                val upFrac = (change.position.x / width).coerceIn(0f, 1f)
                                dragFraction = upFrac
                                onSeekToSeconds(upFrac * duration)
                                isDragging = false
                                break
                            }
                            if (change.isConsumed) break
                            change.consume()
                            val moveFrac = (change.position.x / width).coerceIn(0f, 1f)
                            dragFraction = moveFrac
                            onSeekToSeconds(moveFrac * duration)
                        }
                        isDragging = false
                    }
                }
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (duration > 0.0) {
                                val step = CineVaultExoEngine.computeProgressiveSeekStepSeconds(
                                    repeatCount = event.nativeKeyEvent.repeatCount,
                                    durationSeconds = duration,
                                    baseStepSeconds = 15.0
                                )
                                onSeekDelta(-step)
                                true
                            } else {
                                false
                            }
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (duration > 0.0) {
                                val step = CineVaultExoEngine.computeProgressiveSeekStepSeconds(
                                    repeatCount = event.nativeKeyEvent.repeatCount,
                                    durationSeconds = duration,
                                    baseStepSeconds = 15.0
                                )
                                onSeekDelta(step)
                                true
                            } else {
                                false
                            }
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> onMoveDown?.invoke() ?: false
                        AndroidKeyEvent.KEYCODE_DPAD_UP -> onMoveUp?.invoke() ?: false
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER -> {
                            if (onTogglePlayPause != null) {
                                onTogglePlayPause()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
                .onFocusChanged { barFocused = it.isFocused }
                .focusable()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .tvFocusHighlight(
                        isFocused = barFocused,
                        shape = CineShapes.Capsule,
                        glowColor = Color.Transparent,
                        focusedScale = 1.01f,
                        focusedElevation = 0.dp,
                        restingElevation = 0.dp,
                        isPill = true,
                        pulseGlow = false
                    )
                    .clip(CineShapes.Capsule)
                    .background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(activeFraction)
                        .clip(CineShapes.Capsule)
                        .background(CineAccentRed)
                )
            }

            if (duration > 0.0) {
                val xPx = (barWidthPx * activeFraction - thumbRadiusPx)
                    .coerceIn(0f, (barWidthPx - thumbRadiusPx * 2f).coerceAtLeast(0f))
                if (isDragging) {
                    val previewOffsetXPx = (barWidthPx * activeFraction - previewHalfWidthPx)
                        .coerceIn(0f, (barWidthPx - previewWidthPx).coerceAtLeast(0f))
                    Text(
                        text = formatMediaTime(shownTime),
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .offset { IntOffset(previewOffsetXPx.roundToInt(), previewOffsetYPx) }
                            .clip(RoundedCornerShape(6.dp))
                            .background(CineOverlayScrim)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), 0) }
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(CineAccentRed)
                        .border(
                            width = if (barFocused) 2.dp else 0.dp,
                            color = if (barFocused) Color.White else Color.Transparent,
                            shape = CircleShape
                        )
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (duration > 0.0) "-${formatMediaTime(remainingTime)}" else if (isPlaying) "LIVE" else "--:--",
                color = if (duration <= 0.0 && isPlaying) CineAccentRed else Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = if (isCompact) 12.sp else 13.sp
            )
            if (endsAtLabel != null) {
                Text(
                    text = "Ends at $endsAtLabel",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = if (isCompact) 11.sp else 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun UpNextTVCard(
    label: String,
    stillUrl: String?,
    overview: String?,
    countdown: Int,
    totalCountdown: Int,
    isCompact: Boolean,
    playNowFocusRequester: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val safeTotal = totalCountdown.coerceAtLeast(1).toFloat()
    val rawProgress = ((safeTotal - countdown.coerceAtLeast(0)) / safeTotal).coerceIn(0.04f, 1f)
    val animatedProgressState = animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 850, easing = LinearEasing),
        label = "upNextProgress"
    )
    val stillRequest = remember(stillUrl) {
        stillUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(320, 180)
                .crossfade(false)
                .diskCachePolicy(CachePolicy.ENABLED)
                .scale(Scale.FILL)
                .build()
        }
    }
    var isPlayFocused by remember { mutableStateOf(false) }
    var isCancelFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .widthIn(max = if (isCompact) 316.dp else 432.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CineOverlayScrimStrong)
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        // Netflix Red Countdown Sweep Bar along top edge (pure GPU scaleX; zero recompositions over 4K video)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animatedProgressState.value.coerceIn(0.04f, 1f)
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(CineAccentRed)
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(if (isCompact) 12.dp else 16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(if (isCompact) 96.dp else 138.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CineSurface)
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                ) {
                    if (stillRequest != null) {
                        val painter = rememberAsyncImagePainter(model = stillRequest)
                        Image(
                            painter = painter,
                            contentDescription = label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f))
                                )
                            )
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isCompact) 26.dp else 32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(if (isCompact) 16.dp else 18.dp)
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "NEXT EPISODE",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        )
                        Text(
                            text = "in ${countdown}s",
                            color = CineOnAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(CineAccentRed)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = if (isCompact) 13.sp else 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!isCompact && !overview.isNullOrBlank()) {
                        Text(
                            text = overview,
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CineInteractiveSurface(
                    onClick = onPlayNow,
                    shape = RoundedCornerShape(8.dp),
                    containerColor = Color.White,
                    focusedContainerColor = Color.White,
                    borderWidth = if (isPlayFocused) 2.5.dp else 0.dp,
                    borderColor = if (isPlayFocused) CineAccentRed else Color.Transparent,
                    glowColor = Color.Transparent,
                    focusedScale = 1.04f,
                    focusedElevation = 0.dp,
                    restingElevation = 0.dp,
                    cornerRadius = 8.dp,
                    pulseGlow = false,
                    onFocusStateChange = { isPlayFocused = it },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(playNowFocusRequester)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = if (isCompact) 9.dp else 11.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = CineObsidian,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Next Episode",
                            color = CineObsidian,
                            fontSize = if (isCompact) 13.sp else 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }

                CineInteractiveSurface(
                    onClick = onCancel,
                    shape = RoundedCornerShape(8.dp),
                    containerColor = CineSurfaceMuted,
                    focusedContainerColor = CineSurfaceControl,
                    borderWidth = if (isCancelFocused) 2.dp else 1.dp,
                    borderColor = if (isCancelFocused) Color.White else Color.White.copy(alpha = 0.24f),
                    glowColor = Color.Transparent,
                    focusedScale = 1.04f,
                    focusedElevation = 0.dp,
                    restingElevation = 0.dp,
                    cornerRadius = 8.dp,
                    pulseGlow = false,
                    onFocusStateChange = { isCancelFocused = it },
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = if (isCompact) 9.dp else 11.dp)
                    ) {
                        Text(
                            text = "Watch Credits",
                            color = Color.White,
                            fontSize = if (isCompact) 13.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
