package com.cinevault.tv.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Tv
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import com.cinevault.tv.ui.theme.LayoutModeStore

internal fun LazyListScope.settingsGeneralSection(
    layoutStore: LayoutModeStore,
    autoplayPreviews: Boolean,
    platformsSummary: String,
    platformsRowFocusRequester: FocusRequester,
    onPlatformsRowFocusChanged: (Boolean) -> Unit,
    onOpenPlatformsSettings: () -> Unit,
    firstItemFocusRequester: FocusRequester? = null,
    sidebarFocusRequester: FocusRequester? = null
) {
    item(key = "general_previews_header") {
        SettingsGroupHeader(title = "TV Previews")
    }

    item(key = "general_autoplay_previews") {
        SettingsSwitchRow(
            title = "Autoplay previews",
            description = if (autoplayPreviews) {
                "Plays trailers automatically when dwelling on Home cards"
            } else {
                "Shows still backdrop only when cards expand"
            },
            checked = autoplayPreviews,
            onCheckedChange = { enabled -> layoutStore.setAutoplayPreviews(enabled) },
            icon = Icons.Default.Tv,
            modifier = Modifier
                .then(if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                .focusProperties {
                    if (firstItemFocusRequester != null) up = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "general_home_header") {
        SettingsGroupHeader(title = "Home Screen")
    }

    item(key = "general_streaming_platforms") {
        SettingsRow(
            title = "Streaming Platforms",
            description = "Reorder or hide streaming platforms for this profile. A custom order overrides automatic most-opened sorting.",
            value = platformsSummary,
            icon = Icons.Default.LiveTv,
            onClick = onOpenPlatformsSettings,
            onFocusStateChange = onPlatformsRowFocusChanged,
            modifier = Modifier
                .focusRequester(platformsRowFocusRequester)
                .focusProperties {
                    down = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }
}
