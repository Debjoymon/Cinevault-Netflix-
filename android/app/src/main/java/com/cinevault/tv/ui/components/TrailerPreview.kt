package com.cinevault.tv.ui.components

import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalIsRouteActive
import com.cinevault.tv.LocalTrailerPreviewPlayerHolder
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.player.NonInteractiveTrailerHost
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import kotlinx.coroutines.delay

internal const val CARD_TRAILER_DWELL_MS = 3000L
private const val CARD_TRAILER_PREFETCH_MS = 1800L

internal fun posterPreviewCardKey(cardKey: String): String = "poster_preview_$cardKey"

/**
 * Shared inline trailer overlay for both 16:9 expanded showcase cards and 2:3 vertical posters.
 * Uses [NonInteractiveTrailerHost] so D-pad focus/Back are never stolen and departing cards cannot
 * detach the shared player after it has moved to a newly focused card.
 */
@Composable
internal fun InlineCardVideoOverlay(
    cardKey: String,
    trailerSource: TrailerSource,
    playerHolder: TrailerPreviewPlayerHolder,
    onVideoShowingChanged: (Boolean) -> Unit = {},
    centerCropYouTube: Boolean = true,
    mutedBadgeAlignment: Alignment = Alignment.TopEnd,
    mutedBadgePadding: Dp = 12.dp,
    mutedBadgeSize: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val isMuted by CineVaultApplication.instance.layoutModeStore.trailerMuted.collectAsState()
    val activeVideoKey by playerHolder.activeCardKey.collectAsState()
    val isVideoReady by playerHolder.isVideoReady.collectAsState()
    val hasPlayerError by playerHolder.hasError.collectAsState()
    val showVideoLayer = activeVideoKey == cardKey && isVideoReady && !hasPlayerError

    val videoAlpha by animateFloatAsState(
        targetValue = if (showVideoLayer) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "inlineCardVideoAlpha"
    )

    LaunchedEffect(showVideoLayer) {
        onVideoShowingChanged(showVideoLayer)
    }

    LaunchedEffect(cardKey, trailerSource) {
        playerHolder.play(cardKey = cardKey, source = trailerSource, muted = isMuted)
    }

    LaunchedEffect(activeVideoKey, isMuted) {
        if (activeVideoKey == cardKey) {
            playerHolder.setMuted(isMuted)
        }
    }

    DisposableEffect(cardKey, playerHolder) {
        onDispose {
            onVideoShowingChanged(false)
            playerHolder.stopAndDetach(cardKey)
        }
    }

    if (!hasPlayerError) {
        Box(modifier = modifier.fillMaxSize().clipToBounds()) {
            when (trailerSource) {
                is TrailerSource.DirectStream -> {
                    AndroidView(
                        factory = { ctx ->
                            NonInteractiveTrailerHost(ctx).apply {
                                val playerView = playerHolder.getOrCreateExoPlayerView(ctx)
                                (playerView.parent as? ViewGroup)?.removeView(playerView)
                                addView(
                                    playerView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        onRelease = { container -> container.removeAllViews() },
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties { canFocus = false }
                            .graphicsLayer { alpha = videoAlpha }
                    )
                }
                is TrailerSource.YouTube -> {
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) {
                        val ytSizeModifier = if (centerCropYouTube && maxWidth > 0.dp && maxHeight > 0.dp) {
                            val targetW = maxOf(maxWidth, maxHeight * (16f / 9f))
                            val targetH = maxOf(maxHeight, maxWidth * (9f / 16f))
                            Modifier.requiredSize(width = targetW, height = targetH)
                        } else {
                            Modifier.fillMaxSize()
                        }
                        AndroidView(
                            factory = { ctx ->
                                NonInteractiveTrailerHost(ctx).apply {
                                    val ytView = playerHolder.getOrCreateYouTubePlayerView(ctx)
                                    (ytView.parent as? ViewGroup)?.removeView(ytView)
                                    addView(
                                        ytView,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            },
                            onRelease = { container -> container.removeAllViews() },
                            modifier = ytSizeModifier
                                .focusProperties { canFocus = false }
                                .graphicsLayer {
                                    // Keep WebView compositor active while buffering so PLAYING fires reliably.
                                    alpha = if (showVideoLayer) videoAlpha else videoAlpha.coerceAtLeast(0.01f)
                                }
                        )
                    }
                }
            }

            if (showVideoLayer) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(mutedBadgeAlignment)
                        .padding(mutedBadgePadding)
                        .size(mutedBadgeSize)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f))
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Preview muted" else "Preview audio on",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size((mutedBadgeSize * 0.54f).coerceAtLeast(12.dp))
                    )
                }
            }
        }
    }
}

