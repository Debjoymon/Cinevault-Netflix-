package com.cinevault.tv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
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
import coil.size.Precision
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.R
import com.cinevault.tv.data.HeroCredits
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.ui.screens.resolveDetailActionAccent
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurfaceControl
import com.cinevault.tv.ui.theme.CineSurfaceControlFocused
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.util.PosterColorExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val NetflixStarGold = CineGold
private val HeroNeutralPrimaryGlass = Color(0xFF1A1D24).copy(alpha = 0.54f)
private val NetflixSecondarySurface = CineSurfaceControl.copy(alpha = 0.62f)
private val NetflixSecondaryFocused = CineSurfaceControlFocused.copy(alpha = 0.90f)
private val NetflixPlayDark = CineBackgroundDeep
private val SpotlightStripGlass = Color(0xA60C0F16)
private val SpotlightStripSpecularRim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.20f to Color.White.copy(alpha = 0.24f),
        0.50f to Color.White.copy(alpha = 0.34f),
        0.80f to Color.White.copy(alpha = 0.24f),
        1.0f to Color.Transparent
    )
)
private val HeroEaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val HeroEaseOutCubic = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private val NetflixLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian.copy(alpha = 0.95f),
        0.22f to CineObsidian.copy(alpha = 0.80f),
        0.42f to CineObsidian.copy(alpha = 0.48f),
        0.60f to CineObsidian.copy(alpha = 0.18f),
        0.76f to CineObsidian.copy(alpha = 0.04f),
        0.88f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val NetflixVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian.copy(alpha = 0.68f),
        0.12f to CineObsidian.copy(alpha = 0.34f),
        0.26f to Color.Transparent,
        0.40f to Color.Transparent,
        0.52f to CineObsidian.copy(alpha = 0.08f),
        0.62f to CineObsidian.copy(alpha = 0.24f),
        0.72f to CineObsidian.copy(alpha = 0.48f),
        0.81f to CineObsidian.copy(alpha = 0.74f),
        0.88f to CineObsidian.copy(alpha = 0.90f),
        0.94f to CineObsidian.copy(alpha = 0.98f),
        0.98f to CineObsidian,
        1.0f to CineObsidian
    )
)

private fun normalizeTmdbBackdropUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return url
        .replace("/t/p/original/", "/t/p/w1280/")
        .replace("/t/p/w300/", "/t/p/w1280/")
        .replace("/t/p/w500/", "/t/p/w1280/")
        .replace("/t/p/w780/", "/t/p/w1280/")
}

private fun normalizeTmdbLogoUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return url
        .replace("/t/p/original/", "/t/p/w500/")
        .replace("/t/p/w300/", "/t/p/w500/")
        .replace("/t/p/w780/", "/t/p/w500/")
        .replace("/t/p/w1280/", "/t/p/w500/")
}

private fun normalizeTmdbThumbUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return url
        .replace("/t/p/original/", "/t/p/w300/")
        .replace("/t/p/w1280/", "/t/p/w300/")
        .replace("/t/p/w780/", "/t/p/w300/")
        .replace("/t/p/w500/", "/t/p/w300/")
}

private fun buildHeroBackdropRequest(
    context: android.content.Context,
    url: String,
    allowRgb565: Boolean = CineVaultApplication.instance.isLowRamTv
): ImageRequest {
    return ImageRequest.Builder(context)
        .data(url)
        .crossfade(false)
        .allowRgb565(allowRgb565)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .size(1280, 720)
        .precision(Precision.INEXACT)
        .scale(Scale.FILL)
        .build()
}

private fun buildHeroLogoRequest(context: android.content.Context, url: String): ImageRequest {
    return ImageRequest.Builder(context)
        .data(url)
        .crossfade(false)
        .allowRgb565(false)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .size(500, 180)
        .precision(Precision.INEXACT)
        .build()
}

private fun buildHeroThumbRequest(context: android.content.Context, url: String): ImageRequest {
    return ImageRequest.Builder(context)
        .data(url)
        .crossfade(false)
        .allowRgb565(true)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .size(180, 102)
        .precision(Precision.INEXACT)
        .scale(Scale.FILL)
        .build()
}

