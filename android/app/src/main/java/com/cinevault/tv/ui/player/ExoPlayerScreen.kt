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

@OptIn(UnstableApi::class)
@Composable
fun ExoPlayerScreen(
    streamUrl: String,
    title: String,
    subtitle: String?,
    resumeTimeSeconds: Double?,
    nextEpisodeLabel: String?,
    externalSubtitles: List<SubtitleTrackItem>,
    onSaveProgress: (Double, Double) -> Unit,
    onPlayNextEpisode: (() -> Unit)?,
    onCloseWithError: (String?) -> Unit,
    isSeries: Boolean = false,
    seasonNumbers: List<Int> = emptyList(),
    currentSeason: Int = 1,
    currentEpisode: Int = 1,
    drawerSeason: Int = currentSeason,
    drawerEpisodes: List<EpisodeItem> = emptyList(),
    isLoadingDrawerEpisodes: Boolean = false,
    switchingEpisodeLabel: String? = null,
    onSelectDrawerSeason: ((Int) -> Unit)? = null,
    onSelectEpisode: ((EpisodeItem) -> Unit)? = null,
    availableSources: List<ParsedStream> = emptyList(),
    isLoadingSources: Boolean = false,
    onSelectSource: ((ParsedStream, Double) -> Unit)? = null,
    nextEpisodeStillUrl: String? = null,
    nextEpisodeOverview: String? = null,
    isLoadingExternalSubtitlesList: Boolean = false,
    onRefreshExternalSubtitles: (() -> Unit)? = null,
    initialShowControls: Boolean = true,
    onFirstFrameRendered: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val downloadManager = remember { CineVaultApplication.instance.downloadManager }
    val audioSettings = remember { CineVaultApplication.instance.audioSettingsStore }
    val subtitleSettings = remember { CineVaultApplication.instance.subtitleSettingsStore }
    val audioDecoderMode by audioSettings.decoderMode.collectAsState()
    val audioPassthroughEnabled by audioSettings.passthroughEnabled.collectAsState()
    val libassEnabled by subtitleSettings.libassEnabled.collectAsState()
    val libassRenderMode by subtitleSettings.renderMode.collectAsState()
    val preferredSubLanguages by subtitleSettings.preferredLanguages.collectAsState()
    val subtitlesOffByDefault by subtitleSettings.subtitlesOffByDefault.collectAsState()
    val onlyShowPreferredSubtitles by subtitleSettings.onlyShowPreferredLanguages.collectAsState()
    val subtitleStyleConfig by subtitleSettings.styleConfig.collectAsState()

    var reloadSeed by remember(streamUrl, subtitle) { mutableIntStateOf(0) }
    var timeoutRetryCount by remember(streamUrl, subtitle) { mutableIntStateOf(0) }
    var stallRetryStage by remember(streamUrl, subtitle) { mutableIntStateOf(0) }
    var sessionPassthroughOverride by remember(streamUrl, subtitle) { mutableStateOf<Boolean?>(null) }
    var sessionDecoderOverride by remember(streamUrl, subtitle) { mutableStateOf<AudioDecoderMode?>(null) }
    var sessionDisableLibass by remember(streamUrl, subtitle) { mutableStateOf(false) }
    var sessionPreferSafeAudio by remember(streamUrl, subtitle) { mutableStateOf(false) }
    var pendingRecoveryBanner by remember(streamUrl, subtitle) { mutableStateOf<String?>(null) }
    var pendingStartPosMs by remember(streamUrl, subtitle) { mutableStateOf<Long?>(null) }
    var pendingPlayWhenReady by remember(streamUrl, subtitle) { mutableStateOf(true) }
    var pendingPlaybackSpeed by remember(streamUrl, subtitle) { mutableFloatStateOf(1.0f) }
    var pendingExternalSub by remember(streamUrl, subtitle) { mutableStateOf<SubtitleTrackItem?>(null) }

    val previousEngineRef = remember { arrayOfNulls<CineVaultExoEngine>(1) }
    val playerViewRef = remember { arrayOfNulls<PlayerView>(1) }
    var mountedAssHandler by remember { mutableStateOf<Any?>(null) }

    fun detachPlayerView(view: PlayerView?, expectedPlayer: Any? = null) {
        view ?: return
        if (expectedPlayer == null || view.player === expectedPlayer) {
            view.player = null
        }
        view.overlayFrameLayout?.let { overlay ->
            for (i in overlay.childCount - 1 downTo 0) {
                if (overlay.getChildAt(i).tag == "cinevault_libass_overlay") {
                    overlay.removeViewAt(i)
                }
            }
        }
        mountedAssHandler = null
    }

    val effectiveDecoderMode = sessionDecoderOverride ?: audioDecoderMode
    val effectivePassthrough = sessionPassthroughOverride ?: audioPassthroughEnabled
    val effectiveLibass = libassEnabled && !sessionDisableLibass

    val engine = remember(streamUrl, subtitle, reloadSeed) {
        previousEngineRef[0]?.let { prev ->
            prev.release()
            detachPlayerView(playerViewRef[0], prev.exoPlayer)
            previousEngineRef[0] = null
        }
        CineVaultExoEngine(
            context = context,
            downloadManager = downloadManager,
            streamUrl = streamUrl,
            title = title,
            subtitle = subtitle,
            resumeTimeSeconds = resumeTimeSeconds,
            hasNextEpisode = onPlayNextEpisode != null && nextEpisodeLabel != null,
            initialExternalSubtitles = externalSubtitles,
            onSaveProgress = onSaveProgress,
            onPlayNextEpisode = onPlayNextEpisode,
            onError = { errMsg -> onCloseWithError(errMsg) },
            audioDecoderMode = effectiveDecoderMode,
            audioPassthroughEnabled = effectivePassthrough,
            libassEnabled = effectiveLibass,
            libassRenderMode = libassRenderMode,
            initialStartPositionMs = pendingStartPosMs,
            initialPlayWhenReady = pendingPlayWhenReady,
            initialPlaybackSpeed = pendingPlaybackSpeed,
            initialSelectedExternalSubtitle = pendingExternalSub,
            preferredSubtitleLanguages = subtitleSettings.preferredLanguages.value,
            subtitlesOffByDefault = subtitleSettings.subtitlesOffByDefault.value,
            initialShowControls = initialShowControls,
            preferSafeStereoAudio = sessionPreferSafeAudio,
            autoPrepare = false,
            onTimeoutError = { errMsg ->
                if (timeoutRetryCount < 1) {
                    timeoutRetryCount += 1
                    val current = previousEngineRef[0]
                    if (current != null) {
                        pendingStartPosMs = current.currentPositionMs()
                        pendingPlayWhenReady = current.shouldResumePlaying()
                        pendingPlaybackSpeed = current.playbackSpeed.value
                        pendingExternalSub = current.currentExternalSubtitle()
                        current.release()
                        detachPlayerView(playerViewRef[0], current.exoPlayer)
                    }
                    reloadSeed += 1
                } else {
                    onCloseWithError(errMsg)
                }
            },
            onPlaybackStalled = {
                val current = previousEngineRef[0]
                if (current != null) {
                    when (stallRetryStage) {
                        0 -> {
                            val wasPassthrough = current.audioPassthroughEnabled
                            stallRetryStage = 1
                            sessionPassthroughOverride = false
                            sessionPreferSafeAudio = true
                            pendingStartPosMs = current.currentPositionMs()
                            pendingPlayWhenReady = current.shouldResumePlaying()
                            pendingPlaybackSpeed = current.playbackSpeed.value
                            pendingExternalSub = current.currentExternalSubtitle()
                            pendingRecoveryBanner = if (wasPassthrough) {
                                "Audio passthrough stalled · Switched to PCM"
                            } else {
                                "Reinitializing video surface…"
                            }
                            current.release()
                            detachPlayerView(playerViewRef[0], current.exoPlayer)
                            reloadSeed += 1
                        }
                        1 -> {
                            stallRetryStage = 2
                            sessionPassthroughOverride = false
                            sessionDecoderOverride = AudioDecoderMode.SOFTWARE_FIRST
                            sessionDisableLibass = true
                            sessionPreferSafeAudio = true
                            pendingStartPosMs = current.currentPositionMs()
                            pendingPlayWhenReady = current.shouldResumePlaying()
                            pendingPlaybackSpeed = current.playbackSpeed.value
                            pendingExternalSub = current.currentExternalSubtitle()
                            pendingRecoveryBanner = "Retrying with software audio decoder"
                            current.release()
                            detachPlayerView(playerViewRef[0], current.exoPlayer)
                            reloadSeed += 1
                        }
                        else -> {
                            current.showControlsTemporarily(keepVisibleIfPaused = true)
                            current.showStatusBanner("Playback stalled at 0:00 · Try another source")
                        }
                    }
                }
            }
        ).also { created ->
            previousEngineRef[0] = created
        }
    }

    var showTrackPicker by remember { mutableStateOf(false) }
    var trackPickerInitialTab by remember { mutableIntStateOf(0) }
    var showEpisodePicker by remember { mutableStateOf(false) }
    var showSourcePicker by remember { mutableStateOf(false) }
    val canOpenEpisodePicker = isSeries && onSelectEpisode != null && (seasonNumbers.isNotEmpty() || drawerEpisodes.isNotEmpty())
    val canOpenSourcePicker = onSelectSource != null && (availableSources.isNotEmpty() || isLoadingSources)

    fun reloadWithAudioSettings(newMode: AudioDecoderMode, newPassthrough: Boolean) {
        if (newMode == engine.audioDecoderMode && newPassthrough == engine.audioPassthroughEnabled) {
            engine.retryAudioPlayback()
            showTrackPicker = false
            return
        }
        pendingStartPosMs = engine.currentPositionMs()
        pendingPlayWhenReady = engine.shouldResumePlaying()
        pendingPlaybackSpeed = engine.playbackSpeed.value
        pendingExternalSub = engine.currentExternalSubtitle()
        sessionDecoderOverride = newMode
        sessionPassthroughOverride = newPassthrough
        audioSettings.setDecoderMode(newMode)
        audioSettings.setPassthroughEnabled(newPassthrough)
        showTrackPicker = false
        engine.release()
        detachPlayerView(playerViewRef[0], engine.exoPlayer)
        reloadSeed += 1
    }
    var isRootFocused by remember { mutableStateOf(false) }
    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val upNextPlayFocusRequester = remember { FocusRequester() }
    val audioSubsFocusRequester = remember { FocusRequester() }
    val episodesFocusRequester = remember { FocusRequester() }
    val sourcesFocusRequester = remember { FocusRequester() }

    // Keep screen awake & hide system bars during playback
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(engine) {
        onDispose {
            engine.release()
            detachPlayerView(playerViewRef[0], engine.exoPlayer)
            if (previousEngineRef[0] === engine) {
                previousEngineRef[0] = null
            }
        }
    }

    LaunchedEffect(externalSubtitles) {
        engine.updateExternalSubtitles(externalSubtitles)
    }

    val isPlaying by engine.isPlaying.collectAsState()
    val isBuffering by engine.isBuffering.collectAsState()
    val hasRenderedFirstFrame by engine.hasRenderedFirstFrame.collectAsState()
    val currentTime by engine.currentTimeSeconds.collectAsState()
    val duration by engine.durationSeconds.collectAsState()
    val showControls by engine.showControls.collectAsState()
    val isZoomedFill by engine.isZoomedFill.collectAsState()
    val playbackSpeed by engine.playbackSpeed.collectAsState()
    val hasSelectedSubtitle by engine.hasSelectedSubtitle.collectAsState()
    val skipFlash by engine.skipFlashDirection.collectAsState()
    val skipFlashSeconds by engine.skipFlashSeconds.collectAsState()
    val statusBanner by engine.statusBannerText.collectAsState()
    val shouldShowSkipIntro by engine.shouldShowSkipIntro.collectAsState()
    val nextEpCountdown by engine.nextEpisodeCountdown.collectAsState()
    val nextEpCountdownTotal by engine.nextEpisodeCountdownTotal.collectAsState()
    val nextEpCancelled by engine.nextEpisodeCancelled.collectAsState()
    val audioPlaybackError by engine.audioPlaybackError.collectAsState()
    val showUpNextCard = nextEpCountdown != null &&
        nextEpisodeLabel != null &&
        !nextEpCancelled &&
        !showEpisodePicker &&
        !showTrackPicker &&
        !showSourcePicker &&
        audioPlaybackError == null

    LaunchedEffect(engine) {
        val recovery = pendingRecoveryBanner
        if (recovery != null) {
            pendingRecoveryBanner = null
            engine.showStatusBanner(recovery)
        } else if (reloadSeed > 0) {
            val ptLabel = if (engine.audioPassthroughEnabled) "Passthrough On" else "PCM"
            engine.showStatusBanner("Audio: ${engine.audioDecoderMode.shortLabel} · $ptLabel")
        }
    }

    LaunchedEffect(hasRenderedFirstFrame, audioPlaybackError != null) {
        if (hasRenderedFirstFrame || audioPlaybackError != null) {
            onFirstFrameRendered?.invoke()
        }
    }

    LaunchedEffect(isBuffering, isPlaying, hasRenderedFirstFrame) {
        if (!hasRenderedFirstFrame && !isBuffering && isPlaying) {
            delay(900L)
            onFirstFrameRendered?.invoke()
        }
    }

    LaunchedEffect(showControls, showTrackPicker, showEpisodePicker, showSourcePicker, audioPlaybackError != null) {
        if (audioPlaybackError != null || showTrackPicker || showEpisodePicker || showSourcePicker) return@LaunchedEffect
        if (showControls) {
            runCatching { playPauseFocusRequester.requestFocus() }
        } else {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(showUpNextCard, showControls) {
        if (showUpNextCard && !showControls) {
            withFrameNanos { }
            runCatching { upNextPlayFocusRequester.requestFocus() }
        }
    }

    BackHandler {
        when {
            showSourcePicker -> {
                showSourcePicker = false
                engine.showControlsTemporarily()
                runCatching { sourcesFocusRequester.requestFocus() }
            }
            showEpisodePicker -> {
                showEpisodePicker = false
                engine.showControlsTemporarily()
                runCatching { episodesFocusRequester.requestFocus() }
            }
            showTrackPicker -> showTrackPicker = false
            audioPlaybackError != null -> {
                if (engine.canDismissAudioError()) {
                    engine.dismissAudioError()
                } else {
                    onCloseWithError(null)
                }
            }
            showControls -> engine.setControlsVisible(false)
            else -> onCloseWithError(null)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val keyCode = event.nativeKeyEvent.keyCode

                if (showSourcePicker) {
                    if (keyCode == AndroidKeyEvent.KEYCODE_BACK) {
                        showSourcePicker = false
                        engine.showControlsTemporarily()
                        runCatching { sourcesFocusRequester.requestFocus() }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                if (showEpisodePicker) {
                    if (keyCode == AndroidKeyEvent.KEYCODE_BACK) {
                        showEpisodePicker = false
                        engine.showControlsTemporarily()
                        runCatching { episodesFocusRequester.requestFocus() }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                if (showTrackPicker) {
                    if (keyCode == AndroidKeyEvent.KEYCODE_BACK) {
                        showTrackPicker = false
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                if (audioPlaybackError != null) {
                    return@onPreviewKeyEvent false
                }

                when (keyCode) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    AndroidKeyEvent.KEYCODE_SPACE -> {
                        engine.togglePlayPause()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        engine.play()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        engine.pause()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        engine.skipBy(10.0, showFlash = true)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        engine.skipBy(-10.0, showFlash = true)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_CAPTIONS -> {
                        engine.showControlsTemporarily(keepVisibleIfPaused = true)
                        trackPickerInitialTab = 0
                        showTrackPicker = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> {
                        engine.showControlsTemporarily(keepVisibleIfPaused = true)
                        trackPickerInitialTab = 1
                        showTrackPicker = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showControls && isRootFocused) {
                            engine.skipBy(-10.0, showFlash = true)
                            true
                        } else {
                            engine.resetAutoHideTimerIfNeeded()
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showControls && isRootFocused) {
                            engine.skipBy(10.0, showFlash = true)
                            true
                        } else {
                            engine.resetAutoHideTimerIfNeeded()
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_UP,
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!showControls && isRootFocused) {
                            engine.showControlsTemporarily()
                            true
                        } else {
                            engine.resetAutoHideTimerIfNeeded()
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER -> {
                        if (!showControls && isRootFocused) {
                            engine.togglePlayPause()
                            true
                        } else {
                            engine.resetAutoHideTimerIfNeeded()
                            false
                        }
                    }
                    else -> false
                }
            }
            .onFocusChanged { isRootFocused = it.isFocused }
            .focusRequester(rootFocusRequester)
            .focusable()
    ) {
        // Native Media3 ExoPlayer Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    playerViewRef[0] = this
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    isClickable = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setKeepContentOnPlayerReset(false)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    subtitleView?.let { subView ->
                        subView.setStyle(subtitleStyleConfig.toCaptionStyleCompat())
                        subView.setFractionalTextSize(
                            SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * (subtitleStyleConfig.fontSizePercent / 100f)
                        )
                        subView.setBottomPaddingFraction(0.02f)
                    }
                    player = engine.exoPlayer
                    post { engine.startPlayback() }
                }
            },
            update = { view ->
                playerViewRef[0] = view
                if (view.player !== engine.exoPlayer) {
                    view.player = engine.exoPlayer
                }
                view.post { engine.startPlayback() }
                val currentOverlayTag = "cinevault_libass_overlay"
                if (mountedAssHandler !== engine.assHandler) {
                    view.overlayFrameLayout?.let { overlay ->
                        for (i in overlay.childCount - 1 downTo 0) {
                            if (overlay.getChildAt(i).tag == currentOverlayTag) {
                                overlay.removeViewAt(i)
                            }
                        }
                        if (engine.usesLibassOverlay) {
                            engine.assHandler?.let { handler ->
                                val assView = AssMediaBridge.createSubtitleView(view.context, handler)
                                if (assView != null) {
                                    assView.tag = currentOverlayTag
                                    assView.isClickable = false
                                    assView.isFocusable = false
                                    overlay.addView(
                                        assView,
                                        ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            }
                        }
                    }
                    mountedAssHandler = engine.assHandler
                }
                view.resizeMode = if (isZoomedFill) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                val density = view.resources.displayMetrics.density
                val viewportHeightPx = view.height.takeIf { it > 0 }
                    ?: view.resources.displayMetrics.heightPixels

                // Apply custom subtitle appearance, size, and vertical position (lower <-> upper)
                view.subtitleView?.let { subView ->
                    subView.setStyle(subtitleStyleConfig.toCaptionStyleCompat())
                    subView.setFractionalTextSize(
                        SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * (subtitleStyleConfig.fontSizePercent / 100f)
                    )
                    subView.setBottomPaddingFraction(0.02f)
                    val sidePadPx = (16 * density).toInt()
                    val userBottomPx = ((subtitleStyleConfig.verticalPositionPercent
                        .coerceIn(
                            SubtitleStyleConfig.MIN_VERTICAL_POSITION_PERCENT,
                            SubtitleStyleConfig.MAX_VERTICAL_POSITION_PERCENT
                        ) / 100f) * viewportHeightPx).toInt()
                    val controlsMinBottomPx = if (showControls) {
                        (155 * density).toInt()
                    } else {
                        0
                    }
                    val effectiveBottomPx = maxOf(userBottomPx, controlsMinBottomPx)
                    subView.setPadding(sidePadPx, 0, sidePadPx, effectiveBottomPx)
                }

                // Scale & offset libass overlay when customized
                engine.assHandler?.let { handler ->
                    AssMediaBridge.applyFontScale(handler, subtitleStyleConfig.fontSizePercent / 100f)
                }
                view.overlayFrameLayout?.findViewWithTag<View>(currentOverlayTag)?.let { assView ->
                    val posDelta = subtitleStyleConfig.verticalPositionPercent -
                        SubtitleStyleConfig.DEFAULT_VERTICAL_POSITION_PERCENT
                    assView.translationY = if (posDelta == 0) {
                        0f
                    } else {
                        -(posDelta / 100f) * viewportHeightPx * 0.85f
                    }
                }
            },
            onReset = { view ->
                detachPlayerView(view)
            },
            onRelease = { view ->
                detachPlayerView(view)
                if (playerViewRef[0] === view) {
                    playerViewRef[0] = null
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Interactive gesture & mouse surface:
        // - Mouse hover/move: reveals HUD and resets auto-hide timer
        // - Mouse scroll wheel: scroll up = seek forward (+10s), scroll down = seek backward (-10s)
        // - Tap/Click: single click toggles controls visibility
        // - Double-tap/Double-click: left third rewinds 10s, right third fast-forwards 10s, center toggles play/pause
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(engine) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Move -> {
                                    engine.showControlsTemporarily()
                                }
                                PointerEventType.Scroll -> {
                                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (delta < -0.1f) {
                                        engine.skipBy(10.0, showFlash = true)
                                    } else if (delta > 0.1f) {
                                        engine.skipBy(-10.0, showFlash = true)
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(engine) {
                    detectTapGestures(
                        onTap = {
                            if (showControls) {
                                engine.setControlsVisible(false)
                            } else {
                                engine.showControlsTemporarily()
                            }
                        },
                        onDoubleTap = { offset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val relX = offset.x / width
                            when {
                                relX < 0.35f -> engine.skipBy(-10.0, showFlash = true)
                                relX > 0.65f -> engine.skipBy(10.0, showFlash = true)
                                else -> engine.togglePlayPause()
                            }
                        }
                    )
                }
        )

        // Buffering Indicator when HUD is hidden
        if (isBuffering && !showControls) {
            CircularProgressIndicator(
                color = CineAccentRed,
                strokeWidth = 4.dp,
                modifier = Modifier
                    .size(56.dp)
                    .align(Alignment.Center)
            )
        }

        // Skip Flash HUD (cumulative -10s / +10s)
        AnimatedVisibility(
            visible = skipFlash != 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (skipFlash < 0) {
                    val rewindLabel = if (skipFlashSeconds < 0) "${skipFlashSeconds}s" else "-10s"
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
                    val forwardLabel = if (skipFlashSeconds > 0) "+${skipFlashSeconds}s" else "+10s"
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

        // Status Toast Banner (e.g. Zoom mode, Track switched, Resumed)
        AnimatedVisibility(
            visible = statusBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 32.dp)
        ) {
            statusBanner?.let { banner ->
                Text(
                    text = banner,
                    color = CineTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CineObsidian.copy(alpha = 0.86f))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // Netflix-style Android TV Player Controls Overlay
        AnimatedVisibility(
            visible = showControls && !showTrackPicker && !showEpisodePicker && !showSourcePicker && audioPlaybackError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(engine) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Move -> {
                                        engine.resetAutoHideTimerIfNeeded()
                                    }
                                    PointerEventType.Scroll -> {
                                        val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                        if (delta < -0.1f) {
                                            engine.skipBy(10.0, showFlash = true)
                                        } else if (delta > 0.1f) {
                                            engine.skipBy(-10.0, showFlash = true)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(engine) {
                        detectTapGestures(
                            onTap = {
                                engine.setControlsVisible(false)
                            },
                            onDoubleTap = { offset ->
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                val relX = offset.x / width
                                when {
                                    relX < 0.35f -> engine.skipBy(-10.0, showFlash = true)
                                    relX > 0.65f -> engine.skipBy(10.0, showFlash = true)
                                    else -> engine.togglePlayPause()
                                }
                            }
                        )
                    }
            ) {
                val isCompact = false
                val hPad = 48.dp
                val vPad = 26.dp
                val netflixHeader = remember(title, subtitle, isSeries, currentSeason, currentEpisode) {
                    formatNetflixHeaderTitle(title, subtitle, isSeries, currentSeason, currentEpisode)
                }

                // Subtle full-frame dim + top/bottom scrim gradients like Netflix
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.72f),
                                    0.22f to Color.Black.copy(alpha = 0.28f),
                                    0.55f to Color.Black.copy(alpha = 0.30f),
                                    1.0f to Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                )

                // Top Header Bar: utility icon(s) left, centered title, Close X right
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = hPad, vertical = vPad)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        NetflixTransportIconButton(
                            icon = Icons.Default.AspectRatio,
                            contentDescription = if (isZoomedFill) "Zoom: Fill" else "Zoom: Fit",
                            size = if (isCompact) 38.dp else 44.dp,
                            iconSize = if (isCompact) 22.dp else 24.dp,
                            tint = if (isZoomedFill) CineAccentRed else Color.White,
                            onClick = { engine.toggleZoomFill() }
                        )
                    }

                    Text(
                        text = netflixHeader,
                        color = Color.White,
                        fontSize = if (isCompact) 14.sp else 16.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 112.dp)
                            .widthIn(max = 520.dp)
                    )

                    NetflixTransportIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Close Player",
                        size = if (isCompact) 40.dp else 46.dp,
                        iconSize = if (isCompact) 26.dp else 28.dp,
                        onClick = { onCloseWithError(null) },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }

                // Center Transport Buttons: -10s | Play/Pause | +10s (open white Netflix glyphs)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 40.dp else 88.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    NetflixTransportIconButton(
                        icon = Icons.Default.Replay10,
                        contentDescription = "Rewind 10 seconds",
                        size = if (isCompact) 54.dp else 64.dp,
                        iconSize = if (isCompact) 40.dp else 46.dp,
                        onClick = { engine.skipBy(-10.0, showFlash = true) }
                    )

                    PlayPauseHeroButton(
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        buttonSize = if (isCompact) 72.dp else 88.dp,
                        focusRequester = playPauseFocusRequester,
                        onClick = { engine.togglePlayPause() }
                    )

                    NetflixTransportIconButton(
                        icon = Icons.Default.Forward10,
                        contentDescription = "Forward 10 seconds",
                        size = if (isCompact) 54.dp else 64.dp,
                        iconSize = if (isCompact) 40.dp else 46.dp,
                        onClick = { engine.skipBy(10.0, showFlash = true) }
                    )
                }

                // Bottom Red Scrubber + Remaining Time + Centered Netflix Action Strip (no Lock)
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = hPad, vertical = vPad)
                ) {
                    TVSeekBarSection(
                        currentTime = currentTime,
                        duration = duration,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        isCompact = isCompact,
                        onSeekDelta = { delta -> engine.skipBy(delta, showFlash = false) },
                        onSeekToSeconds = { sec -> engine.seekToSeconds(sec, revealControls = true) },
                        onUserInteraction = { engine.resetAutoHideTimerIfNeeded() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 28.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "action_speed") {
                            NetflixActionButton(
                                text = "Speed (${formatPlaybackSpeed(playbackSpeed)})",
                                icon = Icons.Default.Speed,
                                isHighlighted = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f,
                                isCompact = isCompact,
                                onClick = { engine.cyclePlaybackSpeed() }
                            )
                        }

                        if (canOpenSourcePicker) {
                            item(key = "action_sources") {
                                NetflixActionButton(
                                    text = "Sources",
                                    icon = Icons.Default.Layers,
                                    isCompact = isCompact,
                                    onClick = { showSourcePicker = true },
                                    modifier = Modifier.focusRequester(sourcesFocusRequester)
                                )
                            }
                        }

                        if (canOpenEpisodePicker) {
                            item(key = "action_episodes") {
                                NetflixActionButton(
                                    text = "Episodes",
                                    icon = Icons.Default.VideoLibrary,
                                    isCompact = isCompact,
                                    onClick = {
                                        onSelectDrawerSeason?.invoke(currentSeason)
                                        showEpisodePicker = true
                                    },
                                    modifier = Modifier.focusRequester(episodesFocusRequester)
                                )
                            }
                        }

                        item(key = "action_audio_subs") {
                            NetflixActionButton(
                                text = "Audio & Subtitles",
                                icon = Icons.Default.ClosedCaption,
                                isHighlighted = hasSelectedSubtitle,
                                isCompact = isCompact,
                                onClick = {
                                    trackPickerInitialTab = 0
                                    showTrackPicker = true
                                },
                                modifier = Modifier.focusRequester(audioSubsFocusRequester)
                            )
                        }

                        if (onPlayNextEpisode != null && nextEpisodeLabel != null) {
                            item(key = "action_next_ep") {
                                NetflixActionButton(
                                    text = "Next Episode",
                                    icon = Icons.Default.SkipNext,
                                    isCompact = isCompact,
                                    onClick = { engine.triggerNextEpisodeNow() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Skip Intro & Up Next Credits Floating Action Prompts
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 42.dp,
                    bottom = if (showControls) 124.dp else 28.dp
                )
        ) {
            AnimatedVisibility(
                visible = shouldShowSkipIntro,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180))
            ) {
                CineTVButton(
                    text = "Skip Intro",
                    icon = Icons.Default.SkipNext,
                    isPrimary = true,
                    onClick = { engine.skipIntro() }
                )
            }

            AnimatedVisibility(
                visible = showUpNextCard,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(180))
            ) {
                UpNextTVCard(
                    label = nextEpisodeLabel ?: "",
                    stillUrl = nextEpisodeStillUrl,
                    overview = nextEpisodeOverview,
                    countdown = nextEpCountdown ?: 0,
                    totalCountdown = nextEpCountdownTotal,
                    isCompact = false,
                    playNowFocusRequester = upNextPlayFocusRequester,
                    onPlayNow = { engine.triggerNextEpisodeNow() },
                    onCancel = {
                        engine.cancelNextEpisodeAutoPlay()
                        if (!showControls) {
                            runCatching { rootFocusRequester.requestFocus() }
                        }
                    }
                )
            }
        }

        // Loading indicator while switching episodes from the in-player drawer
        if (!switchingEpisodeLabel.isNullOrBlank()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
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
                        text = switchingEpisodeLabel,
                        color = CineTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Audio Playback Error Recovery Overlay
        audioPlaybackError?.let { audioErr ->
            if (!showTrackPicker && !showEpisodePicker && !showSourcePicker) {
                AudioPlaybackErrorOverlay(
                    error = audioErr,
                    currentTimeSeconds = currentTime,
                    currentDecoderMode = audioDecoderMode,
                    passthroughEnabled = audioPassthroughEnabled,
                    canDismiss = engine.canDismissAudioError(),
                    onSwitchDecoderMode = { mode ->
                        reloadWithAudioSettings(mode, audioPassthroughEnabled)
                    },
                    onDisablePassthrough = {
                        reloadWithAudioSettings(audioDecoderMode, false)
                    },
                    onPickAnotherTrack = {
                        trackPickerInitialTab = 1
                        showTrackPicker = true
                    },
                    onRetry = { engine.retryAudioPlayback() },
                    onDismissOrClose = {
                        if (engine.canDismissAudioError()) {
                            engine.dismissAudioError()
                        } else {
                            onCloseWithError(null)
                        }
                    }
                )
            }
        }

        // Audio Track & Subtitle Language Switcher Dialog (Side Sheet / Modal)
        if (showTrackPicker) {
            AudioSubtitleSwitcherDialog(
                engine = engine,
                initialTab = trackPickerInitialTab,
                currentDecoderMode = audioDecoderMode,
                subtitleSettings = subtitleSettings,
                subtitleStyleConfig = subtitleStyleConfig,
                preferredSubLanguages = preferredSubLanguages,
                subtitlesOffByDefault = subtitlesOffByDefault,
                onlyShowPreferredSubtitles = onlyShowPreferredSubtitles,
                isLoadingExternalSubtitlesList = isLoadingExternalSubtitlesList,
                onRefreshExternalSubtitles = onRefreshExternalSubtitles,
                onSelectDecoderMode = { mode ->
                    reloadWithAudioSettings(mode, audioPassthroughEnabled)
                },
                onDismiss = {
                    showTrackPicker = false
                    if (engine.audioPlaybackError.value == null) {
                        engine.showControlsTemporarily()
                        runCatching { audioSubsFocusRequester.requestFocus() }
                    }
                }
            )
        }

        // In-player Episodes & Seasons Drawer
        if (showEpisodePicker && canOpenEpisodePicker) {
            EpisodesDrawerDialog(
                seriesTitle = title,
                seasonNumbers = seasonNumbers.ifEmpty { listOf(maxOf(1, currentSeason)) },
                currentSeason = currentSeason,
                currentEpisode = currentEpisode,
                browsingSeason = drawerSeason,
                episodes = drawerEpisodes,
                isLoading = isLoadingDrawerEpisodes,
                onSelectSeason = { season -> onSelectDrawerSeason?.invoke(season) },
                onSelectEpisode = { episode ->
                    showEpisodePicker = false
                    if (episode.seasonNumber != currentSeason || episode.episodeNumber != currentEpisode) {
                        onSelectEpisode?.invoke(episode)
                    } else {
                        engine.showControlsTemporarily()
                        runCatching { episodesFocusRequester.requestFocus() }
                    }
                },
                onDismiss = {
                    showEpisodePicker = false
                    engine.showControlsTemporarily()
                    runCatching { episodesFocusRequester.requestFocus() }
                }
            )
        }

        // In-player Video Sources Drawer
        if (showSourcePicker && canOpenSourcePicker) {
            SourcesDrawerDialog(
                title = title,
                sources = availableSources,
                activeSourceUrl = streamUrl,
                isLoading = isLoadingSources,
                onSelectSource = { selected ->
                    showSourcePicker = false
                    val posSeconds = engine.currentPositionMs() / 1000.0
                    if (selected.url != null && selected.url != streamUrl) {
                        onSelectSource?.invoke(selected, posSeconds)
                    } else {
                        engine.showControlsTemporarily()
                        runCatching { sourcesFocusRequester.requestFocus() }
                    }
                },
                onDismiss = {
                    showSourcePicker = false
                    engine.showControlsTemporarily()
                    runCatching { sourcesFocusRequester.requestFocus() }
                }
            )
        }
    }
}

internal fun formatNetflixHeaderTitle(
    title: String,
    subtitle: String?,
    isSeries: Boolean,
    currentSeason: Int,
    currentEpisode: Int
): String {
    if (isSeries && !subtitle.isNullOrBlank()) {
        val epName = subtitle.substringAfter(" · ", missingDelimiterValue = "").trim()
        return if (epName.isNotEmpty()) {
            "S$currentSeason:E$currentEpisode \u201C$epName\u201D"
        } else {
            "$title \u00B7 $subtitle"
        }
    }
    return if (!subtitle.isNullOrBlank()) "$title ($subtitle)" else title
}
