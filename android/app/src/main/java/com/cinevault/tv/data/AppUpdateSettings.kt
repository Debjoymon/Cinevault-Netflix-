package com.cinevault.tv.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val APP_UPDATE_PREFS_NAME = "cinevault_app_update_settings"
private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
private const val KEY_SKIPPED_VERSION_TAG = "skipped_version_tag"

class AppUpdateSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        APP_UPDATE_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _autoCheckEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
    )
    val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

    private val _skippedVersionTag = MutableStateFlow(
        prefs.getString(KEY_SKIPPED_VERSION_TAG, null)?.takeIf { it.isNotBlank() }
    )
    val skippedVersionTag: StateFlow<String?> = _skippedVersionTag.asStateFlow()

    fun setAutoCheckEnabled(enabled: Boolean) {
        if (_autoCheckEnabled.value == enabled) return
        _autoCheckEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
    }

    fun skipVersion(tag: String) {
        val cleaned = tag.trim()
        if (cleaned.isEmpty()) return
        _skippedVersionTag.value = cleaned
        prefs.edit().putString(KEY_SKIPPED_VERSION_TAG, cleaned).apply()
    }

    fun clearSkippedVersion() {
        _skippedVersionTag.value = null
        prefs.edit().remove(KEY_SKIPPED_VERSION_TAG).apply()
    }
}
