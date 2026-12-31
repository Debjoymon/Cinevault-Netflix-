package com.cinevault.tv.viewmodel

import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.network.HomeFeed
import kotlin.random.Random

/**
 * Curates varied, backdrop-verified, category-distinct Hero banner items across
 * Home, Shows, Movies, Anime, and Streaming Platform hubs.
 *
 * Guarantees:
 * - Personal user rows (Continue Watching, My List, Continue Browsing) never hijack the Hero.
 * - Home, Movies, Shows, and Anime never open on the exact same lead title when alternatives exist.
 * - Order is stable within an app session (preserving Back-from-Details focus and slide index)
 *   while refreshing naturally across launches, profile switches, and force refreshes.
 */
object HeroSelectionHelper {
    const val DEFAULT_MAX_HERO_ITEMS = 6
    private const val CURATED_POOL_LIMIT = 15
    private const val PLATFORM_ROW_LIMIT = 3
    private const val PLATFORM_ITEMS_PER_ROW = 8

    /**
     * Generated once per app process so Hero carousels stay rock-solid within a session
     * and rotate freshly on every new app launch.
     */
    val processSessionSeed: Long = System.currentTimeMillis() xor System.nanoTime()

    fun nextSeed(current: Long): Long {
        val mixed = (current + 0x9E3779B97F4A7C15UL.toLong()) * 0xBF58476D1CE4E5B9UL.toLong()
        val candidate = mixed xor (mixed ushr 31)
        return if (candidate == current) current xor 0x517CC1B727220A95L else candidate
    }

    fun itemKey(item: MediaItem): String = "${item.resolvedMediaType.rawValue}:${item.id}"

    fun selectHomeHeroItems(
        category: HomeCategory,
        feed: HomeFeed,
        dismissedKeys: Set<String> = emptySet(),
        excludeLeadKeys: Set<String> = emptySet(),
        sessionSeed: Long = processSessionSeed,
        maxItems: Int = DEFAULT_MAX_HERO_ITEMS
    ): List<MediaItem> {
        if (maxItems <= 0) return emptyList()

        val effectiveExcludes = if (excludeLeadKeys.isNotEmpty()) {
            excludeLeadKeys
        } else if (category == HomeCategory.MOVIES || category == HomeCategory.SHOWS) {
            selectFromCandidates(
                candidates = buildHomeCandidates(feed),
                dismissedKeys = dismissedKeys,
                deprioritizeKeys = emptySet(),
                seed = mixSeed(sessionSeed, HomeCategory.HOME.name),
                maxItems = maxItems
            ).take(2).mapTo(HashSet(2)) { itemKey(it) }
        } else {
            emptySet()
        }

        val candidates = when (category) {
            HomeCategory.HOME -> buildHomeCandidates(feed)
            HomeCategory.MOVIES -> buildMovieCandidates(feed)
            HomeCategory.SHOWS -> buildShowCandidates(feed)
            HomeCategory.ANIME -> buildAnimeCandidates(feed)
        }

        return selectFromCandidates(
            candidates = candidates,
            dismissedKeys = dismissedKeys,
            deprioritizeKeys = effectiveExcludes,
            seed = mixSeed(sessionSeed, category.name),
            maxItems = maxItems
        )
    }

    fun selectPlatformHeroItems(
        platformId: String,
        mediaType: String,
        rowItemGroups: List<List<MediaItem>>,
        sessionSeed: Long = processSessionSeed,
        maxItems: Int = DEFAULT_MAX_HERO_ITEMS
    ): List<MediaItem> {
        if (maxItems <= 0 || rowItemGroups.isEmpty()) return emptyList()
        val candidates = interleaveLists(
            lists = rowItemGroups.take(PLATFORM_ROW_LIMIT),
            perListLimit = PLATFORM_ITEMS_PER_ROW
        )
        return selectFromCandidates(
            candidates = candidates,
            dismissedKeys = emptySet(),
            deprioritizeKeys = emptySet(),
            seed = mixSeed(sessionSeed, "platform:$platformId:$mediaType"),
            maxItems = maxItems
        )
    }

    private fun buildHomeCandidates(feed: HomeFeed): List<MediaItem> =
        interleaveLists(
            lists = listOf(
                feed.trending.filter { it.resolvedMediaType != MediaType.PERSON },
                feed.nowPlaying.filter { it.resolvedMediaType == MediaType.MOVIE },
                feed.popularMovies.filter { it.resolvedMediaType == MediaType.MOVIE },
                feed.popularTV.filter { it.resolvedMediaType == MediaType.TV }
            ),
            perListLimit = 10
        )

