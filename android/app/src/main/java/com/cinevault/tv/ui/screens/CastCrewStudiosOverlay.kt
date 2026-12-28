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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.cinevault.tv.model.CastMember
import com.cinevault.tv.model.CrewMember
import com.cinevault.tv.model.ProductionCompany
import com.cinevault.tv.ui.components.PendingFocusRestoreGuard
import com.cinevault.tv.ui.components.requestFocusWithRetry
import com.cinevault.tv.ui.components.scrollIfNeededForFocus
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineLogoPlate
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceControl
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import kotlinx.coroutines.delay

private val CreditsLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black,
        0.34f to Color.Black,
        0.54f to Color.Black.copy(alpha = 0.80f),
        1.0f to Color.Black.copy(alpha = 0.72f)
    )
)

private val CreditsTopBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.55f),
        0.16f to Color.Transparent,
        0.84f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.85f)
    )
)

private val CreditsPersonBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.48f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.90f)
    )
)

private val CREDITS_CARD_SHAPE = RoundedCornerShape(8.dp)
private val CREDITS_TAB_SHAPE = RoundedCornerShape(6.dp)

private enum class CreditsOverlayTab {
    CAST,
    DIRECTOR_CREW,
    STUDIOS
}

internal data class DetailPersonEntry(
    val id: Int,
    val name: String,
    val role: String,
    val photoUrl: String?,
    val initials: String
)

