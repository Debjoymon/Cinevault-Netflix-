package com.cinevault.tv.player

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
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
    safeTsExtractionMode: Boolean = false,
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
        primaryStreamUrl = primaryStreamUrl,
        onContentLengthResolved = onContentLengthResolved
    )

    val loadErrorHandlingPolicy = ResilientLoadErrorHandlingPolicy(8)

    // Blu-ray M2TS H.264/HEVC streams already include mandatory Access Unit Delimiters (AUDs).
    // Avoid FLAG_DETECT_ACCESS_UNITS (splits multi-slice Blu-ray frames & triggers Media3 1.8.0
    // ReorderingBufferQueue IAE on un-timestamped SEI) and FLAG_ALLOW_NON_IDR_KEYFRAMES (feeds
    // open-GOP non-IDR references into hardware decoders, causing ERROR_CODE_FAILED_RUNTIME_CHECK).
    val tsExtractorFlags = if (safeTsExtractionMode) {
        0
    } else {
        DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
    }
    val tsTimestampSearchBytes = 4096 * 188

    val baseExtractorsFactory = DefaultExtractorsFactory()
        .setTsExtractorFlags(tsExtractorFlags)
        .setTsExtractorTimestampSearchBytes(tsTimestampSearchBytes)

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
                .setTsExtractorFlags(tsExtractorFlags)
                .setTsExtractorTimestampSearchBytes(tsTimestampSearchBytes)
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
