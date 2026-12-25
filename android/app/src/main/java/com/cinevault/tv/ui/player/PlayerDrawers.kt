package com.cinevault.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.ui.components.CineFilterDropdown
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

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
        val isCompact = maxWidth < 800.dp || maxHeight <= 500.dp
        val drawerWidth = (maxWidth * 0.44f).coerceIn(280.dp, 480.dp)
        val drawerPad = if (isCompact) 18.dp else 24.dp
        Column(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .background(Color(0xE8181818))
                .border(1.dp, Color.White.copy(alpha = 0.12f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = drawerPad, vertical = if (isCompact) 20.dp else 26.dp)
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

private enum class SourceDrawerSort(val label: String, val shortLabel: String) {
    DEFAULT("Default Order", "Default"),
    QUALITY_HIGH_TO_LOW("Quality: High → Low", "High → Low"),
    QUALITY_LOW_TO_HIGH("Quality: Low → High", "Low → High"),
    SIZE_LARGEST("Size: Largest First", "Largest"),
    SIZE_SMALLEST("Size: Smallest First", "Smallest");

    companion object {
        fun fromLabel(label: String): SourceDrawerSort =
            entries.firstOrNull { it.label == label } ?: DEFAULT
    }
}

private val SOURCE_AUDIO_PRIORITY_ORDER = listOf(
    "Hindi",
    "Multi",
    "Dual Audio",
    "English",
    "Tamil",
    "Telugu",
    "Malayalam",
    "Kannada",
    "Bengali",
    "Punjabi",
    "Marathi",
    "Japanese",
    "Korean",
    "Spanish",
    "French",
    "German",
    "Italian",
    "Portuguese",
    "Russian",
    "Arabic",
    "Chinese"
)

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
    var hasAppliedInitialFocus by remember { mutableStateOf(false) }

    var selectedRes by remember { mutableStateOf("All") }
    var selectedAudio by remember { mutableStateOf("All") }
    var selectedSort by remember { mutableStateOf(SourceDrawerSort.DEFAULT) }

    val streamAudioMap = remember(sources) {
        sources.associate { stream -> stream.id to SourceFilterEngine.extractAudioLanguages(stream) }
    }

    val availableResolutions = remember(sources) {
        val present = sources.mapNotNull { it.resolution }.toSet()
        listOf("4K", "1080p", "720p", "480p").filter { it in present }
    }
    val resOptions = remember(availableResolutions) {
        listOf("All") + if (availableResolutions.isNotEmpty()) availableResolutions else listOf("4K", "1080p", "720p", "480p")
    }

    val availableLanguages = remember(sources, streamAudioMap) {
        val detected = linkedSetOf<String>()
        sources.forEach { stream ->
            streamAudioMap[stream.id].orEmpty().forEach { detected.add(it) }
        }
        val prioritized = SOURCE_AUDIO_PRIORITY_ORDER.filter { it in detected }
        val extras = detected.filter { it !in SOURCE_AUDIO_PRIORITY_ORDER }.sorted()
        prioritized + extras
    }
    val audioOptions = remember(availableLanguages) {
        listOf("All") + if (availableLanguages.isNotEmpty()) availableLanguages else listOf("Hindi", "Multi", "Dual Audio", "English")
    }
    val sortOptions = remember { SourceDrawerSort.entries.map { it.label } }

    val resCountMap = remember(sources, streamAudioMap, selectedAudio) {
        val base = if (selectedAudio == "All") {
            sources
        } else {
            sources.filter { stream ->
                streamAudioMap[stream.id].orEmpty().any { it.equals(selectedAudio, ignoreCase = true) }
            }
        }
        buildMap {
            put("All", base.size)
            listOf("4K", "1080p", "720p", "480p").forEach { res ->
                put(res, base.count { it.resolution == res })
            }
        }
    }

    val audioCountMap = remember(sources, streamAudioMap, selectedRes, audioOptions) {
        val base = if (selectedRes == "All") {
            sources
        } else {
            sources.filter { it.resolution == selectedRes }
        }
        buildMap {
            put("All", base.size)
            audioOptions.forEach { lang ->
                if (lang != "All") {
                    put(
                        lang,
                        base.count { stream ->
                            streamAudioMap[stream.id].orEmpty().any { it.equals(lang, ignoreCase = true) }
                        }
                    )
                }
            }
        }
    }

    val filteredSources = remember(sources, streamAudioMap, selectedRes, selectedAudio, selectedSort) {
        val matched = sources.filter { stream ->
            val resMatch = selectedRes == "All" || stream.resolution == selectedRes
            val audioMatch = selectedAudio == "All" ||
                streamAudioMap[stream.id].orEmpty().any { it.equals(selectedAudio, ignoreCase = true) }
            resMatch && audioMatch
        }
        when (selectedSort) {
            SourceDrawerSort.DEFAULT -> matched
            SourceDrawerSort.QUALITY_HIGH_TO_LOW -> matched.sortedWith(
                compareBy<ParsedStream> { SourceFilterEngine.resolutionRank(it) }
                    .thenByDescending { SourceFilterEngine.parseSizeBytes(it) }
            )
            SourceDrawerSort.QUALITY_LOW_TO_HIGH -> matched.sortedWith(
                compareBy<ParsedStream> {
                    when (it.resolution) {
                        "480p" -> 0
                        "720p" -> 1
                        "1080p" -> 2
                        "4K" -> 3
                        else -> 4
                    }
                }.thenBy {
                    val bytes = SourceFilterEngine.parseSizeBytes(it)
                    if (bytes > 0L) bytes else Long.MAX_VALUE
                }
            )
            SourceDrawerSort.SIZE_LARGEST -> matched.sortedWith(
                compareByDescending<ParsedStream> { SourceFilterEngine.parseSizeBytes(it) }
                    .thenBy { SourceFilterEngine.resolutionRank(it) }
            )
            SourceDrawerSort.SIZE_SMALLEST -> matched.sortedWith(
                compareBy<ParsedStream> { if (SourceFilterEngine.parseSizeBytes(it) > 0L) 0 else 1 }
                    .thenBy { SourceFilterEngine.parseSizeBytes(it) }
                    .thenBy { SourceFilterEngine.resolutionRank(it) }
            )
        }
    }

    val activeIndex = remember(filteredSources, activeSourceUrl) {
        filteredSources.indexOfFirst { it.url == activeSourceUrl }
    }
    val hasActiveFilter = selectedRes != "All" || selectedAudio != "All" || selectedSort != SourceDrawerSort.DEFAULT

    LaunchedEffect(isLoading, sources.size) {
        if (isLoading || hasAppliedInitialFocus) return@LaunchedEffect
        hasAppliedInitialFocus = true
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

    LaunchedEffect(selectedRes, selectedAudio, selectedSort) {
        if (!hasAppliedInitialFocus) return@LaunchedEffect
        if (filteredSources.isNotEmpty()) {
            listState.scrollToItem(0)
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
        val isCompact = maxWidth < 800.dp || maxHeight <= 500.dp
        val drawerWidth = (maxWidth * 0.48f).coerceIn(300.dp, 520.dp)
        val drawerPad = if (isCompact) 18.dp else 24.dp
        Column(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .background(Color(0xE8181818))
                .border(1.dp, Color.White.copy(alpha = 0.12f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = drawerPad, vertical = if (isCompact) 20.dp else 26.dp)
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
                        val countSummary = when {
                            isLoading && sources.isEmpty() -> "Finding streams…"
                            selectedRes != "All" || selectedAudio != "All" ->
                                "$title · ${filteredSources.size} of ${sources.size} stream${if (sources.size == 1) "" else "s"}"
                            else ->
                                "$title · ${sources.size} stream${if (sources.size == 1) "" else "s"}"
                        }
                        Text(
                            text = countSummary,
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

            if (sources.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CineFilterDropdown(
                        label = "Audio",
                        selectedOption = selectedAudio,
                        options = audioOptions,
                        onSelectOption = { selectedAudio = it },
                        isFiltered = selectedAudio != "All",
                        optionBadge = { option -> audioCountMap[option]?.toString() }
                    )
                    CineFilterDropdown(
                        label = "Quality",
                        selectedOption = selectedRes,
                        options = resOptions,
                        onSelectOption = { selectedRes = it },
                        isFiltered = selectedRes != "All",
                        optionBadge = { option -> resCountMap[option]?.toString() }
                    )
                    CineFilterDropdown(
                        label = "Sort",
                        selectedOption = selectedSort.label,
                        selectedDisplayText = selectedSort.shortLabel,
                        options = sortOptions,
                        onSelectOption = { selectedSort = SourceDrawerSort.fromLabel(it) },
                        isFiltered = selectedSort != SourceDrawerSort.DEFAULT
                    )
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Text(
                            text = if (sources.isNotEmpty() && hasActiveFilter) {
                                "No streams match the selected Audio or Quality filter."
                            } else {
                                "No direct video sources available."
                            },
                            color = CineTextSecondary,
                            fontSize = 14.sp
                        )
                        if (sources.isNotEmpty() && hasActiveFilter) {
                            CineTVButton(
                                text = "Reset Filters",
                                isPrimary = true,
                                onClick = {
                                    selectedRes = "All"
                                    selectedAudio = "All"
                                    selectedSort = SourceDrawerSort.DEFAULT
                                }
                            )
                        }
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
                                audioLanguages = streamAudioMap[stream.id].orEmpty(),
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
    audioLanguages: List<String>,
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
                audioLanguages.take(3).forEach { lang ->
                    Text(
                        text = lang,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(4.dp))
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
                if (audioLanguages.size > 3) {
                    add(audioLanguages.drop(3).joinToString(" · "))
                }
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
