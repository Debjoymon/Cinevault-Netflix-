package com.cinevault.tv.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.LastPlayedStreamRecord
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.network.FailedAddonInfo
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioOutputMode
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.ExoBufferConfig
import com.cinevault.tv.player.HdrToSdrMode
import com.cinevault.tv.player.formatNetworkSpeed
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineAccentRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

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
    initialZoomedFill: Boolean = false,
    onZoomFillChanged: ((Boolean) -> Unit)? = null,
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
    activeSourceId: String? = null,
    lastPlayedRecord: LastPlayedStreamRecord? = null,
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
    val audioOutputMode by audioSettings.outputMode.collectAsState()
    val hdrToSdrMode by videoSettings.hdrToSdrMode.collectAsState()
    val libassEnabled by subtitleSettings.libassEnabled.collectAsState()
    val libassRenderMode by subtitleSettings.renderMode.collectAsState()
    val preferredSubLanguages by subtitleSettings.preferredLanguages.collectAsState()
    val subtitlesOffByDefault by subtitleSettings.subtitlesOffByDefault.collectAsState()
    val onlyShowPreferredSubtitles by subtitleSettings.onlyShowPreferredLanguages.collectAsState()
    val autoSyncExternalSubtitles by subtitleSettings.autoSyncExternalSubtitles.collectAsState()
    val subtitleStyleConfig by subtitleSettings.styleConfig.collectAsState()
    val speedMeterEnabled by speedMeterSettings.enabled.collectAsState()
    val speedMeterSize by speedMeterSettings.size.collectAsState()
    val parallelConnections by playbackCacheSettings.parallelConnections.collectAsState()
    val rebufferCushion by playbackCacheSettings.rebufferCushion.collectAsState()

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
    var sessionOutputModeOverride by remember(streamUrl) { mutableStateOf<AudioOutputMode?>(null) }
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
    var pendingZoomedFill by remember(title, isSeries) { mutableStateOf(initialZoomedFill) }
    LaunchedEffect(initialZoomedFill) {
        pendingZoomedFill = initialZoomedFill
    }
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
    val viewState = remember { ExoPlayerViewHolderState() }

    fun requestEngineRestart(
        sourceEngine: CineVaultExoEngine?,
        banner: String? = null
    ) {
        if (restartInFlight || sourceEngine == null || sourceEngine.isEngineReleased) return
        restartInFlight = true
        pendingStartPosMs = sourceEngine.currentPositionMs()
        pendingPlayWhenReady = sourceEngine.shouldResumePlaying()
        pendingPlaybackSpeed = sourceEngine.playbackSpeed.value
        pendingZoomedFill = sourceEngine.isZoomedFill.value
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
    val effectiveOutputMode = sessionOutputModeOverride ?: audioOutputMode
    val effectivePassthrough = effectiveOutputMode.isPassthrough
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
            // Detach PlayerView + AssSubtitleView BEFORE releasing ExoPlayer / native libass
            // to prevent MediaTek/Amlogic detach-surface timeouts and native libass draw races.
            detachPlayerView(viewState.playerView, viewState, prev.exoPlayer)
            prev.release()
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
            autoSyncExternalSubtitles = autoSyncExternalSubtitles,
            initialZoomedFill = pendingZoomedFill,
            onZoomFillChanged = { zoomed ->
                pendingZoomedFill = zoomed
                onZoomFillChanged?.invoke(zoomed)
            },
            preferredSubtitleLanguages = subtitleSettings.preferredLanguages.value,
            subtitlesOffByDefault = subtitleSettings.subtitlesOffByDefault.value,
            initialShowControls = initialShowControls,
            preferSafeStereoAudio = sessionPreferSafeAudio || effectiveOutputMode.isForcedStereo,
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
                            sessionOutputModeOverride = AudioOutputMode.STEREO
                            sessionPreferSafeAudio = true
                            sessionBypassParallelRam = true
                            requestEngineRestart(
                                sourceEngine = current,
                                banner = if (wasPassthrough) {
                                    "Audio passthrough stalled · Switched to Stereo PCM"
                                } else {
                                    "Reinitializing video surface..."
                                }
                            )
                        }
                        1 -> {
                            stallRetryStage = 2
                            sessionOutputModeOverride = AudioOutputMode.STEREO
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
                            sessionHdrToSdrOverride = HdrToSdrMode.OFF
                            sessionBypassParallelRam = true
                            sessionOutputModeOverride = AudioOutputMode.STEREO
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
                            sessionHdrToSdrOverride = HdrToSdrMode.OFF
                            sessionBypassParallelRam = true
                            sessionOutputModeOverride = AudioOutputMode.STEREO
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
                            sessionOutputModeOverride = AudioOutputMode.STEREO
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
                                    "Audio output reset · Switched to Stereo PCM"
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
                                sessionOutputModeOverride = AudioOutputMode.STEREO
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
    var showTrackPickerSubtitleSettings by remember { mutableStateOf(false) }
    var showSubtitleTimingStrip by remember { mutableStateOf(false) }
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

    fun reloadWithAudioSettings(newMode: AudioDecoderMode, newOutputMode: AudioOutputMode) {
        if (newMode == engine.audioDecoderMode &&
            newOutputMode == effectiveOutputMode &&
            newOutputMode.isPassthrough == engine.audioPassthroughEnabled
        ) {
            engine.retryAudioPlayback()
            showTrackPicker = false
            return
        }
        audioErrorRetryStage = 0
        sessionDecoderOverride = newMode
        sessionOutputModeOverride = newOutputMode
        sessionPreferSafeAudio = newOutputMode.isForcedStereo
        sessionPreferSoftwareAudioCodec = (newMode == AudioDecoderMode.SOFTWARE_FIRST)
        sessionDisableAsyncMediaCodec = (newMode == AudioDecoderMode.SOFTWARE_FIRST)
        audioSettings.setDecoderMode(newMode)
        audioSettings.setOutputMode(newOutputMode)
        showTrackPicker = false
        requestEngineRestart(
            sourceEngine = engine,
            banner = "Audio: ${newMode.shortLabel} · ${newOutputMode.shortLabel}"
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
    var consumeNextBackKeyUp by remember { mutableStateOf(false) }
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

    // Hide system bars and lock window to SDR when HDR-to-SDR is active
    DisposableEffect(effectiveHdrToSdrMode) {
        val activity = context as? Activity
        val window = activity?.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effectiveHdrToSdrMode.isSdrConversionEnabled) {
            runCatching {
                window?.colorMode = ActivityInfo.COLOR_MODE_DEFAULT
            }
        }
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Pause ExoPlayer + ParallelRam workers when app moves to background (Home/sleep/app-switch)
    // so 4K MediaCodec + WakeLock never leak or hang when returning to foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, engine) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> engine.pauseForLifecycle()
                Lifecycle.Event.ON_RESUME -> engine.onAppResumedFromLifecycle()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(engine) {
        onDispose {
            detachPlayerView(viewState.playerView, viewState, engine.exoPlayer)
            engine.release()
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

    val isPlaying by engine.isPlaying.collectAsState()
    val isBuffering by engine.isBuffering.collectAsState()
    val keepScreenOn = isPlaying || isBuffering
    DisposableEffect(keepScreenOn) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    val hasRenderedFirstFrame by engine.hasRenderedFirstFrame.collectAsState()
    val showControls by engine.showControls.collectAsState()
    val isZoomedFill by engine.isZoomedFill.collectAsState()
    val showPauseInfo by engine.showPauseInfo.collectAsState()
    val audioPlaybackError by engine.audioPlaybackError.collectAsState()
    val isUpNextActive by remember(engine) {
        combine(engine.nextEpisodeCountdown, engine.nextEpisodeCancelled) { countdown, cancelled ->
            countdown != null && !cancelled
        }.distinctUntilChanged()
    }.collectAsState(
        initial = engine.nextEpisodeCountdown.value != null && !engine.nextEpisodeCancelled.value
    )
    val showUpNextCard = isUpNextActive &&
        nextEpisodeLabel != null &&
        !showEpisodePicker &&
        !showTrackPicker &&
        !showSubtitleTimingStrip &&
        !showSourcePicker &&
        audioPlaybackError == null
    val isEpisodePickerOpen = showEpisodePicker && canOpenEpisodePicker
    val isSourcePickerOpen = showSourcePicker && canOpenSourcePicker
    val hasModalOverlayOpen = showTrackPicker || showSubtitleTimingStrip || isEpisodePickerOpen || isSourcePickerOpen || audioPlaybackError != null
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
        showTrackPickerSubtitleSettings = false
        showTrackPicker = false
        pendingControlsReturnFocus = null
        if (engine.audioPlaybackError.value == null) {
            engine.setControlsVisible(false)
        }
    }

    fun dismissEpisodePickerAndRestoreFocus() {
        showEpisodePicker = false
        pendingControlsReturnFocus = null
        engine.setControlsVisible(false)
    }

    fun dismissSourcePickerAndRestoreFocus() {
        showSourcePicker = false
        pendingControlsReturnFocus = null
        engine.setControlsVisible(false)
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
            showSubtitleTimingStrip -> showSubtitleTimingStrip = false
            showTrackPicker -> {
                if (showTrackPickerSubtitleSettings) {
                    showTrackPickerSubtitleSettings = false
                } else {
                    dismissTrackPickerAndRestoreFocus()
                }
            }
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
                if (!isRouteActive) return@onPreviewKeyEvent false
                val keyCode = event.nativeKeyEvent.keyCode
                val isOkKey = keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
                    keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                val isBackLikeKey = keyCode == AndroidKeyEvent.KEYCODE_BACK ||
                    keyCode == AndroidKeyEvent.KEYCODE_ESCAPE ||
                    keyCode == AndroidKeyEvent.KEYCODE_BUTTON_B
                if (event.type == KeyEventType.KeyUp) {
                    if (consumeNextOkKeyUp && isOkKey) {
                        consumeNextOkKeyUp = false
                        return@onPreviewKeyEvent true
                    }
                    if (consumeNextBackKeyUp && isBackLikeKey) {
                        consumeNextBackKeyUp = false
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                engine.notifyUserInput()
                // Holding Back counts as one single press so it never exits the player AND the screen underneath.
                if (isBackLikeKey && event.nativeKeyEvent.repeatCount > 0) {
                    return@onPreviewKeyEvent true
                }
                if (isBackLikeKey) {
                    consumeNextBackKeyUp = true
                    if (!engine.cancelPendingSeek()) {
                        when {
                            showSourcePicker -> dismissSourcePickerAndRestoreFocus()
                            showEpisodePicker -> dismissEpisodePickerAndRestoreFocus()
                            showSubtitleTimingStrip -> showSubtitleTimingStrip = false
                            showTrackPicker -> {
                                if (showTrackPickerSubtitleSettings) {
                                    showTrackPickerSubtitleSettings = false
                                } else {
                                    dismissTrackPickerAndRestoreFocus()
                                }
                            }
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
                    return@onPreviewKeyEvent true
                }
                if (showPauseInfo) {
                    engine.dismissPauseInfo()
                }

                if (showSourcePicker || showEpisodePicker || showTrackPicker || showSubtitleTimingStrip || audioPlaybackError != null) {
                    if (showSubtitleTimingStrip && event.nativeKeyEvent.repeatCount == 0) {
                        when (keyCode) {
                            AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                            AndroidKeyEvent.KEYCODE_SPACE -> {
                                engine.togglePlayPause(revealControls = false)
                                return@onPreviewKeyEvent true
                            }
                            AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                                engine.play(revealControls = false)
                                return@onPreviewKeyEvent true
                            }
                            AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                engine.pause(revealControls = false)
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                    return@onPreviewKeyEvent false
                }

                when (keyCode) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    AndroidKeyEvent.KEYCODE_SPACE -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            engine.togglePlayPause(revealControls = showControls)
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            engine.play(revealControls = showControls)
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            engine.pause(revealControls = showControls)
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        engine.skipByProgressive(
                            direction = 1,
                            repeatCount = event.nativeKeyEvent.repeatCount,
                            baseStepSeconds = 10.0,
                            showFlash = true
                        )
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        engine.skipByProgressive(
                            direction = -1,
                            repeatCount = event.nativeKeyEvent.repeatCount,
                            baseStepSeconds = 10.0,
                            showFlash = true
                        )
                        true
                    }
                    AndroidKeyEvent.KEYCODE_CAPTIONS -> {
                        engine.setControlsVisible(false)
                        showTrackPickerSubtitleSettings = false
                        trackPickerInitialTab = 0
                        showTrackPicker = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> {
                        engine.setControlsVisible(false)
                        showTrackPickerSubtitleSettings = false
                        trackPickerInitialTab = 1
                        showTrackPicker = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showControls && isRootFocused) {
                            engine.skipByProgressive(
                                direction = -1,
                                repeatCount = event.nativeKeyEvent.repeatCount,
                                baseStepSeconds = 10.0,
                                showFlash = true
                            )
                            true
                        } else {
                            engine.resetAutoHideTimerIfNeeded()
                            false
                        }
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showControls && isRootFocused) {
                            engine.skipByProgressive(
                                direction = 1,
                                repeatCount = event.nativeKeyEvent.repeatCount,
                                baseStepSeconds = 10.0,
                                showFlash = true
                            )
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
                                if (!engine.commitPendingSeekIfAny()) {
                                    engine.showControlsTemporarily(keepVisibleIfPaused = true)
                                }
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
        ExoPlayerVideoSurface(
            engine = engine,
            viewState = viewState,
            subtitleStyleConfig = subtitleStyleConfig,
            showControls = showControls,
            isZoomedFill = isZoomedFill,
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

        // Interactive gesture & mouse surface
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

        // Mid-playback buffering indicator (isolated so scrubbing state never recomposes root ExoPlayerScreen)
        PlayerCenterBufferingSpinner(
            engine = engine,
            visibleBase = hasRenderedFirstFrame && isBuffering && !showControls && audioPlaybackError == null,
            modifier = Modifier.align(Alignment.Center)
        )

        // First-frame loading screen (suppressed when WatchScreen's unified cinema launch curtain is active)
        PlayerFirstFrameCurtain(
            visible = showInitialCurtain && !hasRenderedFirstFrame && audioPlaybackError == null,
            title = title,
            backdropUrl = backdropUrl,
            logoUrl = logoUrl,
            modifier = Modifier.fillMaxSize()
        )

        // Pause info overlay (isolated so playbackSpeed/techBadges never recompose root ExoPlayerScreen)
        PlayerPauseInfoOverlayHost(
            visible = showPauseInfo &&
                hasRenderedFirstFrame &&
                !showTrackPicker &&
                !showSubtitleTimingStrip &&
                !showEpisodePicker &&
                !showSourcePicker &&
                audioPlaybackError == null,
            engine = engine,
            title = title,
            subtitle = subtitle,
            isSeries = isSeries,
            synopsis = synopsis,
            onTapOverlay = {
                engine.dismissPauseInfo()
                engine.showControlsTemporarily(keepVisibleIfPaused = true)
            },
            modifier = Modifier.fillMaxSize()
        )

        // Minimal gliding scrub bar when seeking with controls hidden
        PlayerMinimalScrubBar(
            engine = engine,
            enabled = !showControls &&
                !showPauseInfo &&
                !showTrackPicker &&
                !showSubtitleTimingStrip &&
                !showEpisodePicker &&
                !showSourcePicker &&
                audioPlaybackError == null,
            modifier = Modifier.fillMaxSize()
        )

        // Skip Flash HUD (isolated so seek flash emissions never recompose root ExoPlayerScreen)
        if (showControls || engine.durationSeconds.value <= 0.0) {
            PlayerSkipFlashHost(
                engine = engine,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Status Toast Banner (isolated so transient toasts never recompose root ExoPlayerScreen)
        PlayerStatusBannerHost(
            engine = engine,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 32.dp)
        )

        // Android TV Player Controls Overlay (isolated so speed/subtitle/badge updates never recompose root)
        PlayerControlsOverlayHost(
            visible = isControlsOverlayVisible,
            hasModalOverlayOpen = hasModalOverlayOpen,
            engine = engine,
            title = title,
            subtitle = subtitle,
            isSeries = isSeries,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            isZoomedFill = isZoomedFill,
            effectiveHdrToSdrMode = effectiveHdrToSdrMode,
            canOpenSourcePicker = canOpenSourcePicker,
            canOpenEpisodePicker = canOpenEpisodePicker,
            hasNextEpisodeAction = onPlayNextEpisode != null && nextEpisodeLabel != null,
            backButtonFocusRequester = backButtonFocusRequester,
            playPauseFocusRequester = playPauseFocusRequester,
            seekBarFocusRequester = seekBarFocusRequester,
            speedFocusRequester = speedFocusRequester,
            zoomFocusRequester = zoomFocusRequester,
            hdrFocusRequester = hdrFocusRequester,
            sourcesFocusRequester = sourcesFocusRequester,
            episodesFocusRequester = episodesFocusRequester,
            audioSubsFocusRequester = audioSubsFocusRequester,
            nextEpFocusRequester = nextEpFocusRequester,
            actionRowListState = actionRowListState,
            onFocusBottomActionRow = { focusBottomActionRow() },
            onActionFocused = { lastFocusedActionKey = it },
            onBackClick = { onCloseWithError(null) },
            onCycleHdrToSdrMode = { cycleHdrToSdrMode() },
            onOpenSources = {
                engine.setControlsVisible(false)
                showSourcePicker = true
            },
            onOpenEpisodes = {
                engine.setControlsVisible(false)
                onSelectDrawerSeason?.invoke(currentSeason)
                showEpisodePicker = true
            },
            onOpenAudioSubs = {
                engine.setControlsVisible(false)
                showTrackPickerSubtitleSettings = false
                trackPickerInitialTab = 0
                showTrackPicker = true
            }
        )

        // Live Internet Speed Meter (isolated composable so 1s updates never recompose ExoPlayerScreen/Surface)
        if (speedMeterEnabled && !showTrackPicker && !showSubtitleTimingStrip && !showEpisodePicker && !showSourcePicker && audioPlaybackError == null) {
            PlayerSpeedMeterBadge(
                engine = engine,
                fontSizeSp = speedMeterSize.fontSizeSp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp, end = 36.dp)
            )
        }

        // Skip Recap & Up Next Credits Floating Action Prompts (isolated from root recompositions)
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
            PlayerSkipRecapPrompt(
                engine = engine,
                suppressed = showPauseInfo ||
                    showTrackPicker ||
                    showSubtitleTimingStrip ||
                    showEpisodePicker ||
                    showSourcePicker ||
                    audioPlaybackError != null
            )

            PlayerUpNextPrompt(
                visible = showUpNextCard,
                engine = engine,
                label = nextEpisodeLabel ?: "",
                stillUrl = nextEpisodeStillUrl,
                overview = nextEpisodeOverview,
                playNowFocusRequester = upNextPlayFocusRequester
            )
        }

        // Loading indicator while switching episodes from the in-player drawer
        if (!switchingEpisodeLabel.isNullOrBlank()) {
            PlayerSwitchingEpisodeOverlay(label = switchingEpisodeLabel)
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
                        reloadWithAudioSettings(mode, effectiveOutputMode)
                    },
                    onDisablePassthrough = {
                        reloadWithAudioSettings(effectiveDecoderMode, AudioOutputMode.STEREO)
                    },
                    onPickAnotherTrack = {
                        showTrackPickerSubtitleSettings = false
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
                currentOutputMode = effectiveOutputMode,
                subtitleSettings = subtitleSettings,
                subtitleStyleConfig = subtitleStyleConfig,
                preferredSubLanguages = preferredSubLanguages,
                subtitlesOffByDefault = subtitlesOffByDefault,
                onlyShowPreferredSubtitles = onlyShowPreferredSubtitles,
                isLoadingExternalSubtitlesList = isLoadingExternalSubtitlesList,
                onRefreshExternalSubtitles = onRefreshExternalSubtitles,
                onSelectOutputMode = { outputMode ->
                    reloadWithAudioSettings(effectiveDecoderMode, outputMode)
                },
                onSelectDecoderMode = { mode ->
                    reloadWithAudioSettings(mode, effectiveOutputMode)
                },
                onOpenTimingStrip = {
                    showTrackPickerSubtitleSettings = false
                    showTrackPicker = false
                    engine.setControlsVisible(false)
                    showSubtitleTimingStrip = true
                },
                showSubtitleSettings = showTrackPickerSubtitleSettings,
                onShowSubtitleSettingsChange = { showTrackPickerSubtitleSettings = it },
                onDismiss = { dismissTrackPickerAndRestoreFocus() }
            )
        }

        // Unobstructed Live Subtitle Timing Strip (top-center Frost Glass over live video)
        if (showSubtitleTimingStrip) {
            val liveOffsetMs by engine.subtitleOffsetMs.collectAsState()
            val canAutoSync by engine.canAutoSyncExternalSubtitle.collectAsState()
            val isAutoSyncing by engine.isAutoSyncingSubtitles.collectAsState()
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 22.dp, start = 24.dp, end = 24.dp)
            ) {
                PlayerSubtitleTimingStrip(
                    offsetMs = liveOffsetMs,
                    canAutoSync = canAutoSync,
                    isAutoSyncing = isAutoSyncing,
                    onAdjustOffsetMs = { delta -> engine.adjustSubtitleOffsetMs(delta) },
                    onResetOffset = { engine.resetSubtitleOffset() },
                    onAutoSyncClick = { engine.autoSyncExternalSubtitleNow() },
                    onDismiss = { showSubtitleTimingStrip = false }
                )
            }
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
                        engine.setControlsVisible(false)
                        onSelectSource?.invoke(selected, posSeconds)
                    } else {
                        dismissSourcePickerAndRestoreFocus()
                    }
                    Unit
                }
            }
            SourcesDrawerDialog(
                title = title,
                sources = availableSources,
                activeSourceUrl = streamUrl,
                activeSourceId = activeDrawerSourceId ?: activeSourceId,
                lastPlayedRecord = lastPlayedRecord,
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
                onDismiss = { dismissSourcePickerAndRestoreFocus() }
            )
        }
    }
}

@Composable
private fun PlayerSpeedMeterBadge(
    engine: CineVaultExoEngine,
    fontSizeSp: Int,
    modifier: Modifier = Modifier
) {
    var speedMeterText by remember(engine) { mutableStateOf("0 KB/s") }

    LaunchedEffect(engine) {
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

    Text(
        text = speedMeterText,
        maxLines = 1,
        style = TextStyle(
            color = Color.White,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(1.5f, 1.5f),
                blurRadius = 4f
            )
        ),
        modifier = modifier
    )
}

@Composable
private fun PlayerCenterBufferingSpinner(
    engine: CineVaultExoEngine,
    visibleBase: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visibleBase) return
    val isScrubbing by engine.isScrubbing.collectAsState()
    if (!isScrubbing) {
        CircularProgressIndicator(
            color = CineAccentRed,
            strokeWidth = 3.5.dp,
            modifier = modifier.size(48.dp)
        )
    }
}

@Composable
private fun PlayerPauseInfoOverlayHost(
    visible: Boolean,
    engine: CineVaultExoEngine,
    title: String,
    subtitle: String?,
    isSeries: Boolean,
    synopsis: String?,
    onTapOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playbackSpeed by engine.playbackSpeed.collectAsState()
    val playbackTechBadges by engine.playbackTechBadges.collectAsState()
    PlayerPauseInfoOverlay(
        visible = visible,
        engine = engine,
        title = title,
        subtitle = subtitle,
        isSeries = isSeries,
        synopsis = synopsis,
        playbackSpeed = playbackSpeed,
        techBadges = playbackTechBadges,
        onTapOverlay = onTapOverlay,
        modifier = modifier
    )
}

@Composable
private fun PlayerSkipFlashHost(
    engine: CineVaultExoEngine,
    modifier: Modifier = Modifier
) {
    val skipFlash by engine.skipFlashDirection.collectAsState()
    val skipFlashSeconds by engine.skipFlashSeconds.collectAsState()
    PlayerSkipFlashHud(
        skipFlash = skipFlash,
        skipFlashSeconds = skipFlashSeconds,
        modifier = modifier
    )
}

@Composable
private fun PlayerStatusBannerHost(
    engine: CineVaultExoEngine,
    modifier: Modifier = Modifier
) {
    val statusBanner by engine.statusBannerText.collectAsState()
    PlayerStatusBanner(
        statusBanner = statusBanner,
        modifier = modifier
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerControlsOverlayHost(
    visible: Boolean,
    hasModalOverlayOpen: Boolean,
    engine: CineVaultExoEngine,
    title: String,
    subtitle: String?,
    isSeries: Boolean,
    currentSeason: Int,
    currentEpisode: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isZoomedFill: Boolean,
    effectiveHdrToSdrMode: HdrToSdrMode,
    canOpenSourcePicker: Boolean,
    canOpenEpisodePicker: Boolean,
    hasNextEpisodeAction: Boolean,
    backButtonFocusRequester: FocusRequester,
    playPauseFocusRequester: FocusRequester,
    seekBarFocusRequester: FocusRequester,
    speedFocusRequester: FocusRequester,
    zoomFocusRequester: FocusRequester,
    hdrFocusRequester: FocusRequester,
    sourcesFocusRequester: FocusRequester,
    episodesFocusRequester: FocusRequester,
    audioSubsFocusRequester: FocusRequester,
    nextEpFocusRequester: FocusRequester,
    actionRowListState: LazyListState,
    onFocusBottomActionRow: () -> Boolean,
    onActionFocused: (String) -> Unit,
    onBackClick: () -> Unit,
    onCycleHdrToSdrMode: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onOpenAudioSubs: () -> Unit
) {
    val playbackSpeed by engine.playbackSpeed.collectAsState()
    val hasSelectedSubtitle by engine.hasSelectedSubtitle.collectAsState()
    val playbackTechBadges by engine.playbackTechBadges.collectAsState()
    PlayerControlsOverlay(
        visible = visible,
        hasModalOverlayOpen = hasModalOverlayOpen,
        engine = engine,
        title = title,
        subtitle = subtitle,
        isSeries = isSeries,
        currentSeason = currentSeason,
        currentEpisode = currentEpisode,
        isPlaying = isPlaying,
        isBuffering = isBuffering,
        isZoomedFill = isZoomedFill,
        playbackSpeed = playbackSpeed,
        effectiveHdrToSdrMode = effectiveHdrToSdrMode,
        hasSelectedSubtitle = hasSelectedSubtitle,
        playbackTechBadges = playbackTechBadges,
        canOpenSourcePicker = canOpenSourcePicker,
        canOpenEpisodePicker = canOpenEpisodePicker,
        hasNextEpisodeAction = hasNextEpisodeAction,
        backButtonFocusRequester = backButtonFocusRequester,
        playPauseFocusRequester = playPauseFocusRequester,
        seekBarFocusRequester = seekBarFocusRequester,
        speedFocusRequester = speedFocusRequester,
        zoomFocusRequester = zoomFocusRequester,
        hdrFocusRequester = hdrFocusRequester,
        sourcesFocusRequester = sourcesFocusRequester,
        episodesFocusRequester = episodesFocusRequester,
        audioSubsFocusRequester = audioSubsFocusRequester,
        nextEpFocusRequester = nextEpFocusRequester,
        actionRowListState = actionRowListState,
        onFocusBottomActionRow = onFocusBottomActionRow,
        onActionFocused = onActionFocused,
        onBackClick = onBackClick,
        onCycleHdrToSdrMode = onCycleHdrToSdrMode,
        onOpenSources = onOpenSources,
        onOpenEpisodes = onOpenEpisodes,
        onOpenAudioSubs = onOpenAudioSubs
    )
}

@Composable
private fun PlayerSkipRecapPrompt(
    engine: CineVaultExoEngine,
    suppressed: Boolean
) {
    val skipPromptsVisible by engine.skipPromptsVisible.collectAsState()
    val shouldShowSkipRecap by engine.shouldShowSkipRecap.collectAsState()
    AnimatedVisibility(
        visible = skipPromptsVisible && shouldShowSkipRecap && !suppressed,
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
}

@Composable
private fun PlayerUpNextPrompt(
    visible: Boolean,
    engine: CineVaultExoEngine,
    label: String,
    stillUrl: String?,
    overview: String?,
    playNowFocusRequester: FocusRequester
) {
    val countdown by engine.nextEpisodeCountdown.collectAsState()
    val totalCountdown by engine.nextEpisodeCountdownTotal.collectAsState()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(180))
    ) {
        UpNextTVCard(
            label = label,
            stillUrl = stillUrl,
            overview = overview,
            countdown = countdown ?: 0,
            totalCountdown = totalCountdown,
            isCompact = false,
            playNowFocusRequester = playNowFocusRequester,
            onPlayNow = { engine.triggerNextEpisodeNow() },
            onCancel = { engine.cancelNextEpisodeAutoPlay() }
        )
    }
}
