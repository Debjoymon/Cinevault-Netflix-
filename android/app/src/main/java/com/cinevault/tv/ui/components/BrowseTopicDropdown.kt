package com.cinevault.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinevault.tv.model.BrowseTopicDefinition
import com.cinevault.tv.model.BrowseTopicGroup
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.InterFontFamily
import kotlinx.coroutines.launch

private sealed interface TopicDropdownRow {
    data object AnyEntry : TopicDropdownRow
    data class HeadingEntry(val id: String, val title: String) : TopicDropdownRow
    data class TopicEntry(val topic: BrowseTopicDefinition) : TopicDropdownRow
}

/**
 * Grouped Android TV dropdown picker for TMDB keyword-backed Categories topics.
 * - Matches `CineFilterDropdown`'s trigger styling inside the Categories glass filter dock.
 * - Section headings are strictly non-focusable.
 * - Opens scrolled to and focused on the currently selected topic (or "Any").
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BrowseTopicDropdown(
    selectedTopicId: String?,
    selectedDisplayText: String,
    groups: List<BrowseTopicGroup>,
    isLoadingTopics: Boolean = false,
    onSelectTopic: (String?) -> Unit,
    modifier: Modifier = Modifier,
    triggerFocusRequester: FocusRequester? = null,
    isActive: Boolean = true,
    accentColor: Color = CineAccentRed
) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var isTriggerFocused by remember { mutableStateOf(false) }
    val fallbackTriggerRequester = remember { FocusRequester() }
    val resolvedTriggerRequester = triggerFocusRequester ?: fallbackTriggerRequester
    val selectedItemFocusRequester = remember { FocusRequester() }
    val triggerShape = RoundedCornerShape(8.dp)
    val isFiltered = selectedTopicId != null

    val flatRows = remember(groups) {
        buildList<TopicDropdownRow> {
            add(TopicDropdownRow.AnyEntry)
            groups.forEach { group ->
                if (group.topics.isNotEmpty()) {
                    add(TopicDropdownRow.HeadingEntry(group.id, group.heading))
                    group.topics.forEach { topic ->
                        add(TopicDropdownRow.TopicEntry(topic))
                    }
                }
            }
        }
    }

    val selectedFlatIndex = remember(flatRows, selectedTopicId) {
        if (selectedTopicId == null) {
            0
        } else {
            val idx = flatRows.indexOfFirst { row ->
                row is TopicDropdownRow.TopicEntry && row.topic.id == selectedTopicId
            }
            if (idx >= 0) idx else 0
        }
    }

    val lastFocusableIndex = remember(flatRows) {
        flatRows.indexOfLast { it !is TopicDropdownRow.HeadingEntry }.coerceAtLeast(0)
    }

    fun closeMenu() {
        expanded = false
        scope.launch {
            withFrameNanos { }
            runCatching { resolvedTriggerRequester.requestFocus() }
        }
    }

    LaunchedEffect(isActive) {
        if (!isActive && expanded) {
            expanded = false
        }
    }

    Box(modifier = modifier) {
        CineInteractiveSurface(
            onClick = { expanded = !expanded },
            shape = triggerShape,
            containerColor = if (isFiltered) accentColor.copy(alpha = 0.16f) else CineCard,
            focusedContainerColor = if (isFiltered) accentColor.copy(alpha = 0.24f) else CineSurface,
            borderWidth = if (expanded || isFiltered) 1.5.dp else 1.dp,
            borderColor = when {
                expanded -> accentColor
                isFiltered -> accentColor.copy(alpha = 0.72f)
                else -> CineBorder
            },
            glowColor = Color.White,
            focusedScale = 1.04f,
            focusedElevation = 0.dp,
            restingElevation = 0.dp,
            cornerRadius = 8.dp,
            pulseGlow = false,
            onFocusStateChange = { isTriggerFocused = it },
            modifier = Modifier.focusRequester(resolvedTriggerRequester)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Topic:",
                    color = if (isTriggerFocused || expanded) Color.White.copy(alpha = 0.82f) else CineTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = selectedDisplayText,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 152.dp)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Close Topic menu" else "Select Topic",
                    tint = if (isTriggerFocused || expanded || isFiltered) Color.White else CineTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    if (expanded) {
        val listState = rememberLazyListState()
        val panelBrush = remember {
            Brush.verticalGradient(
                colors = listOf(CineSurfaceElevated, CineBackgroundDeep)
            )
        }

        LaunchedEffect(selectedFlatIndex) {
            if (selectedFlatIndex > 0) {
                listState.scrollToItem((selectedFlatIndex - 2).coerceAtLeast(0))
            } else {
                listState.scrollToItem(0)
            }
            requestFocusWithRetry(
                focusRequester = selectedItemFocusRequester,
                maxAttempts = 10
            )
        }

        Dialog(
            onDismissRequest = { closeMenu() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { closeMenu() }
                    )
                    .padding(horizontal = 32.dp, vertical = 28.dp)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 380.dp, max = 460.dp)
                        .fillMaxWidth()
                        .clip(CineShapes.Dialog)
                        .background(panelBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CineShapes.Dialog)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(2.dp)
                            .background(accentColor)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Browse by Topic",
                            color = CineTextPrimary,
                            fontFamily = DisplayFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        if (isLoadingTopics) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Verifying…",
                                    color = CineTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                    Spacer(Modifier.height(8.dp))

                    ProvideTVStableScroll(edgePadding = 16.dp) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            itemsIndexed(
                                items = flatRows,
                                key = { _, row ->
                                    when (row) {
                                        is TopicDropdownRow.AnyEntry -> "topic_any"
                                        is TopicDropdownRow.HeadingEntry -> "topic_heading_${row.id}"
                                        is TopicDropdownRow.TopicEntry -> "topic_item_${row.topic.id}"
                                    }
                                },
                                contentType = { _, row ->
                                    when (row) {
                                        is TopicDropdownRow.HeadingEntry -> "heading"
                                        else -> "option"
                                    }
                                }
                            ) { index, row ->
                                when (row) {
                                    is TopicDropdownRow.HeadingEntry -> {
                                        // Strictly non-focusable section heading
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 4.dp)
                                        ) {
                                            Text(
                                                text = row.title.uppercase(),
                                                color = accentColor.copy(alpha = 0.90f),
                                                fontFamily = InterFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.2.sp,
                                                maxLines = 1
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(Color.White.copy(alpha = 0.08f))
                                            )
                                        }
                                    }

                                    is TopicDropdownRow.AnyEntry -> {
                                        val isSelected = selectedTopicId == null
                                        TopicOptionRow(
                                            label = "Any",
                                            isSelected = isSelected,
                                            accentColor = accentColor,
                                            focusRequester = if (index == selectedFlatIndex) selectedItemFocusRequester else null,
                                            isFirst = true,
                                            isLast = index == lastFocusableIndex,
                                            onClick = {
                                                closeMenu()
                                                if (!isSelected) onSelectTopic(null)
                                            }
                                        )
                                    }

                                    is TopicDropdownRow.TopicEntry -> {
                                        val isSelected = row.topic.id == selectedTopicId
                                        TopicOptionRow(
                                            label = row.topic.label,
                                            isSelected = isSelected,
                                            accentColor = accentColor,
                                            focusRequester = if (index == selectedFlatIndex) selectedItemFocusRequester else null,
                                            isFirst = false,
                                            isLast = index == lastFocusableIndex,
                                            onClick = {
                                                closeMenu()
                                                if (!isSelected) onSelectTopic(row.topic.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Press Back to close",
                        color = CineTextSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TopicOptionRow(
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    focusRequester: FocusRequester?,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    var isItemFocused by remember { mutableStateOf(false) }
    val itemShape = CineShapes.Control

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusProperties {
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
                if (isFirst) up = FocusRequester.Cancel
                if (isLast) down = FocusRequester.Cancel
            }
            .clip(itemShape)
            .background(
                when {
                    isItemFocused -> Color.White.copy(alpha = 0.16f)
                    isSelected -> accentColor.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .then(
                if (isItemFocused) Modifier.border(1.5.dp, Color.White, itemShape)
                else Modifier
            )
            .onFocusChanged { isItemFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accentColor.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = when {
                isItemFocused -> Color.White
                isSelected -> accentColor
                else -> CineTextPrimary
            },
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            fontWeight = if (isSelected || isItemFocused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isSelected) {
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = if (isItemFocused) Color.White else accentColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
