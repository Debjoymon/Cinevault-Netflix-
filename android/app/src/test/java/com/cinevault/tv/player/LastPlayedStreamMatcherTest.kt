package com.cinevault.tv.player

import com.cinevault.tv.model.LastPlayedStreamRecord
import com.cinevault.tv.model.ParsedStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastPlayedStreamMatcherTest {

    private fun stream(
        id: String,
        addon: String = "Torrentio",
        url: String = "https://cdn.example.com/$id.mkv",
        fileName: String? = "$id.2160p.REMUX.mkv",
        title: String = "$addon 4K",
        subtitle: String = fileName.orEmpty()
    ): ParsedStream = ParsedStream(
        id = id,
        addonName = addon,
        title = title,
        subtitle = subtitle,
        fileName = fileName,
        url = url,
        externalUrl = null,
        infoHash = null,
        fileIdx = null,
        resolution = "4K",
        releaseType = "Remux",
        codec = "HEVC",
        videoFormatTags = emptyList(),
        audioFormat = "Atmos",
        audioTags = listOf("English"),
        sizeLabel = "42 GB",
        sizeBytes = 42L * 1024 * 1024 * 1024,
        isHLS = false,
        isTorrent = false,
        incompatibilityReason = null
    )

    @Test
    fun matchesByExactStreamIdFirst() {
        val s1 = stream(id = "a", url = "https://cdn.example.com/1.mkv")
        val s2 = stream(id = "b", url = "https://cdn.example.com/2.mkv")
        val record = LastPlayedStreamRecord(
            streamId = "b",
            streamUrl = "https://cdn.example.com/expired.mkv",
            addonName = "Torrentio"
        )
        assertEquals(1, LastPlayedStreamMatcher.findMatchingStreamIndex(listOf(s1, s2), record))
    }

    @Test
    fun matchesByAddonAndFileNameWhenDebridUrlRotates() {
        val s1 = stream(
            id = "new_id_1",
            addon = "MediaFusion",
            url = "https://debrid.example.com/token-abc/movie.mkv",
            fileName = "Dune.Part.Two.2024.2160p.BluRay.REMUX.mkv"
        )
        val s2 = stream(
            id = "new_id_2",
            addon = "Torrentio",
            url = "https://debrid.example.com/token-xyz/movie.mkv",
            fileName = "Dune.Part.Two.2024.2160p.BluRay.REMUX.mkv"
        )
        val record = LastPlayedStreamRecord(
            streamId = "old_expired_id",
            streamUrl = "https://debrid.example.com/old-token/movie.mkv",
            addonName = "torrentio",
            fileName = "  Dune.Part.Two.2024.2160p.BluRay.REMUX.mkv "
        )
        assertEquals(s2, LastPlayedStreamMatcher.findMatchingStream(listOf(s1, s2), record))
    }

    @Test
    fun prioritizeForResumeMovesMatchedStreamToFrontAndPreservesBackupOrder() {
        val s1 = stream(id = "s1", addon = "Comet")
        val s2 = stream(id = "s2", addon = "Torrentio")
        val s3 = stream(id = "s3", addon = "MediaFusion")
        val record = LastPlayedStreamMatcher.recordFromStream(s3)

        val prioritized = LastPlayedStreamMatcher.prioritizeForResume(listOf(s1, s2, s3), record)
        assertEquals(listOf("s3", "s1", "s2"), prioritized.map { it.id })
    }

    @Test
    fun returnsNullWhenNoMatchExists() {
        val s1 = stream(id = "s1", addon = "Comet", fileName = "A.mkv")
        val record = LastPlayedStreamRecord(
            streamId = "other",
            streamUrl = "https://other.example.com/b.mkv",
            addonName = "Torrentio",
            fileName = "B.mkv"
        )
        assertNull(LastPlayedStreamMatcher.findMatchingStream(listOf(s1), record))
    }
}
