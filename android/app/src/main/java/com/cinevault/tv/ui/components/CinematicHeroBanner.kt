package com.cinevault.tv.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.R
import com.cinevault.tv.data.HeroCredits
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineObsidian
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val NetflixStarGold = Color(0xFFF5C518)
private val NetflixSecondarySurface = Color(0x9E333333)
private val NetflixSecondaryFocused = Color(0xE6505050)
private val NetflixPlayDark = Color(0xFF0A0A0A)

private val NetflixLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.94f),
        0.28f to Color.Black.copy(alpha = 0.78f),
        0.54f to Color.Black.copy(alpha = 0.34f),
        0.78f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val NetflixVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.56f),
        0.22f to Color.Transparent,
        0.56f to Color.Transparent,
        0.80f to Color.Black.copy(alpha = 0.72f),
        0.94f to CineObsidian.copy(alpha = 0.96f),
        1.0f to CineObsidian
    )
)

/**
 * Clean, authentic Netflix TV–style hero banner shared across Home, Movies, TV Shows,
 * and Streaming Platform hubs. Silently crossfades between featured TMDB titles with
 * zero timer bars, upcoming rails, or per-frame progress recompositions.
 */
@Composable
fun CinematicHeroBanner(
    heroItems: List<MediaItem>,
    heroIndex: Int,
    eyebrowLabel: String,
    progressItem: PlaybackProgressItem?,
    inWatchlist: Boolean,
    trailerRepository: TrailerRepository,
    focusedButtonIndex: Int,
    isHeroFocused: Boolean,
    horizontalPadding: Dp,
    topClearance: Dp,
    contentBottomInset: Dp,
    isCompactHeight: Boolean,
    allowNativeFocus: Boolean = false,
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
        delay(180L)
        activeCredits = trailerRepository.resolveHeroCredits(item)
    }

    // Quietly preload the next featured slide backdrop for seamless crossfades.
    LaunchedEffect(safeIndex, heroItems) {
        if (heroItems.size <= 1) return@LaunchedEffect
        val nextItem = heroItems[(safeIndex + 1) % heroItems.size]
        val nextUrl = nextItem.backdropURL?.replace("/t/p/w780/", "/t/p/w1280/") ?: nextItem.posterURL
        if (!nextUrl.isNullOrBlank()) {
            val req = ImageRequest.Builder(context)
                .data(nextUrl)
                .crossfade(false)
                .allowRgb565(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 720)
                .scale(Scale.FILL)
                .build()
            context.imageLoader.enqueue(req)
        }
    }

    Box(
        modifier = modifier
            .background(CineObsidian)
            .clipToBounds()
    ) {
        Crossfade(
            targetState = item,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            label = "netflixHeroCrossfade",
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

            val primaryGenre = meta.genres.firstOrNull { it.isNotBlank() }
            val cert = (credits.certification ?: meta.certification)?.takeIf { it.isNotBlank() }
            val runtimeOrSeasons = (credits.runtimeOrSeasons ?: meta.runtimeOrSeasons)?.takeIf { it.isNotBlank() }
            val vote = currentItem.voteAverage?.takeIf { it > 0.0 }
            val ratingLabel = vote?.let { String.format(Locale.US, "%.1f", it) }
            val synopsis = (meta.overview ?: currentItem.overview).orEmpty().trim()
            val starring = credits.starring.ifEmpty { meta.starring }.take(3)
            val resolvedEyebrow = eyebrowLabel.ifBlank {
                if (currentItem.resolvedMediaType == MediaType.TV) "SERIES" else "FILM"
            }

            val logoMaxHeight = if (isCompactHeight) 52.dp else 76.dp
            val buttonRowReserve = if (hasResume) 80.dp else 62.dp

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

                // Smooth Netflix-style edge fades into pure black
                Box(modifier = Modifier.fillMaxSize().background(NetflixLeftScrim))
                Box(modifier = Modifier.fillMaxSize().background(NetflixVerticalScrim))

                // Left-aligned clean editorial content
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 9.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.56f)
                        .widthIn(max = 560.dp)
                        .padding(
                            start = horizontalPadding,
                            top = topClearance,
                            bottom = contentBottomInset + buttonRowReserve,
                            end = 20.dp
                        )
                ) {
                    // Minimalist brand eyebrow (matches DetailHeroSection.kt)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_cinevault_mark),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = resolvedEyebrow.uppercase(Locale.US),
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.6.sp,
                            maxLines = 1
                        )
                    }

                    // Official title logo with clean bold white fallback
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .heightIn(max = logoMaxHeight)
                    ) {
                        val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                        val isLogoReady = logoPainter?.state is AsyncImagePainter.State.Success
                        val logoAlpha by animateFloatAsState(
                            targetValue = if (isLogoReady) 1f else 0f,
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            label = "heroLogoAlpha"
                        )
                        if (!isLogoReady) {
                            NetflixHeroFallbackTitle(
                                title = currentItem.displayTitle,
                                isCompact = isCompactHeight
                            )
                        }
                        if (logoPainter != null && logoPainter.state !is AsyncImagePainter.State.Error) {
                            Image(
                                painter = logoPainter,
                                contentDescription = currentItem.displayTitle,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = logoMaxHeight)
                                    .graphicsLayer { alpha = logoAlpha }
                            )
                        }
                    }

                    // Crisp monochrome metadata row matching DetailHeroSection.kt
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val metaParts = buildList {
                            if (currentItem.year.isNotBlank()) add(currentItem.year)
                            if (primaryGenre != null) add(primaryGenre)
                            if (runtimeOrSeasons != null) add(runtimeOrSeasons)
                        }
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString("  •  "),
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (cert != null) {
                            Text(
                                text = cert,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (ratingLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = NetflixStarGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = ratingLabel,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Clean 2-line story synopsis
                    if (synopsis.isNotEmpty()) {
                        Text(
                            text = synopsis,
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = if (isCompactHeight) 13.sp else 14.5.sp,
                            lineHeight = if (isCompactHeight) 18.sp else 20.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Subtle single-line cast credit when resolved
                    if (starring.isNotEmpty() && !isCompactHeight) {
                        Text(
                            text = "Starring ${starring.joinToString(", ")}",
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Authentic Netflix TV action row kept outside Crossfade for steady D-pad focus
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
                            .background(Color.White.copy(alpha = 0.28f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressItem.progressFraction.toFloat().coerceIn(0.04f, 1f))
                                .background(CineAccentRed)
                        )
                    }
                    val remainingMin = (((progressItem.durationSeconds - progressItem.positionSeconds).coerceAtLeast(0.0)) / 60.0).roundToInt()
                    if (remainingMin > 0) {
                        Text(
                            text = "${remainingMin}m remaining",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NetflixHeroButton(
                    text = if (hasResume) "Resume" else "Play",
                    icon = Icons.Default.PlayArrow,
                    isPrimary = true,
                    isFocused = isHeroFocused && focusedButtonIndex == 0,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickPlay
                )
                NetflixHeroButton(
                    text = if (inWatchlist) "In My List" else "My List",
                    icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                    isPrimary = false,
                    isFocused = isHeroFocused && focusedButtonIndex == 1,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickToggleWatchlist
                )
                NetflixHeroButton(
                    text = "More Info",
                    icon = Icons.Default.Info,
                    isPrimary = false,
                    isFocused = isHeroFocused && focusedButtonIndex == 2,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickDetails
                )
            }
        }
    }
}

@Composable
private fun NetflixHeroFallbackTitle(
    title: String,
    isCompact: Boolean
) {
    Text(
        text = title,
        color = Color.White,
        fontSize = if (isCompact) 30.sp else 42.sp,
        lineHeight = if (isCompact) 34.sp else 46.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.8).sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.75f),
                offset = Offset(0f, 3f),
                blurRadius = 10f
            )
        )
    )
}

