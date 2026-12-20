@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.LocalActiveSharedCardKey
import com.cinevault.tv.LocalAnimatedVisibilityScope
import com.cinevault.tv.LocalSharedTransitionScope
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.TrailerSource
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.MovieDetail
import com.cinevault.tv.model.ShowDetail
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.model.WatchTarget
import com.cinevault.tv.player.TrailerPreviewPlayerHolder
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.util.PerfLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MoreLikeThisCardTV(
    item: MediaItem,
    cardKey: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val entryKey = remember(item.id, item.resolvedMediaType) {
        "${item.resolvedMediaType.rawValue}:${item.id}"
    }
    val inWatchlist by remember(store, entryKey) {
        store.entries.map { it[entryKey]?.isWatchlist == true }.distinctUntilChanged()
    }.collectAsState(initial = store.entries.value[entryKey]?.isWatchlist == true)

    var isCardFocused by remember { mutableStateOf(false) }
    var isAddFocused by remember { mutableStateOf(false) }
    var enrichment by remember(cardKey) {
        mutableStateOf(tmdb.cachedQuickCardEnrichment(item.id, item.resolvedMediaType))
    }
    var runtimeFallback by remember(cardKey) {
        mutableStateOf(tmdb.cachedRuntimeOrSeasons(item.id, item.resolvedMediaType))
    }

    LaunchedEffect(item.id, item.resolvedMediaType) {
        if (enrichment == null) {
            delay(180L)
            val fetched = runCatching { tmdb.fetchQuickCardEnrichment(item.id, item.resolvedMediaType) }.getOrNull()
            if (fetched != null) {
                enrichment = fetched
            } else if (runtimeFallback == null) {
                runtimeFallback = tmdb.fetchRuntimeOrSeasons(item.id, item.resolvedMediaType)
            }
        }
    }

    val cardShape = RoundedCornerShape(4.dp)
    val artUrl = item.cardBackdropURL ?: enrichment?.backdropUrl ?: item.cardPosterURL
    val imageRequest = remember(artUrl) {
        artUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(520, 292)
                .scale(Scale.FILL)
                .build()
        }
    }
    val logoUrl = enrichment?.logoUrl
    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(400, 140)
                .build()
        }
    }

    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val activeSharedCardKey = LocalActiveSharedCardKey.current
    val isSharedActive = activeSharedCardKey?.value == cardKey

    val sharedArtModifier = if (isSharedActive && sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                rememberSharedContentState(key = "poster-${item.id}"),
                animatedVisibilityScope = animatedVisibilityScope,
                boundsTransform = { _, _ -> tween(durationMillis = 300, easing = FastOutSlowInEasing) }
            )
        }
    } else {
        Modifier
    }

    val cardSurfaceColor = Color(0xFF2F2F2F)
    val matchGreen = Color(0xFF46D369)
    val synopsisText = item.overview?.takeIf { it.isNotBlank() } ?: enrichment?.overview.orEmpty()
    val topRightText = enrichment?.runtimeOrSeasons ?: runtimeFallback ?: item.year.takeIf { it.isNotEmpty() }
    val matchPercent = item.voteAverage?.takeIf { it > 0.0 }?.let { (it * 10.0).toInt().coerceIn(50, 99) }
    val certBadge = enrichment?.certification?.takeIf { it.isNotBlank() } ?: "HD"

    val borderColor: Color by animateColorAsState(
        targetValue = if (isCardFocused || isAddFocused) Color.White else Color.Transparent,
        animationSpec = tween<Color>(durationMillis = 140),
        label = "mltBorderColor"
    )
    val borderWidth: Dp by animateDpAsState(
        targetValue = if (isCardFocused || isAddFocused) 2.dp else 0.dp,
        animationSpec = tween<Dp>(durationMillis = 140),
        label = "mltBorderWidth"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isCardFocused || isAddFocused) 6f else 0f)
            .clip(cardShape)
            .background(cardSurfaceColor)
            .let { if (borderWidth > 0.dp) it.border(borderWidth, borderColor, cardShape) else it }
    ) {
        // 16:9 Artwork with subtle red ribbon, top-right season/runtime, and title logo overlay
        CineInteractiveSurface(
            onClick = onClick,
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
            containerColor = CineCard,
            focusedContainerColor = CineCard,
            borderWidth = 0.dp,
            borderColor = Color.Transparent,
            glowColor = Color.White,
            focusedScale = 1.0f,
            focusedElevation = 0.dp,
            restingElevation = 0.dp,
            cornerRadius = 0.dp,
            pulseGlow = false,
            onFocusStateChange = { isCardFocused = it },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(sharedArtModifier)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (imageRequest != null) {
                    val painter = rememberAsyncImagePainter(model = imageRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        PosterFallbackBox(title = item.displayTitle)
                    } else {
                        Image(
                            painter = painter,
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    PosterFallbackBox(title = item.displayTitle)
                }

                // Top and bottom scrims so duration text & title logo stay legible
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.56f),
                                    0.32f to Color.Transparent,
                                    0.58f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.80f)
                                )
                            )
                        )
                )

                // Minimal red brand ribbon mark in top-left corner
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 7.dp)
                        .width(3.5.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(CineAccentRed)
                )

                if (topRightText != null) {
                    Text(
                        text = topRightText,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }

                // Title logo overlay (or clean bold fallback title)
                Box(
                    contentAlignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                    if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
                        Image(
                            painter = logoPainter,
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.BottomCenter,
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .heightIn(max = 44.dp)
                        )
                    } else {
                        Text(
                            text = item.displayTitle,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 15.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Metadata + Add-to-List (+) + 3-4 line Synopsis (borderless, crisp Netflix spacing)
        Column(
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                ) {
                    Text(
                        text = if (matchPercent != null) "$matchPercent% Match" else "Recommended",
                        color = matchGreen,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = certBadge,
                            color = Color(0xFFE5E5E5),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(2.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                        if (item.year.isNotEmpty()) {
                            Text(
                                text = item.year,
                                color = Color(0xFFE5E5E5),
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                CineInteractiveSurface(
                    onClick = { store.toggleWatchlist(item) },
                    shape = CircleShape,
                    containerColor = if (inWatchlist) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                    focusedContainerColor = Color.White.copy(alpha = 0.24f),
                    borderWidth = if (isAddFocused) 2.dp else 1.25.dp,
                    borderColor = if (isAddFocused || inWatchlist) Color.White else Color.White.copy(alpha = 0.65f),
                    glowColor = Color.White,
                    focusedScale = 1.08f,
                    focusedElevation = 0.dp,
                    restingElevation = 0.dp,
                    isCircle = true,
                    pulseGlow = false,
                    onFocusStateChange = { isAddFocused = it },
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                            contentDescription = if (inWatchlist) "Remove from My List" else "Add to My List",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Text(
                text = synopsisText,
                color = Color(0xFFD2D2D2),
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                minLines = 3,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
