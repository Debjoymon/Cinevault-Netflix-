package com.cinevault.tv.player

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import com.cinevault.tv.CineVaultApplication
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.factory.AssRenderersFactory
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory

internal data class WiredExoPlayer(
    val exoPlayer: ExoPlayer,
    val assHandler: AssHandler?,
    val usesLibassOverlay: Boolean
)

@OptIn(UnstableApi::class)
internal fun buildWiredExoPlayer(
    context: Context,
    streamDataSourceManager: StreamDataSourceManager,
    primaryStreamUrl: String,
    requestHeaders: Map<String, String>,
    audioDecoderMode: AudioDecoderMode,
    audioPassthroughEnabled: Boolean,
    hdrToSdrMode: HdrToSdrMode,
    disableVideoEffects: Boolean,
    libassEnabled: Boolean,
    libassRenderMode: LibassRenderMode,
    preferSafeStereoAudio: Boolean,
    preferSoftwareAudioCodec: Boolean,
    disableAsyncMediaCodec: Boolean,
    bypassParallelRam: Boolean,
    parallelRamSession: ParallelRamSession?,
    bufferConfig: ExoBufferConfig,
    subtitleOffsetUsProvider: () -> Long,
    onTextOutputBound: (TextOutput, Handler) -> Unit,
    onOffsetChanged: () -> Unit,
    onContentLengthResolved: (Long) -> Unit
): WiredExoPlayer {
    val preferPlatformSoftwareAudio = preferSoftwareAudioCodec ||
        audioDecoderMode == AudioDecoderMode.SOFTWARE_FIRST
    val codecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val defaultList = MediaCodecSelector.DEFAULT.getDecoderInfos(
            mimeType,
            requiresSecureDecoder,
            requiresTunnelingDecoder
        )
        if (defaultList.size <= 1) {
            defaultList
        } else if (mimeType.startsWith("video/", ignoreCase = true)) {
            // Strictly prefer hardware video decoders so 1080p/4K streams never fall onto a sluggish SW codec.
            val hardwareFirst = ArrayList<MediaCodecInfo>(defaultList.size)
            val softwareFallback = ArrayList<MediaCodecInfo>(defaultList.size)
            for (info in defaultList) {
                val isSoftwareCodec = info.softwareOnly || isSoftwareDecoderName(info.name)
                if (isSoftwareCodec) {
                    softwareFallback.add(info)
                } else {
                    hardwareFirst.add(info)
                }
            }
            hardwareFirst.addAll(softwareFallback)
            hardwareFirst
        } else if (preferPlatformSoftwareAudio && mimeType.startsWith("audio/", ignoreCase = true)) {
            val softwareFirst = ArrayList<MediaCodecInfo>(defaultList.size)
            val hardwareFallback = ArrayList<MediaCodecInfo>(defaultList.size)
            for (info in defaultList) {
                val isSoftwareCodec = info.softwareOnly || isSoftwareDecoderName(info.name)
                if (isSoftwareCodec) {
                    softwareFirst.add(info)
                } else {
                    hardwareFallback.add(info)
                }
            }
            softwareFirst.addAll(hardwareFallback)
            softwareFirst
        } else {
            defaultList
        }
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
            val effectiveAdapterFactory = if (hdrToSdrMode.isSdrConversionEnabled) {
                HdrToSdrCodecAdapterFactory(codecAdapterFactory)
            } else {
                codecAdapterFactory
            }
            val videoRenderer = HdrToSdrMediaCodecVideoRenderer(
                context = context,
                codecAdapterFactory = effectiveAdapterFactory,
                mediaCodecSelector = mediaCodecSelector,
                allowedJoiningTimeMs = allowedVideoJoiningTimeMs,
                enableDecoderFallback = enableDecoderFallback,
                eventHandler = eventHandler,
                eventListener = eventListener,
                maxDroppedFramesToNotify = MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
                preferHevcForBackwardCompatibleDv = hdrToSdrMode.isSdrConversionEnabled
            )
            out.add(videoRenderer)
        }

        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink? {
            // Generous PCM & passthrough AudioTrack buffer sizing prevents AudioTrack underruns
            // during 4K video decode spikes on Android TV, keeping the master audio clock steady.
            val bufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
                .setMinPcmBufferDurationUs(250_000)
                .setMaxPcmBufferDurationUs(750_000)
                .setPcmBufferMultiplicationFactor(4)
                .setPassthroughBufferDurationUs(350_000)
                .build()
            if (audioPassthroughEnabled) {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioTrackBufferSizeProvider(bufferSizeProvider)
                    .build()
            }
            // Omit Context so AudioCapabilitiesReceiver does not override the PCM-only capability set.
            @Suppress("DEPRECATION")
            val pcmSinkBuilder = DefaultAudioSink.Builder()
                .setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                .setEnableFloatOutput(enableFloatOutput && !preferSafeStereoAudio)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams && !preferSafeStereoAudio)
                .setAudioTrackBufferSizeProvider(bufferSizeProvider)
            if (preferSafeStereoAudio) {
                pcmSinkBuilder.setAudioProcessors(arrayOf(buildStereoDownmixAudioProcessor()))
            }
            return pcmSinkBuilder.build()
        }

        override fun buildTextRenderers(
            context: Context,
            output: TextOutput,
            outputLooper: Looper,
            extensionRendererMode: Int,
            out: ArrayList<Renderer>
        ) {
            onTextOutputBound(output, Handler(outputLooper))
            val baseTextRenderers = ArrayList<Renderer>()
            super.buildTextRenderers(
                context,
                output,
                outputLooper,
                extensionRendererMode,
                baseTextRenderers
            )
            for (renderer in baseTextRenderers) {
                if (renderer is TextRenderer) {
                    @Suppress("DEPRECATION")
                    renderer.experimentalSetLegacyDecodingEnabled(true)
                }
                out.add(
                    SubtitleOffsetRenderer(
                        delegate = renderer,
                        offsetUsProvider = subtitleOffsetUsProvider,
                        onOffsetChanged = onOffsetChanged
                    )
                )
            }
        }
    }
        .setExtensionRendererMode(audioDecoderMode.toExtensionRendererMode())
        .setMediaCodecSelector(codecSelector)
        .setEnableDecoderFallback(true)
        .apply {
            if (disableAsyncMediaCodec) {
                forceDisableMediaCodecAsynchronousQueueing()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                forceEnableMediaCodecAsynchronousQueueing()
            }
        }

    val preferredMimes = if (preferSafeStereoAudio) {
        arrayOf(
            MimeTypes.AUDIO_AAC,
            MimeTypes.AUDIO_OPUS,
            MimeTypes.AUDIO_MPEG,
            MimeTypes.AUDIO_AC3,
            MimeTypes.AUDIO_E_AC3,
            MimeTypes.AUDIO_DTS,
            MimeTypes.AUDIO_TRUEHD
        )
    } else {
        arrayOf(
            MimeTypes.AUDIO_E_AC3_JOC,
            MimeTypes.AUDIO_TRUEHD,
            MimeTypes.AUDIO_DTS_HD,
            MimeTypes.AUDIO_E_AC3,
            MimeTypes.AUDIO_AC3,
            MimeTypes.AUDIO_DTS,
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

    val isLowRam = CineVaultApplication.isLowRamDevice(context)
    val maxHeapBytes = Runtime.getRuntime().maxMemory()
    val parallelRamActive = !bypassParallelRam &&
        parallelRamSession != null &&
        !parallelRamSession.isDisabled
    // Cap ExoPlayer RAM buffer tightly by physical TV RAM so 1.5-2 GB Android TV boxes
    // keep safe headroom for 4K MediaCodec + SurfaceFlinger + libass without LMK kills.
    val targetBufferBytes = if (isLowRam) {
        if (parallelRamActive) {
            (maxHeapBytes * 24L / 100L)
                .coerceIn(36L * 1024L * 1024L, 48L * 1024L * 1024L)
                .toInt()
        } else {
            (maxHeapBytes * 28L / 100L)
                .coerceIn(42L * 1024L * 1024L, 56L * 1024L * 1024L)
                .toInt()
        }
    } else if (parallelRamActive) {
        (maxHeapBytes * 30L / 100L)
            .coerceIn(72L * 1024L * 1024L, 120L * 1024L * 1024L)
            .toInt()
    } else {
        (maxHeapBytes * 34L / 100L)
            .coerceIn(84L * 1024L * 1024L, 136L * 1024L * 1024L)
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
        primaryStreamUrl = primaryStreamUrl,
        onContentLengthResolved = onContentLengthResolved
    )

    val loadErrorHandlingPolicy = ResilientLoadErrorHandlingPolicy(8)

    val baseExtractorsFactory = DefaultExtractorsFactory()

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
                .withAssMkvSupport(candidateParserFactory, handler)
            val candidateMediaSource = DefaultMediaSourceFactory(dataSourceFactory, candidateExtractors)
                .setSubtitleParserFactory(candidateParserFactory)
                .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
            val candidateRenderers = SubtitleOffsetAssRenderersFactory(
                delegate = AssRenderersFactory(handler, renderersFactory),
                offsetUsProvider = subtitleOffsetUsProvider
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

    val exoPlayer = ExoPlayer.Builder(context, wiredRenderersFactory)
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
    return WiredExoPlayer(
        exoPlayer = exoPlayer,
        assHandler = if (assInitialized) wiredAssHandler else null,
        usesLibassOverlay = assInitialized && libassRenderMode.usesOverlayView
    )
}

/**
 * Downmixes 3-to-8 channel PCM (2.1, 4.0, 5.0, 5.1, 6.1, 7.1 TrueHD / DTS-HD MA) to 2.0 Stereo
 * so TV boxes with stereo-only AudioTrack HALs play multi-channel tracks cleanly with clear dialogue.
 */
@OptIn(UnstableApi::class)
internal fun buildStereoDownmixAudioProcessor(): ChannelMixingAudioProcessor {
    return ChannelMixingAudioProcessor().apply {
        // 3ch (2.1 / 3.0: FL, FR, FC/LFE)
        putChannelMixingMatrix(
            ChannelMixingMatrix(
                3,
                2,
                floatArrayOf(
                    0.70f, 0.00f,
                    0.00f, 0.70f,
                    0.48f, 0.48f
                )
            )
        )
        // 4ch (Quad: FL, FR, RL, RR)
        putChannelMixingMatrix(
            ChannelMixingMatrix(
                4,
                2,
                floatArrayOf(
                    0.65f, 0.00f,
                    0.00f, 0.65f,
                    0.45f, 0.00f,
                    0.00f, 0.45f
                )
            )
        )
        // 5ch (5.0: FL, FR, FC, RL, RR)
        putChannelMixingMatrix(
            ChannelMixingMatrix(
                5,
                2,
                floatArrayOf(
                    0.56f, 0.00f,
                    0.00f, 0.56f,
                    0.42f, 0.42f,
                    0.38f, 0.00f,
                    0.00f, 0.38f
                )
            )
        )
        // 6ch (5.1: FL, FR, FC, LFE, RL, RR)
        putChannelMixingMatrix(
            ChannelMixingMatrix(
                6,
                2,
                floatArrayOf(
                    0.54f, 0.00f,
                    0.00f, 0.54f,
                    0.40f, 0.40f,
                    0.12f, 0.12f,
                    0.36f, 0.00f,
                    0.00f, 0.36f
                )
            )
        )
        // 7ch (6.1: FL, FR, FC, LFE, BC, SL, SR)
        putChannelMixingMatrix(
            ChannelMixingMatrix(
                7,
                2,
                floatArrayOf(
                    0.50f, 0.00f,
                    0.00f, 0.50f,
                    0.38f, 0.38f,
                    0.10f, 0.10f,
                    0.26f, 0.26f,
                    0.32f, 0.00f,
                    0.00f, 0.32f
                )
            )
        )
        // 8ch (7.1 TrueHD / DTS-HD MA: FL, FR, FC, LFE, BL, BR, SL, SR)
        putChannelMixingMatrix(
            ChannelMixingMatrix(
                8,
                2,
                floatArrayOf(
                    0.46f, 0.00f,
                    0.00f, 0.46f,
                    0.36f, 0.36f,
                    0.10f, 0.10f,
                    0.26f, 0.00f,
                    0.00f, 0.26f,
                    0.26f, 0.00f,
                    0.00f, 0.26f
                )
            )
        )
    }
}
