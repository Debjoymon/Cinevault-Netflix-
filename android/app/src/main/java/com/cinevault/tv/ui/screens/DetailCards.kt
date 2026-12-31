@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineSuccess
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextBody
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal fun computeMoreLikeThisMatchPercent(voteAverage: Double?): Int? =
    voteAverage?.takeIf { it > 0.0 }?.let { (it * 10.0).toInt().coerceIn(50, 99) }

@Immutable
internal data class MoreLikeThisMetaLine(
    val matchText: String?,
    val yearText: String?,
    val ratingText: String?
)

internal fun buildMoreLikeThisMetaLine(item: MediaItem): MoreLikeThisMetaLine =
    MoreLikeThisMetaLine(
        matchText = computeMoreLikeThisMatchPercent(item.voteAverage)?.let { "$it% Match" },
        yearText = item.year.takeIf { it.isNotBlank() },
        ratingText = item.voteAverage?.takeIf { it > 0.0 }?.let { "★ ${item.formattedRating}" }
    )

@Composable
internal fun MoreLikeThisCardTV(
    item: MediaItem,
    cardKey: String,
    onClick: () -> Unit,
    staggerIndex: Int = 0,
    artFocusRequester: FocusRequester? = null,
    isFirstRow: Boolean = false,
    isLastRow: Boolean = false,
    isFirstCol: Boolean = false,
    isLastCol: Boolean = false,
    onFocused: (() -> Unit)? = null,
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
    var enrichment by remember(cardKey) {
        mutableStateOf(tmdb.cachedQuickCardEnrichment(item.id, item.resolvedMediaType))
    }
    var runtimeFallback by remember(cardKey) {
        mutableStateOf(tmdb.cachedRuntimeOrSeasons(item.id, item.resolvedMediaType))
    }

    LaunchedEffect(item.id, item.resolvedMediaType) {
        if (enrichment == null) {
            delay(180L + (staggerIndex.coerceIn(0, 8) * 90L))
            val fetched = runCatching { tmdb.fetchQuickCardEnrichment(item.id, item.resolvedMediaType) }.getOrNull()
            if (fetched != null) {
                enrichment = fetched
            } else if (runtimeFallback == null) {
                runtimeFallback = tmdb.fetchRuntimeOrSeasons(item.id, item.resolvedMediaType)
            }
        }
    }

    val cardShape = RoundedCornerShape(6.dp)
    val artUrl = item.cardBackdropURL ?: enrichment?.backdropUrl ?: item.cardPosterURL
    val imageRequest = remember(artUrl) {
        artUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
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
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(400, 140)
                .build()
        }
    }

    val accent = detailFocusAccent()
    val ribbonAccent = detailFocusAccent(CineAccentRed)
    val topRightText = enrichment?.runtimeOrSeasons ?: runtimeFallback
    val meta = remember(item.id, item.voteAverage, item.year) {
        buildMoreLikeThisMetaLine(item)
    }

    CineInteractiveSurface(
        onClick = onClick,
        onLongClick = { store.toggleWatchlist(item) },
        shape = cardShape,
        containerColor = CineSurfaceMuted,
        focusedContainerColor = accent.copy(alpha = 0.14f).compositeOver(CineSurfaceMuted),
        borderWidth = 1.dp,
        borderColor = Color.White.copy(alpha = 0.08f),
        focusedBorderWidth = 2.dp,
        focusedBorderColor = accent,
        glowColor = accent,
        focusedScale = 1.03f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 6.dp,
        pulseGlow = false,
        specularHighlight = true,
        onFocusStateChange = { focused ->
            isCardFocused = focused
            if (focused) onFocused?.invoke()
        },
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isCardFocused) 6f else 0f)
            .then(if (artFocusRequester != null) Modifier.focusRequester(artFocusRequester) else Modifier)
            .focusProperties {
                if (isFirstRow) up = FocusRequester.Cancel
                if (isLastRow) down = FocusRequester.Cancel
                if (isFirstCol) left = FocusRequester.Cancel
                if (isLastCol) right = FocusRequester.Cancel
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:9 Artwork with subtle brand ribbon, top-right duration/check mark, and title logo overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(CineCard)
            ) {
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

                // Top and bottom scrims so duration text, check mark & title logo stay legible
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

                // Minimal brand ribbon mark in top-left corner
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = 7.dp)
                        .width(3.5.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(ribbonAccent)
                )

                // Top-right runtime/seasons label + small My List check mark badge when added
                if (topRightText != null || inWatchlist) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        if (topRightText != null) {
                            Text(
                                text = topRightText,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        if (inWatchlist) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(1.dp, accent, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "In My List",
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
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
                                .heightIn(max = 38.dp)
                        )
                    } else {
                        Text(
                            text = item.displayTitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Compact single line under artwork: Match %, Year, Rating
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    text = meta.matchText ?: "Recommended",
                    color = CineSuccess,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (meta.yearText != null) {
                    Text(
                        text = "·",
                        color = Color.White.copy(alpha = 0.40f),
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                    Text(
                        text = meta.yearText,
                        color = CineTextBody,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                if (meta.ratingText != null) {
                    Text(
                        text = "·",
                        color = Color.White.copy(alpha = 0.40f),
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                    Text(
                        text = meta.ratingText,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
