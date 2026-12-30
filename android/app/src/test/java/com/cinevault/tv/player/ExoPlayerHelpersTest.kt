package com.cinevault.tv.player

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExoPlayerHelpersTest {

    @Test
    fun formatPlaybackSpeed_formatsPresetsAndCustomValues() {
        assertEquals("0.75x", formatPlaybackSpeed(0.75f))
        assertEquals("1x", formatPlaybackSpeed(1.0f))
        assertEquals("1x", formatPlaybackSpeed(1.02f))
        assertEquals("1.25x", formatPlaybackSpeed(1.25f))
        assertEquals("1.5x", formatPlaybackSpeed(1.5f))
        assertEquals("2x", formatPlaybackSpeed(2.0f))
        assertEquals("3.0x", formatPlaybackSpeed(3.0f))
    }

    @Test
    fun formatMediaTime_handlesSpecialAndStandardDurations() {
        assertEquals("0:00", formatMediaTime(-5.0))
        assertEquals("0:00", formatMediaTime(Double.NaN))
        assertEquals("0:00", formatMediaTime(Double.POSITIVE_INFINITY))
        assertEquals("0:00", formatMediaTime(0.0))
        assertEquals("1:05", formatMediaTime(65.0))
        assertEquals("1:01:01", formatMediaTime(3661.0))
    }

    @Test
    fun exoBufferConfig_acceptsValidConfiguration() {
        val cfg = ExoBufferConfig(
            minBufferMs = 60_000,
            maxBufferMs = 120_000,
            bufferForPlaybackMs = 1_500,
            bufferForPlaybackAfterRebufferMs = 5_000,
            backBufferMs = 5_000
        )
        assertEquals(60_000, cfg.minBufferMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun exoBufferConfig_rejectsNegativePlaybackBuffer() {
        ExoBufferConfig(10_000, 20_000, -1, 5_000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun exoBufferConfig_rejectsNegativeRebuffer() {
        ExoBufferConfig(10_000, 20_000, 1_000, -1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun exoBufferConfig_rejectsMinLessThanPlayback() {
        ExoBufferConfig(1_000, 20_000, 2_000, 500)
    }

    @Test(expected = IllegalArgumentException::class)
    fun exoBufferConfig_rejectsMinLessThanRebuffer() {
        ExoBufferConfig(2_000, 20_000, 1_000, 5_000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun exoBufferConfig_rejectsMaxLessThanMin() {
        ExoBufferConfig(20_000, 10_000, 1_000, 2_000)
    }

    @Test
    fun exoTrackMetadataHelper_formatsAudioVideoAndSubtitleLabels() {
        assertEquals("AAC", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_AAC))
        assertEquals("AC-3", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_AC3))
        assertEquals("E-AC-3", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_E_AC3))
        assertEquals("E-AC-3 Atmos", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_E_AC3_JOC))
        assertEquals("DTS", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_DTS))
        assertEquals("DTS-HD", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_DTS_HD))
        assertEquals("TrueHD", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_TRUEHD))
        assertEquals("Opus", ExoTrackMetadataHelper.audioCodecLabel(MimeTypes.AUDIO_OPUS))
        assertEquals("DTS:X", ExoTrackMetadataHelper.audioCodecLabel("audio/vnd.dts.uhd"))
        assertEquals("ALAC", ExoTrackMetadataHelper.audioCodecLabel("audio/alac"))
        assertNull(ExoTrackMetadataHelper.audioCodecLabel(null))

        assertNull(ExoTrackMetadataHelper.audioChannelLayoutLabel(0))
        assertEquals("Mono", ExoTrackMetadataHelper.audioChannelLayoutLabel(1))
        assertEquals("Stereo", ExoTrackMetadataHelper.audioChannelLayoutLabel(2))
        assertEquals("2.1", ExoTrackMetadataHelper.audioChannelLayoutLabel(3))
        assertEquals("5.1", ExoTrackMetadataHelper.audioChannelLayoutLabel(6))
        assertEquals("6.1", ExoTrackMetadataHelper.audioChannelLayoutLabel(7))
        assertEquals("7.1", ExoTrackMetadataHelper.audioChannelLayoutLabel(8))
        assertEquals("10ch", ExoTrackMetadataHelper.audioChannelLayoutLabel(10))

        assertEquals("SRT", ExoTrackMetadataHelper.subtitleCodecLabel(MimeTypes.APPLICATION_SUBRIP))
        assertEquals("VTT", ExoTrackMetadataHelper.subtitleCodecLabel(MimeTypes.TEXT_VTT))
        assertEquals("ASS/SSA", ExoTrackMetadataHelper.subtitleCodecLabel(MimeTypes.TEXT_SSA))
        assertEquals("PGS", ExoTrackMetadataHelper.subtitleCodecLabel(MimeTypes.APPLICATION_PGS))
        assertEquals("CC", ExoTrackMetadataHelper.subtitleCodecLabel(MimeTypes.APPLICATION_CEA708))
        assertNull(ExoTrackMetadataHelper.subtitleCodecLabel("text/unknown"))
    }

    @Test
    fun exoTrackMetadataHelper_formatsBitrateAndEstimatesFromSize() {
        assertEquals("850 kbps", ExoTrackMetadataHelper.formatVideoBitrate(850_000L))
        assertEquals("12.5 Mbps", ExoTrackMetadataHelper.formatVideoBitrate(12_500_000L))
        assertEquals("125 Mbps", ExoTrackMetadataHelper.formatVideoBitrate(125_400_000L))

        assertEquals(0L, ExoTrackMetadataHelper.resolveEstimatedVideoBitrateBps(0L, 120_000L, 0L))
        assertEquals(0L, ExoTrackMetadataHelper.resolveEstimatedVideoBitrateBps(5_000_000L, 10_000L, 0L))
        // 100 MB over 100s = 8 Mbps overall; minus 640 kbps audio = 7.36 Mbps
        assertEquals(
            7_360_000L,
            ExoTrackMetadataHelper.resolveEstimatedVideoBitrateBps(
                totalBytes = 100_000_000L,
                durationMs = 100_000L,
                selectedAudioBitrateBps = 640_000L
            )
        )
        // Unrealistically high bitrate is rejected
        assertEquals(0L, ExoTrackMetadataHelper.resolveEstimatedVideoBitrateBps(100_000_000_000L, 20_000L, 0L))
    }

    @Test
    fun exoTrackMetadataHelper_infersStreamMimeAndFormatsErrors() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            ExoTrackMetadataHelper.inferStreamMimeFromUrl("https://cdn.example.com/master.m3u8?token=1")
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            ExoTrackMetadataHelper.inferStreamMimeFromUrl("https://cdn.example.com/list.m3u")
        )
        assertEquals(
            MimeTypes.APPLICATION_MPD,
            ExoTrackMetadataHelper.inferStreamMimeFromUrl("https://cdn.example.com/manifest.mpd#seg")
        )
        assertNull(ExoTrackMetadataHelper.inferStreamMimeFromUrl("https://cdn.example.com/movie.mkv"))

        assertEquals(
            "fallback",
            ExoTrackMetadataHelper.buildContainerUnsupportedMessage(null, "fallback")
        )
        assertEquals(
            "Source returned HTTP 403.",
            ExoTrackMetadataHelper.buildContainerUnsupportedMessage(
                StreamProbeResult(403, "https://x", "text/plain", null, false, false, null),
                "fallback"
            )
        )
        assertEquals(
            "This source returned a web page instead of video.",
            ExoTrackMetadataHelper.buildContainerUnsupportedMessage(
                StreamProbeResult(200, "https://x", "text/html", null, false, true, null),
                "fallback"
            )
        )
        assertEquals(
            "Unsupported or unreadable binary stream format.",
            ExoTrackMetadataHelper.buildContainerUnsupportedMessage(
                StreamProbeResult(200, "https://x", "application/octet-stream", null, false, false, null, isBinaryData = true),
                "fallback"
            )
        )

        assertNull(ExoTrackMetadataHelper.formatCauseDetail(null, null))
        assertEquals(
            "IllegalStateException: Boom",
            ExoTrackMetadataHelper.formatCauseDetail(IllegalStateException("Boom"), "outer")
        )
        assertEquals(
            "RuntimeException",
            ExoTrackMetadataHelper.formatCauseDetail(RuntimeException(), "outer")
        )
    }

    @Test
    fun computeNextScrubTargetSeconds_coalescesRapidDeltasAndClampsToDuration() {
        val first = CineVaultExoEngine.computeNextScrubTargetSeconds(
            currentSeconds = 120.0,
            pendingScrubSeconds = null,
            durationSeconds = 3600.0,
            deltaSeconds = 10.0
        )
        assertEquals(130.0, first, 0.001)

        val second = CineVaultExoEngine.computeNextScrubTargetSeconds(
            currentSeconds = 120.0,
            pendingScrubSeconds = first,
            durationSeconds = 3600.0,
            deltaSeconds = 10.0
        )
        assertEquals(140.0, second, 0.001)

        val clampedHigh = CineVaultExoEngine.computeNextScrubTargetSeconds(
            currentSeconds = 3595.0,
            pendingScrubSeconds = null,
            durationSeconds = 3600.0,
            deltaSeconds = 30.0
        )
        assertEquals(3600.0, clampedHigh, 0.001)

        val clampedLow = CineVaultExoEngine.computeNextScrubTargetSeconds(
            currentSeconds = 5.0,
            pendingScrubSeconds = null,
            durationSeconds = 3600.0,
            deltaSeconds = -20.0
        )
        assertEquals(0.0, clampedLow, 0.001)
    }

    @Test
    fun computeProgressiveSeekStepSeconds_rampsAndCapsByDuration() {
        val twoHours = 7200.0
        assertEquals(10.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(0, twoHours), 0.001)
        assertEquals(10.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(3, twoHours), 0.001)
        assertEquals(30.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(4, twoHours), 0.001)
        assertEquals(30.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(10, twoHours), 0.001)
        assertEquals(60.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(11, twoHours), 0.001)
        assertEquals(60.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(20, twoHours), 0.001)
        assertEquals(120.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(21, twoHours), 0.001)

        // Duration caps
        assertEquals(30.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(25, 900.0), 0.001)
        assertEquals(60.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(25, 2400.0), 0.001)

        // Seekbar base step 15s
        assertEquals(15.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(0, twoHours, baseStepSeconds = 15.0), 0.001)
        assertEquals(30.0, CineVaultExoEngine.computeProgressiveSeekStepSeconds(6, twoHours, baseStepSeconds = 15.0), 0.001)
    }

    @Test
    fun formatSeekDeltaSeconds_formatsSecondsAndMinutes() {
        assertEquals("+10s", CineVaultExoEngine.formatSeekDeltaSeconds(10))
        assertEquals("-30s", CineVaultExoEngine.formatSeekDeltaSeconds(-30))
        assertEquals("+2m", CineVaultExoEngine.formatSeekDeltaSeconds(120))
        assertEquals("-2m 30s", CineVaultExoEngine.formatSeekDeltaSeconds(-150))
        assertEquals("0s", CineVaultExoEngine.formatSeekDeltaSeconds(0))
    }
}
