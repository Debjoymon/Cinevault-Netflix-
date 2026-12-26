package com.cinevault.tv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.LocalActiveSharedCardKey
import com.cinevault.tv.R
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.ui.components.rememberItemFocusRequesters
import com.cinevault.tv.ui.components.rememberPosterFocusMemory
import com.cinevault.tv.ui.components.requesterFor
import com.cinevault.tv.ui.components.stableMediaKey
import com.cinevault.tv.ui.theme.cineAccent
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

private val MoreLikeLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black,
        0.34f to Color.Black,
        0.54f to Color.Black.copy(alpha = 0.80f),
        1.0f to Color.Black.copy(alpha = 0.72f)
    )
)

private val MoreLikeTopBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.55f),
        0.16f to Color.Transparent,
        0.84f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.85f)
    )
)

@Composable
internal fun MoreLikeThisOverlay(
    parentMediaId: Int,
    title: String,
    isTV: Boolean,
    year: String,
    runtimeOrSeasons: String,
    certification: String?,
    backdropUrl: String?,
    logoUrl: String?,
    recs: List<MediaItem>,
    isRecsLoaded: Boolean,
    onOpenDetail: (MediaItem) -> Unit,
    canLoadMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    isRouteActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeSharedCardKey = LocalActiveSharedCardKey.current
    val listState = rememberLazyListState()
    val firstRecFocusRequester = remember { FocusRequester() }
    val recFocusMemory = rememberPosterFocusMemory("ov_morelike_$parentMediaId")
    val recRequesters = rememberItemFocusRequesters(parentMediaId)
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    val columns = 2
    val recRows = remember(recs) { recs.chunked(columns) }
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)

    LaunchedEffect(listState, recRows.size, canLoadMore, isLoadingMore) {
        if (!canLoadMore || isLoadingMore || recRows.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (lastVisible >= (recRows.lastIndex - 2).coerceAtLeast(0)) {
                    latestOnLoadMore()
                }
            }
    }

    LaunchedEffect(isRecsLoaded, recs.isNotEmpty(), recFocusMemory.hasPendingRestore) {
        if (hasRequestedInitialFocus || recFocusMemory.hasPendingRestore || recs.isEmpty()) return@LaunchedEffect
        for (attempt in 0 until 8) {
            withFrameNanos { }
            val ok = runCatching {
                firstRecFocusRequester.requestFocus()
                true
            }.getOrDefault(false)
            if (ok) {
                hasRequestedInitialFocus = true
                break
            }
            delay(35L)
        }
    }

    LaunchedEffect(isRouteActive, recFocusMemory.hasPendingRestore, recs.size) {
        if (!isRouteActive || !recFocusMemory.hasPendingRestore || recs.isEmpty()) return@LaunchedEffect
        val targetIdx = recFocusMemory.resolveTargetIndex(recs) ?: run {
            recFocusMemory.clearPending()
            return@LaunchedEffect
        }
        val targetRowIdx = targetIdx / columns
        val targetKey = stableMediaKey(recs[targetIdx])
        val isRowVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetRowIdx }
        if (!isRowVisible) {
            runCatching { listState.scrollToItem(targetRowIdx) }
        }
        for (attempt in 0 until 12) {
            withFrameNanos { }
            val req = recRequesters[targetKey]
            val ok = if (req != null) {
                runCatching { req.requestFocus(); true }.getOrDefault(false)
            } else {
                false
            }
            if (ok) {
                recFocusMemory.clearPending()
                return@LaunchedEffect
            }
            delay(25L)
        }
        recFocusMemory.clearPending()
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
        val logoMaxH = (maxHeight * 0.145f).coerceIn(64.dp, 108.dp)

        // Subtle darkened backdrop bleeding behind the right similar-titles grid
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
                .background(MoreLikeLeftScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MoreLikeTopBottomScrim)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad)
        ) {
            // Left Rail: matches EpisodesMoreOverlay anatomy 1:1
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
                            fontSize = 30.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Compact metadata row: e.g. 2025 • 2 Seasons [TV-MA]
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

                // Active section pill (non-focusable so D-pad stays smoothly inside the similar grid)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .padding(top = 34.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF3E3E3E).copy(alpha = 0.85f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "More Like This",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    )
                    if (recs.isNotEmpty()) {
                        Text(
                            text = "${recs.size} title${if (recs.size == 1) "" else "s"}",
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = "Press Back to return",
                    color = Color.White.copy(alpha = 0.44f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                )
            }

            // Right Pane: 2-column grid of similar titles matching EpisodesMoreOverlay framing
            if (!isRecsLoaded && recs.isEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(top = vPad + 12.dp)
                ) {
                    repeat(2) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            repeat(columns) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF202020))
                                        .padding(bottom = 14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .background(CineCard)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp)
                                            .fillMaxWidth(0.48f)
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.White.copy(alpha = 0.14f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp)
                                            .fillMaxWidth(0.86f)
                                            .height(11.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (recRows.isNotEmpty()) {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = vPad + 12.dp, bottom = vPad + 28.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    itemsIndexed(
                        items = recRows,
                        key = { _, row ->
                            "ov_rec_row_${parentMediaId}_${row.joinToString("_") { "${it.resolvedMediaType.rawValue}_${it.id}" }}"
                        },
                        contentType = { _, _ -> "overlay_rec_row" }
                    ) { rowIndex, row ->
                        val rowVisibleState = remember(parentMediaId, rowIndex) {
                            MutableTransitionState(false).apply { targetState = true }
                        }
                        AnimatedVisibility(
                            visibleState = rowVisibleState,
                            enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                            exit = fadeOut(tween(150))
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                row.forEachIndexed { colIndex, rec ->
                                    val stableKey = "ov_rec_${parentMediaId}_${rec.resolvedMediaType.rawValue}_${rec.id}"
                                    val recCardKey = "detail_$stableKey"
                                    val isFirstCard = rowIndex == 0 && colIndex == 0
                                    val isFirstRow = rowIndex == 0
                                    val isLastRow = rowIndex == recRows.lastIndex && !canLoadMore && !isLoadingMore
                                    val isFirstCol = colIndex == 0
                                    val isLastCol = colIndex == row.lastIndex

                                    val stableRecKey = stableMediaKey(rec)
                                    val recIndex = rowIndex * columns + colIndex
                                    val cardReq = if (isFirstCard) {
                                        recRequesters[stableRecKey] = firstRecFocusRequester
                                        firstRecFocusRequester
                                    } else {
                                        recRequesters.requesterFor(stableRecKey)
                                    }

                                    key(stableKey) {
                                        MoreLikeThisCardTV(
                                            item = rec,
                                            cardKey = recCardKey,
                                            staggerIndex = recIndex,
                                            artFocusRequester = cardReq,
                                            isFirstRow = isFirstRow,
                                            isLastRow = isLastRow,
                                            isFirstCol = isFirstCol,
                                            isLastCol = isLastCol,
                                            onClick = {
                                                recFocusMemory.recordSelection(rec, recIndex)
                                                activeSharedCardKey?.value = recCardKey
                                                onOpenDetail(rec)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                repeat(columns - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    if (isLoadingMore) {
                        item(key = "more_like_loading_more", contentType = "loading_footer") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = cineAccent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "No similar titles found.",
                        color = CineTextSecondary,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}
