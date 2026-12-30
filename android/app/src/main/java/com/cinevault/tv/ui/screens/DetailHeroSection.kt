package com.cinevault.tv.ui.screens

import android.content.Context
import android.graphics.Rect
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.cinevault.tv.R
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineInfo
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSuccess
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineWarning
import java.util.Locale

private val DetailHeroHorizontalScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.96f),
        0.30f to Color.Black.copy(alpha = 0.78f),
        0.50f to Color.Black.copy(alpha = 0.30f),
        0.66f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val DetailHeroHorizontalScrimCinematic = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.52f),
        0.22f to Color.Black.copy(alpha = 0.28f),
        0.42f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val DetailHeroVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.36f),
        0.16f to Color.Transparent,
        0.54f to Color.Transparent,
        0.84f to CineObsidian.copy(alpha = 0.78f),
        1.0f to CineObsidian
    )
)

/**
 * Inert host container for background trailer views (ExoPlayer / YouTube WebView).
 * Guarantees that neither Android TV D-pad focus nor KEYCODE_BACK can ever be
 * stolen or consumed by an embedded player or WebView.
 */
private class NonInteractiveVideoContainer(context: Context) : FrameLayout(context) {
    init {
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = false
        isLongClickable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean = false
    override fun dispatchKeyEventPreIme(event: KeyEvent?): Boolean = false
    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true
    override fun onTouchEvent(event: MotionEvent?): Boolean = false
    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean = false
}

internal enum class SourcePreviewState {
    HIDDEN,
    LOADING,
    PARTIAL,
    READY,
    NONE
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun DetailHeroSection(
    heroHeight: Dp,
    heroActionWidth: Dp,
    hPad: Dp,
    vPad: Dp,
    topSafePad: Dp = vPad,
    previewBackdropRequest: ImageRequest? = null,
    backdropRequest: ImageRequest?,
    logoRequest: ImageRequest?,
    stillZoomProvider: () -> Float,
    shouldAttachVideo: Boolean,
    trailerSource: TrailerSource?,
    playerHolder: TrailerPreviewPlayerHolder,
    videoAlphaProvider: () -> Float,
    cinematicFadeProvider: () -> Float = { 0f },
    isTV: Boolean,
    resolvedTitle: String,
    resolvedYear: String,
    primaryGenre: String?,
    resolvedRuntime: String,
    qualityBadge: String,
    hasDolbyVision: Boolean = false,
    hdrBadge: String? = null,
    audioBadge: String? = null,
    languageSummary: String? = null,
    resolvedRating: Double?,
    resolvedCert: String?,
    contentWarnings: List<String>,
    resolvedOverview: String?,
    isDetailLoaded: Boolean,
    loadError: String?,
    inWatchlist: Boolean,
    isLiked: Boolean,
    isWatched: Boolean,
    hasMuteButton: Boolean,
    isMuted: Boolean,
    ctaText: String,
    resumeProgressFraction: Float? = null,
    remainingTimeText: String? = null,
    sourcePreviewText: String? = null,
    sourcePreviewState: SourcePreviewState = SourcePreviewState.HIDDEN,
    showEpisodesOrTrailersButton: Boolean,
    showRatingsMapButton: Boolean = false,
    addFocusRequester: FocusRequester,
    likeFocusRequester: FocusRequester,
    watchedFocusRequester: FocusRequester,
    muteFocusRequester: FocusRequester,
    playFocusRequester: FocusRequester,
    castCrewStudiosFocusRequester: FocusRequester,
    episodesMoreFocusRequester: FocusRequester,
    ratingsMapFocusRequester: FocusRequester? = null,
    moreLikeFocusRequester: FocusRequester,
    reviewsFocusRequester: FocusRequester,
    onHeroFocusChanged: (Boolean) -> Unit,
    onHeroSlotFocused: (String) -> Unit = {},
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatched: () -> Unit,
    onToggleMute: () -> Unit,
    onPlayClick: () -> Unit,
    onCastCrewStudiosClick: () -> Unit,
    onEpisodesOrTrailersClick: () -> Unit,
    onRatingsMapClick: (() -> Unit)? = null,
    onMoreLikeThisClick: () -> Unit,
    onReviewsClick: () -> Unit,
    onRetryLoad: (() -> Unit)? = null,
    ambientGlowColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val animatedAmbientGlow by animateColorAsState(
        targetValue = ambientGlowColor?.let { resolveDetailActionAccent(it) } ?: Color.Transparent,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "detailAmbientCinemaGlow"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
    ) {
        // Backdrop with instant RAM-cached preview layer underneath the high-res 1280x720 hero
        Box(
            modifier = Modifier.matchParentSize()
        ) {
            val heroPainter = backdropRequest?.let { rememberAsyncImagePainter(model = it) }
            val heroLoaded = heroPainter?.state is AsyncImagePainter.State.Success
            val previewPainter = if (!heroLoaded && previewBackdropRequest != null) {
                rememberAsyncImagePainter(model = previewBackdropRequest)
            } else {
                null
            }
            val heroModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val zoom = stillZoomProvider()
                    scaleX = zoom
                    scaleY = zoom
                }

            if (previewPainter != null && previewPainter.state !is AsyncImagePainter.State.Error) {
                Image(
                    painter = previewPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = heroModifier
                )
            }

            if (heroPainter != null) {
                if (heroPainter.state is AsyncImagePainter.State.Error && previewPainter == null) {
                    PosterFallbackBox(title = resolvedTitle)
                } else {
                    Image(
                        painter = heroPainter,
                        contentDescription = resolvedTitle,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = heroModifier
                    )
                }
            } else if (previewPainter == null) {
                PosterFallbackBox(title = resolvedTitle)
            }
        }

        // Shared trailer preview layer (crossfades in after ~1s once ready)
        if (shouldAttachVideo && trailerSource != null) {
            when (trailerSource) {
                is TrailerSource.DirectStream -> {
                    AndroidView(
                        factory = { ctx ->
                            NonInteractiveVideoContainer(ctx).apply {
                                val playerView = playerHolder.getOrCreateExoPlayerView(ctx)
                                (playerView.parent as? ViewGroup)?.removeView(playerView)
                                addView(
                                    playerView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        onRelease = { container -> container.removeAllViews() },
                        modifier = Modifier
                            .matchParentSize()
                            .focusProperties { canFocus = false }
                            .graphicsLayer { alpha = videoAlphaProvider() }
                    )
                }
                is TrailerSource.YouTube -> {
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .matchParentSize()
                            .clipToBounds()
                    ) {
                        val ytSizeModifier = if (maxWidth > 0.dp && maxHeight > 0.dp) {
                            // Lightly overscale 16:9 YouTube preview to crop player chrome without
                            // allocating an oversized WebView GPU framebuffer on low-RAM Android TVs.
                            val targetH = maxOf(maxHeight * 1.15f, maxWidth * (9f / 16f))
                            val targetW = targetH * (16f / 9f)
                            Modifier.requiredSize(width = targetW, height = targetH)
                        } else {
                            Modifier.fillMaxSize()
                        }
                        AndroidView(
                            factory = { ctx ->
                                NonInteractiveVideoContainer(ctx).apply {
                                    val ytView = playerHolder.getOrCreateYouTubePlayerView(ctx)
                                    (ytView.parent as? ViewGroup)?.removeView(ytView)
                                    addView(
                                        ytView,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            },
                            onRelease = { container -> container.removeAllViews() },
                            modifier = ytSizeModifier
                                .focusProperties { canFocus = false }
                                .graphicsLayer { alpha = videoAlphaProvider() }
                        )
                    }
                }
            }
        }

        // Rich left-to-right scrim for crisp logo, synopsis, and vertical action menu readability;
        // lightens smoothly during cinematic fade so the background trailer stands out clearly.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val p = cinematicFadeProvider().coerceIn(0f, 1f)
                    if (p < 0.999f) {
                        drawRect(brush = DetailHeroHorizontalScrim, alpha = 1f - p)
                    }
                    if (p > 0.001f) {
                        drawRect(brush = DetailHeroHorizontalScrimCinematic, alpha = p)
                    }
                }
        )

        // Smooth bottom dark gradient blending directly into CineObsidian
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(DetailHeroVerticalScrim)
        )

        // Dynamic ambient cinema glow tinted from the title's poster palette (pure draw phase)
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    if (animatedAmbientGlow.alpha > 0.005f) {
                        val videoDamp = (1f - 0.35f * videoAlphaProvider()).coerceIn(0.6f, 1f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to animatedAmbientGlow.copy(alpha = 0.16f * videoDamp),
                                    0.48f to animatedAmbientGlow.copy(alpha = 0.07f * videoDamp),
                                    1.0f to Color.Transparent
                                ),
                                center = Offset(size.width * 0.15f, size.height * 0.72f),
                                radius = size.maxDimension * 0.62f
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to animatedAmbientGlow.copy(alpha = 0.08f * videoDamp),
                                    1.0f to Color.Transparent
                                ),
                                center = Offset(size.width * 0.85f, size.height * 0.18f),
                                radius = size.maxDimension * 0.40f
                            )
                        )
                    }
                }
        )

        val heroBottomPad = when {
            heroHeight <= 520.dp -> 14.dp
            heroHeight <= 600.dp -> 18.dp
            else -> vPad
        }
        val availableHeroHeight = (heroHeight - topSafePad - heroBottomPad).coerceAtLeast(320.dp)
        val isShortHero = availableHeroHeight <= 535.dp
        val logoMaxH = when {
            availableHeroHeight <= 455.dp -> if (showRatingsMapButton) 54.dp else 62.dp
            availableHeroHeight <= 535.dp -> if (showRatingsMapButton) 74.dp else 82.dp
            availableHeroHeight <= 610.dp -> 96.dp
            else -> 124.dp
        }
        val heroActionBtnHeight = when {
            availableHeroHeight <= 455.dp -> 30.dp
            availableHeroHeight < 485.dp -> 31.dp
            availableHeroHeight <= 535.dp -> 33.dp
            availableHeroHeight <= 610.dp -> 36.dp
            else -> 40.dp
        }
        val actionRowGap = when {
            availableHeroHeight <= 455.dp -> 2.dp
            availableHeroHeight <= 535.dp -> 2.5.dp
            availableHeroHeight <= 610.dp -> 3.dp
            else -> 4.dp
        }
        val heroCircleBtnSize = when {
            availableHeroHeight <= 455.dp -> 30.dp
            availableHeroHeight <= 535.dp -> 34.dp
            availableHeroHeight <= 610.dp -> 36.dp
            else -> 38.dp
        }
        val sectionGap = when {
            availableHeroHeight <= 455.dp -> 3.dp
            availableHeroHeight <= 535.dp -> 4.dp
            availableHeroHeight <= 610.dp -> 5.dp
            else -> 7.dp
        }
        val metaGap = when {
            availableHeroHeight <= 455.dp -> 2.dp
            availableHeroHeight <= 535.dp -> 3.dp
            availableHeroHeight <= 610.dp -> 4.dp
            else -> 5.dp
        }
        val synopsisMaxLines = if (availableHeroHeight >= 635.dp) 3 else 2
        val synopsisFontSize = when {
            availableHeroHeight <= 455.dp -> 12.5.sp
            availableHeroHeight <= 535.dp -> 13.sp
            availableHeroHeight <= 610.dp -> 13.5.sp
            else -> 14.sp
        }
        val synopsisLineHeight = when {
            availableHeroHeight <= 455.dp -> 16.sp
            availableHeroHeight <= 535.dp -> 17.5.sp
            availableHeroHeight <= 610.dp -> 18.sp
            else -> 19.5.sp
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxHeight()
                .fillMaxWidth(0.54f)
                .widthIn(max = 560.dp)
                .padding(
                    start = hPad,
                    end = 20.dp,
                    top = topSafePad,
                    bottom = heroBottomPad
                )
                .onFocusChanged { onHeroFocusChanged(it.hasFocus) }
        ) {
            // Flexible top spacer centers hero content when space allows, but shrinks to 0dp
            // before ever allowing the eyebrow/title to clip past topSafePad.
            Spacer(modifier = Modifier.weight(0.45f))

            var logoBottomY by remember { mutableFloatStateOf(0f) }
            var iconRowTopY by remember { mutableFloatStateOf(0f) }

            Column(
                verticalArrangement = Arrangement.spacedBy(sectionGap),
                modifier = Modifier.fillMaxWidth()
            ) {
            // Branded SERIES / FILM eyebrow above title logo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.graphicsLayer { alpha = 1f - cinematicFadeProvider() }
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_cinevault_mark),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isTV) "SERIES" else "FILM",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp,
                    maxLines = 1
                )
            }

            // Title logo with crisp fallback (~1.5x larger, aspect ratio preserved, stays at 100% alpha during cinematic fade)
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = logoMaxH)
                    .zIndex(1f)
                    .onGloballyPositioned { coords ->
                        logoBottomY = coords.positionInRoot().y + coords.size.height
                    }
                    .graphicsLayer {
                        val p = cinematicFadeProvider().coerceIn(0f, 1f)
                        val s = 1f - 0.14f * p
                        val gapPx = 10.dp.toPx()
                        val targetDropPx = if (iconRowTopY > logoBottomY) {
                            (iconRowTopY - logoBottomY - gapPx).coerceAtLeast(0f)
                        } else {
                            0f
                        }
                        translationY = targetDropPx * p
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0f, 1f)
                    }
            ) {
                if (logoRequest != null) {
                    val logoPainter = rememberAsyncImagePainter(model = logoRequest)
                    val isLogoReady = logoPainter.state is AsyncImagePainter.State.Success
                    val logoAlphaState = animateFloatAsState(
                        targetValue = if (isLogoReady) 1f else 0f,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                        label = "detailLogoAlpha"
                    )
                    if (!isLogoReady) {
                        DetailFallbackTitle(title = resolvedTitle, compact = isShortHero)
                    }
                    if (logoPainter.state !is AsyncImagePainter.State.Error) {
                        Image(
                            painter = logoPainter,
                            contentDescription = resolvedTitle,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = logoMaxH)
                                .graphicsLayer { alpha = logoAlphaState.value }
                        )
                    }
                } else {
                    DetailFallbackTitle(title = resolvedTitle, compact = isShortHero)
                }
            }

            // Metadata Block (Line 1: Year • Genre • Runtime • ★; Line 2: Cert, 4K/HD, DV, HDR, Audio & Languages badges)
            Column(
                verticalArrangement = Arrangement.spacedBy(metaGap),
                modifier = Modifier.graphicsLayer { alpha = 1f - cinematicFadeProvider() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    var hasPrevMeta = false
                    if (resolvedYear.isNotEmpty()) {
                        Text(
                            text = resolvedYear,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        hasPrevMeta = true
                    }
                    if (primaryGenre != null) {
                        if (hasPrevMeta) {
                            Text(
                                text = "•",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = primaryGenre,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        hasPrevMeta = true
                    }
                    if (resolvedRuntime.isNotEmpty()) {
                        if (hasPrevMeta) {
                            Text(
                                text = "•",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = resolvedRuntime,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    if (resolvedRating != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = CineGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", resolvedRating),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Spec badges row: Certification, Quality, DV, HDR, Audio, and Languages icons
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (resolvedCert != null) {
                        DetailSpecBadge(
                            text = resolvedCert.uppercase(Locale.US),
                            filled = true
                        )
                    }
                    DetailSpecBadge(
                        text = qualityBadge,
                        highlighted = qualityBadge == "4K"
                    )
                    if (hasDolbyVision) {
                        DetailSpecIconBadge(
                            text = "DV",
                            icon = Icons.Default.AutoAwesome,
                            accentColor = CineGold
                        )
                    }
                    if (!hdrBadge.isNullOrBlank()) {
                        DetailSpecIconBadge(
                            text = hdrBadge,
                            icon = Icons.Default.HdrOn,
                            accentColor = CineInfo
                        )
                    }
                    if (!audioBadge.isNullOrBlank()) {
                        DetailSpecIconBadge(
                            text = audioBadge,
                            icon = Icons.AutoMirrored.Filled.VolumeUp
                        )
                    }
                    if (!languageSummary.isNullOrBlank()) {
                        DetailSpecIconBadge(
                            text = languageSummary,
                            icon = Icons.Default.Language
                        )
                    }
                }

                if (contentWarnings.isNotEmpty()) {
                    Text(
                        text = contentWarnings.joinToString(", "),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (sourcePreviewState != SourcePreviewState.HIDDEN && !sourcePreviewText.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (sourcePreviewState) {
                            SourcePreviewState.READY -> Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = CineSuccess,
                                modifier = Modifier.size(14.dp)
                            )
                            SourcePreviewState.PARTIAL -> CircularProgressIndicator(
                                color = CineSuccess,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(11.dp)
                            )
                            SourcePreviewState.LOADING -> CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.56f),
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(11.dp)
                            )
                            SourcePreviewState.NONE -> Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(CineGold)
                            )
                            SourcePreviewState.HIDDEN -> Unit
                        }
                        Text(
                            text = sourcePreviewText,
                            color = when (sourcePreviewState) {
                                SourcePreviewState.READY, SourcePreviewState.PARTIAL -> Color.White.copy(alpha = 0.84f)
                                SourcePreviewState.NONE -> Color.White.copy(alpha = 0.64f)
                                else -> Color.White.copy(alpha = 0.56f)
                            },
                            fontSize = 12.sp,
                            fontWeight = if (sourcePreviewState == SourcePreviewState.READY || sourcePreviewState == SourcePreviewState.PARTIAL) {
                                FontWeight.Medium
                            } else {
                                FontWeight.Normal
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Synopsis preview
            if (resolvedOverview != null) {
                Text(
                    text = resolvedOverview,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = synopsisFontSize,
                    lineHeight = synopsisLineHeight,
                    maxLines = synopsisMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = 1f - cinematicFadeProvider() }
                )
            } else if (!isDetailLoaded && loadError == null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.graphicsLayer { alpha = 1f - cinematicFadeProvider() }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CineSurface)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CineCard)
                    )
                }
            } else if (loadError != null && onRetryLoad != null) {
                Text(
                    text = loadError,
                    color = CineWarning,
                    fontSize = 12.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = 1f - cinematicFadeProvider() }
                )
            }

            // Clean borderless icon action row directly above vertical menu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .padding(top = if (isShortHero) 2.dp else 4.dp)
                    .onGloballyPositioned { coords ->
                        iconRowTopY = coords.positionInRoot().y
                    }
                    .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                    .focusRestorer()
            ) {
                DetailHeroCircleButton(
                    icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = if (inWatchlist) "Remove from list" else "Add to list",
                    isActive = inWatchlist,
                    ghostResting = true,
                    size = heroCircleBtnSize,
                    accentColor = ambientGlowColor,
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .focusRequester(addFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("add") }
                        .focusProperties {
                            up = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = likeFocusRequester
                            down = playFocusRequester
                        }
                )

                DetailHeroCircleButton(
                    icon = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                    contentDescription = if (isLiked) "Remove like" else "Like",
                    isActive = isLiked,
                    ghostResting = true,
                    size = heroCircleBtnSize,
                    accentColor = ambientGlowColor,
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .focusRequester(likeFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("like") }
                        .focusProperties {
                            up = FocusRequester.Cancel
                            left = addFocusRequester
                            right = watchedFocusRequester
                            down = playFocusRequester
                        }
                )

                DetailHeroCircleButton(
                    icon = if (isWatched) Icons.Default.CheckCircle else Icons.Outlined.CheckCircle,
                    contentDescription = if (isWatched) "Mark as unwatched" else "Mark as watched",
                    isActive = isWatched,
                    ghostResting = true,
                    size = heroCircleBtnSize,
                    accentColor = ambientGlowColor,
                    onClick = onToggleWatched,
                    modifier = Modifier
                        .focusRequester(watchedFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("watched") }
                        .focusProperties {
                            up = FocusRequester.Cancel
                            left = likeFocusRequester
                            right = if (hasMuteButton) muteFocusRequester else FocusRequester.Cancel
                            down = playFocusRequester
                        }
                )

                if (hasMuteButton) {
                    DetailHeroCircleButton(
                        icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute trailer" else "Mute trailer",
                        isActive = false,
                        subtle = true,
                        ghostResting = true,
                        size = heroCircleBtnSize,
                        accentColor = ambientGlowColor,
                        onClick = onToggleMute,
                        modifier = Modifier
                            .focusRequester(muteFocusRequester)
                            .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("mute") }
                            .focusProperties {
                                up = FocusRequester.Cancel
                                left = watchedFocusRequester
                                right = FocusRequester.Cancel
                                down = playFocusRequester
                            }
                    )
                }
            }

            if (resumeProgressFraction != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .width(heroActionWidth)
                        .padding(top = 4.dp)
                        .graphicsLayer { alpha = 1f - cinematicFadeProvider() }
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(resumeProgressFraction)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.85f))
                        )
                    }
                    if (!remainingTimeText.isNullOrBlank()) {
                        Text(
                            text = remainingTimeText,
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Hybrid poster-dominant focus menu: accent only on the focused item; Play rests in neutral translucent grey
            Column(
                verticalArrangement = Arrangement.spacedBy(actionRowGap),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                DetailActionButton(
                    text = ctaText,
                    icon = Icons.Default.PlayArrow,
                    buttonHeight = heroActionBtnHeight,
                    accentColor = ambientGlowColor,
                    isPrimary = true,
                    onClick = onPlayClick,
                    modifier = Modifier
                        .widthIn(max = heroActionWidth)
                        .graphicsLayer { alpha = 1f - 0.40f * cinematicFadeProvider() }
                        .focusRequester(playFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("play") }
                        .focusProperties {
                            up = addFocusRequester
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            down = castCrewStudiosFocusRequester
                        }
                )

                DetailActionButton(
                    text = "Cast, Director & Studios",
                    icon = Icons.Default.Groups,
                    buttonHeight = heroActionBtnHeight,
                    accentColor = ambientGlowColor,
                    onClick = onCastCrewStudiosClick,
                    modifier = Modifier
                        .widthIn(max = heroActionWidth)
                        .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                        .focusRequester(castCrewStudiosFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("cast") }
                        .focusProperties {
                            up = playFocusRequester
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            down = if (showEpisodesOrTrailersButton) episodesMoreFocusRequester else moreLikeFocusRequester
                        }
                )

                if (showEpisodesOrTrailersButton) {
                    DetailActionButton(
                        text = if (isTV) "Episodes & More" else "Trailers & More",
                        icon = Icons.Default.VideoLibrary,
                        buttonHeight = heroActionBtnHeight,
                        accentColor = ambientGlowColor,
                        onClick = onEpisodesOrTrailersClick,
                        modifier = Modifier
                            .widthIn(max = heroActionWidth)
                            .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                            .focusRequester(episodesMoreFocusRequester)
                            .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("episodes") }
                            .focusProperties {
                                up = castCrewStudiosFocusRequester
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                down = if (showRatingsMapButton && ratingsMapFocusRequester != null) {
                                    ratingsMapFocusRequester
                                } else {
                                    moreLikeFocusRequester
                                }
                            }
                    )
                }

                if (showRatingsMapButton && ratingsMapFocusRequester != null && onRatingsMapClick != null) {
                    DetailActionButton(
                        text = "Ratings Map",
                        icon = Icons.Default.BarChart,
                        buttonHeight = heroActionBtnHeight,
                        accentColor = ambientGlowColor,
                        onClick = onRatingsMapClick,
                        modifier = Modifier
                            .widthIn(max = heroActionWidth)
                            .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                            .focusRequester(ratingsMapFocusRequester)
                            .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("ratingsMap") }
                            .focusProperties {
                                up = if (showEpisodesOrTrailersButton) episodesMoreFocusRequester else castCrewStudiosFocusRequester
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                down = moreLikeFocusRequester
                            }
                    )
                }

                DetailActionButton(
                    text = "More Like This",
                    icon = Icons.Default.GridView,
                    buttonHeight = heroActionBtnHeight,
                    accentColor = ambientGlowColor,
                    onClick = onMoreLikeThisClick,
                    modifier = Modifier
                        .widthIn(max = heroActionWidth)
                        .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                        .focusRequester(moreLikeFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("moreLike") }
                        .focusProperties {
                            up = when {
                                showRatingsMapButton && ratingsMapFocusRequester != null -> ratingsMapFocusRequester
                                showEpisodesOrTrailersButton -> episodesMoreFocusRequester
                                else -> castCrewStudiosFocusRequester
                            }
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            down = reviewsFocusRequester
                        }
                )

                DetailActionButton(
                    text = "Reviews",
                    icon = Icons.Default.RateReview,
                    buttonHeight = heroActionBtnHeight,
                    accentColor = ambientGlowColor,
                    onClick = onReviewsClick,
                    modifier = Modifier
                        .widthIn(max = heroActionWidth)
                        .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                        .focusRequester(reviewsFocusRequester)
                        .onFocusChanged { if (it.hasFocus) onHeroSlotFocused("reviews") }
                        .focusProperties {
                            up = moreLikeFocusRequester
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            down = if (loadError != null && onRetryLoad != null) FocusRequester.Default else FocusRequester.Cancel
                        }
                )

                if (loadError != null && onRetryLoad != null) {
                    DetailActionButton(
                        text = "Retry Loading Details",
                        icon = Icons.Default.Refresh,
                        buttonHeight = heroActionBtnHeight,
                        accentColor = ambientGlowColor,
                        onClick = onRetryLoad,
                        modifier = Modifier
                            .widthIn(max = heroActionWidth)
                            .graphicsLayer { alpha = 1f - 0.70f * cinematicFadeProvider() }
                            .focusProperties {
                                up = reviewsFocusRequester
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            }
                    )
                }
            }
            }

            Spacer(modifier = Modifier.weight(0.55f))
        }
    }
}
