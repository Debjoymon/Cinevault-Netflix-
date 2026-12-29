package com.cinevault.tv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseTopicsTest {

    @Test
    fun catalog_hasUniqueIdsAndAllEightRequestedGroups() {
        val headings = BROWSE_TOPIC_CATALOG.map { it.heading }
        assertEquals(
            listOf(
                "Places & Life",
                "Mystery",
                "Crime",
                "Horror",
                "Adventure",
                "Sci-Fi",
                "Emotional",
                "Inspiring"
            ),
            headings
        )
        val ids = ALL_BROWSE_TOPICS.map { it.id }
        assertEquals("Topic IDs must be unique", ids.size, ids.toSet().size)
        assertTrue(ALL_BROWSE_TOPICS.all { it.keywordGroups.isNotEmpty() && it.keywordGroups.all { g -> g.isNotEmpty() } })
        assertEquals("Small Town Serial Killer", findBrowseTopicById("small_town_serial_killer")?.label)
        assertNull(findBrowseTopicById("does_not_exist"))
    }

    @Test
    fun selectVerifiedKeywordId_prefersExactSingularAndStopWordMatches() {
        val candidates = listOf(
            10 to "small town life",
            20 to "small town",
            30 to "dinosaurs",
            40 to "based on true story"
        )
        assertEquals(20, selectVerifiedKeywordId("small town", candidates))
        assertEquals(30, selectVerifiedKeywordId("dinosaur", candidates))
        assertEquals(40, selectVerifiedKeywordId("based on a true story", candidates))
        assertNull(selectVerifiedKeywordId("haunted house", candidates))
    }

    @Test
    fun buildTmdbKeywordsParam_handlesOrAndFallbackAndMiss() {
        val map = mapOf(
            "heist" to 101,
            "robbery" to 102,
            "small town" to 201,
            "serial killer" to 202,
            "island" to 301,
            "stranded" to 302
        )
        assertEquals("101|102", buildTmdbKeywordsParam(listOf(listOf("heist", "robbery", "caper")), map))
        assertEquals("201,202", buildTmdbKeywordsParam(listOf(listOf("small town"), listOf("serial killer")), map))
        assertEquals("301,302", buildTmdbKeywordsParam(listOf(listOf("island"), listOf("survival", "stranded")), map))
        assertNull(buildTmdbKeywordsParam(listOf(listOf("small town"), listOf("unknown_term")), map))
        assertNull(buildTmdbKeywordsParam(listOf(listOf("unknown_term")), map))
    }

    @Test
    fun mergeDiscoverGenres_prefersUserSelectionAndFallsBackToTopic() {
        assertEquals("28", mergeDiscoverGenres("28", "53"))
        assertEquals("53", mergeDiscoverGenres(null, "53"))
        assertEquals("53", mergeDiscoverGenres("  ", "53"))
        assertNull(mergeDiscoverGenres(null, null))
    }

    @Test
    fun filterEligibleTopicGroups_hidesTopicsUnderTenUnlessSelected() {
        val t1 = BrowseTopicDefinition("t1", "T1", listOf(listOf("t1")))
        val t2 = BrowseTopicDefinition("t2", "T2", listOf(listOf("t2")))
        val t3 = BrowseTopicDefinition("t3", "T3", listOf(listOf("t3")))
        val groups = listOf(
            BrowseTopicGroup("g1", "Group 1", listOf(t1, t2)),
            BrowseTopicGroup("g2", "Group 2", listOf(t3))
        )
        val resolved = mapOf(
            "t1" to ResolvedBrowseTopic("t1", "1", totalCount = 15, isEligible = true),
            "t2" to ResolvedBrowseTopic("t2", "2", totalCount = 4, isEligible = false),
            "t3" to ResolvedBrowseTopic("t3", "3", totalCount = 0, isEligible = false)
        )
        val filtered = filterEligibleTopicGroups(groups, resolved, selectedTopicId = null)
        assertEquals(1, filtered.size)
        assertEquals(listOf("t1"), filtered[0].topics.map { it.id })

        val withSelected = filterEligibleTopicGroups(groups, resolved, selectedTopicId = "t2")
        assertEquals(listOf("t1", "t2"), withSelected[0].topics.map { it.id })
    }
}
