package com.cinevault.tv.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

enum class DiskPreloadSize(
    val prefValue: String,
    val bytes: Long,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    OFF(
        prefValue = "off",
        bytes = 0L,
        label = "Off",
        shortLabel = "Off",
        description = "Stream directly into RAM only with no rolling disk buffer."
    ),
    MB_128(
        prefValue = "128mb",
        bytes = 128L * 1024L * 1024L,
        label = "128 MB",
        shortLabel = "128 MB",
        description = "Lightweight rolling buffer for TVs with limited internal storage."
    ),
    MB_256(
        prefValue = "256mb",
        bytes = 256L * 1024L * 1024L,
        label = "256 MB",
        shortLabel = "256 MB",
        description = "Good cushion for 1080p and standard 4K streams."
    ),
    MB_500(
        prefValue = "500mb",
        bytes = 500L * 1024L * 1024L,
        label = "500 MB (Recommended)",
        shortLabel = "500 MB",
        description = "Smooth rolling ahead buffer for high-bitrate 4K remuxes (~50–60s on 70 GB files)."
    ),
    GB_1(
        prefValue = "1gb",
        bytes = 1024L * 1024L * 1024L,
        label = "1 GB",
        shortLabel = "1 GB",
        description = "Deep ahead cushion for massive 4K HDR/Dolby Vision files when storage allows."
    ),
    GB_2(
        prefValue = "2gb",
        bytes = 2048L * 1024L * 1024L,
        label = "2 GB",
        shortLabel = "2 GB",
        description = "Maximum rolling disk cushion for devices with plenty of free internal storage."
    );

    val isEnabled: Boolean get() = bytes > 0L

    companion object {
        fun fromPref(value: String?): DiskPreloadSize =
            entries.firstOrNull { it.prefValue == value } ?: MB_500
    }
}

enum class ParallelDownloadConnections(
    val prefValue: Int,
    val count: Int,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    ONE(
        prefValue = 1,
        count = 1,
        label = "1 Connection",
        shortLabel = "1",
        description = "Single Range connection. Best if your source limits parallel requests."
    ),
    TWO(
        prefValue = 2,
        count = 2,
        label = "2 Connections (Recommended)",
        shortLabel = "2",
        description = "Two parallel Range connections to smooth out speed fluctuations."
    ),
    FOUR(
        prefValue = 4,
        count = 4,
        label = "4 Connections",
        shortLabel = "4",
        description = "Maximum throughput for 70 GB+ 4K files on fast links; auto-throttles if rate-limited."
    );

    companion object {
        fun fromPref(value: Int): ParallelDownloadConnections =
            entries.firstOrNull { it.prefValue == value } ?: TWO
    }
}

enum class RebufferCushion(
    val prefValue: Int,
    val durationMs: Int,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    SEC_2(
        prefValue = 2,
        durationMs = 2_000,
        label = "2 seconds (Fast)",
        shortLabel = "2s",
        description = "Resumes playback quickly after buffering, but may pause again on unstable links."
    ),
    SEC_5(
        prefValue = 5,
        durationMs = 5_000,
        label = "5 seconds (Recommended)",
        shortLabel = "5s",
        description = "Balanced rebuffer cushion for responsive and steady playback."
    ),
    SEC_10(
        prefValue = 10,
        durationMs = 10_000,
        label = "10 seconds (Stable)",
        shortLabel = "10s",
        description = "Builds a stronger cushion before resuming so high-bitrate 4K streams stutter less."
    ),
    SEC_15(
        prefValue = 15,
        durationMs = 15_000,
        label = "15 seconds (Heavy 4K)",
        shortLabel = "15s",
        description = "Maximum stability after a stall on very large 4K remux files."
    );

    companion object {
        fun fromPref(value: Int): RebufferCushion =
            entries.firstOrNull { it.prefValue == value } ?: SEC_5
    }
}

data class PlaybackCacheConfig(
    val diskPreloadSize: DiskPreloadSize = DiskPreloadSize.MB_500,
    val parallelConnections: ParallelDownloadConnections = ParallelDownloadConnections.TWO,
    val rebufferCushion: RebufferCushion = RebufferCushion.SEC_5,
    val autoClearOnExit: Boolean = true
)

class PlaybackCacheSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _diskPreloadSize = MutableStateFlow(
        DiskPreloadSize.fromPref(prefs.getString(KEY_DISK_PRELOAD_SIZE, null))
    )
    val diskPreloadSize: StateFlow<DiskPreloadSize> = _diskPreloadSize.asStateFlow()

    private val _parallelConnections = MutableStateFlow(
        ParallelDownloadConnections.fromPref(
            prefs.getInt(KEY_PARALLEL_CONNECTIONS, ParallelDownloadConnections.TWO.prefValue)
        )
    )
    val parallelConnections: StateFlow<ParallelDownloadConnections> = _parallelConnections.asStateFlow()

    private val _rebufferCushion = MutableStateFlow(
        RebufferCushion.fromPref(
            prefs.getInt(KEY_REBUFFER_CUSHION_SEC, RebufferCushion.SEC_5.prefValue)
        )
    )
    val rebufferCushion: StateFlow<RebufferCushion> = _rebufferCushion.asStateFlow()

    private val _autoClearOnExit = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_CLEAR_ON_EXIT, true)
    )
    val autoClearOnExit: StateFlow<Boolean> = _autoClearOnExit.asStateFlow()

    fun currentConfig(): PlaybackCacheConfig = PlaybackCacheConfig(
        diskPreloadSize = _diskPreloadSize.value,
        parallelConnections = _parallelConnections.value,
        rebufferCushion = _rebufferCushion.value,
        autoClearOnExit = _autoClearOnExit.value
    )

    fun setDiskPreloadSize(size: DiskPreloadSize) {
        if (_diskPreloadSize.value == size) return
        _diskPreloadSize.value = size
        prefs.edit().putString(KEY_DISK_PRELOAD_SIZE, size.prefValue).apply()
    }

    fun setParallelConnections(connections: ParallelDownloadConnections) {
        if (_parallelConnections.value == connections) return
        _parallelConnections.value = connections
        prefs.edit().putInt(KEY_PARALLEL_CONNECTIONS, connections.prefValue).apply()
    }

    fun setRebufferCushion(cushion: RebufferCushion) {
        if (_rebufferCushion.value == cushion) return
        _rebufferCushion.value = cushion
        prefs.edit().putInt(KEY_REBUFFER_CUSHION_SEC, cushion.prefValue).apply()
    }

    fun setAutoClearOnExit(enabled: Boolean) {
        if (_autoClearOnExit.value == enabled) return
        _autoClearOnExit.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_CLEAR_ON_EXIT, enabled).apply()
    }

    fun resolveSafePreloadBudgetBytes(
        requestedBytes: Long = _diskPreloadSize.value.bytes,
        currentPreloadUsageBytes: Long = 0L
    ): Long {
        if (requestedBytes <= 0L) return 0L
        val usable = runCatching { appContext.cacheDir.usableSpace }.getOrDefault(0L)
        if (usable <= 0L) return minOf(requestedBytes, FALLBACK_UNKNOWN_STORAGE_CAP_BYTES)
        val availableAboveReserve = (usable + currentPreloadUsageBytes - MIN_FREE_STORAGE_RESERVE_BYTES)
            .coerceAtLeast(0L)
        return minOf(requestedBytes, availableAboveReserve)
    }

    fun cacheFreeSpaceBytes(): Long =
        runCatching { appContext.cacheDir.usableSpace }.getOrDefault(0L).coerceAtLeast(0L)

    companion object {
        private const val PREFS_NAME = "cinevault_player_prefs"
        private const val KEY_DISK_PRELOAD_SIZE = "player_disk_preload_size"
        private const val KEY_PARALLEL_CONNECTIONS = "player_parallel_connections"
        private const val KEY_REBUFFER_CUSHION_SEC = "player_rebuffer_cushion_sec"
        private const val KEY_AUTO_CLEAR_ON_EXIT = "player_auto_clear_preload_on_exit"

        const val MIN_FREE_STORAGE_RESERVE_BYTES = 512L * 1024L * 1024L
        private const val FALLBACK_UNKNOWN_STORAGE_CAP_BYTES = 256L * 1024L * 1024L
    }
}

fun formatPreloadStorageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val gb = safe / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) {
        return String.format(Locale.US, "%.1f GB", gb)
    }
    val mb = safe / (1024.0 * 1024.0)
    if (mb >= 1.0) {
        return String.format(Locale.US, "%.0f MB", mb)
    }
    val kb = safe / 1024.0
    return if (kb >= 1.0) {
        String.format(Locale.US, "%.0f KB", kb)
    } else {
        "0 MB"
    }
}

fun calculateDirectorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length().coerceAtLeast(0L)
    var total = 0L
    val stack = ArrayDeque<File>()
    stack.add(dir)
    while (stack.isNotEmpty()) {
        val current = stack.removeFirst()
        val children = runCatching { current.listFiles() }.getOrNull() ?: continue
        for (child in children) {
            if (child.isDirectory) {
                stack.add(child)
            } else {
                total += runCatching { child.length() }.getOrDefault(0L).coerceAtLeast(0L)
            }
        }
    }
    return total
}
