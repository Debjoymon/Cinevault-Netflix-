package com.cinevault.tv.player

import com.cinevault.tv.model.SubtitleTrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleDisplayHelperTest {

    @Test
    fun extractSubtitleFileName_prefersExplicitFileNameAndIgnoresBareLanguage() {
        val name = SubtitleDisplayHelper.extractSubtitleFileName(
            explicitCandidates = listOf("English", "OpenSubtitles v3", "Dune.Part.Two.2024.2160p.WEB-DL.srt"),
            url = "https://subs.example.com/download/991234",
            rawId = "991234",
            language = "eng",
            addonName = "OpenSubtitles v3"
        )
        assertEquals("Dune.Part.Two.2024.2160p.WEB-DL.srt", name)
    }

    @Test
    fun extractSubtitleFileName_extractsFromQueryParamOrUrlPath() {
        val fromQuery = SubtitleDisplayHelper.extractSubtitleFileName(
            explicitCandidates = emptyList(),
            url = "https://subs.example.com/get?id=55&filename=Oppenheimer.2023.1080p.BluRay.en.srt",
            rawId = "55",
            language = "en",
            addonName = "SubDL"
        )
        assertEquals("Oppenheimer.2023.1080p.BluRay.en.srt", fromQuery)

        val fromPath = SubtitleDisplayHelper.extractSubtitleFileName(
            explicitCandidates = emptyList(),
            url = "https://cdn.example.com/subtitles/Interstellar%202014%20IMAX.srt?token=abc",
            rawId = "123456",
            language = "eng",
            addonName = "OpenSubtitles"
        )
        assertEquals("Interstellar 2014 IMAX.srt", fromPath)
    }

    @Test
    fun extractSubtitleFileName_ignoresOpaqueNumericIdsAndGenericSlugs() {
        val opaque = SubtitleDisplayHelper.extractSubtitleFileName(
            explicitCandidates = listOf("download", "eng"),
            url = "https://subs.example.com/subtitles/19582314.srt",
            rawId = "19582314",
            language = "eng",
            addonName = "OpenSubtitles"
        )
        assertNull(opaque)
    }

    @Test
    fun buildExternalSubtitleDetail_placesFileNameAboveAddonMetadata() {
        val sub = SubtitleTrackItem(
            id = "os:1",
            language = "eng",
            url = "https://subs.example.com/19582314.srt",
            addonName = "OpenSubtitles v3",
            fileName = "The.Dark.Knight.2008.2160p.BluRay.srt",
            formatHint = "srt"
        )
        assertEquals(
            "The.Dark.Knight.2008.2160p.BluRay.srt\nPreferred · OpenSubtitles v3",
            SubtitleDisplayHelper.buildExternalSubtitleDetail(sub, isPreferred = true)
        )

        val noFileSub = SubtitleTrackItem(
            id = "os:2",
            language = "ben",
            url = "https://subs.example.com/19582314.srt",
            addonName = "OpenSubtitles v3",
            formatHint = "srt"
        )
        assertEquals(
            "OpenSubtitles v3 · SRT",
            SubtitleDisplayHelper.buildExternalSubtitleDetail(noFileSub, isPreferred = false)
        )
    }
}
