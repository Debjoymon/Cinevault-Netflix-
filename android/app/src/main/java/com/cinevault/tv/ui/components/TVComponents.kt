package com.cinevault.tv.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.LocalTrailerPreviewPlayerHolder
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.cinevault.tv.model.LibraryEntry
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineSurfaceSubtle
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

private const val TV_LONG_PRESS_MS = 550L

private val PosterFallbackGradient = Brush.linearGradient(
    listOf(CineSurfaceElevated, CineBackgroundDeep)
)

/**
 * Shared single-timer shimmer phase for dark cinema loading skeletons.
 * Read strictly in the draw phase via [Modifier.cineShimmer] for zero per-frame recomposition.
 */
@Composable
fun rememberCineShimmerPhase(): State<Float> {
    val transition = rememberInfiniteTransition(label = "cineDarkShimmer")
    return transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cineDarkShimmerPhase"
    )
}

fun Modifier.cineShimmer(
    phaseProvider: () -> Float,
    baseColor: Color = CineSurfaceSubtle,
    highlightColor: Color = CineSurfaceHover
): Modifier = this.drawBehind {
    val p = phaseProvider()
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val bandWidth = (w * 0.85f).coerceAtLeast(120.dp.toPx())
    val centerX = p * (w + bandWidth) - (bandWidth * 0.5f)
    drawRect(color = baseColor)
    drawRect(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.45f to highlightColor.copy(alpha = 0.82f),
                0.55f to highlightColor,
                1.0f to Color.Transparent
            ),
            start = Offset(centerX - bandWidth * 0.5f, 0f),
            end = Offset(centerX + bandWidth * 0.5f, h * 0.36f)
        )
    )
}

/**
 * Custom Android TV D-pad focus animation modifier adding spring scaling
 * with zero outer glow or elevation shadow.
 */
@Composable
fun Modifier.tvFocusHighlight(
    isFocused: Boolean,
    shape: Shape,
    glowColor: Color = Color.White,
    focusedScale: Float = 1.05f,
    focusedElevation: Dp = 0.dp,
    restingElevation: Dp = 0.dp,
    cornerRadius: Dp = 8.dp,
    isCircle: Boolean = false,
    isPill: Boolean = false,
    pulseGlow: Boolean = false
): Modifier {
    val scaleState = animateFloatAsState(
        targetValue = if (isFocused) focusedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 800f,
            visibilityThreshold = 0.004f
        ),
        label = "tvFocusScale"
    )
    val haloProgress = animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 800f,
            visibilityThreshold = 0.008f
        ),
        label = "tvFocusHalo"
    )

    return this
        .zIndex(if (isFocused) 10f else 0f)
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
            shadowElevation = 0f
            this.shape = shape
            clip = false
        }
        .drawBehind {
            val p = haloProgress.value
            if (p > 0.01f && glowColor.alpha > 0f && size.minDimension > 0f) {
                val baseRadius = if (isCircle) size.minDimension / 2f else cornerRadius.toPx()
                val outerSpread = 12.dp.toPx()
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to glowColor.copy(alpha = 0.22f * p),
                            0.62f to glowColor.copy(alpha = 0.06f * p),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = (size.maxDimension * 0.65f) + outerSpread
                    ),
                    topLeft = Offset(-outerSpread, -outerSpread),
                    size = Size(size.width + outerSpread * 2f, size.height + outerSpread * 2f),
                    cornerRadius = CornerRadius(baseRadius + outerSpread, baseRadius + outerSpread)
                )
                val innerSpread = 4.dp.toPx()
                drawRoundRect(
                    color = glowColor.copy(alpha = 0.15f * p),
                    topLeft = Offset(-innerSpread, -innerSpread),
                    size = Size(size.width + innerSpread * 2f, size.height + innerSpread * 2f),
                    cornerRadius = CornerRadius(baseRadius + innerSpread, baseRadius + innerSpread)
                )
            }
        }
}

/**
 * Prevents single-line text fields on Android TV from trapping D-pad focus and ensures
 * Back closes the on-screen keyboard first before dismissing a dialog or navigating away.
 */