private data class StudioEntry(
    val id: Int,
    val name: String,
    val logoUrl: String?,
    val originCountry: String?,
    val isNetwork: Boolean,
    val company: ProductionCompany
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CastCrewStudiosOverlay(
    title: String,
    isTV: Boolean,
    year: String,
    runtimeOrSeasons: String,
    certification: String?,
    backdropUrl: String?,
    logoUrl: String?,
    cast: List<CastMember>,
    crew: List<CrewMember>,
    studios: List<ProductionCompany>,
    networks: List<ProductionCompany>,
    isRouteActive: Boolean = true,
    onSelectPerson: (Int) -> Unit,
    onSelectStudio: (ProductionCompany, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val castEntries = remember(cast) {
        cast.distinctBy { it.id }.take(24).map { member ->
            DetailPersonEntry(
                id = member.id,
                name = member.name,
                role = member.character?.takeIf { it.isNotBlank() } ?: "Cast",
                photoUrl = member.photoURL,
                initials = member.initials
            )
        }
    }

    val crewEntries = remember(crew) {
        crew.distinctBy { it.id }.map { member ->
            DetailPersonEntry(
                id = member.id,
                name = member.name,
                role = member.job?.takeIf { it.isNotBlank() } ?: "Crew",
                photoUrl = member.photoURL,
                initials = member.initials
            )
        }
    }

    val studioEntries = remember(networks, studios) {
        val seen = HashSet<Int>()
        buildList {
            networks.forEach { net ->
                if (seen.add(net.id)) {
                    add(
                        StudioEntry(
                            id = net.id,
                            name = net.name,
                            logoUrl = net.logoURL,
                            originCountry = net.originCountry?.takeIf { it.isNotBlank() },
                            isNetwork = true,
                            company = net
                        )
                    )
                }
            }
            studios.forEach { company ->
                if (seen.add(company.id)) {
                    add(
                        StudioEntry(
                            id = company.id,
                            name = company.name,
                            logoUrl = company.logoURL,
                            originCountry = company.originCountry?.takeIf { it.isNotBlank() },
                            isNetwork = false,
                            company = company
                        )
                    )
                }
            }
        }
    }

    val initialTab = remember(castEntries.isNotEmpty(), crewEntries.isNotEmpty(), studioEntries.isNotEmpty()) {
        when {
            castEntries.isNotEmpty() -> CreditsOverlayTab.CAST
            crewEntries.isNotEmpty() -> CreditsOverlayTab.DIRECTOR_CREW
            studioEntries.isNotEmpty() -> CreditsOverlayTab.STUDIOS
            else -> CreditsOverlayTab.CAST
        }
    }
    var activeTabName by rememberSaveable(title) { mutableStateOf(initialTab.name) }
    val activeTab = remember(activeTabName, initialTab) {
        CreditsOverlayTab.entries.firstOrNull { it.name == activeTabName } ?: initialTab
    }
    var lastFocusedCastId by rememberSaveable(title) { mutableStateOf<Int?>(null) }
    var lastFocusedCrewId by rememberSaveable(title) { mutableStateOf<Int?>(null) }
    var lastFocusedStudioId by rememberSaveable(title) { mutableStateOf<Int?>(null) }

    val castTabFocus = remember { FocusRequester() }
    val crewTabFocus = remember { FocusRequester() }
    val studiosTabFocus = remember { FocusRequester() }
    val targetContentFocus = remember { FocusRequester() }

    val activeTabFocusRequester = when (activeTab) {
        CreditsOverlayTab.CAST -> castTabFocus
        CreditsOverlayTab.DIRECTOR_CREW -> crewTabFocus
        CreditsOverlayTab.STUDIOS -> studiosTabFocus
    }

    val hasContentForActiveTab = when (activeTab) {
        CreditsOverlayTab.CAST -> castEntries.isNotEmpty()
        CreditsOverlayTab.DIRECTOR_CREW -> crewEntries.isNotEmpty()
        CreditsOverlayTab.STUDIOS -> studioEntries.isNotEmpty()
    }

    val castListState = rememberLazyListState()
    val crewListState = rememberLazyListState()
    val studioListState = rememberLazyListState()

    val focusGuard = remember(title) { PendingFocusRestoreGuard() }
    var hasAppliedInitialFocus by remember { mutableStateOf(false) }

    LaunchedEffect(isRouteActive, activeTab, hasContentForActiveTab) {
        if (!isRouteActive) {
            hasAppliedInitialFocus = false
            return@LaunchedEffect
        }
        if (hasAppliedInitialFocus) return@LaunchedEffect
        val targetKey = when (activeTab) {
            CreditsOverlayTab.CAST -> {
                val idx = lastFocusedCastId?.let { id -> castEntries.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
                if (castEntries.isNotEmpty()) {
                    castListState.scrollIfNeededForFocus(idx / 3)
                    "cast_${castEntries[idx].id}"
                } else null
            }
            CreditsOverlayTab.DIRECTOR_CREW -> {
                val idx = lastFocusedCrewId?.let { id -> crewEntries.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
                if (crewEntries.isNotEmpty()) {
                    crewListState.scrollIfNeededForFocus(idx / 3)
                    "crew_${crewEntries[idx].id}"
                } else null
            }
            CreditsOverlayTab.STUDIOS -> {
                val idx = lastFocusedStudioId?.let { id -> studioEntries.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
                if (studioEntries.isNotEmpty()) {
                    studioListState.scrollIfNeededForFocus(idx / 2)
                    "studio_${studioEntries[idx].id}"
                } else null
            }
        }
        focusGuard.arm(targetKey)
        val target = if (hasContentForActiveTab) targetContentFocus else activeTabFocusRequester
        val ok = requestFocusWithRetry(
            focusRequester = target,
            isStillValid = { isRouteActive }
        )
        if (ok && hasContentForActiveTab) {
            hasAppliedInitialFocus = true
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
        val leftRailWidth = (maxWidth * 0.27f).coerceIn(220.dp, 340.dp)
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
                .background(CreditsLeftScrim)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CreditsTopBottomScrim)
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
            // Left Rail: Title identity + Cast / Director & Crew / Studios tabs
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

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .padding(top = 28.dp)
                        .focusRestorer()
                ) {
                    CreditsRailTabItem(
                        label = "Cast",
                        count = castEntries.size,
                        isSelected = activeTab == CreditsOverlayTab.CAST,
                        allowFocusSelect = !focusGuard.isRestoring,
                        onSelect = { activeTabName = CreditsOverlayTab.CAST.name },
                        modifier = Modifier
                            .focusRequester(castTabFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                down = crewTabFocus
                                right = if (castEntries.isNotEmpty()) targetContentFocus else FocusRequester.Cancel
                            }
                    )
                    CreditsRailTabItem(
                        label = if (isTV) "Creators & Crew" else "Director & Crew",
                        count = crewEntries.size,
                        isSelected = activeTab == CreditsOverlayTab.DIRECTOR_CREW,
                        allowFocusSelect = !focusGuard.isRestoring,
                        onSelect = { activeTabName = CreditsOverlayTab.DIRECTOR_CREW.name },
                        modifier = Modifier
                            .focusRequester(crewTabFocus)
                            .focusProperties {
                                up = castTabFocus
                                left = FocusRequester.Cancel
                                down = studiosTabFocus
                                right = if (crewEntries.isNotEmpty()) targetContentFocus else FocusRequester.Cancel
                            }
                    )
                    CreditsRailTabItem(
                        label = "Studios",
                        count = studioEntries.size,
                        isSelected = activeTab == CreditsOverlayTab.STUDIOS,
                        allowFocusSelect = !focusGuard.isRestoring,
                        onSelect = { activeTabName = CreditsOverlayTab.STUDIOS.name },
                        modifier = Modifier
                            .focusRequester(studiosTabFocus)
                            .focusProperties {
                                up = crewTabFocus
                                left = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                right = if (studioEntries.isNotEmpty()) targetContentFocus else FocusRequester.Cancel
                            }
                    )
                }

                Text(
                    text = "Press Back to return",
                    color = Color.White.copy(alpha = 0.44f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 16.dp, start = 4.dp)
                )
            }

            // Right Pane: Active section grid
            when (activeTab) {
                CreditsOverlayTab.CAST -> {
                    CreditsPeopleGridPane(
                        people = castEntries,
                        emptyMessage = "No cast information available.",
                        listState = castListState,
                        vPad = vPad,
                        targetFocusRequester = targetContentFocus,
                        targetPersonId = lastFocusedCastId,
                        onPersonFocused = { id ->
                            if (focusGuard.shouldRecordFocus("cast_$id")) {
                                lastFocusedCastId = id
                            }
                        },
                        leftRailRequester = castTabFocus,
                        onSelectPerson = { id ->
                            lastFocusedCastId = id
                            onSelectPerson(id)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                CreditsOverlayTab.DIRECTOR_CREW -> {
                    CreditsPeopleGridPane(
                        people = crewEntries,
                        emptyMessage = if (isTV) "No creators or crew listed." else "No director or crew listed.",
                        listState = crewListState,
                        vPad = vPad,
                        targetFocusRequester = targetContentFocus,
                        targetPersonId = lastFocusedCrewId,
                        onPersonFocused = { id ->
                            if (focusGuard.shouldRecordFocus("crew_$id")) {
                                lastFocusedCrewId = id
                            }
                        },
                        leftRailRequester = crewTabFocus,
                        onSelectPerson = { id ->
                            lastFocusedCrewId = id
                            onSelectPerson(id)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                CreditsOverlayTab.STUDIOS -> {
                    CreditsStudiosGridPane(
                        studios = studioEntries,
                        listState = studioListState,
                        vPad = vPad,
                        targetFocusRequester = targetContentFocus,
                        targetStudioId = lastFocusedStudioId,
                        onStudioFocused = { id ->
                            if (focusGuard.shouldRecordFocus("studio_$id")) {
                                lastFocusedStudioId = id
                            }
                        },
                        leftRailRequester = studiosTabFocus,
                        onSelectStudio = { company, isNet ->
                            lastFocusedStudioId = company.id
                            onSelectStudio(company, isNet)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditsRailTabItem(
    label: String,
    count: Int,
    isSelected: Boolean,
    allowFocusSelect: Boolean = true,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val accent = detailFocusAccent()
    val bgColor = when {
        isFocused -> detailFocusedGlass(accent)
        isSelected -> detailSelectedGlass(accent)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val fgColor = when {
        isFocused -> Color.White
        isSelected -> Color.White
        else -> Color.White.copy(alpha = 0.72f)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(CREDITS_TAB_SHAPE)
            .background(bgColor, CREDITS_TAB_SHAPE)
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
                shape = CREDITS_TAB_SHAPE
            )
            .onFocusChanged { state ->
                val focused = state.isFocused || state.hasFocus
                isFocused = focused
                if (focused && !isSelected && allowFocusSelect) {
                    onSelect()
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onSelect
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 15.sp,
            fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = count.toString(),
            color = if (isFocused) Color.White.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.58f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CreditsPeopleGridPane(
    people: List<DetailPersonEntry>,
    emptyMessage: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    vPad: androidx.compose.ui.unit.Dp,
    targetFocusRequester: FocusRequester,
    targetPersonId: Int?,
    onPersonFocused: (Int) -> Unit,
    leftRailRequester: FocusRequester,
    onSelectPerson: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (people.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
        ) {
            Text(
                text = emptyMessage,
                color = CineTextSecondary,
                fontSize = 15.sp
            )
        }
        return
    }

    val columns = 3
    val rows = remember(people) { people.chunked(columns) }
    val effectiveTargetId = remember(people, targetPersonId) {
        targetPersonId?.takeIf { id -> people.any { it.id == id } } ?: people.first().id
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = vPad + 8.dp, bottom = vPad + 28.dp),
        modifier = modifier.focusRestorer()
    ) {
        itemsIndexed(
            items = rows,
            key = { rowIdx, row -> "people_row_${rowIdx}_${row.first().id}" },
            contentType = { _, _ -> "credits_people_row" }
        ) { rowIndex, row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEachIndexed { colIndex, person ->
                    val isTarget = person.id == effectiveTargetId
                    CreditsPersonCard(
                        person = person,
                        onClick = { onSelectPerson(person.id) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (isTarget) Modifier.focusRequester(targetFocusRequester) else Modifier)
                            .onFocusChanged { if (it.hasFocus) onPersonFocused(person.id) }
                            .focusProperties {
                                if (rowIndex == 0) up = FocusRequester.Cancel
                                if (rowIndex == rows.lastIndex) down = FocusRequester.Cancel
                                if (colIndex == 0) left = leftRailRequester
                                if (colIndex == row.lastIndex) right = FocusRequester.Cancel
                            }
                    )
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CreditsPersonCard(
    person: DetailPersonEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val accent = detailFocusAccent()
    val imageRequest = remember(person.photoUrl) {
        person.photoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(280, 374)
                .scale(Scale.FILL)
                .build()
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(3f / 4f)
            .clip(CREDITS_CARD_SHAPE)
            .background(CineSurfaceElevated)
            .border(
                width = if (isFocused) 2.5.dp else 1.dp,
                color = if (isFocused) accent else Color.White.copy(alpha = 0.12f),
                shape = CREDITS_CARD_SHAPE
            )
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        if (imageRequest != null) {
            val painter = rememberAsyncImagePainter(model = imageRequest)
            if (painter.state is AsyncImagePainter.State.Error) {
                CreditsPersonInitials(initials = person.initials)
            } else {
                Image(
                    painter = painter,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            CreditsPersonInitials(initials = person.initials)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CreditsPersonBottomScrim)
        )

        if (isFocused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.50f to Color.Transparent,
                                1.0f to accent.copy(alpha = 0.26f)
                            )
                        )
                    )
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = person.name,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (person.role.isNotBlank()) {
                Text(
                    text = person.role,
                    color = if (isFocused) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CreditsPersonInitials(initials: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(CineSurfaceElevated)
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = initials,
            color = Color.White.copy(alpha = 0.36f),
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CreditsStudiosGridPane(
    studios: List<StudioEntry>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    vPad: androidx.compose.ui.unit.Dp,
    targetFocusRequester: FocusRequester,
    targetStudioId: Int?,
    onStudioFocused: (Int) -> Unit,
    leftRailRequester: FocusRequester,
    onSelectStudio: (ProductionCompany, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (studios.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
        ) {
            Text(
                text = "No studio or network information available.",
                color = CineTextSecondary,
                fontSize = 15.sp
            )
        }
        return
    }

    val columns = 2
    val rows = remember(studios) { studios.chunked(columns) }
    val effectiveTargetId = remember(studios, targetStudioId) {
        targetStudioId?.takeIf { id -> studios.any { it.id == id } } ?: studios.first().id
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = vPad + 8.dp, bottom = vPad + 28.dp),
        modifier = modifier.focusRestorer()
    ) {
        itemsIndexed(
            items = rows,
            key = { rowIdx, row -> "studio_row_${rowIdx}_${row.first().id}" },
            contentType = { _, _ -> "credits_studio_row" }
        ) { rowIndex, row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEachIndexed { colIndex, studio ->
                    val isTarget = studio.id == effectiveTargetId
                    CreditsStudioCard(
                        studio = studio,
                        onClick = { onSelectStudio(studio.company, studio.isNetwork) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (isTarget) Modifier.focusRequester(targetFocusRequester) else Modifier)
                            .onFocusChanged { if (it.hasFocus) onStudioFocused(studio.id) }
                            .focusProperties {
                                if (rowIndex == 0) up = FocusRequester.Cancel
                                if (rowIndex == rows.lastIndex) down = FocusRequester.Cancel
                                if (colIndex == 0) left = leftRailRequester
                                if (colIndex == row.lastIndex) right = FocusRequester.Cancel
                            }
                    )
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CreditsStudioCard(
    studio: StudioEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val accent = detailFocusAccent()
    val logoRequest = remember(studio.logoUrl) {
        studio.logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(320, 140)
                .build()
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .height(142.dp)
            .clip(CREDITS_CARD_SHAPE)
            .background(if (isFocused) detailFocusedGlass(accent) else CineCard)
            .border(
                width = if (isFocused) 2.5.dp else 1.dp,
                color = if (isFocused) accent else CineBorder,
                shape = CREDITS_CARD_SHAPE
            )
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(if (logoRequest != null) CineLogoPlate else Color.White.copy(alpha = 0.06f))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (logoRequest != null) {
                val painter = rememberAsyncImagePainter(model = logoRequest)
                if (painter.state is AsyncImagePainter.State.Error) {
                    Icon(
                        imageVector = Icons.Default.Business,
                        contentDescription = null,
                        tint = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Image(
                        painter = painter,
                        contentDescription = studio.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.Business,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.52f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = studio.name,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            val tagText = if (isFocused) {
                "Browse →"
            } else {
                buildString {
                    append(if (studio.isNetwork) "Network" else "Studio")
                    if (!studio.originCountry.isNullOrBlank()) {
                        append(" · ")
                        append(studio.originCountry)
                    }
                }
            }
            Text(
                text = tagText,
                color = if (isFocused) Color.White else CineTextSecondary,
                fontSize = 12.sp,
                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
