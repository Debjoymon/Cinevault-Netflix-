package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioSettingsStore
import com.cinevault.tv.player.DiskPreloadSize
import com.cinevault.tv.player.HdrToSdrMode
import com.cinevault.tv.player.LibassRenderMode
import com.cinevault.tv.player.ParallelDownloadConnections
import com.cinevault.tv.player.PlaybackCacheSettingsStore
import com.cinevault.tv.player.RebufferCushion
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_LANGUAGE_OPTIONS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SpeedMeterSettingsStore
import com.cinevault.tv.player.SpeedMeterSize
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.VideoSettingsStore
import com.cinevault.tv.player.formatPreloadStorageBytes
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch

internal fun LazyListScope.settingsPlaybackSection(
    audioStore: AudioSettingsStore,
    videoStore: VideoSettingsStore,
    subtitleStore: SubtitleSettingsStore,
    speedMeterStore: SpeedMeterSettingsStore,
    playbackCacheStore: PlaybackCacheSettingsStore,
    hdrToSdrMode: HdrToSdrMode,
    audioDecoderMode: AudioDecoderMode,
    passthroughEnabled: Boolean,
    libassEnabled: Boolean,
    libassRenderMode: LibassRenderMode,
    preferredSubLanguages: List<String>,
    subtitlesOffByDefault: Boolean,
    onlyShowPreferredSubtitles: Boolean,
    subtitleStyleConfig: SubtitleStyleConfig,
    speedMeterEnabled: Boolean,
    speedMeterSize: SpeedMeterSize,
    diskPreloadSize: DiskPreloadSize,
    parallelConnections: ParallelDownloadConnections,
    rebufferCushion: RebufferCushion,
    autoClearPreloadOnExit: Boolean,
    preloadCacheUsedBytes: Long,
    cacheFreeSpaceBytes: Long,
    isClearingPreloadCache: Boolean,
    preloadCacheClearedMessage: String?,
    onClearPreloadCache: () -> Unit,
    ffmpegAvailable: Boolean,
    libassAvailable: Boolean,
    firstItemFocusRequester: FocusRequester? = null,
    sidebarFocusRequester: FocusRequester? = null
) {
        item(key = "playback_video_hdr_header") {
            SettingsGroupHeader(
                title = "Video & HDR Conversion",
                subtitle = "Play HDR10, HDR10+, HLG, and Dolby Vision movies in bright SDR so your TV does not switch into dim HDR mode."
            )
        }

        item(key = "playback_hdr_to_sdr") {
            var showHdrDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "HDR / Dolby Vision to SDR",
                description = hdrToSdrMode.description,
                value = hdrToSdrMode.shortLabel,
                icon = Icons.Default.Brightness6,
                onClick = { showHdrDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier
                    .then(if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                    .focusRequester(rowFocus)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        if (sidebarFocusRequester != null) left = sidebarFocusRequester
                        right = FocusRequester.Cancel
                    }
            )
            if (showHdrDialog) {
                SettingsChoiceDialog(
                    title = "HDR / Dolby Vision to SDR",
                    description = "Converts HDR10, HDR10+, HLG, and compatible Dolby Vision (Profile 7/8) to SDR with optional brightness lift. You can also cycle modes anytime from the player bar.",
                    options = HdrToSdrMode.entries.map { mode ->
                        SettingsChoiceOption(
                            value = mode,
                            label = mode.label,
                            description = mode.description
                        )
                    },
                    selectedValue = hdrToSdrMode,
                    onSelect = { mode -> videoStore.setHdrToSdrMode(mode) },
                    onDismiss = {
                        showHdrDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_speed_meter_header") {
            SettingsGroupHeader(
                title = "Internet Speed Meter",
                subtitle = "Shows live download speed in white text in the upper corner during playback."
            )
        }

        item(key = "playback_speed_meter_enabled") {
            SettingsSwitchRow(
                title = "Show internet speed meter",
                description = if (speedMeterEnabled) {
                    "On: displays live download speed in the upper-right corner of the player"
                } else {
                    "Off: hides the internet speed readout during playback"
                },
                checked = speedMeterEnabled,
                onCheckedChange = { enabled -> speedMeterStore.setEnabled(enabled) },
                icon = Icons.Default.Speed
            )
        }

        item(key = "playback_speed_meter_size") {
            var showSpeedSizeDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Speed meter size",
                description = speedMeterSize.description,
                value = speedMeterSize.shortLabel,
                icon = Icons.Default.Speed,
                onClick = { showSpeedSizeDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showSpeedSizeDialog) {
                SettingsChoiceDialog(
                    title = "Speed meter size",
                    description = "Choose the text size for the live internet speed readout in the player.",
                    options = SpeedMeterSize.entries.map { size ->
                        SettingsChoiceOption(
                            value = size,
                            label = size.label,
                            description = size.description
                        )
                    },
                    selectedValue = speedMeterSize,
                    onSelect = { size -> speedMeterStore.setSize(size) },
                    onDismiss = {
                        showSpeedSizeDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_buffer_preload_header") {
            val freeSummary = if (cacheFreeSpaceBytes > 0L) {
                "Free cache storage: ${formatPreloadStorageBytes(cacheFreeSpaceBytes)} (512 MB always kept free)."
            } else {
                "Uses a rolling window in app cache so your TV storage stays safe."
            }
            SettingsGroupHeader(
                title = "Playback Buffer & Disk Preload",
                subtitle = "Keeps a rolling disk cushion ahead of playback so large 4K streams stay smooth during speed drops. $freeSummary"
            )
        }

        item(key = "playback_disk_preload_size") {
            var showPreloadDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val safeBudgetBytes = remember(diskPreloadSize, preloadCacheUsedBytes, cacheFreeSpaceBytes) {
                playbackCacheStore.resolveSafePreloadBudgetBytes(
                    requestedBytes = diskPreloadSize.bytes,
                    currentPreloadUsageBytes = preloadCacheUsedBytes
                )
            }
            val effectiveDescription = if (
                diskPreloadSize.isEnabled &&
                cacheFreeSpaceBytes > 0L &&
                safeBudgetBytes < diskPreloadSize.bytes
            ) {
                "Auto-capped to ${formatPreloadStorageBytes(safeBudgetBytes)} to keep at least 512 MB free on your TV."
            } else {
                diskPreloadSize.description
            }
            SettingsRow(
                title = "Ahead disk preload size",
                description = effectiveDescription,
                value = diskPreloadSize.shortLabel,
                icon = Icons.Default.Storage,
                onClick = { showPreloadDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showPreloadDialog) {
                SettingsChoiceDialog(
                    title = "Ahead disk preload size",
                    description = "How much video ahead of playback to keep in a rolling disk window. Watched chunks are deleted automatically; at least 512 MB free storage is always reserved.",
                    options = DiskPreloadSize.entries.map { option ->
                        SettingsChoiceOption(
                            value = option,
                            label = option.label,
                            description = option.description
                        )
                    },
                    selectedValue = diskPreloadSize,
                    onSelect = { option -> playbackCacheStore.setDiskPreloadSize(option) },
                    onDismiss = {
                        showPreloadDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        if (diskPreloadSize.isEnabled) {
            item(key = "playback_parallel_connections") {
                var showConnectionsDialog by remember { mutableStateOf(false) }
                val rowFocus = remember { FocusRequester() }
                var rowFocused by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                SettingsRow(
                    title = "Parallel download connections",
                    description = parallelConnections.description,
                    value = parallelConnections.shortLabel,
                    icon = Icons.Default.CloudDownload,
                    onClick = { showConnectionsDialog = true },
                    onFocusStateChange = { rowFocused = it },
                    modifier = Modifier.focusRequester(rowFocus)
                )
                if (showConnectionsDialog) {
                    SettingsChoiceDialog(
                        title = "Parallel download connections",
                        description = "Number of concurrent HTTP Range workers filling the ahead disk preload window. Automatically throttles down if a server rate-limits.",
                        options = ParallelDownloadConnections.entries.map { option ->
                            SettingsChoiceOption(
                                value = option,
                                label = option.label,
                                description = option.description
                            )
                        },
                        selectedValue = parallelConnections,
                        onSelect = { option -> playbackCacheStore.setParallelConnections(option) },
                        onDismiss = {
                            showConnectionsDialog = false
                            scope.launch {
                                requestFocusUntilFocused(
                                    focusRequester = rowFocus,
                                    isFocused = { rowFocused },
                                    maxAttempts = 24
                                )
                            }
                        }
                    )
                }
            }
        }

        item(key = "playback_rebuffer_cushion") {
            var showRebufferDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Resume after buffer",
                description = rebufferCushion.description,
                value = rebufferCushion.shortLabel,
                icon = Icons.Default.Timer,
                onClick = { showRebufferDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showRebufferDialog) {
                SettingsChoiceDialog(
                    title = "Resume after buffer",
                    description = "How many seconds of video ExoPlayer buffers after a stall before resuming playback.",
                    options = RebufferCushion.entries.map { option ->
                        SettingsChoiceOption(
                            value = option,
                            label = option.label,
                            description = option.description
                        )
                    },
                    selectedValue = rebufferCushion,
                    onSelect = { option -> playbackCacheStore.setRebufferCushion(option) },
                    onDismiss = {
                        showRebufferDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_preload_auto_clear") {
            SettingsSwitchRow(
                title = "Auto-clear preload on player exit",
                description = if (autoClearPreloadOnExit) {
                    "On: removes rolling preload chunks automatically when you leave the player"
                } else {
                    "Off: keeps cached chunks until you play another video or tap Clear preload cache"
                },
                checked = autoClearPreloadOnExit,
                onCheckedChange = { enabled -> playbackCacheStore.setAutoClearOnExit(enabled) },
                icon = Icons.Default.DeleteSweep
            )
        }

        item(key = "playback_preload_clear_cache") {
            SettingsRow(
                title = "Clear preload cache",
                description = preloadCacheClearedMessage
                    ?: "Currently using ${formatPreloadStorageBytes(preloadCacheUsedBytes)} in app cache. Tap to free disk preload files immediately.",
                value = if (isClearingPreloadCache) "Clearing…" else formatPreloadStorageBytes(preloadCacheUsedBytes),
                icon = Icons.Default.Delete,
                enabled = !isClearingPreloadCache,
                showChevron = false,
                onClick = onClearPreloadCache
            )
        }

        item(key = "playback_audio_header") {
            SettingsGroupHeader(title = "Audio Playback")
        }

        item(key = "playback_audio_decoder") {
            var showDecoderDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Audio decoder",
                description = audioDecoderMode.description,
                value = audioDecoderMode.shortLabel,
                icon = Icons.Default.Audiotrack,
                onClick = { showDecoderDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showDecoderDialog) {
                SettingsChoiceDialog(
                    title = "Audio decoder",
                    description = "Choose whether ExoPlayer prioritizes hardware decoders or the bundled FFmpeg software decoder.",
                    options = AudioDecoderMode.entries.map { mode ->
                        SettingsChoiceOption(
                            value = mode,
                            label = mode.label,
                            description = mode.description
                        )
                    },
                    selectedValue = audioDecoderMode,
                    onSelect = { mode -> audioStore.setDecoderMode(mode) },
                    onDismiss = {
                        showDecoderDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_audio_passthrough") {
            SettingsSwitchRow(
                title = "Passthrough",
                description = if (passthroughEnabled) {
                    "Sends compressed audio (such as AC-3 and E-AC-3) directly over HDMI when supported by your TV or receiver"
                } else {
                    "Off: decodes audio to PCM on the device for TV speakers or compatibility"
                },
                checked = passthroughEnabled,
                onCheckedChange = { enabled -> audioStore.setPassthroughEnabled(enabled) }
            )
        }

        item(key = "playback_ffmpeg_status") {
            SettingsRow(
                title = "FFmpeg audio decoder extension",
                description = if (ffmpegAvailable) {
                    "FFmpeg decoder extension is included in this build."
                } else {
                    "FFmpeg decoder extension is not bundled in this build."
                },
                trailing = {
                    SettingsStatusChip(
                        label = if (ffmpegAvailable) "Available" else "Not bundled",
                        tone = if (ffmpegAvailable) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
                    )
                }
            )
        }

        item(key = "playback_subtitles_header") {
            SettingsGroupHeader(
                title = "Subtitles (libass)",
                subtitle = "Uses native libass for full ASS/SSA subtitle styling, positioning, karaoke effects, animations, and embedded MKV fonts."
            )
        }

        item(key = "playback_libass_enabled") {
            SettingsSwitchRow(
                title = "Enable libass renderer",
                description = if (libassEnabled) {
                    "On: renders ASS/SSA tracks with libass and embedded fonts"
                } else {
                    "Off: uses Media3's built-in SubtitleView for all tracks"
                },
                checked = libassEnabled,
                onCheckedChange = { enabled -> subtitleStore.setLibassEnabled(enabled) },
                icon = Icons.Default.Subtitles
            )
        }

        if (libassEnabled) {
            item(key = "playback_libass_render_mode") {
                var showRenderDialog by remember { mutableStateOf(false) }
                val rowFocus = remember { FocusRequester() }
                var rowFocused by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                SettingsRow(
                    title = "Render mode",
                    description = libassRenderMode.description,
                    value = libassRenderMode.shortLabel,
                    onClick = { showRenderDialog = true },
                    onFocusStateChange = { rowFocused = it },
                    modifier = Modifier.focusRequester(rowFocus)
                )
                if (showRenderDialog) {
                    SettingsChoiceDialog(
                        title = "libass Render mode",
                        description = "Choose how libass composites styled ASS/SSA tracks over video.",
                        options = LibassRenderMode.entries.map { mode ->
                            SettingsChoiceOption(
                                value = mode,
                                label = mode.label,
                                description = mode.description
                            )
                        },
                        selectedValue = libassRenderMode,
                        onSelect = { mode -> subtitleStore.setRenderMode(mode) },
                        onDismiss = {
                            showRenderDialog = false
                            scope.launch {
                                requestFocusUntilFocused(
                                    focusRequester = rowFocus,
                                    isFocused = { rowFocused },
                                    maxAttempts = 24
                                )
                            }
                        }
                    )
                }
            }
        }

        item(key = "playback_libass_status") {
            SettingsRow(
                title = "libass native subtitle renderer",
                description = if (libassAvailable) {
                    "libass native subtitle renderer is bundled in this build."
                } else {
                    "libass native subtitle renderer is not bundled in this build."
                },
                trailing = {
                    SettingsStatusChip(
                        label = if (libassAvailable) "Available" else "Not bundled",
                        tone = if (libassAvailable) SettingsStatusTone.ACTIVE else SettingsStatusTone.NEUTRAL
                    )
                }
            )
        }

        item(key = "playback_sub_language_header") {
            SettingsGroupHeader(title = "Subtitle Language & Filtering")
        }

        item(key = "playback_sub_preferred_languages") {
            var showLangDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val subLangSummary = when {
                preferredSubLanguages.isNotEmpty() -> {
                    val chain = preferredSubLanguages.joinToString(" → ") { SubtitleLanguageHelper.displayName(it) }
                    val firstLang = SubtitleLanguageHelper.displayName(preferredSubLanguages.first())
                    "Priority: $chain · Auto-selects external $firstLang source when available"
                }
                subtitlesOffByDefault -> "Subtitles stay off by default until you turn them on in the player."
                else -> "Remembers whichever subtitle track you selected last in the player."
            }
            val subLangValue = when {
                preferredSubLanguages.isNotEmpty() ->
                    preferredSubLanguages.joinToString(", ") { SubtitleLanguageHelper.displayName(it) }
                subtitlesOffByDefault -> "Off (Manual)"
                else -> "Remember Last"
            }
            SettingsRow(
                title = "Preferred subtitle language",
                description = subLangSummary,
                value = subLangValue,
                onClick = { showLangDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showLangDialog) {
                SubtitlePreferredLanguagesDialog(
                    preferredSubLanguages = preferredSubLanguages,
                    subtitlesOffByDefault = subtitlesOffByDefault,
                    onSetMode = { rememberLast -> subtitleStore.setPreferredLanguagesMode(rememberLast) },
                    onToggleLanguage = { code -> subtitleStore.togglePreferredLanguage(code) },
                    onClear = { subtitleStore.clearPreferredLanguages() },
                    onDismiss = {
                        showLangDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_only_preferred") {
            SettingsSwitchRow(
                title = "Only show preferred language subtitles",
                description = when {
                    onlyShowPreferredSubtitles && preferredSubLanguages.isNotEmpty() ->
                        "On: hides subtitles in other languages from the player's Subtitles list"
                    onlyShowPreferredSubtitles ->
                        "On: select at least one preferred language above to filter the player's Subtitles list"
                    else ->
                        "Off: shows all available embedded and external subtitle languages in the player"
                },
                checked = onlyShowPreferredSubtitles,
                onCheckedChange = { enabled -> subtitleStore.setOnlyShowPreferredLanguages(enabled) }
            )
        }

        item(key = "playback_sub_style_header") {
            SettingsGroupHeader(
                title = "Subtitle Appearance & Position",
                subtitle = "Customize subtitle size, text color & opacity, background box, edge style, font, and screen position."
            )
        }

        item(key = "playback_sub_live_preview") {
            SubtitleStyleLivePreview(
                styleConfig = subtitleStyleConfig,
                sidebarFocusRequester = sidebarFocusRequester
            )
        }

        item(key = "playback_sub_text_size") {
            var showSizeDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val sizePresets = remember(subtitleStyleConfig.fontSizePercent) {
                val base = listOf(
                    60 to "60% Tiny",
                    75 to "75% Small",
                    90 to "90%",
                    100 to "100% Normal",
                    115 to "115%",
                    125 to "125% Large",
                    140 to "140%",
                    150 to "150% XL",
                    165 to "165%",
                    180 to "180% XXL",
                    200 to "200% Max"
                )
                val merged = if (base.any { it.first == subtitleStyleConfig.fontSizePercent }) {
                    base
                } else {
                    (base + (subtitleStyleConfig.fontSizePercent to "${subtitleStyleConfig.fontSizePercent}%"))
                        .sortedBy { it.first }
                }
                merged.map { (pct, label) -> SettingsChoiceOption(pct, label) }
            }
            SettingsRow(
                title = "Text size",
                description = "Scale factor applied to subtitle captions",
                value = "${subtitleStyleConfig.fontSizePercent}%",
                onClick = { showSizeDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showSizeDialog) {
                SettingsChoiceDialog(
                    title = "Subtitle text size",
                    options = sizePresets,
                    selectedValue = subtitleStyleConfig.fontSizePercent,
                    onSelect = { pct -> subtitleStore.setFontSizePercent(pct) },
                    onDismiss = {
                        showSizeDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_vertical_pos") {
            var showPosDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val posPresets = remember(subtitleStyleConfig.verticalPositionPercent) {
                val base = listOf(
                    2 to "2% Very Low",
                    6 to "6% Bottom (Default)",
                    16 to "16% Raised",
                    28 to "28% Lower Middle",
                    42 to "42% Middle",
                    60 to "60% Upper Middle",
                    74 to "74% Upper"
                )
                val merged = if (base.any { it.first == subtitleStyleConfig.verticalPositionPercent }) {
                    base
                } else {
                    (base + (subtitleStyleConfig.verticalPositionPercent to "${subtitleStyleConfig.verticalPositionPercent}% from bottom"))
                        .sortedBy { it.first }
                }
                merged.map { (pos, label) -> SettingsChoiceOption(pos, label) }
            }
            SettingsRow(
                title = "Vertical position",
                description = "Distance from the bottom of the video frame",
                value = "${subtitleStyleConfig.verticalPositionPercent}% from bottom",
                onClick = { showPosDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showPosDialog) {
                SettingsChoiceDialog(
                    title = "Vertical position",
                    options = posPresets,
                    selectedValue = subtitleStyleConfig.verticalPositionPercent,
                    onSelect = { pos -> subtitleStore.setVerticalPositionPercent(pos) },
                    onDismiss = {
                        showPosDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_text_color") {
            var showTextColorDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Text color",
                value = subtitleStyleConfig.textPreset.label,
                onClick = { showTextColorDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showTextColorDialog) {
                SettingsChoiceDialog(
                    title = "Text color",
                    options = SUBTITLE_TEXT_COLOR_PRESETS.map { preset ->
                        SettingsChoiceOption(preset.id, preset.label)
                    },
                    selectedValue = subtitleStyleConfig.textColorId,
                    onSelect = { id -> subtitleStore.setTextColor(id) },
                    onDismiss = {
                        showTextColorDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_text_opacity") {
            var showTextOpacityDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Text opacity",
                value = "${subtitleStyleConfig.textOpacityPercent}%",
                onClick = { showTextOpacityDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showTextOpacityDialog) {
                SettingsChoiceDialog(
                    title = "Text opacity",
                    options = listOf(50, 75, 90, 100).map { op ->
                        SettingsChoiceOption(op, "$op%")
                    },
                    selectedValue = subtitleStyleConfig.textOpacityPercent,
                    onSelect = { op -> subtitleStore.setTextOpacityPercent(op) },
                    onDismiss = {
                        showTextOpacityDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_bg_color") {
            var showBgColorDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Background color",
                value = if (subtitleStyleConfig.backgroundOpacityPercent == 0) {
                    "Off"
                } else {
                    subtitleStyleConfig.backgroundPreset.label
                },
                onClick = { showBgColorDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showBgColorDialog) {
                SettingsChoiceDialog(
                    title = "Background color",
                    options = SUBTITLE_BG_COLOR_PRESETS.map { preset ->
                        SettingsChoiceOption(preset.id, preset.label)
                    },
                    selectedValue = subtitleStyleConfig.backgroundColorId,
                    onSelect = { id -> subtitleStore.setBackgroundColor(id) },
                    onDismiss = {
                        showBgColorDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_bg_opacity") {
            var showBgOpacityDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Background opacity",
                value = if (subtitleStyleConfig.backgroundOpacityPercent == 0) {
                    "Off (0%)"
                } else {
                    "${subtitleStyleConfig.backgroundOpacityPercent}%"
                },
                onClick = { showBgOpacityDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showBgOpacityDialog) {
                SettingsChoiceDialog(
                    title = "Background opacity",
                    options = listOf(0, 25, 55, 75, 90, 100).map { op ->
                        SettingsChoiceOption(op, if (op == 0) "Off (0%)" else "$op%")
                    },
                    selectedValue = subtitleStyleConfig.backgroundOpacityPercent,
                    onSelect = { op -> subtitleStore.setBackgroundOpacityPercent(op) },
                    onDismiss = {
                        showBgOpacityDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        item(key = "playback_sub_edge_style") {
            var showEdgeStyleDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Edge style",
                value = subtitleStyleConfig.edgeStyle.label,
                onClick = { showEdgeStyleDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier.focusRequester(rowFocus)
            )
            if (showEdgeStyleDialog) {
                SettingsChoiceDialog(
                    title = "Edge style",
                    options = SubtitleEdgeStyle.entries.map { edge ->
                        SettingsChoiceOption(edge, edge.label)
                    },
                    selectedValue = subtitleStyleConfig.edgeStyle,
                    onSelect = { edge -> subtitleStore.setEdgeStyle(edge) },
                    onDismiss = {
                        showEdgeStyleDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        if (subtitleStyleConfig.edgeStyle != SubtitleEdgeStyle.NONE) {
            item(key = "playback_sub_edge_color") {
                var showEdgeColorDialog by remember { mutableStateOf(false) }
                val rowFocus = remember { FocusRequester() }
                var rowFocused by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                SettingsRow(
                    title = "Edge outline color",
                    value = subtitleStyleConfig.edgePreset.label,
                    onClick = { showEdgeColorDialog = true },
                    onFocusStateChange = { rowFocused = it },
                    modifier = Modifier.focusRequester(rowFocus)
                )
                if (showEdgeColorDialog) {
                    SettingsChoiceDialog(
                        title = "Edge outline color",
                        options = SUBTITLE_EDGE_COLOR_PRESETS.map { edgeCol ->
                            SettingsChoiceOption(edgeCol.id, edgeCol.label)
                        },
                        selectedValue = subtitleStyleConfig.edgeColorId,
                        onSelect = { id -> subtitleStore.setEdgeColor(id) },
                        onDismiss = {
                            showEdgeColorDialog = false
                            scope.launch {
                                requestFocusUntilFocused(
                                    focusRequester = rowFocus,
                                    isFocused = { rowFocused },
                                    maxAttempts = 24
                                )
                            }
                        }
                    )
                }
            }
        }

        item(key = "playback_sub_font") {
            var showFontDialog by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }
            var rowFocused by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            SettingsRow(
                title = "Font style",
                value = subtitleStyleConfig.fontOption.label,
                onClick = { showFontDialog = true },
                onFocusStateChange = { rowFocused = it },
                modifier = Modifier
                    .focusRequester(rowFocus)
                    .focusProperties {
                        if (subtitleStyleConfig.isDefault) down = FocusRequester.Cancel
                        if (sidebarFocusRequester != null) left = sidebarFocusRequester
                        right = FocusRequester.Cancel
                    }
            )
            if (showFontDialog) {
                SettingsChoiceDialog(
                    title = "Font style",
                    options = SubtitleFontOption.entries.map { opt ->
                        SettingsChoiceOption(opt, opt.label)
                    },
                    selectedValue = subtitleStyleConfig.fontOption,
                    onSelect = { opt -> subtitleStore.setFontOption(opt) },
                    onDismiss = {
                        showFontDialog = false
                        scope.launch {
                            requestFocusUntilFocused(
                                focusRequester = rowFocus,
                                isFocused = { rowFocused },
                                maxAttempts = 24
                            )
                        }
                    }
                )
            }
        }

        if (!subtitleStyleConfig.isDefault) {
            item(key = "playback_sub_reset_style") {
                val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                SettingsRow(
                    title = "Reset subtitle style",
                    description = "Restore default text size, colors, edge style, font, and position",
                    icon = Icons.Default.Refresh,
                    showChevron = false,
                    onClick = {
                        runCatching { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up) }
                        subtitleStore.resetStyleConfig()
                    },
                    trailing = {
                        SettingsStatusChip(label = "Reset", tone = SettingsStatusTone.WARNING)
                    },
                    modifier = Modifier.focusProperties {
                        down = FocusRequester.Cancel
                        if (sidebarFocusRequester != null) left = sidebarFocusRequester
                        right = FocusRequester.Cancel
                    }
                )
            }
        }
}

@Composable
private fun SubtitleStyleLivePreview(
    styleConfig: SubtitleStyleConfig,
    sidebarFocusRequester: FocusRequester? = null
) {
    var previewFocused by remember { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
    ) {
        val previewHeight = (maxWidth * 0.24f).coerceIn(168.dp, 224.dp)
        val posRatio = (styleConfig.verticalPositionPercent.coerceIn(0, 80) / 100f)
        val previewBottomPad = (previewHeight * posRatio).coerceIn(6.dp, previewHeight - 54.dp)
        val previewFontSp = (16f * (styleConfig.fontSizePercent / 100f)).coerceIn(12f, 30f).sp
        val previewTextColor = styleConfig.textPreset.toComposeColor(styleConfig.textOpacityPercent)
        val previewBgColor = if (styleConfig.backgroundOpacityPercent <= 0) {
            Color.Transparent
        } else {
            styleConfig.backgroundPreset.toComposeColor(styleConfig.backgroundOpacityPercent)
        }
        val previewEdgeColor = styleConfig.edgePreset.toComposeColor(
            styleConfig.textOpacityPercent.coerceAtLeast(65)
        )
        val previewShadow = when (styleConfig.edgeStyle) {
            SubtitleEdgeStyle.NONE -> null
            SubtitleEdgeStyle.OUTLINE -> Shadow(color = previewEdgeColor, offset = Offset(0f, 0f), blurRadius = 4f)
            SubtitleEdgeStyle.DROP_SHADOW -> Shadow(color = previewEdgeColor, offset = Offset(2.5f, 2.5f), blurRadius = 5f)
            SubtitleEdgeStyle.RAISED -> Shadow(color = previewEdgeColor, offset = Offset(-1.5f, -1.5f), blurRadius = 3f)
            SubtitleEdgeStyle.DEPRESSED -> Shadow(color = previewEdgeColor, offset = Offset(1.5f, 1.5f), blurRadius = 3f)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(previewHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0E131D), Color(0xFF1A2233), Color(0xFF0A0D14))
                    )
                )
                .border(
                    width = if (previewFocused) 2.dp else 1.dp,
                    color = if (previewFocused) Color.White else CineBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
                .onFocusChanged { previewFocused = it.hasFocus }
                .focusable()
                .padding(horizontal = 16.dp)
        ) {
            SettingsStatusChip(
                label = "Live Preview · Size ${styleConfig.fontSizePercent}% · Pos ${styleConfig.verticalPositionPercent}%",
                tone = SettingsStatusTone.NEUTRAL,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 10.dp)
            )
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = previewBottomPad, top = 36.dp)
            ) {
                Text(
                    text = "The night is darkest just before the dawn.\nAnd I promise you, the dawn is coming.",
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        color = previewTextColor,
                        fontSize = previewFontSp,
                        fontFamily = styleConfig.fontOption.toComposeFontFamily(),
                        fontWeight = if (styleConfig.fontOption == SubtitleFontOption.BOLD) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Medium
                        },
                        shadow = previewShadow,
                        lineHeight = previewFontSp * 1.28f
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(previewBgColor)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun SubtitlePreferredLanguagesDialog(
    preferredSubLanguages: List<String>,
    subtitlesOffByDefault: Boolean,
    onSetMode: (Boolean) -> Unit,
    onToggleLanguage: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val rememberLastRequester = remember { FocusRequester() }
    val initialRequester = remember { FocusRequester() }
    var initialFocused by remember { mutableStateOf(false) }
    val initialFocusKey = remember {
        val firstPref = preferredSubLanguages.firstOrNull()
        when {
            firstPref != null && SUBTITLE_LANGUAGE_OPTIONS.any { it.code.equals(firstPref, ignoreCase = true) } ->
                "lang_${SUBTITLE_LANGUAGE_OPTIONS.first { it.code.equals(firstPref, ignoreCase = true) }.code}"
            subtitlesOffByDefault -> "mode_off"
            else -> "mode_remember"
        }
    }
    val initialScrollIndex = remember(initialFocusKey) {
        when {
            initialFocusKey == "mode_remember" -> 0
            initialFocusKey == "mode_off" -> 1
            else -> {
                val code = initialFocusKey.removePrefix("lang_")
                val idx = SUBTITLE_LANGUAGE_OPTIONS.indexOfFirst { it.code == code }
                if (idx >= 0) idx + 2 else 0
            }
        }
    }

    LaunchedEffect(Unit) {
        listState.scrollToItem(initialScrollIndex)
        requestFocusUntilFocused(
            focusRequester = initialRequester,
            isFocused = { initialFocused },
            maxAttempts = 16
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(min = 360.dp, max = 540.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(22.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Preferred subtitle languages",
                        color = CineTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap languages in priority order (1st = highest priority).",
                        color = CineTextSecondary,
                        fontSize = 12.5.sp
                    )
                }
                if (preferredSubLanguages.isNotEmpty()) {
                    var clearFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "Clear",
                        color = if (clearFocused) CineOnAccent else CineAccentRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (clearFocused) CineAccentRed else Color.Transparent)
                            .border(
                                width = if (clearFocused) 2.dp else 0.dp,
                                color = if (clearFocused) Color.White else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .onFocusChanged { clearFocused = it.hasFocus }
                            .clickable {
                                onClear()
                                scope.launch {
                                    listState.scrollToItem(0)
                                    withFrameNanos { }
                                    runCatching { rememberLastRequester.requestFocus() }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                item(key = "sub_mode_remember") {
                    SubtitleDialogChoiceRow(
                        label = "Remember Last",
                        description = "Keeps whichever subtitle track you chose last in the player",
                        isSelected = preferredSubLanguages.isEmpty() && !subtitlesOffByDefault,
                        onClick = { onSetMode(true) },
                        modifier = Modifier
                            .focusRequester(rememberLastRequester)
                            .then(
                                if (initialFocusKey == "mode_remember") {
                                    Modifier
                                        .focusRequester(initialRequester)
                                        .onFocusChanged { initialFocused = it.hasFocus }
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
                item(key = "sub_mode_off") {
                    SubtitleDialogChoiceRow(
                        label = "Off (Manual)",
                        description = "Subtitles stay off until you enable them in the player",
                        isSelected = preferredSubLanguages.isEmpty() && subtitlesOffByDefault,
                        onClick = { onSetMode(false) },
                        modifier = if (initialFocusKey == "mode_off") {
                            Modifier
                                .focusRequester(initialRequester)
                                .onFocusChanged { initialFocused = it.hasFocus }
                        } else {
                            Modifier
                        }
                    )
                }
                items(
                    items = SUBTITLE_LANGUAGE_OPTIONS,
                    key = { "sub_lang_${it.code}" }
                ) { langOpt ->
                    val rankIdx = preferredSubLanguages.indexOfFirst { it.equals(langOpt.code, ignoreCase = true) }
                    val isSelected = rankIdx >= 0
                    SubtitleDialogChoiceRow(
                        label = if (isSelected) "${rankIdx + 1}. ${langOpt.label}" else langOpt.label,
                        description = null,
                        isSelected = isSelected,
                        onClick = { onToggleLanguage(langOpt.code) },
                        modifier = if (initialFocusKey == "lang_${langOpt.code}") {
                            Modifier
                                .focusRequester(initialRequester)
                                .onFocusChanged { initialFocused = it.hasFocus }
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtitleDialogChoiceRow(
    label: String,
    description: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .focusProperties {
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .clip(shape)
            .background(
                when {
                    focused -> CineSurfaceMuted
                    isSelected -> CineSurface
                    else -> CineCard
                }
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else if (isSelected) Color.White.copy(alpha = 0.25f) else CineBorder,
                shape = shape
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = CineTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = CineAccentRed,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
