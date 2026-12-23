@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.model.ImdbMetaSummary
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private val ImdbGold = Color(0xFFF5C518)
private val CardSurface = Color(0xFF161616)
private val CardSurfaceFocused = Color(0xFF222222)
private val PersonCardFallback = Color(0xFF1C1C1C)

private val PersonBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Transparent,
        0.48f to Color.Transparent,
        1.0f to Color.Black.copy(alpha = 0.88f)
    )
)

internal data class DetailPersonEntry(
    val id: Int,
    val name: String,
    val role: String,
    val photoUrl: String?,
    val initials: String
)

@Composable
internal fun DetailCastCrewSection(
    people: List<DetailPersonEntry>,
    firstItemFocusRequester: FocusRequester,
    upRequester: FocusRequester,
    downRequester: FocusRequester,
    hPad: Dp,
    onSelectPerson: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "Cast & Crew",
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = hPad)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = hPad, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                items = people,
                key = { _, person -> "person_${person.id}_${person.role}" },
                contentType = { _, _ -> "detail_person_card" }
            ) { index, person ->
                DetailPersonCard(
                    person = person,
                    onClick = { onSelectPerson(person.id) },
                    modifier = Modifier
                        .then(
                            if (index == 0) Modifier.focusRequester(firstItemFocusRequester)
                            else Modifier
                        )
                        .focusProperties {
                            up = upRequester
                            down = downRequester
                            if (index == 0) left = FocusRequester.Cancel
                            if (index == people.lastIndex) right = FocusRequester.Cancel
                        }
                )
            }
        }
    }
}

@Composable
private fun DetailPersonCard(
    person: DetailPersonEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val imageRequest = remember(person.photoUrl) {
        person.photoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(280, 374)
                .scale(Scale.FILL)
                .build()
        }
    }

    CineInteractiveSurface(
        onClick = onClick,
        shape = shape,
        containerColor = PersonCardFallback,
        focusedContainerColor = PersonCardFallback,
        borderWidth = if (isFocused) 2.dp else 1.dp,
        borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
        focusedBorderWidth = 2.dp,
        glowColor = Color.Transparent,
        focusedScale = 1.04f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier
            .width(122.dp)
            .aspectRatio(3f / 4f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (imageRequest != null) {
                val painter = rememberAsyncImagePainter(model = imageRequest)
                if (painter.state is AsyncImagePainter.State.Error) {
                    PersonInitialsFallback(initials = person.initials)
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
                PersonInitialsFallback(initials = person.initials)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PersonBottomScrim)
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    text = person.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (person.role.isNotBlank()) {
                    Text(
                        text = person.role,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonInitialsFallback(initials: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(PersonCardFallback)
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = initials,
            color = Color.White.copy(alpha = 0.34f),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun DetailReviewsSection(
    imdbSummary: ImdbMetaSummary?,
    isImdbLoading: Boolean,
    tmdbRating: Double?,
    tmdbVoteCount: Int?,
    reviews: List<TitleReview>,
    isReviewsLoaded: Boolean,
    firstItemFocusRequester: FocusRequester,
    upRequester: FocusRequester,
    hPad: Dp,
    onSelectReview: (TitleReview) -> Unit,
    modifier: Modifier = Modifier
) {
    val imdbScoreText = imdbSummary?.ratingText
        ?: imdbSummary?.rating?.let { String.format(Locale.US, "%.1f", it) }
    val tmdbScoreText = tmdbRating?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }
    val hasAnyRating = isImdbLoading || imdbScoreText != null || tmdbScoreText != null

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = hPad)
        ) {
            Text(
                text = "Reviews",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )

            if (hasAnyRating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isImdbLoading && imdbScoreText == null) {
                        InlineRatingToken(
                            label = "IMDb",
                            labelColor = ImdbGold,
                            score = "…",
                            suffix = null
                        )
                    } else if (imdbScoreText != null) {
                        InlineRatingToken(
                            label = "IMDb",
                            labelColor = ImdbGold,
                            score = imdbScoreText,
                            suffix = "/10"
                        )
                    }

                    if ((isImdbLoading || imdbScoreText != null) && tmdbScoreText != null) {
                        Text(
                            text = "·",
                            color = Color.White.copy(alpha = 0.28f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (tmdbScoreText != null) {
                        val voteSuffix = tmdbVoteCount?.takeIf { it > 0 }?.let { "(${formatVoteCount(it)})" }
                        InlineRatingToken(
                            label = "TMDB",
                            labelColor = Color.White.copy(alpha = 0.52f),
                            score = tmdbScoreText,
                            suffix = voteSuffix
                        )
                    }
                }
            }
        }

        imdbSummary?.awards?.takeIf { it.isNotBlank() }?.let { awards ->
            Text(
                text = awards,
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = hPad)
            )
        }

        when {
            !isReviewsLoaded && reviews.isEmpty() -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = hPad, vertical = 4.dp)
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .width(360.dp)
                                .height(156.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CardSurface)
                        )
                    }
                }
            }

            reviews.isNotEmpty() -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(
                        items = reviews,
                        key = { _, review -> "review_${review.id}" },
                        contentType = { _, _ -> "detail_review_card" }
                    ) { index, review ->
                        DetailReviewCard(
                            review = review,
                            onClick = { onSelectReview(review) },
                            modifier = Modifier
                                .then(
                                    if (index == 0) Modifier.focusRequester(firstItemFocusRequester)
                                    else Modifier
                                )
                                .focusProperties {
                                    up = upRequester
                                    down = FocusRequester.Cancel
                                    if (index == 0) left = FocusRequester.Cancel
                                    if (index == reviews.lastIndex) right = FocusRequester.Cancel
                                }
                        )
                    }
                }
            }

            else -> {
                Text(
                    text = "No written reviews yet.",
                    color = Color.White.copy(alpha = 0.48f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun InlineRatingToken(
    label: String,
    labelColor: Color,
    score: String,
    suffix: String?
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 1.dp)
        )
        Text(
            text = score,
            color = Color.White,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (!suffix.isNullOrBlank()) {
            Text(
                text = suffix,
                color = Color.White.copy(alpha = 0.46f),
                fontSize = 11.5.sp,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 1.dp)
            )
        }
    }
}

