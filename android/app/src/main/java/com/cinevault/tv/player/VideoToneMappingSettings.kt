package com.cinevault.tv.player

import android.content.Context
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.ColorInfo
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class HdrToSdrMode(
    val prefValue: String,
    val label: String,
    val shortLabel: String,
    val playerButtonLabel: String,
    val description: String
) {
    OFF(
        prefValue = "off",
        label = "Off (Native HDR / Dolby Vision)",
        shortLabel = "Native HDR",
        playerButtonLabel = "HDR: Native",
        description = "Plays HDR10, HDR10+, HLG, and Dolby Vision natively without conversion."
    ),
    SDR_BALANCED(
        prefValue = "sdr_balanced",
        label = "SDR Balanced (Recommended)",
        shortLabel = "SDR Balanced",
        playerButtonLabel = "SDR: Balanced",
        description = "Converts HDR10, HDR10+, HLG, and compatible Dolby Vision to natural SDR so your TV stays in bright SDR mode."
    ),
    SDR_BRIGHT(
        prefValue = "sdr_bright",
        label = "SDR Bright (+18% lift)",
        shortLabel = "SDR Bright",
        playerButtonLabel = "SDR: Bright",
        description = "Converts HDR/DV to SDR with a brighter midtone lift while preserving deep black levels."
    ),
    SDR_VIVID(
        prefValue = "sdr_vivid",
        label = "SDR Vivid (+24% lift & color)",
        shortLabel = "SDR Vivid",
        playerButtonLabel = "SDR: Vivid",
        description = "Converts HDR/DV to SDR with extra brightness lift and subtle color boost for bright rooms or dim HDR panels."
    );

    val isSdrConversionEnabled: Boolean
        get() = this != OFF

    fun next(): HdrToSdrMode = when (this) {
        OFF -> SDR_BALANCED
        SDR_BALANCED -> SDR_BRIGHT
        SDR_BRIGHT -> SDR_VIVID
        SDR_VIVID -> OFF
    }

    companion object {
        fun fromPref(value: String?): HdrToSdrMode =
            entries.firstOrNull { it.prefValue == value } ?: OFF
    }
}

class VideoSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _hdrToSdrMode = MutableStateFlow(
        HdrToSdrMode.fromPref(prefs.getString(KEY_HDR_TO_SDR_MODE, null))
    )
    val hdrToSdrMode: StateFlow<HdrToSdrMode> = _hdrToSdrMode.asStateFlow()

    fun setHdrToSdrMode(mode: HdrToSdrMode) {
        if (_hdrToSdrMode.value == mode) return
        _hdrToSdrMode.value = mode
        prefs.edit().putString(KEY_HDR_TO_SDR_MODE, mode.prefValue).apply()
    }

    fun cycleHdrToSdrMode(): HdrToSdrMode {
        val next = _hdrToSdrMode.value.next()
        setHdrToSdrMode(next)
        return next
    }

    companion object {
        private const val PREFS_NAME = "cinevault_player_prefs"
        private const val KEY_HDR_TO_SDR_MODE = "hdr_to_sdr_mode"
    }
}

@OptIn(UnstableApi::class)
internal fun buildSdrVideoEffects(mode: HdrToSdrMode): List<Effect> = when (mode) {
    HdrToSdrMode.OFF -> emptyList()
    // On Android 12+ (API 31+), KEY_COLOR_TRANSFER_REQUEST performs hardware HDR->SDR tone-mapping
    // with zero OpenGL shader copy overhead; avoid extra GPU passes that can drop 4K frames on TV boxes.
    HdrToSdrMode.SDR_BALANCED -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        emptyList()
    } else {
        listOf(
            RgbAdjustment.Builder()
                .setRedScale(1.06f)
                .setGreenScale(1.06f)
                .setBlueScale(1.06f)
                .build()
        )
    }
    HdrToSdrMode.SDR_BRIGHT -> listOf(
        RgbAdjustment.Builder()
            .setRedScale(1.18f)
            .setGreenScale(1.18f)
            .setBlueScale(1.18f)
            .build(),
        Contrast(0.05f)
    )
    HdrToSdrMode.SDR_VIVID -> listOf(
        RgbAdjustment.Builder()
            .setRedScale(1.24f)
            .setGreenScale(1.24f)
            .setBlueScale(1.24f)
            .build(),
        HslAdjustment.Builder()
            .adjustSaturation(14f)
            .build(),
        Contrast(0.08f)
    )
}

@OptIn(UnstableApi::class)
internal fun isHdrOrDolbyVisionFormat(format: Format): Boolean {
    if (ColorInfo.isTransferHdr(format.colorInfo)) return true
    if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) return true
    val codecs = format.codecs?.lowercase(Locale.US).orEmpty()
    if (codecs.startsWith("dvhe") || codecs.startsWith("dvh1") || codecs.startsWith("dav1")) {
        return true
    }
    return false
}

internal fun isDolbyVisionProfile5(codecs: String?): Boolean {
    val lower = codecs?.trim()?.lowercase(Locale.US).orEmpty()
    return lower.startsWith("dvhe.05") || lower.startsWith("dvh1.05")
}

