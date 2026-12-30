package com.cinevault.tv.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * TV playback preview preferences store (autoplay and mute state).
 */
class LayoutModeStore(context: Context) {
    private val prefs = context.getSharedPreferences("cinevault_layout_prefs", Context.MODE_PRIVATE)

    private val _autoplayPreviews = MutableStateFlow(prefs.getBoolean(KEY_AUTOPLAY_PREVIEWS, true))
    val autoplayPreviews: StateFlow<Boolean> = _autoplayPreviews.asStateFlow()

    private val _detailsTrailerEnabled = MutableStateFlow(prefs.getBoolean(KEY_DETAILS_TRAILER_ENABLED, true))
    val detailsTrailerEnabled: StateFlow<Boolean> = _detailsTrailerEnabled.asStateFlow()

    private val _trailerMuted = MutableStateFlow(prefs.getBoolean(KEY_TRAILER_MUTED, false))
    val trailerMuted: StateFlow<Boolean> = _trailerMuted.asStateFlow()

    fun setAutoplayPreviews(enabled: Boolean) {
        _autoplayPreviews.value = enabled
        prefs.edit().putBoolean(KEY_AUTOPLAY_PREVIEWS, enabled).apply()
    }

    fun setDetailsTrailerEnabled(enabled: Boolean) {
        if (_detailsTrailerEnabled.value == enabled) return
        _detailsTrailerEnabled.value = enabled
        prefs.edit().putBoolean(KEY_DETAILS_TRAILER_ENABLED, enabled).apply()
    }

    fun setTrailerMuted(muted: Boolean) {
        _trailerMuted.value = muted
        prefs.edit().putBoolean(KEY_TRAILER_MUTED, muted).apply()
    }

    companion object {
        private const val KEY_AUTOPLAY_PREVIEWS = "autoplay_previews"
        private const val KEY_DETAILS_TRAILER_ENABLED = "details_trailer_enabled"
        private const val KEY_TRAILER_MUTED = "trailer_muted_v2"
    }
}