@Composable
private fun NetflixHeroButton(
    text: String,
    icon: ImageVector,
    isPrimary: Boolean,
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val shape = RoundedCornerShape(6.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            isPrimary -> Color.White
            effectiveFocused -> NetflixSecondaryFocused
            else -> NetflixSecondarySurface
        },
        animationSpec = tween(durationMillis = 120),
        label = "netflixHeroBtnBg"
    )
    val contentColor = if (isPrimary) NetflixPlayDark else Color.White
    val borderWidth = if (effectiveFocused) 2.5.dp else 0.dp
    val borderColor = if (effectiveFocused) {
        if (isPrimary) CineAccentRed else Color.White
    } else {
        Color.Transparent
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                val s = if (effectiveFocused) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .height(if (isCompact) 38.dp else 44.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, shape)
                else Modifier
            )
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = if (isPrimary) 24.dp else 20.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(if (isPrimary) 22.dp else 20.dp)
        )
        Text(
            text = text,
            color = contentColor,
            fontSize = if (isCompact) 13.5.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Lightweight, zero-recomposition timer that silently rotates featured hero slides
 * without driving any per-frame progress animation on the parent screen.
 */
@Composable
fun rememberHeroAutoRotate(
    isRunning: Boolean,
    intervalMs: Long,
    resetKey: Any?,
    onElapsed: () -> Unit
) {
    val latestOnElapsed by rememberUpdatedState(onElapsed)
    LaunchedEffect(isRunning, intervalMs, resetKey) {
        if (!isRunning) return@LaunchedEffect
        delay(intervalMs)
        latestOnElapsed()
    }
}
