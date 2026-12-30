package com.cinevault.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.LastPlayedStreamRecord
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.network.FailedAddonInfo
import com.cinevault.tv.player.LastPlayedStreamMatcher
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.ui.components.CineFilterDropdown
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineSeasonDropdown
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineErrorBorder
import com.cinevault.tv.ui.theme.CineErrorContainer
import com.cinevault.tv.ui.theme.CineErrorSoft
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineInfo
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineSuccess
import com.cinevault.tv.ui.theme.CineSuccessSoft
import com.cinevault.tv.ui.theme.CineTextBody
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.CineWarningBorder
import com.cinevault.tv.ui.theme.CineWarningContainer
import com.cinevault.tv.ui.theme.CineWarningSoft

@kotlin.OptIn(ExperimentalComposeUiApi::class)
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
    val targetEpisodeFocus = remember { FocusRequester() }
    var hasAppliedInitialFocus by remember { mutableStateOf(false) }
    val playingIndex = remember(episodes, currentSeason, currentEpisode) {
        episodes.indexOfFirst { it.seasonNumber == currentSeason && it.episodeNumber == currentEpisode }
    }
    val initialEpisodeIndex = if (playingIndex >= 0) playingIndex else if (episodes.isNotEmpty()) 0 else -1

    LaunchedEffect(browsingSeason, episodes.size, isLoading) {
        if (isLoading || hasAppliedInitialFocus) return@LaunchedEffect
        if (initialEpisodeIndex >= 0) {
            listState.scrollToItem(initialEpisodeIndex)
            val focused = requestFocusWithRetry(focusRequester = targetEpisodeFocus, maxAttempts = 10)
            if (focused) {
                hasAppliedInitialFocus = true
            } else if (requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)) {
                hasAppliedInitialFocus = true
            }
        } else if (requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)) {
            hasAppliedInitialFocus = true
        }
    }

    BackHandler {
        onDismiss()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.24f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(top = 14.dp, bottom = 14.dp, end = 16.dp)
    ) {
        val isCompact = maxWidth < 800.dp || maxHeight <= 500.dp
        val drawerWidth = (maxWidth * 0.44f).coerceIn(280.dp, 480.dp)
        val drawerPad = if (isCompact) 16.dp else 22.dp
        Box(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .focusGroup()
                .clip(GlassDrawerShape)
                .background(GlassDrawerBackground)
                .border(1.dp, GlassDrawerBorderBrush, GlassDrawerShape)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GlassDrawerSpecularRim)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = drawerPad, vertical = if (isCompact) 18.dp else 22.dp)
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
                    glowColor = Color.Transparent,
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
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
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
                                modifier = if (idx == initialEpisodeIndex) Modifier.focusRequester(targetEpisodeFocus) else Modifier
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
        containerColor = if (isPlayingNow) CineAccentRed.copy(alpha = 0.16f) else GlassRowResting,
        focusedContainerColor = if (isPlayingNow) CineAccentRed.copy(alpha = 0.28f) else GlassRowFocused,
        borderWidth = borderWidth,
        borderColor = borderColor,
        glowColor = Color.Transparent,
        focusedScale = 1.015f,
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
                            color = CineOnAccent,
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

