package com.cinevault.tv.viewmodel

import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.network.HomeFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroSelectionHelperTest {

    private fun movie(id: Int, hasBackdrop: Boolean = true, hasPoster: Boolean = true): MediaItem =
        MediaItem(
            id = id,
            title = "Movie $id",
            mediaType = "movie",
            backdropPath = if (hasBackdrop) "/backdrop_m_$id.jpg" else null,
            posterPath = if (hasPoster) "/poster_m_$id.jpg" else null
        )

    private fun show(id: Int, hasBackdrop: Boolean = true, hasPoster: Boolean = true): MediaItem =
        MediaItem(
            id = id,
            name = "Show $id",
            mediaType = "tv",
            backdropPath = if (hasBackdrop) "/backdrop_tv_$id.jpg" else null,
            posterPath = if (hasPoster) "/poster_tv_$id.jpg" else null
        )

    private fun sampleFeed(): HomeFeed {
        val movies = (1..12).map { movie(it) }
        val shows = (101..112).map { show(it) }
        val animeShows = (201..210).map { show(it) }
        val animeMovies = (301..306).map { movie(it) }
        return HomeFeed(
            trending = listOf(
                movies[0], shows[0], movies[1], movies[2], shows[1],
                movies[3], shows[2], movies[4], shows[3], movies[5]
            ),
            popularMovies = movies,
            nowPlaying = movies.drop(2),
            topRated = movies.reversed(),
            popularTV = shows,
            trendingTV = shows,
            dramaTV = shows.drop(2),
            sciFiTV = shows.reversed(),
            animeTrendingTV = animeShows,
            animeActionTV = animeShows.drop(3),
            animePopularMovies = animeMovies,
            animeSciFiFantasyTV = animeShows.reversed()
        )
    }

    @Test
    fun selectHomeHeroItems_keepsCategoriesDistinctAndTypeSafe() {
        val feed = sampleFeed()
        val seed = 42_000L

        val homeHero = HeroSelectionHelper.selectHomeHeroItems(HomeCategory.HOME, feed, sessionSeed = seed)
        val moviesHero = HeroSelectionHelper.selectHomeHeroItems(HomeCategory.MOVIES, feed, sessionSeed = seed)
        val showsHero = HeroSelectionHelper.selectHomeHeroItems(HomeCategory.SHOWS, feed, sessionSeed = seed)
        val animeHero = HeroSelectionHelper.selectHomeHeroItems(HomeCategory.ANIME, feed, sessionSeed = seed)

        assertEquals(HeroSelectionHelper.DEFAULT_MAX_HERO_ITEMS, homeHero.size)
        assertEquals(HeroSelectionHelper.DEFAULT_MAX_HERO_ITEMS, moviesHero.size)
        assertEquals(HeroSelectionHelper.DEFAULT_MAX_HERO_ITEMS, showsHero.size)
        assertEquals(HeroSelectionHelper.DEFAULT_MAX_HERO_ITEMS, animeHero.size)

        assertTrue(moviesHero.all { it.resolvedMediaType == MediaType.MOVIE })
        assertTrue(showsHero.all { it.resolvedMediaType == MediaType.TV })

        val homeLead = HeroSelectionHelper.itemKey(homeHero.first())
        assertNotEquals(
            "Movies Hero must not open on the exact same lead as Home Hero",
            homeLead,
            HeroSelectionHelper.itemKey(moviesHero.first())
        )
        assertNotEquals(
            "Shows Hero must not open on the exact same lead as Home Hero",
            homeLead,
            HeroSelectionHelper.itemKey(showsHero.first())
        )
        assertNotEquals(
            "Anime Hero must not match Home Hero",
            homeLead,
            HeroSelectionHelper.itemKey(animeHero.first())
        )
    }

    @Test
    fun selectHomeHeroItems_isStableWithinSessionAndVariesAcrossSessions() {
        val feed = sampleFeed()
        val first = HeroSelectionHelper.selectHomeHeroItems(HomeCategory.HOME, feed, sessionSeed = 1001L)
        val repeated = HeroSelectionHelper.selectHomeHeroItems(HomeCategory.HOME, feed, sessionSeed = 1001L)
        assertEquals(first.map(HeroSelectionHelper::itemKey), repeated.map(HeroSelectionHelper::itemKey))

        val leadsAcrossSessions = (1..12).map { idx ->
            val seed = HeroSelectionHelper.nextSeed(1001L + idx * 97L)
            HeroSelectionHelper.selectHomeHeroItems(HomeCategory.HOME, feed, sessionSeed = seed)
                .first()
                .let(HeroSelectionHelper::itemKey)
        }.toSet()
        assertTrue("Expected varied hero leads across sessions, got $leadsAcrossSessions", leadsAcrossSessions.size >= 3)
    }

    @Test
    fun selectHomeHeroItems_excludesDismissedAndPrefersBackdrops() {
        val posterOnly = movie(999, hasBackdrop = false, hasPoster = true)
        val withBackdrops = (1..8).map { movie(it, hasBackdrop = true) }
        val feed = HomeFeed(
            trending = listOf(posterOnly) + withBackdrops,
            popularMovies = withBackdrops
        )
        val dismissed = setOf("movie:1", "movie:2")
        val selected = HeroSelectionHelper.selectHomeHeroItems(
            category = HomeCategory.MOVIES,
            feed = feed,
            dismissedKeys = dismissed,
            sessionSeed = 777L
        )

        assertEquals(6, selected.size)
        assertTrue(selected.none { HeroSelectionHelper.itemKey(it) in dismissed })
        assertTrue(selected.all { !it.backdropPath.isNullOrBlank() })
    }

    @Test
    fun selectPlatformHeroItems_variesAcrossPlatformsAndIgnoresDeepPagination() {
        val row1 = (1..10).map { movie(it) }
        val row2 = (11..20).map { show(it) }
        val row3 = (21..30).map { movie(it) }

        val netflix = HeroSelectionHelper.selectPlatformHeroItems(
            platformId = "netflix",
            mediaType = "all",
            rowItemGroups = listOf(row1, row2, row3),
            sessionSeed = 5555L
        )
        val prime = HeroSelectionHelper.selectPlatformHeroItems(
            platformId = "prime_video",
            mediaType = "all",
            rowItemGroups = listOf(row1, row2, row3),
            sessionSeed = 5555L
        )
        val netflixAfterPagination = HeroSelectionHelper.selectPlatformHeroItems(
            platformId = "netflix",
            mediaType = "all",
            rowItemGroups = listOf(row1 + movie(901), row2 + show(902), row3 + movie(903)),
            sessionSeed = 5555L
        )

        assertEquals(6, netflix.size)
        assertEquals(6, prime.size)
        assertEquals(
            "Appending paginated items past index 8 must not mutate platform hero order",
            netflix.map(HeroSelectionHelper::itemKey),
            netflixAfterPagination.map(HeroSelectionHelper::itemKey)
        )
        assertNotEquals(
            "Different platforms should not share identical hero order",
            netflix.map(HeroSelectionHelper::itemKey),
            prime.map(HeroSelectionHelper::itemKey)
        )
    }
}
