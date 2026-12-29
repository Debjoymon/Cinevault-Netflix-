package com.cinevault.tv.player

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoTimeoutException
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.session.MediaSession
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.SubtitleTrackItem
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.factory.AssRenderersFactory
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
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
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.ceil

data class ExoTrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val displayName: String,
    val languageCode: String?,
    val languageName: String,
    val detailBadge: String?,
    val isSelected: Boolean,
    val isSupported: Boolean = true
)

data class AudioPlaybackError(
    val message: String,
    val detail: String,
    val failedTrackLabel: String? = null,
    val isAudioTrackError: Boolean = false
)

data class ExoBufferConfig(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferMs: Int = 15_000,
    val prioritizeTimeOverSizeThresholds: Boolean = false
) {
    init {
        require(bufferForPlaybackMs >= 0) { "bufferForPlaybackMs must be non-negative" }
        require(bufferForPlaybackAfterRebufferMs >= 0) { "bufferForPlaybackAfterRebufferMs must be non-negative" }
        require(minBufferMs >= bufferForPlaybackMs) { "minBufferMs must be >= bufferForPlaybackMs" }
        require(minBufferMs >= bufferForPlaybackAfterRebufferMs) { "minBufferMs must be >= bufferForPlaybackAfterRebufferMs" }
        require(maxBufferMs >= minBufferMs) { "maxBufferMs must be >= minBufferMs" }
    }

    companion object {
        fun forDevice(
            context: Context,
            preferStabilityAfterStall: Boolean = false,
            rebufferCushionMs: Int? = null
        ): ExoBufferConfig {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = activityManager?.isLowRamDevice == true
            val maxHeapBytes = Runtime.getRuntime().maxMemory()
            val constrainedMemory = isLowRam || maxHeapBytes <= 200L * 1024L * 1024L
            val customRebuffer = rebufferCushionMs?.coerceIn(1_500, 30_000)
            return if (constrainedMemory) {
                val rebufferMs = when {
                    customRebuffer != null && preferStabilityAfterStall -> maxOf(customRebuffer, 8_000)
                    customRebuffer != null -> customRebuffer
                    preferStabilityAfterStall -> 8_000
                    else -> 5_000
                }
                ExoBufferConfig(
                    minBufferMs = maxOf(120_000, rebufferMs),
                    maxBufferMs = maxOf(240_000, rebufferMs),
                    bufferForPlaybackMs = if (preferStabilityAfterStall) 3_000 else 1_150,
                    bufferForPlaybackAfterRebufferMs = rebufferMs,
                    backBufferMs = 3_000,
                    prioritizeTimeOverSizeThresholds = false
                )
            } else {
                val rebufferMs = when {
                    customRebuffer != null && preferStabilityAfterStall -> maxOf(customRebuffer, 10_000)
                    customRebuffer != null -> customRebuffer
                    preferStabilityAfterStall -> 10_000
                    else -> 6_000
                }
                ExoBufferConfig(
                    minBufferMs = maxOf(240_000, rebufferMs),
                    maxBufferMs = maxOf(480_000, rebufferMs),
                    bufferForPlaybackMs = if (preferStabilityAfterStall) 3_500 else 1_250,
                    bufferForPlaybackAfterRebufferMs = rebufferMs,
                    backBufferMs = 5_000,
                    prioritizeTimeOverSizeThresholds = false
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
private class ResilientLoadErrorHandlingPolicy(
    minRetryCount: Int = 8
) : DefaultLoadErrorHandlingPolicy(minRetryCount) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val error = loadErrorInfo.exception
        if (error is ParserException) {
            return C.TIME_UNSET
        }
        if (error is HttpDataSource.InvalidResponseCodeException) {
            return when (error.responseCode) {
                401, 403, 404, 410 -> C.TIME_UNSET
                408, 429, 500, 502, 503, 504 -> minOf(loadErrorInfo.errorCount * 1_000L, 4_000L)
                else -> super.getRetryDelayMsFor(loadErrorInfo)
            }
        }
        return minOf(loadErrorInfo.errorCount * 1_000L, 4_000L)
    }
}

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
    private val introStartSeconds: Double? = null,
    private val introEndSeconds: Double? = null,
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

    private val _isZoomedFill = MutableStateFlow(false)
    val isZoomedFill: StateFlow<Boolean> = _isZoomedFill.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(initialPlaybackSpeed)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _skipFlashDirection = MutableStateFlow(0)
    val skipFlashDirection: StateFlow<Int> = _skipFlashDirection.asStateFlow()

    private val _skipFlashSeconds = MutableStateFlow(0)
    val skipFlashSeconds: StateFlow<Int> = _skipFlashSeconds.asStateFlow()

    private val _statusBannerText = MutableStateFlow<String?>(null)
    val statusBannerText: StateFlow<String?> = _statusBannerText.asStateFlow()

    private val _shouldShowSkipIntro = MutableStateFlow(false)
    val shouldShowSkipIntro: StateFlow<Boolean> = _shouldShowSkipIntro.asStateFlow()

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

    private val clampedInitialSubtitleOffsetMs =
        initialSubtitleOffsetMs.coerceIn(SUBTITLE_OFFSET_MIN_MS, SUBTITLE_OFFSET_MAX_MS)
    private val subtitleOffsetUs = AtomicLong(clampedInitialSubtitleOffsetMs * 1_000L)
    private val _subtitleOffsetMs = MutableStateFlow(clampedInitialSubtitleOffsetMs)
    val subtitleOffsetMs: StateFlow<Long> = _subtitleOffsetMs.asStateFlow()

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
    private var introDismissed = false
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
    private var behindLiveWindowRetries = 0
    private var pendingAutoTrackOverride = false
    private var containerProbeInFlight = false

    private var autoHideJob: Job? = null
    private var pauseInfoJob: Job? = null
    private var skipPromptsHideJob: Job? = null
    private var flashJob: Job? = null
    private var bannerJob: Job? = null
    private var countdownJob: Job? = null
    private var tickerJob: Job? = null
    private var externalSubLoadJob: Job? = null

    private var lastAudioGroups: List<Tracks.Group> = emptyList()
    private var lastTextGroups: List<Tracks.Group> = emptyList()

    init {
        val preferPlatformSoftwareAudio = preferSoftwareAudioCodec ||
            audioDecoderMode == AudioDecoderMode.SOFTWARE_FIRST
        val audioAwareMediaCodecSelector = if (preferPlatformSoftwareAudio) {
            MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val defaultList = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder
                )
                if (!mimeType.startsWith("audio/", ignoreCase = true) || defaultList.size <= 1) {
                    defaultList
                } else {
                    val softwareFirst = ArrayList<MediaCodecInfo>(defaultList.size)
                    val hardwareFallback = ArrayList<MediaCodecInfo>(defaultList.size)
                    for (info in defaultList) {
                        val isSoftwareCodec = info.softwareOnly ||
                            info.name.startsWith("c2.android.", ignoreCase = true) ||
                            info.name.startsWith("omx.google.", ignoreCase = true) ||
                            info.name.contains(".sw.", ignoreCase = true)
                        if (isSoftwareCodec) {
                            softwareFirst.add(info)
                        } else {
                            hardwareFallback.add(info)
                        }
                    }
                    softwareFirst.addAll(hardwareFallback)
                    softwareFirst
                }
            }
        } else {
            MediaCodecSelector.DEFAULT
        }

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                if (!hdrToSdrMode.isSdrConversionEnabled) {
                    super.buildVideoRenderers(
                        context,
                        extensionRendererMode,
                        mediaCodecSelector,
                        enableDecoderFallback,
                        eventHandler,
                        eventListener,
                        allowedVideoJoiningTimeMs,
                        out
                    )
                    return
                }
                val sdrCodecAdapterFactory = HdrToSdrCodecAdapterFactory(codecAdapterFactory)
                val sdrVideoRenderer = HdrToSdrMediaCodecVideoRenderer(
                    context = context,
                    codecAdapterFactory = sdrCodecAdapterFactory,
                    mediaCodecSelector = mediaCodecSelector,
                    allowedJoiningTimeMs = allowedVideoJoiningTimeMs,
                    enableDecoderFallback = enableDecoderFallback,
                    eventHandler = eventHandler,
                    eventListener = eventListener,
                    maxDroppedFramesToNotify = MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY
                )
                out.add(sdrVideoRenderer)
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                if (audioPassthroughEnabled) {
                    return super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                }
                // Omit Context so AudioCapabilitiesReceiver does not override the PCM-only capability set.
                @Suppress("DEPRECATION")
                return DefaultAudioSink.Builder()
                    .setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                    .setEnableFloatOutput(enableFloatOutput && !preferSafeStereoAudio)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams && !preferSafeStereoAudio)
                    .build()
            }

            override fun buildTextRenderers(
                context: Context,
                output: TextOutput,
                outputLooper: Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>
            ) {
                textOutputRef = output
                textOutputHandler = Handler(outputLooper)
                val baseTextRenderers = ArrayList<Renderer>()
                super.buildTextRenderers(
                    context,
                    output,
                    outputLooper,
                    extensionRendererMode,
                    baseTextRenderers
                )
                for (renderer in baseTextRenderers) {
                    out.add(
                        SubtitleOffsetRenderer(
                            delegate = renderer,
                            offsetUsProvider = { subtitleOffsetUs.get() },
                            onOffsetChanged = { postClearTextOutput() }
                        )
                    )
                }
            }
        }
            .setExtensionRendererMode(audioDecoderMode.toExtensionRendererMode())
            .setMediaCodecSelector(audioAwareMediaCodecSelector)
            .setEnableDecoderFallback(true)
            .apply {
                if (disableAsyncMediaCodec) {
                    forceDisableMediaCodecAsynchronousQueueing()
                }
            }

        val preferredMimes = if (preferSafeStereoAudio) {
            arrayOf(
                MimeTypes.AUDIO_AAC,
                MimeTypes.AUDIO_OPUS,
                MimeTypes.AUDIO_MPEG,
                MimeTypes.AUDIO_AC3,
                MimeTypes.AUDIO_E_AC3
            )
        } else {
            arrayOf(
                MimeTypes.AUDIO_E_AC3_JOC,
                MimeTypes.AUDIO_E_AC3,
                MimeTypes.AUDIO_AC3,
                MimeTypes.AUDIO_AAC
            )
        }
        val trackSelector = DefaultTrackSelector(context).apply {
            val paramsBuilder = buildUponParameters()
                .setPreferredAudioMimeTypes(*preferredMimes)
                .setConstrainAudioChannelCountToDeviceCapabilities(true)
                .setExceedAudioConstraintsIfNecessary(true)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setTunnelingEnabled(false)
            if (preferSafeStereoAudio) {
                paramsBuilder.setMaxAudioChannelCount(2)
            }
            setParameters(paramsBuilder.build())
        }

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = activityManager?.isLowRamDevice == true
        val maxHeapBytes = Runtime.getRuntime().maxMemory()
        val parallelRamActive = !bypassParallelRam &&
            parallelRamSession != null &&
            !parallelRamSession.isDisabled
        // Reserve ~12–20 MB headroom when the parallel RAM Range pipeline is active so total
        // RAM usage stays safely within heap bounds even on 70–100 GB 4K remuxes.
        val targetBufferBytes = if (isLowRam || maxHeapBytes <= 200L * 1024L * 1024L) {
            if (parallelRamActive) {
                (maxHeapBytes * 32L / 100L)
                    .coerceIn(44L * 1024L * 1024L, 72L * 1024L * 1024L)
                    .toInt()
            } else {
                (maxHeapBytes * 36L / 100L)
                    .coerceIn(48L * 1024L * 1024L, 84L * 1024L * 1024L)
                    .toInt()
            }
        } else if (parallelRamActive) {
            (maxHeapBytes * 38L / 100L)
                .coerceIn(88L * 1024L * 1024L, 180L * 1024L * 1024L)
                .toInt()
        } else {
            (maxHeapBytes * 42L / 100L)
                .coerceIn(96L * 1024L * 1024L, 200L * 1024L * 1024L)
                .toInt()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                bufferConfig.minBufferMs,
                bufferConfig.maxBufferMs,
                bufferConfig.bufferForPlaybackMs,
                bufferConfig.bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(bufferConfig.prioritizeTimeOverSizeThresholds)
            .setBackBuffer(bufferConfig.backBufferMs, false)
            .build()

        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(8_000_000L)
            .build()

        val dataSourceFactory = streamDataSourceManager.buildPlaybackDataSourceFactory(
            bypassParallelRam = bypassParallelRam,
            requestHeaders = requestHeaders,
            parallelRamSession = if (bypassParallelRam) null else parallelRamSession,
            primaryStreamUrl = currentStreamUrl,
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

        val loadErrorHandlingPolicy = ResilientLoadErrorHandlingPolicy(8)

        val baseExtractorsFactory = DefaultExtractorsFactory()
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                    DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTsExtractorTimestampSearchBytes(2048 * 188)

        var wiredAssHandler: AssHandler? = null
        var wiredRenderersFactory: RenderersFactory = renderersFactory
        var wiredMediaSourceFactory: DefaultMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, baseExtractorsFactory)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)

        if (libassEnabled) {
            var candidateHandler: AssHandler? = null
            try {
                val handler = AssHandler(libassRenderMode.toAssRenderType()).also {
                    candidateHandler = it
                }
                val candidateParserFactory = AssSubtitleParserFactory(handler)
                val candidateExtractors = DefaultExtractorsFactory()
                    .setTsExtractorFlags(
                        DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                            DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
                    )
                    .setTsExtractorTimestampSearchBytes(2048 * 188)
                    .withAssMkvSupport(candidateParserFactory, handler)
                val candidateMediaSource = DefaultMediaSourceFactory(dataSourceFactory, candidateExtractors)
                    .setSubtitleParserFactory(candidateParserFactory)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                val candidateRenderers = SubtitleOffsetAssRenderersFactory(
                    delegate = AssRenderersFactory(handler, renderersFactory),
                    offsetUsProvider = { subtitleOffsetUs.get() }
                )
                wiredAssHandler = handler
                wiredRenderersFactory = candidateRenderers
                wiredMediaSourceFactory = candidateMediaSource
            } catch (_: Throwable) {
                candidateHandler?.let { AssMediaBridge.releaseHandler(it) }
                wiredAssHandler = null
                wiredRenderersFactory = renderersFactory
                wiredMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, baseExtractorsFactory)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        exoPlayer = ExoPlayer.Builder(context, wiredRenderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(wiredMediaSourceFactory)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .setReleaseTimeoutMs(4_000L)
            .setDetachSurfaceTimeoutMs(5_000L)
            .build()

        if (hdrToSdrMode.isSdrConversionEnabled && !disableVideoEffects) {
            val sdrEffects = buildSdrVideoEffects(hdrToSdrMode)
            if (sdrEffects.isNotEmpty()) {
                runCatching {
                    exoPlayer.setVideoEffects(sdrEffects)
                }
            }
        }

        val assInitialized = if (wiredAssHandler != null) {
            val ok = AssMediaBridge.initHandler(wiredAssHandler, exoPlayer)
            if (!ok) {
                AssMediaBridge.releaseHandler(wiredAssHandler)
            }
            ok
        } else {
            false
        }
        assHandler = if (assInitialized) wiredAssHandler else null
        usesLibassOverlay = assInitialized && libassRenderMode.usesOverlayView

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
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _isBuffering.value = true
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
                        cancelPauseInfo()
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (isReleased) return
                _isPlaying.value = playing
                if (!playing) {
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

            override fun onTracksChanged(tracks: Tracks) {
                if (isReleased) return
                refreshTracks(tracks)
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
                        val msg = formatPlaybackErrorMessage(error)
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
                            formatCauseDetail(error.cause, error.localizedMessage)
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
                    val codecName = audioCodecLabel(exoError?.rendererFormat?.sampleMimeType)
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
                    val detail = formatCauseDetail(error.cause, error.localizedMessage)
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

                if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED &&
                    !containerProbeInFlight
                ) {
                    containerProbeInFlight = true
                    _isBuffering.value = true
                    capturePlaybackPosition()
                    val fallbackMsg = formatPlaybackErrorMessage(error)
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
                        }

                        val friendlyError = buildContainerUnsupportedMessage(probe, fallbackMsg)
                        onError?.invoke(friendlyError)
                    }
                    return
                }

                val msg = formatPlaybackErrorMessage(error)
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
        exoPlayer.playWhenReady = initialPlayWhenReady
        exoPlayer.prepare()
    }

    private fun prepareMediaItem(
        url: String,
        externalSub: SubtitleTrackItem?,
        startPositionMs: Long
    ) {
        val resolvedStreamMime = forcedMimeType ?: inferStreamMimeFromUrl(url)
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
            val matchingCachedUri = cachedExternalSubtitleUri?.takeIf { cached ->
                cachedExternalSubtitleId == externalSub.id &&
                    (!cached.startsWith("file:") || runCatching {
                        Uri.parse(cached).path?.let { File(it).exists() } == true
                    }.getOrDefault(false))
            }
            val hasMatchingCache = matchingCachedUri != null
            val isRawZipUrl = !hasMatchingCache &&
                externalSub.url.lowercase(Locale.US).substringBefore('?').endsWith(".zip")
            if (!isRawZipUrl) {
                val targetUri = matchingCachedUri ?: externalSub.url
                val mimeType = if (hasMatchingCache && cachedExternalSubtitleMime != null) {
                    cachedExternalSubtitleMime!!
                } else {
                    inferExternalSubtitleMime(externalSub)
                }
                val normLang = SubtitleLanguageHelper.normalizeCode(externalSub.language)
                    ?: externalSub.language.lowercase(Locale.US)
                val subLabel = "${SubtitleLanguageHelper.displayName(externalSub.language)} (${externalSub.addonName})"
                val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(targetUri))
                    .setId("$EXT_SUB_TRACK_ID_PREFIX${externalSub.id}")
                    .setMimeType(mimeType)
                    .setLanguage(normLang)
                    .setLabel(subLabel)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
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

    private fun formatCauseDetail(cause: Throwable?, outerMessage: String?): String? {
        var current = cause
        var depth = 0
        while (current != null && depth < 3) {
            val cls = current.javaClass.simpleName.takeIf { it.isNotBlank() }
            val msg = current.localizedMessage?.takeIf {
                it.isNotBlank() && !it.equals(outerMessage, ignoreCase = true)
            }
            if (msg != null) {
                return if (cls != null) "$cls: $msg" else msg
            }
            if (current.cause == null && cls != null) {
                return cls
            }
            current = current.cause
            depth += 1
        }
        return null
    }

    private fun inferStreamMimeFromUrl(url: String): String? {
        val pathLower = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return when {
            pathLower.endsWith(".m3u8") || pathLower.endsWith(".m3u") -> MimeTypes.APPLICATION_M3U8
            pathLower.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    private fun buildContainerUnsupportedMessage(probe: StreamProbeResult?, fallbackMsg: String): String {
        if (probe == null) return fallbackMsg
        return when {
            probe.statusCode >= 400 ->
                "Source returned HTTP ${probe.statusCode}."
            probe.looksLikeHtml ->
                "This source returned a web page instead of video."
            probe.isBinaryData ->
                "Unsupported or unreadable binary stream format."
            probe.textSnippet != null ->
                "This source returned text instead of video: \"${probe.textSnippet}\"."
            probe.detectedMimeType != null ->
                "Stream manifest (${probe.contentType ?: probe.detectedMimeType}) could not be parsed."
            !probe.contentType.isNullOrBlank() ->
                "Unsupported video format (${probe.contentType})."
            else ->
                "Unsupported or unreadable stream format."
        }
    }

    private fun formatPlaybackErrorMessage(error: PlaybackException): String {
        val causeDetail = formatCauseDetail(error.cause, error.localizedMessage)
        val detail = causeDetail
            ?: error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "ExoPlayer could not open this stream."
        return "${error.errorCodeName}: $detail"
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && !isReleased) {
                updatePositionAndDuration()
                val cur = _currentTimeSeconds.value
                val dur = _durationSeconds.value
                if (dur > 30.0 && cur >= 5.0 && abs(cur - lastSavedProgressTime) >= 5.0) {
                    persistCurrentProgress(force = false)
                }
                checkNearEndNextEpisodeCountdown()
                checkStartStall()
                checkMidPlaybackBufferStall()
                delay(350L)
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

    private fun resolvedIntroWindow(dur: Double): ClosedFloatingPointRange<Double>? {
        val explicitStart = introStartSeconds
        val explicitEnd = introEndSeconds
        if (explicitStart != null && explicitEnd != null && explicitEnd > explicitStart) {
            return explicitStart..explicitEnd
        }
        return if (dur > 180.0) 8.0..90.0 else null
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
        val inIntro = false // Skip Intro disabled for now
        val inRecap = !recapDismissed && recapWindow != null && cur in recapWindow
        val wasAnyEligible = _shouldShowSkipIntro.value || _shouldShowSkipRecap.value
        val isAnyEligible = inIntro || inRecap
        _shouldShowSkipIntro.value = false
        _shouldShowSkipRecap.value = inRecap
        if (isAnyEligible && !wasAnyEligible) {
            _skipPromptsVisible.value = true
            restartSkipPromptsAutoHideTimer()
        } else if (!isAnyEligible) {
            skipPromptsHideJob?.cancel()
            _skipPromptsVisible.value = false
        }
    }

    private fun restartSkipPromptsAutoHideTimer() {
        skipPromptsHideJob?.cancel()
        if (isReleased || (!_shouldShowSkipIntro.value && !_shouldShowSkipRecap.value)) return
        skipPromptsHideJob = scope.launch {
            delay(SKIP_PROMPT_AUTO_HIDE_MS)
            if (!isReleased && (_shouldShowSkipIntro.value || _shouldShowSkipRecap.value)) {
                _skipPromptsVisible.value = false
            }
        }
    }

    fun notifyUserInput() {
        if (isReleased) return
        if (_shouldShowSkipIntro.value || _shouldShowSkipRecap.value) {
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

    fun play() {
        if (isReleased) return
        exoPlayer.play()
        showControlsTemporarily()
    }

    fun pause() {
        if (isReleased) return
        exoPlayer.pause()
        persistCurrentProgress(force = true)
        showControlsTemporarily(keepVisibleIfPaused = true)
    }

    fun togglePlayPause() {
        if (isReleased) return
        if (exoPlayer.isPlaying) pause() else play()
    }

    fun seekToSeconds(seconds: Double, revealControls: Boolean = true) {
        if (isReleased) return
        val dur = _durationSeconds.value
        val clamped = if (dur > 0.0) seconds.coerceIn(0.0, dur) else seconds.coerceAtLeast(0.0)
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

    fun skipBy(deltaSeconds: Double, showFlash: Boolean = true) {
        if (isReleased) return
        val dur = _durationSeconds.value
        val base = _currentTimeSeconds.value
        val target = if (dur > 0.0) (base + deltaSeconds).coerceIn(0.0, dur) else (base + deltaSeconds).coerceAtLeast(0.0)
        seekToSeconds(target, revealControls = false)
        if (showFlash) {
            val deltaInt = deltaSeconds.toInt()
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

    fun skipIntro() {
        if (isReleased) return
        val dur = _durationSeconds.value
        if (dur <= 0.0) return
        introDismissed = true
        val endTarget = resolvedIntroWindow(dur)?.endInclusive ?: 90.0
        updateSkipIntroVisibility()
        val target = (dur - 5.0).coerceAtMost(endTarget)
        seekToSeconds(target, revealControls = true)
        showStatusBanner("Skipped Intro")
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
        showStatusBanner(if (next) "Zoom: Fill Screen" else "Zoom: Fit Screen")
        resetAutoHideTimerIfNeeded()
    }

    fun setPlaybackSpeed(speed: Float) {
        if (isReleased) return
        val clamped = SUPPORTED_PLAYBACK_SPEEDS.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f
        exoPlayer.setPlaybackSpeed(clamped)
        _playbackSpeed.value = clamped
        showStatusBanner("Speed: ${formatPlaybackSpeed(clamped)}")
        resetAutoHideTimerIfNeeded()
    }

    fun cyclePlaybackSpeed() {
        if (isReleased) return
        val cur = _playbackSpeed.value
        val curIndex = SUPPORTED_PLAYBACK_SPEEDS.indexOfFirst { kotlin.math.abs(it - cur) < 0.05f }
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
                val info = buildTrackInfo(fmt, "Audio Track ${audioList.size + 1}", isAudio = true, isSupported = supported)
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

        val techBadges = ArrayList<String>(5)
        selectedVideoFormat?.let { vFmt ->
            val w = vFmt.width
            val h = vFmt.height
            when {
                w >= 3200 || h >= 1800 -> techBadges.add("4K")
                w >= 1800 || h >= 1000 -> techBadges.add("1080p")
                w >= 1200 || h >= 680 -> techBadges.add("720p")
                h > 0 -> techBadges.add("${h}p")
            }
            val mime = vFmt.sampleMimeType.orEmpty().lowercase(Locale.US)
            val codecs = vFmt.codecs.orEmpty().lowercase(Locale.US)
            val transfer = vFmt.colorInfo?.colorTransfer
            when {
                mime == MimeTypes.VIDEO_DOLBY_VISION || codecs.startsWith("dvhe") || codecs.startsWith("dvh1") || codecs.startsWith("dav1") ->
                    techBadges.add("Dolby Vision")
                transfer == C.COLOR_TRANSFER_ST2084 ->
                    techBadges.add("HDR10")
                transfer == C.COLOR_TRANSFER_HLG ->
                    techBadges.add("HLG")
            }
            when (mime) {
                MimeTypes.VIDEO_AV1 -> techBadges.add("AV1")
                MimeTypes.VIDEO_H265 -> if ("Dolby Vision" !in techBadges) techBadges.add("HEVC")
            }
        }
        val videoBitrateBps = resolveVideoBitrateBps(selectedVideoFormat, selectedAudioBitrateBps)
        if (videoBitrateBps > 0L) {
            techBadges.add(formatVideoBitrate(videoBitrateBps))
        }
        audioList.firstOrNull { it.isSelected }?.detailBadge?.takeIf { it.isNotBlank() }?.let { audBadge ->
            techBadges.add(audBadge)
        }
        _playbackTechBadges.value = techBadges

        val subList = mutableListOf<ExoTrackOption>()
        var anyTextSelected = false
        var sideloadedGroup: Tracks.Group? = null
        var sideloadedTrackIdx = -1
        var sideloadedSelected = false

        textGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                val selected = group.isTrackSelected(tIdx)
                if (selected) anyTextSelected = true
                if (fmt.id?.startsWith(EXT_SUB_TRACK_ID_PREFIX) == true) {
                    sideloadedGroup = group
                    sideloadedTrackIdx = tIdx
                    sideloadedSelected = selected
                    continue
                }
                val info = buildTrackInfo(fmt, "Subtitle ${subList.size + 1}", isAudio = false)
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
        _hasSelectedSubtitle.value = anyTextSelected || _selectedExternalSubtitleId.value != null

        // Ensure a sideloaded external subtitle stays selected even if an embedded MKV track had DEFAULT flag.
        // Defer outside onTracksChanged to avoid re-entrant track selection updates during playback startup.
        val extTarget = attachedExternalSubtitle
        val slGroup = sideloadedGroup
        if (extTarget != null && slGroup != null && sideloadedTrackIdx >= 0 && !sideloadedSelected) {
            val existingOverride = exoPlayer.trackSelectionParameters.overrides[slGroup.mediaTrackGroup]
            val alreadyTargeted = existingOverride != null && sideloadedTrackIdx in existingOverride.trackIndices
            if (!alreadyTargeted && !pendingAutoTrackOverride) {
                pendingAutoTrackOverride = true
                scope.launch {
                    pendingAutoTrackOverride = false
                    if (isReleased || attachedExternalSubtitle?.id != extTarget.id) return@launch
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
        val overallBps = ((totalBytes.toDouble() * 8.0) / (durMs / 1000.0)).toLong()
        if (overallBps !in 100_000L..350_000_000L) return 0L
        val estimatedVideoBps = if (selectedAudioBitrateBps in 1L..(overallBps / 2L)) {
            overallBps - selectedAudioBitrateBps
        } else {
            overallBps
        }
        return if (estimatedVideoBps in 100_000L..350_000_000L) estimatedVideoBps else 0L
    }

    private fun formatVideoBitrate(bps: Long): String {
        return if (bps >= 1_000_000L) {
            val mbps = bps / 1_000_000.0
            if (mbps >= 100.0) {
                String.format(Locale.US, "%.0f Mbps", mbps)
            } else {
                String.format(Locale.US, "%.1f Mbps", mbps)
            }
        } else {
            "${bps / 1_000L} kbps"
        }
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

    private data class TrackDisplayInfo(
        val displayName: String,
        val languageName: String,
        val detailBadge: String?
    )

    private fun buildTrackInfo(
        fmt: Format,
        fallback: String,
        isAudio: Boolean,
        isSupported: Boolean = true
    ): TrackDisplayInfo {
        val langCode = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
        val resolvedLang = langCode?.let { code ->
            Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
                ?: code.uppercase(Locale.US)
        }

        val rawLabel = fmt.label?.takeIf { it.isNotBlank() }
        val languageName = resolvedLang ?: rawLabel ?: fallback

        if (isAudio) {
            val baseLang = resolvedLang ?: rawLabel ?: "Unknown"
            val codecLabel = audioCodecLabel(fmt.sampleMimeType)
            val channelLabel = audioChannelLayoutLabel(fmt.channelCount)
            val formatSummary = listOfNotNull(codecLabel, channelLabel).joinToString(" ")
            val displayName = if (formatSummary.isNotEmpty()) "$baseLang · $formatSummary" else baseLang

            val badges = mutableListOf<String>()
            if (rawLabel != null &&
                !rawLabel.equals(baseLang, ignoreCase = true) &&
                !rawLabel.equals(formatSummary, ignoreCase = true)
            ) {
                badges.add(rawLabel)
            }
            if (fmt.bitrate > 0) {
                badges.add("${fmt.bitrate / 1000} kbps")
            }
            if ((fmt.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0) {
                badges.add("Commentary")
            }
            if (!isSupported) {
                badges.add("Unsupported")
            }
            return TrackDisplayInfo(
                displayName = displayName,
                languageName = languageName,
                detailBadge = badges.takeIf { it.isNotEmpty() }?.joinToString(" · ")
            )
        }

        val displayName = when {
            rawLabel != null && resolvedLang != null && !rawLabel.equals(resolvedLang, ignoreCase = true) ->
                "$resolvedLang · $rawLabel"
            rawLabel != null -> rawLabel
            resolvedLang != null -> resolvedLang
            else -> fallback
        }

        val badges = mutableListOf<String>()
        subtitleCodecLabel(fmt.sampleMimeType)?.let { badges.add(it) }
        if ((fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) {
            badges.add("Forced")
        }
        if ((fmt.roleFlags and (C.ROLE_FLAG_CAPTION or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND)) != 0) {
            badges.add("SDH")
        }
        if ((fmt.roleFlags and C.ROLE_FLAG_COMMENTARY) != 0) {
            badges.add("Commentary")
        }

        return TrackDisplayInfo(
            displayName = displayName,
            languageName = languageName,
            detailBadge = badges.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        )
    }

    private fun audioCodecLabel(mime: String?): String? = when (mime) {
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_AC3 -> "AC-3"
        MimeTypes.AUDIO_E_AC3 -> "E-AC-3"
        MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3 Atmos"
        MimeTypes.AUDIO_DTS -> "DTS"
        MimeTypes.AUDIO_DTS_HD -> "DTS-HD"
        MimeTypes.AUDIO_DTS_EXPRESS -> "DTS Express"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        MimeTypes.AUDIO_MPEG -> "MP3"
        MimeTypes.AUDIO_VORBIS -> "Vorbis"
        MimeTypes.AUDIO_RAW -> "PCM"
        null -> null
        else -> when {
            mime.contains("dts.uhd", ignoreCase = true) -> "DTS:X"
            mime.startsWith("audio/") -> mime.removePrefix("audio/").uppercase(Locale.US)
            else -> mime.uppercase(Locale.US)
        }
    }

    private fun audioChannelLayoutLabel(channelCount: Int): String? = when {
        channelCount <= 0 -> null
        channelCount == 1 -> "Mono"
        channelCount == 2 -> "Stereo"
        channelCount == 3 -> "2.1"
        channelCount == 6 -> "5.1"
        channelCount == 7 -> "6.1"
        channelCount == 8 -> "7.1"
        else -> "${channelCount}ch"
    }

    private fun subtitleCodecLabel(mime: String?): String? = when (mime) {
        MimeTypes.APPLICATION_SUBRIP -> "SRT"
        MimeTypes.TEXT_VTT -> "VTT"
        MimeTypes.TEXT_SSA -> "ASS/SSA"
        MimeTypes.APPLICATION_PGS -> "PGS"
        MimeTypes.APPLICATION_CEA608, MimeTypes.APPLICATION_CEA708 -> "CC"
        else -> null
    }

    fun selectAudioTrack(option: ExoTrackOption) {
        if (isReleased) return
        val group = lastAudioGroups.getOrNull(option.groupIndex) ?: return
        if (!option.isSupported || !group.isTrackSupported(option.trackIndex)) {
            capturePlaybackPosition()
            val codec = audioCodecLabel(group.getTrackFormat(option.trackIndex).sampleMimeType) ?: "Audio"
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
        val savedPosMs = currentPositionMs()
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
        }
        showStatusBanner("Audio: ${option.displayName}")
    }

    fun setSubtitleOffsetMs(offsetMs: Long) {
        if (isReleased) return
        val clamped = offsetMs.coerceIn(SUBTITLE_OFFSET_MIN_MS, SUBTITLE_OFFSET_MAX_MS)
        if (clamped == _subtitleOffsetMs.value) return
        subtitleOffsetUs.set(clamped * 1_000L)
        _subtitleOffsetMs.value = clamped
        onSubtitleOffsetChanged?.invoke(clamped)
        clearStaleSubtitleCues()
    }

    fun adjustSubtitleOffsetMs(deltaMs: Long) {
        setSubtitleOffsetMs(_subtitleOffsetMs.value + deltaMs)
    }

    fun resetSubtitleOffset() {
        setSubtitleOffsetMs(0L)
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
        externalSubLoadJob?.cancel()
        _isLoadingExternalSubtitle.value = false
        attachedExternalSubtitle = null
        cachedExternalSubtitleId = null
        cachedExternalSubtitleUri = null
        cachedExternalSubtitleMime = null
        _selectedExternalSubtitleId.value = null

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
        externalSubLoadJob?.cancel()
        _selectedExternalSubtitleId.value = sub.id
        _isLoadingExternalSubtitle.value = true
        val displayLang = SubtitleLanguageHelper.displayName(sub.language)

        externalSubLoadJob = scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { resolveAndCacheExternalSubtitle(sub) }
            }
            if (isReleased || _selectedExternalSubtitleId.value != sub.id) return@launch
            _isLoadingExternalSubtitle.value = false

            resolved.onSuccess { (localUri, mimeType) ->
                if (_audioPlaybackError.value != null) {
                    _selectedExternalSubtitleId.value = attachedExternalSubtitle?.id
                    return@launch
                }
                val posMs = currentPositionMs()
                val wasPlaying = exoPlayer.playWhenReady
                attachedExternalSubtitle = sub
                cachedExternalSubtitleId = sub.id
                cachedExternalSubtitleUri = localUri
                cachedExternalSubtitleMime = mimeType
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
                showStatusBanner("Subtitles: $displayLang (${sub.addonName})")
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

    private fun inferExternalSubtitleMime(sub: SubtitleTrackItem): String {
        val hint = sub.formatHint?.lowercase(Locale.US)
        val lower = "${sub.url.substringBefore('?')} ${sub.label.orEmpty()}".lowercase(Locale.US)
        return when {
            hint == "vtt" || lower.contains(".vtt") -> MimeTypes.TEXT_VTT
            hint == "ass" || hint == "ssa" || lower.contains(".ass") || lower.contains(".ssa") -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    private fun resolveAndCacheExternalSubtitle(sub: SubtitleTrackItem): Pair<String, String> {
        val httpClient = CineVaultApplication.instance.baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder()
            .url(sub.url)
            .header("User-Agent", "CineVaultTV/1.0")
            .build()

        val (rawBytes, contentType, contentDisp) = httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("HTTP ${res.code}")
            }
            val body = res.body ?: throw IOException("Empty subtitle file")
            val bytes = readBytesLimited(body.byteStream(), MAX_SUBTITLE_DOWNLOAD_BYTES)
            if (bytes.isEmpty()) throw IOException("Empty subtitle file")
            Triple(
                bytes,
                res.header("Content-Type")?.lowercase(Locale.US).orEmpty(),
                res.header("Content-Disposition")?.lowercase(Locale.US).orEmpty()
            )
        }

        var payloadBytes = rawBytes
        var extractedEntryName = ""
        if (rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte() &&
            rawBytes[2] == 0x03.toByte() &&
            rawBytes[3] == 0x04.toByte()
        ) {
            ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                var bestBytes: ByteArray? = null
                var bestName = ""
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val nameLower = entry.name.lowercase(Locale.US)
                        if (nameLower.endsWith(".ass") ||
                            nameLower.endsWith(".ssa") ||
                            nameLower.endsWith(".vtt") ||
                            nameLower.endsWith(".srt")
                        ) {
                            bestBytes = readBytesLimited(zis, MAX_SUBTITLE_DOWNLOAD_BYTES)
                            bestName = nameLower
                            break
                        } else if (bestBytes == null) {
                            bestBytes = readBytesLimited(zis, MAX_SUBTITLE_DOWNLOAD_BYTES)
                            bestName = nameLower
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                if (bestBytes != null && bestBytes.isNotEmpty()) {
                    payloadBytes = bestBytes
                    extractedEntryName = bestName
                }
            }
        }

        val headSample = payloadBytes.copyOfRange(0, minOf(payloadBytes.size, 1024))
            .toString(Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val hints = "$extractedEntryName $contentType $contentDisp ${sub.formatHint.orEmpty()} ${sub.url}".lowercase(Locale.US)
        val (ext, mimeType) = when {
            headSample.startsWith("WEBVTT", ignoreCase = true) ||
                hints.contains("text/vtt") ||
                hints.contains(".vtt") -> "vtt" to MimeTypes.TEXT_VTT
            headSample.contains("[Script Info]", ignoreCase = true) ||
                headSample.contains("[V4+ Styles]", ignoreCase = true) ||
                hints.contains("text/x-ssa") ||
                hints.contains(".ass") ||
                hints.contains(".ssa") -> "ass" to MimeTypes.TEXT_SSA
            else -> "srt" to MimeTypes.APPLICATION_SUBRIP
        }

        val cacheDir = File(appContext.cacheDir, "cinevault_ext_subs").apply { mkdirs() }
        cacheDir.listFiles()?.let { files ->
            if (files.size > 16) {
                files.sortedBy { it.lastModified() }.dropLast(12).forEach { runCatching { it.delete() } }
            }
        }
        val fileKey = UUID.nameUUIDFromBytes(sub.url.toByteArray()).toString()
        val outFile = File(cacheDir, "$fileKey.$ext")
        outFile.writeBytes(payloadBytes)
        return Uri.fromFile(outFile).toString() to mimeType
    }

    private fun persistCurrentProgress(force: Boolean) {
        val dur = _durationSeconds.value
        val cur = _currentTimeSeconds.value
        if (dur <= 30.0 || cur < 5.0) return
        if (force || abs(cur - lastSavedProgressTime) >= 5.0) {
            lastSavedProgressTime = cur
            onSaveProgress?.invoke(cur, dur)
        }
    }

    private fun readBytesLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IOException("Subtitle file too large")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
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
        bannerJob?.cancel()
        countdownJob?.cancel()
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
        private const val CONTROLS_AUTO_HIDE_MS = 5_000L
        private const val SKIP_PROMPT_AUTO_HIDE_MS = 10_000L
        private const val PAUSE_INFO_DELAY_MS = 9_000L
        private const val UP_NEXT_CREDITS_WINDOW_SEC = 30
        private const val START_STALL_TIMEOUT_MS = 4_000L
        private const val MID_BUFFER_STALL_TIMEOUT_MS = 18_000L
        private const val MAX_MID_BUFFER_RECOVERIES = 2
        private const val MAX_SUBTITLE_DOWNLOAD_BYTES = 5 * 1024 * 1024
        private const val EXT_SUB_TRACK_ID_PREFIX = "cinevault_ext:"
        private const val PREF_AUDIO_LANG = "preferred_audio_lang"
        private const val PREF_SUB_LANG = "preferred_sub_lang"
    }
}

fun formatPlaybackSpeed(speed: Float): String = when {
    kotlin.math.abs(speed - 0.75f) < 0.05f -> "0.75x"
    kotlin.math.abs(speed - 1.0f) < 0.05f -> "1x"
    kotlin.math.abs(speed - 1.25f) < 0.05f -> "1.25x"
    kotlin.math.abs(speed - 1.5f) < 0.05f -> "1.5x"
    kotlin.math.abs(speed - 2.0f) < 0.05f -> "2x"
    else -> "${speed}x"
}

fun formatMediaTime(seconds: Double): String {
    if (!seconds.isFinite() || seconds < 0.0) return "0:00"
    val total = seconds.toInt()
    val hrs = total / 3600
    val mins = (total % 3600) / 60
    val secs = total % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%d:%02d", mins, secs)
    }
}
