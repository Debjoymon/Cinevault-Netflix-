package com.cinevault.tv.ui.screens

import android.content.Context
import android.graphics.Rect
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.cinevault.tv.R
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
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
    READY,
    NONE
}

@Composable
internal fun DetailHeroSection(
    heroHeight: Dp,
    heroActionWidth: Dp,
    hPad: Dp,
    vPad: Dp,
    topSafePad: Dp = vPad,
    sharedPosterModifier: Modifier,
    previewBackdropRequest: ImageRequest? = null,
    backdropRequest: ImageRequest?,
    logoRequest: ImageRequest?,
    stillZoomProvider: () -> Float,
    shouldAttachVideo: Boolean,
    trailerSource: TrailerSource?,
    playerHolder: TrailerPreviewPlayerHolder,
    videoAlphaProvider: () -> Float,
    isTV: Boolean,
    resolvedTitle: String,
    resolvedYear: String,
    primaryGenre: String?,
    resolvedRuntime: String,
    qualityBadge: String,
    resolvedRating: Double?,
    resolvedCert: String?,
    contentWarnings: List<String>,
    resolvedOverview: String?,
    isDetailLoaded: Boolean,
    loadError: String?,
    cast: List<CastMember>,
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
    addFocusRequester: FocusRequester,
    likeFocusRequester: FocusRequester,
    watchedFocusRequester: FocusRequester,
    muteFocusRequester: FocusRequester,
    playFocusRequester: FocusRequester,
    episodesMoreFocusRequester: FocusRequester,
    moreLikeFocusRequester: FocusRequester,
    firstBelowHero: FocusRequester,
    onHeroFocusChanged: (Boolean) -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatched: () -> Unit,
    onToggleMute: () -> Unit,
    onPlayClick: () -> Unit,
    onEpisodesOrTrailersClick: () -> Unit,
    onMoreLikeThisClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
    ) {
        // Backdrop with instant RAM-cached preview layer underneath the high-res 1280x720 hero
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(sharedPosterModifier)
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
                        modifier = Modifier
                            .matchParentSize()
                            .focusProperties { canFocus = false }
                            .graphicsLayer { alpha = videoAlphaProvider() }
                    )
                }
            }
        }

        // Rich left-to-right scrim for crisp logo, synopsis, and vertical action menu readability
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(DetailHeroHorizontalScrim)
        )

        // Smooth bottom dark gradient blending directly into CineObsidian
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(DetailHeroVerticalScrim)
        )

        val isUltraCompactHero = heroHeight <= 500.dp
        val isShortHero = heroHeight <= 580.dp
        val heroActionBtnHeight = when {
            isUltraCompactHero -> 34.dp
            isShortHero -> 37.dp
            else -> 44.dp
        }
        val heroCircleBtnSize = if (isShortHero) 34.dp else 38.dp
        val heroBottomPad = if (isUltraCompactHero) 18.dp else vPad
        val sectionGap = when {
            isUltraCompactHero -> 4.dp
            isShortHero -> 6.dp
            else -> 10.dp
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxHeight()
                .fillMaxWidth(0.52f)
                .widthIn(max = 500.dp)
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

            Column(
                verticalArrangement = Arrangement.spacedBy(sectionGap),
                modifier = Modifier.fillMaxWidth()
            ) {
            // Branded SERIES / FILM eyebrow above title logo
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
                    text = if (isTV) "SERIES" else "FILM",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp,
                    maxLines = 1
                )
            }

            // Title logo with crisp fallback
            val logoMaxH = when {
                isUltraCompactHero -> 48.dp
                isShortHero -> 62.dp
                else -> 92.dp
            }
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = logoMaxH)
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

            // Metadata Block (Line 1: Year • Genre • Runtime/Episodes • [HD] • ★; Line 2: [16+] Advisories)
            Column(verticalArrangement = Arrangement.spacedBy(if (isShortHero) 3.dp else 5.dp)) {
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
                    DetailSpecBadge(text = qualityBadge)
                    if (resolvedRating != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFF5C518),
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

                if (resolvedCert != null || contentWarnings.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (resolvedCert != null) {
                            DetailSpecBadge(
                                text = resolvedCert.uppercase(Locale.US),
                                filled = true
                            )
                        }
                        if (contentWarnings.isNotEmpty()) {
                            Text(
                                text = contentWarnings.joinToString(", "),
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }

                if (sourcePreviewState != SourcePreviewState.HIDDEN && !sourcePreviewText.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (sourcePreviewState) {
                            SourcePreviewState.READY -> Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF46D369))
                            )
                            SourcePreviewState.NONE -> Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF5C518))
                            )
                            SourcePreviewState.LOADING, SourcePreviewState.HIDDEN -> Unit
                        }
                        Text(
                            text = sourcePreviewText,
                            color = when (sourcePreviewState) {
                                SourcePreviewState.READY -> Color.White.copy(alpha = 0.80f)
                                SourcePreviewState.NONE -> Color.White.copy(alpha = 0.64f)
                                else -> Color.White.copy(alpha = 0.56f)
                            },
                            fontSize = 12.sp,
                            fontWeight = if (sourcePreviewState == SourcePreviewState.READY) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Synopsis preview (2 lines on compact 1080p TV height so entire hero fits without scrolling)
            if (resolvedOverview != null) {
                Text(
                    text = resolvedOverview,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = if (isShortHero) 13.5.sp else 14.5.sp,
                    lineHeight = if (isShortHero) 18.sp else 20.5.sp,
                    maxLines = if (isShortHero) 2 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (!isDetailLoaded && loadError == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            }

            // One-line cast preview
            if (cast.isNotEmpty()) {
                val topCastText = remember(cast) { cast.take(3).joinToString(", ") { it.name } }
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.56f), fontWeight = FontWeight.Medium)) {
                            append("Cast: ")
                        }
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.84f))) {
                            append(topCastText)
                        }
                    },
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Clean borderless icon action row directly above vertical menu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = if (isShortHero) 2.dp else 4.dp)
            ) {
                DetailHeroCircleButton(
                    icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = if (inWatchlist) "Remove from list" else "Add to list",
                    isActive = inWatchlist,
                    ghostResting = true,
                    size = heroCircleBtnSize,
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .focusRequester(addFocusRequester)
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
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .focusRequester(likeFocusRequester)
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
                    onClick = onToggleWatched,
                    modifier = Modifier
                        .focusRequester(watchedFocusRequester)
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
                        onClick = onToggleMute,
                        modifier = Modifier
                            .focusRequester(muteFocusRequester)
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
                                .background(CineAccentRed)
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

            // Vertical ghost action menu (only the focused item shows the solid white pill bar)
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isShortHero) 3.dp else 4.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                DetailActionButton(
                    text = ctaText,
                    icon = Icons.Default.PlayArrow,
                    buttonHeight = heroActionBtnHeight,
                    onClick = onPlayClick,
                    modifier = Modifier
                        .width(heroActionWidth)
                        .focusRequester(playFocusRequester)
                        .focusProperties {
                            up = addFocusRequester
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
                        onClick = onEpisodesOrTrailersClick,
                        modifier = Modifier
                            .width(heroActionWidth)
                            .focusRequester(episodesMoreFocusRequester)
                            .focusProperties {
                                up = playFocusRequester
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
                    onClick = onMoreLikeThisClick,
                    modifier = Modifier
                        .width(heroActionWidth)
                        .focusRequester(moreLikeFocusRequester)
                        .focusProperties {
                            up = if (showEpisodesOrTrailersButton) episodesMoreFocusRequester else playFocusRequester
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            down = firstBelowHero
                        }
                )
            }
            }

            Spacer(modifier = Modifier.weight(0.55f))
        }
    }
}
