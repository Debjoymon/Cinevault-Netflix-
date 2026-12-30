package com.cinevault.tv.network

import com.cinevault.tv.model.InstalledAddon
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.StremioManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImdbIdFallbackHelperTest {

    @Test
    fun normalizeImdbId_acceptsValidAndRejectsInvalid() {
        assertEquals("tt0133093", ImdbIdFallbackHelper.normalizeImdbId("  TT0133093 "))
        assertEquals("tt12345678", ImdbIdFallbackHelper.normalizeImdbId("tt12345678"))
        assertNull(ImdbIdFallbackHelper.normalizeImdbId(null))
        assertNull(ImdbIdFallbackHelper.normalizeImdbId(""))
        assertNull(ImdbIdFallbackHelper.normalizeImdbId("tt123"))
        assertNull(ImdbIdFallbackHelper.normalizeImdbId("nm0000206"))
    }

    @Test
    fun extractWikidataImdbId_parsesP345Claim() {
        val json = """
            {
              "claims": {
                "P345": [
                  {
                    "mainsnak": {
                      "datavalue": { "value": "tt0944947", "type": "string" }
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        assertEquals("tt0944947", ImdbIdFallbackHelper.extractWikidataImdbId(json))
        assertNull(ImdbIdFallbackHelper.extractWikidataImdbId("{\"claims\":{}}"))
    }

    @Test
    fun matchImdbSuggestionJson_disambiguatesTypeYearAndLeadingThe() {
        val json = """
            {
              "d": [
                { "id": "tt1111111", "l": "The Matrix", "qid": "movie", "q": "feature", "y": 1999 },
                { "id": "tt2222222", "l": "Matrix", "qid": "tvSeries", "q": "TV series", "y": 1999 },
                { "id": "tt3333333", "l": "Matrix", "qid": "movie", "q": "feature", "y": 2022 },
                { "id": "tt4444444", "l": "Dune: Part Two", "qid": "movie", "q": "feature", "y": 2024 }
              ]
            }
        """.trimIndent()

        // Leading "The" and punctuation normalization + movie vs TV disambiguation
        assertEquals(
            "tt1111111",
            ImdbIdFallbackHelper.matchImdbSuggestionJson(json, "Matrix", "1999", MediaType.MOVIE)
        )
        assertEquals(
            "tt2222222",
            ImdbIdFallbackHelper.matchImdbSuggestionJson(json, "Matrix", "1999", MediaType.TV)
        )

        // ±1 year tolerance accepted
        assertEquals(
            "tt4444444",
            ImdbIdFallbackHelper.matchImdbSuggestionJson(json, "Dune Part Two", "2023", MediaType.MOVIE)
        )

        // Wrong-year remake rejected (2015 vs 1999/2022)
        assertNull(
            ImdbIdFallbackHelper.matchImdbSuggestionJson(json, "Matrix", "2015", MediaType.MOVIE)
        )

        // Diacritic folding for accented international titles
        val accentedJson = """
            {
              "d": [
                { "id": "tt0211915", "l": "Amélie", "qid": "movie", "q": "feature", "y": 2001 },
                { "id": "tt2788316", "l": "Shōgun", "qid": "tvSeries", "q": "TV series", "y": 2024 }
              ]
            }
        """.trimIndent()
        assertEquals(
            "tt0211915",
            ImdbIdFallbackHelper.matchImdbSuggestionJson(accentedJson, "Amelie", "2001", MediaType.MOVIE)
        )
        assertEquals(
            "tt2788316",
            ImdbIdFallbackHelper.matchImdbSuggestionJson(accentedJson, "Shogun", "2024", MediaType.TV)
        )
    }

    @Test
    fun supportsIdPrefix_andTmdbFallback() {
        val imdbOnlyAddon = InstalledAddon(
            installKey = "a1",
            manifestUrl = "https://example.com/a1/manifest.json",
            baseUrl = "https://example.com/a1",
            enabled = true,
            manifest = StremioManifest(
                id = "a1",
                name = "IMDb Only",
                resources = listOf("stream"),
                idPrefixes = listOf("tt")
            )
        )
        val tmdbAddon = InstalledAddon(
            installKey = "a2",
            manifestUrl = "https://example.com/a2/manifest.json",
            baseUrl = "https://example.com/a2",
            enabled = true,
            manifest = StremioManifest(
                id = "a2",
                name = "TMDB Streams",
                resources = listOf("stream"),
                idPrefixes = listOf("tmdb:")
            )
        )
        val prefixlessAddon = InstalledAddon(
            installKey = "a3",
            manifestUrl = "https://example.com/a3/manifest.json",
            baseUrl = "https://example.com/a3",
            enabled = true,
            manifest = StremioManifest(
                id = "a3",
                name = "Generic",
                resources = listOf("stream"),
                idPrefixes = null
            )
        )

        assertTrue(imdbOnlyAddon.supportsIdPrefix("tt0133093"))
        assertFalse(imdbOnlyAddon.supportsIdPrefix("tmdb:603"))
        assertTrue(tmdbAddon.supportsIdPrefix("tmdb:603"))
        assertTrue(prefixlessAddon.supportsIdPrefix("tmdb:603"))

        assertNull(ImdbIdFallbackHelper.resolveFallbackTmdbContentId(603, listOf(imdbOnlyAddon)))
        assertEquals("tmdb:603", ImdbIdFallbackHelper.resolveFallbackTmdbContentId(603, listOf(imdbOnlyAddon, tmdbAddon)))
        assertEquals("tmdb:603", ImdbIdFallbackHelper.resolveFallbackTmdbContentId(603, listOf(prefixlessAddon)))
    }
}