@Composable
private fun DetailReviewCard(
    review: TitleReview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val formattedDate = remember(review.createdAt) { formatReviewDate(review.createdAt) }

    CineInteractiveSurface(
        onClick = onClick,
        shape = shape,
        containerColor = CardSurface,
        focusedContainerColor = CardSurfaceFocused,
        borderWidth = if (isFocused) 2.dp else 1.dp,
        borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
        focusedBorderWidth = 2.dp,
        glowColor = Color.Transparent,
        focusedScale = 1.02f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 8.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier
            .width(368.dp)
            .height(156.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Text(
                text = review.content,
                color = Color.White.copy(alpha = if (isFocused) 0.94f else 0.86f),
                fontSize = 13.5.sp,
                lineHeight = 19.5.sp,
                minLines = 4,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = review.author,
                        color = Color.White.copy(alpha = if (isFocused) 0.88f else 0.68f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (formattedDate != null) {
                        Text(
                            text = "· $formattedDate",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }

                review.rating?.let { rating ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = ImdbGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = formatRatingScore(rating),
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReviewReaderDialog(
    review: TitleReview,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val scrollState = rememberScrollState()
    val closeFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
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
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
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
                    .background(Color.White.copy(alpha = 0.10f))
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
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocusRequester)
                )
            }
        }
    }
}

private fun formatRatingScore(rating: Double): String =
    if (rating % 1.0 == 0.0) {
        "${rating.toInt()}/10"
    } else {
        "${String.format(Locale.US, "%.1f", rating)}/10"
    }

private fun formatVoteCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

private fun formatReviewDate(rawIso: String?): String? {
    val datePart = rawIso?.take(10)?.takeIf { it.length == 10 } ?: return null
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val formatter = SimpleDateFormat("MMM yyyy", Locale.US)
        parser.parse(datePart)?.let(formatter::format)
    }.getOrNull()
}