internal fun isDolbyVisionProfile7(codecs: String?): Boolean {
    val lower = codecs?.trim()?.lowercase(Locale.US).orEmpty()
    return lower.startsWith("dvhe.07") || lower.startsWith("dvh1.07")
}

internal fun isSoftwareDecoderName(name: String): Boolean {
    return name.startsWith("c2.android.", ignoreCase = true) ||
        name.startsWith("omx.google.", ignoreCase = true) ||
        name.contains(".sw.", ignoreCase = true)
}

@OptIn(UnstableApi::class)
internal class HdrToSdrCodecAdapterFactory(
    private val delegate: MediaCodecAdapter.Factory
) : MediaCodecAdapter.Factory {
    override fun createAdapter(configuration: MediaCodecAdapter.Configuration): MediaCodecAdapter {
        var appliedSdrRequest = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isHdrOrDolbyVisionFormat(configuration.format)) {
            runCatching {
                configuration.mediaFormat.setInteger(
                    MediaFormat.KEY_COLOR_TRANSFER_REQUEST,
                    MediaFormat.COLOR_TRANSFER_SDR_VIDEO
                )
                appliedSdrRequest = true
            }
        }
        return try {
            delegate.createAdapter(configuration)
        } catch (err: Exception) {
            if (appliedSdrRequest && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    configuration.mediaFormat.removeKey(MediaFormat.KEY_COLOR_TRANSFER_REQUEST)
                }
                delegate.createAdapter(configuration)
            } else {
                throw err
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal class HdrToSdrMediaCodecVideoRenderer(
    context: Context,
    codecAdapterFactory: MediaCodecAdapter.Factory,
    mediaCodecSelector: MediaCodecSelector,
    allowedJoiningTimeMs: Long,
    enableDecoderFallback: Boolean,
    eventHandler: Handler,
    eventListener: VideoRendererEventListener,
    maxDroppedFramesToNotify: Int,
    private val preferHevcForBackwardCompatibleDv: Boolean = true
) : MediaCodecVideoRenderer(
    context,
    codecAdapterFactory,
    mediaCodecSelector,
    allowedJoiningTimeMs,
    enableDecoderFallback,
    eventHandler,
    eventListener,
    maxDroppedFramesToNotify
) {
    @Throws(MediaCodecUtil.DecoderQueryException::class)
    override fun getDecoderInfos(
        mediaCodecSelector: MediaCodecSelector,
        format: Format,
        requiresSecureDecoder: Boolean
    ): List<MediaCodecInfo> {
        val defaultDecoders = super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder)
        if (format.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION) {
            return defaultDecoders
        }
        // Keep DV Profile 5 on native DV decoders (no HDR10 base layer -> plain HEVC would tint purple/green).
        if (isDolbyVisionProfile5(format.codecs)) {
            return defaultDecoders
        }
        val hevcDecoders = runCatching {
            mediaCodecSelector.getDecoderInfos(MimeTypes.VIDEO_H265, requiresSecureDecoder, false)
        }.getOrDefault(emptyList())
        if (hevcDecoders.isEmpty()) {
            return defaultDecoders
        }

        if (preferHevcForBackwardCompatibleDv) {
            // For backward-compatible DV profiles (Profile 7, 8, 8.1, 8.4, 4), prefer HEVC base-layer decoders
            // so the TV stays out of dark Dolby Vision mode and tone-maps HDR10 cleanly to bright SDR.
            val combined = ArrayList<MediaCodecInfo>(hevcDecoders.size + defaultDecoders.size)
            val seenNames = HashSet<String>()
            hevcDecoders.forEach { info ->
                if (seenNames.add(info.name)) combined.add(info)
            }
            defaultDecoders.forEach { info ->
                if (seenNames.add(info.name)) combined.add(info)
            }
            return combined
        }

        // In Native HDR mode: keep hardware DV decoders first, EXCEPT when no hardware DV decoder exists
        // or the stream is Profile 7 (dual-layer Blu-ray remux) where hardware HEVC HDR10 avoids software lag.
        val hwDv = defaultDecoders.filter { !it.softwareOnly && !isSoftwareDecoderName(it.name) }
        val swDv = defaultDecoders.filter { it.softwareOnly || isSoftwareDecoderName(it.name) }
        val hwHevc = hevcDecoders.filter { !it.softwareOnly && !isSoftwareDecoderName(it.name) }
        val swHevc = hevcDecoders.filter { it.softwareOnly || isSoftwareDecoderName(it.name) }

        val combined = ArrayList<MediaCodecInfo>(defaultDecoders.size + hevcDecoders.size)
        val seenNames = HashSet<String>()
        val addUnique: (List<MediaCodecInfo>) -> Unit = { list ->
            list.forEach { info -> if (seenNames.add(info.name)) combined.add(info) }
        }
        if (hwDv.isEmpty() || isDolbyVisionProfile7(format.codecs)) {
            addUnique(hwHevc)
            addUnique(hwDv)
        } else {
            addUnique(hwDv)
            addUnique(hwHevc)
        }
        addUnique(swDv)
        addUnique(swHevc)
        return combined
    }
}
