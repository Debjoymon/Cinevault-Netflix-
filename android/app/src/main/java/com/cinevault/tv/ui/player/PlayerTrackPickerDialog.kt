package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClosedCaption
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_OFFSET_STEP_MS
import com.cinevault.tv.player.SUBTITLE_STYLE_PRESETS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.formatSubtitleOffsetSeconds
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineError
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch

private val GlassDrawerBackground = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color(0xA814171F),
        0.5f to Color(0x8C0E1117),
        1.0f to Color(0xB30B0D12)
    )
)

private val GlassDrawerBorderBrush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.White.copy(alpha = 0.28f),
        0.35f to Color.White.copy(alpha = 0.14f),
        1.0f to Color.White.copy(alpha = 0.08f)
    )
)

private val GlassDrawerSpecularRim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.22f to Color.White.copy(alpha = 0.28f),
        0.50f to Color.White.copy(alpha = 0.36f),
        0.78f to Color.White.copy(alpha = 0.28f),
        1.0f to Color.Transparent
    )
)

private val GlassRowResting = Color.White.copy(alpha = 0.06f)
private val GlassRowFocused = Color.White.copy(alpha = 0.18f)
private val GlassRowBorder = Color.White.copy(alpha = 0.12f)
private val GlassDrawerShape = RoundedCornerShape(18.dp)
private val GlassTabContainerShape = RoundedCornerShape(10.dp)
private val GlassTabItemShape = RoundedCornerShape(8.dp)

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
    val subtitleOffsetMs by engine.subtitleOffsetMs.collectAsState()
    val isLoadingExternalSubtitle by engine.isLoadingExternalSubtitle.collectAsState()
    val isSoftwareAudioDecoder by engine.isSoftwareAudioDecoder.collectAsState()
    val isFfmpegAudioDecoder by engine.isFfmpegAudioDecoder.collectAsState()
    val ffmpegAvailable = remember { isFfmpegExtensionAvailable() }

    var activeTab by remember { mutableIntStateOf(if (initialTab == 1) 1 else 0) } // 0 = Subtitles, 1 = Audio
    var showAllLanguagesOverride by remember { mutableStateOf(false) }
    var showSubtitleSettings by remember { mutableStateOf(false) }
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
    val subtitleSettingsButtonFocus = remember { FocusRequester() }
    val syncMinusFocus = remember { FocusRequester() }
    val syncPlusFocus = remember { FocusRequester() }
    val syncResetFocus = remember { FocusRequester() }
    val firstDecoderFocus = remember { FocusRequester() }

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

    val initialAudioIdx = remember { selectedAudioIdx }
    val initialEmbeddedSubId = remember { visibleEmbeddedSubtitles.getOrNull(selectedEmbeddedSubIdx)?.id }
    val initialExternalSubId = remember { sortedExternalSubtitles.getOrNull(selectedExternalSubIdx)?.id }
    val initialSubIsOff = initialEmbeddedSubId == null && initialExternalSubId == null
    val showPreferredChip = isPreferredFilterEnabled && (totalHiddenCount > 0 || showAllLanguagesOverride)

    fun focusSubtitlesActionBar() {
        scope.launch {
            val target = if (showPreferredChip) preferredFilterFocus else subtitleSettingsButtonFocus
            if (!requestFocusWithRetry(focusRequester = target, maxAttempts = 6)) {
                if (!requestFocusWithRetry(focusRequester = syncMinusFocus, maxAttempts = 6)) {
                    if (subtitleListState.firstVisibleItemIndex > 0) {
                        subtitleListState.scrollToItem(0)
                    }
                    requestFocusWithRetry(focusRequester = firstSubtitleFocus, maxAttempts = 6)
                }
            }
        }
    }

    fun focusSubtitlesFirstRow() {
        scope.launch {
            if (subtitleListState.firstVisibleItemIndex > 0) {
                subtitleListState.scrollToItem(0)
            }
            requestFocusWithRetry(focusRequester = firstSubtitleFocus, maxAttempts = 6)
        }
    }

    fun focusAudioList() {
        scope.launch {
            if (audioTracks.isNotEmpty()) {
                if (audioListState.firstVisibleItemIndex > 0) {
                    audioListState.scrollToItem(0)
                }
                val focused = requestFocusWithRetry(focusRequester = firstAudioFocus, maxAttempts = 6)
                if (!focused) {
                    requestFocusWithRetry(focusRequester = firstDecoderFocus, maxAttempts = 4)
                }
            } else {
                requestFocusWithRetry(focusRequester = firstDecoderFocus, maxAttempts = 6)
            }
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
        if (!showSubtitleSettings && shouldRestoreSettingsButtonFocus) {
            shouldRestoreSettingsButtonFocus = false
            requestFocusWithRetry(focusRequester = subtitleSettingsButtonFocus, maxAttempts = 10)
        }
    }

    BackHandler {
        if (showSubtitleSettings) {
            closeSubtitleSettings()
        } else {
            onDismiss()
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
                                        activeTab = 1
                                        runCatching { audioTabFocus.requestFocus() }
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
                                        activeTab = 0
                                        runCatching { subtitlesTabFocus.requestFocus() }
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
                        // AUDIO TAB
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
                                                    if (isLastAudioRow) down = firstDecoderFocus
                                                }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Glass hairline + Decoder selector pinned cleanly at bottom of Audio tab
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
                                                    if (idx == 0) left = FocusRequester.Cancel
                                                    if (idx == decoderModes.lastIndex) right = FocusRequester.Cancel
                                                    down = FocusRequester.Cancel
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // SUBTITLES TAB
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Top action row: Show All (when filtered) right next to Subtitle Style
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
                                        onClick = { showAllLanguagesOverride = !showAllLanguagesOverride },
                                        modifier = Modifier
                                            .focusRequester(preferredFilterFocus)
                                            .focusProperties {
                                                up = subtitlesTabFocus
                                                left = FocusRequester.Cancel
                                                right = subtitleSettingsButtonFocus
                                                down = syncMinusFocus
                                            }
                                    )
                                }
                                GlassDrawerChip(
                                    text = "Subtitle Style",
                                    icon = Icons.Default.Tune,
                                    isSelected = false,
                                    onClick = { showSubtitleSettings = true },
                                    modifier = Modifier
                                        .focusRequester(subtitleSettingsButtonFocus)
                                        .focusProperties {
                                            up = subtitlesTabFocus
                                            left = if (showPreferredChip) preferredFilterFocus else FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                            down = syncMinusFocus
                                        }
                                )
                            }

                            // Subtitle Sync row (-30.0s to +30.0s in 0.5s steps; positive = later, negative = earlier)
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
                                Text(
                                    text = "Sync",
                                    color = CineTextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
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
                                                up = if (showPreferredChip) preferredFilterFocus else subtitleSettingsButtonFocus
                                                left = FocusRequester.Cancel
                                                right = syncPlusFocus
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type == KeyEventType.KeyDown &&
                                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                                                ) {
                                                    focusSubtitlesFirstRow()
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
                                                    focusSubtitlesFirstRow()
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
                                                if (event.type == KeyEventType.KeyDown &&
                                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                                                ) {
                                                    focusSubtitlesFirstRow()
                                                    true
                                                } else {
                                                    false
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
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassDrawerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = false
) {
    val container = if (isPrimary) CineAccentRed else CineSurface
    val primaryContent = if (CineAccentRed.luminance() > 0.35f) CineObsidian else Color.White
    val contentColor = if (isPrimary) primaryContent else CineTextPrimary

    CineInteractiveSurface(
        onClick = onClick,
        shape = CineShapes.Control,
        containerColor = container,
        focusedContainerColor = if (isPrimary) CineAccentRed else CineSurface.copy(alpha = 0.98f),
        borderWidth = 1.dp,
        borderColor = if (isPrimary) Color.Transparent else CineBorder,
        glowColor = Color.Transparent,
        focusedScale = 1.04f,
        focusedElevation = 0.dp,
        isPill = true,
        pulseGlow = false,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GlassDrawerChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = CineAccentRed,
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 6.dp
) {
    val selectedContentColor = if (accentColor.luminance() > 0.35f) CineObsidian else Color.White
    val contentColor = if (isSelected) selectedContentColor else CineTextPrimary

    CineInteractiveSurface(
        onClick = onClick,
        shape = CineShapes.Control,
        containerColor = if (isSelected) accentColor else CineCard,
        focusedContainerColor = if (isSelected) accentColor else CineSurface,
        borderWidth = 1.dp,
        borderColor = if (isSelected) accentColor else CineBorder,
        glowColor = Color.Transparent,
        focusedScale = 1.04f,
        focusedElevation = 0.dp,
        isPill = true,
        pulseGlow = false,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GlassTrackTabButton(
    label: String,
    icon: ImageVector,
    countBadge: String?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = when {
            isSelected && isFocused -> CineAccentRed.copy(alpha = 0.34f)
            isFocused -> Color.White.copy(alpha = 0.14f)
            isSelected -> Color.White.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140),
        label = "glassTrackTabBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> CineAccentRed.copy(alpha = 0.65f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140),
        label = "glassTrackTabBorder"
    )
    val borderWidth = if (isFocused) 1.5.dp else if (isSelected) 1.dp else 0.dp
    val contentColor = if (isSelected || isFocused) Color.White else Color.White.copy(alpha = 0.72f)

    CineInteractiveSurface(
        onClick = onSelect,
        shape = GlassTabItemShape,
        containerColor = bgColor,
        focusedContainerColor = bgColor,
        borderWidth = borderWidth,
        borderColor = borderColor,
        focusedBorderWidth = 1.5.dp,
        focusedBorderColor = Color.White,
        glowColor = Color.Transparent,
        focusedScale = 1.0f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected && !isFocused) CineAccentRed else contentColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = label,
                    color = contentColor,
                    fontSize = 9.5.sp,
                    fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (countBadge != null) {
                    Text(
                        text = countBadge,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.70f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isSelected) CineAccentRed.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.45f)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(CineAccentRed)
                )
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
    val resetButtonFocus = remember { FocusRequester() }
    val doneButtonFocus = remember { FocusRequester() }
    val firstPresetFocus = remember { FocusRequester() }
    val settingsListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var panelHasFocus by remember { mutableStateOf(false) }

    fun focusFirstPresetRow() {
        scope.launch {
            if (settingsListState.firstVisibleItemIndex > 0) {
                settingsListState.scrollToItem(0)
            }
            if (!requestFocusWithRetry(focusRequester = firstPresetFocus, maxAttempts = 8)) {
                requestFocusWithRetry(focusRequester = backButtonFocus, maxAttempts = 4)
            }
        }
    }

    LaunchedEffect(Unit) {
        val focused = requestFocusWithRetry(focusRequester = firstPresetFocus, maxAttempts = 10)
        if (!focused) {
            requestFocusWithRetry(focusRequester = backButtonFocus, maxAttempts = 8)
        }
    }

    val previewFontSp = (15f * (subtitleStyleConfig.fontSizePercent / 100f)).coerceIn(11f, 28f).sp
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
        modifier = Modifier
            .fillMaxSize()
            .onFocusChanged { panelHasFocus = it.hasFocus }
            .onPreviewKeyEvent { event ->
                if (!panelHasFocus && event.type == KeyEventType.KeyDown) {
                    val keyCode = event.nativeKeyEvent.keyCode
                    if (keyCode == AndroidKeyEvent.KEYCODE_DPAD_UP ||
                        keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN ||
                        keyCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT ||
                        keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                    ) {
                        focusFirstPresetRow()
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        // Header row with explicit deterministic D-pad routing across the preview banner
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                CineTVIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Subtitles",
                    size = 30.dp,
                    onClick = onBack,
                    modifier = Modifier
                        .focusRequester(backButtonFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = if (!subtitleStyleConfig.isDefault) resetButtonFocus else doneButtonFocus
                            down = firstPresetFocus
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                focusFirstPresetRow()
                                true
                            } else {
                                false
                            }
                        }
                )
                Column {
                    Text(
                        text = "Subtitle Style",
                        color = CineTextPrimary,
                        fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Changes preview live on video",
                        color = CineTextSecondary,
                        fontSize = 8.5.sp,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (!subtitleStyleConfig.isDefault) {
                    GlassDrawerButton(
                        text = "Reset",
                        isPrimary = false,
                        onClick = { subtitleSettings.resetStyleConfig() },
                        modifier = Modifier
                            .focusRequester(resetButtonFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                left = backButtonFocus
                                right = doneButtonFocus
                                down = firstPresetFocus
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                                ) {
                                    focusFirstPresetRow()
                                    true
                                } else {
                                    false
                                }
                            }
                    )
                }
                GlassDrawerButton(
                    text = "Done",
                    isPrimary = true,
                    onClick = onDone,
                    modifier = Modifier
                        .focusRequester(doneButtonFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            left = if (!subtitleStyleConfig.isDefault) resetButtonFocus else backButtonFocus
                            right = FocusRequester.Cancel
                            down = firstPresetFocus
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                            ) {
                                focusFirstPresetRow()
                                true
                            } else {
                                false
                            }
                        }
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isCompact) 7.dp else 10.dp))

        // Live preview banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 66.dp else 82.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x991A2230),
                            Color(0x8828202C),
                            Color(0x9914151A)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                .padding(horizontal = previewSidePad, vertical = 8.dp)
        ) {
            Text(
                text = "Pos ${subtitleStyleConfig.verticalPositionPercent}% · Margin ${subtitleStyleConfig.horizontalMarginDp}dp",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(6.dp))
                    .background(previewWindowColor)
                    .padding(
                        horizontal = if (subtitleStyleConfig.windowOpacityPercent > 0) 8.dp else 0.dp,
                        vertical = if (subtitleStyleConfig.windowOpacityPercent > 0) 3.dp else 0.dp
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
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isCompact) 7.dp else 10.dp))

        // Multi-row customization list (each setting in its own labeled section)
        LazyColumn(
            state = settingsListState,
            verticalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            item(key = "presets") {
                val activePresetId = SUBTITLE_STYLE_PRESETS.firstOrNull { it.config == subtitleStyleConfig }?.id
                SubtitleSettingRow(
                    title = "PRESETS",
                    value = SUBTITLE_STYLE_PRESETS.firstOrNull { it.id == activePresetId }?.label ?: "Custom"
                ) {
                    SUBTITLE_STYLE_PRESETS.forEachIndexed { idx, preset ->
                        GlassDrawerChip(
                            text = preset.label,
                            isSelected = activePresetId == preset.id,
                            onClick = { subtitleSettings.applyStyleConfig(preset.config) },
                            modifier = Modifier
                                .then(if (idx == 0) Modifier.focusRequester(firstPresetFocus) else Modifier)
                                .focusProperties {
                                    up = backButtonFocus
                                    if (idx == 0) left = FocusRequester.Cancel
                                }
                        )
                    }
                }
            }

            item(key = "font_size") {
                SubtitleSettingRow(
                    title = "TEXT SIZE",
                    value = "${subtitleStyleConfig.fontSizePercent}%"
                ) {
                    GlassDrawerChip(
                        text = "−",
                        isSelected = false,
                        onClick = { subtitleSettings.setFontSizePercent(subtitleStyleConfig.fontSizePercent - 10) }
                    )
                    listOf(75, 100, 125, 150, 175, 200).forEach { size ->
                        GlassDrawerChip(
                            text = "$size%",
                            isSelected = subtitleStyleConfig.fontSizePercent == size,
                            onClick = { subtitleSettings.setFontSizePercent(size) }
                        )
                    }
                    GlassDrawerChip(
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
                    GlassDrawerChip(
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
                        GlassDrawerChip(
                            text = label,
                            isSelected = subtitleStyleConfig.verticalPositionPercent == pos,
                            onClick = { subtitleSettings.setVerticalPositionPercent(pos) }
                        )
                    }
                    GlassDrawerChip(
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
                        GlassDrawerChip(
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
                        GlassDrawerChip(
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
                        GlassDrawerChip(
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
                        GlassDrawerChip(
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
                        GlassDrawerChip(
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
                        GlassDrawerChip(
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
                    GlassDrawerChip(
                        text = "Custom Style",
                        isSelected = !subtitleStyleConfig.useEmbeddedStyles,
                        onClick = { subtitleSettings.setUseEmbeddedStyles(false) },
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel }
                    )
                    GlassDrawerChip(
                        text = "Keep Original",
                        isSelected = subtitleStyleConfig.useEmbeddedStyles,
                        onClick = { subtitleSettings.setUseEmbeddedStyles(true) },
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(6.dp))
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
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = value,
                color = CineTextSecondary,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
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
        glowColor = Color.Transparent,
        focusedScale = 1.04f,
        focusedElevation = 0.dp,
        isPill = true,
        pulseGlow = false,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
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
                fontSize = 9.5.sp,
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
            isSelected -> CineAccentRed.copy(alpha = 0.78f)
            else -> GlassRowBorder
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
        containerColor = if (isSelected) CineAccentRed.copy(alpha = 0.24f) else GlassRowResting,
        focusedContainerColor = if (isSelected) CineAccentRed.copy(alpha = 0.36f) else GlassRowFocused,
        borderWidth = borderWidth,
        borderColor = borderColor,
        glowColor = Color.Transparent,
        focusedScale = 1.02f,
        focusedElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = when {
                        isSelected -> Color.White
                        !isSupported -> CineTextSecondary
                        else -> CineTextPrimary
                    },
                    fontSize = 10.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = if (!isSupported) CineError else CineTextSecondary,
                        fontSize = 8.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isLoading) {
                CircularProgressIndicator(
                    color = CineAccentRed,
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(14.dp)
                )
            } else if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = CineAccentRed,
                    modifier = Modifier.size(15.dp)
                )
            } else if (!isSupported) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Unsupported on this device",
                    tint = CineError,
                    modifier = Modifier.size(14.dp)
                )
            } else if (isExternal) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "External Subtitle",
                    tint = CineTextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
