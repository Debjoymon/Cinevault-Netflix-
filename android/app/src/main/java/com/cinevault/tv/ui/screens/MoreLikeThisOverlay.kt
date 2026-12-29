package com.cinevault.tv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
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
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.R
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.ProvideTVStableScroll
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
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

@OptIn(ExperimentalComposeUiApi::class)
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
    isRouteActive: Boolean = true,
    onOpenDetail: (MediaItem) -> Unit,
    canLoadMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tmdb = remember { CineVaultApplication.instance.tmdbService }
    val accent = detailFocusAccent(CineAccentRed)
    val listState = rememberLazyListState()
    val targetRecFocusRequester = remember { FocusRequester() }
    var lastFocusedRecKey by rememberSaveable(parentMediaId) { mutableStateOf<String?>(null) }
    val focusGuard = remember(parentMediaId) { PendingFocusRestoreGuard(lastFocusedRecKey) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    val columns = 3
    val recRows = remember(recs) { recs.chunked(columns) }
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)

    val targetRecIndex = remember(recs, lastFocusedRecKey) {
        if (recs.isEmpty()) 0
        else lastFocusedRecKey?.let { key ->
            recs.indexOfFirst { "ov_rec_${parentMediaId}_${it.resolvedMediaType.rawValue}_${it.id}" == key }
        }?.takeIf { it >= 0 } ?: 0
    }
    val targetStableKey = remember(recs, targetRecIndex) {
        recs.getOrNull(targetRecIndex)?.let { "ov_rec_${parentMediaId}_${it.resolvedMediaType.rawValue}_${it.id}" }
    }
    var focusedRowIndex by remember(parentMediaId) {
        mutableIntStateOf((targetRecIndex / columns).coerceAtLeast(0))
    }

    val focusedRec = remember(recs, lastFocusedRecKey, targetRecIndex) {
        val fromKey = lastFocusedRecKey?.let { key ->
            recs.firstOrNull { "ov_rec_${parentMediaId}_${it.resolvedMediaType.rawValue}_${it.id}" == key }
        }
        fromKey ?: recs.getOrNull(targetRecIndex)
    }
    var fetchedFocusedOverview by remember(focusedRec?.id, focusedRec?.resolvedMediaType) {
        mutableStateOf(
            focusedRec?.let { tmdb.cachedQuickCardEnrichment(it.id, it.resolvedMediaType)?.overview }
        )
    }
    LaunchedEffect(focusedRec?.id, focusedRec?.resolvedMediaType) {
        val target = focusedRec ?: return@LaunchedEffect
        if (target.overview.isNullOrBlank() && fetchedFocusedOverview.isNullOrBlank()) {
            fetchedFocusedOverview = runCatching {
                tmdb.fetchQuickCardEnrichment(target.id, target.resolvedMediaType)?.overview
            }.getOrNull()
        }
    }
    val focusedSynopsis = focusedRec?.overview?.takeIf { it.isNotBlank() }
        ?: fetchedFocusedOverview?.takeIf { it.isNotBlank() }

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

    // Ensure the focused row is always completely visible (never cut off at the top or bottom)
    LaunchedEffect(focusedRowIndex, recRows.size) {
        if (recRows.isEmpty()) return@LaunchedEffect
        val safeRow = focusedRowIndex.coerceIn(0, recRows.lastIndex)
        withFrameNanos { }
        if (safeRow == 0) {
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0, 0)
            }
            return@LaunchedEffect
        }
        val info = listState.layoutInfo
        val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == safeRow }
        if (itemInfo == null || itemInfo.offset < 0) {
            listState.animateScrollToItem(safeRow, 0)
        } else {
            val bottomLimit = info.viewportEndOffset - info.afterContentPadding
            if (itemInfo.offset + itemInfo.size > bottomLimit) {
                listState.animateScrollBy((itemInfo.offset + itemInfo.size - bottomLimit).toFloat())
            }
        }
    }

    LaunchedEffect(isRouteActive, isRecsLoaded, recs.size) {
        if (!isRouteActive) {
            hasRequestedInitialFocus = false
            return@LaunchedEffect
        }
        if (hasRequestedInitialFocus || recs.isEmpty()) return@LaunchedEffect
        val targetRow = (targetRecIndex / columns).coerceIn(0, recRows.lastIndex.coerceAtLeast(0))
        focusedRowIndex = targetRow
        focusGuard.arm(targetStableKey)
        if (targetRow == 0) {
            listState.scrollToItem(0, 0)
        } else {
            val info = listState.layoutInfo
            val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == targetRow }
            if (itemInfo == null || itemInfo.offset < 0) {
                listState.scrollToItem(targetRow, 0)
            }
        }
        withFrameNanos { }
        val ok = requestFocusWithRetry(
            focusRequester = targetRecFocusRequester,
            isStillValid = { isRouteActive }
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
        val paneGap = (maxWidth * 0.042f).coerceIn(24.dp, 48.dp)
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
                            fontFamily = DisplayFontFamily,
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
                        .padding(top = 24.dp)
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

                // Focused title + synopsis (max 4 lines)
                if (focusedRec != null) {
                    Text(
                        text = focusedRec.displayTitle,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 14.dp, start = 2.dp)
                    )
                    if (!focusedSynopsis.isNullOrBlank()) {
                        Text(
                            text = focusedSynopsis,
                            color = Color.White.copy(alpha = 0.76f),
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Hold OK to add to My List",
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 2.dp)
                )
                Text(
                    text = "Press Back to return",
                    color = Color.White.copy(alpha = 0.44f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )
            }

            // Right Pane: 3-column grid of compact 16:9 similar titles
            if (!isRecsLoaded && recs.isEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(top = vPad + 12.dp)
                ) {
                    repeat(3) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            repeat(columns) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CineSurface)
                                        .padding(bottom = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .background(CineCard)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .fillMaxWidth(0.68f)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.White.copy(alpha = 0.12f))
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (recRows.isNotEmpty()) {
                ProvideTVStableScroll(edgePadding = 24.dp) {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(top = vPad + 12.dp, bottom = vPad + 28.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .focusRestorer()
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
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    row.forEachIndexed { colIndex, rec ->
                                        val stableKey = "ov_rec_${parentMediaId}_${rec.resolvedMediaType.rawValue}_${rec.id}"
                                        val recCardKey = "detail_$stableKey"
                                        val isTargetCard = stableKey == targetStableKey
                                        val isFirstRow = rowIndex == 0
                                        val isLastRow = rowIndex == recRows.lastIndex && !canLoadMore && !isLoadingMore
                                        val isFirstCol = colIndex == 0
                                        val isLastCol = colIndex == row.lastIndex

                                        key(stableKey) {
                                            MoreLikeThisCardTV(
                                                item = rec,
                                                cardKey = recCardKey,
                                                staggerIndex = rowIndex * columns + colIndex,
                                                artFocusRequester = if (isTargetCard) targetRecFocusRequester else null,
                                                isFirstRow = isFirstRow,
                                                isLastRow = isLastRow,
                                                isFirstCol = isFirstCol,
                                                isLastCol = isLastCol,
                                                onClick = {
                                                    lastFocusedRecKey = stableKey
                                                    onOpenDetail(rec)
                                                },
                                                onFocused = {
                                                    focusedRowIndex = rowIndex
                                                    if (focusGuard.shouldRecordFocus(stableKey)) {
                                                        lastFocusedRecKey = stableKey
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .onFocusChanged {
                                                        if (it.hasFocus) {
                                                            focusedRowIndex = rowIndex
                                                            if (focusGuard.shouldRecordFocus(stableKey)) {
                                                                lastFocusedRecKey = stableKey
                                                            }
                                                        }
                                                    }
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
                                        color = accent,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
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
