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
        val embeddedEarlier = listOf(8_200L, 23_180L, 40_220L, 58_200L, 83_190L)
        val negEst = SubtitleAutoSyncEstimator.estimateOffsetMs(embeddedEarlier, external)
        assertNotNull(negEst)
        assertEquals(-1_800L, negEst!!.offsetMs)
    }

    @Test
    fun returnsZeroWhenAlreadyInSyncAndNullOnRandomNoise() {
        val external = listOf(10_000L, 23_000L, 39_000L, 54_000L, 72_000L, 95_000L)
        val aligned = listOf(10_050L, 22_960L, 39_080L, 53_950L, 72_020L)
        val alignedEst = SubtitleAutoSyncEstimator.estimateOffsetMs(aligned, external)
        assertNotNull(alignedEst)
        assertEquals(0L, alignedEst!!.offsetMs)

        // Uncorrelated timestamps should not produce a bogus offset
        val noise = listOf(11_100L, 24_700L, 39_200L, 55_900L, 71_300L)
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(noise, external))

        // Too few samples (< 4) returns null
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(listOf(10_000L, 23_000L, 39_000L), external))
    }

    @Test
    fun requiresAllFourMatchesAtMinimumSampleCount() {
        val external = listOf(10_000L, 25_000L, 42_000L, 60_000L, 85_000L)
        val fourAligned = listOf(11_500L, 26_480L, 43_520L, 61_510L)
        val est = SubtitleAutoSyncEstimator.estimateOffsetMs(fourAligned, external)
        assertNotNull(est)
        assertEquals(1_500L, est!!.offsetMs)
        assertEquals(4, est.matchedCount)

        // 3 matching + 1 unrelated cue (< 4 matched) must return null
        val threeAlignedOneNoise = listOf(11_500L, 26_480L, 43_520L, 73_900L)
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(threeAlignedOneNoise, external))
    }

    @Test
    fun centersVotingPlateauToAvoidLeftmostBinBias() {
        val external = listOf(10_000L, 22_000L, 38_000L, 55_000L, 70_000L)
        // Deltas: +1400, +1400, +1500, +1500, +1760 -> plateau [1500, 1600], centered around +1500ms
        val embedded = listOf(11_400L, 23_400L, 39_500L, 56_500L, 71_760L)
        val est = SubtitleAutoSyncEstimator.estimateOffsetMs(embedded, external)
        assertNotNull(est)
        assertEquals(1_500L, est!!.offsetMs)
        assertEquals(5, est.matchedCount)
    }

    @Test
    fun rejectsAmbiguousPeaksAndOffsetsOutsideSearchWindow() {
        // Periodic cues every 10s produce tied peaks at 0ms, +10s, -10s
        val periodicExternal = listOf(10_000L, 20_000L, 30_000L, 40_000L, 50_000L, 60_000L, 70_000L)
        val periodicEmbedded = listOf(20_000L, 30_000L, 40_000L, 50_000L, 60_000L)
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(periodicEmbedded, periodicExternal))

        // Offset of +22s is supported inside the expanded ±30s auto-sync search window
        val external = listOf(10_000L, 25_000L, 42_000L, 60_000L, 85_000L)
        val shiftedWithin30s = external.map { it + 22_000L }
        val est22 = SubtitleAutoSyncEstimator.estimateOffsetMs(shiftedWithin30s, external)
        assertNotNull(est22)
        assertEquals(22_000L, est22!!.offsetMs)

        // Offset of +35s exceeds the ±30s auto-sync search window
        val shiftedBeyondWindow = external.map { it + 35_000L }
        assertNull(SubtitleAutoSyncEstimator.estimateOffsetMs(shiftedBeyondWindow, external))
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
        val external = listOf(10_000L, 22_000L, 38_000L, 55_000L, 70_000L, 88_000L, 105_000L)
        // 5 dialogue lines shifted by +1.5s with up to ±220ms translation timing jitter, plus 2 unrelated SDH cues
        val embeddedWithSdh = listOf(
            3_000L,
            11_700L, // +1700ms (+200 jitter)
            23_320L, // +1320ms (-180 jitter)
            29_400L, // SDH noise
            39_520L, // +1520ms (+20 jitter)
            56_650L, // +1650ms (+150 jitter)
            71_410L  // +1410ms (-90 jitter)
        )
        val est = SubtitleAutoSyncEstimator.estimateOffsetMs(embeddedWithSdh, external)
        assertNotNull(est)
        assertEquals(1_500L, est!!.offsetMs)
        assertEquals(5, est.matchedCount)
        assertEquals(7, est.totalSamples)

        // Heavy English SDH noise (3 unrelated cues) + 4 translated dialogue lines with ±380ms jitter
        val heavySdh = listOf(
            3_000L,
            11_850L, // +1850ms (+350 jitter)
            16_200L, // SDH noise
            23_150L, // +1150ms (-350 jitter)
            29_400L, // SDH noise
            39_600L, // +1600ms (+100 jitter)
            56_450L  // +1450ms (-50 jitter)
        )
        val heavyEst = SubtitleAutoSyncEstimator.estimateOffsetMs(heavySdh, external)
        assertNotNull(heavyEst)
        assertEquals(1_500L, heavyEst!!.offsetMs)
        assertEquals(4, heavyEst.matchedCount)
        assertEquals(7, heavyEst.totalSamples)
    }
}
