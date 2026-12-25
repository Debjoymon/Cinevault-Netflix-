package com.cinevault.tv.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.data.HeroCredits
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.ui.theme.CineObsidian
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val HeroDeepVoid = Color(0xFF07090E)
private val HeroNeonCyan = Color(0xFF00F0FF)
private val HeroElectricBlue = Color(0xFF0072FF)
private val HeroGoldStar = Color(0xFFF5C518)
private val HeroGlassSurface = Color(0xA60B101A)
private val HeroGlassBorder = Color(0x4000F0FF)

private val HeroLeftNeonScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to HeroDeepVoid.copy(alpha = 0.97f),
        0.30f to HeroDeepVoid.copy(alpha = 0.88f),
        0.54f to HeroDeepVoid.copy(alpha = 0.44f),
        0.74f to HeroDeepVoid.copy(alpha = 0.14f),
        1.0f to HeroDeepVoid.copy(alpha = 0.36f)
    )
)

private val HeroBottomNeonDissolve = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to HeroDeepVoid.copy(alpha = 0.62f),
        0.20f to Color.Transparent,
        0.56f to Color.Transparent,
        0.78f to HeroDeepVoid.copy(alpha = 0.68f),
        0.92f to CineObsidian.copy(alpha = 0.95f),
        1.0f to CineObsidian
    )
)

private val HeroTitleMetallicBrush = Brush.verticalGradient(
    colors = listOf(Color.White, Color(0xFFE2ECF8), Color(0xFFB4C6DD))
)

private val HeroPrimaryCtaBrush = Brush.horizontalGradient(
    colors = listOf(HeroNeonCyan, HeroElectricBlue)
)

/**
 * Shared futuristic cinematic Hero section used across Home, Movies, TV Shows,
 * and every Streaming Platform Hub. Supports live TMDB metadata/credits enrichment,
 * smooth auto-rotation with circular & segmented neon cyan progress indicators,
 * random/shuffle toggle, right-side floating 3-slide preview strip, and full D-pad control.
 */
