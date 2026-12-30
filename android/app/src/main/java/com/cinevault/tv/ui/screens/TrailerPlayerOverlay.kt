package com.cinevault.tv.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.player.NonInteractiveTrailerHost
import com.cinevault.tv.player.installTrailerWebViewCrashGuard
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

internal fun launchYouTubeExternal(context: Context, videoKey: String): Boolean {
    val cleanKey = videoKey.trim()
    if (cleanKey.isEmpty()) return false
    val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$cleanKey")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(appIntent)
        return true
    } catch (_: ActivityNotFoundException) {
        // Fall through to standard HTTPS YouTube URL (resolved by YouTube TV app or browser)
    } catch (_: Exception) {
        // Fall through to web intent
    }
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$cleanKey")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(webIntent)
        true
    } catch (_: Exception) {
        Toast.makeText(context, "YouTube app is not available on this device.", Toast.LENGTH_SHORT).show()
        false
    }
}

/**
 * Full-screen Android TV trailer player opened from Trailers & More.
 * Uses an isolated YouTubePlayerView wrapped in [NonInteractiveTrailerHost] so D-pad remote
 * focus and Back navigation are handled cleanly in Compose while Chromium manages its own
 * AudioFocus with full unmuted sound.
 */
@Composable
internal fun FullScreenTrailerPlayerOverlay(
    mediaTitle: String,
    video: VideoItem,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var ytPlayer by remember(video.key) { mutableStateOf<YouTubePlayer?>(null) }
    var ytViewRef by remember(video.key) { mutableStateOf<YouTubePlayerView?>(null) }

    var isLoading by remember(video.key) { mutableStateOf(true) }
    var isPlaying by remember(video.key) { mutableStateOf(false) }
    var isEnded by remember(video.key) { mutableStateOf(false) }
    var isMuted by remember(video.key) { mutableStateOf(false) }
    var hasError by remember(video.key) { mutableStateOf(false) }
    var currentSeconds by remember(video.key) { mutableFloatStateOf(0f) }
    var durationSeconds by remember(video.key) { mutableFloatStateOf(0f) }

    var hudVisible by remember(video.key) { mutableStateOf(true) }
    var hudWakeNonce by remember(video.key) { mutableIntStateOf(0) }
    var retryNonce by remember(video.key) { mutableIntStateOf(0) }
    var seekFeedbackText by remember(video.key) { mutableStateOf<String?>(null) }
    var seekFeedbackNonce by remember(video.key) { mutableIntStateOf(0) }

    val rootFocusRequester = remember(video.key) { FocusRequester() }
    val playPauseFocusRequester = remember(video.key) { FocusRequester() }
    val retryFocusRequester = remember(video.key) { FocusRequester() }

    fun applyMuteToPlayer(player: YouTubePlayer, muted: Boolean) {
        runCatching {
            if (muted) {
                player.mute()
            } else {
                player.unMute()
                player.setVolume(100)
            }
        }
    }

    fun togglePlayPause() {
        val player = ytPlayer ?: return
        hudVisible = true
        hudWakeNonce++
        if (isEnded) {
            isEnded = false
            applyMuteToPlayer(player, isMuted)
            runCatching {
                player.seekTo(0f)
                player.play()
            }
        } else if (isPlaying) {
            runCatching { player.pause() }
        } else {
            applyMuteToPlayer(player, isMuted)
            runCatching { player.play() }
        }
    }

    fun seekBy(deltaSeconds: Float, revealHud: Boolean = true) {
        val player = ytPlayer ?: return
        val maxDur = if (durationSeconds > 0f) durationSeconds else Float.MAX_VALUE
        val target = (currentSeconds + deltaSeconds).coerceIn(0f, maxDur)
        currentSeconds = target
        isEnded = false
        runCatching { player.seekTo(target) }
        if (revealHud) {
            hudVisible = true
            hudWakeNonce++
        }
        seekFeedbackText = if (deltaSeconds > 0f) "+${deltaSeconds.toInt()}s" else "${deltaSeconds.toInt()}s"
        seekFeedbackNonce++
    }

    fun toggleMute() {
        val nextMuted = !isMuted
        isMuted = nextMuted
        ytPlayer?.let { applyMuteToPlayer(it, nextMuted) }
        hudVisible = true
        hudWakeNonce++
    }

    fun retryPlayback() {
        hasError = false
        isLoading = true
        isEnded = false
        currentSeconds = 0f
        hudVisible = true
        hudWakeNonce++
        val player = ytPlayer
        if (player != null) {
            applyMuteToPlayer(player, isMuted)
            runCatching { player.loadVideo(video.key, 0f) }
                .onFailure {
                    ytPlayer = null
                    durationSeconds = 0f
                    retryNonce++
                }
        } else {
            durationSeconds = 0f
            retryNonce++
        }
    }

    BackHandler(enabled = true) {
        onClose()
    }

    // Pause YouTube playback when the app moves into background
    DisposableEffect(lifecycleOwner, ytPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                runCatching { ytPlayer?.pause() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Release the isolated YouTubePlayerView cleanly when closing or rebuilding on retry
    DisposableEffect(video.key, retryNonce) {
        onDispose {
            runCatching { ytPlayer?.pause() }
            runCatching { ytViewRef?.release() }
            ytPlayer = null
            ytViewRef = null
        }
    }

    val showHudControls = hudVisible || !isPlaying || isEnded
    val allowHudFocus = !hasError && showHudControls
    val allowRootFocus = !hasError && !showHudControls

    // Move focus between the hidden focus sink, Play/Pause control, and Retry error button
    LaunchedEffect(video.key, hasError, allowHudFocus, allowRootFocus) {
        when {
            hasError -> requestFocusWithRetry(focusRequester = retryFocusRequester, maxAttempts = 12)
            allowRootFocus -> {
                withFrameNanos { }
                runCatching { rootFocusRequester.requestFocus() }
            }
            allowHudFocus -> requestFocusWithRetry(focusRequester = playPauseFocusRequester, maxAttempts = 12)
        }
    }

    // Auto-hide controls while playing
    LaunchedEffect(hudVisible, hudWakeNonce, isPlaying, isLoading, hasError, isEnded) {
        if (hudVisible && isPlaying && !isLoading && !hasError && !isEnded) {
            delay(4500L)
            hudVisible = false
        }
    }

    // Clear transient +/-10s seek badge
    LaunchedEffect(seekFeedbackNonce) {
        if (seekFeedbackText != null) {
            delay(1100L)
            seekFeedbackText = null
        }
    }

    val hudAlpha by animateFloatAsState(
        targetValue = if (showHudControls || hasError) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "trailerPlayerHudAlpha"
    )

    val progressFraction = remember(currentSeconds, durationSeconds) {
        if (durationSeconds > 0f) (currentSeconds / durationSeconds).coerceIn(0f, 1f) else 0f
    }

    val videoTypeLabel = remember(video.official, video.type) {
        buildString {
            if (video.official == true) append("Official ")
            append(video.type.ifBlank { "Trailer" })
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != AndroidKeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    AndroidKeyEvent.KEYCODE_BACK,
                    AndroidKeyEvent.KEYCODE_ESCAPE -> false
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        togglePlayPause()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (!isPlaying) togglePlayPause()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (isPlaying) togglePlayPause()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekBy(10f)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekBy(-10f)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER -> {
                        if (!showHudControls && !hasError) {
                            togglePlayPause()
                            true
                        } else {
                            hudWakeNonce++
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showHudControls && !hasError) {
                            seekBy(-10f, revealHud = false)
                            true
                        } else {
                            hudWakeNonce++
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showHudControls && !hasError) {
                            seekBy(10f, revealHud = false)
                            true
                        } else {
                            hudWakeNonce++
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_UP,
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!showHudControls && !hasError) {
                            hudVisible = true
                            hudWakeNonce++
                            true
                        } else {
                            hudWakeNonce++
                            false
                        }
                    }
                    else -> false
                }
            }
    ) {
        // Full-screen YouTube video surface (completely non-focusable so Compose owns D-pad & Back)
        key(video.key, retryNonce) {
            AndroidView(
                factory = { ctx ->
                    NonInteractiveTrailerHost(ctx).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        val handleOverlayRendererGone: () -> Unit = {
                            val deadView = ytViewRef
                            ytViewRef = null
                            ytPlayer = null
                            runCatching { (deadView?.parent as? ViewGroup)?.removeView(deadView) }
                            runCatching { deadView?.release() }
                            isLoading = false
                            isPlaying = false
                            hasError = true
                            hudVisible = true
                        }
                        val playerView = YouTubePlayerView(ctx).apply {
                            enableAutomaticInitialization = false
                            setBackgroundColor(AndroidColor.BLACK)
                            configureNonFocusableTrailerWebView(this, handleOverlayRendererGone)
                        }
                        ytViewRef = playerView

                        val options = IFramePlayerOptions.Builder(ctx.applicationContext)
                            .controls(0)
                            .autoplay(1)
                            .rel(0)
                            .ivLoadPolicy(3)
                            .build()

                        runCatching {
                            playerView.initialize(
                                object : AbstractYouTubePlayerListener() {
                                    override fun onReady(youTubePlayer: YouTubePlayer) {
                                        ytPlayer = youTubePlayer
                                        installTrailerWebViewCrashGuard(playerView, handleOverlayRendererGone)
                                        applyMuteToPlayer(youTubePlayer, isMuted)
                                        runCatching { youTubePlayer.loadVideo(video.key, 0f) }
                                            .onFailure {
                                                isLoading = false
                                                hasError = true
                                                hudVisible = true
                                            }
                                    }

                                    override fun onStateChange(
                                        youTubePlayer: YouTubePlayer,
                                        state: PlayerConstants.PlayerState
                                    ) {
                                        when (state) {
                                            PlayerConstants.PlayerState.PLAYING -> {
                                                isLoading = false
                                                isPlaying = true
                                                isEnded = false
                                                hasError = false
                                                applyMuteToPlayer(youTubePlayer, isMuted)
                                                // Re-verify unmute shortly after PLAYING starts in case IFrame JS resets gain
                                                playerView.postDelayed({
                                                    if (!isMuted && ytPlayer === youTubePlayer) {
                                                        applyMuteToPlayer(youTubePlayer, false)
                                                    }
                                                }, 250L)
                                            }
                                            PlayerConstants.PlayerState.PAUSED -> {
                                                isLoading = false
                                                isPlaying = false
                                                hudVisible = true
                                            }
                                            PlayerConstants.PlayerState.BUFFERING -> {
                                                isLoading = true
                                            }
                                            PlayerConstants.PlayerState.VIDEO_CUED -> {
                                                applyMuteToPlayer(youTubePlayer, isMuted)
                                                runCatching { youTubePlayer.play() }
                                            }
                                            PlayerConstants.PlayerState.ENDED -> {
                                                isLoading = false
                                                isPlaying = false
                                                isEnded = true
                                                hudVisible = true
                                            }
                                            else -> Unit
                                        }
                                    }

                                    override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                                        currentSeconds = second
                                    }

                                    override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                                        durationSeconds = duration
                                    }

                                    override fun onError(
                                        youTubePlayer: YouTubePlayer,
                                        error: PlayerConstants.PlayerError
                                    ) {
                                        isLoading = false
                                        isPlaying = false
                                        hasError = true
                                        hudVisible = true
                                    }
                                },
                                options
                            )
                        }.onFailure {
                            isLoading = false
                            hasError = true
                            hudVisible = true
                        }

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
            )
        }

        // Neutral focus sink while the HUD is hidden so D-pad seeks and OK presses never hit hidden buttons.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(rootFocusRequester)
                .focusProperties { canFocus = allowRootFocus }
                .focusable(enabled = allowRootFocus)
        )

        // Centered loading spinner
        if (isLoading && !hasError) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                CircularProgressIndicator(
                    color = CineAccentRed,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // Transient seek feedback pill (-10s / +10s)
        seekFeedbackText?.let { feedback ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Text(
                    text = feedback,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Error fallback overlay
        if (hasError) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.86f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Text(
                        text = "Unable to play this trailer in-app",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = video.name,
                        color = CineTextSecondary,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrailerHudActionChip(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            label = "Open in YouTube",
                            isAccent = true,
                            onClick = {
                                if (launchYouTubeExternal(context, video.key)) {
                                    onClose()
                                }
                            },
                            modifier = Modifier.focusRequester(retryFocusRequester)
                        )
                        TrailerHudActionChip(
                            icon = Icons.Default.Refresh,
                            label = "Retry",
                            onClick = ::retryPlayback
                        )
                        TrailerHudActionChip(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            label = "Back to Trailers",
                            onClick = onClose
                        )
                    }
                }
            }
        }

        // Cinema HUD overlay (kept in composition with alpha, unfocusable when hidden)
        if (!hasError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = hudAlpha }
                    .focusProperties { canFocus = allowHudFocus }
            ) {
                // Top scrim & video title header
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.82f),
                                    Color.Black.copy(alpha = 0.36f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 44.dp, vertical = 28.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = mediaTitle,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CineAccentRed.copy(alpha = 0.90f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = videoTypeLabel,
                                    color = CineOnAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = video.name,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Bottom scrim, progress bar & D-pad control row
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.52f),
                                    Color.Black.copy(alpha = 0.90f)
                                )
                            )
                        )
                        .padding(horizontal = 44.dp, vertical = 28.dp)
                ) {
                    // Progress bar + timestamp row
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.24f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progressFraction)
                                    .background(CineAccentRed)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = formatTrailerTime(currentSeconds),
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (durationSeconds > 0f) formatTrailerTime(durationSeconds) else "--:--",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Control buttons row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TrailerHudIconButton(
                            icon = Icons.Default.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            onClick = { seekBy(-10f) }
                        )
                        TrailerHudIconButton(
                            icon = when {
                                isEnded -> Icons.Default.Refresh
                                isPlaying -> Icons.Default.Pause
                                else -> Icons.Default.PlayArrow
                            },
                            contentDescription = when {
                                isEnded -> "Replay trailer"
                                isPlaying -> "Pause trailer"
                                else -> "Play trailer"
                            },
                            isPrimary = true,
                            onClick = ::togglePlayPause,
                            modifier = Modifier.focusRequester(playPauseFocusRequester)
                        )
                        TrailerHudIconButton(
                            icon = Icons.Default.Forward10,
                            contentDescription = "Forward 10 seconds",
                            onClick = { seekBy(10f) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TrailerHudIconButton(
                            icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute trailer" else "Mute trailer",
                            onClick = ::toggleMute
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TrailerHudActionChip(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            label = "Open in YouTube",
                            onClick = {
                                runCatching { ytPlayer?.pause() }
                                launchYouTubeExternal(context, video.key)
                            }
                        )
                        TrailerHudActionChip(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            label = "Back",
                            onClick = onClose
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrailerHudIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    isPrimary: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val size = if (isPrimary) 52.dp else 44.dp
    val bgColor = when {
        isFocused && isPrimary -> CineAccentRed.copy(alpha = 0.88f)
        isFocused -> Color.White.copy(alpha = 0.22f)
        isPrimary -> Color.White.copy(alpha = 0.16f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val iconTint = Color.White

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val s = if (isFocused) 1.08f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(bgColor)
            .border(
                border = BorderStroke(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = if (isFocused) Color.White else Color.White.copy(alpha = 0.22f)
                ),
                shape = CircleShape
            )
            .focusProperties {
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(if (isPrimary) 26.dp else 21.dp)
        )
    }
}

@Composable
private fun TrailerHudActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    isAccent: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = CineShapes.Control
    val bgColor = when {
        isFocused && isAccent -> CineAccentRed.copy(alpha = 0.90f)
        isFocused -> Color.White.copy(alpha = 0.22f)
        isAccent -> CineAccentRed.copy(alpha = 0.26f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val borderColor = when {
        isFocused -> Color.White
        isAccent -> CineAccentRed.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.20f)
    }
    val contentColor = Color.White

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .graphicsLayer {
                val s = if (isFocused) 1.05f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .focusProperties {
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun configureNonFocusableTrailerWebView(
    view: View,
    onRendererGone: () -> Unit
) {
    runCatching {
        view.isFocusable = false
        view.isFocusableInTouchMode = false
        view.isClickable = false
        view.isLongClickable = false
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        view.setOnKeyListener { _, _, _ -> false }
        if (view is WebView) {
            runCatching {
                view.settings.mediaPlaybackRequiresUserGesture = false
            }
            installTrailerWebViewCrashGuard(view, onRendererGone)
        }
        if (view.hasFocus()) {
            view.clearFocus()
        }
        if (view is ViewGroup) {
            view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            for (i in 0 until view.childCount) {
                configureNonFocusableTrailerWebView(view.getChildAt(i), onRendererGone)
            }
            view.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    if (child != null) configureNonFocusableTrailerWebView(child, onRendererGone)
                }

                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
        }
    }
}

private fun formatTrailerTime(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val hrs = total / 3600
    val mins = (total % 3600) / 60
    val secs = total % 60
    return if (hrs > 0) {
        "$hrs:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    } else {
        "$mins:${secs.toString().padStart(2, '0')}"
    }
}
