package com.cinevault.tv.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PosterGradientPalette
import com.cinevault.tv.util.PosterColorExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private const val ACCENT_ANIM_DURATION_MS = 400
private const val ACCENT_DEBOUNCE_MS = 160L

val LocalCineAccent = compositionLocalOf<Color> { CineAccentRed }
val LocalCineOnAccent = compositionLocalOf<Color> { CineCrispWhite }
val LocalCineAccentPalette = compositionLocalOf<PosterGradientPalette> { PosterGradientPalette.NetflixRedFallback }
val LocalAdaptiveAccentController = staticCompositionLocalOf<AdaptiveAccentController?> { null }

/**
 * Current adaptive accent color extracted from the focused poster/hero or active Details/Player title.
 * Smoothly animated (~400ms) and falls back to [CineAccentRed] if extraction fails.
 */
val cineAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalCineAccent.current

/**
 * Contrast-safe foreground color (white or near-black) for text/icons rendered on top of [cineAccent].
 */
val cineOnAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = LocalCineOnAccent.current

/**
 * Current adaptive [PosterGradientPalette] including soft dark background tint colors.
 */
val cineAccentPalette: PosterGradientPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalCineAccentPalette.current

/**
 * Returns a contrast-safe foreground color (white or deep obsidian) for any background color.
 */
fun readableOnColor(background: Color): Color {
    val bgLum = background.luminance().toDouble()
    val whiteContrast = (1.0 + 0.05) / (bgLum + 0.05)
    val darkLum = 0.005 // ~#0A0A0A
    val darkContrast = (bgLum + 0.05) / (darkLum + 0.05)
    return if (whiteContrast >= darkContrast) CineCrispWhite else Color(0xFF0A0A0A)
}

/**
 * Ensures extracted accent colors remain vivid and readable on dark TV backgrounds.
 * Falls back to [CineAccentRed] if extraction returned null or a near-invisible monochrome grey.
 */
private fun normalizeAdaptivePalette(raw: PosterGradientPalette?): PosterGradientPalette {
    if (raw == null) return PosterGradientPalette.NetflixRedFallback
    val c = raw.accentColor
    val maxCh = max(c.red, max(c.green, c.blue))
    val minCh = min(c.red, min(c.green, c.blue))
    val saturation = if (maxCh > 0.001f) (maxCh - minCh) / maxCh else 0f
    val lum = c.luminance()
    // PosterColorExtractor returns a dark neutral grey (0.22, 0.24, 0.28) for B&W posters;
    // keep the extracted dark background tint but fall back to original red for readable accents.
    val accentTooWeak = (saturation < 0.14f && lum < 0.25f) || lum < 0.09f
    return if (accentTooWeak) {
        raw.copy(
            accentR = CineAccentRed.red,
            accentG = CineAccentRed.green,
            accentB = CineAccentRed.blue
        )
    } else {
        raw
    }
}

private fun isReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        val transitionScale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            1f
        )
        val animatorScale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        transitionScale == 0f || animatorScale == 0f
    }.getOrDefault(false)
}

@Stable
class AdaptiveAccentController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    var targetPalette by mutableStateOf(PosterGradientPalette.NetflixRedFallback)
        private set

    private var activeKey: String? = null
    private var extractionJob: Job? = null

    fun requestForItem(item: MediaItem?) {
        if (item == null) {
            resetToDefault()
            return
        }
        val key = "${item.resolvedMediaType.rawValue}:${item.id}"
        val url = item.cardPosterURL ?: item.posterURL ?: item.cardBackdropURL ?: item.backdropURL
        request(cacheKey = key, posterUrl = url, debounceMs = ACCENT_DEBOUNCE_MS)
    }

    fun request(
        cacheKey: String?,
        posterUrl: String?,
        debounceMs: Long = ACCENT_DEBOUNCE_MS
    ) {
        if (cacheKey == null || posterUrl.isNullOrBlank()) {
            resetToDefault()
            return
        }
        if (cacheKey == activeKey) return
        activeKey = cacheKey
        extractionJob?.cancel()

        // Fast path: synchronous cache hit avoids debounce latency and coroutine churn
        PosterColorExtractor.cachedPalette(cacheKey)?.let { cached ->
            targetPalette = normalizeAdaptivePalette(cached)
            return
        }

        extractionJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val extracted = runCatching {
                PosterColorExtractor.extractPalette(
                    context = context,
                    imageLoader = context.imageLoader,
                    cacheKey = cacheKey,
                    url = posterUrl
                )
            }.getOrNull()
            if (activeKey == cacheKey) {
                targetPalette = normalizeAdaptivePalette(extracted)
            }
        }
    }

    fun resetToDefault() {
        if (activeKey == null && targetPalette == PosterGradientPalette.NetflixRedFallback) return
        activeKey = null
        extractionJob?.cancel()
        targetPalette = PosterGradientPalette.NetflixRedFallback
    }
}

