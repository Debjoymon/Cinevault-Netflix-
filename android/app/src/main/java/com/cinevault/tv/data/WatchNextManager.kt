package com.cinevault.tv.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.BaseColumns
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.cinevault.tv.MainActivity
import com.cinevault.tv.model.PlaybackProgressItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Syncs Continue Watching progress directly with the Android TV / Google TV home-screen
 * "Watch Next" channel via AndroidX TvProvider. Safely no-ops on non-TV or pre-Oreo devices.
 */
class WatchNextManager(private val context: Context) {
    // Single-threaded executor ensures sync/remove/replace operations never race across profile switches.
    private val scope = CoroutineScope(
        SupervisorJob() + Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "CineVault-WatchNextIO").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    )

    // Accessed strictly on the single-threaded WatchNextIO executor: avoids full TvProvider table
    // scans and throttles redundant cross-process Binder IPC updates during continuous playback.
    private data class LastSyncRecord(
        val syncedAtUptimeMs: Long,
        val positionSeconds: Double,
        val season: Int?,
        val episode: Int?
    )
    private val rowIdCache = HashMap<String, Long>()
    private val lastSyncByProviderId = HashMap<String, LastSyncRecord>()

    fun syncWatchNext(item: PlaybackProgressItem) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        scope.launch {
            runCatching { syncWatchNextInternal(item, respectThrottle = true) }
        }
    }

    fun removeWatchNext(providerId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        scope.launch {
            runCatching {
                lastSyncByProviderId.remove(providerId)
                val existingRowId = rowIdCache.remove(providerId) ?: findProgramRowId(providerId) ?: return@runCatching
                val uri = ContentUris.withAppendedId(TvContractCompat.WatchNextPrograms.CONTENT_URI, existingRowId)
                context.contentResolver.delete(uri, null, null)
            }
        }
    }

    fun replaceAllWatchNext(items: List<PlaybackProgressItem>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        scope.launch {
            runCatching { clearAllWatchNextInternal() }
            for (item in items) {
                runCatching { syncWatchNextInternal(item, respectThrottle = false) }
            }
        }
    }

    private fun syncWatchNextInternal(item: PlaybackProgressItem, respectThrottle: Boolean) {
        val nowUptimeMs = SystemClock.elapsedRealtime()
        if (respectThrottle) {
            val prev = lastSyncByProviderId[item.id]
            if (prev != null &&
                prev.season == item.season &&
                prev.episode == item.episode &&
                (nowUptimeMs - prev.syncedAtUptimeMs) < WATCH_NEXT_MIN_SYNC_INTERVAL_MS &&
                kotlin.math.abs(item.positionSeconds - prev.positionSeconds) < WATCH_NEXT_MIN_POS_DELTA_SEC
            ) {
                return
            }
        }
        val existingRowId = rowIdCache[item.id] ?: findProgramRowId(item.id)?.also { rowIdCache[item.id] = it }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("cinevault://watch?id=${Uri.encode(item.id)}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val builder = WatchNextProgram.Builder()
            .setType(
                if (item.mediaType == "tv") {
                    TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
                } else {
                    TvContractCompat.WatchNextPrograms.TYPE_MOVIE
                }
            )
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setTitle(item.title)
            .setInternalProviderId(item.id)
            .setDurationMillis((item.durationSeconds * 1000.0).toInt().coerceAtLeast(1000))
            .setLastPlaybackPositionMillis((item.positionSeconds * 1000.0).toInt().coerceAtLeast(0))
            .setLastEngagementTimeUtcMillis(item.updatedAtMillis)
            .setIntent(launchIntent)

        if (item.mediaType == "tv") {
            item.season?.let { builder.setSeasonNumber(it) }
            item.episode?.let { builder.setEpisodeNumber(it) }
            item.episodeTitle?.takeIf { it.isNotBlank() }?.let { builder.setEpisodeTitle(it) }
        }

        val artUrl = item.backdropURL ?: item.posterURL
        if (!artUrl.isNullOrBlank()) {
            builder.setPosterArtUri(Uri.parse(artUrl))
            builder.setPosterArtAspectRatio(
                if (item.backdropURL != null) {
                    TvContractCompat.WatchNextPrograms.ASPECT_RATIO_16_9
                } else {
                    TvContractCompat.WatchNextPrograms.ASPECT_RATIO_2_3
                }
            )
        }

        val values = builder.build().toContentValues()
        var updated = false
        if (existingRowId != null) {
            val uri = ContentUris.withAppendedId(TvContractCompat.WatchNextPrograms.CONTENT_URI, existingRowId)
            val rows = context.contentResolver.update(uri, values, null, null)
            if (rows > 0) {
                updated = true
            } else {
                rowIdCache.remove(item.id)
            }
        }
        if (!updated) {
            val inserted = context.contentResolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
            val newId = inserted?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
            if (newId != null && newId > 0L) {
                rowIdCache[item.id] = newId
            }
        }
        lastSyncByProviderId[item.id] = LastSyncRecord(
            syncedAtUptimeMs = nowUptimeMs,
            positionSeconds = item.positionSeconds,
            season = item.season,
            episode = item.episode
        )
    }

    private fun clearAllWatchNextInternal() {
        rowIdCache.clear()
        lastSyncByProviderId.clear()
        val projection = arrayOf(BaseColumns._ID)
        val ids = mutableListOf<Long>()
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(BaseColumns._ID)
            if (idIdx >= 0) {
                while (cursor.moveToNext()) {
                    ids.add(cursor.getLong(idIdx))
                }
            }
        }
        for (rowId in ids) {
            runCatching {
                val uri = ContentUris.withAppendedId(TvContractCompat.WatchNextPrograms.CONTENT_URI, rowId)
                context.contentResolver.delete(uri, null, null)
            }
        }
    }

    private fun findProgramRowId(providerId: String): Long? {
        val projection = arrayOf(
            BaseColumns._ID,
            TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(BaseColumns._ID)
            val provIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            if (idIdx < 0 || provIdx < 0) return null
            while (cursor.moveToNext()) {
                if (cursor.getString(provIdx) == providerId) {
                    return cursor.getLong(idIdx)
                }
            }
        }
        return null
    }

    companion object {
        private const val WATCH_NEXT_MIN_SYNC_INTERVAL_MS = 60_000L
        private const val WATCH_NEXT_MIN_POS_DELTA_SEC = 45.0
    }
}
