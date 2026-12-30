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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineErrorBorder
import com.cinevault.tv.ui.theme.CineErrorContainer
import com.cinevault.tv.ui.theme.CineErrorSoft
import com.cinevault.tv.ui.theme.CineSuccessBorder
import com.cinevault.tv.ui.theme.CineSuccessContainer
import com.cinevault.tv.ui.theme.CineSuccessSoft
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.CineWarningBorder
import com.cinevault.tv.ui.theme.CineWarningContainer
import com.cinevault.tv.ui.theme.CineWarningSoft
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

internal suspend fun requestFocusUntilFocused(
    focusRequester: FocusRequester,
    isFocused: () -> Boolean,
    maxAttempts: Int = 24,
    delayMs: Long = 25L,
    isStillValid: () -> Boolean = { true }
): Boolean {
    for (attempt in 0 until maxAttempts) {
        withFrameNanos { }
        if (!isStillValid()) return false
        if (isFocused()) return true
        runCatching { focusRequester.requestFocus() }
        withFrameNanos { }
        if (isFocused()) return true
        if (attempt + 1 < maxAttempts) {
            delay(delayMs)
        }
    }
    return isFocused()
}

internal enum class SettingsCategory(
    val railTitle: String,
    val title: String,
    val description: String,
    val icon: ImageVector
) {
    APPEARANCE(
        railTitle = "General",
        title = "General & Previews",
        description = "Configure profiles and Android TV trailer preview autoplay.",
        icon = Icons.Default.Tv
    ),
    PLAYBACK(
        railTitle = "Playback",
        title = "Playback & Subtitles",
        description = "Configure HDR conversion, Details trailers, RAM streaming buffer, speed meter, audio decoder, and subtitles.",
        icon = Icons.Default.PlayArrow
    ),
    SOURCES(
        railTitle = "Sources",
        title = "Sources & Filtering",
        description = "Filter link providers, exclude formats, prioritize languages, and configure preloading.",
        icon = Icons.Default.FilterList
    ),
    ADDONS_API(
        railTitle = "Addons",
        title = "Addons & API",
        description = "Manage your TMDB key, stream & subtitle addons, and phone QR setup.",
        icon = Icons.Default.Extension
    ),
    ABOUT(
        railTitle = "About",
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
    onClick: () -> Unit,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    val bgColor: Color by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White.copy(alpha = 0.14f)
            isSelected -> Color.White.copy(alpha = 0.08f)
            else -> Color.Transparent
        },
        animationSpec = tween<Color>(durationMillis = 120),
        label = "settingsCatBg"
    )
    val borderColor: Color by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isSelected -> Color.White.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        animationSpec = tween<Color>(durationMillis = 120),
        label = "settingsCatBorder"
    )
    val borderWidth: Dp by animateDpAsState(
        targetValue = if (isFocused) 1.5.dp else 1.dp,
        animationSpec = tween<Dp>(durationMillis = 120),
        label = "settingsCatBorderWidth"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(borderWidth, borderColor, shape)
            .onFocusChanged {
                isFocused = it.hasFocus
                if (it.hasFocus) onFocused()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 11.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isSelected) CineAccentRed else Color.Transparent)
        )
        Icon(
            imageVector = category.icon,
            contentDescription = null,
            tint = if (isSelected || isFocused) Color.White else CineTextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.railTitle,
                color = if (isSelected || isFocused) Color.White else CineTextPrimary,
                fontSize = 13.5.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = CineTextSecondary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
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


internal enum class SettingsStatusTone {
    NEUTRAL,
    ACTIVE,
    WARNING,
    ERROR
}

internal data class SettingsChoiceOption<T>(
    val value: T,
    val label: String,
    val description: String? = null
)

@Composable
internal fun SettingsGroupHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp, start = 4.dp, end = 4.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = CineTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
internal fun SettingsStatusChip(
    label: String,
    tone: SettingsStatusTone = SettingsStatusTone.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val bgColor = when (tone) {
        SettingsStatusTone.NEUTRAL -> CineSurface
        SettingsStatusTone.ACTIVE -> CineSuccessContainer
        SettingsStatusTone.WARNING -> CineWarningContainer
        SettingsStatusTone.ERROR -> CineErrorContainer
    }
    val fgColor = when (tone) {
        SettingsStatusTone.NEUTRAL -> CineTextSecondary
        SettingsStatusTone.ACTIVE -> CineSuccessSoft
        SettingsStatusTone.WARNING -> CineWarningSoft
        SettingsStatusTone.ERROR -> CineErrorSoft
    }
    val borderColor = when (tone) {
        SettingsStatusTone.NEUTRAL -> CineBorder
        SettingsStatusTone.ACTIVE -> CineSuccessBorder
        SettingsStatusTone.WARNING -> CineWarningBorder
        SettingsStatusTone.ERROR -> CineErrorBorder
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SettingsRow(
    title: String,
    description: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    focusableWhenReadOnly: Boolean = true,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null && value != null,
    trailing: (@Composable () -> Unit)? = null,
    onFocusStateChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val localFocusRequester = remember { FocusRequester() }
    val shape = RoundedCornerShape(12.dp)
    val bgColor: Color by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.05f),
        animationSpec = tween(durationMillis = 120),
        label = "settingsRowBg"
    )
    val interactionMod = when {
        onClick != null && enabled -> {
            Modifier
                .focusRequester(localFocusRequester)
                .onFocusChanged {
                    isFocused = it.hasFocus
                    onFocusStateChange?.invoke(it.hasFocus)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        runCatching { localFocusRequester.requestFocus() }
                        onClick()
                    }
                )
        }
        focusableWhenReadOnly -> {
            Modifier
                .focusRequester(localFocusRequester)
                .onFocusChanged {
                    isFocused = it.hasFocus
                    onFocusStateChange?.invoke(it.hasFocus)
                }
                .focusable()
        }
        else -> Modifier
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else CineBorder,
                shape = shape
            )
            .then(interactionMod)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isFocused) Color.White else CineTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                color = CineTextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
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
        if (trailing != null) {
            trailing()
        } else {
            if (!value.isNullOrBlank()) {
                Text(
                    text = value,
                    color = if (isFocused) Color.White else CineTextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (isFocused) Color.White else CineTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onFocusStateChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    SettingsRow(
        title = title,
        description = description,
        icon = icon,
        enabled = enabled,
        showChevron = false,
        onClick = { onCheckedChange(!checked) },
        onFocusStateChange = onFocusStateChange,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = CineAccentRed,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                    uncheckedTrackColor = CineSurface,
                    uncheckedBorderColor = CineBorder
                )
            )
        },
        modifier = modifier
    )
}