internal enum class SourceDrawerSort(val label: String, val shortLabel: String) {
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

internal data class SourceDrawerFilterSelection(
    val resolution: String = "All",
    val audio: String = "All",
    val source: String = "All",
    val sort: SourceDrawerSort = SourceDrawerSort.DEFAULT
)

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

private val SOURCE_ROW_SHAPE = RoundedCornerShape(8.dp)
private val SOURCE_BADGE_SHAPE = RoundedCornerShape(4.dp)
private val SOURCE_AUDIO_PRIORITY_SET = SOURCE_AUDIO_PRIORITY_ORDER.toHashSet()
private val SOURCE_RES_ORDER = listOf("4K", "1080p", "720p", "480p")

private data class SourceDrawerFilterCounts(
    val resCounts: Map<String, Int>,
    val audioCounts: Map<String, Int>,
    val sourceCounts: Map<String, Int>,
    val matched: List<ParsedStream>
)

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun SourcesDrawerDialog(
    title: String,
    sources: List<ParsedStream>,
    activeSourceUrl: String,
    activeSourceId: String? = null,
    lastPlayedRecord: LastPlayedStreamRecord? = null,
    filterSelection: SourceDrawerFilterSelection = SourceDrawerFilterSelection(),
    onFilterSelectionChange: (SourceDrawerFilterSelection) -> Unit = {},
    isLoading: Boolean,
    pendingAddonCount: Int = 0,
    failedAddons: List<FailedAddonInfo> = emptyList(),
    excludedBySettingsCount: Int = 0,
    bypassSourceFilters: Boolean = false,
    onShowAllSources: (() -> Unit)? = null,
    onRetryFailedAddons: (() -> Unit)? = null,
    onSelectSource: (ParsedStream) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    val doneFocus = remember { FocusRequester() }
    val activeFocus = remember { FocusRequester() }
    val firstSourceFocus = remember { FocusRequester() }
    var hasAppliedInitialFocus by remember { mutableStateOf(false) }
    var pendingRefocusToList by remember { mutableStateOf(false) }

    val selectedRes = filterSelection.resolution
    val selectedAudio = filterSelection.audio
    val selectedSource = filterSelection.source
    val selectedSort = filterSelection.sort
    var lastAppliedFilterSelection by remember { mutableStateOf(filterSelection) }
    var lastBypassSourceFilters by remember { mutableStateOf(bypassSourceFilters) }

    // Single O(N) pass over pre-parsed metadata (zero regexes on UI thread)
    val (resOptions, audioOptions, sourceOptions) = remember(sources) {
        val presentRes = HashSet<String>(8)
        val presentAudio = HashSet<String>(16)
        val presentSources = LinkedHashSet<String>(8)
        for (i in 0 until sources.size) {
            val stream = sources[i]
            stream.resolution?.let { presentRes.add(it) }
            val tags = stream.audioTags
            for (j in 0 until tags.size) {
                presentAudio.add(tags[j])
            }
            presentSources.add(SourceFilterEngine.extractSourceName(stream))
        }
        val availRes = SOURCE_RES_ORDER.filter { it in presentRes }
        val rOpts = listOf("All") + if (availRes.isNotEmpty()) availRes else SOURCE_RES_ORDER
        val prioritized = SOURCE_AUDIO_PRIORITY_ORDER.filter { it in presentAudio }
        val extras = presentAudio.filter { it !in SOURCE_AUDIO_PRIORITY_SET }.sorted()
        val availLang = prioritized + extras
        val aOpts = listOf("All") + if (availLang.isNotEmpty()) availLang else listOf("Hindi", "Multi", "Dual Audio", "English")
        val sOpts = listOf("All") + presentSources.toList()
        Triple(rOpts, aOpts, sOpts)
    }
    LaunchedEffect(sourceOptions, isLoading, selectedSource) {
        if (!isLoading && sources.isNotEmpty() && selectedSource != "All" && selectedSource !in sourceOptions) {
            onFilterSelectionChange(filterSelection.copy(source = "All"))
        }
    }
    val sortOptions = remember { SourceDrawerSort.entries.map { it.label } }

    // Single O(N) pass computes cross-filter counts and matching streams together
    val filterState = remember(sources, selectedRes, selectedAudio, selectedSource) {
        val rCounts = HashMap<String, Int>(8)
        val aCounts = HashMap<String, Int>(24)
        val sCounts = HashMap<String, Int>(16)
        val matched = ArrayList<ParsedStream>(sources.size)
        var rTotal = 0
        var aTotal = 0
        var sTotal = 0
        val allRes = selectedRes == "All"
        val allAudio = selectedAudio == "All"
        val allSource = selectedSource == "All"
        for (i in 0 until sources.size) {
            val stream = sources[i]
            val srcName = SourceFilterEngine.extractSourceName(stream)
            val resMatch = allRes || stream.resolution == selectedRes
            val sourceMatch = allSource || srcName == selectedSource
            val tags = stream.audioTags
            var audioMatch = allAudio
            if (!allAudio) {
                for (j in 0 until tags.size) {
                    if (tags[j].equals(selectedAudio, ignoreCase = true)) {
                        audioMatch = true
                        break
                    }
                }
            }
            if (audioMatch && sourceMatch) {
                rTotal++
                stream.resolution?.let { r -> rCounts[r] = (rCounts[r] ?: 0) + 1 }
            }
            if (resMatch && sourceMatch) {
                aTotal++
                for (j in 0 until tags.size) {
                    val tag = tags[j]
                    aCounts[tag] = (aCounts[tag] ?: 0) + 1
                }
            }
            if (resMatch && audioMatch) {
                sTotal++
                sCounts[srcName] = (sCounts[srcName] ?: 0) + 1
            }
            if (resMatch && audioMatch && sourceMatch) {
                matched.add(stream)
            }
        }
        rCounts["All"] = rTotal
        aCounts["All"] = aTotal
        sCounts["All"] = sTotal
        SourceDrawerFilterCounts(
            resCounts = rCounts,
            audioCounts = aCounts,
            sourceCounts = sCounts,
            matched = matched
        )
    }
    val resCountMap = filterState.resCounts
    val audioCountMap = filterState.audioCounts
    val sourceCountMap = filterState.sourceCounts
    val matchedSources = filterState.matched

    // Always sort strictly by the active sort option using resolved byte sizes so smaller streams never stay pinned above larger ones.
    val displayedSources = remember(matchedSources, selectedSort) {
        when (selectedSort) {
            SourceDrawerSort.DEFAULT -> matchedSources
            SourceDrawerSort.QUALITY_HIGH_TO_LOW -> matchedSources.sortedWith(
                compareBy<ParsedStream> { SourceFilterEngine.resolutionRank(it) }
                    .thenByDescending { SourceFilterEngine.parseSizeBytes(it) }
            )
            SourceDrawerSort.QUALITY_LOW_TO_HIGH -> matchedSources.sortedWith(
                compareBy<ParsedStream> {
                    when (it.resolution) {
                        "480p" -> 0
                        "720p" -> 1
                        "1080p" -> 2
                        "4K" -> 3
                        else -> 4
                    }
                }.thenBy {
                    val b = SourceFilterEngine.parseSizeBytes(it)
                    if (b > 0L) b else Long.MAX_VALUE
                }
            )
            SourceDrawerSort.SIZE_LARGEST -> matchedSources.sortedWith(
                compareByDescending<ParsedStream> { SourceFilterEngine.parseSizeBytes(it) }
                    .thenBy { SourceFilterEngine.resolutionRank(it) }
            )
            SourceDrawerSort.SIZE_SMALLEST -> matchedSources.sortedWith(
                compareBy<ParsedStream> { if (SourceFilterEngine.parseSizeBytes(it) > 0L) 0 else 1 }
                    .thenBy { SourceFilterEngine.parseSizeBytes(it) }
                    .thenBy { SourceFilterEngine.resolutionRank(it) }
            )
        }
    }

    // Scroll back to the top whenever the user explicitly changes a filter, sort option, or Show all.
    LaunchedEffect(filterSelection, bypassSourceFilters) {
        val changed = filterSelection != lastAppliedFilterSelection || bypassSourceFilters != lastBypassSourceFilters
        if (changed) {
            lastAppliedFilterSelection = filterSelection
            lastBypassSourceFilters = bypassSourceFilters
            if (hasAppliedInitialFocus && displayedSources.isNotEmpty()) {
                listState.scrollToItem(0)
            }
        }
    }

    val activeIndex = remember(displayedSources, activeSourceId, activeSourceUrl) {
        val normalizedActive = activeSourceUrl.trim()
        val byIdAndUrl = if (!activeSourceId.isNullOrBlank()) {
            displayedSources.indexOfFirst {
                it.id == activeSourceId && it.url?.trim() == normalizedActive
            }
        } else {
            -1
        }
        if (byIdAndUrl >= 0) {
            byIdAndUrl
        } else {
            displayedSources.indexOfFirst { it.url?.trim() == normalizedActive }
        }
    }
    val lastPlayedIndex = remember(displayedSources, lastPlayedRecord) {
        LastPlayedStreamMatcher.findMatchingStreamIndex(displayedSources, lastPlayedRecord)
    }
    val initialSourceIndex = if (activeIndex >= 0) activeIndex else if (lastPlayedIndex >= 0) lastPlayedIndex else if (displayedSources.isNotEmpty()) 0 else -1
    val hasActiveFilter = selectedRes != "All" ||
        selectedAudio != "All" ||
        selectedSource != "All" ||
        selectedSort != SourceDrawerSort.DEFAULT

    LaunchedEffect(isLoading, displayedSources.size, activeIndex) {
        if (hasAppliedInitialFocus) return@LaunchedEffect
        if (displayedSources.isNotEmpty() && initialSourceIndex >= 0) {
            listState.scrollToItem(initialSourceIndex)
            withFrameNanos { }
            withFrameNanos { }
            val focused = requestFocusWithRetry(focusRequester = activeFocus, maxAttempts = 14)
            if (focused) {
                hasAppliedInitialFocus = true
            } else if (requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)) {
                hasAppliedInitialFocus = true
            }
        } else if (!isLoading) {
            if (requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)) {
                hasAppliedInitialFocus = true
            }
        }
    }

    LaunchedEffect(pendingRefocusToList, displayedSources.size, isLoading) {
        if (!pendingRefocusToList) return@LaunchedEffect
        if (displayedSources.isNotEmpty()) {
            listState.scrollToItem(0)
            withFrameNanos { }
            withFrameNanos { }
            val focused = requestFocusWithRetry(focusRequester = firstSourceFocus, maxAttempts = 12)
            if (!focused) {
                requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)
            }
            pendingRefocusToList = false
        } else if (!isLoading) {
            requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)
            pendingRefocusToList = false
        } else {
            // Keep D-pad focus usable while add-ons finish reloading; re-triggered once sources arrive.
            requestFocusWithRetry(focusRequester = doneFocus, maxAttempts = 6)
        }
    }

    BackHandler {
        onDismiss()
    }

    BoxWithConstraints(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.24f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .padding(top = 14.dp, bottom = 14.dp, end = 16.dp)
    ) {
        val isCompact = maxWidth < 800.dp || maxHeight <= 500.dp
        val drawerWidth = (maxWidth * 0.50f).coerceIn(320.dp, 540.dp)
        val drawerPad = if (isCompact) 16.dp else 22.dp
        val fitFiltersSingleRow = drawerWidth >= 340.dp
        Box(
            modifier = Modifier
                .width(drawerWidth)
                .fillMaxHeight()
                .focusGroup()
                .clip(GlassDrawerShape)
                .background(GlassDrawerBackground)
                .border(1.dp, GlassDrawerBorderBrush, GlassDrawerShape)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GlassDrawerSpecularRim)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = drawerPad, vertical = if (isCompact) 18.dp else 22.dp)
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
                            isLoading && sources.isEmpty() && pendingAddonCount > 0 ->
                                "Finding streams · $pendingAddonCount add-on${if (pendingAddonCount == 1) "" else "s"} loading"
                            isLoading && sources.isEmpty() -> "Finding streams…"
                            isLoading && pendingAddonCount > 0 ->
                                "$title · ${sources.size} stream${if (sources.size == 1) "" else "s"} · $pendingAddonCount add-on${if (pendingAddonCount == 1) "" else "s"} loading"
                            selectedRes != "All" || selectedAudio != "All" || selectedSource != "All" ->
                                "$title · ${displayedSources.size} of ${sources.size} stream${if (sources.size == 1) "" else "s"}"
                            else ->
                                "$title · ${sources.size} stream${if (sources.size == 1) "" else "s"}"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = CineSuccess,
                                    strokeWidth = 1.5.dp,
                                    modifier = Modifier.size(11.dp)
                                )
                            } else if (sources.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = CineSuccess,
                                    modifier = Modifier.size(13.dp)
                                )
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
                }

                CineTVButton(
                    text = "Done",
                    isPrimary = true,
                    glowColor = Color.Transparent,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(doneFocus)
                )
            }

            if (sources.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                if (fitFiltersSingleRow) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup()
                    ) {
                        CineFilterDropdown(
                            label = "Source",
                            selectedOption = selectedSource,
                            options = sourceOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(source = it)) },
                            isFiltered = selectedSource != "All",
                            compact = true,
                            optionBadge = { option -> (sourceCountMap[option] ?: 0).toString() },
                            modifier = Modifier.weight(1f),
                            triggerModifier = Modifier.fillMaxWidth()
                        )
                        CineFilterDropdown(
                            label = "Audio",
                            selectedOption = selectedAudio,
                            options = audioOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(audio = it)) },
                            isFiltered = selectedAudio != "All",
                            compact = true,
                            optionBadge = { option -> (audioCountMap[option] ?: 0).toString() },
                            modifier = Modifier.weight(1f),
                            triggerModifier = Modifier.fillMaxWidth()
                        )
                        CineFilterDropdown(
                            label = "Quality",
                            selectedOption = selectedRes,
                            options = resOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(resolution = it)) },
                            isFiltered = selectedRes != "All",
                            compact = true,
                            optionBadge = { option -> (resCountMap[option] ?: 0).toString() },
                            modifier = Modifier.weight(1f),
                            triggerModifier = Modifier.fillMaxWidth()
                        )
                        CineFilterDropdown(
                            label = "Sort",
                            selectedOption = selectedSort.label,
                            selectedDisplayText = selectedSort.shortLabel,
                            options = sortOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(sort = SourceDrawerSort.fromLabel(it))) },
                            isFiltered = selectedSort != SourceDrawerSort.DEFAULT,
                            compact = true,
                            modifier = Modifier.weight(1f),
                            triggerModifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup()
                    ) {
                        CineFilterDropdown(
                            label = "Source",
                            selectedOption = selectedSource,
                            options = sourceOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(source = it)) },
                            isFiltered = selectedSource != "All",
                            optionBadge = { option -> (sourceCountMap[option] ?: 0).toString() }
                        )
                        CineFilterDropdown(
                            label = "Audio",
                            selectedOption = selectedAudio,
                            options = audioOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(audio = it)) },
                            isFiltered = selectedAudio != "All",
                            optionBadge = { option -> (audioCountMap[option] ?: 0).toString() }
                        )
                        CineFilterDropdown(
                            label = "Quality",
                            selectedOption = selectedRes,
                            options = resOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(resolution = it)) },
                            isFiltered = selectedRes != "All",
                            optionBadge = { option -> (resCountMap[option] ?: 0).toString() }
                        )
                        CineFilterDropdown(
                            label = "Sort",
                            selectedOption = selectedSort.label,
                            selectedDisplayText = selectedSort.shortLabel,
                            options = sortOptions,
                            onSelectOption = { onFilterSelectionChange(filterSelection.copy(sort = SourceDrawerSort.fromLabel(it))) },
                            isFiltered = selectedSort != SourceDrawerSort.DEFAULT
                        )
                    }
                }
            }

            if (excludedBySettingsCount > 0 && !bypassSourceFilters && onShowAllSources != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CineWarningContainer)
                        .border(1.dp, CineWarningBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "$excludedBySettingsCount source${if (excludedBySettingsCount == 1) "" else "s"} hidden by filters",
                        color = CineWarningSoft,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    CineTVButton(
                        text = "Show all",
                        isPrimary = false,
                        glowColor = Color.Transparent,
                        onClick = {
                            pendingRefocusToList = true
                            onShowAllSources()
                        }
                    )
                }
            }

            if (failedAddons.isNotEmpty() && onRetryFailedAddons != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CineErrorContainer)
                        .border(1.dp, CineErrorBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${failedAddons.size} add-on${if (failedAddons.size == 1) "" else "s"} failed: ${failedAddons.joinToString(", ") { it.addonName }}",
                        color = CineErrorSoft,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    CineTVButton(
                        text = "Retry",
                        isPrimary = false,
                        glowColor = Color.Transparent,
                        onClick = {
                            pendingRefocusToList = true
                            onRetryFailedAddons()
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when {
                isLoading && sources.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                        if (pendingAddonCount > 0) {
                            Text(
                                text = "$pendingAddonCount add-on${if (pendingAddonCount == 1) "" else "s"} loading…",
                                color = CineTextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                displayedSources.isEmpty() && isLoading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = if (pendingAddonCount > 0) {
                                "Waiting for $pendingAddonCount more add-on${if (pendingAddonCount == 1) "" else "s"}…"
                            } else {
                                "Finding matching streams…"
                            },
                            color = CineTextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                displayedSources.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Text(
                            text = if (sources.isNotEmpty() && hasActiveFilter) {
                                "No streams match the selected Source, Audio, or Quality filter."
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
                                glowColor = Color.Transparent,
                                onClick = {
                                    pendingRefocusToList = true
                                    onFilterSelectionChange(SourceDrawerFilterSelection())
                                }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        itemsIndexed(
                            items = displayedSources,
                            key = { _, stream -> stream.id },
                            contentType = { _, _ -> "drawer_source" }
                        ) { idx, stream ->
                            val isActive = if (activeIndex >= 0) {
                                idx == activeIndex
                            } else {
                                stream.url?.trim() == activeSourceUrl.trim()
                            }
                            val isLastPlayed = idx == lastPlayedIndex && !isActive
                            val itemFocusMod = when {
                                idx == 0 && idx == initialSourceIndex -> Modifier
                                    .focusRequester(firstSourceFocus)
                                    .focusRequester(activeFocus)
                                idx == 0 -> Modifier.focusRequester(firstSourceFocus)
                                idx == initialSourceIndex -> Modifier.focusRequester(activeFocus)
                                else -> Modifier
                            }
                            SourceDrawerRowItem(
                                stream = stream,
                                isPlayingNow = isActive,
                                isLastPlayed = isLastPlayed,
                                onSelect = onSelectSource,
                                modifier = itemFocusMod
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

private data class SourceSmallTag(
    val text: String,
    val accent: Color? = null
)

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceDrawerRowItem(
    stream: ParsedStream,
    isPlayingNow: Boolean,
    isLastPlayed: Boolean = false,
    onSelect: (ParsedStream) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val displayAddon = remember(stream.id) {
        stream.addonName.trim()
    }

    val displayFileName = remember(stream.id) {
        stream.fileName?.trim()?.takeIf { it.isNotBlank() }
            ?: stream.subtitle
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() && !it.equals(displayAddon, ignoreCase = true) }
            ?: ""
    }

    val detailTags = remember(stream.id) {
        buildList {
            stream.sizeLabel?.takeIf { it.isNotBlank() }?.let {
                add(SourceSmallTag(text = it))
            }
            val formatLabel = stream.containerFormat?.takeIf { it.isNotBlank() }
                ?: SourceFilterEngine.extractContainerFormat(
                    url = stream.url,
                    fileName = stream.fileName,
                    title = stream.title,
                    subtitle = stream.subtitle
                )
            formatLabel?.let {
                add(SourceSmallTag(text = it))
            }
            stream.releaseType?.takeIf { it.isNotBlank() }?.let { rel ->
                val accent = when (rel) {
                    "Remux", "BluRay" -> CineSuccessSoft
                    "CAM" -> CineWarningSoft
                    else -> null
                }
                add(SourceSmallTag(text = rel, accent = accent))
            }
            stream.codec?.takeIf { it.isNotBlank() }?.let {
                add(SourceSmallTag(text = it))
            }
            for (i in 0 until stream.videoFormatTags.size) {
                val fmtTag = stream.videoFormatTags[i]
                add(SourceSmallTag(text = fmtTag, accent = if (fmtTag == "DV") CineGold else CineInfo))
            }
            stream.audioFormat?.takeIf { it.isNotBlank() }?.let {
                add(SourceSmallTag(text = it))
            }
            val langs = stream.audioTags
            val maxLangs = minOf(langs.size, 3)
            for (i in 0 until maxLangs) {
                add(SourceSmallTag(text = langs[i]))
            }
            if (langs.size > maxLangs) {
                add(SourceSmallTag(text = "+${langs.size - maxLangs}"))
            }
        }
    }

    val containerColor = when {
        isFocused && isPlayingNow -> CineAccentRed.copy(alpha = 0.28f)
        isFocused -> GlassRowFocused
        isPlayingNow -> CineAccentRed.copy(alpha = 0.16f)
        isLastPlayed -> CineGold.copy(alpha = 0.10f)
        else -> GlassRowResting
    }
    val borderColor = when {
        isFocused -> Color.White
        isPlayingNow -> CineAccentRed.copy(alpha = 0.85f)
        isLastPlayed -> CineGold.copy(alpha = 0.55f)
        else -> GlassRowBorder
    }
    val borderWidth = if (isFocused) 1.5.dp else if (isPlayingNow || isLastPlayed) 1.25.dp else 1.dp

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(SOURCE_ROW_SHAPE)
            .background(containerColor)
            .border(borderWidth, borderColor, SOURCE_ROW_SHAPE)
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onSelect(stream) }
            )
            .padding(horizontal = 13.dp, vertical = 10.dp)
    ) {
        if (isPlayingNow || isLastPlayed || stream.resolution != null || displayAddon.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isPlayingNow) {
                    Text(
                        text = "PLAYING",
                        color = CineOnAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(SOURCE_BADGE_SHAPE)
                            .background(CineAccentRed)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                } else if (isLastPlayed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(SOURCE_BADGE_SHAPE)
                            .background(CineGold.copy(alpha = 0.22f))
                            .border(0.75.dp, CineGold.copy(alpha = 0.72f), SOURCE_BADGE_SHAPE)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = CineGold,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "LAST PLAYED",
                            color = CineGold,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                stream.resolution?.let { res ->
                    Text(
                        text = res,
                        color = CineObsidian,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(SOURCE_BADGE_SHAPE)
                            .background(Color.White)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                if (displayAddon.isNotEmpty()) {
                    Text(
                        text = displayAddon,
                        color = if (isFocused) Color.White else CineTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (displayFileName.isNotEmpty()) {
            Text(
                text = displayFileName,
                color = Color.White,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = if (isPlayingNow || isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (detailTags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (i in 0 until detailTags.size) {
                    val tag = detailTags[i]
                    val accent = tag.accent
                    val textColor = accent ?: if (isFocused) Color.White else CineTextBody
                    val bgColor = accent?.copy(alpha = 0.14f) ?: Color.White.copy(alpha = 0.08f)
                    val tagBorder = accent?.copy(alpha = 0.55f) ?: Color.White.copy(alpha = 0.18f)
                    Text(
                        text = tag.text,
                        color = textColor,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (accent != null) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(SOURCE_BADGE_SHAPE)
                            .background(bgColor)
                            .border(0.75.dp, tagBorder, SOURCE_BADGE_SHAPE)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
