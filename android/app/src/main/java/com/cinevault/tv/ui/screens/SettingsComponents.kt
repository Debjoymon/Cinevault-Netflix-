package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.network.AddonService
import com.cinevault.tv.network.CompanionSetupServer
import com.cinevault.tv.network.SetupAddonInfo
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.LibassRenderMode
import com.cinevault.tv.player.SOURCE_LANGUAGE_OPTIONS
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_LANGUAGE_OPTIONS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SourceExcludeTag
import com.cinevault.tv.player.SourceSortPriority
import com.cinevault.tv.player.SubtitleColorPreset
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.player.isLibassAvailable
import com.cinevault.tv.ui.components.CineChip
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
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class SettingsCategory(
    val title: String,
    val description: String,
    val icon: ImageVector
) {
    APPEARANCE(
        title = "Appearance & Previews",
        description = "Configure Android TV trailer preview autoplay behavior.",
        icon = Icons.Default.Tv
    ),
    PLAYBACK(
        title = "Playback, Audio & Subtitles",
        description = "Configure audio decoder priority, HDMI passthrough, libass renderer, and preferred subtitle language.",
        icon = Icons.Default.Audiotrack
    ),
    SOURCES(
        title = "Sources & Filtering",
        description = "Exclude DV/HDR/resolutions, prioritize languages, sort by size, and toggle auto-play.",
        icon = Icons.Default.FilterList
    ),
    ADDONS_API(
        title = "Addons & API",
        description = "Manage your TMDB key, Stremio stream & subtitle addons, and phone QR setup.",
        icon = Icons.Default.Extension
    ),
    ABOUT(
        title = "About & Engine",
        description = "View Media3 ExoPlayer capabilities and open-source licences.",
        icon = Icons.Default.Info
    )
}

@Composable
internal fun SettingsCategoryRow(
    category: SettingsCategory,
    subtitle: String,
    isSelected: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val bgColor: Color by animateColorAsState(
        targetValue = when {
            isSelected -> CineSurface
            isFocused -> CineCard
            else -> Color.Transparent
        },
        animationSpec = tween<Color>(durationMillis = 150),
        label = "settingsCatBg"
    )
    val borderColor: Color by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> Color.White.copy(alpha = 0.22f)
            else -> if (showChevron) CineBorder else Color.Transparent
        },
        animationSpec = tween<Color>(durationMillis = 150),
        label = "settingsCatBorder"
    )
    val borderWidth: Dp by animateDpAsState(
        targetValue = if (isFocused) 2.dp else 1.dp,
        animationSpec = tween<Dp>(durationMillis = 150),
        label = "settingsCatBorderWidth"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (showChevron && !isFocused && !isSelected) CineCard else bgColor)
            .border(borderWidth, borderColor, shape)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = if (showChevron) 64.dp else 56.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (!showChevron) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isSelected) CineAccentRed else Color.Transparent)
            )
        }
        Icon(
            imageVector = category.icon,
            contentDescription = null,
            tint = if (isSelected || isFocused) Color.White else CineTextSecondary,
            modifier = Modifier.size(21.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.title,
                color = if (isSelected || isFocused) Color.White else CineTextPrimary,
                fontSize = 15.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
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
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = CineTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun CompanionConnectionDetails(
    setupUrl: String,
    fallbackUrls: List<String>,
    pin: String,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        Text(text = "Open in your phone browser:", color = CineTextSecondary, fontSize = 13.sp)
        Text(
            text = setupUrl,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (fallbackUrls.isNotEmpty()) {
            Text(
                text = "Fallback: ${fallbackUrls.joinToString(" · ")}",
                color = CineTextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = "SECURITY PIN FOR PHONE", color = CineTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(
            text = pin,
            color = CineAccentRed,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 6.sp
        )
        Text(
            text = "Stops automatically when you tap Finish Setup or leave Settings.",
            color = CineTextSecondary,
            fontSize = 12.sp
        )
    }
}

@Composable
internal fun QrCodeView(content: String, modifier: Modifier = Modifier) {
    val matrix = remember(content) {
        runCatching { QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 48, 48) }.getOrNull()
    }
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(10.dp)
    ) {
        val m = matrix ?: return@Canvas
        val cellW = size.width / m.width
        val cellH = size.height / m.height
        for (y in 0 until m.height) {
            for (x in 0 until m.width) {
                if (m.get(x, y)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x * cellW, y * cellH),
                        size = Size(cellW + 0.5f, cellH + 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun EngineSpecRow(title: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CineSurface.copy(alpha = 0.5f))
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            color = CineTextSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(0.32f)
                .wrapContentHeight()
        )
        Text(
            text = value,
            color = CineTextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .weight(0.68f)
                .wrapContentHeight()
        )
    }
}
@Composable
internal fun SubtitleColorSwatchChip(
    preset: SubtitleColorPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val chipShape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .tvFocusHighlight(
                isFocused = focused,
                shape = chipShape,
                glowColor = Color.White,
                focusedScale = 1.05f,
                focusedElevation = 10.dp,
                restingElevation = 0.dp,
                isPill = true,
                pulseGlow = false
            )
            .clip(chipShape)
            .background(
                when {
                    isSelected -> CineAccentRed.copy(alpha = 0.22f)
                    focused -> CineSurface
                    else -> CineObsidian
                }
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    isSelected -> CineAccentRed
                    else -> CineBorder
                },
                shape = chipShape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(preset.toComposeColor(100))
                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
        )
        Text(
            text = preset.label,
            color = if (isSelected || focused) Color.White else CineTextSecondary,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

