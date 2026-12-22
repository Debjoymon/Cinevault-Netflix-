package com.cinevault.tv.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.player.AssMediaBridge
import com.cinevault.tv.player.AudioDecoderMode
import com.cinevault.tv.player.AudioPlaybackError
import com.cinevault.tv.player.CineVaultExoEngine
import com.cinevault.tv.player.SUBTITLE_BG_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_EDGE_COLOR_PRESETS
import com.cinevault.tv.player.SUBTITLE_TEXT_COLOR_PRESETS
import com.cinevault.tv.player.SubtitleEdgeStyle
import com.cinevault.tv.player.SubtitleFontOption
import com.cinevault.tv.player.SubtitleLanguageHelper
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.SubtitleStyleConfig
import com.cinevault.tv.player.formatMediaTime
import com.cinevault.tv.player.formatPlaybackSpeed
import com.cinevault.tv.player.isFfmpegExtensionAvailable
import com.cinevault.tv.ui.components.CineChip
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.CineTVIconButton
import com.cinevault.tv.ui.components.tvFocusHighlight
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun EpisodesDrawerDialog(
    seriesTitle: String,
    seasonNumbers: List<Int>,
    currentSeason: Int,
    currentEpisode: Int,
    browsingSeason: Int,
    episodes: List<EpisodeItem>,
    isLoading: Boolean,
    onSelectSeason: (Int) -> Unit,
    onSelectEpisode: (EpisodeItem) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    val doneFocus = remember { FocusRequester() }
    val playingFocus = remember { FocusRequester() }
    val playingIndex = remember(episodes, currentSeason, currentEpisode) {
        episodes.indexOfFirst { it.seasonNumber == currentSeason && it.episodeNumber == currentEpisode }
    }

    LaunchedEffect(browsingSeason, episodes.size, isLoading) {
        if (isLoading) return@LaunchedEffect
        if (playingIndex >= 0) {
            listState.scrollToItem(playingIndex)
            withFrameNanos { }
            val focused = runCatching {
                playingFocus.requestFocus()
                true
            }.getOrDefault(false)
            if (!focused) {
                runCatching { doneFocus.requestFocus() }
            }
        } else {
            runCatching { doneFocus.requestFocus() }
        }
    }

    BackHandler {
        onDismiss()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        val isNarrow = maxWidth < 600.dp
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 460.dp)
                .fillMaxHeight()
                .background(Color(0xE8181818))
                .border(1.dp, Color.White.copy(alpha = 0.12f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(if (isNarrow) 16.dp else 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = CineAccentRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Episodes",
                            color = CineTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = seriesTitle,
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                CineTVButton(
                    text = "Done",
                    isPrimary = true,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(doneFocus)
                )
            }

            if (seasonNumbers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                CineSeasonDropdown(
                    seasonNumbers = seasonNumbers,
                    selectedSeason = browsingSeason,
                    onSelectSeason = onSelectSeason,
                    isActive = true,
                    accentColor = CineAccentRed
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            when {
                isLoading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        CircularProgressIndicator(
                            color = CineAccentRed,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                episodes.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Text(
                            text = "No episodes available for Season $browsingSeason.",
                            color = CineTextSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        itemsIndexed(
                            items = episodes,
                            key = { _, ep -> "drawer_ep_${ep.seasonNumber}_${ep.episodeNumber}" },
                            contentType = { _, _ -> "drawer_episode" }
                        ) { idx, ep ->
                            val isPlayingNow = ep.seasonNumber == currentSeason && ep.episodeNumber == currentEpisode
                            EpisodeDrawerRowItem(
                                episode = ep,
                                isPlayingNow = isPlayingNow,
                                onClick = { onSelectEpisode(ep) },
                                modifier = if (idx == playingIndex) Modifier.focusRequester(playingFocus) else Modifier
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EpisodeDrawerRowItem(
    episode: EpisodeItem,
    isPlayingNow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val rowShape = RoundedCornerShape(8.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isPlayingNow -> CineAccentRed.copy(alpha = 0.85f)
            else -> CineBorder
        },
        animationSpec = tween(durationMillis = 160),
        label = "episodeRowBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isFocused) 2.dp else if (isPlayingNow) 1.5.dp else 1.dp,
        animationSpec = tween(durationMillis = 160),
        label = "episodeRowBorderWidth"
    )
    val thumbUrl = remember(episode.stillPath) {
        episode.stillPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w300$it" }
    }
    val thumbRequest = remember(thumbUrl) {
        thumbUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(320, 180)
                .scale(Scale.FILL)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    CineInteractiveSurface(
        onClick = onClick,
        shape = rowShape,
        containerColor = if (isPlayingNow) CineAccentRed.copy(alpha = 0.14f) else CineCard,
        focusedContainerColor = if (isPlayingNow) CineAccentRed.copy(alpha = 0.22f) else CineSurface,
        borderWidth = borderWidth,
        borderColor = borderColor,
        glowColor = Color.White,
        focusedScale = 1.02f,
        focusedElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(106.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CineObsidian)
            ) {
                if (thumbRequest != null) {
                    val painter = rememberAsyncImagePainter(model = thumbRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        Text(
                            text = "E${episode.episodeNumber}",
                            color = CineTextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Image(
                            painter = painter,
                            contentDescription = episode.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Text(
                        text = "E${episode.episodeNumber}",
                        color = CineTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isPlayingNow) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CineAccentRed)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "PLAYING",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "${episode.episodeNumber}. ${episode.name}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = if (isPlayingNow) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (episode.formattedRuntime.isNotEmpty()) {
                    Text(
                        text = episode.formattedRuntime,
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
                if (!episode.overview.isNullOrBlank()) {
                    Text(
                        text = episode.overview,
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourcesDrawerDialog(
    title: String,
    sources: List<ParsedStream>,
    activeSourceUrl: String,
    isLoading: Boolean,
    onSelectSource: (ParsedStream) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    val doneFocus = remember { FocusRequester() }
    val activeFocus = remember { FocusRequester() }
    var selectedRes by remember { mutableStateOf("All") }

    val availableResolutions = remember(sources) {
        val present = sources.mapNotNull { it.resolution }.toSet()
        listOf("4K", "1080p", "720p", "480p").filter { it in present }
    }
    val resOptions = remember(availableResolutions) { listOf("All") + availableResolutions }
    val filteredSources = remember(sources, selectedRes) {
        if (selectedRes == "All") sources else sources.filter { it.resolution == selectedRes }
    }
    val activeIndex = remember(filteredSources, activeSourceUrl) {
        filteredSources.indexOfFirst { it.url == activeSourceUrl }
    }

    LaunchedEffect(selectedRes, filteredSources.size, isLoading) {
        if (isLoading) return@LaunchedEffect
        if (activeIndex >= 0) {
            listState.scrollToItem(activeIndex)
            withFrameNanos { }
            val focused = runCatching {
                activeFocus.requestFocus()
                true
            }.getOrDefault(false)
            if (!focused) {
                runCatching { doneFocus.requestFocus() }
            }
        } else {
            runCatching { doneFocus.requestFocus() }
        }
    }

    BackHandler {
        onDismiss()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        val isNarrow = maxWidth < 600.dp
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 460.dp)
                .fillMaxHeight()
                .background(Color(0xE8181818))
                .border(1.dp, Color.White.copy(alpha = 0.12f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(if (isNarrow) 16.dp else 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Sources",
                            color = CineTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isLoading && sources.isEmpty()) "Finding streams…" else "$title · ${sources.size} stream${if (sources.size == 1) "" else "s"}",
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                CineTVButton(
                    text = "Done",
                    isPrimary = true,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(doneFocus)
                )
            }

            if (availableResolutions.size > 1) {
                Spacer(modifier = Modifier.height(14.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(resOptions, key = { it }, contentType = { "source_res_chip" }) { res ->
                        CineChip(
                            text = res,
                            isSelected = selectedRes == res,
                            onClick = { selectedRes = res }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when {
                isLoading && sources.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                filteredSources.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Text(
                            text = "No direct video sources available.",
                            color = CineTextSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        itemsIndexed(
                            items = filteredSources,
                            key = { idx, stream -> "drawer_src_${idx}_${stream.id}" },
                            contentType = { _, _ -> "drawer_source" }
                        ) { idx, stream ->
                            val isActive = stream.url == activeSourceUrl
                            SourceDrawerRowItem(
                                stream = stream,
                                isPlayingNow = isActive,
                                onClick = { onSelectSource(stream) },
                                modifier = if (idx == activeIndex) Modifier.focusRequester(activeFocus) else Modifier
                            )
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceDrawerRowItem(
    stream: ParsedStream,
    isPlayingNow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val rowShape = RoundedCornerShape(8.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isPlayingNow -> CineAccentRed.copy(alpha = 0.85f)
            else -> CineBorder
        },
        animationSpec = tween(durationMillis = 160),
        label = "sourceRowBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isFocused) 2.dp else if (isPlayingNow) 1.5.dp else 1.dp,
        animationSpec = tween(durationMillis = 160),
        label = "sourceRowBorderWidth"
    )

    CineInteractiveSurface(
        onClick = onClick,
        shape = rowShape,
        containerColor = if (isPlayingNow) CineAccentRed.copy(alpha = 0.14f) else CineCard,
        focusedContainerColor = if (isPlayingNow) CineAccentRed.copy(alpha = 0.22f) else CineSurface,
        borderWidth = borderWidth,
        borderColor = borderColor,
        glowColor = Color.White,
        focusedScale = 1.02f,
        focusedElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isPlayingNow) {
                    Text(
                        text = "PLAYING",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CineAccentRed)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                stream.resolution?.let { res ->
                    Text(
                        text = res,
                        color = CineObsidian,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                stream.codec?.let { codec ->
                    Text(
                        text = codec,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(CineObsidian)
                            .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                stream.sizeLabel?.let { size ->
                    Text(
                        text = size,
                        color = CineTextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Text(
                text = stream.title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = if (isPlayingNow) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val metaParts = buildList {
                if (stream.addonName.isNotBlank()) add(stream.addonName)
                if (stream.subtitle.isNotBlank() && stream.subtitle != stream.title && stream.subtitle != stream.addonName) {
                    add(stream.subtitle)
                }
                if (stream.audioTags.isNotEmpty()) add(stream.audioTags.joinToString(" · "))
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
                    color = CineTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