@Composable
fun Modifier.tvTextFieldFocusEscape(
    allowVerticalEscape: Boolean = true,
    allowUpEscape: Boolean = allowVerticalEscape,
    allowDownEscape: Boolean = allowVerticalEscape,
    onHorizontalEscape: ((FocusDirection) -> Boolean)? = null
): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current

    return this.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val imeVisible = ViewCompat.getRootWindowInsets(view)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        when (event.key) {
            Key.Back, Key.Escape -> {
                if (imeVisible) {
                    keyboardController?.hide()
                    true
                } else {
                    false
                }
            }
            Key.DirectionDown -> {
                if (allowDownEscape) {
                    if (imeVisible) keyboardController?.hide()
                    focusManager.moveFocus(FocusDirection.Down)
                    true
                } else {
                    !imeVisible
                }
            }
            Key.DirectionUp -> {
                if (allowUpEscape) {
                    if (imeVisible) keyboardController?.hide()
                    focusManager.moveFocus(FocusDirection.Up)
                    true
                } else {
                    !imeVisible
                }
            }
            Key.DirectionLeft -> if (!imeVisible) onHorizontalEscape?.invoke(FocusDirection.Left) ?: false else false
            Key.DirectionRight -> if (!imeVisible) onHorizontalEscape?.invoke(FocusDirection.Right) ?: false else false
            else -> false
        }
    }
}

