package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PersonDetail
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.components.MoviePosterCardTV
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.PersonSessionSnapshot
import com.cinevault.tv.ui.components.ScreenSessionCache
import com.cinevault.tv.ui.components.cineShimmer
import com.cinevault.tv.ui.components.rememberCineShimmerPhase
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurfaceControl
import com.cinevault.tv.ui.theme.CineSurfaceControlFocused
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineSurfaceSubtle
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import kotlinx.coroutines.CancellationException
import java.util.Locale

private enum class PersonCreditTab(val label: String) {
    MOVIES("Movies"),
    SHOWS("TV Shows"),
    DIRECTING("Directing")
}

private val PersonPortraitFallback = CineSurfaceElevated
private val SkeletonSurface = CineSurfaceSubtle

private val PersonBackdropLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian,
        0.34f to CineObsidian,
        0.58f to CineObsidian.copy(alpha = 0.84f),
        1.0f to CineObsidian.copy(alpha = 0.72f)
    )
)

private val PersonBackdropVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to CineObsidian.copy(alpha = 0.55f),
        0.22f to Color.Transparent,
        0.78f to Color.Transparent,
        1.0f to CineObsidian.copy(alpha = 0.92f)
    )
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PersonScreen(
    personId: Int,
    onBack: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    isRouteActive: Boolean = true
) {
    BackHandler(enabled = isRouteActive, onBack = onBack)

    val context = LocalContext.current
    val app = CineVaultApplication.instance
    val tmdb = app.tmdbService
    val store = app.libraryStore
    val entries by store.entries.collectAsState()
    val continueWatching by store.continueWatching.collectAsState()
    val progressByKey = remember(continueWatching) {
        continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" }
    }

    val initialCache = remember(personId) { ScreenSessionCache.getPerson(personId) }
    var person by remember(personId) { mutableStateOf<PersonDetail?>(initialCache?.person) }
    var movieCredits by remember(personId) { mutableStateOf<List<MediaItem>>(initialCache?.movies.orEmpty()) }
    var showCredits by remember(personId) { mutableStateOf<List<MediaItem>>(initialCache?.shows.orEmpty()) }
    var directingCredits by remember(personId) { mutableStateOf<List<MediaItem>>(initialCache?.directing.orEmpty()) }
    var isLoading by remember(personId) { mutableStateOf(initialCache == null) }
    var errorMessage by remember(personId) { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var selectedTabName by rememberSaveable(personId) { mutableStateOf(PersonCreditTab.MOVIES.name) }
    val selectedTab = PersonCreditTab.entries.firstOrNull { it.name == selectedTabName } ?: PersonCreditTab.MOVIES
    var hasInitializedTab by rememberSaveable(personId) { mutableStateOf(false) }
    var lastScrolledTabName by rememberSaveable(personId) { mutableStateOf("") }
    var lastFocusedCreditKey by rememberSaveable(personId) { mutableStateOf<String?>(null) }
    var hasRequestedInitialFocus by remember(personId) { mutableStateOf(false) }
    var isTargetGridItemComposed by remember(personId, selectedTab) { mutableStateOf(false) }
    val focusGuard = remember(personId) { PendingFocusRestoreGuard(lastFocusedCreditKey) }

    val gridState = rememberLazyGridState()
    val targetGridFocusRequester = remember(personId) { FocusRequester() }
    val retryFocusRequester = remember(personId) { FocusRequester() }
    val tabFocusRequesters = remember(personId) {
        PersonCreditTab.entries.associateWith { FocusRequester() }
    }

    LaunchedEffect(errorMessage, isRouteActive) {
        if (errorMessage != null && isRouteActive) {
            requestFocusWithRetry(focusRequester = retryFocusRequester, maxAttempts = 12)
        }
    }

    LaunchedEffect(personId, reloadNonce) {
        val cached = if (reloadNonce == 0) ScreenSessionCache.getPerson(personId) else null
        if (cached != null) {
            person = cached.person
            movieCredits = cached.movies
            showCredits = cached.shows
            directingCredits = cached.directing
            if (!hasInitializedTab) {
                selectedTabName = when {
                    cached.person.knownForDepartment.equals("Directing", ignoreCase = true) &&
                        cached.directing.isNotEmpty() -> PersonCreditTab.DIRECTING
                    cached.movies.isNotEmpty() -> PersonCreditTab.MOVIES
                    cached.shows.isNotEmpty() -> PersonCreditTab.SHOWS
                    cached.directing.isNotEmpty() -> PersonCreditTab.DIRECTING
                    else -> PersonCreditTab.MOVIES
                }.name
                hasInitializedTab = true
            }
            errorMessage = null
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        errorMessage = null
        try {
            val bundle = tmdb.fetchPersonDetail(personId)
            person = bundle.person
            movieCredits = bundle.movies
            showCredits = bundle.shows
            directingCredits = bundle.directing
            ScreenSessionCache.putPerson(
                personId = personId,
                snapshot = PersonSessionSnapshot(
                    person = bundle.person,
                    movies = bundle.movies,
                    shows = bundle.shows,
                    directing = bundle.directing
                )
            )
            if (!hasInitializedTab) {
                selectedTabName = when {
                    bundle.person.knownForDepartment.equals("Directing", ignoreCase = true) &&
                        bundle.directing.isNotEmpty() -> PersonCreditTab.DIRECTING
                    bundle.movies.isNotEmpty() -> PersonCreditTab.MOVIES
                    bundle.shows.isNotEmpty() -> PersonCreditTab.SHOWS
                    bundle.directing.isNotEmpty() -> PersonCreditTab.DIRECTING
                    else -> PersonCreditTab.MOVIES
                }.name
                hasInitializedTab = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Failed to load filmography."
        }
        isLoading = false
    }

    val availableTabs = remember(movieCredits, showCredits, directingCredits) {
        buildList {
            if (movieCredits.isNotEmpty()) add(PersonCreditTab.MOVIES)
            if (showCredits.isNotEmpty()) add(PersonCreditTab.SHOWS)
            if (directingCredits.isNotEmpty()) add(PersonCreditTab.DIRECTING)
        }
    }

    val activeItems = remember(selectedTab, movieCredits, showCredits, directingCredits) {
        when (selectedTab) {
            PersonCreditTab.MOVIES -> movieCredits
            PersonCreditTab.SHOWS -> showCredits
            PersonCreditTab.DIRECTING -> directingCredits
        }
    }

    val liveFocusedCreditKey = remember(personId) { arrayOf(lastFocusedCreditKey) }
    DisposableEffect(personId) {
        onDispose {
            liveFocusedCreditKey[0]?.let { lastFocusedCreditKey = it }
        }
    }

    val targetCreditIndex = remember(activeItems, selectedTab, lastFocusedCreditKey) {
        val key = lastFocusedCreditKey
        if (key != null) {
            activeItems.indexOfFirst { "${selectedTab.name}_${it.mediaType ?: "m"}_${it.id}" == key }
                .takeIf { it >= 0 } ?: 0
        } else {
            0
        }
    }

    val activeTabRequester = tabFocusRequesters.getValue(
        if (selectedTab in availableTabs) selectedTab else (availableTabs.firstOrNull() ?: PersonCreditTab.MOVIES)
    )

    LaunchedEffect(selectedTab) {
        val tabChanged = lastScrolledTabName.isNotEmpty() && lastScrolledTabName != selectedTab.name
        lastScrolledTabName = selectedTab.name
        if (tabChanged && (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)) {
            gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(isRouteActive, isLoading, activeItems.size) {
        if (!isRouteActive) {
            hasRequestedInitialFocus = false
            return@LaunchedEffect
        }
        if (isLoading || hasRequestedInitialFocus) return@LaunchedEffect
        focusGuard.arm(lastFocusedCreditKey)
        if (activeItems.isNotEmpty()) {
            gridState.scrollIfNeededForFocus(targetCreditIndex)
            val ok = requestFocusWithRetry(
                focusRequester = targetGridFocusRequester,
                isStillValid = { isRouteActive }
            )
            if (ok) {
                hasRequestedInitialFocus = true
            }
        } else if (availableTabs.isNotEmpty()) {
            val ok = requestFocusWithRetry(
                focusRequester = activeTabRequester,
                maxAttempts = 8,
                isStillValid = { isRouteActive }
            )
            if (ok) {
                hasRequestedInitialFocus = true
            }
        }
        focusGuard.markRestored()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CineObsidian)
    ) {
        val hPad = (maxWidth * 0.045f).coerceIn(24.dp, 60.dp)
        val vPad = (maxHeight * 0.05f).coerceIn(18.dp, 44.dp)
        val leftRailWidth = (maxWidth * 0.27f).coerceIn(200.dp, 340.dp)
        val paneGap = (maxWidth * 0.042f).coerceIn(20.dp, 52.dp)
        val columns = when {
            maxWidth < 760.dp -> 3
            maxWidth >= 1240.dp -> 5
            else -> 4
        }
        val rightPaneWidth = (maxWidth - hPad * 2 - leftRailWidth - paneGap).coerceAtLeast(320.dp)
        val cardWidth = ((rightPaneWidth - 14.dp * (columns - 1)) / columns).coerceIn(104.dp, 190.dp)

        when {
            isLoading -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(paneGap),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = hPad, vertical = vPad)
                ) {
                    val personShimmerPhase = rememberCineShimmerPhase()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.width(leftRailWidth)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(108.dp)
                                .aspectRatio(3f / 4f)
                                .clip(RoundedCornerShape(8.dp))
                                .cineShimmer(
                                    phaseProvider = { personShimmerPhase.value },
                                    baseColor = SkeletonSurface,
                                    highlightColor = CineSurfaceHover
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(22.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .cineShimmer(
                                    phaseProvider = { personShimmerPhase.value },
                                    baseColor = SkeletonSurface,
                                    highlightColor = CineSurfaceHover
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .cineShimmer(
                                    phaseProvider = { personShimmerPhase.value },
                                    baseColor = SkeletonSurface,
                                    highlightColor = CineSurfaceHover
                                )
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (it == 2) 0.65f else 0.92f)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .cineShimmer(
                                        phaseProvider = { personShimmerPhase.value },
                                        baseColor = SkeletonSurface,
                                        highlightColor = CineSurfaceHover
                                    )
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        repeat(2) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                repeat(columns) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(2f / 3f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .cineShimmer(
                                                phaseProvider = { personShimmerPhase.value },
                                                baseColor = SkeletonSurface,
                                                highlightColor = CineSurfaceHover
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            errorMessage != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = "Unable to load profile",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = errorMessage.orEmpty(),
                        color = CineTextSecondary,
                        fontSize = 13.5.sp
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        CineTVButton(text = "Back", onClick = onBack)
                        CineTVButton(
                            text = "Retry",
                            isPrimary = true,
                            onClick = { reloadNonce++ },
                            modifier = Modifier.focusRequester(retryFocusRequester)
                        )
                    }
                }
            }

            person != null -> {
                val p = person!!
                val initials = remember(p.name) {
                    val parts = p.name.trim().split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
                    when {
                        parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.US)
                        else -> parts.firstOrNull()?.take(2)?.uppercase(Locale.US) ?: "?"
                    }
                }
                val photoRequest = remember(p.photoURL) {
                    p.photoURL?.let { url ->
                        ImageRequest.Builder(context)
                            .data(url)
                            .crossfade(false)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .size(260, 346)
                            .scale(Scale.FILL)
                            .build()
                    }
                }
                val metaLine = remember(p.knownForDepartment, p.birthday, p.placeOfBirth) {
                    buildList {
                        p.knownForDepartment?.takeIf { it.isNotBlank() }?.let(::add)
                        p.birthday?.takeIf { it.length >= 4 }?.let { add("Born ${it.substring(0, 4)}") }
                        p.placeOfBirth?.takeIf { it.isNotBlank() }?.let(::add)
                    }.joinToString(" · ")
                }

                val ambientBackdropUrl = remember(activeItems, movieCredits, showCredits, directingCredits) {
                    activeItems.firstOrNull { !it.backdropURL.isNullOrBlank() }?.backdropURL
                        ?: (movieCredits + showCredits + directingCredits)
                            .firstOrNull { !it.backdropURL.isNullOrBlank() }?.backdropURL
                }
                val ambientBackdropRequest = remember(ambientBackdropUrl) {
                    ambientBackdropUrl?.let { url ->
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

                if (ambientBackdropRequest != null) {
                    val bgPainter = rememberAsyncImagePainter(model = ambientBackdropRequest)
                    if (bgPainter.state !is AsyncImagePainter.State.Error) {
                        Image(
                            painter = bgPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            alpha = 0.26f,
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
                        .background(PersonBackdropLeftScrim)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PersonBackdropVerticalScrim)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(paneGap),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = hPad)
                ) {
                    // Left Rail: rounded portrait, clean bio, Movies / TV Shows / Directing tab rail
                    Column(
                        modifier = Modifier
                            .width(leftRailWidth)
                            .fillMaxHeight()
                            .padding(top = vPad, bottom = vPad)
                    ) {
                        val portraitShape = RoundedCornerShape(8.dp)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(108.dp)
                                .aspectRatio(3f / 4f)
                                .clip(portraitShape)
                                .background(PersonPortraitFallback)
                                .border(1.dp, Color.White.copy(alpha = 0.12f), portraitShape)
                        ) {
                            if (photoRequest != null) {
                                val painter = rememberAsyncImagePainter(model = photoRequest)
                                if (painter.state is AsyncImagePainter.State.Error) {
                                    Text(
                                        text = initials,
                                        color = Color.White.copy(alpha = 0.36f),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Image(
                                        painter = painter,
                                        contentDescription = p.name,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Text(
                                    text = initials,
                                    color = Color.White.copy(alpha = 0.36f),
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = p.name,
                            color = Color.White,
                            fontSize = 26.sp,
                            lineHeight = 31.sp,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 16.dp)
                        )

                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 5.dp)
                            )
                        }

                        if (!p.biography.isNullOrBlank()) {
                            Text(
                                text = p.biography.trim(),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                        }

                        if (availableTabs.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 26.dp)
                                    .focusRestorer()
                            ) {
                                availableTabs.forEachIndexed { index, tab ->
                                    val count = when (tab) {
                                        PersonCreditTab.MOVIES -> movieCredits.size
                                        PersonCreditTab.SHOWS -> showCredits.size
                                        PersonCreditTab.DIRECTING -> directingCredits.size
                                    }
                                    val isSelected = tab == selectedTab
                                    PersonRailTabRow(
                                        label = tab.label,
                                        countText = count.toString(),
                                        isSelected = isSelected,
                                        onFocused = {
                                            if (!focusGuard.isRestoring && selectedTab != tab) {
                                                selectedTabName = tab.name
                                            }
                                        },
                                        onClick = {
                                            focusGuard.markRestored()
                                            if (selectedTab != tab) {
                                                selectedTabName = tab.name
                                            }
                                            if (isTargetGridItemComposed) {
                                                runCatching { targetGridFocusRequester.requestFocus() }
                                            }
                                        },
                                        modifier = Modifier
                                            .focusRequester(tabFocusRequesters.getValue(tab))
                                            .focusProperties {
                                                if (index == 0) up = FocusRequester.Cancel
                                                if (index == availableTabs.lastIndex) down = FocusRequester.Cancel
                                                left = FocusRequester.Cancel
                                                right = when {
                                                    isTargetGridItemComposed -> targetGridFocusRequester
                                                    activeItems.isNotEmpty() -> FocusRequester.Default
                                                    else -> FocusRequester.Cancel
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }

                    // Right Pane: clean 4-column poster grid
                    if (activeItems.isNotEmpty()) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(top = vPad, bottom = vPad + 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusRestorer()
                        ) {
                            itemsIndexed(
                                items = activeItems,
                                key = { _, credit -> "${selectedTab.name}_${credit.mediaType ?: "m"}_${credit.id}" },
                                contentType = { _, _ -> "person_credit_card" }
                            ) { index, credit ->
                                val creditKey = "${selectedTab.name}_${credit.mediaType ?: "m"}_${credit.id}"
                                val typeKey = if (credit.resolvedMediaType == MediaType.TV) "tv" else "movie"
                                val isFirstCol = index % columns == 0
                                val isLastCol = index % columns == columns - 1 || index == activeItems.lastIndex
                                val isFirstRow = index < columns

                                if (index == targetCreditIndex) {
                                    DisposableEffect(targetCreditIndex) {
                                        isTargetGridItemComposed = true
                                        onDispose { isTargetGridItemComposed = false }
                                    }
                                }

                                MoviePosterCardTV(
                                    item = credit,
                                    cardKey = "person_${personId}_${selectedTab.name}_${typeKey}_${credit.id}",
                                    cardWidth = cardWidth,
                                    focusRequester = if (index == targetCreditIndex) targetGridFocusRequester else null,
                                    surfaceModifier = Modifier
                                        .onFocusChanged {
                                            if (it.hasFocus && focusGuard.shouldRecordFocus(creditKey)) {
                                                liveFocusedCreditKey[0] = creditKey
                                            }
                                        }
                                        .focusProperties {
                                            if (isFirstCol) left = activeTabRequester
                                            if (isLastCol) right = FocusRequester.Cancel
                                            if (isFirstRow) up = FocusRequester.Cancel
                                        },
                                    libraryEntry = entries["$typeKey:${credit.id}"],
                                    progressItem = progressByKey["$typeKey:${credit.id}"],
                                    onClick = {
                                        liveFocusedCreditKey[0] = creditKey
                                        lastFocusedCreditKey = creditKey
                                        focusGuard.markRestored()
                                        onOpenDetail(credit)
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
                                text = "No ${selectedTab.label.lowercase(Locale.US)} credits found.",
                                color = CineTextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonRailTabRow(
    label: String,
    countText: String,
    isSelected: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val bgColor = when {
        isFocused -> CineSurfaceControlFocused.copy(alpha = 0.92f)
        isSelected -> CineSurfaceControl.copy(alpha = 0.85f)
        else -> Color.Transparent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = shape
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
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(
            text = label,
            color = if (isSelected || isFocused) Color.White else Color.White.copy(alpha = 0.70f),
            fontSize = 15.sp,
            fontWeight = if (isSelected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        Text(
            text = countText,
            color = if (isSelected || isFocused) Color.White.copy(alpha = 0.84f) else Color.White.copy(alpha = 0.46f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
