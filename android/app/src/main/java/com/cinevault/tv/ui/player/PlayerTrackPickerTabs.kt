package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioOutputMode
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.ExoTrackOption
import com.cinevault.tv.player.SUBTITLE_OFFSET_STEP_MS
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.formatSubtitleOffsetSeconds
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun AudioTrackPickerTabContent(
    engine: CineVaultExoEngine,
    audioTracks: List<ExoTrackOption>,
    audioListState: LazyListState,
    initialAudioIdx: Int,
    currentDecoderMode: AudioDecoderMode,
    currentOutputMode: AudioOutputMode,
    isSoftwareAudioDecoder: Boolean,
    isFfmpegAudioDecoder: Boolean,
    ffmpegAvailable: Boolean,
    audioTabFocus: FocusRequester,
    firstAudioFocus: FocusRequester,
    initialSelectedAudioFocus: FocusRequester,
    firstOutputFocus: FocusRequester,
    firstDecoderFocus: FocusRequester,
    onSelectOutputMode: (AudioOutputMode) -> Unit,
    onSelectDecoderMode: (AudioDecoderMode) -> Unit,
    onSwitchToSubtitlesTab: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = audioListState,
            contentPadding = PaddingValues(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (isSoftwareAudioDecoder) {
                item(key = "sw_decoder_notice", contentType = "decoder_notice") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CineAccentRed.copy(alpha = 0.18f))
                            .border(1.dp, CineAccentRed.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = CineAccentRed,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isFfmpegAudioDecoder) {
                                "Using FFmpeg software decoder"
                            } else {
                                "Using software audio decoder"
                            },
                            color = CineTextPrimary,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else if (!ffmpegAvailable && currentDecoderMode == AudioDecoderMode.SOFTWARE_FIRST) {
                item(key = "ffmpeg_missing_notice", contentType = "decoder_notice") {
                    Text(
                        text = "FFmpeg decoder not bundled; using device decoder.",
                        color = CineTextSecondary,
                        fontSize = 8.5.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassRowResting)
                            .border(1.dp, GlassRowBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (audioTracks.isEmpty()) {
                item(key = "default_audio_empty", contentType = "track_empty") {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassRowResting)
                            .border(1.dp, GlassRowBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text("Default stream audio", color = CineTextSecondary, fontSize = 10.sp)
                    }
                }
            } else {
                itemsIndexed(
                    items = audioTracks,
                    key = { _, track -> track.id },
                    contentType = { _, _ -> "audio_track" }
                ) { idx, track ->
                    val isLastAudioRow = idx == audioTracks.lastIndex
                    TrackRowItem(
                        title = track.displayName,
                        subtitle = track.detailBadge,
                        isSelected = track.isSelected,
                        isSupported = track.isSupported,
                        onClick = {
                            engine.selectAudioTrack(track)
                            if (!track.isSupported) {
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .then(if (idx == 0) Modifier.focusRequester(firstAudioFocus) else Modifier)
                            .then(if (idx == initialAudioIdx && initialAudioIdx > 0) Modifier.focusRequester(initialSelectedAudioFocus) else Modifier)
                            .focusProperties {
                                if (idx == 0) up = audioTabFocus
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (isLastAudioRow) down = firstOutputFocus
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT
                                ) {
                                    if (event.nativeKeyEvent.repeatCount == 0) {
                                        onSwitchToSubtitlesTab()
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Glass hairline + Output & Decoder selectors pinned cleanly at bottom of Audio tab
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.14f))
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "OUTPUT",
                color = CineTextSecondary,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val outputModes = AudioOutputMode.entries
                outputModes.forEachIndexed { idx, mode ->
                    GlassDrawerChip(
                        text = mode.shortLabel,
                        isSelected = currentOutputMode == mode,
                        onClick = { onSelectOutputMode(mode) },
                        modifier = Modifier
                            .then(if (idx == 0) Modifier.focusRequester(firstOutputFocus) else Modifier)
                            .focusProperties {
                                if (audioTracks.isEmpty()) up = audioTabFocus
                                if (idx == 0) left = FocusRequester.Cancel
                                if (idx == outputModes.lastIndex) right = FocusRequester.Cancel
                                down = firstDecoderFocus
                            }
                            .then(
                                if (idx == 0) {
                                    Modifier.onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT
                                        ) {
                                            if (event.nativeKeyEvent.repeatCount == 0) {
                                                onSwitchToSubtitlesTab()
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "DECODER",
                color = CineTextSecondary,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val decoderModes = AudioDecoderMode.entries
                decoderModes.forEachIndexed { idx, mode ->
                    GlassDrawerChip(
                        text = mode.shortLabel,
                        isSelected = currentDecoderMode == mode,
                        onClick = { onSelectDecoderMode(mode) },
                        modifier = Modifier
                            .then(if (idx == 0) Modifier.focusRequester(firstDecoderFocus) else Modifier)
                            .focusProperties {
                                up = firstOutputFocus
                                if (idx == 0) left = FocusRequester.Cancel
                                if (idx == decoderModes.lastIndex) right = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            }
                            .then(
                                if (idx == 0) {
                                    Modifier.onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT
                                        ) {
                                            if (event.nativeKeyEvent.repeatCount == 0) {
                                                onSwitchToSubtitlesTab()
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SubtitleTrackPickerTabContent(
    engine: CineVaultExoEngine,
    visibleEmbeddedSubtitles: List<ExoTrackOption>,
    sortedExternalSubtitles: List<SubtitleTrackItem>,
    subtitleListState: LazyListState,
    hasSelectedSubtitle: Boolean,
    selectedExternalId: String?,
    subtitleOffsetMs: Long,
    canAutoSync: Boolean,
    isAutoSyncing: Boolean,
    isLoadingExternalSubtitle: Boolean,
    isLoadingExternalSubtitlesList: Boolean,
    preferredSubLanguages: List<String>,
    applyPreferredFilter: Boolean,
    showPreferredChip: Boolean,
    showAllLanguagesOverride: Boolean,
    totalHiddenCount: Int,
    hiddenExternalCount: Int,
    initialSubIsOff: Boolean,
    initialEmbeddedSubId: String?,
    initialExternalSubId: String?,
    subtitlesTabFocus: FocusRequester,
    preferredFilterFocus: FocusRequester,
    timingStripButtonFocus: FocusRequester,
    subtitleSettingsButtonFocus: FocusRequester,
    syncMinusFocus: FocusRequester,
    syncPlusFocus: FocusRequester,
    syncResetFocus: FocusRequester,
    firstSubtitleFocus: FocusRequester,
    initialSelectedSubtitleFocus: FocusRequester,
    onToggleShowAllLanguages: () -> Unit,
    onOpenTimingStrip: () -> Unit,
    onAutoSyncSubtitles: () -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onFocusSubtitlesFirstRow: () -> Unit,
    onSwitchToAudioTab: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top action row: Show All (when filtered) + Live Timing Strip + Subtitle Style
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            if (showPreferredChip) {
                GlassDrawerChip(
                    text = if (showAllLanguagesOverride) "Preferred Only" else "Show All ($totalHiddenCount)",
                    isSelected = showAllLanguagesOverride,
                    onClick = onToggleShowAllLanguages,
                    modifier = Modifier
                        .focusRequester(preferredFilterFocus)
                        .focusProperties {
                            up = subtitlesTabFocus
                            left = FocusRequester.Cancel
                            right = timingStripButtonFocus
                            down = syncMinusFocus
                        }
                )
            }
            GlassDrawerChip(
                text = "Timing",
                icon = Icons.Default.Schedule,
                isSelected = subtitleOffsetMs != 0L,
                onClick = onOpenTimingStrip,
                modifier = Modifier
                    .focusRequester(timingStripButtonFocus)
                    .focusProperties {
                        up = subtitlesTabFocus
                        left = if (showPreferredChip) preferredFilterFocus else FocusRequester.Cancel
                        right = subtitleSettingsButtonFocus
                        down = syncMinusFocus
                    }
            )
            GlassDrawerChip(
                text = "Style",
                icon = Icons.Default.Tune,
                isSelected = false,
                onClick = onOpenSubtitleSettings,
                modifier = Modifier
                    .focusRequester(subtitleSettingsButtonFocus)
                    .focusProperties {
                        up = subtitlesTabFocus
                        left = timingStripButtonFocus
                        right = FocusRequester.Cancel
                        down = syncMinusFocus
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                        ) {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                onSwitchToAudioTab()
                            }
                            true
                        } else {
                            false
                        }
                    }
            )
        }

        // Subtitle Sync row (-30.0s to +30.0s in 0.5s steps + optional 1-click Auto-Sync)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(GlassRowResting)
                .border(1.dp, GlassRowBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            if (canAutoSync) {
                GlassDrawerChip(
                    text = if (isAutoSyncing) "Syncing…" else "Auto",
                    icon = Icons.Default.AutoFixHigh,
                    isSelected = isAutoSyncing,
                    horizontalPadding = 7.dp,
                    verticalPadding = 5.dp,
                    onClick = { if (!isAutoSyncing) onAutoSyncSubtitles() },
                    modifier = Modifier
                        .focusProperties {
                            up = if (showPreferredChip) preferredFilterFocus else timingStripButtonFocus
                            left = FocusRequester.Cancel
                            right = syncMinusFocus
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                onFocusSubtitlesFirstRow()
                                true
                            } else {
                                false
                            }
                        }
                )
            } else {
                Text(
                    text = "Sync",
                    color = CineTextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                GlassDrawerChip(
                    text = "-0.5s",
                    isSelected = false,
                    horizontalPadding = 8.dp,
                    verticalPadding = 5.dp,
                    onClick = { engine.adjustSubtitleOffsetMs(-SUBTITLE_OFFSET_STEP_MS) },
                    modifier = Modifier
                        .focusRequester(syncMinusFocus)
                        .focusProperties {
                            up = timingStripButtonFocus
                            if (!canAutoSync) left = FocusRequester.Cancel
                            right = syncPlusFocus
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                onFocusSubtitlesFirstRow()
                                true
                            } else {
                                false
                            }
                        }
                )
                Text(
                    text = formatSubtitleOffsetSeconds(subtitleOffsetMs),
                    color = if (subtitleOffsetMs != 0L) CineAccentRed else CineTextPrimary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = 42.dp)
                )
                GlassDrawerChip(
                    text = "+0.5s",
                    isSelected = false,
                    horizontalPadding = 8.dp,
                    verticalPadding = 5.dp,
                    onClick = { engine.adjustSubtitleOffsetMs(SUBTITLE_OFFSET_STEP_MS) },
                    modifier = Modifier
                        .focusRequester(syncPlusFocus)
                        .focusProperties {
                            up = subtitleSettingsButtonFocus
                            left = syncMinusFocus
                            right = syncResetFocus
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                onFocusSubtitlesFirstRow()
                                true
                            } else {
                                false
                            }
                        }
                )
                GlassDrawerChip(
                    text = "Reset",
                    isSelected = false,
                    horizontalPadding = 8.dp,
                    verticalPadding = 5.dp,
                    onClick = { engine.resetSubtitleOffset() },
                    modifier = Modifier
                        .focusRequester(syncResetFocus)
                        .focusProperties {
                            up = subtitleSettingsButtonFocus
                            left = syncPlusFocus
                            right = FocusRequester.Cancel
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.nativeKeyEvent.keyCode) {
                                AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                    onFocusSubtitlesFirstRow()
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    if (event.nativeKeyEvent.repeatCount == 0) {
                                        onSwitchToAudioTab()
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                )
            }
        }

        val hasAnySubtitleRows = visibleEmbeddedSubtitles.isNotEmpty() || sortedExternalSubtitles.isNotEmpty()
        LazyColumn(
            state = subtitleListState,
            contentPadding = PaddingValues(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            item(key = "sub_off", contentType = "subtitle_track") {
                TrackRowItem(
                    title = "Off",
                    subtitle = "Disable subtitles",
                    isSelected = !hasSelectedSubtitle,
                    onClick = { engine.selectSubtitleTrack(null) },
                    modifier = Modifier
                        .focusRequester(firstSubtitleFocus)
                        .focusProperties {
                            up = syncMinusFocus
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            if (!hasAnySubtitleRows) down = FocusRequester.Cancel
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                            ) {
                                if (event.nativeKeyEvent.repeatCount == 0) {
                                    onSwitchToAudioTab()
                                }
                                true
                            } else {
                                false
                            }
                        }
                )
            }

            if (visibleEmbeddedSubtitles.isNotEmpty()) {
                item(key = "embedded_sub_header", contentType = "track_section_header") {
                    Text(
                        text = "EMBEDDED",
                        color = CineTextSecondary,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(top = 5.dp, bottom = 1.dp)
                    )
                }
                itemsIndexed(
                    items = visibleEmbeddedSubtitles,
                    key = { _, track -> track.id },
                    contentType = { _, _ -> "embedded_subtitle_track" }
                ) { idx, track ->
                    val isSelectedEmbedded = track.isSelected && selectedExternalId == null
                    val isLastSubtitleRow = idx == visibleEmbeddedSubtitles.lastIndex && sortedExternalSubtitles.isEmpty()
                    TrackRowItem(
                        title = track.displayName,
                        subtitle = track.detailBadge,
                        isSelected = isSelectedEmbedded,
                        onClick = { engine.selectSubtitleTrack(track) },
                        modifier = Modifier
                            .then(
                                if (!initialSubIsOff && track.id == initialEmbeddedSubId) {
                                    Modifier.focusRequester(initialSelectedSubtitleFocus)
                                } else {
                                    Modifier
                                }
                            )
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (isLastSubtitleRow) down = FocusRequester.Cancel
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                                ) {
                                    if (event.nativeKeyEvent.repeatCount == 0) {
                                        onSwitchToAudioTab()
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
            }

            item(key = "addon_sub_header", contentType = "track_section_header") {
                Text(
                    text = "EXTERNAL ADDONS",
                    color = CineTextSecondary,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 1.dp)
                )
            }

            if (isLoadingExternalSubtitlesList && sortedExternalSubtitles.isEmpty()) {
                item(key = "addon_sub_loading", contentType = "track_empty") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassRowResting)
                            .border(1.dp, GlassRowBorder, RoundedCornerShape(8.dp))
                            .padding(9.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CineAccentRed,
                            strokeWidth = 1.5.dp,
                            modifier = Modifier.size(12.dp)
                        )
                        Text("Searching subtitle addons…", color = CineTextSecondary, fontSize = 8.5.sp)
                    }
                }
            } else if (sortedExternalSubtitles.isEmpty()) {
                item(key = "addon_sub_empty", contentType = "track_empty") {
                    Text(
                        text = if (applyPreferredFilter && hiddenExternalCount > 0) {
                            "$hiddenExternalCount subtitle(s) hidden by preferred language filter."
                        } else {
                            "No external subtitles found for this title."
                        },
                        color = CineTextSecondary,
                        fontSize = 8.5.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassRowResting)
                            .border(1.dp, GlassRowBorder, RoundedCornerShape(8.dp))
                            .padding(9.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = sortedExternalSubtitles,
                    key = { idx, sub -> "ext-$idx-${sub.id}" },
                    contentType = { _, _ -> "external_subtitle_track" }
                ) { idx, sub ->
                    val isSelectedExt = selectedExternalId == sub.id
                    val isPreferred = preferredSubLanguages.isNotEmpty() &&
                        SubtitleLanguageHelper.preferredRank(sub.language, preferredSubLanguages) < preferredSubLanguages.size
                    val detailParts = buildList {
                        if (isPreferred) add("Preferred")
                        sub.label?.takeIf { it.isNotBlank() }?.let { add(it) }
                        add(sub.addonName)
                    }
                    val isLastExternalRow = idx == sortedExternalSubtitles.lastIndex
                    TrackRowItem(
                        title = SubtitleLanguageHelper.displayName(sub.language),
                        subtitle = detailParts.joinToString(" · "),
                        isSelected = isSelectedExt,
                        isExternal = true,
                        isLoading = isSelectedExt && isLoadingExternalSubtitle,
                        onClick = { engine.loadExternalSubtitle(sub) },
                        modifier = Modifier
                            .then(
                                if (!initialSubIsOff && sub.id == initialExternalSubId) {
                                    Modifier.focusRequester(initialSelectedSubtitleFocus)
                                } else {
                                    Modifier
                                }
                            )
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (isLastExternalRow) down = FocusRequester.Cancel
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                                ) {
                                    if (event.nativeKeyEvent.repeatCount == 0) {
                                        onSwitchToAudioTab()
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
            }
        }
    }
}
