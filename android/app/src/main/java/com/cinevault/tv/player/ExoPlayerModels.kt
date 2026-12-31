package com.cinevault.tv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.cinevault.tv.CineVaultApplication
import java.util.Locale
import kotlin.math.abs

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
            val constrainedMemory = CineVaultApplication.isLowRamDevice(context)
            val customRebuffer = rebufferCushionMs?.coerceIn(1_500, 30_000)
            return if (constrainedMemory) {
                val rebufferMs = when {
                    customRebuffer != null && preferStabilityAfterStall -> maxOf(customRebuffer, 8_000)
                    customRebuffer != null -> customRebuffer
                    preferStabilityAfterStall -> 8_000
                    else -> 5_000
                }
                ExoBufferConfig(
                    minBufferMs = maxOf(60_000, rebufferMs),
                    maxBufferMs = maxOf(120_000, rebufferMs),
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
                    minBufferMs = maxOf(120_000, rebufferMs),
                    maxBufferMs = maxOf(240_000, rebufferMs),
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
internal class ResilientLoadErrorHandlingPolicy(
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

fun formatPlaybackSpeed(speed: Float): String = when {
    abs(speed - 0.75f) < 0.05f -> "0.75x"
    abs(speed - 1.0f) < 0.05f -> "1x"
    abs(speed - 1.25f) < 0.05f -> "1.25x"
    abs(speed - 1.5f) < 0.05f -> "1.5x"
    abs(speed - 2.0f) < 0.05f -> "2x"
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

/**
 * Tracks audio underruns and severe video frame-drop bursts to detect A/V lip-sync drift
 * and request a bounded, cooldown-protected micro-resync without causing seek loops.
 */
internal class AudioSyncDriftTracker(
    private val underrunWindowMs: Long = DEFAULT_UNDERRUN_WINDOW_MS,
    private val underrunCountThreshold: Int = DEFAULT_UNDERRUN_COUNT_THRESHOLD,
    private val underrunTotalMsThreshold: Long = DEFAULT_UNDERRUN_TOTAL_MS_THRESHOLD,
    private val singleSevereUnderrunMs: Long = DEFAULT_SINGLE_SEVERE_UNDERRUN_MS,
    private val underrunCooldownMs: Long = DEFAULT_UNDERRUN_COOLDOWN_MS,
    private val videoDropThreshold: Int = DEFAULT_VIDEO_DROP_THRESHOLD,
    private val videoDropMaxElapsedMs: Long = DEFAULT_VIDEO_DROP_MAX_ELAPSED_MS,
    private val videoDropBurstWindowMs: Long = DEFAULT_VIDEO_DROP_BURST_WINDOW_MS,
    private val videoDropCooldownMs: Long = DEFAULT_VIDEO_DROP_COOLDOWN_MS
) {
    private data class UnderrunSample(val timestampMs: Long, val durationMs: Long)

    private val recentUnderruns = ArrayDeque<UnderrunSample>()
    private var lastResyncAtMs: Long = Long.MIN_VALUE
    private var lastVideoDropBurstAtMs: Long = Long.MIN_VALUE
    private var consecutiveVideoDropBursts: Int = 0

    fun canResyncNow(nowMs: Long, cooldownMs: Long = underrunCooldownMs): Boolean {
        if (lastResyncAtMs == Long.MIN_VALUE) return true
        return (nowMs - lastResyncAtMs) >= cooldownMs
    }

    fun recordAudioUnderrun(nowMs: Long, elapsedSinceLastFeedMs: Long): Boolean {
        if (elapsedSinceLastFeedMs <= 0L) return false
        while (recentUnderruns.isNotEmpty() && (nowMs - recentUnderruns.first().timestampMs) > underrunWindowMs) {
            recentUnderruns.removeFirst()
        }
        recentUnderruns.addLast(UnderrunSample(nowMs, elapsedSinceLastFeedMs))
        if (!canResyncNow(nowMs, underrunCooldownMs)) return false

        val totalUnderrunMs = recentUnderruns.sumOf { it.durationMs }
        val shouldResync = elapsedSinceLastFeedMs >= singleSevereUnderrunMs ||
            (recentUnderruns.size >= underrunCountThreshold && totalUnderrunMs >= underrunTotalMsThreshold)
        if (shouldResync) {
            recordResyncPerformed(nowMs)
        }
        return shouldResync
    }

    fun recordVideoFrameDropBurst(nowMs: Long, droppedFrames: Int, elapsedMs: Long): Boolean {
        if (droppedFrames < videoDropThreshold || elapsedMs !in 1L..videoDropMaxElapsedMs) {
            consecutiveVideoDropBursts = 0
            lastVideoDropBurstAtMs = Long.MIN_VALUE
            return false
        }
        val withinWindow = lastVideoDropBurstAtMs != Long.MIN_VALUE &&
            (nowMs - lastVideoDropBurstAtMs) <= videoDropBurstWindowMs
        consecutiveVideoDropBursts = if (withinWindow) consecutiveVideoDropBursts + 1 else 1
        lastVideoDropBurstAtMs = nowMs

        if (consecutiveVideoDropBursts >= 2 && canResyncNow(nowMs, videoDropCooldownMs)) {
            recordResyncPerformed(nowMs)
            return true
        }
        return false
    }

    fun recordResyncPerformed(nowMs: Long) {
        lastResyncAtMs = nowMs
        recentUnderruns.clear()
        consecutiveVideoDropBursts = 0
        lastVideoDropBurstAtMs = Long.MIN_VALUE
    }

    fun reset() {
        recentUnderruns.clear()
        consecutiveVideoDropBursts = 0
        lastVideoDropBurstAtMs = Long.MIN_VALUE
    }

    companion object {
        const val DEFAULT_UNDERRUN_WINDOW_MS = 6_000L
        const val DEFAULT_UNDERRUN_COUNT_THRESHOLD = 3
        const val DEFAULT_UNDERRUN_TOTAL_MS_THRESHOLD = 900L
        const val DEFAULT_SINGLE_SEVERE_UNDERRUN_MS = 650L
        const val DEFAULT_UNDERRUN_COOLDOWN_MS = 15_000L
        const val DEFAULT_VIDEO_DROP_THRESHOLD = 35
        const val DEFAULT_VIDEO_DROP_MAX_ELAPSED_MS = 2_500L
        const val DEFAULT_VIDEO_DROP_BURST_WINDOW_MS = 8_000L
        const val DEFAULT_VIDEO_DROP_COOLDOWN_MS = 20_000L
    }
}
