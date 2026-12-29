package com.cinevault.tv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineErrorSoft
import com.cinevault.tv.ui.theme.CineShapes
import com.cinevault.tv.ui.theme.CineSurfaceElevated
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.InterFontFamily

fun formatQuickMenuMetaLine(item: MediaItem): String {
    val typeLabel = if (item.resolvedMediaType == MediaType.TV) "SERIES" else "MOVIE"
    val ratingLabel = if ((item.voteAverage ?: 0.0) > 0.0) "★ ${item.formattedRating}" else null
    val yearLabel = item.year.takeIf { it.isNotBlank() }
    return listOfNotNull(typeLabel, yearLabel, ratingLabel).joinToString("  •  ")
}

fun formatQuickMenuPlaySubtitle(
    item: MediaItem,
    progressItem: PlaybackProgressItem?
): String {
    if (progressItem != null) {
        val epLabel = if (progressItem.season != null && progressItem.episode != null) {
            "S${progressItem.season} E${progressItem.episode}"
        } else {
            null
        }
        val remaining = progressItem.formattedRemaining.takeIf { it.isNotBlank() }
        val detail = listOfNotNull(epLabel, remaining).joinToString(" · ")
        return if (detail.isNotEmpty()) "Continue $detail" else "Continue watching"
    }
    return if (item.resolvedMediaType == MediaType.TV) "Play S1 E1" else "Play Movie"
}

private fun formatQuickMenuProgressLabel(progressItem: PlaybackProgressItem): String {
    val epLabel = if (progressItem.season != null && progressItem.episode != null) {
        "S${progressItem.season} E${progressItem.episode}"
    } else {
        null
    }
    val remaining = progressItem.formattedRemaining.takeIf { it.isNotBlank() }
    return listOfNotNull(epLabel, remaining).joinToString(" · ")
}

