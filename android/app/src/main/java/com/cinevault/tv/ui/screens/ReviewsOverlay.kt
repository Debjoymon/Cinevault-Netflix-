package com.cinevault.tv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.R
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineSurfaceControl
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineSurfaceSubtle
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale

private val ReviewsLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black,
        0.34f to Color.Black,
        0.54f to Color.Black.copy(alpha = 0.80f),
        1.0f to Color.Black.copy(alpha = 0.72f)
    )
)

private val ReviewsTopBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.55f),
        0.16f to Color.Transparent,
        0.84f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.85f)
    )
)

private val REVIEWS_CARD_SHAPE = RoundedCornerShape(8.dp)
private val REVIEWS_GOLD = CineGold

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ReviewsOverlay(
    title: String,
    isTV: Boolean,
    year: String,
    runtimeOrSeasons: String,
    certification: String?,
    rating: Double?,
    backdropUrl: String?,
    logoUrl: String?,
    reviews: List<TitleReview>,
    onSelectReview: (TitleReview) -> Unit,
    isRouteActive: Boolean = true,
    isReaderOpen: Boolean = false,
    canLoadMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = detailFocusAccent(CineAccentRed)
    val listState = rememberLazyListState()
    val targetReviewFocusRequester = remember { FocusRequester() }
    var lastFocusedReviewId by rememberSaveable(title) { mutableStateOf<String?>(null) }
    val focusGuard = remember(title) { PendingFocusRestoreGuard(lastFocusedReviewId) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }
    var wasReaderOpen by remember { mutableStateOf(isReaderOpen) }
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)

    val targetReviewIndex = remember(reviews, lastFocusedReviewId) {
        if (reviews.isEmpty()) 0
        else lastFocusedReviewId?.let { id -> reviews.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(listState, reviews.size, canLoadMore, isLoadingMore) {
        if (!canLoadMore || isLoadingMore || reviews.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (lastVisible >= (reviews.lastIndex - 2).coerceAtLeast(0)) {
                    latestOnLoadMore()
                }
            }
    }

    LaunchedEffect(isRouteActive, reviews.size, isReaderOpen) {
        val returningFromReader = wasReaderOpen && !isReaderOpen
        wasReaderOpen = isReaderOpen
        if (!isRouteActive) {
            hasRequestedInitialFocus = false
            return@LaunchedEffect
        }
        if (isReaderOpen || reviews.isEmpty()) return@LaunchedEffect
        if (hasRequestedInitialFocus && !returningFromReader) return@LaunchedEffect
        val safeIdx = targetReviewIndex.coerceIn(0, reviews.lastIndex)
        focusGuard.arm(reviews[safeIdx].id)
        listState.scrollIfNeededForFocus(safeIdx)
        val ok = requestFocusWithRetry(
            focusRequester = targetReviewFocusRequester,
            isStillValid = { isRouteActive && !isReaderOpen }
        )
        if (ok) {
            hasRequestedInitialFocus = true
        }
        focusGuard.markRestored()
    }

    val backdropRequest = remember(backdropUrl) {
        backdropUrl?.replace("/t/p/w780/", "/t/p/w1280/")?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(1280, 720)
                .scale(Scale.FILL)
                .build()
        }
    }
    val logoRequest = remember(logoUrl) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(640, 200)
                .build()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val hPad = (maxWidth * 0.042f).coerceIn(32.dp, 56.dp)
        val vPad = (maxHeight * 0.068f).coerceIn(28.dp, 56.dp)
        val leftRailWidth = (maxWidth * 0.27f).coerceIn(220.dp, 336.dp)
        val paneGap = (maxWidth * 0.048f).coerceIn(28.dp, 56.dp)
        val logoMaxH = (maxHeight * 0.145f).coerceIn(60.dp, 104.dp)

        if (backdropRequest != null) {
            val painter = rememberAsyncImagePainter(model = backdropRequest)
            if (painter.state !is AsyncImagePainter.State.Error) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    alpha = 0.36f,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.72f)
                        .fillMaxHeight()
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ReviewsLeftScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ReviewsTopBottomScrim)
        )
        DetailOverlayAmbientGlow(
            accent = accent,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad)
        ) {
            // Left Rail: matches MoreLikeThisOverlay anatomy 1:1
            Column(
                modifier = Modifier
                    .width(leftRailWidth)
                    .fillMaxHeight()
                    .padding(top = vPad, bottom = vPad)
            ) {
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

                Box(
                    contentAlignment = Alignment.BottomStart,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth(0.92f)
                        .heightIn(max = logoMaxH)
                ) {
                    val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                    if (logoPainter != null && logoPainter.state is AsyncImagePainter.State.Success) {
                        Image(
                            painter = logoPainter,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.BottomStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = logoMaxH)
                        )
                    } else {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 28.sp,
                            lineHeight = 32.sp,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    var hasPrev = false
                    if (year.isNotBlank()) {
                        Text(
                            text = year,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        hasPrev = true
                    }
                    if (runtimeOrSeasons.isNotBlank()) {
                        if (hasPrev) {
                            Text(
                                text = "•",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = runtimeOrSeasons,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    if (!certification.isNullOrBlank()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = certification,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (rating != null && rating > 0.0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = REVIEWS_GOLD,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", rating)} / 10",
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .padding(top = 28.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(detailSelectedGlass(accent))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .drawBehind {
                            drawRect(
                                color = accent,
                                size = Size(3.dp.toPx(), size.height)
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Reviews",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    )
                    Text(
                        text = "${reviews.size} review${if (reviews.size == 1) "" else "s"}",
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                Text(
                    text = if (reviews.isNotEmpty()) {
                        "Select a review to read in full · Press Back to return"
                    } else {
                        "Press Back to return"
                    },
                    color = Color.White.copy(alpha = 0.44f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                )
            }

            // Right Pane: Scrollable reviews list
            if (reviews.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "No written reviews available yet.",
                        color = CineTextSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = vPad + 8.dp, bottom = vPad + 28.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRestorer()
                ) {
                    itemsIndexed(
                        items = reviews,
                        key = { _, review -> "overlay_review_${review.id}" },
                        contentType = { _, _ -> "overlay_review_card" }
                    ) { index, review ->
                        OverlayReviewCard(
                            review = review,
                            onClick = {
                                lastFocusedReviewId = review.id
                                onSelectReview(review)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (index == targetReviewIndex) Modifier.focusRequester(targetReviewFocusRequester) else Modifier)
                                .onFocusChanged {
                                    if (it.hasFocus && focusGuard.shouldRecordFocus(review.id)) {
                                        lastFocusedReviewId = review.id
                                    }
                                }
                                .focusProperties {
                                    if (index == 0) up = FocusRequester.Cancel
                                    if (index == reviews.lastIndex && !canLoadMore && !isLoadingMore) down = FocusRequester.Cancel
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                }
                        )
                    }
                    if (isLoadingMore) {
                        item(key = "reviews_loading_more", contentType = "loading_footer") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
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
private fun OverlayReviewCard(
    review: TitleReview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val formattedDate = remember(review.createdAt) { formatReviewDate(review.createdAt) }
    val accent = detailFocusAccent()

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(REVIEWS_CARD_SHAPE)
            .background(if (isFocused) accent.copy(alpha = 0.16f).compositeOver(CineSurfaceHover) else CineSurfaceSubtle)
            .drawBehind {
                if (isFocused) {
                    drawRect(color = accent, size = Size(3.dp.toPx(), size.height))
                }
            }
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) accent else Color.White.copy(alpha = 0.10f),
                shape = REVIEWS_CARD_SHAPE
            )
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = review.author,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (formattedDate != null) {
                    Text(
                        text = "· $formattedDate",
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 12.5.sp,
                        maxLines = 1
                    )
                }
            }

            review.rating?.let { score ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = REVIEWS_GOLD,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = formatRatingScore(score),
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Text(
            text = review.content,
            color = Color.White.copy(alpha = if (isFocused) 0.94f else 0.82f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.size(0.dp))
    }
}
