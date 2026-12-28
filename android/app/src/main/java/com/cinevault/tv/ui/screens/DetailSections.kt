package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineGold
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private val ImdbGold = CineGold

@Composable
internal fun ReviewReaderDialog(
    review: TitleReview,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val scrollState = rememberScrollState()
    val closeFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val detailAccent = LocalDetailAccent.current
    val buttonAccent = detailAccent ?: CineAccentRed
    val formattedDate = remember(review.createdAt) { formatReviewDate(review.createdAt) }
    val metaParts = remember(formattedDate, review.source) {
        buildList {
            formattedDate?.let(::add)
            add(review.source.label)
        }.joinToString(" · ")
    }

    LaunchedEffect(review.id) {
        withFrameNanos { }
        runCatching { closeFocusRequester.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(min = 480.dp, max = 680.dp)
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CineObsidian)
                .border(
                    1.5.dp,
                    detailAccent?.copy(alpha = 0.65f) ?: Color.White.copy(alpha = 0.14f),
                    RoundedCornerShape(12.dp)
                )
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionDown -> {
                                scope.launch { scrollState.animateScrollBy(140f) }
                                true
                            }
                            Key.DirectionUp -> {
                                scope.launch { scrollState.animateScrollBy(-140f) }
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .padding(26.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = review.author,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = metaParts,
                        color = CineTextSecondary,
                        fontSize = 12.5.sp
                    )
                    review.rating?.let { rating ->
                        Text(
                            text = "·",
                            color = Color.White.copy(alpha = 0.32f),
                            fontSize = 12.5.sp
                        )
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = ImdbGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = formatRatingScore(rating),
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(detailAccent?.copy(alpha = 0.28f) ?: Color.White.copy(alpha = 0.10f))
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
            ) {
                Text(
                    text = review.content,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 15.sp,
                    lineHeight = 23.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (scrollState.maxValue > 0) "Use ▲ / ▼ to scroll" else "",
                    color = CineTextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.size(8.dp))
                CineTVButton(
                    text = "Close",
                    isPrimary = true,
                    accentColor = buttonAccent,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocusRequester)
                )
            }
        }
    }
}

internal fun formatRatingScore(rating: Double): String =
    if (rating % 1.0 == 0.0) {
        "${rating.toInt()}/10"
    } else {
        "${String.format(Locale.US, "%.1f", rating)}/10"
    }

internal fun formatReviewDate(rawIso: String?): String? {
    val datePart = rawIso?.take(10)?.takeIf { it.length == 10 } ?: return null
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val formatter = SimpleDateFormat("MMM yyyy", Locale.US)
        parser.parse(datePart)?.let(formatter::format)
    }.getOrNull()
}
