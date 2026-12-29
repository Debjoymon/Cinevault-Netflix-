package com.cinevault.tv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLanguageHelperTest {

    @Test
    fun normalizeCode_handlesInvalidAliasesRegionsAndSuffixes() {
        assertNull(SubtitleLanguageHelper.normalizeCode(null))
        assertNull(SubtitleLanguageHelper.normalizeCode(""))
        assertNull(SubtitleLanguageHelper.normalizeCode("   "))
        assertNull(SubtitleLanguageHelper.normalizeCode("und"))
        assertNull(SubtitleLanguageHelper.normalizeCode("sub"))
        assertNull(SubtitleLanguageHelper.normalizeCode("off"))

        assertEquals("bn", SubtitleLanguageHelper.normalizeCode("ben"))
        assertEquals("bn", SubtitleLanguageHelper.normalizeCode("Bangla"))
        assertEquals("pt", SubtitleLanguageHelper.normalizeCode("pt-BR"))
        assertEquals("en", SubtitleLanguageHelper.normalizeCode("en (SDH)"))
        assertEquals("fr", SubtitleLanguageHelper.normalizeCode("fre[forced]"))
        assertEquals("ja", SubtitleLanguageHelper.normalizeCode("ja_JP"))
        assertEquals("es", SubtitleLanguageHelper.normalizeCode("latino/neutral"))
    }

    @Test
    fun optionFor_resolvesKnownAndRejectsUnknown() {
        assertEquals("en", SubtitleLanguageHelper.optionFor("eng")?.code)
        assertEquals("bn", SubtitleLanguageHelper.optionFor("bengali")?.code)
        assertNull(SubtitleLanguageHelper.optionFor("und"))
        assertNotNull(SubtitleLanguageHelper.optionFor("pt-BR"))
    }

    @Test
    fun displayName_formatsUnknownBrazilianPortugueseAndAliases() {
        assertEquals("Unknown", SubtitleLanguageHelper.displayName(null))
        assertEquals("Unknown", SubtitleLanguageHelper.displayName("   "))
        assertEquals("Portuguese (Brazil)", SubtitleLanguageHelper.displayName("pob"))
        assertEquals("Portuguese (Brazil)", SubtitleLanguageHelper.displayName("pb"))
        assertEquals("Portuguese (Brazil)", SubtitleLanguageHelper.displayName("pt-BR"))
        assertEquals("Bengali", SubtitleLanguageHelper.displayName("ben"))
        assertEquals("English", SubtitleLanguageHelper.displayName("en-US"))
    }

    @Test
    fun expandCodesForMedia3_deduplicatesAndSkipsInvalidCodes() {
        val expanded = SubtitleLanguageHelper.expandCodesForMedia3(
            listOf("bn", "ben", "und", "", "en")
        ).toList()
        assertTrue(expanded.contains("bn"))
        assertTrue(expanded.contains("ben"))
        assertTrue(expanded.contains("en"))
        assertTrue(expanded.contains("eng"))
        assertEquals(expanded.size, expanded.toSet().size)
        assertFalse(expanded.contains("und"))
    }

    @Test
    fun preferredRankAndMatchesPreferred_followPreferenceOrder() {
        val prefs = listOf("bn", "en")
        assertEquals(0, SubtitleLanguageHelper.preferredRank("hi", emptyList()))
        assertTrue(SubtitleLanguageHelper.matchesPreferred("hi", emptyList()))

        assertEquals(0, SubtitleLanguageHelper.preferredRank("Bangla", prefs))
        assertEquals(1, SubtitleLanguageHelper.preferredRank("eng-US", prefs))
        assertEquals(1, SubtitleLanguageHelper.preferredRank("eng (SDH)", prefs))
        assertEquals(2, SubtitleLanguageHelper.preferredRank("fr", prefs))

        assertTrue(SubtitleLanguageHelper.matchesPreferred("ben", prefs))
        assertTrue(SubtitleLanguageHelper.matchesPreferred("English", prefs))
        assertFalse(SubtitleLanguageHelper.matchesPreferred("de", prefs))
    }

    @Test
    fun subtitlePreferenceEnums_mapLegacyAndFallbackValues() {
        assertEquals(LibassRenderMode.OVERLAY, LibassRenderMode.fromPref(null))
        assertEquals(LibassRenderMode.OVERLAY, LibassRenderMode.fromPref("overlay_gl"))
        assertEquals(LibassRenderMode.OVERLAY, LibassRenderMode.fromPref("overlay_canvas"))
        assertEquals(LibassRenderMode.EFFECTS_OPEN_GL, LibassRenderMode.fromPref("effects_gl"))
        assertEquals(LibassRenderMode.EFFECTS_CANVAS, LibassRenderMode.fromPref("effects_canvas"))
        assertEquals(LibassRenderMode.CUES, LibassRenderMode.fromPref("cues"))

        assertEquals(SubtitleEdgeStyle.DROP_SHADOW, SubtitleEdgeStyle.fromPref("shadow"))
        assertEquals(SubtitleEdgeStyle.OUTLINE, SubtitleEdgeStyle.fromPref("unknown"))

        assertEquals(SubtitleFontOption.MONOSPACE, SubtitleFontOption.fromPref("mono"))
        assertEquals(SubtitleFontOption.SANS_SERIF, SubtitleFontOption.fromPref("unknown"))
    }
}
