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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.cinevault.tv.model.ReviewSource
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineSurface
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private val ImdbGold = Color(0xFFF5C518)
private val TmdbTeal = Color(0xFF01B4E4)
private val TmdbNavy = Color(0xFF0D253F)

@Composable
internal fun DetailRatingsSummarySection(
    imdbSummary: ImdbMetaSummary?,
    isImdbLoading: Boolean,
    tmdbRating: Double?,
    tmdbVoteCount: Int?,
    reviewCount: Int,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.12f))
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "RATINGS & REVIEWS",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                maxLines = 1
            )
            if (reviewCount > 0) {
                Text(
                    text = "$reviewCount written review${if (reviewCount == 1) "" else "s"}",
                    color = CineTextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // IMDb Rating & Awards Card
            val imdbScoreText = imdbSummary?.ratingText
                ?: imdbSummary?.rating?.let { String.format(Locale.US, "%.1f", it) }
            RatingSourceCard(
                badgeText = "IMDb",
                badgeBg = ImdbGold,
                badgeFg = Color.Black,
                scoreText = imdbScoreText,
                isLoading = isImdbLoading && imdbSummary == null,
                subtitle = imdbSummary?.awards ?: "IMDb Audience Score",
                modifier = Modifier.weight(1f)
            )

            // TMDB Rating & Community Count Card
            val tmdbScoreText = tmdbRating?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }
            val tmdbSubtitle = remember(tmdbVoteCount, reviewCount) {
                buildList {
                    tmdbVoteCount?.takeIf { it > 0 }?.let { add("${formatVoteCount(it)} ratings") }
                    if (reviewCount > 0) add("$reviewCount review${if (reviewCount == 1) "" else "s"}")
                }.joinToString(" · ").ifEmpty { "TMDB Community Score" }
            }
            RatingSourceCard(
                badgeText = "TMDB",
                badgeBg = TmdbTeal,
                badgeFg = TmdbNavy,
                scoreText = tmdbScoreText,
                isLoading = false,
                subtitle = tmdbSubtitle,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RatingSourceCard(
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    scoreText: String?,
    isLoading: Boolean,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .clip(shape)
            .background(CineCard)
            .border(1.dp, CineBorder, shape)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    color = badgeFg,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )
            }
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .size(width = 58.dp, height = 24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CineSurface)
                    )
                }
                scoreText != null -> {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = scoreText,
                            color = Color.White,
                            fontSize = 26.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "/10",
                            color = CineTextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
                else -> {
                    Text(
                        text = "N/A",
                        color = CineTextSecondary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(width = 1.dp, height = 42.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )

        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.80f),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun DetailReviewCard(
    review: TitleReview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val initial = remember(review.author) {
        review.author.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "R"
    }
    val formattedDate = remember(review.createdAt) { formatReviewDate(review.createdAt) }

    CineInteractiveSurface(
        onClick = onClick,
        shape = shape,
        containerColor = CineCard,
        focusedContainerColor = Color(0xFF222222),
        borderWidth = if (isFocused) 2.dp else 1.dp,
        borderColor = if (isFocused) Color.White else CineBorder,
        focusedBorderWidth = 2.dp,
        glowColor = Color.Transparent,
        focusedScale = 1.015f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 10.dp,
        pulseGlow = false,
        onFocusStateChange = { isFocused = it },
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(CineSurface)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                ) {
                    Text(
                        text = initial,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = review.author,
                        color = CineTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (formattedDate != null) {
                        Text(
                            text = formattedDate,
                            color = CineTextSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                }

                ReviewSourcePill(source = review.source)

                review.rating?.let { rating ->
                    ReviewRatingBadge(rating = rating)
                }
            }

            Text(
                text = review.content,
                color = Color(0xFFD6D6D6),
                fontSize = 13.5.sp,
                lineHeight = 19.5.sp,
                minLines = 4,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "Read full review",
                color = if (isFocused) Color.White else CineTextSecondary,
                fontSize = 12.sp,
                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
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
                .clip(RoundedCornerShape(16.dp))
                .background(CineObsidian)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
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
                .padding(24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = review.author,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (formattedDate != null) {
                        Text(
                            text = formattedDate,
                            color = CineTextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                }
                ReviewSourcePill(source = review.source)
                review.rating?.let { rating ->
                    ReviewRatingBadge(rating = rating)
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

@Composable
private fun ReviewSourcePill(source: ReviewSource) {
    val bg = if (source == ReviewSource.IMDB) ImdbGold else TmdbTeal
    val fg = if (source == ReviewSource.IMDB) Color.Black else TmdbNavy
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg.copy(alpha = 0.92f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = source.label,
            color = fg,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ReviewRatingBadge(rating: Double) {
    val label = if (rating % 1.0 == 0.0) {
        "${rating.toInt()}/10"
    } else {
        "${String.format(Locale.US, "%.1f", rating)}/10"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, ImdbGold.copy(alpha = 0.38f), RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Star,
            contentDescription = null,
            tint = ImdbGold,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = hPad)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.12f))
        )

        Text(
            text = "CAST & CREW",
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = hPad)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = hPad, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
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
    val imageRequest = remember(person.photoUrl) {
        person.photoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(220, 220)
                .scale(Scale.FILL)
                .build()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.width(112.dp)
    ) {
        CineInteractiveSurface(
            onClick = onClick,
            shape = CircleShape,
            containerColor = CineSurface,
            focusedContainerColor = CineSurface,
            borderWidth = if (isFocused) 2.5.dp else 1.dp,
            borderColor = if (isFocused) Color.White else Color.White.copy(alpha = 0.14f),
            focusedBorderWidth = 2.5.dp,
            glowColor = Color.Transparent,
            focusedScale = 1.06f,
            focusedElevation = 0.dp,
            restingElevation = 0.dp,
            isCircle = true,
            pulseGlow = false,
            onFocusStateChange = { isFocused = it },
            modifier = modifier.size(86.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                if (imageRequest != null) {
                    val painter = rememberAsyncImagePainter(model = imageRequest)
                    if (painter.state is AsyncImagePainter.State.Error) {
                        Text(
                            text = person.initials,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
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
                    Text(
                        text = person.initials,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = person.name,
                color = if (isFocused) Color.White else CineTextPrimary,
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            if (person.role.isNotBlank()) {
                Text(
                    text = person.role,
                    color = CineTextSecondary,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