/**
 * Clean, authentic Netflix TV–style hero banner shared across Home, Movies, TV Shows,
 * and Streaming Platform hubs. Uses crisp w1280 TMDB backdrops and w500 logos with
 * choreographed GPU depth-bloom backdrop transitions, subtle Ken Burns motion, and
 * staggered editorial slide-in animations.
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
    isHeroExpanded: Boolean = true,
    isAutoRotateRunning: Boolean = false,
    autoRotateDurationMs: Long = 9000L,
    autoRotateResetKey: Any? = heroIndex,
    onSelectHeroIndex: ((Int) -> Unit)? = null,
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
    var activeCredits by remember(activeItemKey) {
        mutableStateOf(trailerRepository.cachedHeroCredits(item) ?: HeroCredits())
    }

    LaunchedEffect(activeItemKey) {
        activeMeta = trailerRepository.quickFallbackMetadata(item)
        if (activeMeta.logoUrl.isNullOrBlank()) {
            delay(120L)
        }
        activeMeta = trailerRepository.resolvePreviewMetadata(item, allowNetwork = true)
    }

    LaunchedEffect(activeItemKey) {
        val cached = trailerRepository.cachedHeroCredits(item)
        if (cached != null) {
            activeCredits = cached
        } else {
            delay(220L)
            activeCredits = trailerRepository.resolveHeroCredits(item)
        }
    }

    val ambientSourceUrl = item.posterURL ?: item.cardBackdropURL ?: item.backdropURL ?: activeMeta.backdropUrl
    var activeAmbientColor by remember {
        mutableStateOf(PosterColorExtractor.cachedPalette(activeItemKey)?.accentColor ?: CineAccentRed)
    }
    LaunchedEffect(activeItemKey, ambientSourceUrl) {
        val cached = PosterColorExtractor.cachedPalette(activeItemKey)
        if (cached != null) {
            activeAmbientColor = cached.accentColor
        } else if (!ambientSourceUrl.isNullOrBlank()) {
            delay(160L)
            val extracted = PosterColorExtractor.extractPalette(
                context = context,
                imageLoader = context.imageLoader,
                cacheKey = activeItemKey,
                url = ambientSourceUrl
            )
            if (extracted != null) {
                activeAmbientColor = extracted.accentColor
            }
        }
    }
    val animatedAmbientColorState = animateColorAsState(
        targetValue = activeAmbientColor,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "heroAmbientCinemaGlow"
    )
    val resolvedHeroAccent = remember(activeAmbientColor) {
        resolveDetailActionAccent(activeAmbientColor)
    }
    val animatedHeroAccentState = animateColorAsState(
        targetValue = resolvedHeroAccent,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "heroActionAccent"
    )

    // Quietly preload neighbor full-HD backdrops immediately, then pre-warm their metadata,
    // title logos, credits, and ambient palette so slide transitions happen with zero text-to-logo pop-in.
    LaunchedEffect(safeIndex, heroItems) {
        if (heroItems.size <= 1) return@LaunchedEffect
        val neighbors = buildList {
            add(heroItems[(safeIndex + 1) % heroItems.size])
            if (heroItems.size > 2) {
                add(heroItems[(safeIndex - 1 + heroItems.size) % heroItems.size])
            }
        }
        neighbors.forEach { neighbor ->
            val neighborUrl = normalizeTmdbBackdropUrl(neighbor.backdropURL)
                ?: normalizeTmdbBackdropUrl(neighbor.posterURL)
            if (!neighborUrl.isNullOrBlank()) {
                context.imageLoader.enqueue(buildHeroBackdropRequest(context, neighborUrl))
            }
        }
        delay(350L)
        neighbors.forEachIndexed { idx, neighbor ->
            val prewarmedMeta = try {
                trailerRepository.resolvePreviewMetadata(neighbor, allowNetwork = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val logoUrl = normalizeTmdbLogoUrl(prewarmedMeta?.logoUrl)
            if (!logoUrl.isNullOrBlank()) {
                context.imageLoader.enqueue(buildHeroLogoRequest(context, logoUrl))
            }
            if (idx == 0) {
                try {
                    trailerRepository.resolveHeroCredits(neighbor)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
                val neighborKey = "${neighbor.resolvedMediaType.rawValue}:${neighbor.id}"
                if (PosterColorExtractor.cachedPalette(neighborKey) == null) {
                    val paletteUrl = neighbor.posterURL
                        ?: neighbor.cardBackdropURL
                        ?: neighbor.backdropURL
                        ?: prewarmedMeta?.backdropUrl
                    if (!paletteUrl.isNullOrBlank()) {
                        try {
                            PosterColorExtractor.extractPalette(
                                context = context,
                                imageLoader = context.imageLoader,
                                cacheKey = neighborKey,
                                url = paletteUrl
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .background(CineObsidian)
            .clipToBounds()
    ) {
        val heroHeight = maxHeight
        val buttonRowReserve = when {
            hasResume && isCompactHeight -> 70.dp
            hasResume -> 78.dp
            isCompactHeight -> 48.dp
            else -> 56.dp
        }
        val editorialAvailableHeight = (heroHeight - topClearance - contentBottomInset - buttonRowReserve)
            .coerceAtLeast(110.dp)
        val isTightEditorial = isCompactHeight || editorialAvailableHeight < 210.dp
        val isVeryTightEditorial = editorialAvailableHeight < 168.dp

        // Layer 1: Full-HD backdrop with cinematic depth-bloom dissolve & gentle Ken Burns motion
        AnimatedContent(
            targetState = item,
            contentKey = { "${it.resolvedMediaType.rawValue}:${it.id}" },
            transitionSpec = {
                (fadeIn(animationSpec = tween(durationMillis = 820, easing = HeroEaseOutCubic)) +
                    scaleIn(
                        initialScale = 1.065f,
                        animationSpec = tween(durationMillis = 980, easing = HeroEaseOutExpo)
                    )) togetherWith
                    (fadeOut(animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)) +
                        scaleOut(
                            targetScale = 0.985f,
                            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
                        ))
            },
            label = "heroBackdropTransition",
            modifier = Modifier.fillMaxSize()
        ) { currentItem ->
            val currentKey = "${currentItem.resolvedMediaType.rawValue}:${currentItem.id}"
            val fallbackMeta = remember(currentKey) {
                trailerRepository.quickFallbackMetadata(currentItem)
            }
            val meta = if (currentKey == activeItemKey) activeMeta else fallbackMeta

            val heroBackdropUrl = normalizeTmdbBackdropUrl(currentItem.backdropURL ?: meta.backdropUrl)
                ?: normalizeTmdbBackdropUrl(currentItem.posterURL)
            val fallbackPreviewUrl = currentItem.cardBackdropURL ?: currentItem.backdropURL

            val backdropRequest = remember(heroBackdropUrl) {
                heroBackdropUrl?.let { url -> buildHeroBackdropRequest(context, url) }
            }
            val previewRequest = remember(fallbackPreviewUrl) {
                fallbackPreviewUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .allowRgb565(CineVaultApplication.instance.isLowRamTv)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(780, 439)
                        .scale(Scale.FILL)
                        .build()
                }
            }

            // Gentle GPU Ken Burns drift while the hero is expanded; freezing immediately on collapse
            // lets Android RenderThread reuse the cached hardware layer during the Hero -> Catalog fade.
            val kenBurnsScale = remember(currentKey) { Animatable(1.02f) }
            val kenBurnsDriftX = remember(currentKey) { Animatable(0f) }
            LaunchedEffect(currentKey, isHeroExpanded) {
                if (!isHeroExpanded) {
                    kenBurnsScale.stop()
                    kenBurnsDriftX.stop()
                    return@LaunchedEffect
                }
                val scaleRemaining = ((1.075f - kenBurnsScale.value) / (1.075f - 1.02f)).coerceIn(0f, 1f)
                val durationMs = (14_000f * scaleRemaining).roundToInt().coerceAtLeast(1)
                if (scaleRemaining > 0.001f) {
                    launch {
                        kenBurnsScale.animateTo(
                            targetValue = 1.075f,
                            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                        )
                    }
                    launch {
                        kenBurnsDriftX.animateTo(
                            targetValue = -14f,
                            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                        )
                    }
                }
            }

            val backdropModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = kenBurnsScale.value
                    scaleY = kenBurnsScale.value
                    translationX = kenBurnsDriftX.value
                }

            if (backdropRequest != null) {
                val hiResPainter = rememberAsyncImagePainter(
                    model = backdropRequest,
                    filterQuality = FilterQuality.High
                )
                val hiResLoaded = hiResPainter.state is AsyncImagePainter.State.Success
                val hiResFailed = hiResPainter.state is AsyncImagePainter.State.Error
                val previewPainter = if (!hiResLoaded && previewRequest != null) {
                    rememberAsyncImagePainter(
                        model = previewRequest,
                        filterQuality = FilterQuality.High
                    )
                } else {
                    null
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Instant cached backdrop underlayer while full-HD original decodes
                    if (previewPainter != null && previewPainter.state !is AsyncImagePainter.State.Error) {
                        Image(
                            painter = previewPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = backdropModifier
                        )
                    }

                    if (hiResFailed && previewPainter == null) {
                        PosterFallbackBox(title = currentItem.displayTitle)
                    } else if (!hiResFailed) {
                        Image(
                            painter = hiResPainter,
                            contentDescription = currentItem.displayTitle,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = backdropModifier
                        )
                    }
                }
            } else {
                PosterFallbackBox(title = currentItem.displayTitle)
            }
        }

        // Layer 2: Dynamic ambient cinema glow sits underneath the obsidian scrims so it never tints or clips the bottom seam
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val glow = animatedAmbientColorState.value
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to glow.copy(alpha = 0.16f),
                                0.48f to glow.copy(alpha = 0.07f),
                                1.0f to Color.Transparent
                            ),
                            center = Offset(size.width * 0.16f, size.height * 0.72f),
                            radius = size.maxDimension * 0.58f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to glow.copy(alpha = 0.09f),
                                1.0f to Color.Transparent
                            ),
                            center = Offset(size.width * 0.86f, size.height * 0.16f),
                            radius = size.maxDimension * 0.42f
                        )
                    )
                }
        )

        // Stationary edge scrims fade smoothly into pure CineObsidian so no hard edge appears against the background
        Box(modifier = Modifier.fillMaxSize().background(NetflixLeftScrim))
        Box(modifier = Modifier.fillMaxSize().background(NetflixVerticalScrim))

        // Layer 3: Choreographed editorial title, logo & metadata with crisp upward glide-in
        AnimatedContent(
            targetState = item,
            contentKey = { "${it.resolvedMediaType.rawValue}:${it.id}" },
            transitionSpec = {
                (fadeIn(
                    animationSpec = tween(
                        durationMillis = 520,
                        delayMillis = 120,
                        easing = HeroEaseOutCubic
                    )
                ) + slideInVertically(
                    animationSpec = tween(
                        durationMillis = 560,
                        delayMillis = 90,
                        easing = HeroEaseOutExpo
                    )
                ) { fullHeight -> (fullHeight / 14).coerceIn(14, 34) }) togetherWith
                    (fadeOut(
                        animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
                    ) + slideOutVertically(
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                    ) { fullHeight -> -(fullHeight / 20).coerceIn(10, 24) })
            },
            label = "heroEditorialTransition",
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
        ) { currentItem ->
            val currentKey = "${currentItem.resolvedMediaType.rawValue}:${currentItem.id}"
            val fallbackMeta = remember(currentKey) {
                trailerRepository.quickFallbackMetadata(currentItem)
            }
            val fallbackCredits = remember(currentKey) {
                trailerRepository.cachedHeroCredits(currentItem) ?: HeroCredits()
            }
            val meta = if (currentKey == activeItemKey) activeMeta else fallbackMeta
            val credits = if (currentKey == activeItemKey) activeCredits else fallbackCredits

            val heroLogoUrl = normalizeTmdbLogoUrl(meta.logoUrl)
            val logoRequest = remember(heroLogoUrl) {
                heroLogoUrl?.let { url -> buildHeroLogoRequest(context, url) }
            }

            val primaryGenre = meta.genres.firstOrNull { it.isNotBlank() }
            val cert = (credits.certification ?: meta.certification)?.takeIf { it.isNotBlank() }
            val runtimeOrSeasons = (credits.runtimeOrSeasons ?: meta.runtimeOrSeasons)?.takeIf { it.isNotBlank() }
            val vote = currentItem.voteAverage?.takeIf { it > 0.0 }
            val ratingLabel = vote?.let { String.format(Locale.US, "%.1f", it) }
            val synopsis = (meta.overview?.takeIf { it.isNotBlank() }
                ?: currentItem.overview?.takeIf { it.isNotBlank() }).orEmpty().trim()
            val tagline = (credits.tagline?.takeIf { it.isNotBlank() }
                ?: meta.tagline?.takeIf { it.isNotBlank() })?.trim()
            val starring = credits.starring.ifEmpty { meta.starring }.take(3)
            val resolvedEyebrow = eyebrowLabel.ifBlank {
                if (currentItem.resolvedMediaType == MediaType.TV) "SERIES" else "FILM"
            }
            val logoMaxHeight = when {
                isVeryTightEditorial -> 42.dp
                isTightEditorial -> 54.dp
                else -> 72.dp
            }
            val itemSpacing = when {
                isVeryTightEditorial -> 5.dp
                isTightEditorial -> 6.dp
                else -> 8.dp
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Signature CineVault editorial eyebrow with dynamic poster-accent vertical rail
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(14.dp)
                            .clip(CineShapes.Capsule)
                            .drawBehind { drawRect(animatedHeroAccentState.value) }
                    )
                    Image(
                        painter = painterResource(id = R.drawable.ic_cinevault_mark),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = resolvedEyebrow.uppercase(Locale.US),
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.6.sp,
                        maxLines = 1
                    )
                }

                // Official high-res title logo with clean bold white fallback
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .heightIn(max = logoMaxHeight)
                ) {
                    val logoPainter = logoRequest?.let {
                        rememberAsyncImagePainter(
                            model = it,
                            filterQuality = FilterQuality.High
                        )
                    }
                    val isLogoReady = logoPainter?.state is AsyncImagePainter.State.Success
                    val logoAlpha by animateFloatAsState(
                        targetValue = if (isLogoReady) 1f else 0f,
                        animationSpec = tween(durationMillis = 220, easing = HeroEaseOutCubic),
                        label = "heroLogoAlpha"
                    )
                    if (!isLogoReady) {
                        NetflixHeroFallbackTitle(
                            title = currentItem.displayTitle,
                            isTight = isTightEditorial,
                            isVeryTight = isVeryTightEditorial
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

                // Editorial theatrical tagline (reuses pre-warmed HeroCredits with zero extra calls)
                if (!tagline.isNullOrBlank() && !isVeryTightEditorial) {
                    Text(
                        text = tagline,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = if (isTightEditorial) 12.sp else 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        fontStyle = FontStyle.Italic,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        fontSize = when {
                            isVeryTightEditorial -> 12.5.sp
                            isTightEditorial -> 13.5.sp
                            else -> 14.5.sp
                        },
                        lineHeight = when {
                            isVeryTightEditorial -> 16.5.sp
                            isTightEditorial -> 18.5.sp
                            else -> 20.sp
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Subtle single-line cast credit when resolved and vertical room permits
                if (starring.isNotEmpty() && !isTightEditorial && editorialAvailableHeight >= 220.dp) {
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

        // Layer 4: Authentic Netflix TV action row kept outside AnimatedContent for steady D-pad focus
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
                                .drawBehind {
                                    drawRect(if (isHeroFocused) animatedHeroAccentState.value else Color.White.copy(alpha = 0.85f))
                                }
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
                    accentColor = resolvedHeroAccent,
                    isFocused = isHeroFocused && focusedButtonIndex == 0,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickPlay
                )
                NetflixHeroExpandableIconButton(
                    label = if (inWatchlist) "In My List" else "My List",
                    icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                    isActive = inWatchlist,
                    accentColor = resolvedHeroAccent,
                    isFocused = isHeroFocused && focusedButtonIndex == 1,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickToggleWatchlist
                )
                NetflixHeroExpandableIconButton(
                    label = "More Info",
                    icon = Icons.Default.Info,
                    isActive = false,
                    accentColor = resolvedHeroAccent,
                    isFocused = isHeroFocused && focusedButtonIndex == 2,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickDetails
                )
            }
        }

        // Layer 5: Signature Cinema Spotlight Strip (frosted mini-backdrop dock with GPU progress bar)
        if (heroItems.size > 1) {
            CinemaSpotlightStrip(
                heroItems = heroItems,
                safeIndex = safeIndex,
                accentColor = resolvedHeroAccent,
                isAutoRotateRunning = isHeroExpanded && isAutoRotateRunning,
                autoRotateDurationMs = autoRotateDurationMs,
                autoRotateResetKey = autoRotateResetKey,
                isCompact = isCompactHeight || maxWidth < 840.dp,
                showCounter = maxWidth >= 820.dp,
                onSelectIndex = onSelectHeroIndex,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = horizontalPadding, bottom = contentBottomInset)
            )
        }
    }
}

@Composable
private fun CinemaSpotlightStrip(
    heroItems: List<MediaItem>,
    safeIndex: Int,
    accentColor: Color,
    isAutoRotateRunning: Boolean,
    autoRotateDurationMs: Long,
    autoRotateResetKey: Any?,
    isCompact: Boolean,
    showCounter: Boolean,
    onSelectIndex: ((Int) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val visibleItems = remember(heroItems) { heroItems.take(6) }
    val activeIdx = safeIndex.coerceIn(0, visibleItems.lastIndex)
    val slideProgress = remember { Animatable(0f) }

    LaunchedEffect(isAutoRotateRunning, autoRotateDurationMs, autoRotateResetKey, activeIdx) {
        if (!isAutoRotateRunning || autoRotateDurationMs <= 0L) {
            slideProgress.stop()
            return@LaunchedEffect
        }
        slideProgress.snapTo(0f)
        slideProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = autoRotateDurationMs.toInt().coerceAtLeast(1000),
                easing = LinearEasing
            )
        )
    }

    val stripShape = RoundedCornerShape(10.dp)
    val thumbHeight = if (isCompact) 28.dp else 34.dp
    val activeThumbWidth = if (isCompact) 50.dp else 62.dp
    val inactiveThumbWidth = if (isCompact) 34.dp else 42.dp
    val thumbShape = RoundedCornerShape(5.dp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 6.dp),
        modifier = modifier
            .clip(stripShape)
            .background(SpotlightStripGlass)
            .border(1.dp, Color.White.copy(alpha = 0.16f), stripShape)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = SpotlightStripSpecularRim,
                    topLeft = Offset.Zero,
                    size = Size(size.width, 1.dp.toPx())
                )
            }
            .padding(horizontal = if (isCompact) 6.dp else 8.dp, vertical = if (isCompact) 5.dp else 6.dp)
    ) {
        if (showCounter) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 2.dp, end = 4.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%02d", activeIdx + 1),
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = DisplayFontFamily,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Text(
                    text = String.format(Locale.US, "/%02d", visibleItems.size),
                    color = Color.White.copy(alpha = 0.44f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = DisplayFontFamily,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
            }
        }

        for (i in visibleItems.indices) {
            val thumbItem = visibleItems[i]
            val isCurrent = i == activeIdx
            val thumbWidth by animateDpAsState(
                targetValue = if (isCurrent) activeThumbWidth else inactiveThumbWidth,
                animationSpec = tween(durationMillis = 320, easing = HeroEaseOutExpo),
                label = "spotlightThumbWidth_$i"
            )
            val thumbAlphaState = animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0.48f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "spotlightThumbAlpha_$i"
            )
            val thumbBorderColor by animateColorAsState(
                targetValue = if (isCurrent) accentColor else Color.White.copy(alpha = 0.16f),
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "spotlightThumbBorder_$i"
            )
            val thumbUrl = remember(thumbItem.id, thumbItem.backdropURL, thumbItem.posterURL) {
                normalizeTmdbThumbUrl(thumbItem.backdropURL ?: thumbItem.cardBackdropURL ?: thumbItem.posterURL)
            }
            val thumbRequest = remember(thumbUrl) {
                thumbUrl?.let { buildHeroThumbRequest(context, it) }
            }

            Box(
                modifier = Modifier
                    .width(thumbWidth)
                    .height(thumbHeight)
                    .clip(thumbShape)
                    .background(CineSurfaceControl)
                    .border(if (isCurrent) 1.5.dp else 1.dp, thumbBorderColor, thumbShape)
                    .then(
                        if (onSelectIndex != null) {
                            Modifier
                                .focusProperties { canFocus = false }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelectIndex(i) }
                                )
                        } else {
                            Modifier
                        }
                    )
            ) {
                if (thumbRequest != null) {
                    val painter = rememberAsyncImagePainter(
                        model = thumbRequest,
                        filterQuality = FilterQuality.Low
                    )
                    Image(
                        painter = painter,
                        contentDescription = thumbItem.displayTitle,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = thumbAlphaState.value }
                    )
                }
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = if (isAutoRotateRunning) slideProgress.value.coerceIn(0f, 1f) else 1f
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .background(accentColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflixHeroFallbackTitle(
    title: String,
    isTight: Boolean,
    isVeryTight: Boolean
) {
    Text(
        text = title,
        color = Color.White,
        fontSize = when {
            isVeryTight -> 26.sp
            isTight -> 32.sp
            else -> 42.sp
        },
        lineHeight = when {
            isVeryTight -> 29.sp
            isTight -> 35.sp
            else -> 46.sp
        },
        fontWeight = FontWeight.Black,
        fontFamily = DisplayFontFamily,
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
    accentColor: Color,
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val shape = CineShapes.Control
    val bgColor by animateColorAsState(
        targetValue = when {
            isPrimary && effectiveFocused -> accentColor
            isPrimary -> HeroNeutralPrimaryGlass
            effectiveFocused -> accentColor.copy(alpha = 0.28f).compositeOver(CineObsidian)
            else -> NetflixSecondarySurface
        },
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "netflixHeroBtnBg"
    )
    val btnScale by animateFloatAsState(
        targetValue = if (effectiveFocused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 160, easing = HeroEaseOutCubic),
        label = "netflixHeroBtnScale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isPrimary && effectiveFocused && accentColor.luminance() > 0.48f) {
            NetflixPlayDark
        } else {
            Color.White
        },
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "netflixHeroBtnContent"
    )
    val borderWidth = if (effectiveFocused) 2.dp else 1.dp
    val borderColor by animateColorAsState(
        targetValue = when {
            effectiveFocused && isPrimary -> Color.White
            effectiveFocused -> accentColor
            isPrimary -> Color.White.copy(alpha = 0.26f)
            else -> Color.White.copy(alpha = 0.20f)
        },
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "netflixHeroBtnBorder"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                scaleX = btnScale
                scaleY = btnScale
            }
            .height(if (isCompact) 38.dp else 44.dp)
            .clip(shape)
            .background(bgColor)
            .border(borderWidth, borderColor, shape)
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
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

@Composable
private fun NetflixHeroExpandableIconButton(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    accentColor: Color,
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val buttonHeight = if (isCompact) 38.dp else 44.dp
    val iconSize = 20.dp
    val collapsedPad = (buttonHeight - iconSize) / 2
    val startPad by animateDpAsState(
        targetValue = if (effectiveFocused) (if (isCompact) 14.dp else 16.dp) else collapsedPad,
        animationSpec = tween(durationMillis = 220, easing = HeroEaseOutCubic),
        label = "heroIconBtnStartPad"
    )
    val endPad by animateDpAsState(
        targetValue = if (effectiveFocused) (if (isCompact) 16.dp else 18.dp) else collapsedPad,
        animationSpec = tween(durationMillis = 220, easing = HeroEaseOutCubic),
        label = "heroIconBtnEndPad"
    )
    val bgColor by animateColorAsState(
        targetValue = if (effectiveFocused) {
            accentColor.copy(alpha = 0.28f).compositeOver(CineObsidian)
        } else {
            NetflixSecondarySurface
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "heroIconBtnBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            effectiveFocused -> accentColor
            isActive -> Color.White.copy(alpha = 0.42f)
            else -> Color.White.copy(alpha = 0.22f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "heroIconBtnBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = if (effectiveFocused) accentColor else Color.White,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "heroIconBtnTint"
    )
    val btnScale by animateFloatAsState(
        targetValue = if (effectiveFocused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 160, easing = HeroEaseOutCubic),
        label = "heroIconBtnScale"
    )
    val borderWidth = if (effectiveFocused) 2.dp else 1.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .graphicsLayer {
                scaleX = btnScale
                scaleY = btnScale
            }
            .height(buttonHeight)
            .widthIn(min = buttonHeight)
            .clip(CircleShape)
            .background(bgColor)
            .border(borderWidth, borderColor, CircleShape)
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(start = startPad, end = endPad)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
        AnimatedVisibility(
            visible = effectiveFocused,
            enter = expandHorizontally(
                animationSpec = tween(durationMillis = 220, easing = HeroEaseOutExpo),
                expandFrom = Alignment.Start
            ) + fadeIn(
                animationSpec = tween(durationMillis = 160, delayMillis = 40, easing = HeroEaseOutCubic)
            ),
            exit = shrinkHorizontally(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Start
            ) + fadeOut(
                animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)
            )
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = if (isCompact) 13.5.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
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
