package com.cinevault.tv.player

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleAutoSyncAndAudioTest {

    @Test
    fun parsesSrtVttAndAssTimestampsAccurately() {
        val srt = """
            1
            00:00:10,500 --> 00:00:13,000
            Hello there.

            2
            00:01:02,250 --> 00:01:05,000
            General Kenobi.
        """.trimIndent()
        assertEquals(listOf(10_500L, 62_250L), SubtitleAutoSyncEstimator.parseCueStartTimesMs(srt))

        val vtt = """
            WEBVTT

            00:15.100 --> 00:18.000
            Line one

            01:05:00.500 --> 01:05:03.000
            Line two
        """.trimIndent()
        assertEquals(listOf(15_100L, 3_900_500L), SubtitleAutoSyncEstimator.parseCueStartTimesMs(vtt))

        val ass = """
            [Events]
            Dialogue: 0,0:00:20.45,0:00:23.10,Default,,0,0,0,,Opening line
            Dialogue: 0,0:02:00.05,0:02:02.50,Default,,0,0,0,,Second line
        """.trimIndent()
        assertEquals(listOf(20_450L, 120_050L), SubtitleAutoSyncEstimator.parseCueStartTimesMs(ass))
    }

    @Test
    fun estimatesPositiveAndNegativeOffsetsWithJitter() {
        val external = listOf(10_000L, 25_000L, 42_000L, 60_000L, 85_000L, 110_000L)
        // External cues are 2.4s earlier than embedded dialogue -> need +2400ms delay
        val embeddedLater = listOf(12_380L, 27_450L, 44_390L, 62_410L, 87_400L)
        val posEst = SubtitleAutoSyncEstimator.estimateOffsetMs(embeddedLater, external)
        assertNotNull(posEst)
        assertEquals(2_400L, posEst!!.offsetMs)
        assertTrue(posEst.confidence >= 0.8f)

        // External cues are 1.8s later than embedded dialogue -> need -1800ms shift
        val embeddedEarlier = listOf(8_200L, 23_180L, 40_220L, 58_200L)
        val negEst = SubtitleAutoSyncEstimator.estimateOffsetMs(embeddedEarlier, external)
        assertNotNull(negEst)
        assertEquals(-1_800L, negEst!!.offsetMs)
    }

    @Test
    fun returnsZeroWhenAlreadyInSyncAndNullOnRandomNoise() {
        val external = listOf(10_000L, 20_000L, 30_000L, 40_000L)
        val aligned = listOf(10_050L, 19_960L, 30_080L, 39_950L)
        val alignedEst = SubtitleAutoSyncEstimator.estimateOffsetMs(aligned, external)
        assertNotNull(alignedEst)
        assertEquals(0L, alignedEst!!.offsetMs)

        // Uncorrelated timestamps should not produce a bogus offset
        val noise = listOf(11_100L, 24_700L, 39_200L, 55_900L, 71_300L)
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(noise, external))

        // Too few samples returns null
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(listOf(10_000L, 20_000L), external))
    }

    @Test
    fun audioOutputModeMigratesLegacyPassthroughAndResolvesStereo() {
        assertEquals(AudioOutputMode.PASSTHROUGH, AudioOutputMode.fromPref(null, legacyPassthroughEnabled = true))
        assertEquals(AudioOutputMode.PCM, AudioOutputMode.fromPref(null, legacyPassthroughEnabled = false))
        assertEquals(AudioOutputMode.STEREO, AudioOutputMode.fromPref("stereo", legacyPassthroughEnabled = true))
        assertTrue(AudioOutputMode.STEREO.isForcedStereo)
        assertFalse(AudioOutputMode.STEREO.isPassthrough)
        assertTrue(AudioOutputMode.PASSTHROUGH.isPassthrough)
    }

    @Test
    fun parsesUtf16LeBomSubtitleFilesAccurately() {
        val tempFile = File.createTempFile("cinevault_sub_utf16", ".srt")
        try {
            val content = "1\r\n00:00:05,250 --> 00:00:07,500\r\nHello\r\n\r\n2\r\n00:00:12,750 --> 00:00:15,000\r\nWorld\r\n"
            val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
            tempFile.writeBytes(bom + content.toByteArray(Charsets.UTF_16LE))
            assertEquals(listOf(5_250L, 12_750L), SubtitleAutoSyncEstimator.parseFileCueStartTimesMs(tempFile))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun handlesTranslatedSubtitleJitterAndSdhNoise() {
        val external = listOf(10_000L, 22_000L, 38_000L, 55_000L, 70_000L)
        // 3 dialogue lines shifted by +1.5s with up to ±350ms translation timing jitter, plus 3 unrelated SDH cues
        val embeddedWithSdh = listOf(
            3_000L,
            11_800L, // +1800ms (+300 jitter)
            16_500L, // SDH noise
            23_180L, // +1180ms (-320 jitter)
            29_400L, // SDH noise
            39_520L  // +1520ms (+20 jitter)
        )
        val est = SubtitleAutoSyncEstimator.estimateOffsetMs(embeddedWithSdh, external)
        assertNotNull(est)
        assertEquals(1_500L, est!!.offsetMs)
        assertEquals(3, est.matchedCount)
        assertEquals(6, est.totalSamples)
    }
}
