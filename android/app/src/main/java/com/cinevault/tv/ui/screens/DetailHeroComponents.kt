@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurfaceControl
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily

@Composable
internal fun DetailFallbackTitle(
    title: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Text(
        text = title,
        color = Color.White,
        fontSize = if (compact) 26.sp else 32.sp,
        lineHeight = if (compact) 30.sp else 38.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = DisplayFontFamily,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Resolved poster-dominant accent shared with Details overlays (Cast, Episodes/Trailers,
 * More Like This, Reviews). `null` outside the Details overlays so other screens keep white focus.
 */
internal val LocalDetailAccent = compositionLocalOf<Color?> { null }

@Composable
internal fun detailFocusAccent(fallback: Color = Color.White): Color =
    LocalDetailAccent.current ?: fallback

/** Opaque tinted-glass fill for a focused overlay row/tab. */
internal fun detailFocusedGlass(accent: Color): Color =
    accent.copy(alpha = 0.30f).compositeOver(CineObsidian)

/** Soft tinted fill for a selected (non-focused) overlay row/tab or active section pill. */
internal fun detailSelectedGlass(accent: Color): Color =
    accent.copy(alpha = 0.18f).compositeOver(CineSurfaceControl.copy(alpha = 0.85f))

/** Pure draw-phase ambient poster glow shared behind all Details overlays. */
@Composable
internal fun DetailOverlayAmbientGlow(
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.drawBehind {
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to accent.copy(alpha = 0.18f),
                        0.48f to accent.copy(alpha = 0.07f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.72f),
                    radius = size.maxDimension * 0.62f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to accent.copy(alpha = 0.09f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(size.width * 0.86f, size.height * 0.16f),
                    radius = size.maxDimension * 0.42f
                )
            )
        }
    )
}

internal fun resolveDetailActionAccent(accentColor: Color?): Color {
    if (accentColor == null) return CineAccentRed
    val chroma = maxOf(accentColor.red, accentColor.green, accentColor.blue) -
        minOf(accentColor.red, accentColor.green, accentColor.blue)
    if (chroma < 0.10f) return CineAccentRed
    return if (accentColor.luminance() < 0.16f) {
        lightenToMinLuminance(accentColor, 0.16f)
    } else {
        accentColor
    }
}

private fun resolvePrimaryPlayAccent(accentColor: Color?): Color {
    if (accentColor == null) return CineAccentRed
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(accentColor.toArgb(), hsv)
    val hue = hsv[0]
    val sat = hsv[1]
    val value = hsv[2]

    val adjusted = if (sat < 0.22f) {
        // Dull or near-achromatic accent: lift into a bright, clearly visible tint on dark backgrounds
        val liftedSat = (sat * 0.85f).coerceIn(0f, 0.18f)
        val liftedVal = value.coerceAtLeast(0.78f)
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, liftedSat, liftedVal)))
    } else {
        // Chromatic accent: gently lift dull saturation and dark value so the button pops cleanly
        val liftedSat = if (sat < 0.45f) (sat + 0.14f).coerceAtMost(0.55f) else sat
        val liftedVal = value.coerceAtLeast(0.72f)
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, liftedSat, liftedVal)))
    }

    val minLuminance = when {
        sat < 0.22f -> 0.48f
        sat < 0.45f -> 0.24f
        else -> 0.18f
    }
    return if (adjusted.luminance() >= minLuminance) {
        adjusted
    } else {
        lightenToMinLuminance(adjusted, minLuminance)
    }
}

private fun lightenToMinLuminance(color: Color, minLuminance: Float): Color {
    var low = 0f
    var high = 1f
    repeat(16) {
        val mid = (low + high) * 0.5f
        val candidate = Color(
            red = color.red + (1f - color.red) * mid,
            green = color.green + (1f - color.green) * mid,
            blue = color.blue + (1f - color.blue) * mid,
            alpha = 1f
        )
        if (candidate.luminance() < minLuminance) low = mid else high = mid
    }
    return Color(
        red = color.red + (1f - color.red) * high,
        green = color.green + (1f - color.green) * high,
        blue = color.blue + (1f - color.blue) * high,
        alpha = 1f
    )
}

private fun choosePlayButtonForeground(background: Color): Color =
    if (background.luminance() > 0.24f) Color.Black else Color.White

