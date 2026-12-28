package com.cinevault.tv.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
        label = "1 Connection (Standard)",
        shortLabel = "1",
        description = "Standard single-connection ExoPlayer streaming directly into RAM."
    ),
    TWO(
        prefValue = 2,
        count = 2,
        label = "2 Connections (Recommended)",
        shortLabel = "2",
        description = "Two parallel Range connections into fast RAM to boost speed on throttled servers."
    ),
    FOUR(
        prefValue = 4,
        count = 4,
        label = "4 Connections (Fast 4K)",
        shortLabel = "4",
        description = "Four parallel Range connections into fast RAM for heavy 4K remuxes; auto-throttles if rate-limited."
    );

    val isParallelEnabled: Boolean get() = count > 1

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

class PlaybackCacheSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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

    companion object {
        private const val PREFS_NAME = "cinevault_player_prefs"
        private const val KEY_PARALLEL_CONNECTIONS = "player_parallel_connections"
        private const val KEY_REBUFFER_CUSHION_SEC = "player_rebuffer_cushion_sec"
    }
}
