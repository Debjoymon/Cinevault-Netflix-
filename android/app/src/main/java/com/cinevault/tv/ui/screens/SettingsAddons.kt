package com.cinevault.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.data.LibraryStore
import com.cinevault.tv.model.InstalledAddon
import com.cinevault.tv.network.CompanionServerState
import com.cinevault.tv.network.CompanionSetupServer
import com.cinevault.tv.network.TMDBService
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineError
import com.cinevault.tv.ui.theme.CineErrorContainer
import com.cinevault.tv.ui.theme.CineErrorSoft
import com.cinevault.tv.ui.theme.CineNeutralMuted
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSuccess
import com.cinevault.tv.ui.theme.CineSuccessContainer
import com.cinevault.tv.ui.theme.CineSuccessSoft
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun LazyListScope.settingsAddonsSection(
    tmdb: TMDBService,
    store: LibraryStore,
    scope: CoroutineScope,
    focusManager: FocusManager,
    savedApiKey: String,
    addons: List<InstalledAddon>,
    statusMessageState: MutableState<String?>,
    isSuccessState: MutableState<Boolean>,
    isTestingState: MutableState<Boolean>,
    companionServer: CompanionSetupServer,
    companionState: CompanionServerState,
    qrSize: Dp,
    firstItemFocusRequester: FocusRequester? = null,
    sidebarFocusRequester: FocusRequester? = null
) {
    var statusMessage by statusMessageState
    var isSuccess by isSuccessState
    var isTesting by isTestingState

    val streamAddonsList = addons.filter { it.supportsStreams || !it.supportsSubtitles }
    val subtitleAddonsList = addons.filter { it.supportsSubtitles }

    item(key = "addons_companion_header") {
        SettingsGroupHeader(
            title = "Phone QR Setup",
            subtitle = "Start a local Wi-Fi link, scan the QR code or open the URL on your phone, and configure your TMDB API key, stream addons, and subtitle addons."
        )
    }

    item(key = "addons_companion_card") {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CineCard)
                .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            val statusText = when {
                companionState.isStarting -> "Starting server..."
                companionState.isRunning -> "Server running · Ready for phone setup"
                companionState.errorMessage != null -> companionState.errorMessage!!
                else -> "Server stopped"
            }
            val statusTone = when {
                companionState.isRunning -> SettingsStatusTone.ACTIVE
                companionState.isStarting -> SettingsStatusTone.WARNING
                companionState.errorMessage != null -> SettingsStatusTone.ERROR
                else -> SettingsStatusTone.NEUTRAL
            }
            val statusLabel = when {
                companionState.isRunning -> "Running"
                companionState.isStarting -> "Starting"
                companionState.errorMessage != null -> "Error"
                else -> "Stopped"
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(20.dp))
                    Text("Phone / Browser Companion Setup", color = CineTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                SettingsStatusChip(label = statusLabel, tone = statusTone)
            }

            val showRestartButton = companionState.isRunning || companionState.errorMessage != null
            val localStartStopFocus = remember { FocusRequester() }
            val startStopFocus = firstItemFocusRequester ?: localStartStopFocus
            var restartFocused by remember { mutableStateOf(false) }
            LaunchedEffect(showRestartButton) {
                if (!showRestartButton && restartFocused) {
                    restartFocused = false
                    withFrameNanos { }
                    val focusedStart = runCatching {
                        startStopFocus.requestFocus()
                        true
                    }.getOrDefault(false)
                    if (!focusedStart) {
                        sidebarFocusRequester?.let { runCatching { it.requestFocus() } }
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CineTVButton(
                    text = if (companionState.isRunning || companionState.isStarting) "Stop Setup Link" else "Start Setup Link",
                    icon = Icons.Default.QrCode2,
                    isPrimary = !companionState.isRunning && !companionState.isStarting,
                    onClick = {
                        if (companionState.isRunning || companionState.isStarting) {
                            companionServer.stop()
                        } else {
                            companionServer.start()
                        }
                    },
                    modifier = Modifier
                        .focusRequester(startStopFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            if (sidebarFocusRequester != null) left = sidebarFocusRequester
                            if (!showRestartButton) right = FocusRequester.Cancel
                        }
                )
                if (showRestartButton) {
                    CineTVButton(
                        text = if (companionState.isStarting) "Restarting..." else "Restart Server",
                        icon = Icons.Default.Refresh,
                        onClick = {
                            if (!companionState.isStarting) {
                                companionServer.restart()
                            }
                        },
                        modifier = Modifier
                            .onFocusChanged { restartFocused = it.hasFocus }
                            .focusProperties {
                                up = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                    )
                }
            }

            val statusDotColor = when {
                companionState.isRunning -> CineSuccess
                companionState.isStarting -> CineAccentRed
                companionState.errorMessage != null -> CineError
                else -> CineNeutralMuted
            }
            val statusBgColor = when {
                companionState.isRunning -> CineSuccessContainer
                companionState.errorMessage != null -> CineErrorContainer
                else -> CineSurface
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusBgColor)
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusText,
                        color = if (companionState.errorMessage != null) CineErrorSoft else if (companionState.isRunning) CineSuccessSoft else CineTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Phone and TV must be on the same Wi-Fi network to add your TMDB key or Stremio addons.",
                    color = CineTextSecondary,
                    fontSize = 12.sp
                )
            }

            companionState.url?.let { setupUrl ->
                var qrFocused by remember { mutableStateOf(false) }
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CineSurface)
                        .border(
                            width = if (qrFocused) 2.dp else 1.dp,
                            color = if (qrFocused) Color.White else CineBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .focusProperties {
                            if (sidebarFocusRequester != null) left = sidebarFocusRequester
                            right = FocusRequester.Cancel
                        }
                        .onFocusChanged { qrFocused = it.hasFocus }
                        .focusable()
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        QrCodeView(content = setupUrl, modifier = Modifier.size(qrSize))
                        CompanionConnectionDetails(
                            setupUrl = setupUrl,
                            fallbackUrls = companionState.fallbackUrls,
                            pin = companionState.pin,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            companionState.lastEventMessage?.let { evt ->
                Text(evt, color = CineSuccess, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    item(key = "addons_tmdb_header") {
        SettingsGroupHeader(
            title = "TMDB API Key",
            subtitle = "Configured from your phone via QR Setup above and saved locally on this TV."
        )
    }

    if (savedApiKey.isBlank()) {
        item(key = "addons_tmdb_empty") {
            SettingsRow(
                title = "TMDB API Key",
                description = "Not configured yet. Start Phone QR Setup above to add your TMDB key from your phone.",
                icon = Icons.Default.Key,
                onClick = null,
                trailing = {
                    SettingsStatusChip(label = "Not set", tone = SettingsStatusTone.NEUTRAL)
                },
                modifier = Modifier.focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
            )
        }
    } else {
        item(key = "addons_tmdb_card") {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CineCard)
                    .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("TMDB API Key", color = CineTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Saved on device · Update anytime via Phone QR Setup",
                                color = CineTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    SettingsStatusChip(label = "Configured", tone = SettingsStatusTone.ACTIVE)
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CineTVButton(
                        text = if (isTesting) "Testing..." else "Test Key",
                        onClick = {
                            if (isTesting) return@CineTVButton
                            val candidate = savedApiKey.trim()
                            isTesting = true
                            statusMessage = null
                            scope.launch {
                                val (ok, msg) = tmdb.testKey(candidate)
                                isTesting = false
                                isSuccess = ok
                                statusMessage = msg
                            }
                        },
                        modifier = Modifier.focusProperties {
                            if (sidebarFocusRequester != null) left = sidebarFocusRequester
                        }
                    )

                    CineTVButton(
                        text = "Clear Key",
                        onClick = {
                            tmdb.setApiKey("")
                            isSuccess = false
                            statusMessage = null
                            val focusedFirst = firstItemFocusRequester?.let {
                                runCatching {
                                    it.requestFocus()
                                    true
                                }.getOrDefault(false)
                            } == true
                            if (!focusedFirst) {
                                sidebarFocusRequester?.let { runCatching { it.requestFocus() } }
                            }
                        },
                        modifier = Modifier.focusProperties {
                            right = FocusRequester.Cancel
                        }
                    )

                    if (isTesting) {
                        CircularProgressIndicator(color = CineAccentRed, modifier = Modifier.size(22.dp))
                    }
                }

                statusMessage?.let { msg ->
                    AddonFeedbackBanner(message = msg, isOk = isSuccess)
                }
            }
        }
    }

    item(key = "addons_stream_header") {
        val enabledCount = streamAddonsList.count { it.enabled }
        SettingsGroupHeader(
            title = "Stremio Stream Addons" + if (streamAddonsList.isEmpty()) "" else " ($enabledCount/${streamAddonsList.size} enabled)",
            subtitle = "Add or manage stream addon manifests from your phone via QR Setup above."
        )
    }

    if (streamAddonsList.isEmpty()) {
        item(key = "addons_stream_empty") {
            SettingsRow(
                title = "No stream addons installed",
                description = "Start Phone QR Setup above to install Stremio stream addons from your phone.",
                onClick = null,
                modifier = Modifier.focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
            )
        }
    } else {
        itemsIndexed(
            items = streamAddonsList,
            key = { _, it -> "stream_addon_${it.installKey}" }
        ) { _, addon ->
            InstalledAddonItemRow(
                name = addon.manifest.name,
                subtitle = "v${addon.manifest.version} · ${addon.manifest.resources.joinToString(", ")}",
                enabled = addon.enabled,
                removeDescription = "Remove addon",
                sidebarFocusRequester = sidebarFocusRequester,
                onToggle = { store.toggleAddon(addon.installKey) },
                onRemove = {
                    runCatching { focusManager.moveFocus(FocusDirection.Up) }
                    store.removeAddon(addon.installKey)
                }
            )
        }
    }

    item(key = "addons_sub_header") {
        val activeCount = subtitleAddonsList.count { it.enabled }
        SettingsGroupHeader(
            title = "External Subtitle Addons" + if (subtitleAddonsList.isEmpty()) "" else " ($activeCount/${subtitleAddonsList.size} enabled)",
            subtitle = "Add subtitle Stremio addon manifests (such as SubSource, OpenSubtitles, or SubDL) from your phone via QR Setup above."
        )
    }

    if (subtitleAddonsList.isEmpty()) {
        item(key = "addons_sub_empty") {
            SettingsRow(
                title = "No subtitle addons installed",
                description = "Start Phone QR Setup above to install Stremio subtitle addons from your phone.",
                onClick = null,
                modifier = Modifier.focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                }
            )
        }
    } else {
        itemsIndexed(
            items = subtitleAddonsList,
            key = { _, it -> "sub_addon_${it.installKey}" }
        ) { index, addon ->
            val typesText = addon.manifest.types.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "movie, series"
            InstalledAddonItemRow(
                name = addon.manifest.name,
                subtitle = "v${addon.manifest.version} · Subtitles · $typesText",
                enabled = addon.enabled,
                removeDescription = "Remove subtitle addon",
                sidebarFocusRequester = sidebarFocusRequester,
                isLastItem = index == subtitleAddonsList.lastIndex,
                onToggle = { store.toggleAddon(addon.installKey) },
                onRemove = {
                    runCatching { focusManager.moveFocus(FocusDirection.Up) }
                    store.removeAddon(addon.installKey)
                }
            )
        }
    }
}

@Composable
private fun AddonFeedbackBanner(
    message: String,
    isOk: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 32.dp)
    ) {
        Icon(
            imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (isOk) CineSuccess else CineError,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            color = if (isOk) CineSuccess else CineError,
            fontSize = 13.sp,
            modifier = Modifier
                .weight(1f)
                .wrapContentHeight()
        )
    }
}

