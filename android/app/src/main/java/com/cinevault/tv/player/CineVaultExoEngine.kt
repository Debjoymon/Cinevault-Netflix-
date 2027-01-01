package com.cinevault.tv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoTimeoutException
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.session.MediaSession
import com.cinevault.tv.model.SubtitleTrackItem
import io.github.peerless2012.ass.media.AssHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.ceil

@OptIn(UnstableApi::class)
class CineVaultExoEngine(
    context: Context,
    private val streamDataSourceManager: StreamDataSourceManager,
    streamUrl: String,
    val title: String,
    val subtitle: String?,
    private val resumeTimeSeconds: Double?,
    private val hasNextEpisode: Boolean,
    initialExternalSubtitles: List<SubtitleTrackItem>,
    private val onSaveProgress: ((Double, Double) -> Unit)?,
    private val onPlayNextEpisode: (() -> Unit)?,
    private val onError: ((String) -> Unit)?,
    val audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    val audioPassthroughEnabled: Boolean = true,
    val hdrToSdrMode: HdrToSdrMode = HdrToSdrMode.OFF,
    val disableVideoEffects: Boolean = false,
    val libassEnabled: Boolean = true,
    val libassRenderMode: LibassRenderMode = LibassRenderMode.defaultForDevice(),
    initialStartPositionMs: Long? = null,
    private val initialPlayWhenReady: Boolean = true,
    initialPlaybackSpeed: Float = 1.0f,
    initialSelectedExternalSubtitle: SubtitleTrackItem? = null,
    initialCachedExternalSubtitleId: String? = null,
    initialCachedExternalSubtitleUri: String? = null,
    initialCachedExternalSubtitleMime: String? = null,
    initialSubtitleOffsetMs: Long = 0L,
    private val onSubtitleOffsetChanged: ((Long) -> Unit)? = null,
    private val autoSyncExternalSubtitles: Boolean = true,
    initialZoomedFill: Boolean = false,
    private val onZoomFillChanged: ((Boolean) -> Unit)? = null,
    private val preferredSubtitleLanguages: List<String> = emptyList(),
    private val subtitlesOffByDefault: Boolean = false,
    initialShowControls: Boolean = true,
    private val preferSafeStereoAudio: Boolean = false,
    private val preferSoftwareAudioCodec: Boolean = false,
    private val disableAsyncMediaCodec: Boolean = false,
    autoPrepare: Boolean = true,
    bypassParallelRam: Boolean = false,
    private val parallelRamSession: ParallelRamSession? = null,
    private val bufferConfig: ExoBufferConfig = ExoBufferConfig.forDevice(context),
    private val onTimeoutError: ((String) -> Unit)? = null,
    private val onPlaybackStalled: (() -> Unit)? = null,
    private val onRecoverableRuntimeError: ((String) -> Unit)? = null,
    private val onRecoverableAudioError: ((isAudioTrackError: Boolean, codecLabel: String?) -> Boolean)? = null,
    private val onVideoEffectsFallback: ((String) -> Unit)? = null,
    private val recapStartSeconds: Double? = null,
    private val recapEndSeconds: Double? = null,
    private val requestHeaders: Map<String, String> = emptyMap(),
    private val forcedMimeType: String? = null,
    private val knownStreamSizeBytes: Long = 0L,
    private val onContainerRetry: ((newUrl: String?, forcedMimeType: String?, disableLibass: Boolean, banner: String) -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs = context.getSharedPreferences("cinevault_player_prefs", Context.MODE_PRIVATE)

    private var currentStreamUrl: String = streamUrl
    private var attachedExternalSubtitle: SubtitleTrackItem? = initialSelectedExternalSubtitle
    private var cachedExternalSubtitleId: String? = initialCachedExternalSubtitleId
    private var cachedExternalSubtitleUri: String? = initialCachedExternalSubtitleUri
    private var cachedExternalSubtitleMime: String? = initialCachedExternalSubtitleMime
    private val requestedStartPositionMs: Long = when {
        initialStartPositionMs != null -> initialStartPositionMs.coerceAtLeast(0L)
        resumeTimeSeconds != null && resumeTimeSeconds > 1.0 -> (resumeTimeSeconds * 1000.0).toLong()
        else -> 0L
    }
    private val shouldShowResumeBanner: Boolean =
        initialStartPositionMs == null && (resumeTimeSeconds ?: 0.0) > 5.0
    private var preservedPositionMs: Long = requestedStartPositionMs
    private var wasPlayingBeforeAudioError: Boolean = initialPlayWhenReady

    val exoPlayer: ExoPlayer
    val assHandler: AssHandler?
    val usesLibassOverlay: Boolean
    private val mediaSession: MediaSession?
    private val analyticsListener: AnalyticsListener
    private val playerListener: Player.Listener

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(true)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _currentTimeSeconds = MutableStateFlow(requestedStartPositionMs / 1000.0)
    val currentTimeSeconds: StateFlow<Double> = _currentTimeSeconds.asStateFlow()

    private val _durationSeconds = MutableStateFlow(0.0)
    val durationSeconds: StateFlow<Double> = _durationSeconds.asStateFlow()

    private val _hasRenderedFirstFrame = MutableStateFlow(false)
    val hasRenderedFirstFrame: StateFlow<Boolean> = _hasRenderedFirstFrame.asStateFlow()

    private val _showControls = MutableStateFlow(initialShowControls)
    val showControls: StateFlow<Boolean> = _showControls.asStateFlow()

    private val _isZoomedFill = MutableStateFlow(initialZoomedFill)
    val isZoomedFill: StateFlow<Boolean> = _isZoomedFill.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(initialPlaybackSpeed)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _skipFlashDirection = MutableStateFlow(0)
    val skipFlashDirection: StateFlow<Int> = _skipFlashDirection.asStateFlow()

    private val _skipFlashSeconds = MutableStateFlow(0)
    val skipFlashSeconds: StateFlow<Int> = _skipFlashSeconds.asStateFlow()

    private val _scrubTargetSeconds = MutableStateFlow<Double?>(null)
    val scrubTargetSeconds: StateFlow<Double?> = _scrubTargetSeconds.asStateFlow()

    private val _scrubDeltaSeconds = MutableStateFlow(0)
    val scrubDeltaSeconds: StateFlow<Int> = _scrubDeltaSeconds.asStateFlow()

    private val _isScrubbing = MutableStateFlow(false)
    val isScrubbing: StateFlow<Boolean> = _isScrubbing.asStateFlow()

    private val _statusBannerText = MutableStateFlow<String?>(null)
    val statusBannerText: StateFlow<String?> = _statusBannerText.asStateFlow()

    private val _shouldShowSkipRecap = MutableStateFlow(false)
    val shouldShowSkipRecap: StateFlow<Boolean> = _shouldShowSkipRecap.asStateFlow()

    private val _skipPromptsVisible = MutableStateFlow(true)
    val skipPromptsVisible: StateFlow<Boolean> = _skipPromptsVisible.asStateFlow()

    private val _showPauseInfo = MutableStateFlow(false)
    val showPauseInfo: StateFlow<Boolean> = _showPauseInfo.asStateFlow()

    private val _nextEpisodeCountdown = MutableStateFlow<Int?>(null)
    val nextEpisodeCountdown: StateFlow<Int?> = _nextEpisodeCountdown.asStateFlow()

    private val _nextEpisodeCountdownTotal = MutableStateFlow(UP_NEXT_CREDITS_WINDOW_SEC)
    val nextEpisodeCountdownTotal: StateFlow<Int> = _nextEpisodeCountdownTotal.asStateFlow()

    private val _nextEpisodeCancelled = MutableStateFlow(false)
    val nextEpisodeCancelled: StateFlow<Boolean> = _nextEpisodeCancelled.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<ExoTrackOption>>(emptyList())
    val audioTracks: StateFlow<List<ExoTrackOption>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<ExoTrackOption>>(emptyList())
    val subtitleTracks: StateFlow<List<ExoTrackOption>> = _subtitleTracks.asStateFlow()

    private val _hasSelectedSubtitle = MutableStateFlow(initialSelectedExternalSubtitle != null)
    val hasSelectedSubtitle: StateFlow<Boolean> = _hasSelectedSubtitle.asStateFlow()

    private val _externalSubtitles = MutableStateFlow(initialExternalSubtitles)
    val externalSubtitles: StateFlow<List<SubtitleTrackItem>> = _externalSubtitles.asStateFlow()

    private val _selectedExternalSubtitleId = MutableStateFlow<String?>(initialSelectedExternalSubtitle?.id)
    val selectedExternalSubtitleId: StateFlow<String?> = _selectedExternalSubtitleId.asStateFlow()

    private val clampedInitialSubtitleOffsetMs = clampSubtitleOffsetMs(initialSubtitleOffsetMs)
    private val subtitleOffsetUs = AtomicLong(clampedInitialSubtitleOffsetMs * 1_000L)
    private val _subtitleOffsetMs = MutableStateFlow(clampedInitialSubtitleOffsetMs)
    val subtitleOffsetMs: StateFlow<Long> = _subtitleOffsetMs.asStateFlow()

    private val _isAutoSyncingSubtitles = MutableStateFlow(false)
    val isAutoSyncingSubtitles: StateFlow<Boolean> = _isAutoSyncingSubtitles.asStateFlow()

    private val _canAutoSyncExternalSubtitle = MutableStateFlow(false)
    val canAutoSyncExternalSubtitle: StateFlow<Boolean> = _canAutoSyncExternalSubtitle.asStateFlow()

    private val embeddedCueOnsetsMs = ArrayList<Long>(48)
    @Volatile
    private var cachedExternalCueStartTimesMs: List<Long> = emptyList()
    private var autoSyncProbeJob: Job? = null
    private var autoSyncProbeTargetSub: SubtitleTrackItem? = null
    private var autoSyncProbeFreshSamples: Int = 0
    @Volatile
    private var isProbingEmbeddedForAutoSync: Boolean = false
    private var lastObservedEmbeddedCueTexts: Set<String> = emptySet()
    @Volatile
    private var isEmbeddedTextTrackSelected: Boolean = false

    @Volatile
    private var textOutputRef: TextOutput? = null
    @Volatile
    private var textOutputHandler: Handler? = null

    private val _isLoadingExternalSubtitle = MutableStateFlow(false)
    val isLoadingExternalSubtitle: StateFlow<Boolean> = _isLoadingExternalSubtitle.asStateFlow()

    private val _isSoftwareAudioDecoder = MutableStateFlow(false)
    val isSoftwareAudioDecoder: StateFlow<Boolean> = _isSoftwareAudioDecoder.asStateFlow()

    private val _isFfmpegAudioDecoder = MutableStateFlow(false)
    val isFfmpegAudioDecoder: StateFlow<Boolean> = _isFfmpegAudioDecoder.asStateFlow()

    private val _audioPlaybackError = MutableStateFlow<AudioPlaybackError?>(null)
    val audioPlaybackError: StateFlow<AudioPlaybackError?> = _audioPlaybackError.asStateFlow()

    private val _playbackTechBadges = MutableStateFlow<List<String>>(emptyList())
    val playbackTechBadges: StateFlow<List<String>> = _playbackTechBadges.asStateFlow()

    private var activeAudioDecoderName: String? = null
    @Volatile
    private var resolvedContentLengthBytes: Long = 0L
    private var activeVideoFormat: Format? = null
    private var didShowResumeBanner = !shouldShowResumeBanner
    private var recapDismissed = false
    private var didUserOverrideSubtitleInSession = initialSelectedExternalSubtitle != null
    private var didAutoSelectPreferredExternal = false
    private val attemptedAutoExternalIds = mutableSetOf<String>()
    private var lastSavedProgressTime = -100.0
    @Volatile
    private var isReleased = false
    val isEngineReleased: Boolean
        get() = isReleased
    private var hasPrepared = false
    private var hasReportedStartStall = false
    private var stalledAtStartSinceMs = 0L
    private var stallCheckBaselinePosMs = -1L
    private var noFrameSinceMs = 0L
    private var midBufferStallSinceMs = 0L
    private var midBufferLastBufferedMs = -1L
    private var midBufferRecoveryCount = 0
    private var consecutiveHeavyFrameDropEvents = 0
    private val audioSyncDriftTracker = AudioSyncDriftTracker()
    private var audioSwitchSeekRestoreJob: Job? = null
    private var audioSwitchWatchdogActive = false
    private var audioSwitchWatchdogTargetPosMs = 0L
    private var audioSwitchWatchdogStartFrames = -1
    private var audioSwitchWatchdogSinceMs = 0L
    private var audioSwitchWatchdogRecovered = false
    private var behindLiveWindowRetries = 0
    private var pendingAutoTrackOverride = false
    private var containerProbeInFlight = false

    private var autoHideJob: Job? = null
    private var pauseInfoJob: Job? = null
    private var skipPromptsHideJob: Job? = null
    private var flashJob: Job? = null
    private var pendingSeekJob: Job? = null
    private var scrubBarHideJob: Job? = null
    private var bannerJob: Job? = null
    private var countdownJob: Job? = null
    private var tickerJob: Job? = null
    private var externalSubLoadJob: Job? = null

    private var lastAudioGroups: List<Tracks.Group> = emptyList()
    private var lastTextGroups: List<Tracks.Group> = emptyList()

    init {
        val wired = buildWiredExoPlayer(
            context = context,
            streamDataSourceManager = streamDataSourceManager,
            primaryStreamUrl = currentStreamUrl,
            requestHeaders = requestHeaders,
            audioDecoderMode = audioDecoderMode,
            audioPassthroughEnabled = audioPassthroughEnabled,
            hdrToSdrMode = hdrToSdrMode,
            disableVideoEffects = disableVideoEffects,
            libassEnabled = libassEnabled,
            libassRenderMode = libassRenderMode,
            preferSafeStereoAudio = preferSafeStereoAudio,
            preferSoftwareAudioCodec = preferSoftwareAudioCodec,
            disableAsyncMediaCodec = disableAsyncMediaCodec,
            bypassParallelRam = bypassParallelRam,
            parallelRamSession = parallelRamSession,
            bufferConfig = bufferConfig,
            subtitleOffsetUsProvider = { if (isProbingEmbeddedForAutoSync) 0L else subtitleOffsetUs.get() },
            onTextOutputBound = { output, handler ->
                textOutputRef = output
                textOutputHandler = handler
            },
            onOffsetChanged = { postClearTextOutput() },
            onContentLengthResolved = { bytes ->
                if (!isReleased && bytes > resolvedContentLengthBytes) {
                    val wasEmpty = resolvedContentLengthBytes <= 0L
                    resolvedContentLengthBytes = bytes
                    if (wasEmpty) {
                        scope.launch {
                            if (!isReleased && exoPlayer.playbackState == Player.STATE_READY) {
                                refreshTracks(exoPlayer.currentTracks)
                            }
                        }
                    }
                }
            }
        )
        exoPlayer = wired.exoPlayer
        assHandler = wired.assHandler
        usesLibassOverlay = wired.usesLibassOverlay

        applySavedLanguagePreferences()
        if (attachedExternalSubtitle != null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }

        analyticsListener = object : AnalyticsListener {
            override fun onVideoInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                if (isReleased) return
                activeVideoFormat = format
                refreshTracks(exoPlayer.currentTracks)
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                if (isReleased) return
                val isFfmpeg = decoderName.startsWith("ffmpeg", ignoreCase = true)
                val isSoftware = isFfmpeg ||
                    decoderName.startsWith("c2.android.", ignoreCase = true) ||
                    decoderName.startsWith("omx.google.", ignoreCase = true) ||
                    decoderName.contains(".sw.", ignoreCase = true)
                activeAudioDecoderName = decoderName
                _isFfmpegAudioDecoder.value = isFfmpeg
                _isSoftwareAudioDecoder.value = isSoftware
            }

            override fun onAudioDecoderReleased(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String
            ) {
                if (isReleased) return
                if (activeAudioDecoderName == decoderName) {
                    activeAudioDecoderName = null
                    _isFfmpegAudioDecoder.value = false
                    _isSoftwareAudioDecoder.value = false
                }
            }

            override fun onAudioDisabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters
            ) {
                if (isReleased) return
                activeAudioDecoderName = null
                _isFfmpegAudioDecoder.value = false
                _isSoftwareAudioDecoder.value = false
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long
            ) {
                if (isReleased ||
                    !_isPlaying.value ||
                    !_hasRenderedFirstFrame.value ||
                    _isScrubbing.value ||
                    _audioPlaybackError.value != null ||
                    audioSwitchWatchdogActive
                ) {
                    return
                }
                if (audioSyncDriftTracker.recordAudioUnderrun(
                        nowMs = SystemClock.elapsedRealtime(),
                        elapsedSinceLastFeedMs = elapsedSinceLastFeedMs
                    )
                ) {
                    performAlignedResyncSeek(
                        targetPosMs = currentPositionMs(),
                        resumePlaying = exoPlayer.playWhenReady,
                        startSwitchWatchdog = false
                    )
                }
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkError: Exception
            ) {
                if (isReleased ||
                    !_isPlaying.value ||
                    !_hasRenderedFirstFrame.value ||
                    _isScrubbing.value ||
                    _audioPlaybackError.value != null
                ) {
                    return
                }
                val now = SystemClock.elapsedRealtime()
                if (audioSyncDriftTracker.canResyncNow(now)) {
                    audioSyncDriftTracker.recordResyncPerformed(now)
                    performAlignedResyncSeek(
                        targetPosMs = currentPositionMs(),
                        resumePlaying = exoPlayer.playWhenReady,
                        startSwitchWatchdog = false
                    )
                }
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long
            ) {
                if (isReleased ||
                    !_isPlaying.value ||
                    !_hasRenderedFirstFrame.value ||
                    _isScrubbing.value ||
                    _audioPlaybackError.value != null
                ) {
                    consecutiveHeavyFrameDropEvents = 0
                    return
                }
                val canFallbackEffects = hdrToSdrMode.isSdrConversionEnabled &&
                    !disableVideoEffects &&
                    onVideoEffectsFallback != null
                if (canFallbackEffects) {
                    if (droppedFrames >= 25 && elapsedMs in 1L..3_000L) {
                        consecutiveHeavyFrameDropEvents += 1
                        if (consecutiveHeavyFrameDropEvents >= 2) {
                            consecutiveHeavyFrameDropEvents = 0
                            capturePlaybackPosition()
                            onVideoEffectsFallback?.invoke("Heavy frame drops with GPU effects")
                        }
                    } else {
                        consecutiveHeavyFrameDropEvents = 0
                    }
                    return
                }
                consecutiveHeavyFrameDropEvents = 0
                if (!audioSwitchWatchdogActive &&
                    audioSyncDriftTracker.recordVideoFrameDropBurst(
                        nowMs = SystemClock.elapsedRealtime(),
                        droppedFrames = droppedFrames,
                        elapsedMs = elapsedMs
                    )
                ) {
                    performAlignedResyncSeek(
                        targetPosMs = currentPositionMs(),
                        resumePlaying = exoPlayer.playWhenReady,
                        startSwitchWatchdog = false
                    )
                }
            }
        }
        exoPlayer.addAnalyticsListener(analyticsListener)

        mediaSession = runCatching {
            MediaSession.Builder(context, exoPlayer)
                .setId("CineVaultTV_${UUID.randomUUID()}")
                .build()
        }.getOrNull()

        playerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (isReleased) return
                consecutiveHeavyFrameDropEvents = 0
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _isBuffering.value = true
                        ensureTickerRunning()
                        cancelPauseInfo()
                    }
                    Player.STATE_READY -> {
                        _isBuffering.value = false
                        _audioPlaybackError.value = null
                        midBufferStallSinceMs = 0L
                        midBufferLastBufferedMs = -1L
                        midBufferRecoveryCount = 0
                        parallelRamSession?.notifyPlaybackStarted()
                        updatePositionAndDuration()
                        showInitialResumeBannerIfNeeded()
                        refreshTracks(exoPlayer.currentTracks)
                        syncPauseInfoTimer()
                    }
                    Player.STATE_ENDED -> {
                        _isBuffering.value = false
                        _isPlaying.value = false
                        audioSwitchWatchdogActive = false
                        restoreExactSeekParameters()
                        cancelPauseInfo()
                        persistCurrentProgress(force = true)
                        if (hasNextEpisode && !_nextEpisodeCancelled.value) {
                            val existing = _nextEpisodeCountdown.value
                            when {
                                existing != null && existing <= 1 -> triggerNextEpisodeNow()
                                existing != null && existing in 2..6 -> startEndOfEpisodeCountdown(existing)
                                else -> startEndOfEpisodeCountdown(5)
                            }
                        } else {
                            showControlsTemporarily(keepVisibleIfPaused = true)
                        }
                    }
                    Player.STATE_IDLE -> {
                        _isBuffering.value = false
                        audioSwitchWatchdogActive = false
                        restoreExactSeekParameters()
                        cancelPauseInfo()
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (isReleased) return
                _isPlaying.value = playing
                if (playing) {
                    parallelRamSession?.setPaused(false)
                    ensureTickerRunning()
                } else {
                    persistCurrentProgress(force = true)
                }
                syncAutoHideTimer()
                syncPauseInfoTimer()
            }

            override fun onRenderedFirstFrame() {
                if (isReleased) return
                _hasRenderedFirstFrame.value = true
                _isBuffering.value = false
                behindLiveWindowRetries = 0
                parallelRamSession?.notifyPlaybackStarted()
                maybeAutoSelectPreferredExternalSubtitle()
                syncPauseInfoTimer()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (isReleased) return
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    restoreExactSeekParameters()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (isReleased) return
                refreshTracks(tracks)
                refreshCanAutoSyncState()
            }

            override fun onCues(cueGroup: CueGroup) {
                if (isReleased) return
                if (cueGroup.cues.isEmpty()) {
                    lastObservedEmbeddedCueTexts = emptySet()
                    return
                }
                val currentCueSignature = cueGroup.cues.mapNotNull { cue ->
                    when {
                        !cue.text.isNullOrBlank() -> cue.text.toString().trim()
                        cue.bitmap != null -> "<bmp:${cue.bitmap.hashCode()}>"
                        else -> null
                    }
                }.toSet()
                if (currentCueSignature.isEmpty()) {
                    lastObservedEmbeddedCueTexts = emptySet()
                    return
                }
                val observingEmbedded = isEmbeddedTextTrackSelected &&
                    (attachedExternalSubtitle == null || isProbingEmbeddedForAutoSync)
                if (!observingEmbedded) return
                val hasNewCueLine = currentCueSignature.any { it !in lastObservedEmbeddedCueTexts }
                lastObservedEmbeddedCueTexts = currentCueSignature
                if (!hasNewCueLine) return
                val posMs = currentPositionMs()
                if (posMs <= 0L) return
                // Undo any active SubtitleOffsetRenderer shift so embedded onset reflects true media time
                val appliedOffsetMs = if (isProbingEmbeddedForAutoSync) 0L else _subtitleOffsetMs.value
                val fallbackMediaPosMs = (posMs - appliedOffsetMs).coerceAtLeast(0L)
                val cuePresMs = cueGroup.presentationTimeUs.takeIf { it != C.TIME_UNSET && it > 0L }?.div(1_000L)
                val trueMediaPosMs = if (cuePresMs != null && abs(cuePresMs - fallbackMediaPosMs) <= 12_000L) {
                    cuePresMs
                } else {
                    fallbackMediaPosMs
                }
                if (embeddedCueOnsetsMs.none { abs(it - trueMediaPosMs) < 250L }) {
                    embeddedCueOnsetsMs.add(trueMediaPosMs)
                    if (embeddedCueOnsetsMs.size > 48) {
                        embeddedCueOnsetsMs.removeAt(0)
                    }
                    if (isProbingEmbeddedForAutoSync) {
                        autoSyncProbeFreshSamples += 1
                        val externalTimes = cachedExternalCueStartTimesMs
                        if (embeddedCueOnsetsMs.size >= SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT &&
                            autoSyncProbeFreshSamples >= 3
                        ) {
                            val estimate = SubtitleAutoSyncEstimator.estimateOffsetMs(
                                embeddedOnsetsMs = embeddedCueOnsetsMs,
                                externalCueStartTimesMs = externalTimes
                            )
                            if (estimate != null || autoSyncProbeFreshSamples >= 12) {
                                completeAutoSyncProbe()
                            }
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isReleased) return
                _isBuffering.value = false
                _isPlaying.value = false

                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW &&
                    behindLiveWindowRetries < 2
                ) {
                    behindLiveWindowRetries += 1
                    resetStartStallWatchdog()
                    runCatching {
                        exoPlayer.seekToDefaultPosition()
                        exoPlayer.prepare()
                        exoPlayer.play()
                    }.onFailure {
                        val msg = ExoTrackMetadataHelper.formatPlaybackErrorMessage(error)
                        onError?.invoke(msg)
                    }
                    return
                }

                if (error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT) {
                    val timeoutCause = error.cause as? ExoTimeoutException
                    if (timeoutCause?.timeoutOperation == ExoTimeoutException.TIMEOUT_OPERATION_RELEASE) {
                        return
                    }
                    capturePlaybackPosition()
                    val operationDetail = when (timeoutCause?.timeoutOperation) {
                        ExoTimeoutException.TIMEOUT_OPERATION_DETACH_SURFACE ->
                            "Detaching video surface timed out"
                        ExoTimeoutException.TIMEOUT_OPERATION_SET_FOREGROUND_MODE ->
                            "Player foreground transition timed out"
                        else ->
                            ExoTrackMetadataHelper.formatCauseDetail(error.cause, error.localizedMessage)
                                ?: "Playback thread timed out waiting on the decoder"
                    }
                    val msg = "${error.errorCodeName}: $operationDetail"
                    if (onTimeoutError != null) {
                        onTimeoutError.invoke(msg)
                    } else {
                        onError?.invoke(msg)
                    }
                    return
                }

                val isAudioTrackError = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                    error.errorCode in 5000..5999
                val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES

                val exoError = error as? ExoPlaybackException
                val rendererIsAudio = exoError != null &&
                    exoError.type == ExoPlaybackException.TYPE_RENDERER &&
                    (
                        exoError.rendererFormat?.sampleMimeType?.startsWith("audio/") == true ||
                            exoError.rendererName?.contains("Audio", ignoreCase = true) == true
                        )
                val causeName = error.cause?.javaClass?.simpleName.orEmpty()
                val causeIsAudio = causeName.contains("Audio", ignoreCase = true) ||
                    causeName.contains("Ffmpeg", ignoreCase = true)

                if (isAudioTrackError || (isDecoderError && (rendererIsAudio || causeIsAudio))) {
                    capturePlaybackPosition()
                    wasPlayingBeforeAudioError = true
                    val failedTrack = _audioTracks.value.firstOrNull { it.isSelected }?.displayName
                    val codecName = ExoTrackMetadataHelper.audioCodecLabel(exoError?.rendererFormat?.sampleMimeType)
                    if (onRecoverableAudioError?.invoke(isAudioTrackError, codecName) == true) {
                        return
                    }
                    val headline = when {
                        isAudioTrackError && audioPassthroughEnabled ->
                            "Your TV or receiver rejected this ${codecName ?: "audio"} output."
                        isAudioTrackError ->
                            "Audio output could not be initialized for this track."
                        codecName != null ->
                            "Unable to decode $codecName audio with the current decoder."
                        else ->
                            "This audio track could not be played with the current decoder."
                    }
                    val detail = ExoTrackMetadataHelper.formatCauseDetail(error.cause, error.localizedMessage)
                        ?: error.localizedMessage
                        ?: error.errorCodeName
                    _audioPlaybackError.value = AudioPlaybackError(
                        message = headline,
                        detail = detail,
                        failedTrackLabel = failedTrack,
                        isAudioTrackError = isAudioTrackError
                    )
                    return
                }

                if (isDecoderError && onRecoverableRuntimeError != null) {
                    capturePlaybackPosition()
                    onRecoverableRuntimeError.invoke(ExoTrackMetadataHelper.formatPlaybackErrorMessage(error))
                    return
                }

                if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED &&
                    libassEnabled &&
                    onContainerRetry != null
                ) {
                    capturePlaybackPosition()
                    onContainerRetry.invoke(null, forcedMimeType, true, "Retrying with standard container reader")
                    return
                }

                if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED &&
                    !containerProbeInFlight
                ) {
                    containerProbeInFlight = true
                    _isBuffering.value = true
                    capturePlaybackPosition()
                    val fallbackMsg = ExoTrackMetadataHelper.formatPlaybackErrorMessage(error)
                    val probeUrl = currentStreamUrl
                    val probeHeaders = requestHeaders
                    scope.launch {
                        val probe = withContext(Dispatchers.IO) {
                            streamDataSourceManager.probeStream(probeUrl, probeHeaders)
                        }
                        if (isReleased) return@launch
                        containerProbeInFlight = false
                        _isBuffering.value = false

                        val retryCb = onContainerRetry
                        if (probe != null && retryCb != null) {
                            val detectedMime = probe.detectedMimeType
                            if (detectedMime != null && detectedMime != forcedMimeType) {
                                val nextUrl = probe.finalUrl.takeIf {
                                    it.isNotBlank() &&
                                        it != probeUrl &&
                                        (it.startsWith("http://", ignoreCase = true) ||
                                            it.startsWith("https://", ignoreCase = true))
                                }
                                val label = if (detectedMime == MimeTypes.APPLICATION_M3U8) "HLS" else "DASH"
                                retryCb.invoke(nextUrl, detectedMime, false, "Detected $label stream · Retrying")
                                return@launch
                            }
                            if ((probe.looksLikeVideoContainer || probe.isBinaryData) && libassEnabled) {
                                retryCb.invoke(null, forcedMimeType, true, "Retrying with standard container reader")
                                return@launch
                            }
                        } else if (probe == null && retryCb != null && libassEnabled) {
                            retryCb.invoke(null, forcedMimeType, true, "Retrying with standard container reader")
                            return@launch
                        }

                        val friendlyError = ExoTrackMetadataHelper.buildContainerUnsupportedMessage(probe, fallbackMsg)
                        onError?.invoke(friendlyError)
                    }
                    return
                }

                val msg = ExoTrackMetadataHelper.formatPlaybackErrorMessage(error)
                val isVideoEffectsError = error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED
                if (isVideoEffectsError && hdrToSdrMode.isSdrConversionEnabled && !disableVideoEffects && onVideoEffectsFallback != null) {
                    capturePlaybackPosition()
                    onVideoEffectsFallback.invoke(msg)
                    return
                }
                val isRuntimeCheckError = error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK ||
                    error.errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED ||
                    exoError?.type == ExoPlaybackException.TYPE_UNEXPECTED
                if (isRuntimeCheckError && onRecoverableRuntimeError != null) {
                    capturePlaybackPosition()
                    onRecoverableRuntimeError.invoke(msg)
                    return
                }

                val isRecoverableIoError = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                if (isRecoverableIoError && !bypassParallelRam && onTimeoutError != null) {
                    val httpCode = generateSequence(error.cause) { it.cause }
                        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                        .firstOrNull()
                        ?.responseCode
                    if (httpCode != 404 && httpCode != 410) {
                        capturePlaybackPosition()
                        onTimeoutError.invoke(msg)
                        return
                    }
                }

                onError?.invoke(msg)
            }
        }
        exoPlayer.addListener(playerListener)

        prepareMediaItem(streamUrl, attachedExternalSubtitle, startPositionMs = requestedStartPositionMs)
        if (abs(initialPlaybackSpeed - 1.0f) >= 0.01f) {
            exoPlayer.setPlaybackSpeed(initialPlaybackSpeed)
        }
        exoPlayer.playWhenReady = initialPlayWhenReady
        if (autoPrepare) {
            startPlayback()
        }
        startTicker()
        syncAutoHideTimer()
    }

    fun startPlayback() {
        if (isReleased || hasPrepared) return
        hasPrepared = true
        parallelRamSession?.setPaused(false)
        ensureTickerRunning()
        exoPlayer.playWhenReady = initialPlayWhenReady
        exoPlayer.prepare()
    }

    fun pauseForLifecycle() {
        if (isReleased) return
        commitPendingSeekIfAny()
        runCatching { exoPlayer.pause() }
        persistCurrentProgress(force = true)
        tickerJob?.cancel()
        tickerJob = null
        parallelRamSession?.setPaused(true)
    }

    fun onAppResumedFromLifecycle() {
        if (isReleased) return
        parallelRamSession?.setPaused(false)
        if (_isPlaying.value || _isBuffering.value || exoPlayer.playWhenReady) {
            ensureTickerRunning()
        }
    }

    private fun prepareMediaItem(
        url: String,
        externalSub: SubtitleTrackItem?,
        startPositionMs: Long
    ) {
        val resolvedStreamMime = forcedMimeType ?: ExoTrackMetadataHelper.inferStreamMimeFromUrl(url)
        val builder = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply {
                if (resolvedStreamMime != null) {
                    setMimeType(resolvedStreamMime)
                }
            }
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .build()
            )

        if (externalSub != null) {
            ExternalSubtitleLoader.buildSubtitleConfiguration(
                externalSub = externalSub,
                cachedId = cachedExternalSubtitleId,
                cachedUri = cachedExternalSubtitleUri,
                cachedMime = cachedExternalSubtitleMime
            )?.let { subConfig ->
                builder.setSubtitleConfigurations(listOf(subConfig))
            }
        }

        if (startPositionMs > 0L) {
            preservedPositionMs = startPositionMs
            exoPlayer.setMediaItem(builder.build(), startPositionMs)
        } else {
            exoPlayer.setMediaItem(builder.build())
        }
    }

    private fun resetStartStallWatchdog() {
        hasReportedStartStall = false
        stalledAtStartSinceMs = 0L
        stallCheckBaselinePosMs = -1L
        noFrameSinceMs = 0L
    }

    private fun ensureTickerRunning() {
        if (isReleased) return
        if (tickerJob?.isActive != true) {
            startTicker()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && !isReleased) {
                updatePositionAndDuration()
                val cur = _currentTimeSeconds.value
                val dur = _durationSeconds.value
                if (dur > 30.0 && cur >= 5.0 && abs(cur - lastSavedProgressTime) >= PROGRESS_SAVE_INTERVAL_SEC) {
                    persistCurrentProgress(force = false)
                }
                checkNearEndNextEpisodeCountdown()
                checkStartStall()
                checkAudioSwitchStall()
                checkMidPlaybackBufferStall()
                // Sleep completely (0% Main-thread wakeups) when paused & idle.
                val shouldKeepTicking = _isPlaying.value ||
                    _isBuffering.value ||
                    exoPlayer.playWhenReady ||
                    audioSwitchWatchdogActive ||
                    _nextEpisodeCountdown.value != null
                if (!shouldKeepTicking) {
                    break
                }
                delay(350L)
            }
        }
    }

    private fun currentRenderedVideoFrames(): Int {
        if (isReleased) return -1
        val counters = exoPlayer.videoDecoderCounters ?: return -1
        counters.ensureUpdated()
        return counters.renderedOutputBufferCount
    }

    private fun checkAudioSwitchStall() {
        if (isReleased || !audioSwitchWatchdogActive || _audioPlaybackError.value != null) {
            return
        }
        if (!exoPlayer.playWhenReady) {
            audioSwitchWatchdogSinceMs = 0L
            return
        }
        val state = exoPlayer.playbackState
        if (state != Player.STATE_READY && state != Player.STATE_BUFFERING) {
            audioSwitchWatchdogActive = false
            audioSwitchWatchdogSinceMs = 0L
            return
        }
        if (state == Player.STATE_READY &&
            exoPlayer.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
        ) {
            audioSwitchWatchdogSinceMs = 0L
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (audioSwitchWatchdogSinceMs == 0L) {
            audioSwitchWatchdogSinceMs = now
            return
        }
        val nowFrames = currentRenderedVideoFrames()
        // Disarm ONLY when real decoded video frames are actually advancing on screen
        // (audio clock advancing while video is frozen will no longer fool the watchdog).
        if (audioSwitchWatchdogStartFrames >= 0 && nowFrames >= audioSwitchWatchdogStartFrames + 3) {
            audioSwitchWatchdogActive = false
            audioSwitchWatchdogSinceMs = 0L
            return
        }
        val elapsedMs = now - audioSwitchWatchdogSinceMs
        val readyVideoFrozen = state == Player.STATE_READY && elapsedMs >= AUDIO_SWITCH_STALL_TIMEOUT_MS
        val bufferingStuck = state == Player.STATE_BUFFERING && elapsedMs >= AUDIO_SWITCH_BUFFER_STALL_TIMEOUT_MS
        if (readyVideoFrozen || bufferingStuck) {
            audioSwitchWatchdogActive = false
            audioSwitchWatchdogSinceMs = 0L
            if (!audioSwitchWatchdogRecovered) {
                audioSwitchWatchdogRecovered = true
                val resumePosMs = audioSwitchWatchdogTargetPosMs.takeIf { it > 0L } ?: currentPositionMs()
                restoreExactSeekParameters()
                resetStartStallWatchdog()
                runCatching {
                    // Full pipeline recreate when hardware video decoder wedges after audio switch
                    exoPlayer.stop()
                    prepareMediaItem(currentStreamUrl, attachedExternalSubtitle, startPositionMs = resumePosMs)
                    exoPlayer.setPlaybackSpeed(_playbackSpeed.value)
                    exoPlayer.playWhenReady = true
                    exoPlayer.prepare()
                }
            }
        }
    }

    private fun restoreExactSeekParameters() {
        val job = audioSwitchSeekRestoreJob ?: return
        job.cancel()
        audioSwitchSeekRestoreJob = null
        if (!isReleased) {
            runCatching { exoPlayer.setSeekParameters(SeekParameters.EXACT) }
        }
    }

    private fun scheduleRestoreExactSeekParameters() {
        audioSwitchSeekRestoreJob?.cancel()
        audioSwitchSeekRestoreJob = scope.launch {
            delay(AUDIO_SWITCH_SEEK_RESTORE_MS)
            audioSwitchSeekRestoreJob = null
            if (!isReleased) {
                runCatching { exoPlayer.setSeekParameters(SeekParameters.EXACT) }
            }
        }
    }

    private fun performAlignedResyncSeek(
        targetPosMs: Long,
        resumePlaying: Boolean,
        startSwitchWatchdog: Boolean
    ) {
        if (isReleased) return
        val safePosMs = targetPosMs.coerceAtLeast(0L)
        val durMs = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: (_durationSeconds.value * 1000.0).toLong().coerceAtLeast(0L)
        val resyncSeekMs = computeResyncSeekTargetMs(currentPosMs = safePosMs, durationMs = durMs)
        consecutiveHeavyFrameDropEvents = 0
        audioSyncDriftTracker.recordResyncPerformed(SystemClock.elapsedRealtime())
        if (startSwitchWatchdog) {
            audioSwitchWatchdogActive = true
            audioSwitchWatchdogTargetPosMs = safePosMs
            audioSwitchWatchdogStartFrames = currentRenderedVideoFrames()
            audioSwitchWatchdogSinceMs = SystemClock.elapsedRealtime()
            audioSwitchWatchdogRecovered = false
        }
        ensureTickerRunning()
        runCatching {
            if (resyncSeekMs == safePosMs) {
                // Near t=0 where a distinct seek position isn't possible: cleanly re-prepare so
                // ExoPlayerImplInternal never short-circuits seekToInternal as a same-ms no-op.
                exoPlayer.stop()
                prepareMediaItem(currentStreamUrl, attachedExternalSubtitle, startPositionMs = safePosMs)
                exoPlayer.setPlaybackSpeed(_playbackSpeed.value)
                exoPlayer.playWhenReady = resumePlaying
                exoPlayer.prepare()
            } else {
                // Seeking to a strictly distinct timestamp (typically 1s earlier) with a 6s backward
                // keyframe window guarantees ExoPlayerImplInternal NEVER skips seekToInternal as a
                // same-position no-op, flushes MediaCodecVideoRenderer + DefaultAudioSink +
                // DefaultMediaClock, and resumes immediately from a real I-frame keyframe.
                exoPlayer.setSeekParameters(AUDIO_SWITCH_SEEK_PARAMETERS)
                exoPlayer.seekTo(resyncSeekMs)
                exoPlayer.playWhenReady = resumePlaying
                preservedPositionMs = resyncSeekMs
                scheduleRestoreExactSeekParameters()
            }
        }
    }

    private fun checkMidPlaybackBufferStall() {
        if (isReleased || !_hasRenderedFirstFrame.value || _audioPlaybackError.value != null) {
            midBufferStallSinceMs = 0L
            midBufferLastBufferedMs = -1L
            return
        }
        val isStuckBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING && exoPlayer.playWhenReady
        if (!isStuckBuffering) {
            midBufferStallSinceMs = 0L
            midBufferLastBufferedMs = -1L
            return
        }
        val now = SystemClock.elapsedRealtime()
        val bufferedPosMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
        if (midBufferLastBufferedMs < 0L || bufferedPosMs > midBufferLastBufferedMs + 500L) {
            midBufferLastBufferedMs = bufferedPosMs
            midBufferStallSinceMs = now
            return
        }
        val midStallTimeoutMs = maxOf(
            MID_BUFFER_STALL_TIMEOUT_MS,
            bufferConfig.bufferForPlaybackAfterRebufferMs.toLong() + 10_000L
        )
        if (midBufferStallSinceMs > 0L &&
            now - midBufferStallSinceMs >= midStallTimeoutMs &&
            midBufferRecoveryCount < MAX_MID_BUFFER_RECOVERIES
        ) {
            midBufferRecoveryCount += 1
            midBufferStallSinceMs = now
            midBufferLastBufferedMs = -1L
            val resumePosMs = currentPositionMs()
            showStatusBanner("Reconnecting stream…")
            runCatching {
                exoPlayer.seekTo(resumePosMs)
                exoPlayer.prepare()
                exoPlayer.play()
            }
        }
    }

    private fun checkStartStall() {
        if (isReleased || hasReportedStartStall || _audioPlaybackError.value != null) {
            stalledAtStartSinceMs = 0L
            noFrameSinceMs = 0L
            return
        }
        val isActivelyPlaying = exoPlayer.playbackState == Player.STATE_READY &&
            exoPlayer.playWhenReady &&
            exoPlayer.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        if (!isActivelyPlaying) {
            stalledAtStartSinceMs = 0L
            noFrameSinceMs = 0L
            stallCheckBaselinePosMs = -1L
            return
        }
        val now = SystemClock.elapsedRealtime()
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (!_hasRenderedFirstFrame.value) {
            if (noFrameSinceMs == 0L) noFrameSinceMs = now
        } else {
            noFrameSinceMs = 0L
        }

        if (posMs <= requestedStartPositionMs + 250L &&
            (stallCheckBaselinePosMs < 0L || abs(posMs - stallCheckBaselinePosMs) <= 120L)
        ) {
            if (stallCheckBaselinePosMs < 0L) {
                stallCheckBaselinePosMs = posMs
                stalledAtStartSinceMs = now
            }
        } else {
            stallCheckBaselinePosMs = posMs
            stalledAtStartSinceMs = 0L
        }

        val clockStalled = stalledAtStartSinceMs > 0L && now - stalledAtStartSinceMs >= START_STALL_TIMEOUT_MS
        val videoBlackStalled = noFrameSinceMs > 0L && now - noFrameSinceMs >= START_STALL_TIMEOUT_MS
        if (clockStalled || videoBlackStalled) {
            hasReportedStartStall = true
            stalledAtStartSinceMs = 0L
            noFrameSinceMs = 0L
            capturePlaybackPosition()
            onPlaybackStalled?.invoke()
        }
    }

    private fun updatePositionAndDuration() {
        if (isReleased) return
        val durMs = exoPlayer.duration
        if (durMs != C.TIME_UNSET && durMs > 0L) {
            _durationSeconds.value = durMs / 1000.0
        }
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (posMs > 0L) {
            preservedPositionMs = posMs
            _currentTimeSeconds.value = posMs / 1000.0
        } else if (preservedPositionMs > 0L && _audioPlaybackError.value != null) {
            _currentTimeSeconds.value = preservedPositionMs / 1000.0
        } else {
            _currentTimeSeconds.value = posMs / 1000.0
        }
        updateSkipIntroVisibility()
    }

    private fun capturePlaybackPosition() {
        if (isReleased) return
        val playerPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val flowPos = (_currentTimeSeconds.value * 1000.0).toLong().coerceAtLeast(0L)
        preservedPositionMs = maxOf(playerPos, if (playerPos == 0L) flowPos else playerPos, preservedPositionMs.takeIf { playerPos == 0L } ?: 0L)
        _currentTimeSeconds.value = preservedPositionMs / 1000.0
    }

    fun currentPositionMs(): Long {
        if (isReleased) return preservedPositionMs
        val live = exoPlayer.currentPosition.coerceAtLeast(0L)
        return if (live > 0L) live else preservedPositionMs.coerceAtLeast((_currentTimeSeconds.value * 1000.0).toLong())
    }

    fun bufferedAheadSeconds(): Int {
        if (isReleased) return 0
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val bufMs = exoPlayer.bufferedPosition.coerceAtLeast(posMs)
        return ((bufMs - posMs) / 1_000L).toInt().coerceAtLeast(0)
    }

    fun parallelActiveConnections(): Int {
        if (isReleased) return 0
        return parallelRamSession?.activeConnectionsCount() ?: 0
    }

    fun isParallelRamActive(): Boolean {
        if (isReleased) return false
        return parallelRamSession?.isReady == true
    }

    fun shouldResumePlaying(): Boolean =
        if (isReleased || (_audioPlaybackError.value != null && !canDismissAudioError())) wasPlayingBeforeAudioError else exoPlayer.playWhenReady

    fun currentExternalSubtitle(): SubtitleTrackItem? = attachedExternalSubtitle

    fun currentCachedExternalSubtitle(): Triple<String, String, String>? {
        val id = cachedExternalSubtitleId ?: return null
        val uri = cachedExternalSubtitleUri ?: return null
        val mime = cachedExternalSubtitleMime ?: return null
        return Triple(id, uri, mime)
    }

    fun canDismissAudioError(): Boolean =
        !isReleased && exoPlayer.playbackState != Player.STATE_IDLE && exoPlayer.playerError == null

    fun dismissAudioError() {
        if (isReleased) return
        _audioPlaybackError.value = null
    }

    fun retryAudioPlayback() {
        if (isReleased) return
        val posMs = currentPositionMs()
        _audioPlaybackError.value = null
        resetStartStallWatchdog()
        runCatching {
            prepareMediaItem(currentStreamUrl, attachedExternalSubtitle, startPositionMs = posMs)
            exoPlayer.setPlaybackSpeed(_playbackSpeed.value)
            exoPlayer.playWhenReady = true
            exoPlayer.prepare()
        }.onFailure { err ->
            val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
            onError?.invoke("RETRY_FAILED: $msg")
        }
    }

    private fun showInitialResumeBannerIfNeeded() {
        if (didShowResumeBanner) return
        val resume = resumeTimeSeconds ?: return
        didShowResumeBanner = true
        if (resume > 5.0) {
            showStatusBanner("Resumed from ${formatMediaTime(resume)}")
        }
    }

    private fun resolvedRecapWindow(): ClosedFloatingPointRange<Double>? {
        val start = recapStartSeconds
        val end = recapEndSeconds
        if (start != null && end != null && end > start) {
            return start..end
        }
        return null
    }

    private fun updateSkipIntroVisibility() {
        val cur = _currentTimeSeconds.value
        val recapWindow = resolvedRecapWindow()
        val inRecap = !recapDismissed && recapWindow != null && cur in recapWindow
        val wasEligible = _shouldShowSkipRecap.value
        _shouldShowSkipRecap.value = inRecap
        if (inRecap && !wasEligible) {
            _skipPromptsVisible.value = true
            restartSkipPromptsAutoHideTimer()
        } else if (!inRecap) {
            skipPromptsHideJob?.cancel()
            _skipPromptsVisible.value = false
        }
    }

    private fun restartSkipPromptsAutoHideTimer() {
        skipPromptsHideJob?.cancel()
        if (isReleased || !_shouldShowSkipRecap.value) return
        skipPromptsHideJob = scope.launch {
            delay(SKIP_PROMPT_AUTO_HIDE_MS)
            if (!isReleased && _shouldShowSkipRecap.value) {
                _skipPromptsVisible.value = false
            }
        }
    }

    fun notifyUserInput() {
        if (isReleased) return
        if (_shouldShowSkipRecap.value) {
            _skipPromptsVisible.value = true
            restartSkipPromptsAutoHideTimer()
        }
    }

    private fun cancelPauseInfo() {
        pauseInfoJob?.cancel()
        _showPauseInfo.value = false
    }

    fun dismissPauseInfo() {
        if (isReleased) return
        _showPauseInfo.value = false
        syncPauseInfoTimer()
    }

    private fun syncPauseInfoTimer() {
        pauseInfoJob?.cancel()
        val eligibleToPauseInfo = !isReleased &&
            !_isPlaying.value &&
            !_isBuffering.value &&
            _hasRenderedFirstFrame.value &&
            _audioPlaybackError.value == null &&
            exoPlayer.playbackState == Player.STATE_READY
        if (!eligibleToPauseInfo) {
            _showPauseInfo.value = false
            return
        }
        pauseInfoJob = scope.launch {
            delay(PAUSE_INFO_DELAY_MS)
            if (!isReleased &&
                !_isPlaying.value &&
                !_isBuffering.value &&
                _hasRenderedFirstFrame.value &&
                _audioPlaybackError.value == null &&
                exoPlayer.playbackState == Player.STATE_READY
            ) {
                _showPauseInfo.value = true
            }
        }
    }

    fun play(revealControls: Boolean = true) {
        if (isReleased) return
        commitPendingSeekIfAny()
        parallelRamSession?.setPaused(false)
        ensureTickerRunning()
        exoPlayer.play()
        if (revealControls) {
            showControlsTemporarily()
        } else {
            resetAutoHideTimerIfNeeded()
        }
    }

    fun pause(revealControls: Boolean = true) {
        if (isReleased) return
        commitPendingSeekIfAny()
        exoPlayer.pause()
        persistCurrentProgress(force = true)
        if (revealControls) {
            showControlsTemporarily(keepVisibleIfPaused = true)
        }
    }

    fun togglePlayPause(revealControls: Boolean = true) {
        if (isReleased) return
        if (exoPlayer.isPlaying) pause(revealControls) else play(revealControls)
    }

    fun commitPendingSeekIfAny(): Boolean {
        if (isReleased) return false
        val target = _scrubTargetSeconds.value ?: return false
        val hadUncommitted = pendingSeekJob?.isActive == true
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        scrubBarHideJob?.cancel()
        scrubBarHideJob = null
        if (hadUncommitted) {
            applySeekImmediate(target, revealControls = false)
        }
        _scrubTargetSeconds.value = null
        _scrubDeltaSeconds.value = 0
        _isScrubbing.value = false
        return hadUncommitted
    }

    fun cancelPendingSeek(): Boolean {
        if (isReleased) return false
        val wasScrubbing = _scrubTargetSeconds.value != null || pendingSeekJob?.isActive == true
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        scrubBarHideJob?.cancel()
        scrubBarHideJob = null
        _scrubTargetSeconds.value = null
        _scrubDeltaSeconds.value = 0
        _isScrubbing.value = false
        _skipFlashDirection.value = 0
        _skipFlashSeconds.value = 0
        return wasScrubbing
    }

    private fun applySeekImmediate(seconds: Double, revealControls: Boolean) {
        val dur = _durationSeconds.value
        val clamped = if (dur > 0.0) seconds.coerceIn(0.0, dur) else seconds.coerceAtLeast(0.0)
        consecutiveHeavyFrameDropEvents = 0
        audioSwitchWatchdogActive = false
        audioSwitchWatchdogSinceMs = 0L
        audioSwitchWatchdogStartFrames = -1
        audioSyncDriftTracker.reset()
        restoreExactSeekParameters()
        ensureTickerRunning()
        exoPlayer.seekTo((clamped * 1000.0).toLong())
        preservedPositionMs = (clamped * 1000.0).toLong()
        _currentTimeSeconds.value = clamped
        countdownJob?.cancel()
        _showPauseInfo.value = false
        updateSkipIntroVisibility()
        checkNearEndNextEpisodeCountdown()
        if (revealControls) {
            showControlsTemporarily()
        } else {
            resetAutoHideTimerIfNeeded()
        }
        syncPauseInfoTimer()
    }

    fun seekToSeconds(seconds: Double, revealControls: Boolean = true) {
        if (isReleased) return
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        scrubBarHideJob?.cancel()
        scrubBarHideJob = null
        _scrubTargetSeconds.value = null
        _scrubDeltaSeconds.value = 0
        _isScrubbing.value = false
        applySeekImmediate(seconds, revealControls = revealControls)
    }

    fun skipByProgressive(
        direction: Int,
        repeatCount: Int,
        baseStepSeconds: Double = 10.0,
        showFlash: Boolean = true
    ) {
        val step = computeProgressiveSeekStepSeconds(
            repeatCount = repeatCount,
            durationSeconds = _durationSeconds.value,
            baseStepSeconds = baseStepSeconds
        )
        skipBy(if (direction >= 0) step else -step, showFlash = showFlash)
    }

    fun skipBy(deltaSeconds: Double, showFlash: Boolean = true) {
        if (isReleased) return
        val dur = _durationSeconds.value
        val target = computeNextScrubTargetSeconds(
            currentSeconds = _currentTimeSeconds.value,
            pendingScrubSeconds = _scrubTargetSeconds.value,
            durationSeconds = dur,
            deltaSeconds = deltaSeconds
        )
        val deltaInt = deltaSeconds.toInt()
        val prevDelta = _scrubDeltaSeconds.value
        val nextDelta = if (_scrubTargetSeconds.value != null &&
            ((prevDelta >= 0 && deltaInt >= 0) || (prevDelta <= 0 && deltaInt <= 0))
        ) {
            prevDelta + deltaInt
        } else {
            deltaInt
        }

        _scrubTargetSeconds.value = target
        _scrubDeltaSeconds.value = nextDelta
        _isScrubbing.value = true
        _showPauseInfo.value = false
        resetAutoHideTimerIfNeeded()

        scrubBarHideJob?.cancel()
        pendingSeekJob?.cancel()
        pendingSeekJob = scope.launch {
            delay(SEEK_DEBOUNCE_MS)
            if (isReleased) return@launch
            val commitTarget = _scrubTargetSeconds.value ?: return@launch
            applySeekImmediate(commitTarget, revealControls = false)
            scrubBarHideJob?.cancel()
            scrubBarHideJob = scope.launch {
                delay(SCRUB_BAR_LINGER_MS)
                if (!isReleased && pendingSeekJob?.isActive != true) {
                    _scrubTargetSeconds.value = null
                    _scrubDeltaSeconds.value = 0
                    _isScrubbing.value = false
                }
            }
        }

        if (showFlash) {
            val dir = if (deltaSeconds >= 0) 1 else -1
            _skipFlashSeconds.value = if (_skipFlashDirection.value == dir) {
                _skipFlashSeconds.value + deltaInt
            } else {
                deltaInt
            }
            _skipFlashDirection.value = dir
            flashJob?.cancel()
            flashJob = scope.launch {
                delay(850L)
                if (!isReleased) {
                    _skipFlashDirection.value = 0
                    _skipFlashSeconds.value = 0
                }
            }
        }
    }

    fun skipRecap() {
        if (isReleased) return
        val dur = _durationSeconds.value
        val recapWindow = resolvedRecapWindow() ?: return
        if (dur <= 0.0) return
        recapDismissed = true
        updateSkipIntroVisibility()
        val target = (dur - 5.0).coerceAtMost(recapWindow.endInclusive)
        seekToSeconds(target, revealControls = true)
        showStatusBanner("Skipped Recap")
    }

    fun toggleZoomFill() {
        if (isReleased) return
        val next = !_isZoomedFill.value
        _isZoomedFill.value = next
        onZoomFillChanged?.invoke(next)
        showStatusBanner(if (next) "Zoom: Fill Screen" else "Zoom: Fit Screen")
        resetAutoHideTimerIfNeeded()
    }

    fun setPlaybackSpeed(speed: Float) {
        if (isReleased) return
        val clamped = SUPPORTED_PLAYBACK_SPEEDS.minByOrNull { abs(it - speed) } ?: 1.0f
        exoPlayer.setPlaybackSpeed(clamped)
        _playbackSpeed.value = clamped
        showStatusBanner("Speed: ${formatPlaybackSpeed(clamped)}")
        resetAutoHideTimerIfNeeded()
    }

    fun cyclePlaybackSpeed() {
        if (isReleased) return
        val cur = _playbackSpeed.value
        val curIndex = SUPPORTED_PLAYBACK_SPEEDS.indexOfFirst { abs(it - cur) < 0.05f }
        val nextIndex = if (curIndex < 0) 1 else (curIndex + 1) % SUPPORTED_PLAYBACK_SPEEDS.size
        setPlaybackSpeed(SUPPORTED_PLAYBACK_SPEEDS[nextIndex])
    }

    fun setControlsVisible(visible: Boolean) {
        if (isReleased) return
        _showControls.value = visible
        syncAutoHideTimer()
    }

    fun showControlsTemporarily(keepVisibleIfPaused: Boolean = false) {
        if (isReleased) return
        _showControls.value = true
        if (keepVisibleIfPaused && !_isPlaying.value) {
            autoHideJob?.cancel()
        } else {
            syncAutoHideTimer()
        }
    }

    fun resetAutoHideTimerIfNeeded() {
        if (isReleased) return
        if (_showControls.value) syncAutoHideTimer()
    }

    private fun syncAutoHideTimer() {
        autoHideJob?.cancel()
        if (isReleased || !_showControls.value || !_isPlaying.value) return
        autoHideJob = scope.launch {
            delay(CONTROLS_AUTO_HIDE_MS)
            if (!isReleased && _showControls.value && _isPlaying.value) {
                _showControls.value = false
            }
        }
    }

    fun showStatusBanner(text: String) {
        if (isReleased) return
        _statusBannerText.value = text
        bannerJob?.cancel()
        bannerJob = scope.launch {
            delay(2200L)
            if (!isReleased) {
                _statusBannerText.value = null
            }
        }
    }

    fun cancelNextEpisodeAutoPlay() {
        if (isReleased) return
        _nextEpisodeCancelled.value = true
        _nextEpisodeCountdown.value = null
        countdownJob?.cancel()
        showStatusBanner("Watching credits")
    }

    fun triggerNextEpisodeNow() {
        if (isReleased) return
        countdownJob?.cancel()
        _nextEpisodeCancelled.value = true
        _nextEpisodeCountdown.value = null
        exoPlayer.pause()
        persistCurrentProgress(force = true)
        onPlayNextEpisode?.invoke()
    }

    private fun checkNearEndNextEpisodeCountdown() {
        if (!hasNextEpisode || _nextEpisodeCancelled.value || countdownJob?.isActive == true) return
        val dur = _durationSeconds.value
        val cur = _currentTimeSeconds.value
        if (dur <= 60.0 || cur <= 0.0) return
        val windowSec = if (dur >= 300.0) UP_NEXT_CREDITS_WINDOW_SEC else 15
        val remaining = ceil(dur - cur).toInt()
        if (remaining in 1..windowSec) {
            if (_nextEpisodeCountdown.value == null) {
                _nextEpisodeCountdownTotal.value = windowSec
            }
            _nextEpisodeCountdown.value = remaining
        } else if (_nextEpisodeCountdown.value != null && remaining > windowSec) {
            _nextEpisodeCountdown.value = null
        }
    }

    private fun startEndOfEpisodeCountdown(startSeconds: Int = 5) {
        if (countdownJob?.isActive == true) return
        val clampedStart = startSeconds.coerceIn(1, UP_NEXT_CREDITS_WINDOW_SEC)
        if (_nextEpisodeCountdown.value == null) {
            _nextEpisodeCountdownTotal.value = clampedStart
        }
        _nextEpisodeCountdown.value = clampedStart
        countdownJob = scope.launch {
            for (tick in (clampedStart - 1) downTo 0) {
                delay(1000L)
                if (_nextEpisodeCancelled.value) return@launch
                _nextEpisodeCountdown.value = tick
            }
            triggerNextEpisodeNow()
        }
    }

    fun updateExternalSubtitles(subtitles: List<SubtitleTrackItem>) {
        if (isReleased) return
        _externalSubtitles.value = subtitles
        maybeAutoSelectPreferredExternalSubtitle()
    }

    private fun applySavedLanguagePreferences() {
        val prefAudio = prefs.getString(PREF_AUDIO_LANG, null)?.takeIf { it.isNotBlank() }
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (prefAudio != null) {
            builder.setPreferredAudioLanguage(prefAudio)
        }
        when {
            preferredSubtitleLanguages.isNotEmpty() -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                val expanded = SubtitleLanguageHelper.expandCodesForMedia3(preferredSubtitleLanguages)
                if (expanded.isNotEmpty()) {
                    builder.setPreferredTextLanguages(*expanded)
                }
            }
            subtitlesOffByDefault -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
            else -> {
                val prefSub = prefs.getString(PREF_SUB_LANG, null)?.takeIf { it.isNotBlank() }
                when {
                    prefSub == "off" -> builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    prefSub != null -> {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        builder.setPreferredTextLanguage(prefSub)
                    }
                }
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    private fun refreshTracks(tracks: Tracks) {
        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        lastAudioGroups = audioGroups
        lastTextGroups = textGroups

        val audioList = mutableListOf<ExoTrackOption>()
        var selectedAudioBitrateBps = 0L
        audioGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                val supported = group.isTrackSupported(tIdx)
                val selected = group.isTrackSelected(tIdx)
                if (selected) {
                    val audBps = (fmt.averageBitrate.takeIf { it > 0 }
                        ?: fmt.bitrate.takeIf { it > 0 }
                        ?: fmt.peakBitrate.takeIf { it > 0 }
                        ?: 0).toLong()
                    if (audBps > 0L) selectedAudioBitrateBps = audBps
                }
                val info = ExoTrackMetadataHelper.buildTrackInfo(
                    fmt = fmt,
                    fallback = "Audio Track ${audioList.size + 1}",
                    isAudio = true,
                    isSupported = supported
                )
                audioList.add(
                    ExoTrackOption(
                        id = "aud-$gIdx-$tIdx",
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        displayName = info.displayName,
                        languageCode = fmt.language,
                        languageName = info.languageName,
                        detailBadge = info.detailBadge,
                        isSelected = selected,
                        isSupported = supported
                    )
                )
            }
        }
        _audioTracks.value = audioList

        val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        var selectedVideoFormat: Format? = null
        for (group in videoGroups) {
            for (tIdx in 0 until group.length) {
                if (group.isTrackSelected(tIdx)) {
                    selectedVideoFormat = group.getTrackFormat(tIdx)
                    break
                }
            }
            if (selectedVideoFormat != null) break
        }
        if (selectedVideoFormat == null) {
            selectedVideoFormat = videoGroups.firstOrNull()?.takeIf { it.length > 0 }?.getTrackFormat(0)
        }

        val videoBitrateBps = resolveVideoBitrateBps(selectedVideoFormat, selectedAudioBitrateBps)
        _playbackTechBadges.value = ExoTrackMetadataHelper.buildPlaybackTechBadges(
            selectedVideoFormat = selectedVideoFormat,
            videoBitrateBps = videoBitrateBps,
            selectedAudioBadge = audioList.firstOrNull { it.isSelected }?.detailBadge
        )

        val subList = mutableListOf<ExoTrackOption>()
        var anyTextSelected = false
        var anyEmbeddedTextSelected = false
        var sideloadedGroup: Tracks.Group? = null
        var sideloadedTrackIdx = -1
        var sideloadedSelected = false

        textGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                val selected = group.isTrackSelected(tIdx)
                if (selected) anyTextSelected = true
                if (isSideloadedExternalTrack(fmt, group)) {
                    sideloadedGroup = group
                    sideloadedTrackIdx = tIdx
                    sideloadedSelected = selected
                    continue
                }
                if (selected) anyEmbeddedTextSelected = true
                val info = ExoTrackMetadataHelper.buildTrackInfo(
                    fmt = fmt,
                    fallback = "Subtitle ${subList.size + 1}",
                    isAudio = false
                )
                subList.add(
                    ExoTrackOption(
                        id = "sub-$gIdx-$tIdx",
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        displayName = info.displayName,
                        languageCode = fmt.language,
                        languageName = info.languageName,
                        detailBadge = info.detailBadge,
                        isSelected = selected
                    )
                )
            }
        }
        _subtitleTracks.value = subList
        isEmbeddedTextTrackSelected = anyEmbeddedTextSelected
        _hasSelectedSubtitle.value = anyTextSelected || _selectedExternalSubtitleId.value != null

        // Ensure a sideloaded external subtitle stays selected even if an embedded MKV track had DEFAULT flag.
        // Never fight an active embedded auto-sync probe!
        val extTarget = attachedExternalSubtitle
        val slGroup = sideloadedGroup
        if (!isProbingEmbeddedForAutoSync && extTarget != null && slGroup != null && sideloadedTrackIdx >= 0 && !sideloadedSelected) {
            val existingOverride = exoPlayer.trackSelectionParameters.overrides[slGroup.mediaTrackGroup]
            val alreadyTargeted = existingOverride != null && sideloadedTrackIdx in existingOverride.trackIndices
            if (!alreadyTargeted && !pendingAutoTrackOverride) {
                pendingAutoTrackOverride = true
                scope.launch {
                    pendingAutoTrackOverride = false
                    if (isReleased || isProbingEmbeddedForAutoSync || attachedExternalSubtitle?.id != extTarget.id) return@launch
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(slGroup.mediaTrackGroup, sideloadedTrackIdx))
                        .build()
                }
            }
        } else {
            maybeAutoSelectPreferredExternalSubtitle()
        }
    }

    private fun resolveVideoBitrateBps(videoFormat: Format?, selectedAudioBitrateBps: Long): Long {
        for (fmt in listOfNotNull(videoFormat, activeVideoFormat, exoPlayer.videoFormat)) {
            val directBps = (fmt.averageBitrate.takeIf { it > 0 }
                ?: fmt.bitrate.takeIf { it > 0 }
                ?: fmt.peakBitrate.takeIf { it > 0 }
                ?: 0).toLong()
            if (directBps > 0L) return directBps
        }
        if (exoPlayer.currentManifest != null) return 0L
        val durMs = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 10_000L }
            ?: (_durationSeconds.value * 1000.0).toLong().takeIf { it > 10_000L }
            ?: return 0L
        val totalBytes = resolvedContentLengthBytes.takeIf { it > 0L }
            ?: knownStreamSizeBytes.takeIf { it > 0L }
            ?: return 0L
        return ExoTrackMetadataHelper.resolveEstimatedVideoBitrateBps(
            totalBytes = totalBytes,
            durationMs = durMs,
            selectedAudioBitrateBps = selectedAudioBitrateBps
        )
    }

    private fun maybeAutoSelectPreferredExternalSubtitle() {
        if (isReleased ||
            didUserOverrideSubtitleInSession ||
            didAutoSelectPreferredExternal ||
            attachedExternalSubtitle != null ||
            _isLoadingExternalSubtitle.value ||
            _audioPlaybackError.value != null ||
            !_hasRenderedFirstFrame.value ||
            preferredSubtitleLanguages.isEmpty() ||
            exoPlayer.playbackState != Player.STATE_READY
        ) {
            return
        }
        val extList = _externalSubtitles.value
        if (extList.isEmpty()) return

        val bestEmbeddedRank = _subtitleTracks.value.minOfOrNull { track ->
            val trackLang = track.languageCode?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                ?: track.languageName
            SubtitleLanguageHelper.preferredRank(trackLang, preferredSubtitleLanguages)
        } ?: preferredSubtitleLanguages.size

        var bestExt: SubtitleTrackItem? = null
        var bestExtRank = preferredSubtitleLanguages.size
        for (sub in extList) {
            if (sub.id in attemptedAutoExternalIds) continue
            val rank = SubtitleLanguageHelper.preferredRank(sub.language, preferredSubtitleLanguages)
            if (rank < bestExtRank) {
                bestExtRank = rank
                bestExt = sub
                if (rank == 0) break
            }
        }

        // Always prefer external sources for the 1st preferred language (rank == 0),
        // or whenever an external source matches as well or better than embedded tracks.
        if (bestExt != null &&
            bestExtRank < preferredSubtitleLanguages.size &&
            (bestExtRank == 0 || bestExtRank <= bestEmbeddedRank)
        ) {
            attemptedAutoExternalIds.add(bestExt.id)
            loadExternalSubtitle(bestExt, fromAutoSelect = true)
        }
    }

    fun selectAudioTrack(option: ExoTrackOption) {
        if (isReleased) return
        val group = lastAudioGroups.getOrNull(option.groupIndex) ?: return
        if (!option.isSupported || !group.isTrackSupported(option.trackIndex)) {
            capturePlaybackPosition()
            val codec = ExoTrackMetadataHelper.audioCodecLabel(
                group.getTrackFormat(option.trackIndex).sampleMimeType
            ) ?: "Audio"
            val detail = when {
                !isFfmpegExtensionAvailable() ->
                    "The FFmpeg software decoder extension is not bundled in this build."
                audioDecoderMode == AudioDecoderMode.DEVICE_ONLY ->
                    "Built-in decoders do not support $codec. Switch to Auto or Software first to decode it with FFmpeg."
                else ->
                    "This track is not supported under ${audioDecoderMode.shortLabel}. Try switching decoder mode or pick another audio track."
            }
            _audioPlaybackError.value = AudioPlaybackError(
                message = "$codec audio is not supported by the current decoder.",
                detail = detail,
                failedTrackLabel = option.displayName,
                isAudioTrackError = false
            )
            return
        }
        val needsRecover = _audioPlaybackError.value != null ||
            exoPlayer.playbackState == Player.STATE_IDLE ||
            exoPlayer.playerError != null
        if (option.isSelected && !needsRecover) {
            showStatusBanner("Audio: ${option.displayName}")
            return
        }
        val savedPosMs = currentPositionMs()
        val wasPlaying = exoPlayer.playWhenReady
        _audioPlaybackError.value = null
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        option.languageCode?.takeIf { it.isNotBlank() && it != "und" }?.let { code ->
            prefs.edit().putString(PREF_AUDIO_LANG, code).apply()
        }
        if (needsRecover) {
            resetStartStallWatchdog()
            runCatching {
                prepareMediaItem(currentStreamUrl, attachedExternalSubtitle, startPositionMs = savedPosMs)
                exoPlayer.setPlaybackSpeed(_playbackSpeed.value)
                exoPlayer.playWhenReady = true
                exoPlayer.prepare()
            }.onFailure { err ->
                val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
                onError?.invoke("AUDIO_SWITCH_FAILED: $msg")
            }
        } else if (exoPlayer.playbackState == Player.STATE_READY ||
            exoPlayer.playbackState == Player.STATE_BUFFERING
        ) {
            // Queue an aligned keyframe resync seek right behind track selection on ExoPlayer's
            // FIFO playback thread. This flushes DefaultAudioSink + MediaCodecVideoRenderer,
            // resets DefaultMediaClock to the new audio track, and avoids the progressive MKV
            // rebuffer stall (5-15s) and post-switch video freeze/lip-sync drift.
            performAlignedResyncSeek(
                targetPosMs = savedPosMs,
                resumePlaying = wasPlaying,
                startSwitchWatchdog = true
            )
        }
        showStatusBanner("Audio: ${option.displayName}")
    }

    fun setSubtitleOffsetMs(offsetMs: Long) {
        if (isReleased) return
        val clamped = clampSubtitleOffsetMs(offsetMs)
        if (clamped == _subtitleOffsetMs.value) return
        subtitleOffsetUs.set(clamped * 1_000L)
        _subtitleOffsetMs.value = clamped
        onSubtitleOffsetChanged?.invoke(clamped)
        clearStaleSubtitleCues()
    }

    fun adjustSubtitleOffsetMs(deltaMs: Long) {
        if (_isAutoSyncingSubtitles.value || isProbingEmbeddedForAutoSync) {
            cancelAutoSyncProbe()
        }
        setSubtitleOffsetMs(_subtitleOffsetMs.value + deltaMs)
    }

    fun resetSubtitleOffset(resetAutoSync: Boolean = true) {
        if (isReleased) return
        if (resetAutoSync) {
            val wasAutoSyncing = _isAutoSyncingSubtitles.value || isProbingEmbeddedForAutoSync
            val hadOffset = _subtitleOffsetMs.value != 0L
            cancelAutoSyncProbe()
            embeddedCueOnsetsMs.clear()
            autoSyncProbeFreshSamples = 0
            lastObservedEmbeddedCueTexts = emptySet()
            setSubtitleOffsetMs(0L)
            if (wasAutoSyncing || hadOffset) {
                showStatusBanner("Subtitle sync reset")
            }
        } else {
            setSubtitleOffsetMs(0L)
        }
    }

    private fun refreshCanAutoSyncState() {
        val hasEmbeddedTrack = _subtitleTracks.value.isNotEmpty()
        _canAutoSyncExternalSubtitle.value = attachedExternalSubtitle != null && hasEmbeddedTrack
    }

    private fun parseCachedExternalCueTimes(localUri: String?): List<Long> {
        val path = localUri?.let { runCatching { Uri.parse(it).path }.getOrNull() } ?: return emptyList()
        return SubtitleAutoSyncEstimator.parseFileCueStartTimesMs(File(path))
    }

    private fun applyAutoSyncEstimate(
        externalTimes: List<Long>,
        showAlreadySyncedToast: Boolean
    ): Boolean {
        val estimate = SubtitleAutoSyncEstimator.estimateOffsetMs(
            embeddedOnsetsMs = embeddedCueOnsetsMs,
            externalCueStartTimesMs = externalTimes
        ) ?: return false
        setSubtitleOffsetMs(estimate.offsetMs)
        if (estimate.offsetMs != 0L) {
            showStatusBanner("Auto-synced subtitles (${formatSubtitleOffsetSeconds(estimate.offsetMs)})")
        } else if (showAlreadySyncedToast) {
            showStatusBanner("Subtitles already in sync")
        }
        return true
    }

    fun cancelAutoSyncProbe() {
        autoSyncProbeJob?.cancel()
        autoSyncProbeJob = null
        autoSyncProbeFreshSamples = 0
        lastObservedEmbeddedCueTexts = emptySet()
        if (isProbingEmbeddedForAutoSync) {
            isProbingEmbeddedForAutoSync = false
            _isAutoSyncingSubtitles.value = false
            val targetSub = autoSyncProbeTargetSub
            autoSyncProbeTargetSub = null
            if (targetSub != null && !isReleased) {
                restoreExternalTrackAfterProbe(targetSub)
            }
        } else {
            _isAutoSyncingSubtitles.value = false
            autoSyncProbeTargetSub = null
        }
    }

    private fun isSideloadedExternalTrack(fmt: Format, group: Tracks.Group): Boolean {
        if (fmt.id?.contains(ExternalSubtitleLoader.EXT_SUB_TRACK_ID_PREFIX) == true) return true
        if (group.mediaTrackGroup.id.contains(ExternalSubtitleLoader.EXT_SUB_TRACK_ID_PREFIX)) return true
        val ext = attachedExternalSubtitle ?: return false
        return fmt.label != null && fmt.label == ExternalSubtitleLoader.buildTrackLabel(ext)
    }

    private fun restoreExternalTrackAfterProbe(sub: SubtitleTrackItem) {
        val extIdToken = "${ExternalSubtitleLoader.EXT_SUB_TRACK_ID_PREFIX}${sub.id}"
        val extLabel = ExternalSubtitleLoader.buildTrackLabel(sub)
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        var matchedGroup: Tracks.Group? = null
        var matchedTrackIdx = -1
        for (group in lastTextGroups) {
            val idx = (0 until group.length).firstOrNull { tIdx ->
                val fmt = group.getTrackFormat(tIdx)
                fmt.id?.contains(extIdToken) == true ||
                    group.mediaTrackGroup.id.contains(extIdToken) ||
                    (fmt.label != null && fmt.label == extLabel)
            }
            if (idx != null) {
                matchedGroup = group
                matchedTrackIdx = idx
                break
            }
        }
        if (matchedGroup != null && matchedTrackIdx >= 0) {
            builder.setOverrideForType(TrackSelectionOverride(matchedGroup.mediaTrackGroup, matchedTrackIdx))
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    private fun completeAutoSyncProbe() {
        autoSyncProbeJob?.cancel()
        autoSyncProbeJob = null
        autoSyncProbeFreshSamples = 0
        lastObservedEmbeddedCueTexts = emptySet()
        isProbingEmbeddedForAutoSync = false
        _isAutoSyncingSubtitles.value = false
        val targetSub = autoSyncProbeTargetSub
        autoSyncProbeTargetSub = null
        if (targetSub != null && !isReleased) {
            restoreExternalTrackAfterProbe(targetSub)
        }
        if (isReleased) return
        val externalTimes = cachedExternalCueStartTimesMs
        val applied = applyAutoSyncEstimate(externalTimes, showAlreadySyncedToast = true)
        if (!applied) {
            val collected = embeddedCueOnsetsMs.size
            if (collected < SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT) {
                showStatusBanner(
                    "Not enough dialogue detected ($collected/${SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT}) — try during a speaking scene"
                )
            } else {
                showStatusBanner("Subtitle timing doesn't match — try another subtitle or adjust manually")
            }
        }
    }

    private data class EmbeddedSyncCandidate(
        val group: Tracks.Group,
        val trackIndex: Int,
        val score: Int,
        val isLibassSsa: Boolean
    )

    private fun selectBestEmbeddedSyncReference(targetExtSub: SubtitleTrackItem?): EmbeddedSyncCandidate? {
        val extLang = targetExtSub?.language?.let { SubtitleLanguageHelper.normalizeCode(it) }
        var best: EmbeddedSyncCandidate? = null
        for (group in lastTextGroups) {
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                if (isSideloadedExternalTrack(fmt, group)) continue
                if (!group.isTrackSupported(tIdx)) continue
                val mime = fmt.sampleMimeType.orEmpty().lowercase(Locale.US)
                val label = fmt.label.orEmpty().lowercase(Locale.US)
                val isSsa = mime == MimeTypes.TEXT_SSA.lowercase(Locale.US) || mime == "text/x-ssa"
                val isLibassIntercepted = assHandler != null && isSsa

                var score = 0
                score += when {
                    isLibassIntercepted -> -1000
                    mime == MimeTypes.APPLICATION_SUBRIP.lowercase(Locale.US) ||
                        mime == MimeTypes.TEXT_VTT.lowercase(Locale.US) ||
                        mime == MimeTypes.APPLICATION_TTML.lowercase(Locale.US) ||
                        mime == MimeTypes.APPLICATION_CEA608.lowercase(Locale.US) ||
                        mime == MimeTypes.APPLICATION_CEA708.lowercase(Locale.US) ||
                        isSsa -> 100
                    mime == MimeTypes.APPLICATION_PGS.lowercase(Locale.US) ||
                        mime == MimeTypes.APPLICATION_VOBSUB.lowercase(Locale.US) ||
                        mime == MimeTypes.APPLICATION_DVBSUBS.lowercase(Locale.US) -> 40
                    else -> 20
                }
                if ((fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0 || label.contains("forced")) {
                    score -= 200
                }
                if ((fmt.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND) != 0 || label.contains("sdh")) {
                    score -= 20
                }
                val normLang = fmt.language?.let { SubtitleLanguageHelper.normalizeCode(it) }
                if (normLang != null && (normLang == "en" || normLang == "eng" || (extLang != null && normLang == extLang))) {
                    score += 15
                }
                if (best == null || score > best.score) {
                    best = EmbeddedSyncCandidate(group, tIdx, score, isLibassIntercepted)
                }
            }
        }
        return best
    }

    private fun startEmbeddedAutoSyncProbe(
        targetSub: SubtitleTrackItem,
        userInitiated: Boolean,
        resetSamplesIfNeeded: Boolean = false
    ) {
        if (isReleased || _isAutoSyncingSubtitles.value) return
        val candidate = selectBestEmbeddedSyncReference(targetSub)
        if (candidate == null) {
            if (userInitiated) {
                showStatusBanner("No compatible embedded subtitle track to sync against")
            }
            return
        }
        if (candidate.isLibassSsa) {
            if (userInitiated) {
                showStatusBanner("Embedded ASS uses libass — adjust timing manually")
            }
            return
        }
        if (!exoPlayer.playWhenReady) {
            if (userInitiated) {
                showStatusBanner("Resume playback to auto-sync subtitles")
            }
            return
        }

        if (resetSamplesIfNeeded) {
            embeddedCueOnsetsMs.clear()
        }
        autoSyncProbeJob?.cancel()
        autoSyncProbeTargetSub = targetSub
        autoSyncProbeFreshSamples = 0
        lastObservedEmbeddedCueTexts = emptySet()
        isProbingEmbeddedForAutoSync = true
        _isAutoSyncingSubtitles.value = true
        showStatusBanner("Auto-syncing subtitles to dialogue…")

        // Temporarily observe the best embedded text track.
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(candidate.group.mediaTrackGroup, candidate.trackIndex))
            .build()

        autoSyncProbeJob = scope.launch {
            // In progressive MKVs buffered far ahead, enabling a previously-disabled embedded
            // text track may not deliver cues until the current cluster is re-demuxed. If zero
            // embedded cues arrive within 3.5s while playing, do one lightweight aligned resync
            // seek so the embedded text SampleQueue populates immediately.
            delay(3_500L)
            if (!isReleased &&
                isProbingEmbeddedForAutoSync &&
                autoSyncProbeFreshSamples == 0 &&
                exoPlayer.playWhenReady &&
                (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING)
            ) {
                performAlignedResyncSeek(
                    targetPosMs = currentPositionMs(),
                    resumePlaying = true,
                    startSwitchWatchdog = false
                )
            }
            delay(26_500L)
            if (!isReleased && isProbingEmbeddedForAutoSync) {
                completeAutoSyncProbe()
            }
        }
    }

    fun autoSyncExternalSubtitleNow() {
        if (isReleased) return
        val currentExt = attachedExternalSubtitle
        if (currentExt == null) {
            showStatusBanner("Select an external addon subtitle first")
            return
        }
        if (_subtitleTracks.value.isEmpty()) {
            showStatusBanner("No embedded subtitle track in this video to sync against")
            return
        }
        if (_isAutoSyncingSubtitles.value) return

        scope.launch {
            if (cachedExternalCueStartTimesMs.isEmpty() && cachedExternalSubtitleUri != null) {
                val uriSnap = cachedExternalSubtitleUri
                cachedExternalCueStartTimesMs = withContext(Dispatchers.IO) {
                    parseCachedExternalCueTimes(uriSnap)
                }
            }
            if (isReleased) return@launch
            val externalTimes = cachedExternalCueStartTimesMs
            if (externalTimes.size < SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT) {
                showStatusBanner("External subtitle file has too few cues to auto-sync")
                return@launch
            }

            if (embeddedCueOnsetsMs.size >= SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT) {
                val applied = applyAutoSyncEstimate(externalTimes, showAlreadySyncedToast = true)
                if (applied) return@launch
            }

            startEmbeddedAutoSyncProbe(
                targetSub = currentExt,
                userInitiated = true,
                resetSamplesIfNeeded = embeddedCueOnsetsMs.size >= SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT
            )
        }
    }

    private fun postClearTextOutput() {
        val output = textOutputRef ?: return
        val handler = textOutputHandler ?: return
        handler.post {
            if (!isReleased) {
                @Suppress("DEPRECATION")
                output.onCues(CueGroup.EMPTY_TIME_ZERO.cues)
                output.onCues(CueGroup.EMPTY_TIME_ZERO)
            }
        }
    }

    private fun clearStaleSubtitleCues() {
        postClearTextOutput()
        val handler = assHandler
        if (handler != null) {
            val shiftedMediaTimeUs = (currentPositionMs() * 1_000L) - subtitleOffsetUs.get()
            runCatching {
                handler.videoTime = shiftedMediaTimeUs
                handler.videoTimeCallback?.invoke(shiftedMediaTimeUs)
            }
        }
    }

    fun selectSubtitleTrack(option: ExoTrackOption?) {
        if (isReleased) return
        didUserOverrideSubtitleInSession = true
        cancelAutoSyncProbe()
        externalSubLoadJob?.cancel()
        _isLoadingExternalSubtitle.value = false
        attachedExternalSubtitle = null
        cachedExternalSubtitleId = null
        cachedExternalSubtitleUri = null
        cachedExternalSubtitleMime = null
        cachedExternalCueStartTimesMs = emptyList()
        _selectedExternalSubtitleId.value = null
        resetSubtitleOffset(resetAutoSync = false)
        refreshCanAutoSyncState()

        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            prefs.edit().putString(PREF_SUB_LANG, "off").apply()
            showStatusBanner("Subtitles: Off")
        } else {
            val group = lastTextGroups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            option.languageCode?.takeIf { it.isNotBlank() && it != "und" }?.let { code ->
                prefs.edit().putString(PREF_SUB_LANG, code).apply()
            }
            showStatusBanner("Subtitles: ${option.displayName}")
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    fun loadExternalSubtitle(sub: SubtitleTrackItem, fromAutoSelect: Boolean = false) {
        if (isReleased) return
        if (!fromAutoSelect) {
            didUserOverrideSubtitleInSession = true
        }
        cancelAutoSyncProbe()
        externalSubLoadJob?.cancel()
        _selectedExternalSubtitleId.value = sub.id
        _isLoadingExternalSubtitle.value = true
        val displayLang = SubtitleLanguageHelper.displayName(sub.language)

        externalSubLoadJob = scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    val (uri, mime) = ExternalSubtitleLoader.resolveAndCache(appContext, sub)
                    val cueTimes = parseCachedExternalCueTimes(uri)
                    Triple(uri, mime, cueTimes)
                }
            }
            if (isReleased || _selectedExternalSubtitleId.value != sub.id) return@launch
            _isLoadingExternalSubtitle.value = false

            resolved.onSuccess { (localUri, mimeType, parsedCueTimes) ->
                if (_audioPlaybackError.value != null) {
                    _selectedExternalSubtitleId.value = attachedExternalSubtitle?.id
                    return@launch
                }
                val isSwitchingSub = !fromAutoSelect || attachedExternalSubtitle?.id != sub.id
                if (isSwitchingSub) {
                    resetSubtitleOffset(resetAutoSync = false)
                }
                val posMs = currentPositionMs()
                val wasPlaying = exoPlayer.playWhenReady
                attachedExternalSubtitle = sub
                cachedExternalSubtitleId = sub.id
                cachedExternalSubtitleUri = localUri
                cachedExternalSubtitleMime = mimeType
                cachedExternalCueStartTimesMs = parsedCueTimes
                refreshCanAutoSyncState()
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build()
                if (fromAutoSelect) {
                    didAutoSelectPreferredExternal = true
                } else {
                    val normCode = SubtitleLanguageHelper.normalizeCode(sub.language)
                        ?: sub.language.lowercase(Locale.US)
                    prefs.edit().putString(PREF_SUB_LANG, normCode).apply()
                }
                resetStartStallWatchdog()
                runCatching {
                    prepareMediaItem(currentStreamUrl, sub, startPositionMs = posMs)
                    exoPlayer.setPlaybackSpeed(_playbackSpeed.value)
                    exoPlayer.playWhenReady = wasPlaying
                    exoPlayer.prepare()
                }.onFailure { err ->
                    if (!fromAutoSelect) {
                        showStatusBanner("Subtitle load failed: ${err.localizedMessage ?: "Player error"}")
                    }
                    return@launch
                }
                val autoSynced = autoSyncExternalSubtitles &&
                    _subtitleOffsetMs.value == 0L &&
                    embeddedCueOnsetsMs.size >= SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT &&
                    parsedCueTimes.size >= SubtitleAutoSyncEstimator.DEFAULT_MIN_SAMPLE_COUNT &&
                    applyAutoSyncEstimate(parsedCueTimes, showAlreadySyncedToast = false)
                if (!autoSynced) {
                    showStatusBanner("Subtitles: $displayLang (${sub.addonName})")
                }
            }.onFailure { err ->
                _selectedExternalSubtitleId.value = attachedExternalSubtitle?.id
                if (!fromAutoSelect) {
                    showStatusBanner("Subtitle load failed: ${err.localizedMessage ?: "Network error"}")
                } else if (attemptedAutoExternalIds.size < 3) {
                    maybeAutoSelectPreferredExternalSubtitle()
                }
            }
        }
    }

    private fun persistCurrentProgress(force: Boolean) {
        val dur = _durationSeconds.value
        val cur = _currentTimeSeconds.value
        if (dur <= 30.0 || cur < 5.0) return
        if (force || abs(cur - lastSavedProgressTime) >= PROGRESS_SAVE_INTERVAL_SEC) {
            lastSavedProgressTime = cur
            onSaveProgress?.invoke(cur, dur)
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        persistCurrentProgress(force = true)
        tickerJob?.cancel()
        autoHideJob?.cancel()
        pauseInfoJob?.cancel()
        skipPromptsHideJob?.cancel()
        flashJob?.cancel()
        pendingSeekJob?.cancel()
        scrubBarHideJob?.cancel()
        bannerJob?.cancel()
        countdownJob?.cancel()
        audioSwitchSeekRestoreJob?.cancel()
        autoSyncProbeJob?.cancel()
        externalSubLoadJob?.cancel()
        scope.cancel()
        runCatching { exoPlayer.removeListener(playerListener) }
        runCatching { exoPlayer.removeAnalyticsListener(analyticsListener) }
        runCatching { mediaSession?.release() }
        runCatching { exoPlayer.release() }
        textOutputRef = null
        textOutputHandler = null
        assHandler?.let { AssMediaBridge.releaseHandler(it) }
    }

    companion object {
        val SUPPORTED_PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        internal const val SEEK_DEBOUNCE_MS = 380L
        private const val SCRUB_BAR_LINGER_MS = 550L
        private const val CONTROLS_AUTO_HIDE_MS = 5_000L

        internal fun computeProgressiveSeekStepSeconds(
            repeatCount: Int,
            durationSeconds: Double,
            baseStepSeconds: Double = 10.0
        ): Double {
            val rawStep = when {
                repeatCount <= 3 -> baseStepSeconds
                repeatCount <= 10 -> 30.0
                repeatCount <= 20 -> 60.0
                else -> 120.0
            }
            val capped = when {
                durationSeconds > 0.0 && durationSeconds < 1200.0 -> rawStep.coerceAtMost(30.0)
                durationSeconds > 0.0 && durationSeconds < 3600.0 -> rawStep.coerceAtMost(60.0)
                else -> rawStep
            }
            return capped.coerceAtLeast(baseStepSeconds)
        }

        internal fun formatSeekDeltaSeconds(deltaSeconds: Int): String {
            val sign = when {
                deltaSeconds > 0 -> "+"
                deltaSeconds < 0 -> "-"
                else -> ""
            }
            val absSec = abs(deltaSeconds)
            return if (absSec < 60) {
                "${sign}${absSec}s"
            } else {
                val mins = absSec / 60
                val rem = absSec % 60
                if (rem == 0) "${sign}${mins}m" else "${sign}${mins}m ${rem}s"
            }
        }

        internal fun computeNextScrubTargetSeconds(
            currentSeconds: Double,
            pendingScrubSeconds: Double?,
            durationSeconds: Double,
            deltaSeconds: Double
        ): Double {
            val base = pendingScrubSeconds ?: currentSeconds
            val raw = base + deltaSeconds
            return if (durationSeconds > 0.0) {
                raw.coerceIn(0.0, durationSeconds)
            } else {
                raw.coerceAtLeast(0.0)
            }
        }
        internal fun computeResyncSeekTargetMs(
            currentPosMs: Long,
            durationMs: Long
        ): Long {
            val safePos = currentPosMs.coerceAtLeast(0L)
            return when {
                safePos >= 1_000L -> safePos - 1_000L
                durationMs > 2_000L -> (safePos + 1_000L).coerceAtMost(durationMs)
                else -> safePos
            }
        }

        private const val SKIP_PROMPT_AUTO_HIDE_MS = 10_000L
        private const val PAUSE_INFO_DELAY_MS = 9_000L
        private const val UP_NEXT_CREDITS_WINDOW_SEC = 30
        private const val START_STALL_TIMEOUT_MS = 4_000L
        private const val PROGRESS_SAVE_INTERVAL_SEC = 30.0
        private const val AUDIO_SWITCH_STALL_TIMEOUT_MS = 1_800L
        private const val AUDIO_SWITCH_BUFFER_STALL_TIMEOUT_MS = 4_000L
        private const val AUDIO_SWITCH_SEEK_RESTORE_MS = 2_000L
        private val AUDIO_SWITCH_SEEK_PARAMETERS = SeekParameters(6_000_000L, 0L)
        private const val MID_BUFFER_STALL_TIMEOUT_MS = 18_000L
        private const val MAX_MID_BUFFER_RECOVERIES = 2
        private const val PREF_AUDIO_LANG = "preferred_audio_lang"
        private const val PREF_SUB_LANG = "preferred_sub_lang"
    }
}
