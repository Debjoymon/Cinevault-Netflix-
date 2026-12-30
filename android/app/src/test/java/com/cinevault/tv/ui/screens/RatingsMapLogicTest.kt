package com.cinevault.tv.ui.screens

import com.cinevault.tv.model.EpisodeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RatingsMapLogicTest {

    private fun ep(season: Int, episode: Int, rating: Double?): EpisodeItem = EpisodeItem(
        id = season * 100 + episode,
        episodeNumber = episode,
        seasonNumber = season,
        name = "Episode $episode",
        voteAverage = rating
    )

    @Test
    fun classifiesAllRatingTiersCorrectly() {
        assertEquals(EpisodeRatingTier.AWESOME, classifyEpisodeRating(9.5))
        assertEquals(EpisodeRatingTier.AWESOME, classifyEpisodeRating(9.0))
        assertEquals(EpisodeRatingTier.GREAT, classifyEpisodeRating(8.4))
        assertEquals(EpisodeRatingTier.GOOD, classifyEpisodeRating(7.2))
        assertEquals(EpisodeRatingTier.REGULAR, classifyEpisodeRating(6.0))
        assertEquals(EpisodeRatingTier.BAD, classifyEpisodeRating(5.4))
        assertEquals(EpisodeRatingTier.UNRATED, classifyEpisodeRating(0.0))
        assertEquals(EpisodeRatingTier.UNRATED, classifyEpisodeRating(null))
        assertEquals(EpisodeRatingTier.UNRATED, classifyEpisodeRating(Double.NaN))
    }

    @Test
    fun computesSeasonAverageIgnoringUnratedEpisodes() {
        val avg = computeSeasonAverage(listOf(ep(1, 1, 8.0), ep(1, 2, 9.0), ep(1, 3, 0.0), ep(1, 4, null)))
        assertNotNull(avg)
        assertEquals(8.5, avg!!, 0.0001)
        assertNull(computeSeasonAverage(listOf(ep(1, 1, null), ep(1, 2, 0.0))))
    }

    @Test
    fun computesOverallStatsPeakAndLowestEpisodes() {
        val seasons = mapOf(
            1 to listOf(ep(1, 1, 8.2), ep(1, 2, 7.6)),
            2 to listOf(ep(2, 1, 9.8), ep(2, 2, null))
        )
        val stats = computeRatingsMapStats(seasons)
        assertEquals(3, stats.ratedEpisodeCount)
        assertEquals(4, stats.totalEpisodeCount)
        assertEquals((8.2 + 7.6 + 9.8) / 3.0, stats.overallAverage!!, 0.0001)
        assertEquals(2, stats.highestEpisode?.seasonNumber)
        assertEquals(1, stats.highestEpisode?.episodeNumber)
        assertEquals(1, stats.lowestEpisode?.seasonNumber)
        assertEquals(2, stats.lowestEpisode?.episodeNumber)
    }

    @Test
    fun formatsEpisodeRatingsCleanly() {
        assertEquals("9.4", formatEpisodeRating(9.44))
        assertEquals("—", formatEpisodeRating(null))
        assertEquals("—", formatEpisodeRating(0.0))
    }
}
