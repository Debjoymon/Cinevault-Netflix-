package com.cinevault.tv.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineError
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

internal val GlassDrawerBackground = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color(0xA814171F),
        0.5f to Color(0x8C0E1117),
        1.0f to Color(0xB30B0D12)
    )
)

internal val GlassDrawerBorderBrush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.White.copy(alpha = 0.28f),
        0.35f to Color.White.copy(alpha = 0.14f),
        1.0f to Color.White.copy(alpha = 0.08f)
    )
)

internal val GlassDrawerSpecularRim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.22f to Color.White.copy(alpha = 0.28f),
        0.50f to Color.White.copy(alpha = 0.36f),
        0.78f to Color.White.copy(alpha = 0.28f),
        1.0f to Color.Transparent
    )
)

internal val GlassRowResting = Color.White.copy(alpha = 0.06f)
internal val GlassRowFocused = Color.White.copy(alpha = 0.18f)
internal val GlassRowBorder = Color.White.copy(alpha = 0.12f)
internal val GlassDrawerShape = RoundedCornerShape(18.dp)
internal val GlassTabContainerShape = RoundedCornerShape(10.dp)
internal val GlassTabItemShape = RoundedCornerShape(8.dp)

@Composable
internal fun GlassDrawerButton(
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
internal fun GlassDrawerChip(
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
internal fun GlassTrackTabButton(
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

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubtitleSettingRow(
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
internal fun SubtitleColorChip(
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
                    val lines = subtitle.split('\n').filter { it.isNotBlank() }
                    if (lines.size >= 2) {
                        Text(
                            text = lines[0],
                            color = if (!isSupported) CineError else CineTextPrimary.copy(alpha = 0.84f),
                            fontSize = 8.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = lines[1],
                            color = if (!isSupported) CineError else CineTextSecondary,
                            fontSize = 7.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = subtitle,
                            color = if (!isSupported) CineError else CineTextSecondary,
                            fontSize = 8.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
