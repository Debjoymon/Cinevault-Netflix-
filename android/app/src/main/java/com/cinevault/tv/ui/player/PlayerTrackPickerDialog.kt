package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioOutputMode
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineTextPrimary
import kotlinx.coroutines.launch

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun AudioSubtitleSwitcherDialog(
    engine: CineVaultExoEngine,
    initialTab: Int = 0,
    currentDecoderMode: AudioDecoderMode,
    currentOutputMode: AudioOutputMode = AudioOutputMode.PASSTHROUGH,
    subtitleSettings: SubtitleSettingsStore,
    subtitleStyleConfig: SubtitleStyleConfig,
    preferredSubLanguages: List<String> = emptyList(),
    subtitlesOffByDefault: Boolean = false,
    onlyShowPreferredSubtitles: Boolean = false,
    isLoadingExternalSubtitlesList: Boolean = false,
    onRefreshExternalSubtitles: (() -> Unit)? = null,
    onSelectOutputMode: (AudioOutputMode) -> Unit = {},
    onSelectDecoderMode: (AudioDecoderMode) -> Unit,
    onOpenTimingStrip: () -> Unit = {},
    showSubtitleSettings: Boolean = false,
    onShowSubtitleSettingsChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val audioTracks by engine.audioTracks.collectAsState()
    val subtitleTracks by engine.subtitleTracks.collectAsState()
    val externalSubtitles by engine.externalSubtitles.collectAsState()
    val hasSelectedSubtitle by engine.hasSelectedSubtitle.collectAsState()
    val selectedExternalId by engine.selectedExternalSubtitleId.collectAsState()
    val subtitleOffsetMs by engine.subtitleOffsetMs.collectAsState()
    val canAutoSync by engine.canAutoSyncExternalSubtitle.collectAsState()
    val isAutoSyncing by engine.isAutoSyncingSubtitles.collectAsState()
    val isLoadingExternalSubtitle by engine.isLoadingExternalSubtitle.collectAsState()
    val isSoftwareAudioDecoder by engine.isSoftwareAudioDecoder.collectAsState()
    val isFfmpegAudioDecoder by engine.isFfmpegAudioDecoder.collectAsState()
    val ffmpegAvailable = remember { isFfmpegExtensionAvailable() }

    var activeTab by remember { mutableIntStateOf(if (initialTab == 1) 1 else 0) } // 0 = Subtitles, 1 = Audio
    var showAllLanguagesOverride by remember { mutableStateOf(false) }
    var shouldRestoreSettingsButtonFocus by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
    val refreshFocus = remember { FocusRequester() }
    val doneFocus = remember { FocusRequester() }
    val subtitlesTabFocus = remember { FocusRequester() }
    val audioTabFocus = remember { FocusRequester() }
    val preferredFilterFocus = remember { FocusRequester() }
    val firstAudioFocus = remember { FocusRequester() }
    val initialSelectedAudioFocus = remember { FocusRequester() }
    val firstSubtitleFocus = remember { FocusRequester() }
    val initialSelectedSubtitleFocus = remember { FocusRequester() }
    val timingStripButtonFocus = remember { FocusRequester() }
    val subtitleSettingsButtonFocus = remember { FocusRequester() }
    val syncMinusFocus = remember { FocusRequester() }
    val syncPlusFocus = remember { FocusRequester() }
    val syncResetFocus = remember { FocusRequester() }
    val firstOutputFocus = remember { FocusRequester() }
    val firstDecoderFocus = remember { FocusRequester() }

    fun closeSubtitleSettings() {
        shouldRestoreSettingsButtonFocus = true
        onShowSubtitleSettingsChange(false)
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

    val initialAudioIdx = remember { selectedAudioIdx }
    val initialEmbeddedSubId = remember { visibleEmbeddedSubtitles.getOrNull(selectedEmbeddedSubIdx)?.id }
    val initialExternalSubId = remember { sortedExternalSubtitles.getOrNull(selectedExternalSubIdx)?.id }
    val initialSubIsOff = initialEmbeddedSubId == null && initialExternalSubId == null
    val showPreferredChip = isPreferredFilterEnabled && (totalHiddenCount > 0 || showAllLanguagesOverride)

    fun focusSubtitlesActionBar() {
        scope.launch {
            val target = if (showPreferredChip) preferredFilterFocus else timingStripButtonFocus
            if (!requestFocusWithRetry(focusRequester = target, maxAttempts = 6)) {
                if (!requestFocusWithRetry(focusRequester = subtitleSettingsButtonFocus, maxAttempts = 6)) {
                    if (!requestFocusWithRetry(focusRequester = syncMinusFocus, maxAttempts = 6)) {
                        if (subtitleListState.firstVisibleItemIndex > 0) {
                            subtitleListState.scrollToItem(0)
                        }
                        requestFocusWithRetry(focusRequester = firstSubtitleFocus, maxAttempts = 6)
                    }
                }
            }
        }
    }

    fun focusSubtitlesFirstRow() {
        scope.launch {
            if (subtitleListState.firstVisibleItemIndex > 0) {
                subtitleListState.scrollToItem(0)
            }
            if (!requestFocusWithRetry(focusRequester = firstSubtitleFocus, maxAttempts = 8)) {
                if (!requestFocusWithRetry(focusRequester = subtitlesTabFocus, maxAttempts = 4)) {
                    requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
                }
            }
        }
    }

    fun focusAudioList() {
        scope.launch {
            if (audioTracks.isNotEmpty()) {
                if (audioListState.firstVisibleItemIndex > 0) {
                    audioListState.scrollToItem(0)
                }
                val focused = requestFocusWithRetry(focusRequester = firstAudioFocus, maxAttempts = 8)
                if (!focused && !requestFocusWithRetry(focusRequester = firstOutputFocus, maxAttempts = 4)) {
                    if (!requestFocusWithRetry(focusRequester = audioTabFocus, maxAttempts = 4)) {
                        requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
                    }
                }
            } else if (!requestFocusWithRetry(focusRequester = firstOutputFocus, maxAttempts = 8)) {
                if (!requestFocusWithRetry(focusRequester = audioTabFocus, maxAttempts = 4)) {
                    requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
                }
            }
        }
    }

    fun switchToAudioTab(focusContent: Boolean) {
        if (activeTab != 1) {
            activeTab = 1
        }
        if (focusContent) {
            focusAudioList()
        } else {
            runCatching { audioTabFocus.requestFocus() }
        }
    }

    fun switchToSubtitlesTab(focusContent: Boolean) {
        if (activeTab != 0) {
            activeTab = 0
        }
        if (focusContent) {
            focusSubtitlesFirstRow()
        } else {
            runCatching { subtitlesTabFocus.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        if (activeTab == 1) {
            if (initialAudioIdx > 0) {
                audioListState.scrollToItem(selectedAudioScrollIndex)
                val focused = requestFocusWithRetry(focusRequester = initialSelectedAudioFocus, maxAttempts = 8)
                if (!focused && !requestFocusWithRetry(focusRequester = firstAudioFocus, maxAttempts = 6)) {
                    if (!requestFocusWithRetry(focusRequester = audioTabFocus, maxAttempts = 6)) {
                        requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
                    }
                }
            } else if (initialAudioIdx == 0) {
                audioListState.scrollToItem(0)
                val focused = requestFocusWithRetry(focusRequester = firstAudioFocus, maxAttempts = 8)
                if (!focused && !requestFocusWithRetry(focusRequester = audioTabFocus, maxAttempts = 6)) {
                    requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
                }
            } else if (!requestFocusWithRetry(focusRequester = audioTabFocus, maxAttempts = 6)) {
                requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
            }
        } else {
            subtitleListState.scrollToItem(selectedSubtitleScrollIndex)
            val target = if (initialSubIsOff) firstSubtitleFocus else initialSelectedSubtitleFocus
            val focused = requestFocusWithRetry(focusRequester = target, maxAttempts = 8)
            if (!focused && !requestFocusWithRetry(focusRequester = firstSubtitleFocus, maxAttempts = 6)) {
                if (!requestFocusWithRetry(focusRequester = syncMinusFocus, maxAttempts = 6)) {
                    if (!requestFocusWithRetry(focusRequester = subtitleSettingsButtonFocus, maxAttempts = 6)) {
                        if (!requestFocusWithRetry(focusRequester = subtitlesTabFocus, maxAttempts = 6)) {
                            requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 4)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(showSubtitleSettings) {
        if (showSubtitleSettings) {
            shouldRestoreSettingsButtonFocus = true
        } else if (shouldRestoreSettingsButtonFocus) {
            shouldRestoreSettingsButtonFocus = false
            requestFocusWithRetry(focusRequester = subtitleSettingsButtonFocus, maxAttempts = 10)
        }
    }

    val totalSubCount = visibleEmbeddedSubtitles.size + sortedExternalSubtitles.size

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (showSubtitleSettings) 0.16f else 0.20f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        val isCompact = maxWidth < 760.dp || maxHeight < 500.dp
        val outerPad = if (isCompact) 12.dp else 20.dp
        val targetDrawerWidth = if (showSubtitleSettings) {
            (maxWidth * 0.50f).coerceIn(340.dp, 540.dp)
        } else {
            (maxWidth * 0.40f).coerceIn(300.dp, 430.dp)
        }
        val drawerWidth by animateDpAsState(
            targetValue = targetDrawerWidth,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "glassDrawerWidth"
        )
        val innerPadH = if (isCompact) 14.dp else 18.dp
        val innerPadV = if (isCompact) 12.dp else 16.dp

        Column(
            modifier = Modifier
                .padding(top = outerPad, bottom = outerPad, end = outerPad)
                .width(drawerWidth)
                .fillMaxHeight()
                .clip(GlassDrawerShape)
                .background(GlassDrawerBackground)
                .border(1.dp, GlassDrawerBorderBrush, GlassDrawerShape)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = GlassDrawerSpecularRim,
                        topLeft = Offset.Zero,
                        size = Size(size.width, 1.dp.toPx())
                    )
                }
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = innerPadH, vertical = innerPadV)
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
                // Header row: active tab title + quick actions + Done
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (activeTab == 1) Icons.Default.Audiotrack else Icons.Default.ClosedCaption,
                            contentDescription = null,
                            tint = CineAccentRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (activeTab == 1) "Audio" else "Subtitles",
                            color = CineTextPrimary,
                            fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeTab == 0 && onRefreshExternalSubtitles != null) {
                            CineTVIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = "Refresh external subtitles",
                                size = 28.dp,
                                onClick = onRefreshExternalSubtitles,
                                modifier = Modifier
                                    .focusRequester(refreshFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = doneFocus
                                        down = subtitlesTabFocus
                                    }
                            )
                        }
                        GlassDrawerButton(
                            text = "Done",
                            isPrimary = true,
                            onClick = onDismiss,
                            modifier = Modifier
                                .focusRequester(doneFocus)
                                .focusProperties {
                                    up = FocusRequester.Cancel
                                    left = if (activeTab == 0 && onRefreshExternalSubtitles != null) refreshFocus else FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    down = if (activeTab == 1) audioTabFocus else subtitlesTabFocus
                                }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 10.dp))

                // Segmented frosted-glass tab switcher: Subtitles (0) | Audio (1)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(GlassTabContainerShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), GlassTabContainerShape)
                        .padding(3.dp)
                ) {
                    GlassTrackTabButton(
                        label = "Subtitles",
                        icon = Icons.Default.ClosedCaption,
                        countBadge = if (totalSubCount > 0) totalSubCount.toString() else null,
                        isSelected = activeTab == 0,
                        onSelect = { activeTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(subtitlesTabFocus)
                            .focusProperties {
                                up = if (activeTab == 0 && onRefreshExternalSubtitles != null) refreshFocus else doneFocus
                                left = FocusRequester.Cancel
                                right = audioTabFocus
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.nativeKeyEvent.keyCode) {
                                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        if (event.nativeKeyEvent.repeatCount == 0) {
                                            switchToAudioTab(focusContent = false)
                                        }
                                        true
                                    }
                                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                        if (activeTab != 0) activeTab = 0
                                        focusSubtitlesActionBar()
                                        true
                                    }
                                    else -> false
                                }
                            }
                    )
                    GlassTrackTabButton(
                        label = "Audio",
                        icon = Icons.Default.Audiotrack,
                        countBadge = if (audioTracks.size > 1) audioTracks.size.toString() else null,
                        isSelected = activeTab == 1,
                        onSelect = { activeTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(audioTabFocus)
                            .focusProperties {
                                up = doneFocus
                                left = subtitlesTabFocus
                                right = FocusRequester.Cancel
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.nativeKeyEvent.keyCode) {
                                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                                        if (event.nativeKeyEvent.repeatCount == 0) {
                                            switchToSubtitlesTab(focusContent = false)
                                        }
                                        true
                                    }
                                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                        if (activeTab != 1) activeTab = 1
                                        focusAudioList()
                                        true
                                    }
                                    else -> false
                                }
                            }
                    )
                }

                Spacer(modifier = Modifier.height(if (isCompact) 8.dp else 10.dp))

                // Active tab content (separate view per tab; no AnimatedContent/focusRestorer so D-pad stays rock-solid)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (activeTab == 1) {
                        AudioTrackPickerTabContent(
                            engine = engine,
                            audioTracks = audioTracks,
                            audioListState = audioListState,
                            initialAudioIdx = initialAudioIdx,
                            currentDecoderMode = currentDecoderMode,
                            currentOutputMode = currentOutputMode,
                            isSoftwareAudioDecoder = isSoftwareAudioDecoder,
                            isFfmpegAudioDecoder = isFfmpegAudioDecoder,
                            ffmpegAvailable = ffmpegAvailable,
                            audioTabFocus = audioTabFocus,
                            firstAudioFocus = firstAudioFocus,
                            initialSelectedAudioFocus = initialSelectedAudioFocus,
                            firstOutputFocus = firstOutputFocus,
                            firstDecoderFocus = firstDecoderFocus,
                            onSelectOutputMode = onSelectOutputMode,
                            onSelectDecoderMode = onSelectDecoderMode,
                            onSwitchToSubtitlesTab = { switchToSubtitlesTab(focusContent = true) },
                            onDismiss = onDismiss
                        )
                    } else {
                        SubtitleTrackPickerTabContent(
                            engine = engine,
                            visibleEmbeddedSubtitles = visibleEmbeddedSubtitles,
                            sortedExternalSubtitles = sortedExternalSubtitles,
                            subtitleListState = subtitleListState,
                            hasSelectedSubtitle = hasSelectedSubtitle,
                            selectedExternalId = selectedExternalId,
                            subtitleOffsetMs = subtitleOffsetMs,
                            canAutoSync = canAutoSync,
                            isAutoSyncing = isAutoSyncing,
                            isLoadingExternalSubtitle = isLoadingExternalSubtitle,
                            isLoadingExternalSubtitlesList = isLoadingExternalSubtitlesList,
                            preferredSubLanguages = preferredSubLanguages,
                            applyPreferredFilter = applyPreferredFilter,
                            showPreferredChip = showPreferredChip,
                            showAllLanguagesOverride = showAllLanguagesOverride,
                            totalHiddenCount = totalHiddenCount,
                            hiddenExternalCount = hiddenExternalCount,
                            initialSubIsOff = initialSubIsOff,
                            initialEmbeddedSubId = initialEmbeddedSubId,
                            initialExternalSubId = initialExternalSubId,
                            subtitlesTabFocus = subtitlesTabFocus,
                            preferredFilterFocus = preferredFilterFocus,
                            timingStripButtonFocus = timingStripButtonFocus,
                            subtitleSettingsButtonFocus = subtitleSettingsButtonFocus,
                            syncMinusFocus = syncMinusFocus,
                            syncPlusFocus = syncPlusFocus,
                            syncResetFocus = syncResetFocus,
                            firstSubtitleFocus = firstSubtitleFocus,
                            initialSelectedSubtitleFocus = initialSelectedSubtitleFocus,
                            onToggleShowAllLanguages = { showAllLanguagesOverride = !showAllLanguagesOverride },
                            onOpenTimingStrip = onOpenTimingStrip,
                            onAutoSyncSubtitles = { engine.autoSyncExternalSubtitleNow() },
                            onOpenSubtitleSettings = {
                                shouldRestoreSettingsButtonFocus = true
                                onShowSubtitleSettingsChange(true)
                            },
                            onFocusSubtitlesFirstRow = { focusSubtitlesFirstRow() },
                            onSwitchToAudioTab = { switchToAudioTab(focusContent = true) }
                        )
                    }
                }
            }
        }
    }
}
