package com.cinevault.tv.ui.components

import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PlaybackProgressItem
import org.junit.Assert.assertEquals
import org.junit.Test

class PosterQuickMenuHelperTest {

    @Test
    fun formatQuickMenuMetaLine_formatsMovieAndSeriesWithOptionalFields() {
        val movie = MediaItem(
            id = 1,
            title = "Inception",
            releaseDate = "2010-07-16",
            voteAverage = 8.4,
            mediaType = "movie"
        )
        assertEquals("MOVIE  •  2010  •  ★ 8.4", formatQuickMenuMetaLine(movie))

        val tvNoRating = MediaItem(
            id = 2,
            name = "Dark",
            firstAirDate = "2017-12-01",
            voteAverage = 0.0,
            mediaType = "tv"
        )
        assertEquals("SERIES  •  2017", formatQuickMenuMetaLine(tvNoRating))

        val bareMovie = MediaItem(
            id = 3,
            title = "Untitled",
            mediaType = "movie"
        )
        assertEquals("MOVIE", formatQuickMenuMetaLine(bareMovie))
    }

    @Test
    fun formatQuickMenuPlaySubtitle_handlesFreshAndResumeStates() {
        val movie = MediaItem(id = 1, title = "Dune", mediaType = "movie")
        val series = MediaItem(id = 2, name = "Severance", mediaType = "tv")

        assertEquals("Play Movie", formatQuickMenuPlaySubtitle(movie, null))
        assertEquals("Play S1 E1", formatQuickMenuPlaySubtitle(series, null))

        val movieProgress = PlaybackProgressItem(
            tmdbId = 1,
            mediaType = "movie",
            title = "Dune",
            year = "2021",
            streamURLString = "https://example.com/dune.mkv",
            streamTitle = "4K",
            positionSeconds = 600.0,
            durationSeconds = 2040.0
        )
        assertEquals("Continue 24m left", formatQuickMenuPlaySubtitle(movie, movieProgress))

        val tvProgress = PlaybackProgressItem(
            tmdbId = 2,
            mediaType = "tv",
            title = "Severance",
            year = "2022",
            season = 2,
            episode = 3,
            streamURLString = "https://example.com/sev.mkv",
            streamTitle = "1080p",
            positionSeconds = 300.0,
            durationSeconds = 3000.0
        )
        assertEquals("Continue S2 E3 · 45m left", formatQuickMenuPlaySubtitle(series, tvProgress))
    }
}