@Composable
fun AdaptiveAccentProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val controller = remember(appContext, scope) { AdaptiveAccentController(appContext, scope) }
    val reduceMotion = remember(appContext) { isReduceMotionEnabled(appContext) }
    val spec = remember(reduceMotion) {
        tween<Color>(
            durationMillis = if (reduceMotion) 0 else ACCENT_ANIM_DURATION_MS,
            easing = FastOutSlowInEasing
        )
    }

    val target = controller.targetPalette
    val animatedAccent by animateColorAsState(
        targetValue = target.accentColor,
        animationSpec = spec,
        label = "adaptiveAccent"
    )
    val animatedPrimary by animateColorAsState(
        targetValue = target.primaryColor,
        animationSpec = spec,
        label = "adaptivePrimaryTint"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = target.secondaryColor,
        animationSpec = spec,
        label = "adaptiveSecondaryTint"
    )
    val animatedOnAccent = remember(animatedAccent) { readableOnColor(animatedAccent) }
    val animatedPalette = remember(animatedPrimary, animatedSecondary, animatedAccent) {
        PosterGradientPalette(
            r1 = animatedPrimary.red, g1 = animatedPrimary.green, b1 = animatedPrimary.blue,
            r2 = animatedSecondary.red, g2 = animatedSecondary.green, b2 = animatedSecondary.blue,
            accentR = animatedAccent.red, accentG = animatedAccent.green, accentB = animatedAccent.blue
        )
    }

    CompositionLocalProvider(
        LocalAdaptiveAccentController provides controller,
        LocalCineAccent provides animatedAccent,
        LocalCineOnAccent provides animatedOnAccent,
        LocalCineAccentPalette provides animatedPalette,
        content = content
    )
}

/**
 * Pins the adaptive accent and background gradient palette to a specific movie/show poster
 * for the duration of this scope (used by DetailScreen and WatchScreen so playback always
 * retains the playing title's color, including Continue Watching and deep links).
 */
@Composable
fun ProvidePosterAdaptiveAccent(
    cacheKey: String,
    posterUrl: String?,
    fallbackPosterUrl: String? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val reduceMotion = remember(appContext) { isReduceMotionEnabled(appContext) }
    val spec = remember(reduceMotion) {
        tween<Color>(
            durationMillis = if (reduceMotion) 0 else ACCENT_ANIM_DURATION_MS,
            easing = FastOutSlowInEasing
        )
    }
    val inheritedPalette = LocalCineAccentPalette.current

    var pinnedPalette by remember(cacheKey) {
        mutableStateOf(
            PosterColorExtractor.cachedPalette(cacheKey)?.let(::normalizeAdaptivePalette)
                ?: inheritedPalette
        )
    }

    LaunchedEffect(cacheKey, posterUrl, fallbackPosterUrl) {
        val cached = PosterColorExtractor.cachedPalette(cacheKey)
        if (cached != null) {
            pinnedPalette = normalizeAdaptivePalette(cached)
            return@LaunchedEffect
        }
        val primaryUrl = posterUrl?.takeIf { it.isNotBlank() } ?: fallbackPosterUrl?.takeIf { it.isNotBlank() }
        val extracted = if (!primaryUrl.isNullOrBlank()) {
            runCatching {
                PosterColorExtractor.extractPalette(
                    context = appContext,
                    imageLoader = appContext.imageLoader,
                    cacheKey = cacheKey,
                    url = primaryUrl
                )
            }.getOrNull()
        } else {
            null
        }
        val resolved = if (extracted == null && !fallbackPosterUrl.isNullOrBlank() && fallbackPosterUrl != primaryUrl) {
            runCatching {
                PosterColorExtractor.extractPalette(
                    context = appContext,
                    imageLoader = appContext.imageLoader,
                    cacheKey = cacheKey,
                    url = fallbackPosterUrl
                )
            }.getOrNull()
        } else {
            extracted
        }
        pinnedPalette = normalizeAdaptivePalette(resolved)
    }

    val animatedAccent by animateColorAsState(
        targetValue = pinnedPalette.accentColor,
        animationSpec = spec,
        label = "pinnedAdaptiveAccent"
    )
    val animatedPrimary by animateColorAsState(
        targetValue = pinnedPalette.primaryColor,
        animationSpec = spec,
        label = "pinnedAdaptivePrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = pinnedPalette.secondaryColor,
        animationSpec = spec,
        label = "pinnedAdaptiveSecondary"
    )
    val animatedOnAccent = remember(animatedAccent) { readableOnColor(animatedAccent) }
    val animatedPalette = remember(animatedPrimary, animatedSecondary, animatedAccent) {
        PosterGradientPalette(
            r1 = animatedPrimary.red, g1 = animatedPrimary.green, b1 = animatedPrimary.blue,
            r2 = animatedSecondary.red, g2 = animatedSecondary.green, b2 = animatedSecondary.blue,
            accentR = animatedAccent.red, accentG = animatedAccent.green, accentB = animatedAccent.blue
        )
    }

    CompositionLocalProvider(
        LocalCineAccent provides animatedAccent,
        LocalCineOnAccent provides animatedOnAccent,
        LocalCineAccentPalette provides animatedPalette,
        content = content
    )
}
