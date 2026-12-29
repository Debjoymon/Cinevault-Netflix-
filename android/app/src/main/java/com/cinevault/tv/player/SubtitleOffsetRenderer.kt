package com.cinevault.tv.player

import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import java.util.Locale

const val SUBTITLE_OFFSET_MIN_MS = -30_000L
const val SUBTITLE_OFFSET_MAX_MS = 30_000L
const val SUBTITLE_OFFSET_STEP_MS = 500L

fun clampSubtitleOffsetMs(offsetMs: Long): Long =
    offsetMs.coerceIn(SUBTITLE_OFFSET_MIN_MS, SUBTITLE_OFFSET_MAX_MS)

fun computeShiftedSubtitlePositionUs(positionUs: Long, offsetUs: Long): Long =
    if (positionUs == C.TIME_UNSET || offsetUs == 0L) {
        positionUs
    } else {
        (positionUs - offsetUs).coerceAtLeast(0L)
    }

fun formatSubtitleOffsetSeconds(offsetMs: Long): String = when {
    offsetMs == 0L -> "0.0s"
    offsetMs > 0L -> String.format(Locale.US, "+%.1fs", offsetMs / 1000.0)
    else -> String.format(Locale.US, "%.1fs", offsetMs / 1000.0)
}

@OptIn(UnstableApi::class)
class SubtitleOffsetRenderer(
    delegate: Renderer,
    private val offsetUsProvider: () -> Long,
    private val onOffsetChanged: (() -> Unit)? = null
) : ForwardingRenderer(delegate) {

    private var lastAppliedOffsetUs: Long = offsetUsProvider()

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val currentOffsetUs = offsetUsProvider()
        if (currentOffsetUs != lastAppliedOffsetUs) {
            lastAppliedOffsetUs = currentOffsetUs
            onOffsetChanged?.invoke()
        }
        val shiftedPositionUs = computeShiftedSubtitlePositionUs(positionUs, currentOffsetUs)
        super.render(shiftedPositionUs, elapsedRealtimeUs)
    }
}

@OptIn(UnstableApi::class)
class SubtitleOffsetAssRenderersFactory(
    private val delegate: RenderersFactory,
    private val offsetUsProvider: () -> Long
) : RenderersFactory {

    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput
    ): Array<Renderer> {
        val renderers = delegate.createRenderers(
            eventHandler,
            videoRendererEventListener,
            audioRendererEventListener,
            textRendererOutput,
            metadataRendererOutput
        )
        for (i in renderers.indices) {
            val renderer = renderers[i]
            if (renderer !is SubtitleOffsetRenderer && renderer.name == ASS_RENDERER_NAME) {
                renderers[i] = SubtitleOffsetRenderer(
                    delegate = renderer,
                    offsetUsProvider = offsetUsProvider
                )
            }
        }
        return renderers
    }

    override fun createSecondaryRenderer(
        renderer: Renderer,
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput
    ): Renderer? {
        return delegate.createSecondaryRenderer(
            renderer,
            eventHandler,
            videoRendererEventListener,
            audioRendererEventListener,
            textRendererOutput,
            metadataRendererOutput
        )
    }

    private companion object {
        const val ASS_RENDERER_NAME = "AssRenderer"
    }
}
