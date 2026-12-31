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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import com.cinevault.tv.R
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineSuccess
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import java.util.Locale

internal enum class EpisodeRatingTier(
    val label: String,
    val rangeText: String,
    val tileColor: Color,
    val textColor: Color
) {
    AWESOME("Awesome", "9.0+", Color(0xFF10B981), Color(0xFF042219)),
    GREAT("Great", "8.0–8.9", Color(0xFF22C55E), Color(0xFF052410)),
    GOOD("Good", "7.0–7.9", Color(0xFFEAB308), Color(0xFF261C03)),
    REGULAR("Regular", "6.0–6.9", Color(0xFFF97316), Color(0xFF281103)),
    BAD("Bad", "<6.0", Color(0xFFEF4444), Color.White),
    UNRATED("Unrated", "—", Color(0xFF242834), Color(0xFF9CA3AF))
}

internal data class RatingsMapStats(
    val overallAverage: Double?,
    val ratedEpisodeCount: Int,
    val totalEpisodeCount: Int,
    val highestEpisode: EpisodeItem?,
    val lowestEpisode: EpisodeItem?
)

internal fun classifyEpisodeRating(voteAverage: Double?): EpisodeRatingTier {
    if (voteAverage == null || voteAverage.isNaN() || voteAverage <= 0.0) {
        return EpisodeRatingTier.UNRATED
    }
    return when {
        voteAverage >= 9.0 -> EpisodeRatingTier.AWESOME
        voteAverage >= 8.0 -> EpisodeRatingTier.GREAT
        voteAverage >= 7.0 -> EpisodeRatingTier.GOOD
        voteAverage >= 6.0 -> EpisodeRatingTier.REGULAR
        else -> EpisodeRatingTier.BAD
    }
}

internal fun formatEpisodeRating(voteAverage: Double?): String {
    if (voteAverage == null || voteAverage.isNaN() || voteAverage <= 0.0) return "—"
    return String.format(Locale.US, "%.1f", voteAverage)
}

internal fun computeSeasonAverage(episodes: List<EpisodeItem>): Double? {
    var sum = 0.0
    var count = 0
    for (ep in episodes) {
        val rating = ep.voteAverage
        if (rating != null && !rating.isNaN() && rating > 0.0) {
            sum += rating
            count++
        }
    }
    return if (count > 0) sum / count else null
}

internal fun computeRatingsMapStats(
    seasonEpisodes: Map<Int, List<EpisodeItem>>
): RatingsMapStats {
    var sum = 0.0
    var ratedCount = 0
    var totalCount = 0
    var best: EpisodeItem? = null
    var worst: EpisodeItem? = null

    val orderedSeasons = seasonEpisodes.keys.sorted()
    for (season in orderedSeasons) {
        val eps = seasonEpisodes[season].orEmpty()
        totalCount += eps.size
        for (ep in eps) {
            val rating = ep.voteAverage
            if (rating != null && !rating.isNaN() && rating > 0.0) {
                sum += rating
                ratedCount++
                val bestRating = best?.voteAverage ?: Double.NEGATIVE_INFINITY
                if (best == null || rating > bestRating) {
                    best = ep
                }
                val worstRating = worst?.voteAverage ?: Double.POSITIVE_INFINITY
                if (worst == null || rating < worstRating) {
                    worst = ep
                }
            }
        }
    }

    return RatingsMapStats(
        overallAverage = if (ratedCount > 0) sum / ratedCount else null,
        ratedEpisodeCount = ratedCount,
        totalEpisodeCount = totalCount,
        highestEpisode = best,
        lowestEpisode = worst
    )
}

private val RatingsOverlayScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.84f),
        0.35f to Color.Black.copy(alpha = 0.78f),
        1.0f to Color.Black.copy(alpha = 0.92f)
    )
)

private val RatingsGlassPanelBrush = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color(0xBD151822),
        0.5f to Color(0xA60F1219),
        1.0f to Color(0xC90B0D13)
    )
)

