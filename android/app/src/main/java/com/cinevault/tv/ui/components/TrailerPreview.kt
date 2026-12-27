package com.cinevault.tv.ui.components

import android.os.SystemClock
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalIsRouteActive
import com.cinevault.tv.LocalTrailerPreviewPlayerHolder
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.player.NonInteractiveTrailerHost
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import kotlinx.coroutines.delay

internal const val CARD_TRAILER_DWELL_MS = 3000L
private const val CARD_TRAILER_PREFETCH_MS = 1800L

internal fun posterPreviewCardKey(cardKey: String): String = "poster_preview_$cardKey"

@Composable
fun TrailerPreview(
    cardKey: String,
    title: String,
    backdropUrl: String?,
    posterUrl: String?,
    logoUrl: String?,
    source: TrailerSource?,
    shouldPlayVideo: Boolean,
    isMuted: Boolean,
    showMuteButton: Boolean,
    accentColor: Color,
    playerHolder: TrailerPreviewPlayerHolder,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    muteFocusRequester: FocusRequester? = null,
    onMuteKeyEvent: ((KeyEvent) -> Boolean)? = null
) {
    val context = LocalContext.current
    val activeKey by playerHolder.activeCardKey.collectAsState()
    val isVideoReady by playerHolder.isVideoReady.collectAsState()
    val hasPlayerError by playerHolder.hasError.collectAsState()

    val isThisCardPlaying = shouldPlayVideo && source != null && activeKey == cardKey && !hasPlayerError
    val showVideoLayer = isThisCardPlaying && isVideoReady

    val videoAlpha by animateFloatAsState(
        targetValue = if (showVideoLayer) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "trailerCrossfadeAlpha"
    )

    // Slow Ken-Burns style zoom when showing still backdrop (fallback or pre-video)
    val stillZoom = remember(cardKey) { Animatable(1.0f) }
    LaunchedEffect(cardKey, showVideoLayer) {
        if (!showVideoLayer) {
            stillZoom.animateTo(
                targetValue = 1.07f,
                animationSpec = tween(durationMillis = 7000, easing = FastOutSlowInEasing)
            )
        } else {
            stillZoom.stop()
        }
    }

    LaunchedEffect(cardKey, shouldPlayVideo, source) {
        if (shouldPlayVideo && source != null) {
            playerHolder.play(cardKey = cardKey, source = source, muted = isMuted)
        } else {
            playerHolder.stopAndDetach(cardKey)
        }
    }

    LaunchedEffect(isThisCardPlaying, isMuted) {
        if (isThisCardPlaying) {
            playerHolder.setMuted(isMuted)
        }
    }

    DisposableEffect(cardKey) {
        onDispose {
            playerHolder.stopAndDetach(cardKey)
        }
    }

    val artUrl = backdropUrl ?: posterUrl
    val stillRequest = remember(artUrl) {
        artUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(640, 360)
                .build()
        }
    }

    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(320, 120)
                .build()
        }
    }

    Box(
        modifier = modifier
            .background(CineCard)
            .clipToBounds()
    ) {
        // Still backdrop fallback with slow zoom
        if (stillRequest != null) {
            val painter = rememberAsyncImagePainter(model = stillRequest)
            if (painter.state is AsyncImagePainter.State.Error) {
                PosterFallbackBox(title = title)
            } else {
                Image(
                    painter = painter,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = stillZoom.value
                            scaleY = stillZoom.value
                        }
                )
            }
        } else {
            PosterFallbackBox(title = title)
        }

        // Video preview layer (ONE shared ExoPlayer or ONE shared YouTubePlayerView)
        if (shouldPlayVideo && source != null && !hasPlayerError) {
            when (source) {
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
                        modifier = Modifier
                            .fillMaxSize()
                            .focusProperties { canFocus = false }
                            .graphicsLayer { alpha = if (showVideoLayer) videoAlpha else videoAlpha.coerceAtLeast(0.01f) }
                    )
                }
            }
        }

        // Bottom vignette for logo/title & mute button legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.48f to Color.Transparent,
                            0.85f to CineCard.copy(alpha = 0.78f),
                            1.0f to CineCard
                        )
                    )
                )
        )

        // Bottom-left Logo or Title overlay
        Box(
            contentAlignment = Alignment.BottomStart,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, end = 48.dp, bottom = 8.dp)
                .widthIn(max = 156.dp)
                .heightIn(max = 36.dp)
        ) {
            if (logoRequest != null) {
                val logoPainter = rememberAsyncImagePainter(model = logoRequest)
                if (logoPainter.state is AsyncImagePainter.State.Error) {
                    PreviewTitleOverlay(title)
                } else {
                    Image(
                        painter = logoPainter,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier
                            .widthIn(max = 148.dp)
                            .heightIn(max = 34.dp)
                    )
                }
            } else {
                PreviewTitleOverlay(title)
            }
        }

        // Corner Mute/Unmute button
        if (showMuteButton && source != null && !hasPlayerError) {
            var muteFocused by remember { mutableStateOf(false) }
            Surface(
                onClick = onToggleMute,
                shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = CineObsidian.copy(alpha = 0.75f),
                    focusedContainerColor = CineObsidian.copy(alpha = 0.92f)
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))),
                    focusedBorder = Border(BorderStroke(2.5.dp, Color.White))
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                glow = ClickableSurfaceDefaults.glow(
                    focusedGlow = androidx.tv.material3.Glow(
                        elevationColor = accentColor.copy(alpha = 0.45f),
                        elevation = 8.dp
                    )
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .onFocusChanged { muteFocused = it.isFocused }
                    .then(if (muteFocusRequester != null) Modifier.focusRequester(muteFocusRequester) else Modifier)
                    .then(if (onMuteKeyEvent != null) Modifier.onPreviewKeyEvent(onMuteKeyEvent) else Modifier)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute trailer" else "Mute trailer",
                        tint = if (muteFocused) Color.White else CineTextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewTitleOverlay(title: String) {
    Text(
        text = title,
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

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
