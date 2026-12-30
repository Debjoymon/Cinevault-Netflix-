package com.cinevault.tv.player

import java.io.File
import kotlin.math.abs
import kotlin.math.roundToLong

data class SubtitleSyncEstimate(
    val offsetMs: Long,
    val matchedCount: Int,
    val totalSamples: Int,
    val confidence: Float
)

/**
 * Pure-Kotlin subtitle cue timestamp parser and offset estimator that aligns external addon
 * subtitles (SRT, WebVTT, ASS/SSA) to observed embedded subtitle cue onsets.
 *
 * Sign convention matches [SubtitleOffsetRenderer]:
 *   shiftedPosition = playbackPosition - offset
 *   => offsetMs = embeddedOnsetMs - externalCueStartMs
 *   (positive = delay external subtitle so it appears later; negative = show earlier).
 */
object SubtitleAutoSyncEstimator {

    const val AUTO_SYNC_MIN_OFFSET_MS = -15_000L
    const val AUTO_SYNC_MAX_OFFSET_MS = 15_000L
    const val DEFAULT_MIN_SAMPLE_COUNT = 4

    private const val MIN_CUE_DEDUP_GAP_MS = 250L
    private const val BIN_SIZE_MS = 100L
    private const val VOTE_TOLERANCE_MS = 250L
    private const val REFINE_WINDOW_MS = 350L
    private const val MIN_CONFIDENCE_RATIO = 0.65f
    private const val PEAK_UNIQUENESS_MIN_DISTANCE_BINS = 10
    private const val PEAK_UNIQUENESS_MARGIN = 2

    private val SRT_OR_VTT_START_REGEX = Regex(
        """^\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{1,3})\s*-->"""
    )
    private val ASS_DIALOGUE_START_REGEX = Regex(
        """^\s*Dialogue:\s*\d+\s*,\s*(\d+):(\d{2}):(\d{2})[.:](\d{1,3})\s*,""",
        RegexOption.IGNORE_CASE
    )