@Composable
internal fun DetailActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 44.dp,
    accentColor: Color? = null,
    isPrimary: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val resolvedAccent = if (isPrimary) {
        resolvePrimaryPlayAccent(accentColor)
    } else {
        resolveDetailActionAccent(accentColor)
    }
    val animatedAccent by animateColorAsState(
        targetValue = resolvedAccent,
        animationSpec = tween(durationMillis = 220),
        label = "detailActionAccent"
    )
    val primaryFg = choosePlayButtonForeground(resolvedAccent)
    val scaleState = animateFloatAsState(
        targetValue = if (isFocused) 1.02f else 1.0f,
        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
        label = "detailActionScale"
    )
    val focusProgress = animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
        label = "detailActionFocusProgress"
    )
    val scrimBgColor by animateColorAsState(
        targetValue = when {
            isFocused && !isPrimary -> CineObsidian.copy(alpha = 0.44f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 110),
        label = "detailActionScrimBg"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isPrimary -> resolvedAccent
            isFocused -> resolvedAccent.copy(alpha = 0.24f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 110),
        label = "detailActionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused && isPrimary -> Color.White
            isFocused -> resolvedAccent.copy(alpha = 0.86f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 110),
        label = "detailActionBorder"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            isPrimary -> primaryFg
            isFocused -> Color.White
            else -> Color.White.copy(alpha = 0.68f)
        },
        animationSpec = tween(durationMillis = 110),
        label = "detailActionFg"
    )
    val borderWidth = if (isFocused) 1.5.dp else 0.dp
    val shape = CineShapes.Control

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .zIndex(if (isFocused) 10f else 0f)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .height(buttonHeight)
            .drawBehind {
                val p = focusProgress.value
                if (!isPrimary && p > 0.01f && size.minDimension > 0f) {
                    val spread = 6.dp.toPx()
                    val glowAlpha = 0.16f * p
                    val radius = 8.dp.toPx() + spread
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to animatedAccent.copy(alpha = glowAlpha),
                                0.65f to animatedAccent.copy(alpha = glowAlpha * 0.28f),
                                1.0f to Color.Transparent
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = (size.maxDimension * 0.6f) + spread
                        ),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2f, size.height + spread * 2f),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
            .clip(shape)
            .then(if (scrimBgColor.alpha > 0f) Modifier.background(scrimBgColor, shape) else Modifier)
            .background(bgColor, shape)
            .then(
                if (borderWidth > 0.dp && borderColor.alpha > 0f) {
                    Modifier.border(borderWidth, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .drawWithContent {
                drawContent()
                val p = focusProgress.value
                if (!isPrimary && p > 0.01f && size.minDimension > 0f) {
                    val railWidth = 3.dp.toPx()
                    drawRect(
                        color = animatedAccent.copy(alpha = 0.96f * p),
                        topLeft = Offset(0f, 0f),
                        size = Size(railWidth, size.height)
                    )
                }
            }
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    color = if (isPrimary && primaryFg == Color.Black) {
                        Color.Black.copy(alpha = 0.16f)
                    } else {
                        Color.White.copy(alpha = 0.20f)
                    }
                ),
                role = Role.Button,
                onClick = onClick
            )
            .padding(start = 14.dp, end = 18.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = text,
            color = fgColor,
            fontSize = 15.5.sp,
            fontWeight = if (isFocused || isPrimary) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DetailHeroCircleButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    subtle: Boolean = false,
    ghostResting: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val restingBg = when {
        isActive -> CineAccentRed
        ghostResting -> Color.Transparent
        else -> Color.Black.copy(alpha = 0.42f)
    }
    val restingFg = when {
        isActive -> CineOnAccent
        subtle -> Color.White.copy(alpha = 0.72f)
        ghostResting -> Color.White.copy(alpha = 0.86f)
        else -> Color.White.copy(alpha = 0.94f)
    }
    val restingBorder = when {
        isActive -> CineAccentRed
        ghostResting -> Color.Transparent
        subtle -> Color.White.copy(alpha = 0.34f)
        else -> Color.White.copy(alpha = 0.54f)
    }

    CineInteractiveSurface(
        onClick = onClick,
        shape = CircleShape,
        containerColor = restingBg,
        focusedContainerColor = if (isActive) CineAccentRed else Color.White.copy(alpha = 0.22f),
        borderWidth = if (isFocused) 2.5.dp else if (ghostResting && !isActive) 0.dp else 1.5.dp,
        borderColor = if (isFocused) Color.White else restingBorder,
        glowColor = Color.Transparent,
        focusedScale = 1.06f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        isCircle = true,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isFocused && !isActive) Color.White else restingFg,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
internal fun DetailSpecBadge(
    text: String,
    highlighted: Boolean = false,
    filled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val badgeShape = RoundedCornerShape(3.dp)
    val bgModifier = if (filled) {
        Modifier.background(Color.White.copy(alpha = 0.24f), badgeShape)
    } else {
        Modifier.border(
            width = 1.dp,
            color = if (highlighted) Color.White.copy(alpha = 0.45f) else CineBorder,
            shape = badgeShape
        )
    }
    Text(
        text = text,
        color = if (filled || highlighted) Color.White else CineTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier
            .clip(badgeShape)
            .then(bgModifier)
            .padding(horizontal = 6.dp, vertical = 1.5.dp)
    )
}

@Composable
internal fun DetailSpecIconBadge(
    text: String,
    icon: ImageVector? = null,
    accentColor: Color? = null,
    filled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val badgeShape = RoundedCornerShape(3.dp)
    val borderColor = accentColor?.copy(alpha = 0.72f) ?: Color.White.copy(alpha = 0.36f)
    val bgColor = when {
        filled && accentColor != null -> accentColor.copy(alpha = 0.22f)
        filled -> Color.White.copy(alpha = 0.22f)
        accentColor != null -> accentColor.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val fgColor = accentColor ?: Color.White.copy(alpha = 0.94f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(badgeShape)
            .background(bgColor, badgeShape)
            .border(width = 1.dp, color = borderColor, shape = badgeShape)
            .padding(horizontal = 6.dp, vertical = 1.5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            color = fgColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
