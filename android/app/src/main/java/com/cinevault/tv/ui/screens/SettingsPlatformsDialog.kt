package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinevault.tv.data.StreamingPlatformPreferencesStore
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineCrispWhite
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineSurfaceHover
import com.cinevault.tv.ui.theme.CineTextBody
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary

@Composable
internal fun StreamingPlatformsSettingsDialog(
    profileId: String,
    profileName: String,
    platformPrefsStore: StreamingPlatformPreferencesStore,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val revision by platformPrefsStore.settingsRevision.collectAsState()
    val prefs = remember(profileId, revision) { platformPrefsStore.getPrefs(profileId) }
    val orderedPlatforms = remember(profileId, revision) {
        platformPrefsStore.resolveOrderedPlatforms(profileId, includeHidden = true)
    }

    val listState = rememberLazyListState()
    val doneFocus = remember { FocusRequester() }
    var doneFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        requestFocusUntilFocused(
            focusRequester = doneFocus,
            isFocused = { doneFocused },
            maxAttempts = 16
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(min = 420.dp, max = 760.dp)
                .fillMaxHeight(0.86f)
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(22.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp)
                ) {
                    Text(
                        text = "Streaming Platforms",
                        color = CineTextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (prefs.isManualOrder) {
                            "Custom order for $profileName (overrides automatic most-opened sorting)."
                        } else {
                            "Sorted by most opened for $profileName. Move any platform to set a custom order."
                        },
                        color = CineTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.focusGroup()
                ) {
                    if (prefs.isManualOrder) {
                        PlatformHeaderActionButton(
                            label = "Auto Order",
                            onClick = { platformPrefsStore.resetToAutomaticOrder(profileId) }
                        )
                    }
                    if (prefs.hiddenIds.isNotEmpty()) {
                        PlatformHeaderActionButton(
                            label = "Show All",
                            onClick = { platformPrefsStore.showAllPlatforms(profileId) }
                        )
                    }
                    CineTVButton(
                        text = "Done",
                        isPrimary = true,
                        accentColor = CineCrispWhite,
                        onClick = onDismiss,
                        modifier = Modifier
                            .focusRequester(doneFocus)
                            .onFocusChanged { doneFocused = it.hasFocus }
                    )
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(
                    items = orderedPlatforms,
                    key = { _, platform -> platform.id }
                ) { index, platform ->
                    val isHidden = prefs.hiddenIds.contains(platform.id)
                    val openCount = prefs.openCounts[platform.id] ?: 0
                    val rowShape = RoundedCornerShape(10.dp)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(if (isHidden) CineCard.copy(alpha = 0.6f) else CineCard)
                            .border(1.dp, CineBorder, rowShape)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .focusGroup()
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = CineTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(24.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isHidden) CineTextSecondary.copy(alpha = 0.4f)
                                    else Color(platform.accentHex)
                                )
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (isHidden) 0.55f else 1f)
                        ) {
                            Text(
                                text = platform.name,
                                color = CineTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detailLine = when {
                                isHidden -> "Hidden from Home"
                                !prefs.isManualOrder && openCount > 0 ->
                                    "Opened $openCount ${if (openCount == 1) "time" else "times"}"
                                else -> null
                            }
                            if (detailLine != null) {
                                Text(
                                    text = detailLine,
                                    color = CineTextSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlatformMoveIconButton(
                                icon = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Move ${platform.name} up",
                                canAct = index > 0,
                                onClick = {
                                    if (index > 0) {
                                        platformPrefsStore.movePlatform(profileId, platform.id, -1)
                                    }
                                }
                            )
                            PlatformMoveIconButton(
                                icon = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Move ${platform.name} down",
                                canAct = index < orderedPlatforms.lastIndex,
                                onClick = {
                                    if (index < orderedPlatforms.lastIndex) {
                                        platformPrefsStore.movePlatform(profileId, platform.id, 1)
                                    }
                                }
                            )
                            PlatformVisibilityChip(
                                isHidden = isHidden,
                                onClick = { platformPrefsStore.toggleHidden(profileId, platform.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformHeaderActionButton(
    label: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) CineSurfaceHover else CineSurfaceElevated,
        animationSpec = tween(120),
        label = "platformHeaderActionBg"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else CineBorder,
                shape = shape
            )
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = if (isFocused) Color.White else CineTextBody,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun PlatformMoveIconButton(
    icon: ImageVector,
    contentDescription: String,
    canAct: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) CineSurfaceHover else CineSurfaceElevated,
        animationSpec = tween(120),
        label = "platformMoveBtnBg"
    )
    // Keep boundary buttons focusable (visually dimmed) so rapid D-pad reordering
    // to the top or bottom never causes focus to drop off the current platform row.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else CineBorder,
                shape = shape
            )
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !canAct -> CineTextSecondary.copy(alpha = 0.28f)
                isFocused -> Color.White
                else -> CineTextBody
            },
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PlatformVisibilityChip(
    isHidden: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> CineSurfaceHover
            isHidden -> CineSurface
            else -> CineSurfaceElevated
        },
        animationSpec = tween(120),
        label = "platformVisBtnBg"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(90.dp)
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else CineBorder,
                shape = shape
            )
            .onFocusChanged { isFocused = it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
            contentDescription = null,
            tint = when {
                isHidden -> CineAccentRed
                isFocused -> Color.White
                else -> CineTextBody
            },
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = if (isHidden) "Hidden" else "Shown",
            color = when {
                isFocused -> Color.White
                isHidden -> CineTextSecondary
                else -> CineTextBody
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