@Composable
private fun InstalledAddonItemRow(
    name: String,
    subtitle: String,
    enabled: Boolean,
    removeDescription: String,
    sidebarFocusRequester: FocusRequester? = null,
    isLastItem: Boolean = false,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CineCard)
            .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
            .defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .weight(1f)
                .wrapContentHeight()
        ) {
            Text(
                text = name,
                color = CineTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = CineTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        SettingsStatusChip(
            label = if (enabled) "Enabled" else "Paused",
            tone = if (enabled) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
        )

        var switchFocused by remember { mutableStateOf(false) }
        Switch(
            checked = enabled,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CineAccentRed,
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = CineSurface,
                uncheckedBorderColor = CineBorder
            ),
            modifier = Modifier
                .focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    if (isLastItem) down = FocusRequester.Cancel
                }
                .tvFocusHighlight(
                    isFocused = switchFocused,
                    shape = CineShapes.Capsule,
                    glowColor = Color.White,
                    focusedScale = 1.05f,
                    focusedElevation = 12.dp,
                    restingElevation = 0.dp,
                    isPill = true,
                    pulseGlow = false
                )
                .border(
                    width = if (switchFocused) 2.dp else 0.dp,
                    color = if (switchFocused) Color.White else Color.Transparent,
                    shape = CineShapes.Capsule
                )
                .onFocusChanged { switchFocused = it.hasFocus }
        )

        CineTVIconButton(
            icon = Icons.Default.Delete,
            contentDescription = removeDescription,
            onClick = onRemove,
            modifier = Modifier.focusProperties {
                right = FocusRequester.Cancel
                if (isLastItem) down = FocusRequester.Cancel
            }
        )
    }
}
