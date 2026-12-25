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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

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
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
internal fun DetailActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 44.dp
) {
    var isFocused by remember { mutableStateOf(false) }
    val scaleState = animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1.0f,
        animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing),
        label = "detailActionScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color.White else Color.Transparent,
        animationSpec = tween(durationMillis = 95),
        label = "detailActionBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isFocused) Color.Black else Color.White.copy(alpha = 0.68f),
        animationSpec = tween(durationMillis = 95),
        label = "detailActionFg"
    )
    val shape = RoundedCornerShape(5.dp)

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
            .clip(shape)
            .background(bgColor, shape)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = Color.Black.copy(alpha = 0.16f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp)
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
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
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
        isActive -> Color.White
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
internal fun DetailLabeledLine(
    label: String,
    value: String
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = CineTextSecondary)) {
                append(label)
            }
            withStyle(SpanStyle(color = CineTextPrimary)) {
                append(value)
            }
        },
        fontSize = 13.sp,
        lineHeight = 19.sp
    )
}

@Composable
internal fun DetailInlineItalicToggle(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scaleState = animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "detailInlineToggleScale"
    )
    val shape = RoundedCornerShape(4.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .zIndex(if (isFocused) 8f else 0f)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                if (isFocused) {
                    val pad = 3.dp.toPx()
                    drawRoundRect(
                        color = CineSurface,
                        topLeft = Offset(-pad, -pad / 2f),
                        size = Size(size.width + pad * 2f, size.height + pad),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(-pad, -pad / 2f),
                        size = Size(size.width + pad * 2f, size.height + pad),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
