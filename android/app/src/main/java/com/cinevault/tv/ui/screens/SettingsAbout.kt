package com.cinevault.tv.ui.screens

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester

internal fun LazyListScope.settingsAboutSection(
    autoCheckUpdatesEnabled: Boolean,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    updateCheckDescription: String,
    updateCheckValue: String,
    updateCheckFocusRequester: FocusRequester,
    onUpdateCheckFocusChanged: (Boolean) -> Unit = {},
    onCheckForUpdatesNow: () -> Unit,
    firstItemFocusRequester: FocusRequester? = null,
    sidebarFocusRequester: FocusRequester? = null,
    licencesFocusRequester: FocusRequester,
    onLicencesFocusChanged: (Boolean) -> Unit = {},
    onShowLicences: () -> Unit
) {
    val sideFocusMod = Modifier.focusProperties {
        if (sidebarFocusRequester != null) left = sidebarFocusRequester
        right = FocusRequester.Cancel
    }

    item(key = "about_updates_header") {
        SettingsGroupHeader(
            title = "App Updates",
            subtitle = "Check GitHub releases for new CineVault TV versions."
        )
    }

    item(key = "about_auto_check_updates") {
        SettingsSwitchRow(
            title = "Check for updates on startup",
            description = "Automatically check for new releases when CineVault TV opens. Turn off to disable background update checks.",
            checked = autoCheckUpdatesEnabled,
            onCheckedChange = onSetAutoCheckUpdates,
            modifier = Modifier
                .then(if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                .focusProperties {
                    up = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "about_check_updates_now") {
        SettingsRow(
            title = "Check for updates now",
            description = updateCheckDescription,
            value = updateCheckValue,
            icon = Icons.Default.SystemUpdate,
            onClick = onCheckForUpdatesNow,
            onFocusStateChange = onUpdateCheckFocusChanged,
            modifier = Modifier
                .focusRequester(updateCheckFocusRequester)
                .focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "about_engine_header") {
        SettingsGroupHeader(
            title = "Native Video Engine",
            subtitle = "Media3 ExoPlayer capabilities built into CineVault TV."
        )
    }

    item(key = "about_spec_player") {
        SettingsRow(
            title = "Player Engine",
            description = "AndroidX Media3 ExoPlayer (HLS / DASH / MKV / MP4 / WebM)",
            icon = Icons.Default.Tv,
            onClick = null,
            modifier = sideFocusMod
        )
    }

    item(key = "about_spec_controls") {
        SettingsRow(
            title = "Controls",
            description = "D-Pad ±10s Seek · 0.75x–2x Speed",
            onClick = null,
            modifier = sideFocusMod
        )
    }

    item(key = "about_spec_watch_next") {
        SettingsRow(
            title = "Home Integration",
            description = "Android TV Watch Next Row (Continue Watching)",
            onClick = null,
            modifier = sideFocusMod
        )
    }

    item(key = "about_spec_subtitles") {
        SettingsRow(
            title = "Tracks & Subtitles",
            description = "Embedded Audio/Subs + Stremio Addon SRT/VTT/ASS",
            onClick = null,
            modifier = sideFocusMod
        )
    }

    item(key = "about_spec_session") {
        SettingsRow(
            title = "Media Session",
            description = "AndroidX Media3 MediaSession + Keep-Screen-On",
            onClick = null,
            modifier = sideFocusMod
        )
    }

    item(key = "about_licences_header") {
        SettingsGroupHeader(
            title = "Legal & Licences",
            subtitle = "Attribution and licence notices for FFmpeg (LGPLv2.1), AndroidX Media3 (Apache 2.0), and other open-source components."
        )
    }

    item(key = "about_open_licences") {
        SettingsRow(
            title = "Open source licences",
            description = "View licence notices and FFmpeg LGPLv2.1 build details",
            value = "${OPEN_SOURCE_LICENCES.size} notices",
            icon = Icons.Default.Info,
            onClick = onShowLicences,
            onFocusStateChange = onLicencesFocusChanged,
            modifier = Modifier
                .focusRequester(licencesFocusRequester)
                .focusProperties {
                    down = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }
}

