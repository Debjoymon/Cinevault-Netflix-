package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cinevault.tv.player.SOURCE_LANGUAGE_OPTIONS
import com.cinevault.tv.player.SourceExcludeTag
import com.cinevault.tv.player.SourceFilterConfig
import com.cinevault.tv.player.SourceFilterStore
import com.cinevault.tv.player.SourceSortPriority
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineOnAccent
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineSurfaceMuted
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch

internal fun LazyListScope.settingsSourcesSection(
    sourceFilterStore: SourceFilterStore,
    sourceFilterConfig: SourceFilterConfig,
    installedStreamAddons: List<String> = emptyList(),
    firstItemFocusRequester: FocusRequester? = null,
    sidebarFocusRequester: FocusRequester? = null,
    onResetFocusToTop: (() -> Unit)? = null
) {
    item(key = "sources_playback_header") {
        SettingsGroupHeader(
            title = "Preloading",
            subtitle = "Movies and episodes always start playback automatically with next-link failover. Switch sources anytime inside the player."
        )
    }

    item(key = "sources_preload_detail") {
        SettingsSwitchRow(
            title = "Preload sources on Details",
            description = if (sourceFilterConfig.preloadSourcesOnDetail) {
                "Loads stream sources in the background when opening a movie or show"
            } else {
                "Fetches sources only after you press Play"
            },
            checked = sourceFilterConfig.preloadSourcesOnDetail,
            onCheckedChange = { enabled -> sourceFilterStore.setPreloadSourcesOnDetail(enabled) },
            modifier = Modifier
                .then(if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                .focusProperties {
                    up = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "sources_filtering_header") {
        SettingsGroupHeader(
            title = "Sorting & Filtering",
            subtitle = "Rank streams by file size or resolution, hide unwanted formats, and prioritize audio languages."
        )
    }

    item(key = "sources_hide_unknown_format") {
        SettingsSwitchRow(
            title = "Only show verified video formats",
            description = if (sourceFilterConfig.hideUnknownFormatSources) {
                "Hides sources without a confirmed ExoPlayer format (MKV, MP4, AVI, WEBM, MOV, TS, HLS, DASH). Use Show all in the player to view them."
            } else {
                "Shows all playable sources including links with unknown file extensions"
            },
            checked = sourceFilterConfig.hideUnknownFormatSources,
            onCheckedChange = { enabled -> sourceFilterStore.setHideUnknownFormatSources(enabled) }
        )
    }

    item(key = "sources_sort_order") {
        var showSortDialog by remember { mutableStateOf(false) }
        val rowFocus = remember { FocusRequester() }
        var rowFocused by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        SettingsRow(
            title = "Sort order",
            description = sourceFilterConfig.sortPriority.description,
            value = sourceFilterConfig.sortPriority.label,
            onClick = { showSortDialog = true },
            onFocusStateChange = { rowFocused = it },
            modifier = Modifier.focusRequester(rowFocus)
        )
        if (showSortDialog) {
            SettingsChoiceDialog(
                title = "Sort order",
                description = "Choose how matching video streams are ordered before playback.",
                options = SourceSortPriority.entries.map { priority ->
                    SettingsChoiceOption(
                        value = priority,
                        label = priority.label,
                        description = priority.description
                    )
                },
                selectedValue = sourceFilterConfig.sortPriority,
                onSelect = { priority -> sourceFilterStore.setSortPriority(priority) },
                onDismiss = {
                    showSortDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = rowFocus,
                            isFocused = { rowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }
    }

    item(key = "sources_excluded_tags") {
        var showExcludeDialog by remember { mutableStateOf(false) }
        val rowFocus = remember { FocusRequester() }
        var rowFocused by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val excludedCount = sourceFilterConfig.excludedTags.size
        SettingsRow(
            title = "Exclude formats & quality",
            description = if (excludedCount == 0) {
                "No HDR formats, resolutions, or codecs are hidden"
            } else {
                "Hiding ${sourceFilterConfig.excludedTags.joinToString(", ") { it.label }}"
            },
            value = if (excludedCount == 0) "None" else "$excludedCount hidden",
            onClick = { showExcludeDialog = true },
            onFocusStateChange = { rowFocused = it },
            modifier = Modifier.focusRequester(rowFocus)
        )
        if (showExcludeDialog) {
            SourceExcludedTagsDialog(
                excludedTags = sourceFilterConfig.excludedTags,
                onToggleTag = { tag -> sourceFilterStore.toggleExcludedTag(tag) },
                onClear = { sourceFilterStore.clearExcludedTags() },
                onDismiss = {
                    showExcludeDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = rowFocus,
                            isFocused = { rowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }
    }

    item(key = "sources_excluded_providers") {
        var showProvidersDialog by remember { mutableStateOf(false) }
        val rowFocus = remember { FocusRequester() }
        var rowFocused by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val availableProviders = remember(installedStreamAddons, sourceFilterConfig.excludedSources) {
            (installedStreamAddons + sourceFilterConfig.excludedSources)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
        }
        val excludedProvidersCount = sourceFilterConfig.excludedSources.size
        SettingsRow(
            title = "Filter link sources",
            description = when {
                availableProviders.isEmpty() -> "Install stream addons in Addons to filter by link provider"
                excludedProvidersCount == 0 -> "Showing links from all ${availableProviders.size} source(s)"
                else -> "Hiding links from ${sourceFilterConfig.excludedSources.joinToString(", ")}"
            },
            value = when {
                availableProviders.isEmpty() -> "None"
                excludedProvidersCount == 0 -> "All"
                else -> "$excludedProvidersCount hidden"
            },
            enabled = availableProviders.isNotEmpty(),
            onClick = { showProvidersDialog = true },
            onFocusStateChange = { rowFocused = it },
            modifier = Modifier.focusRequester(rowFocus)
        )
        if (showProvidersDialog) {
            SourceExcludedProvidersDialog(
                availableSources = availableProviders,
                excludedSources = sourceFilterConfig.excludedSources,
                onToggleSource = { sourceName -> sourceFilterStore.toggleExcludedSource(sourceName) },
                onClear = { sourceFilterStore.clearExcludedSources() },
                onDismiss = {
                    showProvidersDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = rowFocus,
                            isFocused = { rowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }
    }

    item(key = "sources_preferred_languages") {
        var showLanguageDialog by remember { mutableStateOf(false) }
        val rowFocus = remember { FocusRequester() }
        var rowFocused by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val langValue = if (sourceFilterConfig.preferredLanguages.isEmpty()) {
            "Any"
        } else {
            sourceFilterConfig.preferredLanguages.joinToString(" → ")
        }
        SettingsRow(
            title = "Preferred audio language",
            description = "Tap languages in priority order (1st = highest priority)",
            value = langValue,
            onClick = { showLanguageDialog = true },
            onFocusStateChange = { rowFocused = it },
            modifier = Modifier.focusRequester(rowFocus)
        )
        if (showLanguageDialog) {
            SourcePreferredLanguagesDialog(
                preferredLanguages = sourceFilterConfig.preferredLanguages,
                onToggleLanguage = { lang -> sourceFilterStore.togglePreferredLanguage(lang) },
                onClear = { sourceFilterStore.clearPreferredLanguages() },
                onDismiss = {
                    showLanguageDialog = false
                    scope.launch {
                        requestFocusUntilFocused(
                            focusRequester = rowFocus,
                            isFocused = { rowFocused },
                            maxAttempts = 24
                        )
                    }
                }
            )
        }
    }

    item(key = "sources_summary_header") {
        SettingsGroupHeader(title = "Summary")
    }

    val hasCustomFilters = sourceFilterConfig.excludedTags.isNotEmpty() ||
        sourceFilterConfig.excludedSources.isNotEmpty() ||
        sourceFilterConfig.preferredLanguages.isNotEmpty() ||
        sourceFilterConfig.sortPriority != SourceSortPriority.BIGGEST_SIZE ||
        !sourceFilterConfig.preloadSourcesOnDetail ||
        !sourceFilterConfig.hideUnknownFormatSources

    item(key = "sources_live_summary") {
        var summaryFocused by remember { mutableStateOf(false) }
        val summaryLang = if (sourceFilterConfig.preferredLanguages.isEmpty()) {
            "Any language"
        } else {
            sourceFilterConfig.preferredLanguages.joinToString(" → ") + " → Others"
        }
        val exclParts = buildList {
            if (sourceFilterConfig.hideUnknownFormatSources) {
                add("Unknown formats")
            }
            if (sourceFilterConfig.excludedTags.isNotEmpty()) {
                add(sourceFilterConfig.excludedTags.joinToString(", ") { it.label })
            }
            if (sourceFilterConfig.excludedSources.isNotEmpty()) {
                add(sourceFilterConfig.excludedSources.joinToString(", "))
            }
        }
        val summaryExcl = if (exclParts.isEmpty()) {
            "No exclusions"
        } else {
            "Hiding ${exclParts.joinToString(" · ")}"
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (summaryFocused) CineSurfaceHover else CineCard)
                .border(
                    width = if (summaryFocused) 2.dp else 1.dp,
                    color = if (summaryFocused) Color.White else CineBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .focusProperties {
                    if (!hasCustomFilters) down = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
                .onFocusChanged { summaryFocused = it.hasFocus }
                .focusable()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Active source rule",
                color = CineTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$summaryLang · ${sourceFilterConfig.sortPriority.label} · $summaryExcl · Preload ${if (sourceFilterConfig.preloadSourcesOnDetail) "ON" else "OFF"}",
                color = CineTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }

    if (hasCustomFilters) {
        item(key = "sources_reset_all") {
            SettingsRow(
                title = "Reset source filters",
                description = "Restore default sort order, clear exclusions, and re-enable preload",
                icon = Icons.Default.Refresh,
                showChevron = false,
                onClick = {
                    sourceFilterStore.resetAll()
                    if (onResetFocusToTop != null) {
                        onResetFocusToTop()
                    } else if (firstItemFocusRequester != null) {
                        runCatching { firstItemFocusRequester.requestFocus() }
                    }
                },
                trailing = {
                    SettingsStatusChip(label = "Reset", tone = SettingsStatusTone.WARNING)
                },
                modifier = Modifier.focusProperties {
                    down = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
            )
        }
    }
}

@Composable
private fun SourceExcludedTagsDialog(
    excludedTags: Set<SourceExcludeTag>,
    onToggleTag: (SourceExcludeTag) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val initialRequester = remember { FocusRequester() }
    var initialFocused by remember { mutableStateOf(false) }
    val tagGroups = remember {
        listOf("HDR", "Resolution", "Codec").map { group ->
            group to SourceExcludeTag.entries.filter { it.group == group }
        }
    }

    LaunchedEffect(Unit) {
        requestFocusUntilFocused(
            focusRequester = initialRequester,
            isFocused = { initialFocused },
            maxAttempts = 16
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(min = 360.dp, max = 540.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Exclude formats & quality",
                        color = CineTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Select formats, resolutions, or codecs to hide from stream results.",
                        color = CineTextSecondary,
                        fontSize = 12.sp
                    )
                }
                if (excludedTags.isNotEmpty()) {
                    var clearFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "Clear (${excludedTags.size})",
                        color = if (clearFocused) CineOnAccent else CineAccentRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (clearFocused) CineAccentRed else Color.Transparent)
                            .border(
                                width = if (clearFocused) 2.dp else 0.dp,
                                color = if (clearFocused) Color.White else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .onFocusChanged { clearFocused = it.hasFocus }
                            .clickable {
                                onClear()
                                scope.launch {
                                    listState.scrollToItem(0)
                                    requestFocusUntilFocused(
                                        focusRequester = initialRequester,
                                        isFocused = { initialFocused },
                                        maxAttempts = 12
                                    )
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            val firstTag = remember(tagGroups) { tagGroups.firstOrNull()?.second?.firstOrNull() }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                tagGroups.forEach { (groupName, tags) ->
                    item(key = "src_excl_group_$groupName") {
                        Text(
                            text = groupName.uppercase(),
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    items(
                        items = tags,
                        key = { "src_excl_${it.prefKey}" }
                    ) { tag ->
                        val isExcluded = tag in excludedTags
                        val requesterMod = if (tag == firstTag) {
                            Modifier
                                .focusRequester(initialRequester)
                                .onFocusChanged { initialFocused = it.hasFocus }
                        } else {
                            Modifier
                        }
                        SourceDialogChoiceRow(
                            label = if (isExcluded) "Hide ${tag.label}" else tag.label,
                            isSelected = isExcluded,
                            onClick = { onToggleTag(tag) },
                            modifier = requesterMod
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcePreferredLanguagesDialog(
    preferredLanguages: List<String>,
    onToggleLanguage: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val anyRequester = remember { FocusRequester() }
    var anyFocused by remember { mutableStateOf(false) }
    val initialRequester = remember { FocusRequester() }
    var initialFocused by remember { mutableStateOf(false) }
    val initialFocusLang = remember {
        preferredLanguages.firstOrNull { it in SOURCE_LANGUAGE_OPTIONS }
    }
    val initialScrollIndex = remember(initialFocusLang) {
        if (initialFocusLang == null) 0 else SOURCE_LANGUAGE_OPTIONS.indexOf(initialFocusLang) + 1
    }

    LaunchedEffect(Unit) {
        listState.scrollToItem(initialScrollIndex.coerceAtLeast(0))
        requestFocusUntilFocused(
            focusRequester = initialRequester,
            isFocused = { initialFocused },
            maxAttempts = 16
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(min = 360.dp, max = 540.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Preferred audio language",
                        color = CineTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap languages in priority order (1st = highest priority).",
                        color = CineTextSecondary,
                        fontSize = 12.sp
                    )
                }
                if (preferredLanguages.isNotEmpty()) {
                    var clearFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "Clear",
                        color = if (clearFocused) CineOnAccent else CineAccentRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (clearFocused) CineAccentRed else Color.Transparent)
                            .border(
                                width = if (clearFocused) 2.dp else 0.dp,
                                color = if (clearFocused) Color.White else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .onFocusChanged { clearFocused = it.hasFocus }
                            .clickable {
                                onClear()
                                scope.launch {
                                    listState.scrollToItem(0)
                                    requestFocusUntilFocused(
                                        focusRequester = anyRequester,
                                        isFocused = { anyFocused },
                                        maxAttempts = 12
                                    )
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                item(key = "src_lang_any") {
                    SourceDialogChoiceRow(
                        label = "Any",
                        isSelected = preferredLanguages.isEmpty(),
                        onClick = onClear,
                        modifier = Modifier
                            .focusRequester(anyRequester)
                            .onFocusChanged { anyFocused = it.hasFocus }
                            .then(
                                if (initialFocusLang == null) {
                                    Modifier
                                        .focusRequester(initialRequester)
                                        .onFocusChanged { initialFocused = it.hasFocus }
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
                items(
                    items = SOURCE_LANGUAGE_OPTIONS,
                    key = { "src_lang_$it" }
                ) { lang ->
                    val rankIdx = preferredLanguages.indexOf(lang)
                    val isSelected = rankIdx >= 0
                    SourceDialogChoiceRow(
                        label = if (isSelected) "${rankIdx + 1}. $lang" else lang,
                        isSelected = isSelected,
                        onClick = { onToggleLanguage(lang) },
                        modifier = if (initialFocusLang == lang) {
                            Modifier
                                .focusRequester(initialRequester)
                                .onFocusChanged { initialFocused = it.hasFocus }
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceExcludedProvidersDialog(
    availableSources: List<String>,
    excludedSources: Set<String>,
    onToggleSource: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val initialRequester = remember { FocusRequester() }
    var initialFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        requestFocusUntilFocused(
            focusRequester = initialRequester,
            isFocused = { initialFocused },
            maxAttempts = 16
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .widthIn(min = 360.dp, max = 520.dp)
                .heightIn(max = 540.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Filter link sources",
                        color = CineTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Toggle link providers to include or hide from stream results.",
                        color = CineTextSecondary,
                        fontSize = 12.sp
                    )
                }
                if (excludedSources.isNotEmpty()) {
                    var clearFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "Show All",
                        color = if (clearFocused) CineOnAccent else CineAccentRed,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (clearFocused) CineAccentRed else Color.Transparent)
                            .border(
                                width = if (clearFocused) 2.dp else 0.dp,
                                color = if (clearFocused) Color.White else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .onFocusChanged { clearFocused = it.hasFocus }
                            .clickable {
                                onClear()
                                scope.launch {
                                    listState.scrollToItem(0)
                                    requestFocusUntilFocused(
                                        focusRequester = initialRequester,
                                        isFocused = { initialFocused },
                                        maxAttempts = 12
                                    )
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                items(
                    items = availableSources,
                    key = { "src_prov_${it.lowercase()}" }
                ) { sourceName ->
                    val isExcluded = excludedSources.any { it.equals(sourceName, ignoreCase = true) }
                    val isFirst = sourceName == availableSources.firstOrNull()
                    SourceDialogChoiceRow(
                        label = if (isExcluded) "$sourceName (Hidden)" else sourceName,
                        isSelected = !isExcluded,
                        onClick = { onToggleSource(sourceName) },
                        modifier = if (isFirst) {
                            Modifier
                                .focusRequester(initialRequester)
                                .onFocusChanged { initialFocused = it.hasFocus }
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceDialogChoiceRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .focusProperties {
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .clip(shape)
            .background(
                when {
                    focused -> CineSurfaceMuted
                    isSelected -> CineSurface
                    else -> CineCard
                }
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else if (isSelected) Color.White.copy(alpha = 0.25f) else CineBorder,
                shape = shape
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = CineAccentRed,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