/**
 * Universal interactive surface supporting mouse clicks, touch taps, long-press,
 * and Android TV D-pad focus + Enter/DPAD_CENTER events.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CineInteractiveSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(8.dp),
    containerColor: Color = CineCard,
    focusedContainerColor: Color = containerColor,
    borderWidth: Dp = 1.dp,
    borderColor: Color = CineBorder,
    focusedBorderWidth: Dp = 2.5.dp,
    focusedBorderColor: Color? = null,
    glowColor: Color = Color.Transparent,
    focusedScale: Float = 1.05f,
    focusedElevation: Dp = 0.dp,
    restingElevation: Dp = 0.dp,
    cornerRadius: Dp = 8.dp,
    isCircle: Boolean = false,
    isPill: Boolean = false,
    pulseGlow: Boolean = false,
    specularHighlight: Boolean = false,
    onFocusStateChange: ((Boolean) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    var selectPressed by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongClick by rememberUpdatedState(onLongClick)
    val latestEnabled by rememberUpdatedState(enabled)

    DisposableEffect(Unit) {
        onDispose {
            selectPressed = false
            longPressTriggered = false
            longPressJob?.cancel()
            longPressJob = null
        }
    }

    val effectiveFocused = isFocused && enabled
    val activeBgColor = if (effectiveFocused) focusedContainerColor else containerColor
    val activeBorderWidth = if (effectiveFocused) focusedBorderWidth else borderWidth
    val activeBorderColor = if (effectiveFocused) {
        focusedBorderColor ?: if (activeBgColor.alpha > 0.7f && activeBgColor.luminance() > 0.78f) {
            CineAccentRed
        } else {
            Color.White
        }
    } else {
        borderColor
    }

    val tvLongPressModifier = if (onLongClick != null) {
        Modifier.onPreviewKeyEvent { event ->
            val isSelectKey = event.key == Key.DirectionCenter ||
                event.key == Key.Enter ||
                event.key == Key.NumPadEnter
            if (!isSelectKey) return@onPreviewKeyEvent false
            when (event.type) {
                KeyEventType.KeyDown -> {
                    if (!latestEnabled) return@onPreviewKeyEvent false
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        selectPressed = true
                        longPressTriggered = false
                        longPressJob?.cancel()
                        longPressJob = scope.launch {
                            delay(TV_LONG_PRESS_MS)
                            if (selectPressed && isFocused) {
                                longPressTriggered = true
                                selectPressed = false
                                latestOnLongClick?.invoke()
                            }
                        }
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    val wasPressed = selectPressed
                    val wasLong = longPressTriggered
                    selectPressed = false
                    longPressTriggered = false
                    if (wasPressed && !wasLong && latestEnabled) {
                        latestOnClick()
                    }
                    true
                }
                else -> false
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .tvFocusHighlight(
                isFocused = effectiveFocused,
                shape = shape,
                glowColor = glowColor,
                focusedScale = focusedScale,
                focusedElevation = focusedElevation,
                restingElevation = restingElevation,
                cornerRadius = cornerRadius,
                isCircle = isCircle,
                isPill = isPill,
                pulseGlow = pulseGlow
            )
            .clip(shape)
            .then(if (activeBgColor.alpha > 0f) Modifier.background(activeBgColor) else Modifier)
            .drawWithContent {
                drawContent()
                if (effectiveFocused && specularHighlight && size.minDimension > 0f) {
                    val sheenHeight = (size.height * 0.22f).coerceAtMost(56.dp.toPx())
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White.copy(alpha = 0.24f),
                                0.20f to Color.White.copy(alpha = 0.07f),
                                1.0f to Color.Transparent
                            ),
                            startY = 0f,
                            endY = sheenHeight
                        ),
                        size = Size(size.width, sheenHeight)
                    )
                    val rimHeight = 1.dp.toPx()
                    drawRect(
                        color = Color.White.copy(alpha = 0.42f),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, rimHeight)
                    )
                }
                val bw = activeBorderWidth.toPx()
                if (bw > 0f && activeBorderColor.alpha > 0f && size.minDimension > bw) {
                    val half = bw / 2f
                    inset(half) {
                        drawOutline(
                            outline = shape.createOutline(size, layoutDirection, this),
                            color = activeBorderColor,
                            style = Stroke(width = bw)
                        )
                    }
                }
            }
            .onFocusChanged { state ->
                val focused = state.hasFocus
                isFocused = focused
                if (!focused) {
                    longPressJob?.cancel()
                    longPressJob = null
                    selectPressed = false
                    longPressTriggered = false
                }
                onFocusStateChange?.invoke(focused)
            }
            .then(tvLongPressModifier)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.20f)),
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        content = content
    )
}

@Composable
fun CineTVButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = false,
    accentColor: Color = CineAccentRed,
    glowColor: Color = Color.White,
    enabled: Boolean = true
) {
    val container = if (isPrimary) accentColor else CineSurface
    val primaryContent = if (accentColor.luminance() > 0.35f) CineObsidian else Color.White
    val content = if (isPrimary) primaryContent else CineTextPrimary
    val pillShape = CineShapes.Control

    CineInteractiveSurface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = pillShape,
        containerColor = if (enabled) container else container.copy(alpha = 0.55f),
        focusedContainerColor = if (isPrimary) accentColor else CineSurface.copy(alpha = 0.98f),
        borderWidth = 1.dp,
        borderColor = if (isPrimary) Color.Transparent else CineBorder,
        glowColor = glowColor,
        focusedScale = 1.05f,
        focusedElevation = 16.dp,
        isPill = true,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                color = content,
                fontSize = 14.sp,
                fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CineTVIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    isActive: Boolean = false,
    accentColor: Color = CineAccentRed
) {
    val bg = if (isActive) accentColor else CineSurface.copy(alpha = 0.85f)
    val activeFg = if (accentColor.luminance() > 0.35f) CineObsidian else Color.White
    val fg = if (isActive) activeFg else CineTextPrimary

    CineInteractiveSurface(
        onClick = onClick,
        shape = CircleShape,
        containerColor = bg,
        focusedContainerColor = bg,
        borderWidth = 1.dp,
        borderColor = if (isActive) accentColor else CineBorder,
        glowColor = Color.White,
        focusedScale = 1.05f,
        focusedElevation = 16.dp,
        isCircle = true,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(size * 0.48f))
        }
    }
}

@Composable
fun CineChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = CineAccentRed
) {
    val pillShape = CineShapes.Control
    val selectedContentColor = if (accentColor.luminance() > 0.35f) CineObsidian else Color.White

    CineInteractiveSurface(
        onClick = onClick,
        shape = pillShape,
        containerColor = if (isSelected) accentColor else CineCard,
        focusedContainerColor = if (isSelected) accentColor else CineSurface,
        borderWidth = 1.dp,
        borderColor = if (isSelected) accentColor else CineBorder,
        glowColor = Color.White,
        focusedScale = 1.05f,
        focusedElevation = 14.dp,
        isPill = true,
        pulseGlow = false,
        modifier = modifier
    ) {
        Text(
            text = text,
            color = if (isSelected) selectedContentColor else CineTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

@Composable
fun CineSeasonDropdown(
    seasonNumbers: List<Int>,
    selectedSeason: Int,
    onSelectSeason: (Int) -> Unit,
    modifier: Modifier = Modifier,
    triggerModifier: Modifier = Modifier,
    triggerFocusRequester: FocusRequester? = null,
    isActive: Boolean = true,
    accentColor: Color = CineAccentRed
) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var isTriggerFocused by remember { mutableStateOf(false) }
    val fallbackTriggerRequester = remember { FocusRequester() }
    val resolvedTriggerRequester = triggerFocusRequester ?: fallbackTriggerRequester
    val selectedItemFocusRequester = remember { FocusRequester() }
    val triggerShape = RoundedCornerShape(8.dp)

    fun closeMenu() {
        expanded = false
        scope.launch {
            withFrameNanos { }
            runCatching { resolvedTriggerRequester.requestFocus() }
        }
    }

    LaunchedEffect(isActive) {
        if (!isActive && expanded) {
            expanded = false
        }
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            repeat(2) {
                withFrameNanos { }
                val focused = runCatching {
                    selectedItemFocusRequester.requestFocus()
                    true
                }.getOrDefault(false)
                if (focused) return@LaunchedEffect
            }
        }
    }

    Box(modifier = modifier) {
        CineInteractiveSurface(
            onClick = {
                if (seasonNumbers.isNotEmpty()) {
                    expanded = !expanded
                }
            },
            shape = triggerShape,
            containerColor = CineCard,
            focusedContainerColor = CineSurface,
            borderWidth = 1.dp,
            borderColor = if (expanded) accentColor else CineBorder,
            glowColor = accentColor,
            focusedScale = 1.04f,
            focusedElevation = 12.dp,
            restingElevation = 0.dp,
            cornerRadius = 8.dp,
            onFocusStateChange = { isTriggerFocused = it },
            modifier = triggerModifier.focusRequester(resolvedTriggerRequester)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "Season $selectedSeason",
                    color = if (isTriggerFocused || expanded) Color.White else CineTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Close seasons menu" else "Select season",
                    tint = if (isTriggerFocused || expanded) Color.White else CineTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { closeMenu() },
            offset = DpOffset(0.dp, 6.dp),
            shape = RoundedCornerShape(10.dp),
            containerColor = CineSurface,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, CineBorder),
            modifier = Modifier
                .widthIn(min = 168.dp)
                .heightIn(max = 320.dp)
        ) {
            val activeFocusSeason = if (selectedSeason in seasonNumbers) selectedSeason else seasonNumbers.firstOrNull()
            seasonNumbers.forEach { seasonNum ->
                key(seasonNum) {
                    val isSelected = seasonNum == selectedSeason
                    var isItemFocused by remember { mutableStateOf(false) }
                    val itemShape = RoundedCornerShape(6.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .then(
                                if (seasonNum == activeFocusSeason) {
                                    Modifier.focusRequester(selectedItemFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .clip(itemShape)
                            .background(
                                when {
                                    isItemFocused -> Color.White.copy(alpha = 0.16f)
                                    isSelected -> accentColor.copy(alpha = 0.14f)
                                    else -> Color.Transparent
                                }
                            )
                            .then(
                                if (isItemFocused) Modifier.border(2.dp, Color.White, itemShape)
                                else Modifier
                            )
                            .onFocusChanged { isItemFocused = it.hasFocus }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = accentColor.copy(alpha = 0.25f)),
                                role = Role.Button,
                                onClick = {
                                    closeMenu()
                                    if (!isSelected) onSelectSeason(seasonNum)
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Season $seasonNum",
                            color = when {
                                isItemFocused -> Color.White
                                isSelected -> accentColor
                                else -> CineTextPrimary
                            },
                            fontSize = 14.sp,
                            fontWeight = if (isSelected || isItemFocused) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = if (isItemFocused) Color.White else accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CineFilterDropdown(
    label: String,
    selectedOption: String,
    options: List<String>,
    onSelectOption: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedDisplayText: String = selectedOption,
    triggerModifier: Modifier = Modifier,
    triggerFocusRequester: FocusRequester? = null,
    isActive: Boolean = true,
    isFiltered: Boolean = false,
    compact: Boolean = false,
    accentColor: Color = CineAccentRed,
    optionBadge: ((String) -> String?)? = null
) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var isTriggerFocused by remember { mutableStateOf(false) }
    val fallbackTriggerRequester = remember { FocusRequester() }
    val resolvedTriggerRequester = triggerFocusRequester ?: fallbackTriggerRequester
    val selectedItemFocusRequester = remember { FocusRequester() }
    val triggerShape = RoundedCornerShape(8.dp)

    fun closeMenu() {
        expanded = false
        scope.launch {
            withFrameNanos { }
            runCatching { resolvedTriggerRequester.requestFocus() }
        }
    }

    LaunchedEffect(isActive) {
        if (!isActive && expanded) {
            expanded = false
        }
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            repeat(2) {
                withFrameNanos { }
                val focused = runCatching {
                    selectedItemFocusRequester.requestFocus()
                    true
                }.getOrDefault(false)
                if (focused) return@LaunchedEffect
            }
        }
    }

    Box(modifier = modifier) {
        CineInteractiveSurface(
            onClick = {
                if (options.isNotEmpty()) {
                    expanded = !expanded
                }
            },
            shape = triggerShape,
            containerColor = if (isFiltered) accentColor.copy(alpha = 0.16f) else CineCard,
            focusedContainerColor = if (isFiltered) accentColor.copy(alpha = 0.24f) else CineSurface,
            borderWidth = if (expanded || isFiltered) 1.5.dp else 1.dp,
            borderColor = when {
                expanded -> accentColor
                isFiltered -> accentColor.copy(alpha = 0.72f)
                else -> CineBorder
            },
            glowColor = Color.White,
            focusedScale = if (compact) 1.03f else 1.04f,
            focusedElevation = 0.dp,
            restingElevation = 0.dp,
            cornerRadius = 8.dp,
            pulseGlow = false,
            onFocusStateChange = { isTriggerFocused = it },
            modifier = triggerModifier.focusRequester(resolvedTriggerRequester)
        ) {
            if (compact) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            color = if (isTriggerFocused || expanded) Color.White.copy(alpha = 0.80f) else CineTextSecondary,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedDisplayText,
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Close $label menu" else "Select $label",
                        tint = if (isTriggerFocused || expanded || isFiltered) Color.White else CineTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "$label:",
                        color = if (isTriggerFocused || expanded) Color.White.copy(alpha = 0.82f) else CineTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Text(
                        text = selectedDisplayText,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Close $label menu" else "Select $label",
                        tint = if (isTriggerFocused || expanded || isFiltered) Color.White else CineTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { closeMenu() },
            offset = DpOffset(0.dp, 6.dp),
            shape = RoundedCornerShape(10.dp),
            containerColor = CineSurface,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, CineBorder),
            modifier = Modifier
                .widthIn(min = 186.dp)
                .heightIn(max = 320.dp)
        ) {
            val activeFocusOption = if (selectedOption in options) selectedOption else options.firstOrNull()
            options.forEach { option ->
                key(option) {
                    val isSelected = option == selectedOption
                    var isItemFocused by remember { mutableStateOf(false) }
                    val itemShape = RoundedCornerShape(6.dp)
                    val badge = optionBadge?.invoke(option)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .then(
                                if (option == activeFocusOption) {
                                    Modifier.focusRequester(selectedItemFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .clip(itemShape)
                            .background(
                                when {
                                    isItemFocused -> Color.White.copy(alpha = 0.16f)
                                    isSelected -> accentColor.copy(alpha = 0.14f)
                                    else -> Color.Transparent
                                }
                            )
                            .then(
                                if (isItemFocused) Modifier.border(2.dp, Color.White, itemShape)
                                else Modifier
                            )
                            .onFocusChanged { isItemFocused = it.hasFocus }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = accentColor.copy(alpha = 0.25f)),
                                role = Role.Button,
                                onClick = {
                                    closeMenu()
                                    if (!isSelected) onSelectOption(option)
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = option,
                            color = when {
                                isItemFocused -> Color.White
                                isSelected -> accentColor
                                else -> CineTextPrimary
                            },
                            fontSize = 14.sp,
                            fontWeight = if (isSelected || isItemFocused) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!badge.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = badge,
                                    color = if (isItemFocused) Color.White.copy(alpha = 0.88f) else CineTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = if (isItemFocused) Color.White else accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PosterFallbackBox(
    title: String? = null,
    icon: ImageVector = Icons.Default.Movie,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(PosterFallbackGradient)
            .padding(10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CineAccentRed.copy(alpha = 0.16f))
            ) {
                Icon(icon, contentDescription = null, tint = CineAccentRed.copy(alpha = 0.90f), modifier = Modifier.size(22.dp))
            }
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    color = CineTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Disables Android stretch overscroll and provides a zero-jitter BringIntoViewSpec
 * so D-pad left/right navigation across already-visible TV grid rows and filter LazyRows
 * never triggers micro-scrolling or screen shake.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideTVStableScroll(
    edgePadding: Dp = 14.dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val bringIntoViewSpec = remember(density, edgePadding) {
        val edgePadPx = with(density) { edgePadding.toPx() }
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float
            ): Float {
                val trailingEdge = offset + size
                if (offset >= 0f && trailingEdge <= containerSize) {
                    return 0f
                }
                val safeStart = edgePadPx.coerceAtMost(containerSize * 0.12f)
                val safeEnd = (containerSize - safeStart).coerceAtLeast(safeStart)
                return when {
                    size >= (safeEnd - safeStart) -> offset
                    offset < 0f -> offset - safeStart
                    trailingEdge > containerSize -> trailingEdge - safeEnd
                    else -> 0f
                }
            }
        }
    }
    CompositionLocalProvider(
        LocalOverscrollFactory provides null,
        LocalBringIntoViewSpec provides bringIntoViewSpec,
        content = content
    )
}

fun prefetchPosterCards(
    context: android.content.Context,
    items: List<MediaItem>,
    startIndex: Int,
    count: Int = 8
) {
    if (items.isEmpty() || count <= 0) return
    val from = startIndex.coerceAtLeast(0)
    val to = (from + count).coerceAtMost(items.size)
    if (from >= to) return
    val loader = context.imageLoader
    for (idx in from until to) {
        val item = items[idx]
        val url = item.cardPosterURL ?: item.posterURL ?: continue
        val req = ImageRequest.Builder(context)
            .data(url)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(342, 513)
            .scale(Scale.FILL)
            .build()
        loader.enqueue(req)
    }
}

@Composable
fun MoviePosterCardTV(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    cardKey: String = "${item.id}",
    focusRequester: FocusRequester? = null,
    surfaceModifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null,
    cardWidth: Dp = 148.dp,
    accentColor: Color = CineAccentRed,
    libraryEntry: LibraryEntry? = null,
    progressItem: PlaybackProgressItem? = null,
    personalRating: Int? = null,
    showRatingBadge: Boolean = true
) {
    val context = LocalContext.current
    val progressFraction = progressItem?.progressFraction ?: 0.0
    val isCompleted = libraryEntry?.isWatched == true || progressFraction >= 0.92
    var isFocused by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(8.dp)
    val captionColor = if (isFocused) Color.White else CineTextPrimary.copy(alpha = 0.86f)
    val spotlightAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0.84f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "posterSpotlightAlpha"
    )

    val resolvedCardWidth = cardWidth
    val posterUrl = item.cardPosterURL
    val backdropUrl = item.cardBackdropURL

    // Display-sized w342 poster request with memory/disk cache enabled
    val posterImageRequest = remember(posterUrl) {
        posterUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(342, 513)
                .scale(Scale.FILL)
                .build()
        }
    }

    // Debounced backdrop preload matching both DetailScreen's instant preview and 1280x720 hero cache keys
    LaunchedEffect(isFocused, backdropUrl, item.backdropURL) {
        if (isFocused) {
            delay(180L)
            if (!backdropUrl.isNullOrBlank()) {
                val previewPreload = ImageRequest.Builder(context)
                    .data(backdropUrl)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(780, 439)
                    .scale(Scale.FILL)
                    .build()
                context.imageLoader.enqueue(previewPreload)
            }
            val heroUrl = item.backdropURL ?: backdropUrl
            if (!heroUrl.isNullOrBlank()) {
                val heroPreload = ImageRequest.Builder(context)
                    .data(heroUrl)
                    .crossfade(false)
                    .allowRgb565(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1280, 720)
                    .scale(Scale.FILL)
                    .build()
                context.imageLoader.enqueue(heroPreload)
            }
        }
    }

    val trailerPlayerHolder = LocalTrailerPreviewPlayerHolder.current

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .width(resolvedCardWidth)
            .zIndex(if (isFocused) 10f else 0f)
    ) {
        CineInteractiveSurface(
            onClick = {
                trailerPlayerHolder?.stopAndDetach(posterPreviewCardKey(cardKey))
                onClick()
            },
            onLongClick = if (onLongClick != null) {
                {
                    trailerPlayerHolder?.stopAndDetach(posterPreviewCardKey(cardKey))
                    onLongClick()
                }
            } else {
                null
            },
            shape = cardShape,
            containerColor = CineCard,
            focusedContainerColor = CineCard,
            borderWidth = 1.dp,
            borderColor = CineBorder,
            glowColor = accentColor,
            focusedScale = 1.05f,
            focusedElevation = 0.dp,
            cornerRadius = 8.dp,
            specularHighlight = true,
            onFocusStateChange = { focused ->
                isFocused = focused
                if (focused) onFocused?.invoke()
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(surfaceModifier)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = spotlightAlpha }
            ) {
                if (posterImageRequest != null) {
                    val painter = rememberAsyncImagePainter(model = posterImageRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        PosterFallbackBox(title = item.displayTitle)
                    } else {
                        Image(
                            painter = painter,
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(CineCard)
                        )
                    }
                } else {
                    PosterFallbackBox(title = item.displayTitle)
                }

                // Inline 3-second dwell trailer inside the focused poster card
                val hasBottomProgress = !isCompleted && progressFraction > 0.04
                PosterCardTrailerOverlay(
                    item = item,
                    cardKey = cardKey,
                    isFocused = isFocused,
                    mutedBadgeAlignment = if (hasBottomProgress) Alignment.TopStart else Alignment.BottomEnd,
                    mutedBadgePadding = 8.dp
                )

                // Top-Right Rating Pill
                if (personalRating != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CineAccentRed)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = CineOnAccent, modifier = Modifier.size(11.dp))
                        Text("$personalRating/10", color = CineOnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (showRatingBadge && (item.voteAverage ?: 0.0) > 0.0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CineObsidian.copy(alpha = 0.84f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = CineAccentRed, modifier = Modifier.size(11.dp))
                        Text(item.formattedRating, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Watched check or resume progress bar
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Watched",
                        tint = accentColor,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(CineObsidian.copy(alpha = 0.85f))
                    )
                } else if (progressFraction > 0.04) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .height(4.dp)
                            .clip(CineShapes.Capsule)
                            .background(Color.Black.copy(alpha = 0.72f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction.toFloat())
                                .clip(CineShapes.Capsule)
                                .background(CineAccentRed)
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.displayTitle,
                color = captionColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.year.ifEmpty { " " },
                color = if (isFocused) Color.White else CineTextSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}
