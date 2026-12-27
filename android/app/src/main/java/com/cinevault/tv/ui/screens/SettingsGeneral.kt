package com.cinevault.tv.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tv
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.cinevault.tv.ui.theme.LayoutModeStore

internal fun LazyListScope.settingsGeneralSection(
    layoutStore: LayoutModeStore,
    autoplayPreviews: Boolean,
    firstItemFocusRequester: FocusRequester? = null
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
            icon = Icons.Default.Tv,
            modifier = if (firstItemFocusRequester != null) {
                Modifier.focusRequester(firstItemFocusRequester)
            } else {
                Modifier
            }
        )
    }
}
