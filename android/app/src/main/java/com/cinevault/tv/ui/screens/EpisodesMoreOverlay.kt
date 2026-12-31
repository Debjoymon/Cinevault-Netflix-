package com.cinevault.tv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.R
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.SeasonInfo
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineSuccess
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily

private val OverlayLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black,
        0.34f to Color.Black,
        0.54f to Color.Black.copy(alpha = 0.80f),
        1.0f to Color.Black.copy(alpha = 0.72f)
    )
)

private val OverlayTopBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.55f),
        0.16f to Color.Transparent,
        0.84f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.85f)
    )
)

private val ThumbBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.52f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.82f)
    )
)

internal enum class EpisodesMorePane {
    EPISODES,
    TRAILERS
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun EpisodesMoreOverlay(
    title: String,
    isTV: Boolean,
    year: String,
    certification: String?,
    backdropUrl: String?,
    logoUrl: String?,
    seasonNumbers: List<Int>,
    seasonsInfo: List<SeasonInfo>,
    selectedSeason: Int,
    episodes: List<EpisodeItem>,
    loadingEpisodes: Boolean,
    activeProgress: PlaybackProgressItem?,
    videos: List<VideoItem>,
    initialPane: EpisodesMorePane,
    watchedEpisodeKeys: Set<String> = emptySet(),
    isShowWatched: Boolean = false,
    tmdbId: Int = 0,
    isRouteActive: Boolean = true,
    onMarkSeasonWatched: (Int, Boolean) -> Unit = { _, _ -> },
    onOpenRatingsMap: (() -> Unit)? = null,
    onSelectSeason: (Int) -> Unit,
    onPlayEpisode: (EpisodeItem, Double) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activePaneName by rememberSaveable(tmdbId, initialPane.name) { mutableStateOf(initialPane.name) }
    val activePane = remember(activePaneName, initialPane) {
        EpisodesMorePane.entries.firstOrNull { it.name == activePaneName } ?: initialPane
    }
    var lastFocusedEpisodeKey by rememberSaveable(tmdbId) { mutableStateOf<String?>(null) }
    var lastFocusedTrailerId by rememberSaveable(tmdbId) { mutableStateOf<String?>(null) }
    val focusGuard = remember(tmdbId) { PendingFocusRestoreGuard() }
    val episodeListState = rememberLazyListState()
    val trailerListState = rememberLazyListState()

    val targetEpisodeFocusRequester = remember { FocusRequester() }
    val targetTrailerFocusRequester = remember { FocusRequester() }
    val ratingsMapRailFocusRequester = remember { FocusRequester() }
    val trailersRailFocusRequester = remember { FocusRequester() }
    val seasonRailFocusRequesters = remember(seasonNumbers) {
        seasonNumbers.associateWith { FocusRequester() }
    }
    val showRatingsMapRailItem = isTV && seasonNumbers.isNotEmpty() && onOpenRatingsMap != null
    var restoreFocusToRatingsMap by rememberSaveable(tmdbId) { mutableStateOf(false) }

    val targetEpisodeIndex = remember(episodes, lastFocusedEpisodeKey, activeProgress) {
        if (episodes.isEmpty()) 0
        else {
            val savedIdx = lastFocusedEpisodeKey?.let { key ->
                episodes.indexOfFirst { "${it.seasonNumber}_${it.episodeNumber}" == key }
            }?.takeIf { it >= 0 }
            val progressIdx = if (savedIdx == null && activeProgress != null) {
                episodes.indexOfFirst {
                    it.seasonNumber == activeProgress.season && it.episodeNumber == activeProgress.episode
                }.takeIf { it >= 0 }
            } else {
                null
            }
            savedIdx ?: progressIdx ?: 0
        }
    }
    val targetTrailerIndex = remember(videos, lastFocusedTrailerId) {
        if (videos.isEmpty()) 0
        else lastFocusedTrailerId?.let { id -> videos.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
    }

    val activeRailFocusRequester = when (activePane) {
        EpisodesMorePane.EPISODES -> seasonRailFocusRequesters[selectedSeason]
            ?: if (videos.isNotEmpty()) trailersRailFocusRequester else FocusRequester.Default
        EpisodesMorePane.TRAILERS -> if (videos.isNotEmpty()) trailersRailFocusRequester else FocusRequester.Default
    }

    val totalEpisodeCount = remember(seasonsInfo, seasonNumbers, episodes, selectedSeason) {
        val fromSeasons = seasonsInfo
            .filter { it.seasonNumber in seasonNumbers }
            .sumOf { it.episodeCount ?: 0 }
        when {
            fromSeasons > 0 -> fromSeasons
            episodes.isNotEmpty() -> episodes.size
            else -> 0
        }
    }

    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    // Request initial focus once on overlay open or Back return (restoring last focused episode/trailer)
    // without yanking focus off the left rail while switching seasons.
    LaunchedEffect(isRouteActive, activePane, loadingEpisodes, episodes.size, videos.size) {
        if (!isRouteActive) {
            hasRequestedInitialFocus = false
            return@LaunchedEffect
        }
        if (hasRequestedInitialFocus) return@LaunchedEffect
        if (activePane == EpisodesMorePane.EPISODES && (loadingEpisodes || (episodes.isEmpty() && isTV && seasonNumbers.isNotEmpty() && lastFocusedEpisodeKey != null))) {
            return@LaunchedEffect
        }
        val targetRequester: FocusRequester
        val expectedKey: String?
        val canLockInitialFocus: Boolean
        when {
            restoreFocusToRatingsMap && showRatingsMapRailItem -> {
                expectedKey = null
                targetRequester = ratingsMapRailFocusRequester
                canLockInitialFocus = true
                restoreFocusToRatingsMap = false
            }
            activePane == EpisodesMorePane.EPISODES && episodes.isNotEmpty() -> {
                val safeIdx = targetEpisodeIndex.coerceIn(0, episodes.lastIndex)
                val targetEp = episodes[safeIdx]
                expectedKey = "ep_${targetEp.seasonNumber}_${targetEp.episodeNumber}"
                episodeListState.scrollIfNeededForFocus(safeIdx)
                targetRequester = targetEpisodeFocusRequester
                canLockInitialFocus = true
            }
            activePane == EpisodesMorePane.TRAILERS && videos.isNotEmpty() -> {
                val safeIdx = targetTrailerIndex.coerceIn(0, videos.lastIndex)
                expectedKey = "vid_${videos[safeIdx].id}"
                trailerListState.scrollIfNeededForFocus(safeIdx)
                targetRequester = targetTrailerFocusRequester
                canLockInitialFocus = true
            }
            else -> {
                expectedKey = null
                targetRequester = activeRailFocusRequester
                canLockInitialFocus = !(activePane == EpisodesMorePane.EPISODES && isTV && seasonNumbers.isNotEmpty())
            }
        }
        focusGuard.arm(expectedKey)
        val ok = requestFocusWithRetry(
            focusRequester = targetRequester,
            isStillValid = { isRouteActive }
        )
        if (ok && canLockInitialFocus) {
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
        val leftRailWidth = (maxWidth * 0.29f).coerceIn(236.dp, 376.dp)
        val paneGap = (maxWidth * 0.062f).coerceIn(32.dp, 72.dp)
        val rightPaneWidth = (maxWidth - hPad * 2 - leftRailWidth - paneGap).coerceAtLeast(360.dp)
        val thumbWidth = (rightPaneWidth * 0.39f).coerceIn(190.dp, 310.dp)
        val logoMaxH = (maxHeight * 0.145f).coerceIn(64.dp, 108.dp)

        // Subtle darkened backdrop bleeding behind the right episode list.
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
                .background(OverlayLeftScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OverlayTopBottomScrim)
        )
        DetailOverlayAmbientGlow(
            accent = detailFocusAccent(CineAccentRed),
            modifier = Modifier.fillMaxSize()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(paneGap),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad)
        ) {
            // Left Rail: Brand mark, logo, compact metadata, season rows + Trailers & More
            Column(
                modifier = Modifier
                    .width(leftRailWidth)
                    .fillMaxHeight()
                    .padding(top = vPad, bottom = vPad)
            ) {
                // Branded SERIES / FILM eyebrow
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

                // Compact metadata row: e.g. 2025 • 6 Episodes [16+]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    if (year.isNotBlank()) {
                        Text(
                            text = year,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    if (isTV && totalEpisodeCount > 0) {
                        if (year.isNotBlank()) {
                            Text(
                                text = "•",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "$totalEpisodeCount Episode${if (totalEpisodeCount == 1) "" else "s"}",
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

                // Season / Trailers & More selector rail
                val showSeasonWatchedAction = isTV && episodes.isNotEmpty()
                val allSeasonEpisodesWatched = showSeasonWatchedAction && (
                    isShowWatched || episodes.all {
                        watchedEpisodeKeys.contains("$tmdbId:S${it.seasonNumber}E${it.episodeNumber}")
                    }
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 34.dp, bottom = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRestorer()
                ) {
                    if (isTV && seasonNumbers.isNotEmpty()) {
                        val isSingleSeason = seasonNumbers.size == 1
                        itemsIndexed(
                            items = seasonNumbers,
                            key = { _, num -> "rail_season_$num" }
                        ) { seasonIndex, seasonNum ->
                            val isSelected = activePane == EpisodesMorePane.EPISODES && selectedSeason == seasonNum
                            val infoCount = seasonsInfo.firstOrNull { it.seasonNumber == seasonNum }?.episodeCount
                            val count = when {
                                selectedSeason == seasonNum && episodes.isNotEmpty() -> episodes.size
                                infoCount != null && infoCount > 0 -> infoCount
                                else -> null
                            }
                            val label = if (isSingleSeason) title else "Season $seasonNum"
                            val countText = count?.let { "$it episode${if (it == 1) "" else "s"}" }.orEmpty()
                            val railRequester = seasonRailFocusRequesters.getValue(seasonNum)
                            val rightTarget = if (activePane == EpisodesMorePane.EPISODES && episodes.isNotEmpty()) {
                                targetEpisodeFocusRequester
                            } else if (videos.isNotEmpty()) {
                                targetTrailerFocusRequester
                            } else {
                                FocusRequester.Cancel
                            }
                            val isFirstRailItem = seasonIndex == 0
                            val isLastRailItem = seasonIndex == seasonNumbers.lastIndex &&
                                !showRatingsMapRailItem &&
                                videos.isEmpty() &&
                                !showSeasonWatchedAction

                            OverlayRailRow(
                                label = label,
                                countText = countText,
                                isSelected = isSelected,
                                onClick = {
                                    activePaneName = EpisodesMorePane.EPISODES.name
                                    if (selectedSeason != seasonNum) {
                                        onSelectSeason(seasonNum)
                                    }
                                },
                                modifier = Modifier
                                    .focusRequester(railRequester)
                                    .focusProperties {
                                        if (isFirstRailItem) up = FocusRequester.Cancel
                                        if (isLastRailItem) down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = rightTarget
                                    }
                            )
                        }
                    }

                    if (showRatingsMapRailItem) {
                        item(key = "rail_ratings_map") {
                            val rightTarget = if (activePane == EpisodesMorePane.EPISODES && episodes.isNotEmpty()) {
                                targetEpisodeFocusRequester
                            } else if (videos.isNotEmpty()) {
                                targetTrailerFocusRequester
                            } else {
                                FocusRequester.Cancel
                            }
                            OverlayRailRow(
                                label = "Ratings Map",
                                countText = "${seasonNumbers.size} season${if (seasonNumbers.size == 1) "" else "s"}",
                                isSelected = false,
                                onClick = {
                                    restoreFocusToRatingsMap = true
                                    onOpenRatingsMap?.invoke()
                                },
                                modifier = Modifier
                                    .focusRequester(ratingsMapRailFocusRequester)
                                    .focusProperties {
                                        left = FocusRequester.Cancel
                                        if (videos.isEmpty() && !showSeasonWatchedAction) {
                                            down = FocusRequester.Cancel
                                        }
                                        right = rightTarget
                                    }
                            )
                        }
                    }

                    if (videos.isNotEmpty()) {
                        item(key = "rail_trailers") {
                            val isSelected = activePane == EpisodesMorePane.TRAILERS
                            val countText = "${videos.size} video${if (videos.size == 1) "" else "s"}"
                            val isOnlyRailItem = !isTV || seasonNumbers.isEmpty()
                            val isLastRailItem = !showSeasonWatchedAction
                            OverlayRailRow(
                                label = "Trailers & More",
                                countText = countText,
                                isSelected = isSelected,
                                onClick = { activePaneName = EpisodesMorePane.TRAILERS.name },
                                modifier = Modifier
                                    .focusRequester(trailersRailFocusRequester)
                                    .focusProperties {
                                        if (isOnlyRailItem) up = FocusRequester.Cancel
                                        if (isLastRailItem) down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = if (activePane == EpisodesMorePane.TRAILERS) {
                                            targetTrailerFocusRequester
                                        } else if (episodes.isNotEmpty()) {
                                            targetEpisodeFocusRequester
                                        } else {
                                            FocusRequester.Cancel
                                        }
                                    }
                            )
                        }
                    }

                    if (showSeasonWatchedAction) {
                        item(key = "rail_mark_season_watched") {
                            OverlayRailRow(
                                label = if (allSeasonEpisodesWatched) {
                                    "Season $selectedSeason Watched"
                                } else {
                                    "Mark Season $selectedSeason Watched"
                                },
                                countText = if (allSeasonEpisodesWatched) "✓" else "",
                                isSelected = allSeasonEpisodesWatched,
                                onClick = { onMarkSeasonWatched(selectedSeason, !allSeasonEpisodesWatched) },
                                modifier = Modifier.focusProperties {
                                    down = FocusRequester.Cancel
                                    left = FocusRequester.Cancel
                                    right = if (activePane == EpisodesMorePane.EPISODES && episodes.isNotEmpty()) {
                                        targetEpisodeFocusRequester
                                    } else if (videos.isNotEmpty()) {
                                        targetTrailerFocusRequester
                                    } else {
                                        FocusRequester.Cancel
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Right Pane: Large crisp 16:9 thumbnail rows with white focus ring on the thumbnail itself
            when (activePane) {
                EpisodesMorePane.EPISODES -> {
                    if (loadingEpisodes) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(top = vPad + 12.dp)
                        ) {
                            repeat(4) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(thumbWidth)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(CineCard)
                                    )
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.45f)
                                                .height(16.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.White.copy(alpha = 0.14f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.88f)
                                                .height(13.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.68f)
                                                .height(13.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                        )
                                    }
                                }
                            }
                        }
                    } else if (episodes.isNotEmpty()) {
                        LazyColumn(
                            state = episodeListState,
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = vPad + 12.dp, bottom = vPad + 28.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusRestorer()
                        ) {
                            itemsIndexed(
                                items = episodes,
                                key = { _, ep -> "ov_ep_${ep.seasonNumber}_${ep.episodeNumber}" }
                            ) { index, ep ->
                                val epKey = "${ep.seasonNumber}_${ep.episodeNumber}"
                                val epProgress = if (
                                    activeProgress?.season == ep.seasonNumber &&
                                    activeProgress.episode == ep.episodeNumber
                                ) {
                                    activeProgress.progressFraction
                                } else {
                                    0.0
                                }
                                OverlayEpisodeRow(
                                    thumbUrl = ep.stillURL,
                                    thumbLabel = "Episode ${ep.episodeNumber}",
                                    title = ep.name,
                                    description = ep.overview?.trim().orEmpty(),
                                    durationText = ep.formattedRuntime.takeIf { it.isNotBlank() }?.let { "($it)" },
                                    progressFraction = epProgress,
                                    isWatched = isShowWatched || watchedEpisodeKeys.contains("$tmdbId:S${ep.seasonNumber}E${ep.episodeNumber}"),
                                    thumbWidth = thumbWidth,
                                    onClick = {
                                        lastFocusedEpisodeKey = epKey
                                        onPlayEpisode(ep, epProgress)
                                    },
                                    modifier = Modifier
                                        .then(
                                            if (index == targetEpisodeIndex) Modifier.focusRequester(targetEpisodeFocusRequester)
                                            else Modifier
                                        )
                                        .onFocusChanged {
                                            if (it.hasFocus && focusGuard.shouldRecordFocus("ep_$epKey")) {
                                                lastFocusedEpisodeKey = epKey
                                            }
                                        }
                                        .focusProperties {
                                            if (index == 0) up = FocusRequester.Cancel
                                            if (index == episodes.lastIndex) down = FocusRequester.Cancel
                                            left = activeRailFocusRequester
                                            right = FocusRequester.Cancel
                                        }
                                )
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
                                text = "No episode details available for Season $selectedSeason.",
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }

                EpisodesMorePane.TRAILERS -> {
                    if (videos.isNotEmpty()) {
                        LazyColumn(
                            state = trailerListState,
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = vPad + 12.dp, bottom = vPad + 28.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusRestorer()
                        ) {
                            itemsIndexed(
                                items = videos,
                                key = { _, video -> "ov_vid_${video.id}" }
                            ) { index, video ->
                                val subtitle = buildString {
                                    if (video.official == true) append("Official ")
                                    append(video.type)
                                    if (video.site.isNotBlank()) {
                                        append(" • ")
                                        append(video.site)
                                    }
                                }
                                OverlayEpisodeRow(
                                    thumbUrl = "https://img.youtube.com/vi/${video.key}/hqdefault.jpg",
                                    thumbLabel = video.type.ifBlank { "Video" },
                                    title = video.name,
                                    description = subtitle,
                                    durationText = null,
                                    progressFraction = 0.0,
                                    thumbWidth = thumbWidth,
                                    onClick = {
                                        lastFocusedTrailerId = video.id
                                        onPlayVideo(video)
                                    },
                                    modifier = Modifier
                                        .then(
                                            if (index == targetTrailerIndex) Modifier.focusRequester(targetTrailerFocusRequester)
                                            else Modifier
                                        )
                                        .onFocusChanged {
                                            if (it.hasFocus && focusGuard.shouldRecordFocus("vid_${video.id}")) {
                                                lastFocusedTrailerId = video.id
                                            }
                                        }
                                        .focusProperties {
                                            if (index == 0) up = FocusRequester.Cancel
                                            if (index == videos.lastIndex) down = FocusRequester.Cancel
                                            left = activeRailFocusRequester
                                            right = FocusRequester.Cancel
                                        }
                                )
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
                                text = "No trailers available for this title.",
                                color = CineTextSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayRailRow(
    label: String,
    countText: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val accent = detailFocusAccent()
    val bgColor = when {
        isFocused -> detailFocusedGlass(accent)
        isSelected -> detailSelectedGlass(accent)
        else -> Color.Transparent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .drawBehind {
                if (isFocused || isSelected) {
                    drawRect(
                        color = if (isFocused) accent else accent.copy(alpha = 0.78f),
                        size = Size(3.dp.toPx(), size.height)
                    )
                }
            }
            .border(
                width = when {
                    isFocused -> 1.5.dp
                    isSelected -> 1.dp
                    else -> 0.dp
                },
                color = when {
                    isFocused -> accent.copy(alpha = 0.92f)
                    isSelected -> accent.copy(alpha = 0.45f)
                    else -> Color.Transparent
                },
                shape = shape
            )
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected || isFocused) Color.White else Color.White.copy(alpha = 0.72f),
            fontSize = 15.sp,
            fontWeight = if (isSelected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        if (countText.isNotEmpty()) {
            Text(
                text = countText,
                color = if (isSelected || isFocused) Color.White.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.50f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OverlayEpisodeRow(
    thumbUrl: String?,
    thumbLabel: String,
    title: String,
    description: String,
    durationText: String?,
    progressFraction: Double,
    thumbWidth: Dp,
    onClick: () -> Unit,
    isWatched: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val accent = detailFocusAccent()
    val playOverlayAlphaState = animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "overlayPlayAlpha"
    )
    val thumbShape = RoundedCornerShape(8.dp)
    val imageRequest = remember(thumbUrl) {
        thumbUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(640, 360)
                .scale(Scale.FILL)
                .build()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 2.dp)
    ) {
        // Crisp 16:9 thumbnail with white focus ring directly around the image
        Box(
            modifier = Modifier
                .width(thumbWidth)
                .aspectRatio(16f / 9f)
                .graphicsLayer {
                    val s = if (isFocused) 1.025f else 1f
                    scaleX = s
                    scaleY = s
                }
                .clip(thumbShape)
                .background(CineCard)
                .border(
                    width = if (isFocused) 2.5.dp else 0.dp,
                    color = if (isFocused) accent else Color.Transparent,
                    shape = thumbShape
                )
        ) {
            if (imageRequest != null) {
                val painter = rememberAsyncImagePainter(model = imageRequest)
                if (painter.state is AsyncImagePainter.State.Error) {
                    PosterFallbackBox()
                } else {
                    Image(
                        painter = painter,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                PosterFallbackBox()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ThumbBottomScrim)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp)
                    .graphicsLayer { alpha = playOverlayAlphaState.value }
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.90f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = if (accent.luminance() > 0.30f) Color.Black else Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }

            if (isWatched || progressFraction > 0.92) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.74f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Watched",
                        tint = CineSuccess,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Watched",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = thumbLabel,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 10.dp)
            )

            if (!isWatched && progressFraction in 0.02..0.92) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction.toFloat().coerceAtLeast(0.04f))
                            .background(accent)
                    )
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    color = Color.White.copy(alpha = if (isFocused) 0.85f else 0.72f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!durationText.isNullOrBlank()) {
                Text(
                    text = durationText,
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
