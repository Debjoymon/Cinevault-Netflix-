package com.cinevault.tv.ui.screens

import com.cinevault.tv.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoreLikeThisMetaTest {

    @Test
    fun computeMoreLikeThisMatchPercent_clampsAndHandlesMissingRating() {
        assertNull(computeMoreLikeThisMatchPercent(null))
        assertNull(computeMoreLikeThisMatchPercent(0.0))
        assertEquals(50, computeMoreLikeThisMatchPercent(3.2))
        assertEquals(84, computeMoreLikeThisMatchPercent(8.4))
        assertEquals(99, computeMoreLikeThisMatchPercent(10.0))
    }

    @Test
    fun buildMoreLikeThisMetaLine_formatsMatchYearAndRating() {
        val full = MediaItem(
            id = 1,
            title = "Arrival",
            releaseDate = "2016-11-11",
            voteAverage = 7.9,
            mediaType = "movie"
        )
        assertEquals(
            MoreLikeThisMetaLine(
                matchText = "79% Match",
                yearText = "2016",
                ratingText = "★ 7.9"
            ),
            buildMoreLikeThisMetaLine(full)
        )

        val unratedNoYear = MediaItem(
            id = 2,
            name = "Mystery Show",
            voteAverage = 0.0,
            mediaType = "tv"
        )
        assertEquals(
            MoreLikeThisMetaLine(
                matchText = null,
                yearText = null,
                ratingText = null
            ),
            buildMoreLikeThisMetaLine(unratedNoYear)
        )
    }
}
