package com.cinevault.tv.player

import com.cinevault.tv.model.ParsedStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceFilterEngineTest {

    private fun makeStream(
        id: String = "s1",
        addonName: String = "Torrentio",
        title: String = "Movie 2024 1080p",
        subtitle: String = "",
        url: String? = "https://cdn.example.com/movie.mkv",
        resolution: String? = null,
        codec: String? = null,
        videoFormatTags: List<String> = emptyList(),
        audioTags: List<String> = emptyList(),
        sizeLabel: String? = null,
        sizeBytes: Long = 0L
    ): ParsedStream = ParsedStream(
        id = id,
        addonName = addonName,
        title = title,
        subtitle = subtitle,
        url = url,
        externalUrl = null,
        infoHash = null,
        fileIdx = null,
        resolution = resolution,
        codec = codec,
        videoFormatTags = videoFormatTags,
        audioTags = audioTags,
        sizeLabel = sizeLabel,
        sizeBytes = sizeBytes,
        isHLS = false,
        isTorrent = false,
        incompatibilityReason = null
    )

    @Test
    fun excludeTagFromPrefKey_handlesCaseWhitespaceAndUnknown() {
        assertEquals(SourceExcludeTag.DV, SourceExcludeTag.fromPrefKey("dv"))
        assertEquals(SourceExcludeTag.HDR10_PLUS, SourceExcludeTag.fromPrefKey("  HDR10PLUS "))
        assertEquals(SourceExcludeTag.RES_4K, SourceExcludeTag.fromPrefKey("4K"))
        assertEquals(SourceExcludeTag.HEVC, SourceExcludeTag.fromPrefKey("hevc"))
        assertNull(SourceExcludeTag.fromPrefKey("unknown_tag"))
    }

    @Test
    fun sortPriorityFromPref_fallsBackToBiggestSize() {
        assertEquals(SourceSortPriority.BIGGEST_SIZE, SourceSortPriority.fromPref("biggest_size"))
        assertEquals(SourceSortPriority.HIGHEST_QUALITY, SourceSortPriority.fromPref("highest_quality"))
        assertEquals(SourceSortPriority.SMALLEST_SIZE, SourceSortPriority.fromPref("smallest_size"))
        assertEquals(SourceSortPriority.BIGGEST_SIZE, SourceSortPriority.fromPref(null))
        assertEquals(SourceSortPriority.BIGGEST_SIZE, SourceSortPriority.fromPref("invalid"))
    }

    @Test
    fun parseSizeString_supportsBinaryDecimalCommaAndInvalidInputs() {
        assertEquals(1_099_511_627_776L, SourceFilterEngine.parseSizeString("1 TiB"))
        assertEquals(2_000_000_000_000L, SourceFilterEngine.parseSizeString("2 TB"))
        assertEquals((1.5 * 1_073_741_824.0).toLong(), SourceFilterEngine.parseSizeString("1.5 GiB"))
        assertEquals(2_500_000_000L, SourceFilterEngine.parseSizeString("Size: 2,5 GB"))
        assertEquals(700L * 1_048_576L, SourceFilterEngine.parseSizeString("700 MiB"))
        assertEquals(500_000_000L, SourceFilterEngine.parseSizeString("500 MB"))
        assertEquals(10_240L, SourceFilterEngine.parseSizeString("10 KiB"))
        assertEquals(10_000L, SourceFilterEngine.parseSizeString("10 KB"))
        assertEquals(0L, SourceFilterEngine.parseSizeString("0 GB"))
        assertEquals(0L, SourceFilterEngine.parseSizeString("no size here"))
    }

    @Test
    fun parseSizeBytes_followsPriorityOrder() {
        val withExplicitBytes = makeStream(sizeBytes = 42_000L, sizeLabel = "10 GB", title = "20 GB")
        assertEquals(42_000L, SourceFilterEngine.parseSizeBytes(withExplicitBytes))

        val withLabel = makeStream(sizeBytes = 0L, sizeLabel = "4 GB", title = "20 GB")
        assertEquals(4_000_000_000L, SourceFilterEngine.parseSizeBytes(withLabel))

        val withMetaFallback = makeStream(sizeBytes = 0L, sizeLabel = null, title = "Remux 12.5 GB")
        assertEquals(12_500_000_000L, SourceFilterEngine.parseSizeBytes(withMetaFallback))
    }

    @Test
    fun resolutionRank_ordersDescendingQuality() {
        assertEquals(0, SourceFilterEngine.resolutionRank(makeStream(resolution = "4K")))
        assertEquals(1, SourceFilterEngine.resolutionRank(makeStream(resolution = "1080p")))
        assertEquals(2, SourceFilterEngine.resolutionRank(makeStream(resolution = "720p")))
        assertEquals(3, SourceFilterEngine.resolutionRank(makeStream(resolution = "480p")))
        assertEquals(4, SourceFilterEngine.resolutionRank(makeStream(resolution = null)))
    }

    @Test
    fun extractVideoFormatTags_detectsDvAndHighestHdrTierWithoutFalsePositives() {
        assertEquals(listOf("DV", "HDR10+"), SourceFilterEngine.extractVideoFormatTags("movie.2160p.dolby vision.hdr10+"))
        assertEquals(listOf("DV", "HDR10"), SourceFilterEngine.extractVideoFormatTags("movie dovi hdr10 remux"))
        assertEquals(listOf("HDR"), SourceFilterEngine.extractVideoFormatTags("movie 2160p hlg"))
        assertEquals(listOf("HDR"), SourceFilterEngine.extractVideoFormatTags("movie hdr"))
        assertEquals(emptyList<String>(), SourceFilterEngine.extractVideoFormatTags("movie adventure dvdrip x264"))
    }

    @Test
    fun extractAudioLanguages_combinesTagsRegexFlagsAndIndianGuard() {
        val stream = makeStream(
            title = "Movie 🇬🇧 🇯🇵",
            subtitle = "🇮🇳 Multi",
            audioTags = listOf("English"),
            url = "https://cdn.example.com/Movie.Tamil.2024.mkv"
        )
        val langs = SourceFilterEngine.extractAudioLanguages(stream)
        assertTrue(langs.contains("English"))
        assertTrue(langs.contains("Japanese"))
        assertTrue(langs.contains("Multi"))
        assertTrue(langs.contains("Tamil"))
        assertFalse("🇮🇳 should not imply Hindi when Tamil is present", langs.contains("Hindi"))

        val hindiFlagStream = makeStream(title = "Bollywood 🇮🇳 1080p")
        assertTrue(SourceFilterEngine.extractAudioLanguages(hindiFlagStream).contains("Hindi"))
    }

    @Test
    fun matchesTag_respectsHdrHierarchyResolutionsCodecsRemuxAndCam() {
        val hdr10Plus = makeStream(title = "Film", videoFormatTags = listOf("HDR10+"))
        assertTrue(SourceFilterEngine.matchesTag(hdr10Plus, SourceExcludeTag.HDR10_PLUS))
        assertTrue(SourceFilterEngine.matchesTag(hdr10Plus, SourceExcludeTag.HDR10))
        assertTrue(SourceFilterEngine.matchesTag(hdr10Plus, SourceExcludeTag.HDR))
        assertFalse(SourceFilterEngine.matchesTag(hdr10Plus, SourceExcludeTag.DV))

        val remuxAv1 = makeStream(title = "Film.2160p.BDREMUX.AV1", codec = "AV1", resolution = "4K")
        assertTrue(SourceFilterEngine.matchesTag(remuxAv1, SourceExcludeTag.RES_4K))
        assertTrue(SourceFilterEngine.matchesTag(remuxAv1, SourceExcludeTag.AV1))
        assertTrue(SourceFilterEngine.matchesTag(remuxAv1, SourceExcludeTag.REMUX))
        assertFalse(SourceFilterEngine.matchesTag(remuxAv1, SourceExcludeTag.HEVC))

        val cam = makeStream(title = "Film 2026 HDCAM x265")
        assertTrue(SourceFilterEngine.matchesTag(cam, SourceExcludeTag.CAM))
        assertTrue(SourceFilterEngine.matchesTag(cam, SourceExcludeTag.HEVC))
    }

    @Test
    fun extractSourceName_trimsAndDefaultsToUnknown() {
        assertEquals("Comet", SourceFilterEngine.extractSourceName(makeStream(addonName = "  Comet  ")))
        assertEquals("Unknown", SourceFilterEngine.extractSourceName(makeStream(addonName = "   ")))
    }

    @Test
    fun filterAndSort_handlesEmptyInputAndExclusions() {
        val empty = SourceFilterEngine.filterAndSort(emptyList(), SourceFilterConfig())
        assertEquals(emptyList<ParsedStream>(), empty.matched)
        assertEquals(0, empty.excludedCount)

        val streams = listOf(
            makeStream(id = "keep", addonName = "Torrentio", title = "Movie 1080p", resolution = "1080p", sizeBytes = 5_000L),
            makeStream(id = "drop_src", addonName = "MediaFusion", title = "Movie 4K", resolution = "4K", sizeBytes = 9_000L),
            makeStream(id = "drop_tag", addonName = "Comet", title = "Movie DV 4K", resolution = "4K", videoFormatTags = listOf("DV"), sizeBytes = 8_000L)
        )
        val result = SourceFilterEngine.filterAndSort(
            streams,
            SourceFilterConfig(
                excludedTags = setOf(SourceExcludeTag.DV),
                excludedSources = setOf("mediafusion")
            )
        )
        assertEquals(listOf("keep"), result.matched.map { it.id })
        assertEquals(2, result.excludedCount)
    }

    @Test
    fun filterAndSort_ordersByBiggestSizeHighestQualityAndSmallestSize() {
        val small1080 = makeStream(id = "s_1080", resolution = "1080p", sizeBytes = 2_000L)
        val big1080 = makeStream(id = "b_1080", resolution = "1080p", sizeBytes = 20_000L)
        val mid4k = makeStream(id = "m_4k", resolution = "4K", sizeBytes = 10_000L)
        val zero4k = makeStream(id = "z_4k", resolution = "4K", sizeBytes = 0L)
        val input = listOf(small1080, big1080, mid4k, zero4k)

        val biggest = SourceFilterEngine.filterAndSort(
            input,
            SourceFilterConfig(sortPriority = SourceSortPriority.BIGGEST_SIZE)
        )
        assertEquals(listOf("b_1080", "m_4k", "s_1080", "z_4k"), biggest.matched.map { it.id })

        val highestQuality = SourceFilterEngine.filterAndSort(
            input,
            SourceFilterConfig(sortPriority = SourceSortPriority.HIGHEST_QUALITY)
        )
        assertEquals(listOf("m_4k", "z_4k", "b_1080", "s_1080"), highestQuality.matched.map { it.id })

        val smallest = SourceFilterEngine.filterAndSort(
            input,
            SourceFilterConfig(sortPriority = SourceSortPriority.SMALLEST_SIZE)
        )
        assertEquals(listOf("s_1080", "m_4k", "b_1080", "z_4k"), smallest.matched.map { it.id })
    }

    @Test
    fun filterAndSort_tieBreaksByPreferredLanguageAndOriginalIndex() {
        val other = makeStream(id = "other", title = "Movie French", resolution = "1080p", sizeBytes = 5_000L)
        val regexEnglish = makeStream(id = "eng_regex", title = "Movie ENG 1080p", resolution = "1080p", sizeBytes = 5_000L)
        val tagHindi = makeStream(id = "hin_tag", title = "Movie", resolution = "1080p", audioTags = listOf("Hindi"), sizeBytes = 5_000L)
        val firstEnglish = makeStream(id = "eng_first", title = "Movie English", resolution = "1080p", sizeBytes = 5_000L)

        val result = SourceFilterEngine.filterAndSort(
            listOf(other, regexEnglish, tagHindi, firstEnglish),
            SourceFilterConfig(
                preferredLanguages = listOf("Hindi", "English"),
                sortPriority = SourceSortPriority.BIGGEST_SIZE
            )
        )
        assertEquals(listOf("hin_tag", "eng_regex", "eng_first", "other"), result.matched.map { it.id })
    }

    @Test
    fun isUnsupportedOrNonVideoRaw_rejectsZipM2tsArchivesAndNonVideoFiles() {
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://cdn.debrid.example/d/abc/Movie.2024.2160p.zip",
                fileName = "Movie.2024.2160p.zip",
                title = "4K Remux",
                subtitle = "60 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://addon.example/resolve/realdebrid/hash/0",
                fileName = null,
                title = "4K Remux · Stored as zip",
                subtitle = "55 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://cdn.debrid.example/d/abc/00800.m2ts",
                fileName = "00800.m2ts",
                title = "4K BluRay",
                subtitle = "BDMV/STREAM/00800.m2ts"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://cdn.debrid.example/d/abc/movie.rar",
                fileName = "movie.rar",
                title = "Movie",
                subtitle = "12 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://cdn.debrid.example/d/abc/release.nfo",
                fileName = "release.nfo",
                title = "Info",
                subtitle = "4 KB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://cdn.debrid.example/d/abc/subtitles.srt",
                fileName = "subtitles.srt",
                title = "English Sub",
                subtitle = "80 KB"
            )
        )
    }

    @Test
    fun isUnsupportedOrNonVideoRaw_keepsValidVideosAndExtensionlessResolverUrls() {
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://cdn.debrid.example/d/abc/Movie.2024.2160p.BluRay.Remux.Multi.Sub.mkv",
                fileName = "Movie.2024.2160p.BluRay.Remux.Multi.Sub.mkv",
                title = "4K Remux HDR10",
                subtitle = "60 GB · Dual Audio"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://torrentio.strem.fun/resolve/realdebrid/KEY/HASH/null/0",
                fileName = null,
                title = "Torrentio 4K",
                subtitle = "Movie.2024.2160p.WEB-DL.DDP5.1.H.265.mp4"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/playback/token123",
                fileName = null,
                title = "Comet 1080p",
                subtitle = "1080p WEB-DL English 4.5 GB"
            )
        )
    }

    @Test
    fun filterAndSort_dropsUnsupportedZipM2tsAndNonVideoStreams() {
        val validMkv = makeStream(
            id = "mkv",
            title = "Movie 4K",
            subtitle = "Movie.2024.2160p.mkv",
            url = "https://cdn.example.com/Movie.2024.2160p.mkv",
            sizeBytes = 40_000L
        )
        val zipPack = makeStream(
            id = "zip",
            title = "Movie 4K Stored as zip",
            subtitle = "Movie.2024.zip",
            url = "https://cdn.example.com/Movie.2024.zip",
            sizeBytes = 60_000L
        )
        val m2tsDisc = makeStream(
            id = "m2ts",
            title = "Movie BluRay",
            subtitle = "00001.m2ts",
            url = "https://cdn.example.com/00001.m2ts",
            sizeBytes = 65_000L
        )
        val nfoFile = makeStream(
            id = "nfo",
            title = "Release Info",
            subtitle = "movie.nfo",
            url = "https://cdn.example.com/resolve/info-token",
            sizeBytes = 100L
        )

        val result = SourceFilterEngine.filterAndSort(
            listOf(validMkv, zipPack, m2tsDisc, nfoFile),
            SourceFilterConfig()
        )
        assertEquals(listOf("mkv"), result.matched.map { it.id })
    }

    @Test
    fun isUnsupportedOrNonVideoRaw_rejectsNonExoPlayerVideoContainers() {
        val rejectedExts = listOf(
            "wmv", "vob", "rmvb", "asf", "mpg", "mpeg",
            "ogv", "divx", "mxf", "rm", "f4v", "m2ts",
            "iso", "zip", "rar", "7z", "nfo", "srt"
        )
        for (ext in rejectedExts) {
            assertTrue(
                "Expected direct .$ext URL to be rejected",
                SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                    url = "https://cdn.debrid.example/d/abc/Movie.2024.1080p.$ext",
                    fileName = "Movie.2024.1080p.$ext",
                    title = "1080p",
                    subtitle = "3 GB"
                )
            )
            assertTrue(
                "Expected resolver URL with .$ext in metadata/fileName to be rejected",
                SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                    url = "https://comet.example/resolve/token123",
                    fileName = "Movie.2024.1080p.$ext",
                    title = "Comet 1080p",
                    subtitle = "Movie.2024.1080p.$ext\n3 GB"
                )
            )
        }
    }

    @Test
    fun isUnsupportedOrNonVideoRaw_keepsExoPlayerFormatsAndExtensionlessReleaseTitles() {
        val playableExts = listOf("mkv", "mp4", "m4v", "avi", "webm", "mov", "ts", "flv", "3gp", "m3u8", "mpd")
        for (ext in playableExts) {
            assertFalse(
                "Expected .$ext to be kept",
                SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                    url = "https://cdn.debrid.example/d/abc/Movie.2024.1080p.$ext",
                    fileName = "Movie.2024.1080p.$ext",
                    title = "1080p",
                    subtitle = "2.5 GB"
                )
            )
        }
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/token123",
                fileName = "Movie.2024.1080p.WEB-DL.AAC",
                title = "Comet 1080p",
                subtitle = "Movie.2024.1080p.WEB-DL.AAC\n2.1 GB"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/token456",
                fileName = "Movie.2024.1080p.BluRay.x265",
                title = "Comet 1080p",
                subtitle = "Movie.2024.1080p.BluRay.x265\n3.4 GB"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/token789",
                fileName = null,
                title = "Comet 1080p",
                subtitle = "Movie.2024.Multi.Sub\n3.4 GB"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/token_flux",
                fileName = "Movie.2024.1080p.AMZN.WEB-DL.FLUX",
                title = "Comet 1080p",
                subtitle = "Movie.2024.1080p.AMZN.WEB-DL.FLUX\n4.2 GB"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/token_evo",
                fileName = "Movie.2024.1080p.BluRay.x264.EVO",
                title = "Comet 1080p",
                subtitle = "Movie.2024.1080p.BluRay.x264.EVO\n5.1 GB"
            )
        )
        assertFalse(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/token_res",
                fileName = "Movie.2024.1080p",
                title = "Comet 1080p",
                subtitle = "Movie.2024.1080p\n2.8 GB"
            )
        )
    }

    @Test
    fun extractContainerFormat_detectsLabelsAndAvoidsTelesyncFalsePositives() {
        assertEquals("MKV", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/a.mkv", null, null, null))
        assertEquals("MP4", SourceFilterEngine.extractContainerFormat("https://comet.example/resolve/1", "Film.2024.mp4", null, null))
        assertEquals("AVI", SourceFilterEngine.extractContainerFormat("https://comet.example/resolve/1", null, "Film", "Film.avi\n1.4 GB"))
        assertEquals("WEBM", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/clip.webm?token=1", null, null, null))
        assertEquals("MOV", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/clip.mov", null, null, null))
        assertEquals("M4V", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/clip.m4v", null, null, null))
        assertEquals("TS", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/clip.ts", null, null, null))
        assertEquals("TS", SourceFilterEngine.extractContainerFormat("https://comet.example/resolve/1", null, "Stream", "Clip.2024.ts\n800 MB"))
        assertEquals("FLV", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/clip.flv", null, null, null))
        assertEquals("HLS", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/master.m3u8", null, null, null))
        assertEquals("DASH", SourceFilterEngine.extractContainerFormat("https://cdn.example.com/manifest.mpd", null, null, null))

        // Must NOT misidentify Telesync (.TS / .HDTS) as MPEG-TS container
        assertNull(
            SourceFilterEngine.extractContainerFormat(
                url = "https://comet.example/resolve/abc",
                fileName = "Movie.2024.1080p.TS.x264",
                title = "Movie TS",
                subtitle = "Movie.2024.1080p.TS.x264\n1.8 GB"
            )
        )
        assertEquals(
            "MKV",
            SourceFilterEngine.extractContainerFormat(
                url = "https://comet.example/resolve/abc",
                fileName = "Movie.2024.HDTS.mkv",
                title = "Movie HDTS",
                subtitle = "Movie.2024.HDTS.mkv\n1.8 GB"
            )
        )
        assertNull(
            SourceFilterEngine.extractContainerFormat(
                url = "https://comet.example/resolve/abc",
                fileName = "Movie.2024.HDTS",
                title = "Movie HDTS",
                subtitle = "Movie.2024.HDTS\n1.8 GB"
            )
        )
    }

    @Test
    fun queryParamsAndDoubleEncodedExtensions_areDetectedAndHardBlocked() {
        assertEquals(
            "MKV",
            SourceFilterEngine.extractContainerFormat(
                url = "https://debrid.example/stream?token=1&filename=Movie.2024.1080p.mkv",
                fileName = null,
                title = "1080p",
                subtitle = "3.2 GB"
            )
        )
        assertEquals(
            "MKV",
            SourceFilterEngine.extractContainerFormat(
                url = "https://debrid.example/download/Movie.2024%252Emkv",
                fileName = null,
                title = "1080p",
                subtitle = "3.2 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://debrid.example/stream?file=Movie.2024.zip",
                fileName = null,
                title = "4K",
                subtitle = "45 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://debrid.example/stream?name=00800.m2ts",
                fileName = null,
                title = "4K",
                subtitle = "55 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://debrid.example/stream/Movie.2024%2Ezip",
                fileName = null,
                title = "4K",
                subtitle = "45 GB"
            )
        )
    }

    @Test
    fun nonDottedContainerTokens_andHardBlockedDiscTokens_behaveAccurately() {
        assertEquals(
            "MKV",
            SourceFilterEngine.extractContainerFormat(
                url = "https://comet.example/resolve/abc",
                fileName = null,
                title = "Comet 1080p",
                subtitle = "2.4 GB | MKV | HEVC"
            )
        )
        assertEquals(
            "MP4",
            SourceFilterEngine.extractContainerFormat(
                url = "https://comet.example/resolve/def",
                fileName = "Movie 2024 [MP4]",
                title = "1080p",
                subtitle = "1.9 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/1",
                fileName = null,
                title = "4K BDMV Remux",
                subtitle = "60 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/2",
                fileName = "Movie.2024.DVD9",
                title = "DVD9",
                subtitle = "7.5 GB"
            )
        )
        assertTrue(
            SourceFilterEngine.isUnsupportedOrNonVideoRaw(
                url = "https://comet.example/resolve/3",
                fileName = "Movie.2024.WMV",
                title = "WMV",
                subtitle = "1.5 GB"
            )
        )
    }

    @Test
    fun filterAndSort_hidesUnknownFormatsByDefaultAndRevealsOnShowAll() {
        val verifiedMkv = makeStream(
            id = "mkv",
            url = "https://cdn.example.com/movie.mkv",
            title = "Movie 1080p",
            sizeBytes = 5_000L
        )
        val opaqueUnknown = makeStream(
            id = "unknown",
            url = "https://comet.example/resolve/opaque-token",
            title = "Comet 1080p",
            subtitle = "1080p WEB-DL English 4.5 GB",
            sizeBytes = 4_500L
        )
        val hardBlockedZip = makeStream(
            id = "zip",
            url = "https://cdn.example.com/movie.zip",
            title = "Movie 4K",
            subtitle = "Movie.2024.zip",
            sizeBytes = 40_000L
        )

        val defaultResult = SourceFilterEngine.filterAndSort(
            listOf(verifiedMkv, opaqueUnknown, hardBlockedZip),
            SourceFilterConfig()
        )
        assertEquals(listOf("mkv"), defaultResult.matched.map { it.id })
        assertEquals(1, defaultResult.excludedCount)

        val showAllResult = SourceFilterEngine.filterAndSort(
            listOf(verifiedMkv, opaqueUnknown, hardBlockedZip),
            SourceFilterConfig(hideUnknownFormatSources = false)
        )
        assertEquals(listOf("mkv", "unknown"), showAllResult.matched.map { it.id })
        assertEquals(0, showAllResult.excludedCount)
    }
}
