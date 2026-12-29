package com.cinevault.tv.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.network.FailedAddonInfo
import com.cinevault.tv.player.AssMediaBridge
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.ExoBufferConfig
import com.cinevault.tv.player.HdrToSdrMode
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.formatNetworkSpeed
import com.cinevault.tv.player.formatPlaybackSpeed
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineTVButton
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class, ExperimentalComposeUiApi::class)
@Composable
fun ExoPlayerScreen(
    streamUrl: String,
    title: String,
    subtitle: String?,
    resumeTimeSeconds: Double?,
    nextEpisodeLabel: String?,
    externalSubtitles: List<SubtitleTrackItem>,
    subtitleOffsetMs: Long = 0L,
    onSubtitleOffsetChange: ((Long) -> Unit)? = null,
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
    pendingAddonCount: Int = 0,
    failedAddons: List<FailedAddonInfo> = emptyList(),
    excludedBySettingsCount: Int = 0,
    bypassSourceFilters: Boolean = false,
    onShowAllSources: (() -> Unit)? = null,
    onRetryFailedAddons: (() -> Unit)? = null,
    onSelectSource: ((ParsedStream, Double) -> Unit)? = null,
    nextEpisodeStillUrl: String? = null,
    nextEpisodeOverview: String? = null,
    isLoadingExternalSubtitlesList: Boolean = false,
    onRefreshExternalSubtitles: (() -> Unit)? = null,
    initialShowControls: Boolean = true,
    onFirstFrameRendered: (() -> Unit)? = null,
    backdropUrl: String? = null,
    logoUrl: String? = null,
    synopsis: String? = null,
    introStartSeconds: Double? = null,
    introEndSeconds: Double? = null,
    recapStartSeconds: Double? = null,
    recapEndSeconds: Double? = null,
    requestHeaders: Map<String, String> = emptyMap(),
    isRouteActive: Boolean = true,
    showInitialCurtain: Boolean = true,
    onPlaybackFailedAt: ((Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val streamDataSourceManager = remember { CineVaultApplication.instance.streamDataSourceManager }
    val audioSettings = remember { CineVaultApplication.instance.audioSettingsStore }
    val videoSettings = remember { CineVaultApplication.instance.videoSettingsStore }
    val subtitleSettings = remember { CineVaultApplication.instance.subtitleSettingsStore }
    val speedMeterSettings = remember { CineVaultApplication.instance.speedMeterSettingsStore }
    val playbackCacheSettings = remember { CineVaultApplication.instance.playbackCacheSettingsStore }
    val audioDecoderMode by audioSettings.decoderMode.collectAsState()
    val audioPassthroughEnabled by audioSettings.passthroughEnabled.collectAsState()
    val hdrToSdrMode by videoSettings.hdrToSdrMode.collectAsState()
    val libassEnabled by subtitleSettings.libassEnabled.collectAsState()
    val libassRenderMode by subtitleSettings.renderMode.collectAsState()
    val preferredSubLanguages by subtitleSettings.preferredLanguages.collectAsState()
    val subtitlesOffByDefault by subtitleSettings.subtitlesOffByDefault.collectAsState()
    val onlyShowPreferredSubtitles by subtitleSettings.onlyShowPreferredLanguages.collectAsState()
    val subtitleStyleConfig by subtitleSettings.styleConfig.collectAsState()
    val speedMeterEnabled by speedMeterSettings.enabled.collectAsState()
    val speedMeterSize by speedMeterSettings.size.collectAsState()
    val parallelConnections by playbackCacheSettings.parallelConnections.collectAsState()
    val rebufferCushion by playbackCacheSettings.rebufferCushion.collectAsState()
    var speedMeterText by remember { mutableStateOf("0 KB/s") }

    var reloadSeed by remember(streamUrl) { mutableIntStateOf(0) }
    var pendingReloadSeed by remember(streamUrl) { mutableStateOf<Int?>(null) }
    var restartInFlight by remember(streamUrl) { mutableStateOf(false) }
    var timeoutRetryCount by remember(streamUrl) { mutableIntStateOf(0) }
    var stallRetryStage by remember(streamUrl) { mutableIntStateOf(0) }
    var runtimeRetryStage by remember(streamUrl) { mutableIntStateOf(0) }
    var audioErrorRetryStage by remember(streamUrl) { mutableIntStateOf(0) }
    var containerRetryCount by remember(streamUrl) { mutableIntStateOf(0) }
    var sessionForcedMimeType by remember(streamUrl) { mutableStateOf<String?>(null) }
    var sessionStreamUrlOverride by remember(streamUrl) { mutableStateOf<String?>(null) }
    var sessionPassthroughOverride by remember(streamUrl) { mutableStateOf<Boolean?>(null) }
    var sessionDecoderOverride by remember(streamUrl) { mutableStateOf<AudioDecoderMode?>(null) }
    var sessionHdrToSdrOverride by remember(streamUrl) { mutableStateOf<HdrToSdrMode?>(null) }
    var sessionDisableVideoEffects by remember(streamUrl) { mutableStateOf(false) }
    var sessionDisableLibass by remember(streamUrl) { mutableStateOf(false) }
    var sessionPreferSafeAudio by remember(streamUrl) { mutableStateOf(false) }
    var sessionPreferSoftwareAudioCodec by remember(streamUrl) { mutableStateOf(false) }
    var sessionDisableAsyncMediaCodec by remember(streamUrl) { mutableStateOf(false) }
    var sessionBypassParallelRam by remember(streamUrl) { mutableStateOf(false) }
    var pendingRecoveryBanner by remember(streamUrl) { mutableStateOf<String?>(null) }
    var pendingStartPosMs by remember(streamUrl) { mutableStateOf<Long?>(null) }
    var pendingPlayWhenReady by remember(streamUrl) { mutableStateOf(true) }
    var pendingPlaybackSpeed by remember(streamUrl) { mutableFloatStateOf(1.0f) }
    var pendingExternalSub by remember(streamUrl) { mutableStateOf<SubtitleTrackItem?>(null) }
    var pendingCachedExternalSubId by remember(streamUrl) { mutableStateOf<String?>(null) }
    var pendingCachedExternalSubUri by remember(streamUrl) { mutableStateOf<String?>(null) }
    var pendingCachedExternalSubMime by remember(streamUrl) { mutableStateOf<String?>(null) }
    var currentSubtitleOffsetMs by remember(title, isSeries, currentSeason, currentEpisode) {
        mutableLongStateOf(subtitleOffsetMs)
    }
    LaunchedEffect(subtitleOffsetMs) {
        currentSubtitleOffsetMs = subtitleOffsetMs
    }

    val previousEngineRef = remember { arrayOfNulls<CineVaultExoEngine>(1) }
    val playerViewRef = remember { arrayOfNulls<PlayerView>(1) }
    var mountedAssHandler by remember { mutableStateOf<Any?>(null) }
    var lastAppliedLibassScale by remember { mutableFloatStateOf(-1f) }
    var lastAppliedSubtitleConfig by remember { mutableStateOf<SubtitleStyleConfig?>(null) }
    var lastAppliedControlsPadding by remember { mutableStateOf<Boolean?>(null) }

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
        lastAppliedLibassScale = -1f
    }

    fun applySubtitleStyle(
        subView: SubtitleView,
        config: SubtitleStyleConfig,
        controlsVisible: Boolean,
        density: Float
    ) {
        subView.setViewType(SubtitleView.VIEW_TYPE_CANVAS)
        subView.setApplyEmbeddedStyles(config.useEmbeddedStyles)
        subView.setApplyEmbeddedFontSizes(config.useEmbeddedStyles)
        subView.setStyle(config.toCaptionStyleCompat())
        val sizeScale = config.fontSizePercent.coerceIn(
            SubtitleStyleConfig.MIN_FONT_SIZE_PERCENT,
            SubtitleStyleConfig.MAX_FONT_SIZE_PERCENT
        ) / 100f
        subView.setFractionalTextSize(0.062f * sizeScale)
        val userBottomFraction = (config.verticalPositionPercent.coerceIn(
            SubtitleStyleConfig.MIN_VERTICAL_POSITION_PERCENT,
            SubtitleStyleConfig.MAX_VERTICAL_POSITION_PERCENT
        ) / 100f).coerceAtLeast(0.055f)
        val controlsMinFraction = if (controlsVisible) 0.27f else 0.055f
        subView.setBottomPaddingFraction(maxOf(userBottomFraction, controlsMinFraction))
        val sidePadDp = config.horizontalMarginDp.coerceIn(
            SubtitleStyleConfig.MIN_HORIZONTAL_MARGIN_DP,
            SubtitleStyleConfig.MAX_HORIZONTAL_MARGIN_DP
        )
        val sidePadPx = (sidePadDp * density).toInt()
        val topPadPx = (24 * density).toInt()
        subView.setPadding(sidePadPx, topPadPx, sidePadPx, 0)
    }

    fun requestEngineRestart(
        sourceEngine: CineVaultExoEngine?,
        banner: String? = null
    ) {
        if (restartInFlight || sourceEngine == null || sourceEngine.isEngineReleased) return
        restartInFlight = true
        pendingStartPosMs = sourceEngine.currentPositionMs()
        pendingPlayWhenReady = sourceEngine.shouldResumePlaying()
        pendingPlaybackSpeed = sourceEngine.playbackSpeed.value
        pendingExternalSub = sourceEngine.currentExternalSubtitle()
        val cachedSub = sourceEngine.currentCachedExternalSubtitle()
        pendingCachedExternalSubId = cachedSub?.first
        pendingCachedExternalSubUri = cachedSub?.second
        pendingCachedExternalSubMime = cachedSub?.third
        pendingRecoveryBanner = banner
        pendingReloadSeed = reloadSeed + 1
    }

    LaunchedEffect(pendingReloadSeed) {
        val nextSeed = pendingReloadSeed ?: return@LaunchedEffect
        pendingReloadSeed = null
        restartInFlight = false
        reloadSeed = nextSeed
    }

    val effectiveDecoderMode = sessionDecoderOverride ?: audioDecoderMode
    val effectivePassthrough = sessionPassthroughOverride ?: audioPassthroughEnabled
    val effectiveHdrToSdrMode = sessionHdrToSdrOverride ?: hdrToSdrMode
    val effectiveLibass = libassEnabled && !sessionDisableLibass

    val effectiveBufferConfig = remember(context, stallRetryStage, timeoutRetryCount, runtimeRetryStage, rebufferCushion) {
        val preferStability = stallRetryStage > 0 || timeoutRetryCount > 0 || runtimeRetryStage > 0
        ExoBufferConfig.forDevice(
            context = context,
            preferStabilityAfterStall = preferStability,
            rebufferCushionMs = rebufferCushion.durationMs
        )
    }

    val activePlaybackUrl = sessionStreamUrlOverride ?: streamUrl
    val parallelRamSession = remember(activePlaybackUrl, parallelConnections) {
        if (!parallelConnections.isParallelEnabled) {
            null
        } else {
            streamDataSourceManager.createParallelRamSession(
                streamUrl = activePlaybackUrl,
                requestHeaders = requestHeaders,
                parallelConnections = parallelConnections.count
            )
        }
    }

    DisposableEffect(parallelRamSession) {
        onDispose {
            parallelRamSession?.release()
        }
    }

    LaunchedEffect(sessionBypassParallelRam, parallelRamSession) {
        if (sessionBypassParallelRam) {
            parallelRamSession?.release()
        }
    }

    val latestOnPlaybackFailedAt by rememberUpdatedState(onPlaybackFailedAt)
    val latestResumeTimeSeconds by rememberUpdatedState(resumeTimeSeconds)

    fun reportErrorWithPosition(errMsg: String) {
        val current = previousEngineRef[0]
        if (current != null) {
            val posSec = current.currentPositionMs() / 1000.0
            val baselineSec = latestResumeTimeSeconds ?: 0.0
            if (posSec > 0.0 && (current.hasRenderedFirstFrame.value || posSec > baselineSec)) {
                latestOnPlaybackFailedAt?.invoke(posSec)
            }
        }
        onCloseWithError(errMsg)
    }

    val activeSourceSizeBytes = remember(availableSources, streamUrl) {
        availableSources.firstOrNull { it.url == streamUrl }?.sizeBytes?.takeIf { it > 0L } ?: 0L
    }

    val engine = remember(streamUrl, reloadSeed) {
        previousEngineRef[0]?.let { prev ->
            prev.release()
            detachPlayerView(playerViewRef[0], prev.exoPlayer)
            previousEngineRef[0] = null
        }
        CineVaultExoEngine(
            context = context,
            streamDataSourceManager = streamDataSourceManager,
            streamUrl = sessionStreamUrlOverride ?: streamUrl,
            title = title,
            subtitle = subtitle,
            resumeTimeSeconds = resumeTimeSeconds,
            hasNextEpisode = onPlayNextEpisode != null && nextEpisodeLabel != null,
            initialExternalSubtitles = externalSubtitles,
            onSaveProgress = onSaveProgress,
            onPlayNextEpisode = onPlayNextEpisode,
            onError = { errMsg -> reportErrorWithPosition(errMsg) },
            audioDecoderMode = effectiveDecoderMode,
            audioPassthroughEnabled = effectivePassthrough,
            hdrToSdrMode = effectiveHdrToSdrMode,
            disableVideoEffects = sessionDisableVideoEffects,
            libassEnabled = effectiveLibass,
            libassRenderMode = libassRenderMode,
            initialStartPositionMs = pendingStartPosMs,
            initialPlayWhenReady = pendingPlayWhenReady,
            initialPlaybackSpeed = pendingPlaybackSpeed,
            initialSelectedExternalSubtitle = pendingExternalSub,
            initialCachedExternalSubtitleId = pendingCachedExternalSubId,
            initialCachedExternalSubtitleUri = pendingCachedExternalSubUri,
            initialCachedExternalSubtitleMime = pendingCachedExternalSubMime,
            initialSubtitleOffsetMs = if (onSubtitleOffsetChange != null) subtitleOffsetMs else currentSubtitleOffsetMs,
            onSubtitleOffsetChanged = { newOffsetMs ->
                currentSubtitleOffsetMs = newOffsetMs
                onSubtitleOffsetChange?.invoke(newOffsetMs)
            },
            preferredSubtitleLanguages = subtitleSettings.preferredLanguages.value,
            subtitlesOffByDefault = subtitleSettings.subtitlesOffByDefault.value,
            initialShowControls = initialShowControls,
            preferSafeStereoAudio = sessionPreferSafeAudio,
            preferSoftwareAudioCodec = sessionPreferSoftwareAudioCodec,
            disableAsyncMediaCodec = sessionDisableAsyncMediaCodec,
            autoPrepare = false,
            bypassParallelRam = sessionBypassParallelRam || parallelRamSession == null,
            parallelRamSession = if (sessionBypassParallelRam) null else parallelRamSession,
            bufferConfig = effectiveBufferConfig,
            onTimeoutError = { errMsg ->
                if (timeoutRetryCount < 1 && !restartInFlight) {
                    timeoutRetryCount += 1
                    sessionBypassParallelRam = true
                    requestEngineRestart(
                        sourceEngine = previousEngineRef[0],
                        banner = "Retrying stream connection"
                    )
                } else {
                    reportErrorWithPosition(errMsg)
                }
            },
            onPlaybackStalled = {
                val current = previousEngineRef[0]
                if (current != null && !restartInFlight) {
                    when (stallRetryStage) {
                        0 -> {
                            val wasPassthrough = current.audioPassthroughEnabled
                            stallRetryStage = 1
                            sessionPassthroughOverride = false
                            sessionPreferSafeAudio = true
                            sessionBypassParallelRam = true
                            requestEngineRestart(
                                sourceEngine = current,
                                banner = if (wasPassthrough) {
                                    "Audio passthrough stalled · Switched to PCM"
                                } else {
                                    "Reinitializing video surface..."
                                }
                            )
                        }
                        1 -> {
                            stallRetryStage = 2
                            sessionPassthroughOverride = false
                            sessionDecoderOverride = AudioDecoderMode.SOFTWARE_FIRST
                            sessionPreferSoftwareAudioCodec = true
                            sessionDisableAsyncMediaCodec = true
                            sessionDisableLibass = true
                            sessionPreferSafeAudio = true
                            sessionBypassParallelRam = true
                            requestEngineRestart(
                                sourceEngine = current,
                                banner = "Retrying with software audio decoder"
                            )
                        }
                        else -> {
                            reportErrorWithPosition("Playback stalled at 0:00")
                        }
                    }
                }
            },
            onRecoverableRuntimeError = { errMsg ->
                val current = previousEngineRef[0]
                if (current != null && !restartInFlight) {
                    when (runtimeRetryStage) {
                        0 -> {
                            runtimeRetryStage = 1
                            sessionDisableLibass = true
                            sessionDisableVideoEffects = true
                            sessionBypassParallelRam = true
                            sessionPassthroughOverride = false
                            sessionPreferSafeAudio = true
                            sessionDisableAsyncMediaCodec = true
                            requestEngineRestart(
                                sourceEngine = current,
                                banner = "Retrying playback in compatibility mode"
                            )
                        }
                        1 -> {
                            runtimeRetryStage = 2
                            sessionDisableLibass = true
                            sessionDisableVideoEffects = true
                            sessionBypassParallelRam = true
                            sessionPassthroughOverride = false
                            sessionPreferSafeAudio = true
                            sessionPreferSoftwareAudioCodec = true
                            sessionDisableAsyncMediaCodec = true
                            sessionDecoderOverride = AudioDecoderMode.SOFTWARE_FIRST
                            requestEngineRestart(
                                sourceEngine = current,
                                banner = "Retrying with software decoder"
                            )
                        }
                        else -> {
                            reportErrorWithPosition(errMsg)
                        }
                    }
                } else {
                    reportErrorWithPosition(errMsg)
                }
            },
            onRecoverableAudioError = { isAudioTrackError, codecLabel ->
                val current = previousEngineRef[0]
                if (current == null || restartInFlight) {
                    false
                } else {
                    val label = codecLabel ?: "audio"
                    when (audioErrorRetryStage) {
                        0 -> {
                            audioErrorRetryStage = 1
                            sessionPassthroughOverride = false
                            sessionPreferSafeAudio = true
                            sessionPreferSoftwareAudioCodec = true
                            sessionDisableAsyncMediaCodec = true
                            if (current.audioDecoderMode == AudioDecoderMode.SOFTWARE_FIRST) {
                                // FFmpeg failed or lacked this codec; fall back to built-in Google software MediaCodec.
                                sessionDecoderOverride = AudioDecoderMode.DEVICE_ONLY
                            }
                            requestEngineRestart(
                                sourceEngine = current,
                                banner = if (isAudioTrackError) {
                                    "Audio output reset · Switched to PCM"
                                } else {
                                    "Switched to software $label decoder"
                                }
                            )
                            true
                        }
                        1 -> {
                            if (isFfmpegExtensionAvailable() &&
                                current.audioDecoderMode != AudioDecoderMode.SOFTWARE_FIRST
                            ) {
                                audioErrorRetryStage = 2
                                sessionDecoderOverride = AudioDecoderMode.SOFTWARE_FIRST
                                sessionPassthroughOverride = false
                                sessionPreferSafeAudio = true
                                sessionPreferSoftwareAudioCodec = true
                                sessionDisableAsyncMediaCodec = true
                                requestEngineRestart(
                                    sourceEngine = current,
                                    banner = "Retrying $label with FFmpeg decoder"
                                )
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
            },
            onVideoEffectsFallback = {
                val current = previousEngineRef[0]
                if (current != null && !restartInFlight && !sessionDisableVideoEffects) {
                    sessionDisableVideoEffects = true
                    requestEngineRestart(
                        sourceEngine = current,
                        banner = "Using hardware SDR tone-mapping"
                    )
                }
            },
            introStartSeconds = introStartSeconds,
            introEndSeconds = introEndSeconds,
            recapStartSeconds = recapStartSeconds,
            recapEndSeconds = recapEndSeconds,
            requestHeaders = requestHeaders,
            forcedMimeType = sessionForcedMimeType,
            knownStreamSizeBytes = activeSourceSizeBytes,
            onContainerRetry = { newUrl, forcedMime, disableLibass, banner ->
                val current = previousEngineRef[0]
                if (current != null && containerRetryCount < 2 && !restartInFlight) {
                    containerRetryCount += 1
                    sessionBypassParallelRam = true
                    if (newUrl != null) sessionStreamUrlOverride = newUrl
                    if (forcedMime != null) sessionForcedMimeType = forcedMime
                    if (disableLibass) sessionDisableLibass = true
                    requestEngineRestart(
                        sourceEngine = current,
                        banner = banner
                    )
                } else {
                    reportErrorWithPosition("Unsupported or unreadable stream format. Try another source.")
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
    var sourceDrawerFilter by remember(title, currentSeason, currentEpisode) {
        mutableStateOf(SourceDrawerFilterSelection())
    }
    var activeDrawerSourceId by remember(title, currentSeason, currentEpisode) {
        mutableStateOf<String?>(null)
    }
    val canOpenEpisodePicker = isSeries && onSelectEpisode != null && (seasonNumbers.isNotEmpty() || drawerEpisodes.isNotEmpty())
    val canOpenSourcePicker = onSelectSource != null &&
        (availableSources.isNotEmpty() || isLoadingSources || excludedBySettingsCount > 0 || failedAddons.isNotEmpty())

    fun reloadWithAudioSettings(newMode: AudioDecoderMode, newPassthrough: Boolean) {
        if (newMode == engine.audioDecoderMode && newPassthrough == engine.audioPassthroughEnabled) {
            engine.retryAudioPlayback()
            showTrackPicker = false
            return
        }
        audioErrorRetryStage = 0
        sessionDecoderOverride = newMode
        sessionPassthroughOverride = newPassthrough
        sessionPreferSoftwareAudioCodec = (newMode == AudioDecoderMode.SOFTWARE_FIRST)
        sessionDisableAsyncMediaCodec = (newMode == AudioDecoderMode.SOFTWARE_FIRST)
        audioSettings.setDecoderMode(newMode)
        audioSettings.setPassthroughEnabled(newPassthrough)
        showTrackPicker = false
        val ptLabel = if (newPassthrough) "Passthrough On" else "PCM"
        requestEngineRestart(
            sourceEngine = engine,
            banner = "Audio: ${newMode.shortLabel} · $ptLabel"
        )
    }
    fun cycleHdrToSdrMode() {
        val nextMode = effectiveHdrToSdrMode.next()
        sessionHdrToSdrOverride = nextMode
        sessionDisableVideoEffects = false
        videoSettings.setHdrToSdrMode(nextMode)
        val banner = if (nextMode.isSdrConversionEnabled) {
            "Video: ${nextMode.shortLabel} (HDR/DV → SDR)"
        } else {
            "Video: Native HDR / Dolby Vision"
        }
        requestEngineRestart(
            sourceEngine = engine,
            banner = banner
        )
    }

    var isRootFocused by remember { mutableStateOf(false) }
    var consumeNextOkKeyUp by remember { mutableStateOf(false) }
    val rootFocusRequester = remember { FocusRequester() }
    val backButtonFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val seekBarFocusRequester = remember { FocusRequester() }
    val upNextPlayFocusRequester = remember { FocusRequester() }
    val speedFocusRequester = remember { FocusRequester() }
    val zoomFocusRequester = remember { FocusRequester() }
    val hdrFocusRequester = remember { FocusRequester() }
    val audioSubsFocusRequester = remember { FocusRequester() }
    val episodesFocusRequester = remember { FocusRequester() }
    val sourcesFocusRequester = remember { FocusRequester() }
    val nextEpFocusRequester = remember { FocusRequester() }
    var lastFocusedActionKey by remember { mutableStateOf("action_speed") }
    val actionRowListState = rememberLazyListState()

    fun focusBottomActionRow(): Boolean {
        val preferred = when (lastFocusedActionKey) {
            "action_speed" -> speedFocusRequester
            "action_zoom" -> zoomFocusRequester
            "action_hdr_sdr" -> hdrFocusRequester
            "action_sources" -> if (canOpenSourcePicker) sourcesFocusRequester else null
            "action_episodes" -> if (canOpenEpisodePicker) episodesFocusRequester else null
            "action_audio_subs" -> audioSubsFocusRequester
            "action_next_ep" -> if (onPlayNextEpisode != null && nextEpisodeLabel != null) nextEpFocusRequester else null
            else -> null
        }
        val candidates = buildList {
            if (preferred != null) add(preferred)
            add(speedFocusRequester)
            add(zoomFocusRequester)
            add(hdrFocusRequester)
            if (canOpenSourcePicker) add(sourcesFocusRequester)
            if (canOpenEpisodePicker) add(episodesFocusRequester)
            add(audioSubsFocusRequester)
            if (onPlayNextEpisode != null && nextEpisodeLabel != null) add(nextEpFocusRequester)
        }.distinct()
        return candidates.any { requester ->
            runCatching {
                requester.requestFocus()
                true
            }.getOrDefault(false)
        }
    }

    // Keep screen awake, hide system bars, and lock window to SDR when HDR-to-SDR is active
    DisposableEffect(effectiveHdrToSdrMode) {
        val activity = context as? Activity
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effectiveHdrToSdrMode.isSdrConversionEnabled) {
            runCatching {
                window?.colorMode = ActivityInfo.COLOR_MODE_DEFAULT
            }
        }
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

    LaunchedEffect(engine, externalSubtitles) {
        engine.updateExternalSubtitles(externalSubtitles)
    }

    LaunchedEffect(engine, subtitleOffsetMs) {
        if (onSubtitleOffsetChange != null) {
            engine.setSubtitleOffsetMs(subtitleOffsetMs)
        }
    }

    LaunchedEffect(speedMeterEnabled, engine) {
        if (!speedMeterEnabled) return@LaunchedEffect
        val uid = Process.myUid()
        fun readRxBytes(): Long {
            val uidBytes = TrafficStats.getUidRxBytes(uid)
            if (uidBytes >= 0L) return uidBytes
            val totalBytes = TrafficStats.getTotalRxBytes()
            return if (totalBytes >= 0L) totalBytes else 0L
        }
        var lastBytes = readRxBytes()
        var lastTimeMs = SystemClock.elapsedRealtime()
        while (true) {
            delay(1_000L)
            val nowBytes = readRxBytes()
            val nowTimeMs = SystemClock.elapsedRealtime()
            val dtMs = (nowTimeMs - lastTimeMs).coerceAtLeast(1L)
            val deltaBytes = (nowBytes - lastBytes).coerceAtLeast(0L)
            val bytesPerSec = (deltaBytes * 1_000L) / dtMs
            val speedPart = formatNetworkSpeed(bytesPerSec)
            speedMeterText = if (engine.isParallelRamActive()) {
                val activeConns = engine.parallelActiveConnections()
                val bufSec = engine.bufferedAheadSeconds()
                "$speedPart · ${activeConns}C · ${bufSec}s"
            } else {
                speedPart
            }
            lastBytes = nowBytes
            lastTimeMs = nowTimeMs
        }
    }

    val isPlaying by engine.isPlaying.collectAsState()
    val isBuffering by engine.isBuffering.collectAsState()
    val hasRenderedFirstFrame by engine.hasRenderedFirstFrame.collectAsState()
    val showControls by engine.showControls.collectAsState()
    val isZoomedFill by engine.isZoomedFill.collectAsState()
    val playbackSpeed by engine.playbackSpeed.collectAsState()
    val hasSelectedSubtitle by engine.hasSelectedSubtitle.collectAsState()
    val skipFlash by engine.skipFlashDirection.collectAsState()
    val skipFlashSeconds by engine.skipFlashSeconds.collectAsState()
    val statusBanner by engine.statusBannerText.collectAsState()
    val shouldShowSkipRecap by engine.shouldShowSkipRecap.collectAsState()
    val skipPromptsVisible by engine.skipPromptsVisible.collectAsState()
    val showPauseInfo by engine.showPauseInfo.collectAsState()
    val nextEpCountdown by engine.nextEpisodeCountdown.collectAsState()
    val nextEpCountdownTotal by engine.nextEpisodeCountdownTotal.collectAsState()
    val nextEpCancelled by engine.nextEpisodeCancelled.collectAsState()
    val audioPlaybackError by engine.audioPlaybackError.collectAsState()
    val playbackTechBadges by engine.playbackTechBadges.collectAsState()
    val showUpNextCard = nextEpCountdown != null &&
        nextEpisodeLabel != null &&
        !nextEpCancelled &&
        !showEpisodePicker &&
        !showTrackPicker &&
        !showSourcePicker &&
        audioPlaybackError == null
    val isEpisodePickerOpen = showEpisodePicker && canOpenEpisodePicker
    val isSourcePickerOpen = showSourcePicker && canOpenSourcePicker
    val hasModalOverlayOpen = showTrackPicker || isEpisodePickerOpen || isSourcePickerOpen || audioPlaybackError != null
    val isControlsOverlayVisible = showControls && !showPauseInfo && !hasModalOverlayOpen
    val allowRootFocus = !hasModalOverlayOpen && !isControlsOverlayVisible && !showUpNextCard

    LaunchedEffect(engine) {
        val recovery = pendingRecoveryBanner
        if (recovery != null) {
            pendingRecoveryBanner = null
            engine.showStatusBanner(recovery)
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

    var pendingControlsReturnFocus by remember { mutableStateOf<FocusRequester?>(null) }

    fun dismissTrackPickerAndRestoreFocus() {
        showTrackPicker = false
        if (engine.audioPlaybackError.value == null) {
            pendingControlsReturnFocus = audioSubsFocusRequester
            engine.showControlsTemporarily()
        }
    }

    fun dismissEpisodePickerAndRestoreFocus() {
        showEpisodePicker = false
        pendingControlsReturnFocus = episodesFocusRequester
        engine.showControlsTemporarily()
    }

    fun dismissSourcePickerAndRestoreFocus() {
        showSourcePicker = false
        pendingControlsReturnFocus = sourcesFocusRequester
        engine.showControlsTemporarily()
    }

    LaunchedEffect(
        isControlsOverlayVisible,
        hasModalOverlayOpen,
        showUpNextCard
    ) {
        if (hasModalOverlayOpen) return@LaunchedEffect
        if (isControlsOverlayVisible) {
            val target = pendingControlsReturnFocus ?: playPauseFocusRequester
            pendingControlsReturnFocus = null
            withFrameNanos { }
            val focused = runCatching {
                target.requestFocus()
                true
            }.getOrDefault(false)
            if (!focused && target !== playPauseFocusRequester) {
                runCatching { playPauseFocusRequester.requestFocus() }
            }
        } else {
            pendingControlsReturnFocus = null
            if (allowRootFocus) {
                withFrameNanos { }
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(showUpNextCard, showControls) {
        if (showUpNextCard && !showControls) {
            withFrameNanos { }
            runCatching { upNextPlayFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = isRouteActive) {
        when {
            showSourcePicker -> dismissSourcePickerAndRestoreFocus()
            showEpisodePicker -> dismissEpisodePickerAndRestoreFocus()
            showTrackPicker -> dismissTrackPickerAndRestoreFocus()
            showPauseInfo -> {
                engine.dismissPauseInfo()
                engine.showControlsTemporarily(keepVisibleIfPaused = true)
            }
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
                val keyCode = event.nativeKeyEvent.keyCode
                val isOkKey = keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
                    keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                if (event.type == KeyEventType.KeyUp) {
                    if (consumeNextOkKeyUp && isOkKey) {
                        consumeNextOkKeyUp = false
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                engine.notifyUserInput()
                val isBackLikeKey = keyCode == AndroidKeyEvent.KEYCODE_BACK ||
                    keyCode == AndroidKeyEvent.KEYCODE_ESCAPE ||
                    keyCode == AndroidKeyEvent.KEYCODE_BUTTON_B
                if (showPauseInfo && !isBackLikeKey) {
                    engine.dismissPauseInfo()
                }

                if (showSourcePicker || showEpisodePicker || showTrackPicker || audioPlaybackError != null) {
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
                    AndroidKeyEvent.KEYCODE_ENTER,
                    AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (!showControls && isRootFocused) {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                consumeNextOkKeyUp = true
                                engine.showControlsTemporarily(keepVisibleIfPaused = true)
                            }
                            true
                        } else {
                            engine.resetAutoHideTimerIfNeeded()
                            false
                        }
                    }
                    else -> false
                }
            }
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
                        applySubtitleStyle(
                            subView = subView,
                            config = subtitleStyleConfig,
                            controlsVisible = showControls,
                            density = resources.displayMetrics.density
                        )
                    }
                    if (!engine.isEngineReleased) {
                        player = engine.exoPlayer
                        post {
                            if (playerViewRef[0]?.player === engine.exoPlayer && !engine.isEngineReleased) {
                                engine.startPlayback()
                            }
                        }
                    }
                }
            },
            update = { view ->
                playerViewRef[0] = view
                if (!engine.isEngineReleased && view.player !== engine.exoPlayer) {
                    view.player = engine.exoPlayer
                    view.post {
                        if (playerViewRef[0]?.player === engine.exoPlayer && !engine.isEngineReleased) {
                            engine.startPlayback()
                        }
                    }
                }
                val currentOverlayTag = "cinevault_libass_overlay"
                if (mountedAssHandler !== engine.assHandler) {
                    view.overlayFrameLayout?.let { overlay ->
                        for (i in overlay.childCount - 1 downTo 0) {
                            if (overlay.getChildAt(i).tag == currentOverlayTag) {
                                overlay.removeViewAt(i)
                            }
                        }
                        if (engine.usesLibassOverlay && !engine.isEngineReleased) {
                            engine.assHandler?.let { handler ->
                                runCatching {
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
                    }
                    mountedAssHandler = engine.assHandler
                    lastAppliedLibassScale = -1f
                }
                val desiredResizeMode = if (isZoomedFill) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                if (view.resizeMode != desiredResizeMode) {
                    view.resizeMode = desiredResizeMode
                }
                val density = view.resources.displayMetrics.density
                val viewportHeightPx = view.height.takeIf { it > 0 }
                    ?: view.resources.displayMetrics.heightPixels

                // Apply custom subtitle appearance, size, and vertical position only when changed
                if (lastAppliedSubtitleConfig != subtitleStyleConfig || lastAppliedControlsPadding != showControls) {
                    view.subtitleView?.let { subView ->
                        applySubtitleStyle(
                            subView = subView,
                            config = subtitleStyleConfig,
                            controlsVisible = showControls,
                            density = density
                        )
                    }
                    lastAppliedSubtitleConfig = subtitleStyleConfig
                    lastAppliedControlsPadding = showControls
                }

                // Scale & offset libass overlay when customized (avoid reflective lookup every recomposition)
                val targetLibassScale = subtitleStyleConfig.fontSizePercent / 100f
                if (engine.assHandler != null && !engine.isEngineReleased &&
                    kotlin.math.abs(lastAppliedLibassScale - targetLibassScale) >= 0.01f
                ) {
                    engine.assHandler?.let { handler ->
                        AssMediaBridge.applyFontScale(handler, targetLibassScale)
                    }
                    lastAppliedLibassScale = targetLibassScale
                }
                view.overlayFrameLayout?.findViewWithTag<View>(currentOverlayTag)?.let { assView ->
                    val posDelta = subtitleStyleConfig.verticalPositionPercent -
                        SubtitleStyleConfig.DEFAULT_VERTICAL_POSITION_PERCENT
                    val targetTranslationY = if (posDelta == 0) {
                        0f
                    } else {
                        -(posDelta / 100f) * viewportHeightPx * 0.85f
                    }
                    if (assView.translationY != targetTranslationY) {
                        assView.translationY = targetTranslationY
                    }
                }
            },
            onReset = { view ->
                detachPlayerView(view)
                lastAppliedSubtitleConfig = null
                lastAppliedControlsPadding = null
            },
            onRelease = { view ->
                detachPlayerView(view)
                lastAppliedSubtitleConfig = null
                lastAppliedControlsPadding = null
                if (playerViewRef[0] === view) {
                    playerViewRef[0] = null
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Focus sink for remote D-pad control when no overlay or Up Next card is active.
        // Kept as a sibling leaf so blocking focus does not disable descendant drawers/overlays.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { isRootFocused = it.isFocused }
                .focusRequester(rootFocusRequester)
                .focusProperties { canFocus = allowRootFocus }
                .focusable(enabled = allowRootFocus)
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
                                    engine.notifyUserInput()
                                    if (showPauseInfo) engine.dismissPauseInfo()
                                    engine.showControlsTemporarily()
                                }
                                PointerEventType.Scroll -> {
                                    engine.notifyUserInput()
                                    if (showPauseInfo) engine.dismissPauseInfo()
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
                            engine.notifyUserInput()
                            if (showPauseInfo) engine.dismissPauseInfo()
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

        // Mid-playback buffering indicator (only after first frame is rendered)
        if (hasRenderedFirstFrame && isBuffering && !showControls && audioPlaybackError == null) {
            CircularProgressIndicator(
                color = CineAccentRed,
                strokeWidth = 3.5.dp,
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.Center)
            )
        }

        // First-frame loading screen (suppressed when WatchScreen's unified cinema launch curtain is active)
        AnimatedVisibility(
            visible = showInitialCurtain && !hasRenderedFirstFrame && audioPlaybackError == null,
            enter = EnterTransition.None,
            exit = fadeOut(tween(340)),
            modifier = Modifier.fillMaxSize()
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

        // Pause info overlay (after ~9s continuously paused)
        AnimatedVisibility(
            visible = showPauseInfo &&
                hasRenderedFirstFrame &&
                !showTrackPicker &&
                !showEpisodePicker &&
                !showSourcePicker &&
                audioPlaybackError == null,
            enter = fadeIn(tween(280)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize()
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
                        detectTapGestures(onTap = {
                            engine.dismissPauseInfo()
                            engine.showControlsTemporarily(keepVisibleIfPaused = true)
                        })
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
                        techBadges = playbackTechBadges,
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
                        .clip(CineShapes.Control)
                        .background(CineObsidian.copy(alpha = 0.86f))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CineShapes.Control)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // Android TV Player Controls Overlay (220ms fade, auto-hide 5s)
        AnimatedVisibility(
            visible = showControls && !showPauseInfo && !showTrackPicker && !showEpisodePicker && !showSourcePicker && audioPlaybackError == null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = !hasModalOverlayOpen }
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
                                        engine.notifyUserInput()
                                        engine.resetAutoHideTimerIfNeeded()
                                    }
                                    PointerEventType.Scroll -> {
                                        engine.notifyUserInput()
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
                                engine.notifyUserInput()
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
                val isCompact = maxWidth < 800.dp || maxHeight < 500.dp
                val hPad = (maxWidth * 0.048f).coerceIn(24.dp, 64.dp)
                val vPad = (maxHeight * 0.048f).coerceIn(18.dp, 36.dp)
                val transportGap = (maxWidth * 0.085f).coerceIn(40.dp, 96.dp)
                val transportSize = if (isCompact) 52.dp else 64.dp
                val transportIconSize = if (isCompact) 36.dp else 46.dp
                val playHeroSize = if (isCompact) 72.dp else 88.dp
                val titleFontSize = if (isCompact) 20.sp else 24.sp
                val actionGap = if (isCompact) 14.dp else 22.dp
                val episodeMetaLine = remember(subtitle, isSeries, currentSeason, currentEpisode) {
                    if (isSeries) {
                        val epName = subtitle?.substringAfter(" · ", missingDelimiterValue = "")?.trim().orEmpty()
                        if (epName.isNotEmpty()) {
                            "S$currentSeason:E$currentEpisode · $epName"
                        } else {
                            subtitle?.takeIf { it.isNotBlank() } ?: "S$currentSeason:E$currentEpisode"
                        }
                    } else {
                        subtitle?.takeIf { it.isNotBlank() }
                    }
                }

                // Smooth multi-stop cinema scrim keeping center video crystal clear
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.52f),
                                    0.16f to Color.Black.copy(alpha = 0.10f),
                                    0.48f to Color.Black.copy(alpha = 0.14f),
                                    0.74f to Color.Black.copy(alpha = 0.64f),
                                    1.0f to Color.Black.copy(alpha = 0.94f)
                                )
                            )
                        )
                )

                // Top Header Bar: back arrow only
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(horizontal = hPad, vertical = vPad)
                ) {
                    NetflixTransportIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        size = if (isCompact) 40.dp else 44.dp,
                        iconSize = if (isCompact) 22.dp else 26.dp,
                        onClick = { onCloseWithError(null) },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .focusRequester(backButtonFocusRequester)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                                ) {
                                    runCatching {
                                        playPauseFocusRequester.requestFocus()
                                        true
                                    }.getOrDefault(false)
                                } else {
                                    false
                                }
                            }
                    )
                }

                // Center Transport Buttons: -10s | Play/Pause | +10s
                Row(
                    horizontalArrangement = Arrangement.spacedBy(transportGap),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.nativeKeyEvent.keyCode) {
                                AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                                    runCatching {
                                        backButtonFocusRequester.requestFocus()
                                        true
                                    }.getOrDefault(false)
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                    runCatching {
                                        seekBarFocusRequester.requestFocus()
                                        true
                                    }.getOrDefault(false)
                                }
                                else -> false
                            }
                        }
                ) {
                    NetflixTransportIconButton(
                        icon = Icons.Default.Replay10,
                        contentDescription = "Rewind 10 seconds",
                        size = transportSize,
                        iconSize = transportIconSize,
                        onClick = { engine.skipBy(-10.0, showFlash = true) }
                    )

                    PlayPauseHeroButton(
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        buttonSize = playHeroSize,
                        focusRequester = playPauseFocusRequester,
                        onClick = { engine.togglePlayPause() }
                    )

                    NetflixTransportIconButton(
                        icon = Icons.Default.Forward10,
                        contentDescription = "Forward 10 seconds",
                        size = transportSize,
                        iconSize = transportIconSize,
                        onClick = { engine.skipBy(10.0, showFlash = true) }
                    )
                }

                // Bottom-only layout: title & episode info (left above red bar) + scrubber + action row
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp),
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = hPad, vertical = vPad)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(0.82f)
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = titleFontSize,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!episodeMetaLine.isNullOrBlank()) {
                                Text(
                                    text = episodeMetaLine,
                                    color = Color.White.copy(alpha = 0.80f),
                                    fontSize = if (isCompact) 13.sp else 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (playbackTechBadges.isNotEmpty()) {
                                PlayerTechBadgesRow(techBadges = playbackTechBadges)
                            }
                        }
                    }

                    PlayerSeekBarHost(
                        engine = engine,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        isCompact = isCompact,
                        focusRequester = seekBarFocusRequester,
                        onMoveUp = {
                            runCatching {
                                playPauseFocusRequester.requestFocus()
                                true
                            }.getOrDefault(false)
                        },
                        onMoveDown = { focusBottomActionRow() },
                        onTogglePlayPause = { engine.togglePlayPause() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(
                        state = actionRowListState,
                        horizontalArrangement = Arrangement.spacedBy(actionGap, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRestorer()
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.nativeKeyEvent.keyCode) {
                                    AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                                        runCatching {
                                            seekBarFocusRequester.requestFocus()
                                            true
                                        }.getOrDefault(false)
                                    }
                                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> true
                                    else -> false
                                }
                            }
                    ) {
                        item(key = "action_speed") {
                            NetflixActionButton(
                                text = "Speed (${formatPlaybackSpeed(playbackSpeed)})",
                                icon = Icons.Default.Speed,
                                isHighlighted = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f,
                                isCompact = isCompact,
                                onClick = { engine.cyclePlaybackSpeed() },
                                onFocused = { lastFocusedActionKey = "action_speed" },
                                modifier = Modifier.focusRequester(speedFocusRequester)
                            )
                        }

                        item(key = "action_zoom") {
                            NetflixActionButton(
                                text = if (isZoomedFill) "Zoom: Fill" else "Zoom: Fit",
                                icon = Icons.Default.AspectRatio,
                                isHighlighted = isZoomedFill,
                                isCompact = isCompact,
                                onClick = { engine.toggleZoomFill() },
                                onFocused = { lastFocusedActionKey = "action_zoom" },
                                modifier = Modifier.focusRequester(zoomFocusRequester)
                            )
                        }

                        item(key = "action_hdr_sdr") {
                            NetflixActionButton(
                                text = effectiveHdrToSdrMode.playerButtonLabel,
                                icon = Icons.Default.Brightness6,
                                isHighlighted = effectiveHdrToSdrMode.isSdrConversionEnabled,
                                isCompact = isCompact,
                                onClick = { cycleHdrToSdrMode() },
                                onFocused = { lastFocusedActionKey = "action_hdr_sdr" },
                                modifier = Modifier.focusRequester(hdrFocusRequester)
                            )
                        }

                        if (canOpenSourcePicker) {
                            item(key = "action_sources") {
                                NetflixActionButton(
                                    text = "Sources",
                                    icon = Icons.Default.Layers,
                                    isCompact = isCompact,
                                    onClick = { showSourcePicker = true },
                                    onFocused = { lastFocusedActionKey = "action_sources" },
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
                                    onFocused = { lastFocusedActionKey = "action_episodes" },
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
                                onFocused = { lastFocusedActionKey = "action_audio_subs" },
                                modifier = Modifier.focusRequester(audioSubsFocusRequester)
                            )
                        }

                        if (onPlayNextEpisode != null && nextEpisodeLabel != null) {
                            item(key = "action_next_ep") {
                                NetflixActionButton(
                                    text = "Next Episode",
                                    icon = Icons.Default.SkipNext,
                                    isCompact = isCompact,
                                    onClick = { engine.triggerNextEpisodeNow() },
                                    onFocused = { lastFocusedActionKey = "action_next_ep" },
                                    modifier = Modifier.focusRequester(nextEpFocusRequester)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Internet Speed Meter (upper-right corner, white text, size & toggle in Settings -> Playback)
        if (speedMeterEnabled && !showTrackPicker && !showEpisodePicker && !showSourcePicker && audioPlaybackError == null) {
            Text(
                text = speedMeterText,
                maxLines = 1,
                style = TextStyle(
                    color = Color.White,
                    fontSize = speedMeterSize.fontSizeSp.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(1.5f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp, end = 36.dp)
            )
        }

        // Skip Recap & Up Next Credits Floating Action Prompts
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .focusProperties { canFocus = !hasModalOverlayOpen }
                .padding(
                    end = 48.dp,
                    bottom = if (showControls) 168.dp else 32.dp
                )
        ) {
            AnimatedVisibility(
                visible = skipPromptsVisible &&
                    shouldShowSkipRecap &&
                    !showPauseInfo &&
                    !showTrackPicker &&
                    !showEpisodePicker &&
                    !showSourcePicker &&
                    audioPlaybackError == null,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180))
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (shouldShowSkipRecap) {
                        CineTVButton(
                            text = "Skip Recap",
                            icon = Icons.Default.SkipNext,
                            isPrimary = false,
                            glowColor = Color.Transparent,
                            onClick = { engine.skipRecap() }
                        )
                    }
                }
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
                val errorCurrentTime by engine.currentTimeSeconds.collectAsState()
                AudioPlaybackErrorOverlay(
                    error = audioErr,
                    currentTimeSeconds = errorCurrentTime,
                    currentDecoderMode = effectiveDecoderMode,
                    passthroughEnabled = effectivePassthrough,
                    canDismiss = engine.canDismissAudioError(),
                    onSwitchDecoderMode = { mode ->
                        reloadWithAudioSettings(mode, effectivePassthrough)
                    },
                    onDisablePassthrough = {
                        reloadWithAudioSettings(effectiveDecoderMode, false)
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

        // Audio & Subtitles Translucent Glass Drawer
        if (showTrackPicker) {
            AudioSubtitleSwitcherDialog(
                engine = engine,
                initialTab = trackPickerInitialTab,
                currentDecoderMode = effectiveDecoderMode,
                subtitleSettings = subtitleSettings,
                subtitleStyleConfig = subtitleStyleConfig,
                preferredSubLanguages = preferredSubLanguages,
                subtitlesOffByDefault = subtitlesOffByDefault,
                onlyShowPreferredSubtitles = onlyShowPreferredSubtitles,
                isLoadingExternalSubtitlesList = isLoadingExternalSubtitlesList,
                onRefreshExternalSubtitles = onRefreshExternalSubtitles,
                onSelectDecoderMode = { mode ->
                    reloadWithAudioSettings(mode, effectivePassthrough)
                },
                onDismiss = { dismissTrackPickerAndRestoreFocus() }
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
                    if (episode.seasonNumber != currentSeason || episode.episodeNumber != currentEpisode) {
                        showEpisodePicker = false
                        onSelectEpisode?.invoke(episode)
                    } else {
                        dismissEpisodePickerAndRestoreFocus()
                    }
                },
                onDismiss = { dismissEpisodePickerAndRestoreFocus() }
            )
        }

        // In-player Video Sources Drawer
        if (showSourcePicker && canOpenSourcePicker) {
            val handleSelectDrawerSource: (ParsedStream) -> Unit = remember(engine, streamUrl, onSelectSource) {
                { selected: ParsedStream ->
                    val posSeconds = engine.currentPositionMs() / 1000.0
                    activeDrawerSourceId = selected.id
                    if (selected.url != null && selected.url != streamUrl) {
                        showSourcePicker = false
                        onSelectSource?.invoke(selected, posSeconds)
                    } else {
                        dismissSourcePickerAndRestoreFocus()
                    }
                    Unit
                }
            }
            val handleDismissSourceDrawer: () -> Unit = remember(engine) {
                {
                    dismissSourcePickerAndRestoreFocus()
                    Unit
                }
            }
            SourcesDrawerDialog(
                title = title,
                sources = availableSources,
                activeSourceUrl = streamUrl,
                activeSourceId = activeDrawerSourceId,
                filterSelection = sourceDrawerFilter,
                onFilterSelectionChange = { sourceDrawerFilter = it },
                isLoading = isLoadingSources,
                pendingAddonCount = pendingAddonCount,
                failedAddons = failedAddons,
                excludedBySettingsCount = excludedBySettingsCount,
                bypassSourceFilters = bypassSourceFilters,
                onShowAllSources = onShowAllSources,
                onRetryFailedAddons = onRetryFailedAddons,
                onSelectSource = handleSelectDrawerSource,
                onDismiss = handleDismissSourceDrawer
            )
        }
    }
}

@Composable
private fun PlayerTechBadgesRow(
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
private fun PlayerTimeAndBadgesStrip(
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
private fun PlayerSeekBarHost(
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
    val duration by engine.durationSeconds.collectAsState()
    TVSeekBarSection(
        currentTime = currentTime,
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