private val RatingsPanelShape = RoundedCornerShape(14.dp)
private val RatingsTileShape = RoundedCornerShape(7.dp)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun RatingsMapOverlay(
    title: String,
    year: String,
    backdropUrl: String?,
    seasonNumbers: List<Int>,
    seasonEpisodes: Map<Int, List<EpisodeItem>>,
    isLoading: Boolean,
    watchedEpisodeKeys: Set<String> = emptySet(),
    isShowWatched: Boolean = false,
    tmdbId: Int = 0,
    isRouteActive: Boolean = true,
    onPlayEpisode: (EpisodeItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = detailFocusAccent(CineAccentRed)
    val stats = remember(seasonEpisodes) { computeRatingsMapStats(seasonEpisodes) }
    val firstSeasonWithEps = remember(seasonNumbers, seasonEpisodes) {
        seasonNumbers.firstOrNull { !seasonEpisodes[it].isNullOrEmpty() }
    }
    val focusedEpisodeState = remember(tmdbId) {
        mutableStateOf<EpisodeItem?>(null)
    }
    LaunchedEffect(firstSeasonWithEps, seasonEpisodes) {
        if (focusedEpisodeState.value == null && firstSeasonWithEps != null) {
            focusedEpisodeState.value = seasonEpisodes[firstSeasonWithEps]?.firstOrNull()
        }
    }

    val firstTileFocus = remember(tmdbId) { FocusRequester() }
    var hasAppliedInitialFocus by remember(tmdbId) { mutableStateOf(false) }

    LaunchedEffect(isRouteActive, firstSeasonWithEps, isLoading) {
        if (!isRouteActive) {
            hasAppliedInitialFocus = false
            return@LaunchedEffect
        }
        if (hasAppliedInitialFocus || firstSeasonWithEps == null) return@LaunchedEffect
        val ok = requestFocusWithRetry(
            focusRequester = firstTileFocus,
            maxAttempts = 12,
            isStillValid = { isRouteActive }
        )
        if (ok) {
            hasAppliedInitialFocus = true
        }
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val hPad = (maxWidth * 0.042f).coerceIn(28.dp, 52.dp)
        val vPad = (maxHeight * 0.048f).coerceIn(20.dp, 40.dp)
        val isCompact = maxHeight <= 520.dp

        if (backdropRequest != null) {
            val painter = rememberAsyncImagePainter(model = backdropRequest)
            if (painter.state !is AsyncImagePainter.State.Error) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    alpha = 0.28f,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(RatingsOverlayScrim)
        )
        DetailOverlayAmbientGlow(
            accent = accent,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad, vertical = vPad)
        ) {
            // Top Header: Title, Summary Stats & Rating Tier Legend
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_cinevault_mark),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "RATINGS MAP",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.4.sp,
                            maxLines = 1
                        )
                        if (year.isNotBlank()) {
                            Text(
                                text = "• $year",
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = if (isCompact) 22.sp else 26.sp,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        stats.overallAverage?.let { avg ->
                            val avgTier = classifyEpisodeRating(avg)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(avgTier.tileColor.copy(alpha = 0.22f))
                                    .border(1.dp, avgTier.tileColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = avgTier.tileColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${formatEpisodeRating(avg)} Avg",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        stats.highestEpisode?.let { best ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Peak S${best.seasonNumber}E${best.episodeNumber} · ${formatEpisodeRating(best.voteAverage)}",
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Compact Color Legend
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val legendTiers = remember {
                        listOf(
                            EpisodeRatingTier.AWESOME,
                            EpisodeRatingTier.GREAT,
                            EpisodeRatingTier.GOOD,
                            EpisodeRatingTier.REGULAR,
                            EpisodeRatingTier.BAD
                        )
                    }
                    legendTiers.forEach { tier ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(tier.tileColor)
                            )
                            Text(
                                text = tier.rangeText,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Center Frost Glass Heatmap Grid
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RatingsPanelShape)
                    .background(RatingsGlassPanelBrush)
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RatingsPanelShape)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            color = Color.White.copy(alpha = 0.22f),
                            topLeft = Offset.Zero,
                            size = Size(size.width, 1.dp.toPx())
                        )
                    }
            ) {
                when {
                    isLoading && seasonEpisodes.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Loading episode ratings across ${seasonNumbers.size} season${if (seasonNumbers.size == 1) "" else "s"}…",
                                color = CineTextSecondary,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                    seasonNumbers.isEmpty() -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text(
                                text = "No episode ratings available for this series.",
                                color = CineTextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRestorer()
                        ) {
                            items(
                                items = seasonNumbers,
                                key = { seasonNum -> "rm_season_$seasonNum" }
                            ) { seasonNum ->
                                val eps = seasonEpisodes[seasonNum].orEmpty()
                                val seasonAvg = remember(eps) { computeSeasonAverage(eps) }
                                val seasonAvgTier = classifyEpisodeRating(seasonAvg)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Season Label + Average Badge
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(68.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "S$seasonNum",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = formatEpisodeRating(seasonAvg),
                                            color = if (seasonAvg != null) seasonAvgTier.tileColor else CineTextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }

                                    if (eps.isEmpty()) {
                                        Text(
                                            text = if (isLoading) "Loading…" else "No episodes",
                                            color = CineTextSecondary,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(start = 6.dp)
                                        )
                                    } else {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRestorer()
                                        ) {
                                            itemsIndexed(
                                                items = eps,
                                                key = { _, ep -> "rm_ep_${ep.seasonNumber}_${ep.episodeNumber}" }
                                            ) { epIdx, ep ->
                                                val isInitialTile = seasonNum == firstSeasonWithEps && epIdx == 0
                                                val isWatched = isShowWatched ||
                                                    watchedEpisodeKeys.contains("$tmdbId:S${ep.seasonNumber}E${ep.episodeNumber}")
                                                RatingEpisodeTile(
                                                    episode = ep,
                                                    isWatched = isWatched,
                                                    compact = isCompact,
                                                    onFocused = { focusedEpisodeState.value = ep },
                                                    onClick = { onPlayEpisode(ep) },
                                                    modifier = Modifier
                                                        .then(if (isInitialTile) Modifier.focusRequester(firstTileFocus) else Modifier)
                                                        .focusProperties {
                                                            if (epIdx == 0) left = FocusRequester.Cancel
                                                            if (epIdx == eps.lastIndex) right = FocusRequester.Cancel
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Frost Glass Episode Inspector Bar (isolated so tile D-pad moves never recompose the overlay)
            RatingsEpisodeInspectorHost(
                focusedEpisodeProvider = { focusedEpisodeState.value },
                isShowWatched = isShowWatched,
                watchedEpisodeKeys = watchedEpisodeKeys,
                tmdbId = tmdbId,
                compact = isCompact
            )
        }
    }
}

@Composable
private fun RatingsEpisodeInspectorHost(
    focusedEpisodeProvider: () -> EpisodeItem?,
    isShowWatched: Boolean,
    watchedEpisodeKeys: Set<String>,
    tmdbId: Int,
    compact: Boolean
) {
    val focusedEpisode = focusedEpisodeProvider()
    RatingsEpisodeInspectorBar(
        episode = focusedEpisode,
        isWatched = focusedEpisode?.let { ep ->
            isShowWatched || watchedEpisodeKeys.contains("$tmdbId:S${ep.seasonNumber}E${ep.episodeNumber}")
        } ?: false,
        compact = compact
    )
}

@Composable
private fun RatingEpisodeTile(
    episode: EpisodeItem,
    isWatched: Boolean,
    compact: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val tier = remember(episode.voteAverage) { classifyEpisodeRating(episode.voteAverage) }
    val ratingText = remember(episode.voteAverage) { formatEpisodeRating(episode.voteAverage) }
    val tileWidth = if (compact) 52.dp else 58.dp
    val tileHeight = if (compact) 40.dp else 44.dp

    Box(
        modifier = modifier
            .zIndex(if (isFocused) 4f else 0f)
            .size(width = tileWidth, height = tileHeight)
            .graphicsLayer {
                val s = if (isFocused) 1.09f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RatingsTileShape)
            .background(
                if (tier == EpisodeRatingTier.UNRATED) {
                    if (isFocused) Color.White.copy(alpha = 0.18f) else tier.tileColor
                } else {
                    tier.tileColor.copy(alpha = if (isFocused) 1f else 0.86f)
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RatingsTileShape
            )
            .onFocusChanged {
                isFocused = it.hasFocus
                if (it.hasFocus) onFocused()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 3.dp)
    ) {
        Text(
            text = "E${episode.episodeNumber}",
            color = tier.textColor.copy(alpha = 0.78f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.align(Alignment.TopStart)
        )
        if (isWatched) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (tier == EpisodeRatingTier.UNRATED) CineSuccess else tier.textColor.copy(alpha = 0.80f))
            )
        }
        Text(
            text = ratingText,
            color = tier.textColor,
            fontSize = if (compact) 13.sp else 14.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun RatingsEpisodeInspectorBar(
    episode: EpisodeItem?,
    isWatched: Boolean,
    compact: Boolean
) {
    val tier = classifyEpisodeRating(episode?.voteAverage)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RatingsPanelShape)
            .background(RatingsGlassPanelBrush)
            .border(1.dp, Color.White.copy(alpha = 0.14f), RatingsPanelShape)
            .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 12.dp)
    ) {
        if (episode == null) {
            Text(
                text = "Move across episodes to inspect ratings. Press OK on any tile to play.",
                color = CineTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
        } else {
            // Rating badge block
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 56.dp, height = 42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tier.tileColor)
            ) {
                Text(
                    text = formatEpisodeRating(episode.voteAverage),
                    color = tier.textColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "S%02dE%02d · %s".format(Locale.US, episode.seasonNumber, episode.episodeNumber, episode.name),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!episode.airDate.isNullOrBlank()) {
                        Text(
                            text = episode.airDate,
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    if (episode.formattedRuntime.isNotBlank()) {
                        Text(
                            text = "• ${episode.formattedRuntime}",
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    if (isWatched) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(CineSuccess.copy(alpha = 0.18f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = CineSuccess,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Watched",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                val overview = episode.overview?.trim().orEmpty()
                if (overview.isNotEmpty()) {
                    Text(
                        text = overview,
                        color = Color.White.copy(alpha = 0.74f),
                        fontSize = 12.5.sp,
                        lineHeight = 16.5.sp,
                        maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = CineGold,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "OK to Play",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}
