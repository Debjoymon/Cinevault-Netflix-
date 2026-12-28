package com.cinevault.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineErrorContainer
import com.cinevault.tv.ui.theme.CineErrorSoft
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.InterFontFamily
import java.util.Locale

data class CineProfileSwatch(
    val base: Color,
    val deep: Color,
    val highlight: Color,
    val label: String
)

val CineProfilePalette = listOf(
    CineProfileSwatch(
        base = Color(0xFF1F4E8C),
        deep = Color(0xFF0E2545),
        highlight = Color(0xFF69A8FF),
        label = "Cobalt"
    ),
    CineProfileSwatch(
        base = Color(0xFF9E6518),
        deep = Color(0xFF472A06),
        highlight = Color(0xFFF2BE63),
        label = "Amber"
    ),
    CineProfileSwatch(
        base = Color(0xFF1A6D4D),
        deep = Color(0xFF0A3223),
        highlight = Color(0xFF5AD1A0),
        label = "Emerald"
    ),
    CineProfileSwatch(
        base = Color(0xFF9E1D28),
        deep = Color(0xFF480B10),
        highlight = Color(0xFFFF727A),
        label = "Crimson"
    ),
    CineProfileSwatch(
        base = Color(0xFF5B3588),
        deep = Color(0xFF281440),
        highlight = Color(0xFFB790F2),
        label = "Plum"
    )
)

fun cineProfileSwatch(colorIndex: Int): CineProfileSwatch =
    CineProfilePalette[colorIndex.mod(CineProfilePalette.size)]

fun profileMonogram(name: String, maxChars: Int = 2): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "P"
    if (maxChars <= 1 || words.size == 1) {
        return words.first().take(1).uppercase(Locale.US)
    }
    return words.take(maxChars).joinToString("") { it.take(1) }.uppercase(Locale.US)
}

/**
 * Sharp, tonal monogram avatar tile shared between ProfileScreen and the top navigation bar.
 */
@Composable
fun CineProfileAvatar(
    name: String,
    colorIndex: Int,
    modifier: Modifier = Modifier,
    monogramSize: TextUnit = 46.sp,
    cornerRadius: Dp = 6.dp,
    maxChars: Int = 2,
    showInnerBorder: Boolean = true
) {
    val swatch = cineProfileSwatch(colorIndex)
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = remember(swatch) {
        Brush.linearGradient(
            colors = listOf(swatch.base, swatch.deep),
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    }
    val glowBrush = remember(swatch) {
        Brush.radialGradient(
            colors = listOf(swatch.highlight.copy(alpha = 0.24f), Color.Transparent),
            center = Offset(0f, 0f),
            radius = 220f
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .background(glowBrush)
            .then(
                if (showInnerBorder) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                } else {
                    Modifier
                }
            )
    ) {
        Text(
            text = profileMonogram(name, maxChars = maxChars),
            color = Color.White,
            fontFamily = InterFontFamily,
            fontSize = monogramSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = if (maxChars > 1) (-0.5).sp else 0.sp,
            maxLines = 1
        )
    }
}

enum class CineTVButtonRole {
    PRIMARY,
    SECONDARY,
    DESTRUCTIVE,
    GHOST
}

/**
 * Dark, sharp-edged cinema modal dialog designed for Android TV D-pad navigation.
 */
@Composable
fun CineTVDialog(
    title: String,
    onDismissRequest: () -> Unit,
    subtitle: String? = null,
    destructiveAccent: Boolean = false,
    maxWidth: Dp = 460.dp,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    footerStart: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(6.dp)
    val panelBrush = remember {
        Brush.verticalGradient(
            colors = listOf(CineSurfaceElevated, CineBackgroundDeep)
        )
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.80f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest
                )
                .padding(horizontal = 32.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 380.dp, max = maxWidth)
                    .fillMaxWidth()
                    .clip(shape)
                    .background(panelBrush)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = 28.dp, vertical = 26.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(2.dp)
                        .background(
                            if (destructiveAccent) CineAccentRed else Color.White.copy(alpha = 0.32f)
                        )
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = title,
                    color = CineTextPrimary,
                    fontFamily = InterFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = subtitle,
                        color = CineTextSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
                if (content != null) {
                    Spacer(Modifier.height(20.dp))
                    content()
                }
                Spacer(Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.08f))
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (footerStart != null) Arrangement.SpaceBetween else Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (footerStart != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            content = footerStart
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        content = actions
                    )
                }
            }
        }
    }
}

/**
 * Crisp, sharp-edged D-pad button for custom TV modals and profile actions.
 */
@Composable
fun CineTVDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: CineTVButtonRole = CineTVButtonRole.SECONDARY,
    enabled: Boolean = true
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)

    val containerColor = when (role) {
        CineTVButtonRole.PRIMARY -> CineSurfaceMuted
        CineTVButtonRole.SECONDARY -> CineSurfaceElevated
        CineTVButtonRole.DESTRUCTIVE -> CineErrorContainer
        CineTVButtonRole.GHOST -> Color.Transparent
    }
    val focusedContainerColor = when (role) {
        CineTVButtonRole.PRIMARY, CineTVButtonRole.SECONDARY -> Color.White
        CineTVButtonRole.DESTRUCTIVE -> CineAccentRed
        CineTVButtonRole.GHOST -> Color.White.copy(alpha = 0.14f)
    }
    val borderColor = when (role) {
        CineTVButtonRole.PRIMARY -> Color.White.copy(alpha = 0.24f)
        CineTVButtonRole.SECONDARY -> Color.White.copy(alpha = 0.16f)
        CineTVButtonRole.DESTRUCTIVE -> CineAccentRed.copy(alpha = 0.48f)
        CineTVButtonRole.GHOST -> Color.Transparent
    }
    val textColor = when {
        isFocused && (role == CineTVButtonRole.PRIMARY || role == CineTVButtonRole.SECONDARY) -> CineObsidian
        isFocused -> Color.White
        role == CineTVButtonRole.DESTRUCTIVE -> CineErrorSoft
        role == CineTVButtonRole.GHOST -> CineTextSecondary
        else -> CineTextPrimary
    }

    CineInteractiveSurface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = shape,
        containerColor = containerColor,
        focusedContainerColor = focusedContainerColor,
        borderWidth = 1.dp,
        borderColor = borderColor,
        focusedBorderWidth = 2.dp,
        focusedBorderColor = Color.White,
        glowColor = Color.Transparent,
        focusedScale = 1.03f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 4.dp,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.alpha(if (enabled) 1f else 0.40f)
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            fontWeight = if (role == CineTVButtonRole.PRIMARY || isFocused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp)
        )
    }
}
