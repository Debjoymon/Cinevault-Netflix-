@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.VideoItem
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.PosterFallbackBox
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineCard
import java.util.Locale

@Composable
internal fun DetailSectionTabsBar(
    tabs: List<DetailSectionTab>,
    selectedTab: DetailSectionTab,
    tabFocusRequesters: Map<DetailSectionTab, FocusRequester>,
    onSelectTab: (DetailSectionTab) -> Unit,
    upRequester: FocusRequester,
    downRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.14f))
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = tab == selectedTab
                var isFocused by remember { mutableStateOf(false) }
                val requester = tabFocusRequesters.getValue(tab)
                val leftReq = if (index == 0) FocusRequester.Cancel else tabFocusRequesters.getValue(tabs[index - 1])
                val rightReq = if (index == tabs.lastIndex) FocusRequester.Cancel else tabFocusRequesters.getValue(tabs[index + 1])

                CineInteractiveSurface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(4.dp),
                    containerColor = Color.Transparent,
                    focusedContainerColor = Color.White.copy(alpha = 0.12f),
                    borderWidth = 0.dp,
                    borderColor = Color.Transparent,
                    glowColor = Color.Transparent,
                    focusedScale = 1.03f,
                    focusedElevation = 0.dp,
                    restingElevation = 0.dp,
                    cornerRadius = 4.dp,
                    pulseGlow = false,
                    onFocusStateChange = { isFocused = it },
                    modifier = Modifier
                        .focusRequester(requester)
                        .focusProperties {
                            up = upRequester
                            down = downRequester
                            left = leftReq
                            right = rightReq
                        }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(if (isSelected) CineAccentRed else Color.Transparent)
                        )
                        Text(
                            text = tab.label,
                            color = if (isSelected || isFocused) Color.White else Color(0xFF999999),
                            fontSize = 13.5.sp,
                            fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EpisodeRowNetflix(
    ep: EpisodeItem,
    progressFraction: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val rowShape = RoundedCornerShape(8.dp)
    val thumbShape = RoundedCornerShape(8.dp)
    val episodeImageRequest = remember(ep.stillURL) {
        ep.stillURL?.let { url ->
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

    @Composable
    fun EpisodeThumb(thumbModifier: Modifier) {
        Box(
            modifier = thumbModifier
                .aspectRatio(16f / 9f)
                .clip(thumbShape)
                .background(CineCard)
        ) {
            if (episodeImageRequest != null) {
                val painter = rememberAsyncImagePainter(model = episodeImageRequest)
                if (painter.state is AsyncImagePainter.State.Error) {
                    PosterFallbackBox()
                } else {
                    Image(
                        painter = painter,
                        contentDescription = ep.name,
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
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.48f))))
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(1.2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play episode",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (progressFraction > 0.92) {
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
                        tint = Color(0xFF46D369),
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
            } else if (progressFraction in 0.02..0.92) {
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
                            .background(CineAccentRed)
                    )
                }
            }
        }
    }

    CineInteractiveSurface(
        onClick = onClick,
        shape = rowShape,
        containerColor = if (isFocused) Color(0xFF1F1F1F) else Color.Transparent,
        focusedContainerColor = Color(0xFF1F1F1F),
        borderWidth = if (isFocused) 2.5.dp else 0.dp,
        borderColor = if (isFocused) Color.White else Color.Transparent,
        focusedBorderWidth = 2.5.dp,
        glowColor = Color.Transparent,
        focusedScale = 1.015f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tvThumbWidth = (maxWidth * 0.22f).coerceIn(148.dp, 260.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp, horizontal = 12.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.width(tvThumbWidth)
                ) {
                    EpisodeThumb(thumbModifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Episode ${ep.episodeNumber}",
                        color = if (isFocused) Color.White else Color(0xFFB3B3B3),
                        fontSize = 12.5.sp,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = ep.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        if (ep.formattedRuntime.isNotEmpty()) {
                            Text(
                                text = "(${ep.formattedRuntime})",
                                color = Color(0xFFB3B3B3),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                    if (!ep.overview.isNullOrBlank()) {
                        Text(
                            text = ep.overview,
                            color = Color(0xFFC8C8C8),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrailerCardNetflix(
    video: VideoItem,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val thumbUrl = "https://img.youtube.com/vi/${video.key}/hqdefault.jpg"
    val imageRequest = remember(thumbUrl) {
        ImageRequest.Builder(context)
            .data(thumbUrl)
            .crossfade(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(640, 360)
            .scale(Scale.FILL)
            .build()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        CineInteractiveSurface(
            onClick = onClick,
            shape = RoundedCornerShape(4.dp),
            containerColor = CineCard,
            focusedContainerColor = CineCard,
            borderWidth = if (isFocused || isPlaying) 2.dp else 0.dp,
            borderColor = if (isFocused) Color.White else if (isPlaying) CineAccentRed else Color.Transparent,
            glowColor = Color.Transparent,
            focusedScale = 1.03f,
            focusedElevation = 0.dp,
            restingElevation = 0.dp,
            cornerRadius = 4.dp,
            pulseGlow = false,
            onFocusStateChange = { isFocused = it },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val painter = rememberAsyncImagePainter(model = imageRequest)
                if (painter.state is AsyncImagePainter.State.Error) {
                    PosterFallbackBox(title = video.name)
                } else {
                    Image(
                        painter = painter,
                        contentDescription = video.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.52f))))
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) CineAccentRed else Color.Black.copy(alpha = 0.65f))
                        .border(1.5.dp, Color.White, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${video.name}",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = if (isPlaying) "PLAYING" else video.type.uppercase(Locale.US),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (isPlaying) CineAccentRed else Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = video.name,
            color = if (isFocused || isPlaying) Color.White else Color(0xFFE5E5E5),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
