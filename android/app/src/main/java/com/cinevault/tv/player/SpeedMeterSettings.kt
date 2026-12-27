package com.cinevault.tv.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class SpeedMeterSize(
    val prefValue: String,
    val label: String,
    val shortLabel: String,
    val fontSizeSp: Int,
    val description: String
) {
    SMALL(
        prefValue = "small",
        label = "Small (12sp)",
        shortLabel = "Small",
        fontSizeSp = 12,
        description = "Subtle compact white text in the upper corner."
    ),
    MEDIUM(
        prefValue = "medium",
        label = "Medium (15sp)",
        shortLabel = "Medium",
        fontSizeSp = 15,
        description = "Balanced text size for normal TV viewing distance."
    ),
    LARGE(
        prefValue = "large",
        label = "Large (19sp)",
        shortLabel = "Large",
        fontSizeSp = 19,
        description = "Larger speed readout for easy reading from across the room."
    ),
    EXTRA_LARGE(
        prefValue = "extra_large",
        label = "Extra Large (24sp)",
        shortLabel = "Extra Large",
        fontSizeSp = 24,
        description = "Bold oversized white text for maximum visibility."
    );

    companion object {
        fun fromPref(value: String?): SpeedMeterSize =
            entries.firstOrNull { it.prefValue == value } ?: MEDIUM
    }
}

class SpeedMeterSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(
        prefs.getBoolean(KEY_SPEED_METER_ENABLED, true)
    )
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _size = MutableStateFlow(
        SpeedMeterSize.fromPref(prefs.getString(KEY_SPEED_METER_SIZE, null))
    )
    val size: StateFlow<SpeedMeterSize> = _size.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        if (_enabled.value == enabled) return
        _enabled.value = enabled
        prefs.edit().putBoolean(KEY_SPEED_METER_ENABLED, enabled).apply()
    }

    fun setSize(size: SpeedMeterSize) {
        if (_size.value == size) return
        _size.value = size
        prefs.edit().putString(KEY_SPEED_METER_SIZE, size.prefValue).apply()
    }

    companion object {
        private const val PREFS_NAME = "cinevault_player_prefs"
        private const val KEY_SPEED_METER_ENABLED = "player_speed_meter_enabled"
        private const val KEY_SPEED_METER_SIZE = "player_speed_meter_size"
    }
}

fun formatNetworkSpeed(bytesPerSecond: Long): String {
    val safeBytes = bytesPerSecond.coerceAtLeast(0L)
    if (safeBytes < 1024L * 1024L) {
        val kb = safeBytes / 1024.0
        return if (kb < 10.0 && safeBytes > 0L) {
            String.format(Locale.US, "%.1f KB/s", kb)
        } else {
            String.format(Locale.US, "%.0f KB/s", kb)
        }
    }
    val mb = safeBytes / (1024.0 * 1024.0)
    return if (mb < 10.0) {
        String.format(Locale.US, "%.2f MB/s", mb)
    } else {
        String.format(Locale.US, "%.1f MB/s", mb)
    }
}
