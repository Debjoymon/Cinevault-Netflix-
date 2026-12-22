package com.cinevault.tv.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.player.AssMediaBridge
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioPlaybackError
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.formatMediaTime
import com.cinevault.tv.player.formatPlaybackSpeed
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.delay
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
        glowColor = Color.White,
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
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    CineInteractiveSurface(
        onClick = onClick,
        shape = shape,
        containerColor = Color.Transparent,
        focusedContainerColor = Color.White.copy(alpha = 0.16f),
        borderWidth = if (isFocused) 1.5.dp else 0.dp,
        borderColor = if (isFocused) Color.White else Color.Transparent,
        glowColor = Color.White,
        focusedScale = 1.05f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = if (isCompact) 8.dp else 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = if (isHighlighted && !isFocused) CineAccentRed else Color.White,
                modifier = Modifier.size(if (isCompact) 18.dp else 20.dp)
            )
            Text(
                text = text,
                color = Color.White,
                fontSize = if (isCompact) 12.sp else 14.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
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
        glowColor = Color.White,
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
    val endsAtLabel = remember(duration > 0.0, endsAtBucket, isDragging) {
        if (duration <= 0.0) null
        else {
            val remainingMs = ((remainingTime / playbackSpeed.coerceAtLeast(0.5f)) * 1000.0).toLong()
            val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
            fmt.format(Date(System.currentTimeMillis() + remainingMs))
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
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || duration <= 0.0) return@onPreviewKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                            onSeekDelta(-15.0)
                            true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onSeekDelta(15.0)
                            true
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
                        shape = RoundedCornerShape(50),
                        glowColor = CineAccentRed,
                        focusedScale = 1.01f,
                        focusedElevation = 0.dp,
                        restingElevation = 0.dp,
                        isPill = true,
                        pulseGlow = false
                    )
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(activeFraction)
                        .clip(RoundedCornerShape(50))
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
                            .background(Color(0xE6141416))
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
            if (endsAtLabel != null && !isCompact) {
                Text(
                    text = "Ends $endsAtLabel",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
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
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 850, easing = LinearEasing),
        label = "upNextProgress"
    )
    var isPlayFocused by remember { mutableStateOf(false) }
    var isCancelFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .widthIn(max = if (isCompact) 316.dp else 432.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xF2141416))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        // Netflix Red Countdown Sweep Bar along top edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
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
                    if (!stillUrl.isNullOrBlank()) {
                        val painter = rememberAsyncImagePainter(
                            model = ImageRequest.Builder(context)
                                .data(stillUrl)
                                .crossfade(true)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .scale(Scale.FILL)
                                .build()
                        )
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
                            color = Color.White,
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
                    glowColor = CineAccentRed,
                    focusedScale = 1.04f,
                    focusedElevation = 12.dp,
                    restingElevation = 2.dp,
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
                    containerColor = Color(0xFF28282C),
                    focusedContainerColor = Color(0xFF3A3A40),
                    borderWidth = if (isCancelFocused) 2.dp else 1.dp,
                    borderColor = if (isCancelFocused) Color.White else Color.White.copy(alpha = 0.24f),
                    glowColor = Color.White,
                    focusedScale = 1.04f,
                    focusedElevation = 8.dp,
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
