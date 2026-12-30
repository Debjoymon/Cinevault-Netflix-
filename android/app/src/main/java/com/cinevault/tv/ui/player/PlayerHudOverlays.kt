package com.cinevault.tv.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.formatMediaTime
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineInfo
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PlayerFirstFrameCurtain(
    visible: Boolean,
    title: String,
    backdropUrl: String?,
    logoUrl: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(340)),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (!backdropUrl.isNullOrBlank()) {
                val cachedBackdropRequest = remember(backdropUrl) {
                    ImageRequest.Builder(context)
                        .data(backdropUrl)
                        .crossfade(false)
                        .allowRgb565(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(1280, 720)
                        .scale(Scale.FILL)
                        .build()
                }
                AsyncImage(
                    model = cachedBackdropRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    alpha = 0.28f,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Black.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.padding(horizontal = 64.dp)
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    val cachedLogoRequest = remember(logoUrl) {
                        ImageRequest.Builder(context)
                            .data(logoUrl)
                            .crossfade(false)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .size(640, 220)
                            .build()
                    }
                    AsyncImage(
                        model = cachedLogoRequest,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .heightIn(max = 120.dp)
                    )
                } else {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 36.sp,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                CircularProgressIndicator(
                    color = Color.White.copy(alpha = 0.9f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
internal fun PlayerPauseInfoOverlay(
    visible: Boolean,
    engine: CineVaultExoEngine,
    title: String,
    subtitle: String?,
    isSeries: Boolean,
    synopsis: String?,
    playbackSpeed: Float,
    techBadges: List<String>,
    onTapOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(280)),
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        val episodeLine = if (isSeries && !subtitle.isNullOrBlank()) {
            subtitle
        } else {
            subtitle?.takeIf { it.isNotBlank() }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.88f),
                            0.42f to Color.Black.copy(alpha = 0.64f),
                            0.76f to Color.Black.copy(alpha = 0.28f),
                            1.0f to Color.Black.copy(alpha = 0.14f)
                        )
                    )
                )
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.36f),
                            0.55f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.76f)
                        )
                    )
                )
                .pointerInput(engine) {
                    detectTapGestures(onTap = { onTapOverlay() })
                }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 64.dp, end = 64.dp)
                    .widthIn(max = 580.dp)
            ) {
                Text(
                    text = "PAUSED",
                    color = CineAccentRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp
                )
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 34.sp,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!episodeLine.isNullOrBlank()) {
                    Text(
                        text = episodeLine,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PlayerTimeAndBadgesStrip(
                    engine = engine,
                    playbackSpeed = playbackSpeed,
                    techBadges = techBadges,
                    showRemainingText = true
                )
                if (!synopsis.isNullOrBlank()) {
                    Text(
                        text = synopsis,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerSkipFlashHud(
    skipFlash: Int,
    skipFlashSeconds: Int,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = skipFlash != 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (skipFlash < 0) {
                val rewindLabel = if (skipFlashSeconds < 0) {
                    CineVaultExoEngine.formatSeekDeltaSeconds(skipFlashSeconds)
                } else {
                    "-10s"
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 72.dp)
                        .clip(CircleShape)
                        .background(CineObsidian.copy(alpha = 0.8f))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .padding(24.dp)
                ) {
                    Icon(Icons.Default.FastRewind, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(36.dp))
                    Text(rewindLabel, color = CineTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            } else if (skipFlash > 0) {
                val forwardLabel = if (skipFlashSeconds > 0) {
                    CineVaultExoEngine.formatSeekDeltaSeconds(skipFlashSeconds)
                } else {
                    "+10s"
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 72.dp)
                        .clip(CircleShape)
                        .background(CineObsidian.copy(alpha = 0.8f))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .padding(24.dp)
                ) {
                    Icon(Icons.Default.FastForward, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(36.dp))
                    Text(forwardLabel, color = CineTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
internal fun PlayerStatusBanner(
    statusBanner: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = statusBanner != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        statusBanner?.let { banner ->
            Text(
                text = banner,
                color = CineTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CineShapes.Control)
                    .background(CineObsidian.copy(alpha = 0.86f))
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CineShapes.Control)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
internal fun PlayerSwitchingEpisodeOverlay(
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(CineObsidian.copy(alpha = 0.94f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            CircularProgressIndicator(
                color = CineAccentRed,
                strokeWidth = 3.dp,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                color = CineTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun PlayerTechBadgesRow(
    techBadges: List<String>,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        techBadges.forEach { badge ->
            val accent = when (badge) {
                "Dolby Vision" -> CineGold
                "4K", "HDR10", "HLG" -> CineInfo
                else -> CineTextSecondary
            }
            val bg = when (badge) {
                "Dolby Vision" -> CineGold.copy(alpha = 0.14f)
                "4K", "HDR10", "HLG" -> CineInfo.copy(alpha = 0.12f)
                else -> CineSurface.copy(alpha = 0.82f)
            }
            val border = when (badge) {
                "Dolby Vision" -> CineGold.copy(alpha = 0.36f)
                "4K", "HDR10", "HLG" -> CineInfo.copy(alpha = 0.30f)
                else -> CineBorder
            }
            Text(
                text = badge,
                color = if (badge == "Dolby Vision" || badge == "4K" || badge == "HDR10" || badge == "HLG") accent else Color.White.copy(alpha = 0.88f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(CineShapes.Badge)
                    .background(bg)
                    .border(1.dp, border, CineShapes.Badge)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun PlayerTimeAndBadgesStrip(
    engine: CineVaultExoEngine,
    playbackSpeed: Float,
    techBadges: List<String>,
    showRemainingText: Boolean = true
) {
    val currentTime by engine.currentTimeSeconds.collectAsState()
    val duration by engine.durationSeconds.collectAsState()
    val remainingSec = if (duration > 0.0) (duration - currentTime).coerceAtLeast(0.0) else 0.0
    val safeSpeed = playbackSpeed.coerceAtLeast(0.5f)
    val endsAtBucket = ((remainingSec / safeSpeed) / 15.0).toInt()
    val formatter = remember(Locale.getDefault()) {
        SimpleDateFormat("h:mm a", Locale.getDefault())
    }
    val endsAtText = remember(duration > 0.0, endsAtBucket, formatter) {
        if (duration <= 0.0) null
        else {
            val remainingMs = ((remainingSec / safeSpeed) * 1000.0).toLong()
            "Ends at ${formatter.format(Date(System.currentTimeMillis() + remainingMs))}"
        }
    }
    val remainingText = remember(duration > 0.0, (remainingSec / 60.0).toInt()) {
        if (!showRemainingText || duration <= 0.0) null
        else {
            val totalMin = (remainingSec / 60.0).toInt()
            when {
                totalMin <= 0 -> "< 1m left"
                totalMin >= 60 -> "${totalMin / 60}h ${totalMin % 60}m left"
                else -> "${totalMin}m left"
            }
        }
    }

    if (techBadges.isEmpty() && endsAtText == null && remainingText == null) return

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 2.dp)
    ) {
        if (techBadges.isNotEmpty()) {
            PlayerTechBadgesRow(techBadges = techBadges)
        }
        if (remainingText != null) {
            if (techBadges.isNotEmpty()) {
                Text("•", color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp)
            }
            Text(
                text = remainingText,
                color = Color.White.copy(alpha = 0.80f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        if (endsAtText != null) {
            if (techBadges.isNotEmpty() || remainingText != null) {
                Text("•", color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp)
            }
            Text(
                text = endsAtText,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun PlayerMinimalScrubBar(
    engine: CineVaultExoEngine,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val scrubTarget by engine.scrubTargetSeconds.collectAsState()
    val scrubDelta by engine.scrubDeltaSeconds.collectAsState()
    val duration by engine.durationSeconds.collectAsState()

    val isVisible = enabled && scrubTarget != null && duration > 0.0
    val targetSec = scrubTarget ?: 0.0
    val rawFraction = if (duration > 0.0) (targetSec / duration).toFloat().coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
        label = "minimalScrubFraction"
    )

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        val deltaText = if (scrubDelta != 0) {
            CineVaultExoEngine.formatSeekDeltaSeconds(scrubDelta)
        } else {
            null
        }
        val remainingSec = (duration - targetSec).coerceAtLeast(0.0)
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.80f)
                        )
                    )
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp, vertical = 28.dp)
            ) {
                // Floating timecode + cumulative delta pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(CineShapes.Control)
                        .background(CineObsidian.copy(alpha = 0.86f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CineShapes.Control)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = formatMediaTime(targetSec),
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (deltaText != null) {
                        Text(
                            text = "·",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 14.sp
                        )
                        Text(
                            text = deltaText,
                            color = CineAccentRed,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Minimal gliding scrub timeline
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatMediaTime(targetSec),
                        color = Color.White.copy(alpha = 0.86f),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CineShapes.Capsule)
                            .background(Color.White.copy(alpha = 0.26f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedFraction)
                                .clip(CineShapes.Capsule)
                                .background(CineAccentRed)
                        )
                    }
                    Text(
                        text = "-${formatMediaTime(remainingSec)}",
                        color = Color.White.copy(alpha = 0.72f),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerSeekBarHost(
    engine: CineVaultExoEngine,
    isPlaying: Boolean,
    playbackSpeed: Float,
    isCompact: Boolean,
    focusRequester: FocusRequester,
    onMoveUp: () -> Boolean,
    onMoveDown: () -> Boolean,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentTime by engine.currentTimeSeconds.collectAsState()
    val scrubTarget by engine.scrubTargetSeconds.collectAsState()
    val duration by engine.durationSeconds.collectAsState()
    TVSeekBarSection(
        currentTime = scrubTarget ?: currentTime,
        duration = duration,
        isPlaying = isPlaying,
        playbackSpeed = playbackSpeed,
        isCompact = isCompact,
        onSeekDelta = { delta -> engine.skipBy(delta, showFlash = false) },
        onSeekToSeconds = { sec -> engine.seekToSeconds(sec, revealControls = true) },
        onUserInteraction = {
            engine.notifyUserInput()
            engine.resetAutoHideTimerIfNeeded()
        },
        focusRequester = focusRequester,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onTogglePlayPause = onTogglePlayPause,
        modifier = modifier
    )
}
