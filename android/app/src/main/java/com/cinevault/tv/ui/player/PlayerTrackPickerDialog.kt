package com.cinevault.tv.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.player.AssMediaBridge
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioPlaybackError
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.formatMediaTime
import com.cinevault.tv.player.formatPlaybackSpeed
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@kotlin.OptIn(ExperimentalLayoutApi::class)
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

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) } // 0 = Subtitles, 1 = Audio
    var showAllLanguagesOverride by remember { mutableStateOf(false) }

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

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    BackHandler {
        onDismiss()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        val isNarrow = maxWidth < 600.dp
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 440.dp)
                .fillMaxHeight()
                .background(Color(0xE8181818))
                .border(1.dp, Color.White.copy(alpha = 0.12f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(if (isNarrow) 16.dp else 24.dp)
        ) {
            // Panel Header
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
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = null,
                        tint = CineAccentRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Tracks & Subtitles",
                        color = CineTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                CineTVButton(
                    text = "Done",
                    isPrimary = true,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(firstFocus)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Subtitle vs Audio vs Style Tabs
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val totalSubCount = visibleEmbeddedSubtitles.size + sortedExternalSubtitles.size
                CineChip(
                    text = if (totalSubCount > 0) "Subtitles ($totalSubCount)" else "Subtitles",
                    isSelected = selectedTab == 0,
                    onClick = { selectedTab = 0 }
                )
                CineChip(
                    text = "Audio (${audioTracks.size})",
                    isSelected = selectedTab == 1,
                    onClick = { selectedTab = 1 }
                )
                CineChip(
                    text = "Style",
                    isSelected = selectedTab == 2,
                    onClick = { selectedTab = 2 }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable List of Tracks
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (selectedTab == 0) {
                    item(key = "sub_pref_banner", contentType = "sub_pref_banner") {
                        val prefText = when {
                            preferredSubLanguages.isNotEmpty() && applyPreferredFilter && totalHiddenCount > 0 ->
                                "Preferred only: ${preferredSubLanguages.joinToString(" → ") { SubtitleLanguageHelper.displayName(it) }} ($totalHiddenCount hidden)"
                            preferredSubLanguages.isNotEmpty() && isPreferredFilterEnabled && showAllLanguagesOverride ->
                                "Showing all languages (Preferred: ${preferredSubLanguages.joinToString(" → ") { SubtitleLanguageHelper.displayName(it) }})"
                            preferredSubLanguages.isNotEmpty() ->
                                "Preferred: ${preferredSubLanguages.joinToString(" → ") { SubtitleLanguageHelper.displayName(it) }}"
                            subtitlesOffByDefault -> "Default: Subtitles Off (change in Settings)"
                            else -> "Default: Remember last selected"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CineCard)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = prefText,
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (isPreferredFilterEnabled && (totalHiddenCount > 0 || showAllLanguagesOverride)) {
                                CineChip(
                                    text = if (showAllLanguagesOverride) "Preferred Only" else "Show All",
                                    isSelected = showAllLanguagesOverride,
                                    onClick = { showAllLanguagesOverride = !showAllLanguagesOverride }
                                )
                            }
                        }
                    }

                    // Option 1: Off (first option for subtitles)
                    item(key = "sub_off", contentType = "subtitle_track") {
                        TrackRowItem(
                            title = "Off",
                            subtitle = "Disable subtitles",
                            isSelected = !hasSelectedSubtitle,
                            onClick = { engine.selectSubtitleTrack(null) }
                        )
                    }

                    if (visibleEmbeddedSubtitles.isNotEmpty()) {
                        item(key = "embedded_sub_header", contentType = "track_section_header") {
                            Text(
                                text = "EMBEDDED SUBTITLES",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                        items(visibleEmbeddedSubtitles, key = { it.id }, contentType = { "subtitle_track" }) { track ->
                            TrackRowItem(
                                title = track.displayName,
                                subtitle = track.detailBadge,
                                isSelected = track.isSelected,
                                onClick = { engine.selectSubtitleTrack(track) }
                            )
                        }
                    }

                    item(key = "addon_sub_header", contentType = "track_section_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = "EXTERNAL SUBTITLES (ADDONS)",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (onRefreshExternalSubtitles != null) {
                                CineTVIconButton(
                                    icon = Icons.Default.Refresh,
                                    contentDescription = "Refresh external subtitles",
                                    size = 32.dp,
                                    onClick = onRefreshExternalSubtitles
                                )
                            }
                        }
                    }

                    if (isLoadingExternalSubtitlesList && sortedExternalSubtitles.isEmpty()) {
                        item(key = "addon_sub_loading", contentType = "track_empty") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CineCard)
                                    .padding(14.dp)
                            ) {
                                CircularProgressIndicator(color = CineAccentRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Text("Searching Stremio subtitle addons…", color = CineTextSecondary, fontSize = 13.sp)
                            }
                        }
                    } else if (sortedExternalSubtitles.isEmpty()) {
                        item(key = "addon_sub_empty", contentType = "track_empty") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CineCard)
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = if (applyPreferredFilter && hiddenExternalCount > 0) {
                                        "No external subtitles match your preferred language(s)."
                                    } else {
                                        "No external subtitles found for this title."
                                    },
                                    color = CineTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (applyPreferredFilter && hiddenExternalCount > 0) {
                                        "$hiddenExternalCount subtitle(s) in other languages hidden by Settings. Tap Show All above to view them."
                                    } else {
                                        "Install subtitle Stremio addons (such as SubSource) in Settings → Addons & API."
                                    },
                                    color = CineTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = sortedExternalSubtitles,
                            key = { idx, sub -> "ext-$idx-${sub.id}" },
                            contentType = { _, _ -> "external_subtitle_track" }
                        ) { _, sub ->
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
                                onClick = { engine.loadExternalSubtitle(sub) }
                            )
                        }
                    }
                } else if (selectedTab == 1) {
                    if (isSoftwareAudioDecoder) {
                        item(key = "sw_decoder_notice", contentType = "decoder_notice") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CineAccentRed.copy(alpha = 0.14f))
                                    .border(1.dp, CineAccentRed.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = CineAccentRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isFfmpegAudioDecoder) {
                                        "Playing with FFmpeg software decoder"
                                    } else {
                                        "Playing with software audio decoder"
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
                                text = "FFmpeg decoder extension is not bundled in this build; using device decoder.",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CineCard)
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }

                    if (audioTracks.isEmpty()) {
                        item(key = "default_audio_empty", contentType = "track_empty") {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CineCard)
                                    .padding(16.dp)
                            ) {
                                Text("Default stream audio", color = CineTextSecondary, fontSize = 14.sp)
                            }
                        }
                    } else {
                        items(audioTracks, key = { it.id }, contentType = { "audio_track" }) { track ->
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
                                }
                            )
                        }
                    }

                    item(key = "audio_decoder_mode_section", contentType = "decoder_mode_section") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        ) {
                            Text(
                                text = "AUDIO DECODER",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AudioDecoderMode.entries.forEach { mode ->
                                    CineChip(
                                        text = mode.shortLabel,
                                        isSelected = currentDecoderMode == mode,
                                        onClick = { onSelectDecoderMode(mode) }
                                    )
                                }
                            }
                            Text(
                                text = "Switching reloads audio at the current position.",
                                color = CineTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    item(key = "style_size_pos", contentType = "subtitle_style") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "TEXT SIZE (${subtitleStyleConfig.fontSizePercent}%)",
                                    color = CineTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!subtitleStyleConfig.isDefault) {
                                    CineChip(
                                        text = "Reset",
                                        isSelected = false,
                                        onClick = { subtitleSettings.resetStyleConfig() }
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CineChip(
                                    text = "Smaller −",
                                    isSelected = false,
                                    onClick = { subtitleSettings.setFontSizePercent(subtitleStyleConfig.fontSizePercent - 10) }
                                )
                                CineChip(
                                    text = "100%",
                                    isSelected = subtitleStyleConfig.fontSizePercent == 100,
                                    onClick = { subtitleSettings.setFontSizePercent(100) }
                                )
                                CineChip(
                                    text = "Larger +",
                                    isSelected = false,
                                    onClick = { subtitleSettings.setFontSizePercent(subtitleStyleConfig.fontSizePercent + 10) }
                                )
                            }

                            Text(
                                text = "POSITION (${subtitleStyleConfig.verticalPositionPercent}% from bottom)",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CineChip(
                                    text = "Lower ↓",
                                    isSelected = false,
                                    onClick = { subtitleSettings.setVerticalPositionPercent(subtitleStyleConfig.verticalPositionPercent - 5) }
                                )
                                CineChip(
                                    text = "Upper ↑",
                                    isSelected = false,
                                    onClick = { subtitleSettings.setVerticalPositionPercent(subtitleStyleConfig.verticalPositionPercent + 5) }
                                )
                                listOf(2 to "Low", 6 to "Default", 42 to "Mid", 74 to "Top").forEach { (pos, label) ->
                                    CineChip(
                                        text = label,
                                        isSelected = subtitleStyleConfig.verticalPositionPercent == pos,
                                        onClick = { subtitleSettings.setVerticalPositionPercent(pos) }
                                    )
                                }
                            }

                            Text(
                                text = "TEXT COLOR & OPACITY (${subtitleStyleConfig.textOpacityPercent}%)",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SUBTITLE_TEXT_COLOR_PRESETS.forEach { preset ->
                                    CineChip(
                                        text = preset.label,
                                        isSelected = subtitleStyleConfig.textColorId == preset.id,
                                        onClick = { subtitleSettings.setTextColor(preset.id) }
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(50, 75, 90, 100).forEach { op ->
                                    CineChip(
                                        text = "$op%",
                                        isSelected = subtitleStyleConfig.textOpacityPercent == op,
                                        onClick = { subtitleSettings.setTextOpacityPercent(op) }
                                    )
                                }
                            }

                            Text(
                                text = "BACKGROUND & OPACITY (${subtitleStyleConfig.backgroundOpacityPercent}%)",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SUBTITLE_BG_COLOR_PRESETS.forEach { preset ->
                                    CineChip(
                                        text = preset.label,
                                        isSelected = subtitleStyleConfig.backgroundColorId == preset.id &&
                                            subtitleStyleConfig.backgroundOpacityPercent > 0,
                                        onClick = { subtitleSettings.setBackgroundColor(preset.id) }
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(0, 25, 55, 75, 90, 100).forEach { op ->
                                    CineChip(
                                        text = if (op == 0) "Off" else "$op%",
                                        isSelected = subtitleStyleConfig.backgroundOpacityPercent == op,
                                        onClick = { subtitleSettings.setBackgroundOpacityPercent(op) }
                                    )
                                }
                            }

                            Text(
                                text = "EDGE & FONT",
                                color = CineTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SubtitleEdgeStyle.entries.forEach { edge ->
                                    CineChip(
                                        text = edge.label,
                                        isSelected = subtitleStyleConfig.edgeStyle == edge,
                                        onClick = { subtitleSettings.setEdgeStyle(edge) }
                                    )
                                }
                                SUBTITLE_EDGE_COLOR_PRESETS.forEach { edgeCol ->
                                    CineChip(
                                        text = "${edgeCol.label} Edge",
                                        isSelected = subtitleStyleConfig.edgeColorId == edgeCol.id,
                                        onClick = { subtitleSettings.setEdgeColor(edgeCol.id) }
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    }
                }
            }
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
    onClick: () -> Unit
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
        modifier = Modifier.fillMaxWidth()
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
                        color = if (!isSupported) Color(0xFFCF6679) else CineTextSecondary,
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
                    tint = Color(0xFFCF6679),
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