@Composable
internal fun <T> SettingsChoiceDialog(
    title: String,
    description: String? = null,
    options: List<SettingsChoiceOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val selectedIndex = remember(options, selectedValue) {
        options.indexOfFirst { it.value == selectedValue }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState()
    val initialRequester = remember { FocusRequester() }
    var initialFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (options.isNotEmpty()) {
            listState.scrollToItem(selectedIndex.coerceIn(0, options.lastIndex))
        }
        requestFocusUntilFocused(
            focusRequester = initialRequester,
            isFocused = { initialFocused },
            maxAttempts = 16
        )
    }

    val dialogGlassBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color(0xE8161922),
                0.5f to Color(0xE010131A),
                1.0f to Color(0xEE0B0D12)
            )
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 520.dp)
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(dialogGlassBrush)
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                .drawWithContent {
                    drawContent()
                    drawRect(
                        color = Color.White.copy(alpha = 0.20f),
                        topLeft = Offset.Zero,
                        size = Size(size.width, 1.dp.toPx())
                    )
                }
                .padding(22.dp)
        ) {
            Text(
                text = title,
                color = CineTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = CineTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                itemsIndexed(options) { index, option ->
                    var itemFocused by remember { mutableStateOf(false) }
                    val isSelected = option.value == selectedValue
                    val itemShape = RoundedCornerShape(10.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (index == selectedIndex) Modifier.focusRequester(initialRequester) else Modifier)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (index == 0) up = FocusRequester.Cancel
                                if (index == options.lastIndex) down = FocusRequester.Cancel
                            }
                            .clip(itemShape)
                            .background(
                                when {
                                    itemFocused -> Color.White.copy(alpha = 0.16f)
                                    isSelected -> CineAccentRed.copy(alpha = 0.14f)
                                    else -> Color.White.copy(alpha = 0.05f)
                                }
                            )
                            .border(
                                width = if (itemFocused) 1.5.dp else 1.dp,
                                color = if (itemFocused) Color.White else if (isSelected) CineAccentRed.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
                                shape = itemShape
                            )
                            .onFocusChanged {
                                itemFocused = it.hasFocus
                                if (index == selectedIndex) {
                                    initialFocused = it.hasFocus
                                }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.RadioButton,
                                onClick = {
                                    onSelect(option.value)
                                    onDismiss()
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = option.label,
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!option.description.isNullOrBlank()) {
                                Text(
                                    text = option.description,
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
            }
        }
    }
}
