package com.cinevault.tv.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tv
import com.cinevault.tv.ui.theme.LayoutModeStore

internal fun LazyListScope.settingsGeneralSection(
    layoutStore: LayoutModeStore,
    autoplayPreviews: Boolean
) {
    item(key = "general_previews_header") {
        SettingsGroupHeader(title = "TV Previews")
    }

    item(key = "general_autoplay_previews") {
        SettingsSwitchRow(
            title = "Autoplay previews",
            description = if (autoplayPreviews) {
                "Plays muted trailers automatically when dwelling on Home cards"
            } else {
                "Shows still backdrop only when cards expand"
            },
            checked = autoplayPreviews,
            onCheckedChange = { enabled -> layoutStore.setAutoplayPreviews(enabled) },
            icon = Icons.Default.Tv
        )
    }
}
