package com.cinevault.tv.player

import com.cinevault.tv.model.LastPlayedStreamRecord
import com.cinevault.tv.model.ParsedStream

/**
 * Deterministic matcher that preserves exact stream identity across resume sessions,
 * including Debrid/CDN streams whose signed URLs rotate while addon + filename stay identical.
 */
object LastPlayedStreamMatcher {

    fun recordFromStream(stream: ParsedStream): LastPlayedStreamRecord =
        LastPlayedStreamRecord(
            streamId = stream.id,
            streamUrl = stream.url?.trim()?.takeIf { it.isNotEmpty() },
            addonName = stream.addonName.trim(),
            fileName = stream.fileName?.trim()?.takeIf { it.isNotEmpty() },
            title = stream.title.trim(),
            subtitle = stream.subtitle.trim(),
            updatedAtMillis = System.currentTimeMillis()
        )

    fun findMatchingStreamIndex(
        streams: List<ParsedStream>,
        record: LastPlayedStreamRecord?
    ): Int {
        if (record == null || streams.isEmpty()) return -1

        val targetId = record.streamId?.trim()?.takeIf { it.isNotEmpty() }
        if (targetId != null) {
            val idx = streams.indexOfFirst { it.id == targetId }
            if (idx >= 0) return idx
        }

        val targetUrl = record.streamUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (targetUrl != null) {
            val idx = streams.indexOfFirst { it.url?.trim() == targetUrl }
            if (idx >= 0) return idx
        }

        val targetAddon = record.addonName.trim()
        val targetFile = normalizeFingerprint(record.fileName)
        if (targetAddon.isNotEmpty() && targetFile.isNotEmpty()) {
            val idx = streams.indexOfFirst { stream ->
                stream.addonName.trim().equals(targetAddon, ignoreCase = true) &&
                    normalizeFingerprint(stream.fileName) == targetFile
            }
            if (idx >= 0) return idx
        }

        val targetSubtitle = normalizeFingerprint(record.subtitle)
        if (targetAddon.isNotEmpty() && targetSubtitle.isNotEmpty()) {
            val idx = streams.indexOfFirst { stream ->
                stream.addonName.trim().equals(targetAddon, ignoreCase = true) &&
                    normalizeFingerprint(stream.subtitle) == targetSubtitle
            }
            if (idx >= 0) return idx
        }

        val targetTitle = normalizeFingerprint(record.title)
        if (targetAddon.isNotEmpty() && targetTitle.isNotEmpty()) {
            val idx = streams.indexOfFirst { stream ->
                stream.addonName.trim().equals(targetAddon, ignoreCase = true) &&
                    normalizeFingerprint(stream.title) == targetTitle
            }
            if (idx >= 0) return idx
        }

        return -1
    }

    fun findMatchingStream(
        streams: List<ParsedStream>,
        record: LastPlayedStreamRecord?
    ): ParsedStream? {
        val idx = findMatchingStreamIndex(streams, record)
        return if (idx >= 0) streams[idx] else null
    }

    /**
     * Moves the exact last-played stream (if present in [streams]) to index 0 while
     * preserving the relative priority order of all remaining failover candidates.
     */
    fun prioritizeForResume(
        streams: List<ParsedStream>,
        record: LastPlayedStreamRecord?
    ): List<ParsedStream> {
        val matchIdx = findMatchingStreamIndex(streams, record)
        if (matchIdx <= 0) return streams
        val reordered = ArrayList<ParsedStream>(streams.size)
        reordered.add(streams[matchIdx])
        for (i in streams.indices) {
            if (i != matchIdx) reordered.add(streams[i])
        }
        return reordered
    }

    private fun normalizeFingerprint(raw: String?): String =
        raw?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.lowercase()
            .orEmpty()
}
