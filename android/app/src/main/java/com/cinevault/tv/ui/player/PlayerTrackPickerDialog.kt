package com.cinevault.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_STYLE_PRESETS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineError
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun AudioSubtitleSwitcherDialog(
    engine: CineVaultExoEngine,
    initialTab: Int = 0,
    currentDecoderMode: AudioDecoderMode,
    subtitleSettings: SubtitleSettingsStore,
    subtitleStyleConfig: SubtitleStyleConfig,
    preferredSubLanguages: List<String> = emptyList(),
    subtitlesOffByDefault: Boolean = false,
    onlyShowPreferredSubtitles: Boolean = false,
    isLoadingExternalSubtitlesList: Boolean = false,
    onRefreshExternalSubtitles: (() -> Unit)? = null,
    onSelectDecoderMode: (AudioDecoderMode) -> Unit,
    onDismiss: () -> Unit
) {
    val audioTracks by engine.audioTracks.collectAsState()
    val subtitleTracks by engine.subtitleTracks.collectAsState()
    val externalSubtitles by engine.externalSubtitles.collectAsState()
    val hasSelectedSubtitle by engine.hasSelectedSubtitle.collectAsState()
    val selectedExternalId by engine.selectedExternalSubtitleId.collectAsState()
    val isLoadingExternalSubtitle by engine.isLoadingExternalSubtitle.collectAsState()
    val isSoftwareAudioDecoder by engine.isSoftwareAudioDecoder.collectAsState()
    val isFfmpegAudioDecoder by engine.isFfmpegAudioDecoder.collectAsState()
    val ffmpegAvailable = remember { isFfmpegExtensionAvailable() }

    var showAllLanguagesOverride by remember { mutableStateOf(false) }
    var showSubtitleSettings by remember { mutableStateOf(false) }
    var shouldRestoreSettingsButtonFocus by remember { mutableStateOf(false) }

    val isPreferredFilterEnabled = onlyShowPreferredSubtitles && preferredSubLanguages.isNotEmpty()
    val applyPreferredFilter = isPreferredFilterEnabled && !showAllLanguagesOverride

    val visibleEmbeddedSubtitles = remember(subtitleTracks, preferredSubLanguages, applyPreferredFilter) {
        val sorted = if (preferredSubLanguages.isEmpty()) {
            subtitleTracks
        } else {
            subtitleTracks.sortedBy { track ->
                val lang = track.languageCode?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                    ?: track.languageName
                SubtitleLanguageHelper.preferredRank(lang, preferredSubLanguages)
            }
        }
        if (applyPreferredFilter) {
            sorted.filter { track ->
                val lang = track.languageCode?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                    ?: track.languageName
                SubtitleLanguageHelper.matchesPreferred(lang, preferredSubLanguages)
            }
        } else {
            sorted
        }
    }

    val sortedExternalSubtitles = remember(externalSubtitles, preferredSubLanguages, applyPreferredFilter) {
        val sorted = if (preferredSubLanguages.isEmpty()) {
            externalSubtitles
        } else {
            externalSubtitles.sortedBy { sub ->
                SubtitleLanguageHelper.preferredRank(sub.language, preferredSubLanguages)
            }
        }
        if (applyPreferredFilter) {
            sorted.filter { sub ->
                SubtitleLanguageHelper.matchesPreferred(sub.language, preferredSubLanguages)
            }
        } else {
            sorted
        }
    }

    val hiddenEmbeddedCount = (subtitleTracks.size - visibleEmbeddedSubtitles.size).coerceAtLeast(0)
    val hiddenExternalCount = (externalSubtitles.size - sortedExternalSubtitles.size).coerceAtLeast(0)
    val totalHiddenCount = hiddenEmbeddedCount + hiddenExternalCount

    val audioListState = rememberLazyListState()
    val subtitleListState = rememberLazyListState()
    val doneFocus = remember { FocusRequester() }
    val selectedAudioFocus = remember { FocusRequester() }
    val selectedSubtitleFocus = remember { FocusRequester() }
    val subtitleSettingsButtonFocus = remember { FocusRequester() }

    fun closeSubtitleSettings() {
        shouldRestoreSettingsButtonFocus = true
        showSubtitleSettings = false
    }

    val selectedAudioIdx = remember(audioTracks) {
        if (audioTracks.isEmpty()) -1
        else audioTracks.indexOfFirst { it.isSelected }.let { if (it >= 0) it else 0 }
    }
    val hasAudioNotice = isSoftwareAudioDecoder ||
        (!ffmpegAvailable && currentDecoderMode == AudioDecoderMode.SOFTWARE_FIRST)
    val selectedAudioScrollIndex = remember(selectedAudioIdx, hasAudioNotice) {
        if (selectedAudioIdx < 0) 0 else selectedAudioIdx + if (hasAudioNotice) 1 else 0
    }

    val selectedEmbeddedSubIdx = remember(visibleEmbeddedSubtitles, hasSelectedSubtitle, selectedExternalId) {
        if (!hasSelectedSubtitle || selectedExternalId != null) -1
        else visibleEmbeddedSubtitles.indexOfFirst { it.isSelected }
    }
    val selectedExternalSubIdx = remember(sortedExternalSubtitles, hasSelectedSubtitle, selectedExternalId) {
        if (!hasSelectedSubtitle || selectedExternalId == null) -1
        else sortedExternalSubtitles.indexOfFirst { it.id == selectedExternalId }
    }
    val targetSubIsOff = selectedEmbeddedSubIdx < 0 && selectedExternalSubIdx < 0
    val selectedSubtitleScrollIndex = remember(
        targetSubIsOff,
        selectedEmbeddedSubIdx,
        selectedExternalSubIdx,
        visibleEmbeddedSubtitles.size
    ) {
        when {
            targetSubIsOff -> 0
            selectedEmbeddedSubIdx >= 0 -> 2 + selectedEmbeddedSubIdx // 0: Off, 1: EMBEDDED header
            selectedExternalSubIdx >= 0 -> {
                val embeddedItemsCount = if (visibleEmbeddedSubtitles.isNotEmpty()) {
                    1 + visibleEmbeddedSubtitles.size
                } else {
                    0
                }
                // 0: Off, embeddedItemsCount, +1: EXTERNAL ADDONS header
                1 + embeddedItemsCount + 1 + selectedExternalSubIdx
            }
            else -> 0
        }
    }

    LaunchedEffect(Unit) {
        if (initialTab == 1 && selectedAudioIdx >= 0) {
            audioListState.scrollToItem(selectedAudioScrollIndex)
            withFrameNanos { }
            val focused = runCatching {
                selectedAudioFocus.requestFocus()
                true
            }.getOrDefault(false)
            if (!focused) {
                subtitleListState.scrollToItem(selectedSubtitleScrollIndex)
                withFrameNanos { }
                if (!runCatching { selectedSubtitleFocus.requestFocus(); true }.getOrDefault(false)) {
                    runCatching { doneFocus.requestFocus() }
                }
            }
        } else {
            subtitleListState.scrollToItem(selectedSubtitleScrollIndex)
            withFrameNanos { }
            val focused = runCatching {
                selectedSubtitleFocus.requestFocus()
                true
            }.getOrDefault(false)
            if (!focused) {
                if (selectedAudioIdx >= 0) {
                    audioListState.scrollToItem(selectedAudioScrollIndex)
                    withFrameNanos { }
                }
                if (!runCatching { selectedAudioFocus.requestFocus(); true }.getOrDefault(false)) {
                    runCatching { doneFocus.requestFocus() }
                }
            }
        }
    }

    LaunchedEffect(showSubtitleSettings) {
        if (!showSubtitleSettings && shouldRestoreSettingsButtonFocus) {
            shouldRestoreSettingsButtonFocus = false
            withFrameNanos { }
            runCatching { subtitleSettingsButtonFocus.requestFocus() }
        }
    }

    BackHandler {
        if (showSubtitleSettings) {
            closeSubtitleSettings()
        } else {
            onDismiss()
        }
    }

    BoxWithConstraints(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (showSubtitleSettings) 0.36f else 0.48f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        val isCompact = maxWidth < 760.dp || maxHeight < 500.dp
        val hPad = (maxWidth * 0.045f).coerceIn(20.dp, 52.dp)
        val topPad = if (isCompact) 14.dp else 20.dp
        val bottomPad = (maxHeight * 0.05f).coerceIn(22.dp, 36.dp)
        val maxPanelHeight = if (showSubtitleSettings) {
            (maxHeight * 0.84f).coerceIn(360.dp, 620.dp)
        } else {
            (maxHeight * 0.80f).coerceIn(320.dp, 560.dp)
        }
        val columnSpacing = if (isCompact) 14.dp else 24.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(maxPanelHeight)
                .background(Color(if (showSubtitleSettings) 0xE6141416 else 0xF2141416))
                .border(1.dp, Color.White.copy(alpha = 0.14f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(
                    start = hPad,
                    end = hPad,
                    top = topPad,
                    bottom = bottomPad
                )
        ) {
            if (showSubtitleSettings) {
                SubtitleSettingsPanel(
                    subtitleSettings = subtitleSettings,
                    subtitleStyleConfig = subtitleStyleConfig,
                    isCompact = isCompact,
                    onBack = { closeSubtitleSettings() },
                    onDone = onDismiss
                )
            } else {
            // Header row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Audio & Subtitles",
                    color = CineTextPrimary,
                    fontSize = if (isCompact) 16.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isPreferredFilterEnabled && (totalHiddenCount > 0 || showAllLanguagesOverride)) {
                        CineChip(
                            text = if (showAllLanguagesOverride) "Preferred Only" else "Show All ($totalHiddenCount)",
                            isSelected = showAllLanguagesOverride,
                            onClick = { showAllLanguagesOverride = !showAllLanguagesOverride }
                        )
                    }
                    if (onRefreshExternalSubtitles != null) {
                        CineTVIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "Refresh external subtitles",
                            size = 36.dp,
                            onClick = onRefreshExternalSubtitles
                        )
                    }
                    CineTVButton(
                        text = "Done",
                        isPrimary = true,
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(doneFocus)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 12.dp))

            // Two-column body: Audio (left) | Subtitles (right), flexibly sized so Subtitle Styling is never clipped
            Row(
                horizontalArrangement = Arrangement.spacedBy(columnSpacing),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Column 1: Audio
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "AUDIO",
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    LazyColumn(
                        state = audioListState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .focusRestorer()
                    ) {
                        if (isSoftwareAudioDecoder) {
                            item(key = "sw_decoder_notice", contentType = "decoder_notice") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CineAccentRed.copy(alpha = 0.14f))
                                        .border(1.dp, CineAccentRed.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = CineAccentRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isFfmpegAudioDecoder) {
                                            "Using FFmpeg software decoder"
                                        } else {
                                            "Using software audio decoder"
                                        },
                                        color = CineTextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } else if (!ffmpegAvailable && currentDecoderMode == AudioDecoderMode.SOFTWARE_FIRST) {
                            item(key = "ffmpeg_missing_notice", contentType = "decoder_notice") {
                                Text(
                                    text = "FFmpeg decoder not bundled; using device decoder.",
                                    color = CineTextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CineCard)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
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
                                        .background(CineCard)
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Text("Default stream audio", color = CineTextSecondary, fontSize = 14.sp)
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = audioTracks,
                                key = { _, track -> track.id },
                                contentType = { _, _ -> "audio_track" }
                            ) { idx, track ->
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
                                    modifier = if (idx == selectedAudioIdx) {
                                        Modifier.focusRequester(selectedAudioFocus)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }

                        item(key = "audio_decoder_mode_section", contentType = "decoder_mode_section") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                Text(
                                    text = "DECODER",
                                    color = CineTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AudioDecoderMode.entries.forEach { mode ->
                                        CineChip(
                                            text = mode.shortLabel,
                                            isSelected = currentDecoderMode == mode,
                                            onClick = { onSelectDecoderMode(mode) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Subtle column divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.12f))
                )

                // Column 2: Subtitles
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    val totalSubCount = visibleEmbeddedSubtitles.size + sortedExternalSubtitles.size
                    Text(
                        text = if (totalSubCount > 0) "SUBTITLES ($totalSubCount)" else "SUBTITLES",
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    LazyColumn(
                        state = subtitleListState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .focusRestorer()
                    ) {
                        item(key = "sub_off", contentType = "subtitle_track") {
                            TrackRowItem(
                                title = "Off",
                                subtitle = "Disable subtitles",
                                isSelected = !hasSelectedSubtitle,
                                onClick = { engine.selectSubtitleTrack(null) },
                                modifier = if (targetSubIsOff) {
                                    Modifier.focusRequester(selectedSubtitleFocus)
                                } else {
                                    Modifier
                                }
                            )
                        }

                        if (visibleEmbeddedSubtitles.isNotEmpty()) {
                            item(key = "embedded_sub_header", contentType = "track_section_header") {
                                Text(
                                    text = "EMBEDDED",
                                    color = CineTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            itemsIndexed(
                                items = visibleEmbeddedSubtitles,
                                key = { _, track -> track.id },
                                contentType = { _, _ -> "subtitle_track" }
                            ) { idx, track ->
                                TrackRowItem(
                                    title = track.displayName,
                                    subtitle = track.detailBadge,
                                    isSelected = track.isSelected,
                                    onClick = { engine.selectSubtitleTrack(track) },
                                    modifier = if (idx == selectedEmbeddedSubIdx) {
                                        Modifier.focusRequester(selectedSubtitleFocus)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }

                        item(key = "addon_sub_header", contentType = "track_section_header") {
                            Text(
                                text = "EXTERNAL ADDONS",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }

                        if (isLoadingExternalSubtitlesList && sortedExternalSubtitles.isEmpty()) {
                            item(key = "addon_sub_loading", contentType = "track_empty") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CineCard)
                                        .padding(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = CineAccentRed,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text("Searching subtitle addons…", color = CineTextSecondary, fontSize = 12.sp)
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
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CineCard)
                                        .padding(12.dp)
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
                                TrackRowItem(
                                    title = SubtitleLanguageHelper.displayName(sub.language),
                                    subtitle = detailParts.joinToString(" · "),
                                    isSelected = isSelectedExt,
                                    isExternal = true,
                                    isLoading = isSelectedExt && isLoadingExternalSubtitle,
                                    onClick = { engine.loadExternalSubtitle(sub) },
                                    modifier = if (idx == selectedExternalSubIdx) {
                                        Modifier.focusRequester(selectedSubtitleFocus)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Horizontal divider above Subtitle Styling section
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.16f))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Dedicated Subtitle Settings launcher bar (opens full multi-row settings view)
            val previewFontSp = (14f * (subtitleStyleConfig.fontSizePercent / 100f)).coerceIn(12f, 20f).sp
            val previewTextColor = subtitleStyleConfig.textPreset.toComposeColor(subtitleStyleConfig.textOpacityPercent)
            val previewBgColor = if (subtitleStyleConfig.backgroundOpacityPercent <= 0) {
                Color.Transparent
            } else {
                subtitleStyleConfig.backgroundPreset.toComposeColor(subtitleStyleConfig.backgroundOpacityPercent)
            }
            val previewWindowColor = if (subtitleStyleConfig.windowOpacityPercent <= 0) {
                Color.Transparent
            } else {
                subtitleStyleConfig.windowPreset.toComposeColor(subtitleStyleConfig.windowOpacityPercent)
            }
            val previewEdgeColor = subtitleStyleConfig.edgePreset.toComposeColor(
                subtitleStyleConfig.textOpacityPercent.coerceAtLeast(85)
            )
            val previewShadow = when (subtitleStyleConfig.edgeStyle) {
                SubtitleEdgeStyle.NONE -> null
                SubtitleEdgeStyle.OUTLINE -> Shadow(color = previewEdgeColor, offset = Offset(0f, 0f), blurRadius = 5f)
                SubtitleEdgeStyle.DROP_SHADOW -> Shadow(color = previewEdgeColor, offset = Offset(2.5f, 2.5f), blurRadius = 5f)
                SubtitleEdgeStyle.RAISED -> Shadow(color = previewEdgeColor, offset = Offset(-1.5f, -1.5f), blurRadius = 3f)
                SubtitleEdgeStyle.DEPRESSED -> Shadow(color = previewEdgeColor, offset = Offset(1.5f, 1.5f), blurRadius = 3f)
            }
            val styleSummary = "${subtitleStyleConfig.fontSizePercent}% · ${subtitleStyleConfig.textPreset.label} · " +
                "${if (subtitleStyleConfig.backgroundOpacityPercent == 0) "No BG" else "BG ${subtitleStyleConfig.backgroundOpacityPercent}%"} · " +
                "${subtitleStyleConfig.edgeStyle.label} · ${subtitleStyleConfig.fontOption.label}"

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    CineTVButton(
                        text = "Subtitle Settings",
                        icon = Icons.Default.Tune,
                        onClick = { showSubtitleSettings = true },
                        modifier = Modifier.focusRequester(subtitleSettingsButtonFocus)
                    )
                    Text(
                        text = styleSummary,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(CineSurfaceElevated)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(previewWindowColor)
                            .padding(
                                horizontal = if (subtitleStyleConfig.windowOpacityPercent > 0) 6.dp else 0.dp,
                                vertical = if (subtitleStyleConfig.windowOpacityPercent > 0) 2.dp else 0.dp
                            )
                    ) {
                        Text(
                            text = "Sample Subtitle",
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = previewTextColor,
                                fontSize = previewFontSp,
                                fontFamily = subtitleStyleConfig.fontOption.toComposeFontFamily(),
                                fontWeight = if (subtitleStyleConfig.fontOption == SubtitleFontOption.BOLD) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.SemiBold
                                },
                                shadow = previewShadow
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(previewBgColor)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun SubtitleSettingsPanel(
    subtitleSettings: SubtitleSettingsStore,
    subtitleStyleConfig: SubtitleStyleConfig,
    isCompact: Boolean,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val backButtonFocus = remember { FocusRequester() }
    val settingsListState = rememberLazyListState()

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { backButtonFocus.requestFocus() }
    }

    val previewFontSp = (16f * (subtitleStyleConfig.fontSizePercent / 100f)).coerceIn(12f, 30f).sp
    val previewTextColor = subtitleStyleConfig.textPreset.toComposeColor(subtitleStyleConfig.textOpacityPercent)
    val previewBgColor = if (subtitleStyleConfig.backgroundOpacityPercent <= 0) {
        Color.Transparent
    } else {
        subtitleStyleConfig.backgroundPreset.toComposeColor(subtitleStyleConfig.backgroundOpacityPercent)
    }
    val previewWindowColor = if (subtitleStyleConfig.windowOpacityPercent <= 0) {
        Color.Transparent
    } else {
        subtitleStyleConfig.windowPreset.toComposeColor(subtitleStyleConfig.windowOpacityPercent)
    }
    val previewEdgeColor = subtitleStyleConfig.edgePreset.toComposeColor(
        subtitleStyleConfig.textOpacityPercent.coerceAtLeast(85)
    )
    val previewShadow = when (subtitleStyleConfig.edgeStyle) {
        SubtitleEdgeStyle.NONE -> null
        SubtitleEdgeStyle.OUTLINE -> Shadow(color = previewEdgeColor, offset = Offset(0f, 0f), blurRadius = 5f)
        SubtitleEdgeStyle.DROP_SHADOW -> Shadow(color = previewEdgeColor, offset = Offset(2.5f, 2.5f), blurRadius = 5f)
        SubtitleEdgeStyle.RAISED -> Shadow(color = previewEdgeColor, offset = Offset(-1.5f, -1.5f), blurRadius = 3f)
        SubtitleEdgeStyle.DEPRESSED -> Shadow(color = previewEdgeColor, offset = Offset(1.5f, 1.5f), blurRadius = 3f)
    }
    val previewSidePad = (subtitleStyleConfig.horizontalMarginDp / 3f).coerceIn(4f, 40f).dp

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Header row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CineTVIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Audio & Subtitles",
                    size = 38.dp,
                    onClick = onBack,
                    modifier = Modifier.focusRequester(backButtonFocus)
                )
                Column {
                    Text(
                        text = "Subtitle Settings",
                        color = CineTextPrimary,
                        fontSize = if (isCompact) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Changes preview live on video",
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!subtitleStyleConfig.isDefault) {
                    CineTVButton(
                        text = "Reset",
                        isPrimary = false,
                        onClick = { subtitleSettings.resetStyleConfig() }
                    )
                }
                CineTVButton(
                    text = "Done",
                    isPrimary = true,
                    onClick = onDone
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 12.dp))

        // Live preview banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 74.dp else 92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A2230),
                            Color(0xFF28202C),
                            Color(0xFF14151A)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                .padding(horizontal = previewSidePad, vertical = 10.dp)
        ) {
            Text(
                text = "Pos ${subtitleStyleConfig.verticalPositionPercent}% · Margin ${subtitleStyleConfig.horizontalMarginDp}dp",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(6.dp))
                    .background(previewWindowColor)
                    .padding(
                        horizontal = if (subtitleStyleConfig.windowOpacityPercent > 0) 10.dp else 0.dp,
                        vertical = if (subtitleStyleConfig.windowOpacityPercent > 0) 4.dp else 0.dp
                    )
            ) {
                Text(
                    text = if (subtitleStyleConfig.useEmbeddedStyles) {
                        "Embedded styling enabled (when provided)"
                    } else {
                        "The quick brown fox jumps over the lazy dog."
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = previewTextColor,
                        fontSize = previewFontSp,
                        fontFamily = subtitleStyleConfig.fontOption.toComposeFontFamily(),
                        fontWeight = if (subtitleStyleConfig.fontOption == SubtitleFontOption.BOLD) {
                            FontWeight.Bold
                        } else {
                            FontWeight.SemiBold
                        },
                        shadow = previewShadow
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(previewBgColor)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 12.dp))

        // Multi-row customization list (each setting in its own labeled section)
        LazyColumn(
            state = settingsListState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .focusRestorer()
        ) {
            item(key = "presets") {
                val activePresetId = SUBTITLE_STYLE_PRESETS.firstOrNull { it.config == subtitleStyleConfig }?.id
                SubtitleSettingRow(
                    title = "PRESETS",
                    value = SUBTITLE_STYLE_PRESETS.firstOrNull { it.id == activePresetId }?.label ?: "Custom"
                ) {
                    SUBTITLE_STYLE_PRESETS.forEach { preset ->
                        CineChip(
                            text = preset.label,
                            isSelected = activePresetId == preset.id,
                            onClick = { subtitleSettings.applyStyleConfig(preset.config) }
                        )
                    }
                }
            }

            item(key = "font_size") {
                SubtitleSettingRow(
                    title = "TEXT SIZE",
                    value = "${subtitleStyleConfig.fontSizePercent}%"
                ) {
                    CineChip(
                        text = "−",
                        isSelected = false,
                        onClick = { subtitleSettings.setFontSizePercent(subtitleStyleConfig.fontSizePercent - 10) }
                    )
                    listOf(75, 100, 125, 150, 175, 200).forEach { size ->
                        CineChip(
                            text = "$size%",
                            isSelected = subtitleStyleConfig.fontSizePercent == size,
                            onClick = { subtitleSettings.setFontSizePercent(size) }
                        )
                    }
                    CineChip(
                        text = "+",
                        isSelected = false,
                        onClick = { subtitleSettings.setFontSizePercent(subtitleStyleConfig.fontSizePercent + 10) }
                    )
                }
            }

            item(key = "vertical_position") {
                SubtitleSettingRow(
                    title = "VERTICAL POSITION",
                    value = "${subtitleStyleConfig.verticalPositionPercent}% from bottom"
                ) {
                    CineChip(
                        text = "Down −",
                        isSelected = false,
                        onClick = { subtitleSettings.setVerticalPositionPercent(subtitleStyleConfig.verticalPositionPercent - 4) }
                    )
                    listOf(
                        0 to "Low (0%)",
                        6 to "Default (6%)",
                        18 to "18%",
                        32 to "32%",
                        42 to "Mid (42%)",
                        60 to "60%",
                        74 to "Top (74%)"
                    ).forEach { (pos, label) ->
                        CineChip(
                            text = label,
                            isSelected = subtitleStyleConfig.verticalPositionPercent == pos,
                            onClick = { subtitleSettings.setVerticalPositionPercent(pos) }
                        )
                    }
                    CineChip(
                        text = "Up +",
                        isSelected = false,
                        onClick = { subtitleSettings.setVerticalPositionPercent(subtitleStyleConfig.verticalPositionPercent + 4) }
                    )
                }
            }

            item(key = "horizontal_margin") {
                SubtitleSettingRow(
                    title = "HORIZONTAL MARGIN",
                    value = "${subtitleStyleConfig.horizontalMarginDp}dp"
                ) {
                    listOf(
                        12 to "Narrow",
                        32 to "Default",
                        64 to "Wide",
                        96 to "Theater"
                    ).forEach { (dp, label) ->
                        CineChip(
                            text = "$label (${dp}dp)",
                            isSelected = subtitleStyleConfig.horizontalMarginDp == dp,
                            onClick = { subtitleSettings.setHorizontalMarginDp(dp) }
                        )
                    }
                }
            }

            item(key = "text_color") {
                SubtitleSettingRow(
                    title = "TEXT COLOR",
                    value = subtitleStyleConfig.textPreset.label
                ) {
                    SUBTITLE_TEXT_COLOR_PRESETS.forEach { preset ->
                        SubtitleColorChip(
                            label = preset.label,
                            swatchColor = preset.toComposeColor(100),
                            isSelected = subtitleStyleConfig.textColorId == preset.id,
                            onClick = { subtitleSettings.setTextColor(preset.id) }
                        )
                    }
                }
            }

            item(key = "text_opacity") {
                SubtitleSettingRow(
                    title = "TEXT OPACITY",
                    value = "${subtitleStyleConfig.textOpacityPercent}%"
                ) {
                    listOf(50, 75, 85, 100).forEach { op ->
                        CineChip(
                            text = "$op%",
                            isSelected = subtitleStyleConfig.textOpacityPercent == op,
                            onClick = { subtitleSettings.setTextOpacityPercent(op) }
                        )
                    }
                }
            }

            item(key = "bg_color") {
                SubtitleSettingRow(
                    title = "BACKGROUND COLOR",
                    value = if (subtitleStyleConfig.backgroundOpacityPercent == 0) {
                        "Off"
                    } else {
                        subtitleStyleConfig.backgroundPreset.label
                    }
                ) {
                    SUBTITLE_BG_COLOR_PRESETS.forEach { preset ->
                        SubtitleColorChip(
                            label = preset.label,
                            swatchColor = preset.toComposeColor(100),
                            isSelected = subtitleStyleConfig.backgroundOpacityPercent > 0 &&
                                subtitleStyleConfig.backgroundColorId == preset.id,
                            onClick = { subtitleSettings.setBackgroundColor(preset.id) }
                        )
                    }
                }
            }

            item(key = "bg_opacity") {
                SubtitleSettingRow(
                    title = "BACKGROUND OPACITY",
                    value = if (subtitleStyleConfig.backgroundOpacityPercent == 0) {
                        "Off"
                    } else {
                        "${subtitleStyleConfig.backgroundOpacityPercent}%"
                    }
                ) {
                    listOf(0, 25, 50, 65, 80, 100).forEach { op ->
                        CineChip(
                            text = if (op == 0) "Off" else "$op%",
                            isSelected = subtitleStyleConfig.backgroundOpacityPercent == op,
                            onClick = { subtitleSettings.setBackgroundOpacityPercent(op) }
                        )
                    }
                }
            }

            item(key = "edge_style") {
                SubtitleSettingRow(
                    title = "EDGE STYLE",
                    value = subtitleStyleConfig.edgeStyle.label
                ) {
                    SubtitleEdgeStyle.entries.forEach { edge ->
                        CineChip(
                            text = edge.label,
                            isSelected = subtitleStyleConfig.edgeStyle == edge,
                            onClick = { subtitleSettings.setEdgeStyle(edge) }
                        )
                    }
                }
            }

            if (subtitleStyleConfig.edgeStyle != SubtitleEdgeStyle.NONE) {
                item(key = "edge_color") {
                    SubtitleSettingRow(
                        title = "EDGE COLOR",
                        value = subtitleStyleConfig.edgePreset.label
                    ) {
                        SUBTITLE_EDGE_COLOR_PRESETS.forEach { preset ->
                            SubtitleColorChip(
                                label = preset.label,
                                swatchColor = preset.toComposeColor(100),
                                isSelected = subtitleStyleConfig.edgeColorId == preset.id,
                                onClick = { subtitleSettings.setEdgeColor(preset.id) }
                            )
                        }
                    }
                }
            }

            item(key = "window_opacity") {
                SubtitleSettingRow(
                    title = "CAPTION WINDOW",
                    value = if (subtitleStyleConfig.windowOpacityPercent == 0) {
                        "Off"
                    } else {
                        "${subtitleStyleConfig.windowOpacityPercent}% · ${subtitleStyleConfig.windowPreset.label}"
                    }
                ) {
                    listOf(0, 25, 50, 75).forEach { op ->
                        CineChip(
                            text = if (op == 0) "Off" else "$op%",
                            isSelected = subtitleStyleConfig.windowOpacityPercent == op,
                            onClick = { subtitleSettings.setWindowOpacityPercent(op) }
                        )
                    }
                }
            }

            if (subtitleStyleConfig.windowOpacityPercent > 0) {
                item(key = "window_color") {
                    SubtitleSettingRow(
                        title = "WINDOW COLOR",
                        value = subtitleStyleConfig.windowPreset.label
                    ) {
                        SUBTITLE_BG_COLOR_PRESETS.forEach { preset ->
                            SubtitleColorChip(
                                label = preset.label,
                                swatchColor = preset.toComposeColor(100),
                                isSelected = subtitleStyleConfig.windowColorId == preset.id,
                                onClick = { subtitleSettings.setWindowColor(preset.id) }
                            )
                        }
                    }
                }
            }

            item(key = "font_family") {
                SubtitleSettingRow(
                    title = "FONT STYLE",
                    value = subtitleStyleConfig.fontOption.label
                ) {
                    SubtitleFontOption.entries.forEach { fontOpt ->
                        CineChip(
                            text = fontOpt.label,
                            isSelected = subtitleStyleConfig.fontOption == fontOpt,
                            onClick = { subtitleSettings.setFontOption(fontOpt) }
                        )
                    }
                }
            }

            item(key = "embedded_styles") {
                SubtitleSettingRow(
                    title = "EMBEDDED STYLING",
                    value = if (subtitleStyleConfig.useEmbeddedStyles) "Keep Original" else "Custom Override"
                ) {
                    CineChip(
                        text = "Custom Style",
                        isSelected = !subtitleStyleConfig.useEmbeddedStyles,
                        onClick = { subtitleSettings.setUseEmbeddedStyles(false) }
                    )
                    CineChip(
                        text = "Keep Original",
                        isSelected = subtitleStyleConfig.useEmbeddedStyles,
                        onClick = { subtitleSettings.setUseEmbeddedStyles(true) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleSettingRow(
    title: String,
    value: String,
    content: @Composable () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = value,
                color = CineTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}

@Composable
private fun SubtitleColorChip(
    label: String,
    swatchColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = CineShapes.Control
    val selectedContentColor = if (CineAccentRed.luminance() > 0.35f) CineObsidian else Color.White

    CineInteractiveSurface(
        onClick = onClick,
        shape = pillShape,
        containerColor = if (isSelected) CineAccentRed else CineCard,
        focusedContainerColor = if (isSelected) CineAccentRed else CineSurface,
        borderWidth = 1.dp,
        borderColor = if (isSelected) CineAccentRed else CineBorder,
        glowColor = Color.White,
        focusedScale = 1.05f,
        focusedElevation = 14.dp,
        isPill = true,
        pulseGlow = false,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = 1.dp,
                        color = if (swatchColor.luminance() > 0.65f) {
                            Color.Black.copy(alpha = 0.45f)
                        } else {
                            Color.White.copy(alpha = 0.65f)
                        },
                        shape = CircleShape
                    )
            )
            Text(
                text = label,
                color = if (isSelected) selectedContentColor else CineTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun TrackRowItem(
    title: String,
    subtitle: String?,
    isSelected: Boolean,
    isExternal: Boolean = false,
    isLoading: Boolean = false,
    isSupported: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val rowShape = RoundedCornerShape(8.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> Color.White.copy(alpha = 0.72f)
            else -> CineBorder
        },
        animationSpec = tween(durationMillis = 160),
        label = "trackRowBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isFocused) 2.dp else if (isSelected) 1.5.dp else 1.dp,
        animationSpec = tween(durationMillis = 160),
        label = "trackRowBorderWidth"
    )

    CineInteractiveSurface(
        onClick = onClick,
        shape = rowShape,
        containerColor = if (isSelected) CineAccentRed.copy(alpha = 0.16f) else CineCard,
        focusedContainerColor = if (isSelected) CineAccentRed.copy(alpha = 0.26f) else CineSurface,
        borderWidth = borderWidth,
        borderColor = borderColor,
        glowColor = Color.White,
        focusedScale = 1.02f,
        focusedElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = when {
                        isSelected -> Color.White
                        !isSupported -> CineTextSecondary
                        else -> CineTextPrimary
                    },
                    fontSize = 15.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = if (!isSupported) CineError else CineTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isLoading) {
                CircularProgressIndicator(
                    color = CineAccentRed,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = CineAccentRed,
                    modifier = Modifier.size(20.dp)
                )
            } else if (!isSupported) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Unsupported on this device",
                    tint = CineError,
                    modifier = Modifier.size(18.dp)
                )
            } else if (isExternal) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "External Subtitle",
                    tint = CineTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
