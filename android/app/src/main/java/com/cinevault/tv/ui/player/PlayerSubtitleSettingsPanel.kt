package com.cinevault.tv.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_STYLE_PRESETS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun SubtitleSettingsPanel(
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
