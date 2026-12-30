package com.cinevault.tv.player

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
}