private data class QuickMenuActionSpec(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val isPrimary: Boolean = false,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

/**
 * 10-foot cinema Quick Menu shown when long-pressing OK (or touch/mouse long-press) on a poster card
 * across Home, Browse, and Library without opening the Details screen.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PosterQuickMenuDialog(
    item: MediaItem,
    isInWatchlist: Boolean,
    isWatched: Boolean,
    progressItem: PlaybackProgressItem? = null,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleWatched: () -> Unit,
    onRemoveContinueWatching: (() -> Unit)? = null,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val firstActionFocus = remember { FocusRequester() }
    var sawFreshSelectDown by remember { mutableStateOf(false) }

    val metaLine = remember(item.id, item.mediaType, item.year, item.voteAverage) {
        formatQuickMenuMetaLine(item)
    }
    val playSubtitle = remember(item.id, item.mediaType, progressItem?.season, progressItem?.episode, progressItem?.formattedRemaining) {
        formatQuickMenuPlaySubtitle(item, progressItem)
    }
    val progressLabel = remember(progressItem?.season, progressItem?.episode, progressItem?.formattedRemaining) {
        progressItem?.let(::formatQuickMenuProgressLabel).orEmpty()
    }
    val progressFraction = progressItem?.progressFraction?.toFloat()?.coerceIn(0f, 1f) ?: 0f

    val posterShape = RoundedCornerShape(6.dp)
    val posterRequest = remember(item.cardPosterURL) {
        item.cardPosterURL?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(171, 256)
                .scale(Scale.FILL)
                .build()
        }
    }

    val panelBrush = remember {
        Brush.verticalGradient(
            colors = listOf(CineSurfaceElevated, CineBackgroundDeep)
        )
    }

    val actions = buildList {
        add(
            QuickMenuActionSpec(
                key = "play",
                title = if (progressItem != null) "Resume" else "Play",
                subtitle = playSubtitle,
                icon = Icons.Default.PlayArrow,
                isPrimary = true,
                onClick = onPlay
            )
        )
        add(
            QuickMenuActionSpec(
                key = "watchlist",
                title = if (isInWatchlist) "Remove from My List" else "Add to My List",
                subtitle = if (isInWatchlist) "Saved in your Watchlist" else "Save to Watchlist",
                icon = if (isInWatchlist) Icons.Default.Check else Icons.Default.Add,
                onClick = onToggleWatchlist
            )
        )
        add(
            QuickMenuActionSpec(
                key = "watched",
                title = if (isWatched) "Mark as Unwatched" else "Mark as Watched",
                subtitle = if (isWatched) "Remove from Watched list" else "Add to Watched list",
                icon = if (isWatched) Icons.Default.VisibilityOff else Icons.Default.CheckCircle,
                onClick = onToggleWatched
            )
        )
        if (onRemoveContinueWatching != null) {
            add(
                QuickMenuActionSpec(
                    key = "remove_continue",
                    title = "Remove from Continue Watching",
                    subtitle = "Clear playback progress",
                    icon = Icons.Default.DeleteOutline,
                    isDestructive = true,
                    onClick = onRemoveContinueWatching
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        requestFocusWithRetry(focusRequester = firstActionFocus, maxAttempts = 8)
    }

    Dialog(
        onDismissRequest = onDismissRequest,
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
                .onPreviewKeyEvent { event ->
                    val isSelectKey = event.key == Key.DirectionCenter ||
                        event.key == Key.Enter ||
                        event.key == Key.NumPadEnter
                    if (!isSelectKey) return@onPreviewKeyEvent false
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (event.nativeKeyEvent.repeatCount > 0) {
                                true
                            } else {
                                sawFreshSelectDown = true
                                false
                            }
                        }
                        KeyEventType.KeyUp -> !sawFreshSelectDown
                        else -> false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest
                )
                .padding(horizontal = 32.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 380.dp, max = 460.dp)
                    .fillMaxWidth()
                    .clip(CineShapes.Dialog)
                    .background(panelBrush)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CineShapes.Dialog)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            color = Color.White.copy(alpha = 0.18f),
                            topLeft = Offset.Zero,
                            size = Size(size.width, 1.dp.toPx())
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(2.dp)
                        .background(CineAccentRed)
                )
                Spacer(Modifier.height(14.dp))

                // Poster + title header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 78.dp)
                            .clip(posterShape)
                            .background(CineCard)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), posterShape)
                    ) {
                        if (posterRequest != null) {
                            val painter = rememberAsyncImagePainter(model = posterRequest)
                            if (painter.state is AsyncImagePainter.State.Error) {
                                PosterFallbackBox(title = null)
                            } else {
                                Image(
                                    painter = painter,
                                    contentDescription = item.displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            PosterFallbackBox(title = null)
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = metaLine,
                            color = CineTextSecondary,
                            fontFamily = InterFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.displayTitle,
                            color = CineTextPrimary,
                            fontFamily = DisplayFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 24.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (progressItem != null) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp)
                            ) {
                                if (progressLabel.isNotEmpty()) {
                                    Text(
                                        text = progressLabel,
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CineShapes.Capsule)
                                        .background(Color.White.copy(alpha = 0.16f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(progressFraction.coerceAtLeast(0.03f))
                                            .clip(CineShapes.Capsule)
                                            .background(CineAccentRed)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Quick action rows
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    actions.forEachIndexed { idx, action ->
                        val isFirst = idx == 0
                        val isLast = idx == actions.lastIndex
                        QuickMenuActionRow(
                            action = action,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isFirst) Modifier.focusRequester(firstActionFocus) else Modifier)
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    if (isFirst) up = FocusRequester.Cancel
                                    if (isLast) down = FocusRequester.Cancel
                                }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.08f))
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Press Back to close",
                    color = CineTextSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun QuickMenuActionRow(
    action: QuickMenuActionSpec,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val railColor = if (action.isDestructive) CineAccentRed else CineAccentRed
    val iconTint = when {
        action.isDestructive -> if (isFocused) Color.White else CineErrorSoft
        action.isPrimary -> CineAccentRed
        isFocused -> Color.White
        else -> CineTextPrimary.copy(alpha = 0.88f)
    }
    val titleColor = when {
        action.isDestructive -> if (isFocused) Color.White else CineErrorSoft
        isFocused -> Color.White
        else -> CineTextPrimary
    }

    CineInteractiveSurface(
        onClick = action.onClick,
        shape = CineShapes.Control,
        containerColor = Color.White.copy(alpha = 0.05f),
        focusedContainerColor = if (action.isDestructive) {
            CineAccentRed.copy(alpha = 0.24f)
        } else {
            Color.White.copy(alpha = 0.14f)
        },
        borderWidth = 1.dp,
        borderColor = Color.White.copy(alpha = 0.09f),
        focusedBorderWidth = 1.5.dp,
        focusedBorderColor = Color.White,
        glowColor = Color.Transparent,
        focusedScale = 1.02f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isFocused) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .height(28.dp)
                        .background(railColor, RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                action.isDestructive -> CineAccentRed.copy(alpha = if (isFocused) 0.28f else 0.14f)
                                action.isPrimary -> CineAccentRed.copy(alpha = if (isFocused) 0.24f else 0.14f)
                                else -> Color.White.copy(alpha = if (isFocused) 0.14f else 0.07f)
                            }
                        )
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = action.title,
                        color = titleColor,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = if (isFocused || action.isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = action.subtitle,
                        color = if (isFocused) Color.White.copy(alpha = 0.78f) else CineTextSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