    private fun buildMovieCandidates(feed: HomeFeed): List<MediaItem> =
        interleaveLists(
            lists = listOf(
                feed.nowPlaying.filter { it.resolvedMediaType == MediaType.MOVIE },
                feed.popularMovies.filter { it.resolvedMediaType == MediaType.MOVIE },
                feed.trending.filter { it.resolvedMediaType == MediaType.MOVIE },
                feed.topRated.filter { it.resolvedMediaType == MediaType.MOVIE }
            ),
            perListLimit = 10
        )

    private fun buildShowCandidates(feed: HomeFeed): List<MediaItem> =
        interleaveLists(
            lists = listOf(
                feed.trendingTV.filter { it.resolvedMediaType == MediaType.TV },
                feed.popularTV.filter { it.resolvedMediaType == MediaType.TV },
                feed.dramaTV.filter { it.resolvedMediaType == MediaType.TV },
                feed.sciFiTV.filter { it.resolvedMediaType == MediaType.TV },
                feed.trending.filter { it.resolvedMediaType == MediaType.TV }
            ),
            perListLimit = 10
        )

    private fun buildAnimeCandidates(feed: HomeFeed): List<MediaItem> =
        interleaveLists(
            lists = listOf(
                feed.animeTrendingTV.filter { it.resolvedMediaType != MediaType.PERSON },
                feed.animeActionTV.filter { it.resolvedMediaType != MediaType.PERSON },
                feed.animePopularMovies.filter { it.resolvedMediaType != MediaType.PERSON },
                feed.animeSciFiFantasyTV.filter { it.resolvedMediaType != MediaType.PERSON }
            ),
            perListLimit = 10
        )

    private fun selectFromCandidates(
        candidates: List<MediaItem>,
        dismissedKeys: Set<String>,
        deprioritizeKeys: Set<String>,
        seed: Long,
        maxItems: Int
    ): List<MediaItem> {
        if (candidates.isEmpty()) return emptyList()

        val seen = HashSet<String>(candidates.size)
        val withBackdrop = ArrayList<MediaItem>(CURATED_POOL_LIMIT)
        val posterFallback = ArrayList<MediaItem>(maxItems)

        for (item in candidates) {
            if (item.id <= 0 || item.resolvedMediaType == MediaType.PERSON) continue
            val key = itemKey(item)
            if (key in dismissedKeys || !seen.add(key)) continue
            when {
                !item.backdropPath.isNullOrBlank() -> {
                    if (withBackdrop.size < CURATED_POOL_LIMIT) {
                        withBackdrop.add(item)
                    }
                }
                !item.posterPath.isNullOrBlank() -> {
                    if (posterFallback.size < CURATED_POOL_LIMIT) {
                        posterFallback.add(item)
                    }
                }
            }
            if (withBackdrop.size >= CURATED_POOL_LIMIT) break
        }

        val pool = ArrayList<MediaItem>(CURATED_POOL_LIMIT)
        pool.addAll(withBackdrop)
        if (pool.size < maxItems) {
            for (fallback in posterFallback) {
                if (pool.size >= CURATED_POOL_LIMIT) break
                pool.add(fallback)
            }
        }
        if (pool.isEmpty()) return emptyList()

        val rng = Random(seed)
        val shuffled = pool.toMutableList()
        if (shuffled.size > 1) {
            for (i in shuffled.lastIndex downTo 1) {
                val j = rng.nextInt(i + 1)
                val tmp = shuffled[i]
                shuffled[i] = shuffled[j]
                shuffled[j] = tmp
            }
        }

        val ordered = if (deprioritizeKeys.isNotEmpty()) {
            val preferred = shuffled.filterNot { itemKey(it) in deprioritizeKeys }
            val deferred = shuffled.filter { itemKey(it) in deprioritizeKeys }
            preferred + deferred
        } else {
            shuffled
        }

        return ordered.take(maxItems)
    }

    private fun interleaveLists(
        lists: List<List<MediaItem>>,
        perListLimit: Int
    ): List<MediaItem> {
        val nonEmpty = lists.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return emptyList()
        val result = ArrayList<MediaItem>(nonEmpty.size * perListLimit)
        for (idx in 0 until perListLimit) {
            var addedAny = false
            for (list in nonEmpty) {
                if (idx < list.size) {
                    result.add(list[idx])
                    addedAny = true
                }
            }
            if (!addedAny) break
        }
        return result
    }

    private fun mixSeed(sessionSeed: Long, scope: String): Long {
        var h = sessionSeed xor 0x243F6A8885A308D3L
        for (ch in scope) {
            h = (h * 0x100000001B3L) xor ch.code.toLong()
        }
        h = h xor (h ushr 33)
        h *= 0xFF51AFD7ED558CCDUL.toLong()
        h = h xor (h ushr 33)
        return h
    }
}