@Composable
fun CinematicHeroBanner(
    heroItems: List<MediaItem>,
    heroIndex: Int,
    eyebrowPrefix: String,
    progressItem: PlaybackProgressItem?,
    inWatchlist: Boolean,
    trailerRepository: TrailerRepository,
    rotationProgress: Float,
    rotationDurationMs: Long,
    isAutoPlaying: Boolean,
    isRandomRotation: Boolean,
    focusedButtonIndex: Int,
    isHeroFocused: Boolean,
    horizontalPadding: Dp,
    topClearance: Dp,
    contentBottomInset: Dp,
    isCompactHeight: Boolean,
    showRightRail: Boolean = true,
    allowNativeFocus: Boolean = false,
    onSelectSlide: (Int) -> Unit,
    onPrevSlide: () -> Unit,
    onNextSlide: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onToggleRandom: () -> Unit,
    onClickPlay: () -> Unit,
    onClickToggleWatchlist: () -> Unit,
    onClickDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (heroItems.isEmpty()) return
    val context = LocalContext.current
    val safeIndex = heroIndex.coerceIn(0, heroItems.lastIndex)
    val item = heroItems[safeIndex]
    val activeItemKey = "${item.resolvedMediaType.rawValue}:${item.id}"
    val hasResume = progressItem != null && progressItem.progressFraction in 0.02..0.92

    var activeMeta by remember(activeItemKey) { mutableStateOf(trailerRepository.quickFallbackMetadata(item)) }
    var activeCredits by remember(activeItemKey) { mutableStateOf(HeroCredits()) }

    LaunchedEffect(activeItemKey) {
        activeMeta = trailerRepository.quickFallbackMetadata(item)
        activeMeta = trailerRepository.resolvePreviewMetadata(item, allowNetwork = true)
    }

    LaunchedEffect(activeItemKey) {
        delay(120L)
        activeCredits = trailerRepository.resolveHeroCredits(item)
    }

    // Build the 3-card vertical preview queue starting at the active slide.
    val previewIndices = remember(safeIndex, heroItems.size) {
        val count = minOf(3, heroItems.size)
        List(count) { offset -> (safeIndex + offset) % heroItems.size }
    }

    val remainingSecs = remember(rotationProgress, rotationDurationMs, isAutoPlaying) {
        val msLeft = ((1f - rotationProgress.coerceIn(0f, 1f)) * rotationDurationMs).coerceAtLeast(0f)
        ceil(msLeft / 1000f).toInt().coerceAtLeast(1)
    }

    BoxWithConstraints(
        modifier = modifier
            .background(HeroDeepVoid)
            .clipToBounds()
    ) {
        val showEffectiveRightRail = showRightRail && heroItems.size > 1 && maxWidth >= 780.dp
        val showVerboseCaption = maxWidth >= 1080.dp
        val showCenterCounter = maxWidth >= 900.dp

        Crossfade(
            targetState = item,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            label = "cinematicHeroCrossfade",
            modifier = Modifier.fillMaxSize()
        ) { currentItem ->
            val currentKey = "${currentItem.resolvedMediaType.rawValue}:${currentItem.id}"
            val fallbackMeta = remember(currentKey) {
                trailerRepository.quickFallbackMetadata(currentItem)
            }
            val meta = if (currentKey == activeItemKey) activeMeta else fallbackMeta
            val credits = if (currentKey == activeItemKey) activeCredits else HeroCredits()

            val backdropUrl = (currentItem.backdropURL ?: meta.backdropUrl)
                ?.replace("/t/p/w780/", "/t/p/w1280/")
                ?: currentItem.posterURL
            val backdropRequest = remember(backdropUrl) {
                backdropUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .allowRgb565(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(1280, 720)
                        .scale(Scale.FILL)
                        .build()
                }
            }
            val logoRequest = remember(meta.logoUrl) {
                meta.logoUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(640, 200)
                        .build()
                }
            }

            val genres = meta.genres.filter { it.isNotBlank() }.take(2)
            val genreTag = if (genres.isNotEmpty()) genres.joinToString(" ").uppercase(Locale.US) else if (currentItem.resolvedMediaType == MediaType.TV) "SERIES" else "CINEMA"
            val eyebrowText = "★  $eyebrowPrefix #${safeIndex + 1}   |   $genreTag"

            val tagline = (credits.tagline ?: meta.tagline)?.trim()?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
            val cert = (credits.certification ?: meta.certification)?.takeIf { it.isNotBlank() }
            val runtimeOrSeasons = (credits.runtimeOrSeasons ?: meta.runtimeOrSeasons)?.takeIf { it.isNotBlank() }
            val vote = currentItem.voteAverage?.takeIf { it > 0.0 }
            val ratingLabel = vote?.let { String.format(Locale.US, "%.1f", it) }
            val synopsis = (meta.overview ?: currentItem.overview).orEmpty().trim()
            val director = (credits.director ?: meta.director)?.takeIf { it.isNotBlank() }
            val starring = credits.starring.ifEmpty { meta.starring }.take(3)

            val logoMaxHeight = if (isCompactHeight) 50.dp else 68.dp
            val buttonRowReserve = if (hasResume) 80.dp else 64.dp

            Box(modifier = Modifier.fillMaxSize()) {
                if (backdropRequest != null) {
                    val painter = rememberAsyncImagePainter(model = backdropRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        PosterFallbackBox(title = currentItem.displayTitle)
                    } else {
                        Image(
                            painter = painter,
                            contentDescription = currentItem.displayTitle,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    PosterFallbackBox(title = currentItem.displayTitle)
                }

                // Multi-layer #07090E cinematic scrims
                Box(modifier = Modifier.fillMaxSize().background(HeroLeftNeonScrim))
                Box(modifier = Modifier.fillMaxSize().background(HeroBottomNeonDissolve))

                // Left-aligned futuristic editorial stack
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 5.dp else 7.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(if (showEffectiveRightRail) 0.56f else 0.72f)
                        .padding(
                            start = horizontalPadding,
                            top = topClearance,
                            bottom = contentBottomInset + buttonRowReserve,
                            end = 16.dp
                        )
                ) {
                    // Top eyebrow translucent pill with subtle neon cyan border
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x8A08121E))
                            .border(1.dp, HeroNeonCyan.copy(alpha = 0.52f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = eyebrowText,
                            color = HeroNeonCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Massive cinematic logo or metallic neon-backlit display title
                    Box(
                        contentAlignment = Alignment.BottomStart,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .heightIn(max = logoMaxHeight)
                    ) {
                        val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                        if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
                            Image(
                                painter = logoPainter,
                                contentDescription = currentItem.displayTitle,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = logoMaxHeight)
                            )
                        } else {
                            Text(
                                text = currentItem.displayTitle.uppercase(Locale.US),
                                fontSize = if (isCompactHeight) 30.sp else 40.sp,
                                lineHeight = if (isCompactHeight) 34.sp else 44.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    brush = HeroTitleMetallicBrush,
                                    shadow = Shadow(
                                        color = HeroNeonCyan.copy(alpha = 0.34f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 18f
                                    )
                                )
                            )
                        }
                    }

                    // Stylized uppercase tracked subtitle / tagline
                    if (tagline != null) {
                        Text(
                            text = tagline,
                            color = Color(0xFFDCEBFF).copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Metadata bar: Year • Cert • Runtime • 4K UHD • Rating ★ IMDb • HDR • Dolby Atmos
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val parts = buildList {
                            if (currentItem.year.isNotBlank()) add(currentItem.year)
                            if (cert != null) add(cert)
                            if (runtimeOrSeasons != null) add(runtimeOrSeasons)
                            add("4K UHD")
                        }
                        Text(
                            text = parts.joinToString("  •  "),
                            color = Color(0xFFE5ECF6),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (ratingLabel != null) {
                            Text(
                                text = "•",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 13.sp
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = ratingLabel,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = HeroGoldStar,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Text(
                            text = "HDR",
                            color = HeroNeonCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .border(1.dp, HeroNeonCyan.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                        if (!isCompactHeight) {
                            Text(
                                text = "ATMOS",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    // Story synopsis
                    if (synopsis.isNotEmpty()) {
                        Text(
                            text = synopsis,
                            color = Color(0xFFD5E0EE).copy(alpha = 0.90f),
                            fontSize = if (isCompactHeight) 13.sp else 14.sp,
                            lineHeight = if (isCompactHeight) 18.sp else 19.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Director & Cast line
                    if (director != null || starring.isNotEmpty()) {
                        val creditsText = buildAnnotatedString {
                            if (director != null) {
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.56f), fontWeight = FontWeight.Bold)) {
                                    append(if (currentItem.resolvedMediaType == MediaType.TV) "CREATED BY " else "DIRECTED BY ")
                                }
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold)) {
                                    append(director)
                                }
                            }
                            if (director != null && starring.isNotEmpty()) {
                                withStyle(SpanStyle(color = HeroNeonCyan.copy(alpha = 0.7f))) {
                                    append("   •   ")
                                }
                            }
                            if (starring.isNotEmpty()) {
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.56f), fontWeight = FontWeight.Bold)) {
                                    append("STARRING ")
                                }
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold)) {
                                    append(starring.joinToString(", "))
                                }
                            }
                        }
                        Text(
                            text = creditsText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Interactive CTA row kept outside crossfade for rock-solid D-pad focus
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = horizontalPadding, bottom = contentBottomInset)
        ) {
            if (hasResume && progressItem != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressItem.progressFraction.toFloat().coerceIn(0.04f, 1f))
                                .background(HeroPrimaryCtaBrush)
                        )
                    }
                    val remainingMin = (((progressItem.durationSeconds - progressItem.positionSeconds).coerceAtLeast(0.0)) / 60.0).roundToInt()
                    if (remainingMin > 0) {
                        Text(
                            text = "${remainingMin}m left",
                            color = HeroNeonCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroGradientPillButton(
                    text = if (hasResume) "RESUME" else "WATCH NOW",
                    icon = Icons.Default.PlayArrow,
                    isFocused = isHeroFocused && focusedButtonIndex == 0,
                    allowNativeFocus = allowNativeFocus,
                    onClick = onClickPlay
                )
                HeroGlassOutlineButton(
                    text = if (inWatchlist) "IN MY LIST" else "ADD TO MY LIST",
                    icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                    isActive = inWatchlist,
                    isFocused = isHeroFocused && focusedButtonIndex == 1,
                    allowNativeFocus = allowNativeFocus,
                    onClick = onClickToggleWatchlist
                )
                HeroCircularInfoButton(
                    isFocused = isHeroFocused && focusedButtonIndex == 2,
                    allowNativeFocus = allowNativeFocus,
                    onClick = onClickDetails
                )
            }
        }

        // Right Vertical Floating Carousel Strip (3 stacked glowing glass cards)
        if (showEffectiveRightRail) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = horizontalPadding, bottom = contentBottomInset + 72.dp)
            ) {
                previewIndices.forEachIndexed { pos, slideIdx ->
                    val slideItem = heroItems[slideIdx]
                    val isActiveCard = pos == 0
                    HeroPreviewGlassCard(
                        item = slideItem,
                        slideNumber = slideIdx + 1,
                        isActive = isActiveCard,
                        progress = if (isActiveCard) rotationProgress else 0f,
                        isAutoPlaying = isAutoPlaying,
                        allowNativeFocus = allowNativeFocus,
                        onClick = { onSelectSlide(slideIdx) }
                    )
                }
            }
        }

        // Bottom-Right Auto-Change Status Widget (frosted glass card + neon countdown ring + controls)
        if (heroItems.size > 1) {
            HeroAutoRotationWidget(
                remainingSeconds = remainingSecs,
                progress = rotationProgress,
                isAutoPlaying = isAutoPlaying,
                isRandomRotation = isRandomRotation,
                allowNativeFocus = allowNativeFocus,
                onPrev = onPrevSlide,
                onNext = onNextSlide,
                onToggleAutoPlay = onToggleAutoPlay,
                onToggleRandom = onToggleRandom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = horizontalPadding, bottom = contentBottomInset)
            )
        }

        // Bottom-Center Segmented Horizontal Progress Indicator Bar
        if (heroItems.size > 1 && showCenterCounter) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (contentBottomInset - 2.dp).coerceAtLeast(6.dp))
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until heroItems.size) {
                        val isActive = i == safeIndex
                        val segWidth by animateDpAsState(
                            targetValue = if (isActive) 34.dp else 14.dp,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "heroSegW"
                        )
                        Box(
                            modifier = Modifier
                                .width(segWidth)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.24f))
                                .focusProperties { canFocus = false }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelectSlide(i) }
                                )
                        ) {
                            if (isActive) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(rotationProgress.coerceIn(0.08f, 1f))
                                        .background(HeroPrimaryCtaBrush)
                                )
                            } else if (i < safeIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(HeroNeonCyan.copy(alpha = 0.48f))
                                )
                            }
                        }
                    }
                }
                Text(
                    text = if (showVerboseCaption) {
                        if (isRandomRotation) {
                            "RANDOM ROTATION ACTIVE  •  ${safeIndex + 1} OF ${heroItems.size}"
                        } else {
                            "AUTO-ROTATING HERO FEATURE  •  ${safeIndex + 1} OF ${heroItems.size}"
                        }
                    } else {
                        "${safeIndex + 1} OF ${heroItems.size}"
                    },
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HeroGradientPillButton(
    text: String,
    icon: ImageVector,
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                val s = if (effectiveFocused) 1.07f else 1f
                scaleX = s
                scaleY = s
            }
            .height(44.dp)
            .clip(shape)
            .background(HeroPrimaryCtaBrush)
            .border(
                width = if (effectiveFocused) 2.5.dp else 1.dp,
                color = if (effectiveFocused) Color.White else HeroNeonCyan.copy(alpha = 0.72f),
                shape = shape
            )
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Color(0xFF04101B), modifier = Modifier.size(21.dp))
        Text(
            text = text,
            color = Color(0xFF04101B),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun HeroGlassOutlineButton(
    text: String,
    icon: ImageVector,
    isActive: Boolean,
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val shape = RoundedCornerShape(50)
    val bgColor by animateColorAsState(
        targetValue = when {
            effectiveFocused -> Color.White
            isActive -> HeroNeonCyan.copy(alpha = 0.20f)
            else -> HeroGlassSurface
        },
        animationSpec = tween(110),
        label = "heroGlassBtnBg"
    )
    val fgColor = if (effectiveFocused) Color(0xFF07090E) else if (isActive) HeroNeonCyan else Color.White
    val borderColor = when {
        effectiveFocused -> Color.White
        isActive -> HeroNeonCyan.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.34f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .graphicsLayer {
                val s = if (effectiveFocused) 1.06f else 1f
                scaleX = s
                scaleY = s
            }
            .height(44.dp)
            .clip(shape)
            .background(bgColor)
            .border(width = if (effectiveFocused) 2.dp else 1.dp, color = borderColor, shape = shape)
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(18.dp))
        Text(
            text = text,
            color = fgColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun HeroCircularInfoButton(
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val bgColor = if (effectiveFocused) Color.White else HeroGlassSurface
    val fgColor = if (effectiveFocused) Color(0xFF07090E) else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer {
                val s = if (effectiveFocused) 1.1f else 1f
                scaleX = s
                scaleY = s
            }
            .size(44.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = if (effectiveFocused) 2.dp else 1.dp,
                color = if (effectiveFocused) Color.White else Color.White.copy(alpha = 0.38f),
                shape = CircleShape
            )
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "Details",
            tint = fgColor,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun HeroPreviewGlassCard(
    item: MediaItem,
    slideNumber: Int,
    isActive: Boolean,
    progress: Float,
    isAutoPlaying: Boolean,
    allowNativeFocus: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var nativeFocused by remember { mutableStateOf(false) }
    val isFocused = allowNativeFocus && nativeFocused
    val shape = RoundedCornerShape(10.dp)
    val thumbUrl = item.cardBackdropURL ?: item.posterURL
    val thumbRequest = remember(thumbUrl) {
        thumbUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(260, 146)
                .scale(Scale.FILL)
                .build()
        }
    }
    val numLabel = String.format(Locale.US, "%02d", slideNumber)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .graphicsLayer {
                val s = if (isFocused) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .width(214.dp)
            .height(54.dp)
            .clip(shape)
            .background(if (isActive || isFocused) Color(0xCC0A192B) else HeroGlassSurface)
            .border(
                width = if (isFocused) 2.2.dp else if (isActive) 1.8.dp else 1.dp,
                color = if (isFocused) Color.White else if (isActive) HeroNeonCyan else Color.White.copy(alpha = 0.16f),
                shape = shape
            )
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(68.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF141B27))
        ) {
            if (thumbRequest != null) {
                val painter = rememberAsyncImagePainter(model = thumbRequest)
                if (painter.state !is AsyncImagePainter.State.Error) {
                    Image(
                        painter = painter,
                        contentDescription = item.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.36f))
                )
                Canvas(modifier = Modifier.size(24.dp)) {
                    val stroke = Stroke(width = 2.5f, cap = StrokeCap.Round)
                    drawArc(
                        color = Color.White.copy(alpha = 0.28f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                    drawArc(
                        color = HeroNeonCyan,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        style = stroke
                    )
                }
                Icon(
                    imageVector = if (isAutoPlaying) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = null,
                    tint = HeroNeonCyan,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = numLabel,
                color = if (isActive || isFocused) HeroNeonCyan else Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                maxLines = 1
            )
            Text(
                text = item.displayTitle,
                color = if (isActive || isFocused) Color.White else Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
                fontWeight = if (isActive || isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroAutoRotationWidget(
    remainingSeconds: Int,
    progress: Float,
    isAutoPlaying: Boolean,
    isRandomRotation: Boolean,
    allowNativeFocus: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onToggleRandom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(HeroGlassSurface)
            .border(1.dp, HeroGlassBorder, shape)
            .padding(horizontal = 12.dp)
    ) {
        // Circular neon countdown ring
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 2.6f
                drawArc(
                    color = Color.White.copy(alpha = 0.20f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(strokeW / 2f, strokeW / 2f),
                    size = Size(size.width - strokeW, size.height - strokeW),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    color = if (isAutoPlaying) HeroNeonCyan else Color.White.copy(alpha = 0.5f),
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(strokeW / 2f, strokeW / 2f),
                    size = Size(size.width - strokeW, size.height - strokeW),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
            Text(
                text = if (isAutoPlaying) "${remainingSeconds}s" else "II",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = if (isAutoPlaying) "NEXT IN ${remainingSeconds}S" else "PAUSED",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.width(2.dp))

        HeroMiniIconButton(
            icon = Icons.Default.ChevronLeft,
            contentDescription = "Previous slide",
            isHighlighted = false,
            allowNativeFocus = allowNativeFocus,
            onClick = onPrev
        )
        HeroMiniIconButton(
            icon = if (isAutoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isAutoPlaying) "Pause rotation" else "Resume rotation",
            isHighlighted = isAutoPlaying,
            allowNativeFocus = allowNativeFocus,
            onClick = onToggleAutoPlay
        )
        HeroMiniIconButton(
            icon = Icons.Default.ChevronRight,
            contentDescription = "Next slide",
            isHighlighted = false,
            allowNativeFocus = allowNativeFocus,
            onClick = onNext
        )
        HeroMiniIconButton(
            icon = Icons.Default.Shuffle,
            contentDescription = "Toggle random rotation",
            isHighlighted = isRandomRotation,
            allowNativeFocus = allowNativeFocus,
            onClick = onToggleRandom
        )
    }
}

@Composable
private fun HeroMiniIconButton(
    icon: ImageVector,
    contentDescription: String,
    isHighlighted: Boolean,
    allowNativeFocus: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val isFocused = allowNativeFocus && nativeFocused
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(
                when {
                    isFocused -> Color.White
                    isHighlighted -> HeroNeonCyan.copy(alpha = 0.22f)
                    else -> Color.White.copy(alpha = 0.08f)
                }
            )
            .border(
                width = if (isFocused) 1.6.dp else 1.dp,
                color = when {
                    isFocused -> Color.White
                    isHighlighted -> HeroNeonCyan.copy(alpha = 0.72f)
                    else -> Color.White.copy(alpha = 0.16f)
                },
                shape = CircleShape
            )
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                isFocused -> Color(0xFF07090E)
                isHighlighted -> HeroNeonCyan
                else -> Color.White.copy(alpha = 0.88f)
            },
            modifier = Modifier.size(16.dp)
        )
    }
}

/**
 * Reusable frame-synced rotation progress driver that cleanly pauses & resets whenever
 * slides change manually, the user pauses, or the route goes inactive.
 */
@Composable
fun rememberHeroRotationProgress(
    isRunning: Boolean,
    durationMs: Long,
    resetKey: Any?,
    onElapsed: () -> Unit
): Float {
    val progressAnim = remember { Animatable(0f) }
    val latestOnElapsed by androidx.compose.runtime.rememberUpdatedState(onElapsed)

    LaunchedEffect(isRunning, durationMs, resetKey) {
        if (!isRunning) return@LaunchedEffect
        progressAnim.snapTo(0f)
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs.toInt(), easing = LinearEasing)
        )
        latestOnElapsed()
    }
    return progressAnim.value
}