/**
 * Plays a title's trailer right inside any focused catalogue poster card after dwelling for 3 seconds.
 * Pre-resolves trailer metadata quietly at 1.8s so playback starts smoothly right at the 3.0s mark,
 * and stops/detaches immediately whenever focus leaves or the route becomes inactive.
 */
@Composable
fun PosterCardTrailerOverlay(
    item: MediaItem,
    cardKey: String,
    isFocused: Boolean,
    mutedBadgeAlignment: Alignment = Alignment.BottomEnd,
    mutedBadgePadding: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    if (item.resolvedMediaType == MediaType.PERSON) return
    val playerHolder = LocalTrailerPreviewPlayerHolder.current ?: return
    val isRouteActive = LocalIsRouteActive.current
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val autoplayPreviews by app.layoutModeStore.autoplayPreviews.collectAsState()
    val networkConnected by app.networkMonitor.isConnected.collectAsState()

    val autoplayAllowed = remember(autoplayPreviews, isRouteActive, networkConnected) {
        TrailerRepository.canAutoplay(
            context = context,
            autoplaySettingEnabled = autoplayPreviews && isRouteActive,
            networkMonitor = app.networkMonitor,
            isScrollingFast = false,
            isHeroTrailerPlaying = false
        )
    }

    val previewKey = remember(cardKey, item.id) { posterPreviewCardKey(cardKey) }
    var resolvedSource by remember(previewKey) { mutableStateOf<TrailerSource?>(null) }
    var dwellElapsed by remember(previewKey) { mutableStateOf(false) }

    DisposableEffect(previewKey, playerHolder) {
        onDispose {
            playerHolder.stopAndDetach(previewKey)
        }
    }

    LaunchedEffect(previewKey, isFocused, isRouteActive, autoplayAllowed) {
        dwellElapsed = false
        if (!isFocused || !isRouteActive || !autoplayAllowed) {
            playerHolder.stopAndDetach(previewKey)
            return@LaunchedEffect
        }
        val focusStartMs = SystemClock.uptimeMillis()
        delay(CARD_TRAILER_PREFETCH_MS)
        val meta = app.trailerRepository.resolvePreviewMetadata(item, allowNetwork = true)
        resolvedSource = meta.source
        if (meta.source == null) return@LaunchedEffect
        val elapsed = SystemClock.uptimeMillis() - focusStartMs
        val remaining = (CARD_TRAILER_DWELL_MS - elapsed).coerceAtLeast(0L)
        if (remaining > 0L) delay(remaining)
        dwellElapsed = true
    }

    val source = resolvedSource
    val shouldPlay = dwellElapsed && isFocused && isRouteActive && autoplayAllowed && source != null
    if (shouldPlay && source != null) {
        InlineCardVideoOverlay(
            cardKey = previewKey,
            trailerSource = source,
            playerHolder = playerHolder,
            centerCropYouTube = true,
            mutedBadgeAlignment = mutedBadgeAlignment,
            mutedBadgePadding = mutedBadgePadding,
            mutedBadgeSize = 22.dp,
            modifier = modifier
        )
    }
}