    fun parseFileCueStartTimesMs(file: File): List<Long> {
        if (!file.exists() || !file.isFile) return emptyList()
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
        if (bytes.isEmpty()) return emptyList()
        val raw = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            else ->
                String(bytes, Charsets.UTF_8)
        }.removePrefix("\uFEFF")
        return parseCueStartTimesMs(raw)
    }

    fun parseCueStartTimesMs(rawText: String): List<Long> {
        if (rawText.isBlank()) return emptyList()
        val times = ArrayList<Long>(512)
        rawText.lineSequence().forEach { line ->
            val srtMatch = SRT_OR_VTT_START_REGEX.find(line)
            if (srtMatch != null) {
                val hours = srtMatch.groupValues[1].toLongOrNull() ?: 0L
                val minutes = srtMatch.groupValues[2].toLongOrNull() ?: 0L
                val seconds = srtMatch.groupValues[3].toLongOrNull() ?: 0L
                val millis = parseFractionToMs(srtMatch.groupValues[4], isCentiseconds = false)
                times.add((((hours * 60L) + minutes) * 60L + seconds) * 1000L + millis)
                return@forEach
            }
            val assMatch = ASS_DIALOGUE_START_REGEX.find(line)
            if (assMatch != null) {
                val hours = assMatch.groupValues[1].toLongOrNull() ?: 0L
                val minutes = assMatch.groupValues[2].toLongOrNull() ?: 0L
                val seconds = assMatch.groupValues[3].toLongOrNull() ?: 0L
                val millis = parseFractionToMs(assMatch.groupValues[4], isCentiseconds = true)
                times.add((((hours * 60L) + minutes) * 60L + seconds) * 1000L + millis)
            }
        }
        return normalizeSortedOnsets(times, MIN_CUE_DEDUP_GAP_MS)
    }

    fun estimateOffsetMs(
        embeddedOnsetsMs: List<Long>,
        externalCueStartTimesMs: List<Long>,
        minSampleCount: Int = DEFAULT_MIN_SAMPLE_COUNT
    ): SubtitleSyncEstimate? {
        val samples = normalizeSortedOnsets(embeddedOnsetsMs, MIN_CUE_DEDUP_GAP_MS)
        val external = normalizeSortedOnsets(externalCueStartTimesMs, MIN_CUE_DEDUP_GAP_MS)
        if (samples.size < minSampleCount || external.size < minSampleCount) return null

        val minOffset = AUTO_SYNC_MIN_OFFSET_MS
        val maxOffset = AUTO_SYNC_MAX_OFFSET_MS
        val numBins = ((maxOffset - minOffset) / BIN_SIZE_MS).toInt() + 1
        val votes = IntArray(numBins)
        val neighborRadius = (VOTE_TOLERANCE_MS / BIN_SIZE_MS).toInt()

        for (e in samples) {
            val minExt = e - maxOffset
            val maxExt = e - minOffset
            var idx = lowerBound(external, minExt)
            val seenBinsForSample = HashSet<Int>(16)
            while (idx < external.size) {
                val x = external[idx]
                if (x > maxExt) break
                val delta = e - x
                val centerBin = ((delta - minOffset) / BIN_SIZE_MS).toInt().coerceIn(0, numBins - 1)
                val lo = (centerBin - neighborRadius).coerceAtLeast(0)
                val hi = (centerBin + neighborRadius).coerceAtMost(numBins - 1)
                for (b in lo..hi) {
                    if (seenBinsForSample.add(b)) {
                        votes[b]++
                    }
                }
                idx++
            }
        }

        val bestVotes = votes.maxOrNull() ?: 0
        if (bestVotes < minSampleCount) return null

        var bestBin = -1
        var bestAbsOffsetMs = Long.MAX_VALUE
        var b = 0
        while (b < votes.size) {
            if (votes[b] == bestVotes) {
                val plateauStart = b
                while (b + 1 < votes.size && votes[b + 1] == bestVotes) {
                    b++
                }
                val plateauEnd = b
                val centerBin = (plateauStart + plateauEnd) / 2
                val absOffsetMs = abs(minOffset + centerBin * BIN_SIZE_MS)
                if (absOffsetMs < bestAbsOffsetMs) {
                    bestAbsOffsetMs = absOffsetMs
                    bestBin = centerBin
                }
            }
            b++
        }
        if (bestBin < 0) return null

        var secondBestDistantVotes = 0
        for (b in votes.indices) {
            if (abs(b - bestBin) >= PEAK_UNIQUENESS_MIN_DISTANCE_BINS && votes[b] > secondBestDistantVotes) {
                secondBestDistantVotes = votes[b]
            }
        }
        if (bestVotes < secondBestDistantVotes + PEAK_UNIQUENESS_MARGIN) return null

        val coarseOffset = minOffset + bestBin * BIN_SIZE_MS
        val matchedDeltas = ArrayList<Long>(samples.size)
        for (e in samples) {
            val targetExternal = e - coarseOffset
            val closestExt = findClosest(external, targetExternal) ?: continue
            val delta = e - closestExt
            if (abs(delta - coarseOffset) <= REFINE_WINDOW_MS) {
                matchedDeltas.add(delta)
            }
        }

        if (matchedDeltas.size < minSampleCount) return null
        val confidence = matchedDeltas.size.toFloat() / samples.size.toFloat()
        if (confidence < MIN_CONFIDENCE_RATIO) return null

        matchedDeltas.sort()
        val mid = matchedDeltas.size / 2
        val medianDelta = if (matchedDeltas.size % 2 == 1) {
            matchedDeltas[mid]
        } else {
            (matchedDeltas[mid - 1] + matchedDeltas[mid]) / 2L
        }
        val rounded = ((medianDelta.toDouble() / 100.0).roundToLong()) * 100L
        val finalOffset = if (abs(rounded) < 200L) 0L else clampSubtitleOffsetMs(rounded)

        return SubtitleSyncEstimate(
            offsetMs = finalOffset,
            matchedCount = matchedDeltas.size,
            totalSamples = samples.size,
            confidence = confidence
        )
    }

    private fun parseFractionToMs(raw: String, isCentiseconds: Boolean): Long {
        val clean = raw.trim()
        return when {
            clean.isEmpty() -> 0L
            clean.length == 1 -> clean.toLong() * 100L
            clean.length == 2 -> clean.toLong() * 10L
            isCentiseconds -> clean.take(2).toLong() * 10L
            else -> clean.take(3).toLong()
        }
    }

    private fun normalizeSortedOnsets(raw: List<Long>, minGapMs: Long): List<Long> {
        if (raw.isEmpty()) return emptyList()
        val sorted = raw.filter { it >= 0L }.sorted()
        if (sorted.isEmpty()) return emptyList()
        val out = ArrayList<Long>(sorted.size)
        var last = Long.MIN_VALUE
        for (t in sorted) {
            if (last == Long.MIN_VALUE || (t - last) >= minGapMs) {
                out.add(t)
                last = t
            }
        }
        return out
    }

    private fun lowerBound(sorted: List<Long>, target: Long): Int {
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid] < target) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun findClosest(sorted: List<Long>, target: Long): Long? {
        if (sorted.isEmpty()) return null
        val idx = lowerBound(sorted, target)
        val right = sorted.getOrNull(idx)
        val left = sorted.getOrNull(idx - 1)
        return when {
            left == null -> right
            right == null -> left
            abs(target - left) <= abs(right - target) -> left
            else -> right
        }
    }
}
