package com.cinevault.tv.ui.components

import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.R
import com.cinevault.tv.data.HeroCredits
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import androidx.compose.ui.graphics.lerp
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.cineAccent
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

const val HERO_DEFAULT_ROTATE_INTERVAL_MS = 10_000L

private val NetflixStarGold = Color(0xFFF5C518)
private val NetflixSecondarySurface = Color(0x9E333333)
private val NetflixSecondaryFocused = Color(0xE6505050)
private val NetflixPlayDark = Color(0xFF0A0A0A)

private val NetflixLeftScrim = Brush.horizontalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.94f),
        0.28f to Color.Black.copy(alpha = 0.78f),
        0.54f to Color.Black.copy(alpha = 0.34f),
        0.78f to Color.Transparent,
        1.0f to Color.Transparent
    )
)

private val NetflixVerticalScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.0f to Color.Black.copy(alpha = 0.54f),
        0.22f to Color.Transparent,
        0.52f to Color.Transparent,
        0.76f to Color.Black.copy(alpha = 0.68f),
        0.92f to CineObsidian.copy(alpha = 0.95f),
        1.0f to CineObsidian
    )
)

/**
 * Non-repeating shuffle-bag controller for featured hero movies.
 * Picks every movie in a random order without repeating until the full list
 * has been shown, prevents immediate repeats across cycle boundaries, and
 * keeps a short navigation history so swiping right steps back cleanly.
 */
@Stable
class HeroRotationState(
    private val itemsProvider: () -> List<MediaItem>
) {
    private val random = Random(System.nanoTime())
    private var shuffledDeck: List<Int> = emptyList()
    private var deckCursor: Int = 0
    private var nextDeckPreview: List<Int> = emptyList()
    private val history = ArrayDeque<Int>()
    private var lastListSignature: String = ""

    var currentIndex by mutableIntStateOf(0)
        private set

    var resetNonce by mutableIntStateOf(0)
        private set

    val safeIndex: Int
        get() {
            val items = itemsProvider()
            if (items.isEmpty()) return 0
            return currentIndex.coerceIn(0, items.lastIndex)
        }

    val currentItem: MediaItem?
        get() = itemsProvider().getOrNull(safeIndex)

    fun syncItems(items: List<MediaItem>) {
        val signature = items.joinToString("|") { "${it.resolvedMediaType.rawValue}:${it.id}" }
        if (signature == lastListSignature) return
        lastListSignature = signature
        history.clear()
        nextDeckPreview = emptyList()
        if (items.isEmpty()) {
            shuffledDeck = emptyList()
            deckCursor = 0
            currentIndex = 0
            return
        }
        shuffledDeck = buildShuffledDeck(items.size, avoidFirst = null)
        deckCursor = 0
        currentIndex = shuffledDeck.first()
        resetNonce++
    }

    fun reset() {
        val items = itemsProvider()
        history.clear()
        nextDeckPreview = emptyList()
        if (items.isEmpty()) {
            shuffledDeck = emptyList()
            deckCursor = 0
            currentIndex = 0
            return
        }
        shuffledDeck = buildShuffledDeck(items.size, avoidFirst = null)
        deckCursor = 0
        currentIndex = shuffledDeck.first()
        resetNonce++
    }

    fun peekNextIndex(): Int {
        val items = itemsProvider()
        if (items.size <= 1) return 0
        ensureDeck(items.size)
        val nextCursor = deckCursor + 1
        return if (nextCursor < shuffledDeck.size) {
            shuffledDeck[nextCursor]
        } else {
            val preview = nextDeckPreview.ifEmpty {
                buildShuffledDeck(items.size, avoidFirst = safeIndex).also { nextDeckPreview = it }
            }
            preview.first()
        }
    }

    fun peekNextItem(): MediaItem? {
        val items = itemsProvider()
        if (items.size <= 1) return null
        return items.getOrNull(peekNextIndex())
    }

    fun peekPreviousIndex(): Int {
        val items = itemsProvider()
        if (items.size <= 1) return 0
        return if (history.isNotEmpty()) {
            history.last()
        } else {
            ensureDeck(items.size)
            val prevCursor = (deckCursor - 1 + shuffledDeck.size) % shuffledDeck.size
            shuffledDeck[prevCursor]
        }
    }

    fun peekPreviousItem(): MediaItem? {
        val items = itemsProvider()
        if (items.size <= 1) return null
        return items.getOrNull(peekPreviousIndex())
    }

    fun advanceNext() {
        val items = itemsProvider()
        if (items.size <= 1) {
            resetNonce++
            return
        }
        ensureDeck(items.size)
        val prevIdx = safeIndex
        history.addLast(prevIdx)
        if (history.size > 24) history.removeFirst()

        deckCursor++
        if (deckCursor >= shuffledDeck.size) {
            shuffledDeck = nextDeckPreview.ifEmpty {
                buildShuffledDeck(items.size, avoidFirst = prevIdx)
            }
            nextDeckPreview = emptyList()
            deckCursor = 0
        }
        currentIndex = shuffledDeck[deckCursor].coerceIn(0, items.lastIndex)
        resetNonce++
    }

    fun goPrevious() {
        val items = itemsProvider()
        if (items.size <= 1) {
            resetNonce++
            return
        }
        ensureDeck(items.size)
        if (history.isNotEmpty()) {
            val prevIdx = history.removeLast().coerceIn(0, items.lastIndex)
            currentIndex = prevIdx
            val foundPos = shuffledDeck.indexOf(prevIdx)
            if (foundPos >= 0) deckCursor = foundPos
        } else {
            deckCursor = (deckCursor - 1 + shuffledDeck.size) % shuffledDeck.size
            currentIndex = shuffledDeck[deckCursor].coerceIn(0, items.lastIndex)
        }
        resetNonce++
    }

    private fun ensureDeck(size: Int) {
        if (shuffledDeck.size != size) {
            shuffledDeck = buildShuffledDeck(size, avoidFirst = null)
            deckCursor = 0
            nextDeckPreview = emptyList()
        }
    }

    private fun buildShuffledDeck(size: Int, avoidFirst: Int?): List<Int> {
        if (size <= 1) return listOf(0)
        val deck = (0 until size).toMutableList()
        deck.shuffle(random)
        if (avoidFirst != null && deck.first() == avoidFirst) {
            val swapWith = 1 + random.nextInt(size - 1)
            val tmp = deck[0]
            deck[0] = deck[swapWith]
            deck[swapWith] = tmp
        }
        return deck
    }
}

@Composable
fun rememberHeroRotationState(
    items: List<MediaItem>,
    resetKey: Any? = Unit
): HeroRotationState {
    val latestItems by rememberUpdatedState(items)
    val itemsSignature = remember(items) {
        items.joinToString("|") { "${it.resolvedMediaType.rawValue}:${it.id}" }
    }
    val state = remember(resetKey) {
        HeroRotationState(itemsProvider = { latestItems })
    }
    remember(state, itemsSignature) {
        state.syncItems(items)
        itemsSignature
    }
    return state
}

@Composable
private fun rememberIsAppInForeground(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return isResumed
}

@Composable
private fun rememberIsReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val transitionScale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f
            )
            val animatorScale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            transitionScale == 0f || animatorScale == 0f
        }.getOrDefault(false)
    }
}

private fun heroBackdropUrlFor(item: MediaItem, overrideUrl: String? = null): String? {
    return (item.backdropURL ?: overrideUrl)
        ?.replace("/t/p/w780/", "/t/p/w1280/")
        ?: item.posterURL
}

/**
 * Full-width Netflix TV–style hero banner with:
 * - Non-repeating 10-second rotation that pauses off-screen or in the background
 * - Horizontal swipe left/right support that restarts the timer
 * - Smooth crossfade + slow GPU Ken Burns zoom & gentle drift
 * - Staggered fade + slide-in for title, metadata, synopsis, and action buttons
 * - Razor-thin bottom countdown progress indicator
 * - Preloading & caching of the next (and previous) backdrop with Reduce Motion support
 */
@Composable
fun CinematicHeroBanner(
    heroItems: List<MediaItem>,
    heroIndex: Int,
    eyebrowLabel: String,
    progressItem: PlaybackProgressItem?,
    inWatchlist: Boolean,
    trailerRepository: TrailerRepository,
    focusedButtonIndex: Int,
    isHeroFocused: Boolean,
    horizontalPadding: Dp,
    topClearance: Dp,
    contentBottomInset: Dp,
    isCompactHeight: Boolean,
    allowNativeFocus: Boolean = false,
    isAutoRotateRunning: Boolean = false,
    rotationIntervalMs: Long = HERO_DEFAULT_ROTATE_INTERVAL_MS,
    rotationResetKey: Any? = null,
    nextPreloadItem: MediaItem? = null,
    previousPreloadItem: MediaItem? = null,
    onAutoAdvance: (() -> Unit)? = null,
    onSwipeNext: (() -> Unit)? = null,
    onSwipePrevious: (() -> Unit)? = null,
    onClickPlay: () -> Unit,
    onClickToggleWatchlist: () -> Unit,
    onClickDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (heroItems.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val isAppInForeground = rememberIsAppInForeground()
    val isReduceMotion = rememberIsReduceMotion()
    val safeIndex = heroIndex.coerceIn(0, heroItems.lastIndex)
    val item = heroItems[safeIndex]
    val activeItemKey = "${item.resolvedMediaType.rawValue}:${item.id}"
    val hasResume = progressItem != null && progressItem.progressFraction in 0.02..0.92
    val effectiveIntervalMs = rotationIntervalMs.coerceAtLeast(1000L)
    val swipeThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }

    val latestOnAutoAdvance by rememberUpdatedState(onAutoAdvance)
    val latestOnSwipeNext by rememberUpdatedState(onSwipeNext)
    val latestOnSwipePrevious by rememberUpdatedState(onSwipePrevious)

    var activeMeta by remember(activeItemKey) { mutableStateOf(trailerRepository.quickFallbackMetadata(item)) }
    var activeCredits by remember(activeItemKey) { mutableStateOf(HeroCredits()) }

    LaunchedEffect(activeItemKey) {
        activeMeta = trailerRepository.quickFallbackMetadata(item)
        activeMeta = trailerRepository.resolvePreviewMetadata(item, allowNetwork = true)
    }

    LaunchedEffect(activeItemKey) {
        delay(180L)
        activeCredits = trailerRepository.resolveHeroCredits(item)
    }

    // Pause-aware progress timer (drives both the thin indicator and auto-advance without parent recompositions)
    val isTimerActive = isAutoRotateRunning &&
        isAppInForeground &&
        heroItems.size > 1 &&
        onAutoAdvance != null
    val progressAnim = remember { Animatable(0f) }
    var lastTimerKey by remember { mutableStateOf<Triple<String, Any?, Long>?>(null) }

    LaunchedEffect(isTimerActive, activeItemKey, rotationResetKey, effectiveIntervalMs) {
        val timerKey = Triple(activeItemKey, rotationResetKey, effectiveIntervalMs)
        if (lastTimerKey != timerKey) {
            lastTimerKey = timerKey
            progressAnim.snapTo(0f)
        }
        if (!isTimerActive) return@LaunchedEffect
        val remainingFraction = (1f - progressAnim.value).coerceIn(0f, 1f)
        val remainingMs = (remainingFraction * effectiveIntervalMs).toLong()
        if (remainingMs <= 16L) {
            progressAnim.snapTo(1f)
            latestOnAutoAdvance?.invoke()
            return@LaunchedEffect
        }
        val result = progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = remainingMs.toInt(),
                easing = LinearEasing
            )
        )
        if (result.endReason == androidx.compose.animation.core.AnimationEndReason.Finished) {
            latestOnAutoAdvance?.invoke()
        }
    }

    // Staggered GPU entrance for the action buttons row (kept outside Crossfade so D-pad focus stays stable)
    val buttonsEntrance = remember { Animatable(1f) }
    LaunchedEffect(activeItemKey, isReduceMotion) {
        if (isReduceMotion) {
            buttonsEntrance.snapTo(1f)
        } else {
            buttonsEntrance.snapTo(0f)
            delay(170L)
            buttonsEntrance.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            )
        }
    }

    // Preload and cache both the exact next random backdrop and the previous backdrop so swipes/rotations never flash
    val targetNextItem = nextPreloadItem ?: if (heroItems.size > 1) heroItems[(safeIndex + 1) % heroItems.size] else null
    LaunchedEffect(activeItemKey, targetNextItem?.id, previousPreloadItem?.id) {
        val candidates = listOfNotNull(targetNextItem, previousPreloadItem)
            .distinctBy { "${it.resolvedMediaType.rawValue}:${it.id}" }
        for (preload in candidates) {
            val url = heroBackdropUrlFor(preload)
            if (!url.isNullOrBlank()) {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(false)
                    .allowRgb565(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(1280, 720)
                    .scale(Scale.FILL)
                    .build()
                context.imageLoader.enqueue(req)
            }
        }
    }

    Box(
        modifier = modifier
            .background(CineObsidian)
            .clipToBounds()
            .then(
                if (heroItems.size > 1 && (onSwipeNext != null || onSwipePrevious != null)) {
                    Modifier.pointerInput(heroItems.size, swipeThresholdPx) {
                        var totalDrag = 0f
                        var swipeHandled = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                totalDrag = 0f
                                swipeHandled = false
                            },
                            onDragCancel = {
                                totalDrag = 0f
                                swipeHandled = false
                            },
                            onDragEnd = {
                                totalDrag = 0f
                                swipeHandled = false
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                totalDrag += dragAmount
                                if (!swipeHandled && totalDrag <= -swipeThresholdPx) {
                                    swipeHandled = true
                                    change.consume()
                                    latestOnSwipeNext?.invoke()
                                } else if (!swipeHandled && totalDrag >= swipeThresholdPx) {
                                    swipeHandled = true
                                    change.consume()
                                    latestOnSwipePrevious?.invoke()
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Crossfade(
            targetState = item,
            animationSpec = tween(
                durationMillis = if (isReduceMotion) 0 else 700,
                easing = FastOutSlowInEasing
            ),
            label = "netflixHeroCrossfade",
            modifier = Modifier.fillMaxSize()
        ) { currentItem ->
            val currentKey = "${currentItem.resolvedMediaType.rawValue}:${currentItem.id}"
            val isCurrentSlide = currentKey == activeItemKey
            val fallbackMeta = remember(currentKey) {
                trailerRepository.quickFallbackMetadata(currentItem)
            }
            val meta = if (isCurrentSlide) activeMeta else fallbackMeta
            val credits = if (isCurrentSlide) activeCredits else HeroCredits()

            // Slow Ken Burns zoom + subtle drift paused when off-screen or backgrounded
            val kenBurnsProgress = remember(currentKey) { Animatable(0f) }
            val shouldZoom = isCurrentSlide && !isReduceMotion && isAppInForeground && (isAutoRotateRunning || onAutoAdvance == null)
            LaunchedEffect(currentKey, shouldZoom, isReduceMotion, effectiveIntervalMs) {
                if (isReduceMotion) {
                    kenBurnsProgress.snapTo(0f)
                } else if (shouldZoom) {
                    val remaining = ((1f - kenBurnsProgress.value).coerceIn(0f, 1f) * effectiveIntervalMs).toInt()
                    if (remaining > 16) {
                        kenBurnsProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = remaining, easing = LinearEasing)
                        )
                    }
                }
            }
            val panDirX = remember(currentItem.id) { if (currentItem.id % 2 == 0) 1f else -1f }
            val panDirY = remember(currentItem.id) { if (currentItem.id % 3 == 0) -1f else 1f }

            // Staggered entrance timeline (0 -> 1 over 560ms, read strictly inside graphicsLayer)
            val staggerAnim = remember(currentKey) { Animatable(if (isReduceMotion) 1f else 0f) }
            LaunchedEffect(currentKey, isReduceMotion) {
                if (isReduceMotion) {
                    staggerAnim.snapTo(1f)
                } else {
                    staggerAnim.snapTo(0f)
                    staggerAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 560, easing = LinearEasing)
                    )
                }
            }

            val backdropUrl = heroBackdropUrlFor(currentItem, meta.backdropUrl)
            val backdropRequest = remember(backdropUrl) {
                backdropUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .allowRgb565(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(1280, 720)
                        .scale(Scale.FILL)
                        .build()
                }
            }
            val logoRequest = remember(meta.logoUrl) {
                meta.logoUrl?.let { url ->
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(640, 200)
                        .build()
                }
            }

            val primaryGenre = meta.genres.firstOrNull { it.isNotBlank() }
            val cert = (credits.certification ?: meta.certification)?.takeIf { it.isNotBlank() }
            val runtimeOrSeasons = (credits.runtimeOrSeasons ?: meta.runtimeOrSeasons)?.takeIf { it.isNotBlank() }
            val vote = currentItem.voteAverage?.takeIf { it > 0.0 }
            val ratingLabel = vote?.let { String.format(Locale.US, "%.1f", it) }
            val synopsis = (meta.overview ?: currentItem.overview).orEmpty().trim()
            val starring = credits.starring.ifEmpty { meta.starring }.take(3)
            val resolvedEyebrow = eyebrowLabel.ifBlank {
                if (currentItem.resolvedMediaType == MediaType.TV) "SERIES" else "FILM"
            }

            val logoMaxHeight = if (isCompactHeight) 52.dp else 76.dp
            val buttonRowReserve = if (hasResume) 82.dp else 64.dp
            val slideOffsetPx = with(density) { 16.dp.toPx() }

            Box(modifier = Modifier.fillMaxSize()) {
                // Full-width backdrop image with slow Ken Burns zoom on GPU layer
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (!isReduceMotion) {
                                val p = kenBurnsProgress.value.coerceIn(0f, 1f)
                                val zoom = 1.0f + 0.085f * p
                                scaleX = zoom
                                scaleY = zoom
                                translationX = panDirX * (size.width * 0.018f) * p
                                translationY = panDirY * (size.height * 0.012f) * p
                            }
                        }
                ) {
                    if (backdropRequest != null) {
                        val painter = rememberAsyncImagePainter(model = backdropRequest)
                        if (painter.state is AsyncImagePainter.State.Error) {
                            PosterFallbackBox(title = currentItem.displayTitle)
                        } else {
                            Image(
                                painter = painter,
                                contentDescription = currentItem.displayTitle,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        PosterFallbackBox(title = currentItem.displayTitle)
                    }
                }

                // Smooth Netflix-style edge fades blending seamlessly into page background
                Box(modifier = Modifier.fillMaxSize().background(NetflixLeftScrim))
                Box(modifier = Modifier.fillMaxSize().background(NetflixVerticalScrim))

                // Left-aligned editorial content with staggered fade + slide entrance
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 9.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.56f)
                        .widthIn(max = 560.dp)
                        .padding(
                            start = horizontalPadding,
                            top = topClearance,
                            bottom = contentBottomInset + buttonRowReserve,
                            end = 20.dp
                        )
                ) {
                    // Stage 1: Minimalist brand eyebrow + Title logo
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 5.dp else 8.dp),
                        modifier = Modifier.graphicsLayer {
                            val raw = ((staggerAnim.value - 0.0f) / 0.56f).coerceIn(0f, 1f)
                            val eased = FastOutSlowInEasing.transform(raw)
                            alpha = eased
                            translationY = (1f - eased) * slideOffsetPx
                        }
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
                                text = resolvedEyebrow.uppercase(Locale.US),
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.6.sp,
                                maxLines = 1
                            )
                        }

                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .heightIn(max = logoMaxHeight)
                        ) {
                            val logoPainter = logoRequest?.let { rememberAsyncImagePainter(model = it) }
                            val isLogoReady = logoPainter?.state is AsyncImagePainter.State.Success
                            val logoAlpha by animateFloatAsState(
                                targetValue = if (isLogoReady) 1f else 0f,
                                animationSpec = tween(durationMillis = if (isReduceMotion) 0 else 180, easing = FastOutSlowInEasing),
                                label = "heroLogoAlpha"
                            )
                            if (!isLogoReady) {
                                NetflixHeroFallbackTitle(
                                    title = currentItem.displayTitle,
                                    isCompact = isCompactHeight
                                )
                            }
                            if (logoPainter != null && logoPainter.state !is AsyncImagePainter.State.Error) {
                                Image(
                                    painter = logoPainter,
                                    contentDescription = currentItem.displayTitle,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = logoMaxHeight)
                                        .graphicsLayer { alpha = logoAlpha }
                                )
                            }
                        }
                    }

                    // Stage 2: Crisp metadata row (year, genre, runtime, cert, rating)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val raw = ((staggerAnim.value - 0.16f) / 0.56f).coerceIn(0f, 1f)
                                val eased = FastOutSlowInEasing.transform(raw)
                                alpha = eased
                                translationY = (1f - eased) * (slideOffsetPx * 0.85f)
                            }
                    ) {
                        val metaParts = buildList {
                            if (currentItem.year.isNotBlank()) add(currentItem.year)
                            if (primaryGenre != null) add(primaryGenre)
                            if (runtimeOrSeasons != null) add(runtimeOrSeasons)
                        }
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString("  •  "),
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (cert != null) {
                            Text(
                                text = cert,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (ratingLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = NetflixStarGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = ratingLabel,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Stage 3: Synopsis & cast line
                    if (synopsis.isNotEmpty() || (starring.isNotEmpty() && !isCompactHeight)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.graphicsLayer {
                                val raw = ((staggerAnim.value - 0.30f) / 0.56f).coerceIn(0f, 1f)
                                val eased = FastOutSlowInEasing.transform(raw)
                                alpha = eased
                                translationY = (1f - eased) * (slideOffsetPx * 0.72f)
                            }
                        ) {
                            if (synopsis.isNotEmpty()) {
                                Text(
                                    text = synopsis,
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = if (isCompactHeight) 13.sp else 14.5.sp,
                                    lineHeight = if (isCompactHeight) 18.sp else 20.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (starring.isNotEmpty() && !isCompactHeight) {
                                Text(
                                    text = "Starring ${starring.joinToString(", ")}",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Stage 4: Action row kept outside Crossfade for steady D-pad focus, fading & sliding in slightly after title/metadata
        val buttonsSlidePx = with(density) { 10.dp.toPx() }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = horizontalPadding, bottom = contentBottomInset)
                .graphicsLayer {
                    val b = buttonsEntrance.value.coerceIn(0f, 1f)
                    alpha = b
                    translationY = (1f - b) * buttonsSlidePx
                }
        ) {
            if (hasResume && progressItem != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.28f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressItem.progressFraction.toFloat().coerceIn(0.04f, 1f))
                                .background(cineAccent)
                        )
                    }
                    val remainingMin = (((progressItem.durationSeconds - progressItem.positionSeconds).coerceAtLeast(0.0)) / 60.0).roundToInt()
                    if (remainingMin > 0) {
                        Text(
                            text = "${remainingMin}m remaining",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NetflixHeroButton(
                    text = if (hasResume) "Resume" else "Play",
                    icon = Icons.Default.PlayArrow,
                    isPrimary = true,
                    isFocused = isHeroFocused && focusedButtonIndex == 0,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickPlay
                )
                NetflixHeroButton(
                    text = if (inWatchlist) "In My List" else "My List",
                    icon = if (inWatchlist) Icons.Default.Check else Icons.Default.Add,
                    isPrimary = false,
                    isFocused = isHeroFocused && focusedButtonIndex == 1,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickToggleWatchlist
                )
                NetflixHeroButton(
                    text = "Details",
                    icon = Icons.Default.Info,
                    isPrimary = false,
                    isFocused = isHeroFocused && focusedButtonIndex == 2,
                    allowNativeFocus = allowNativeFocus,
                    isCompact = isCompactHeight,
                    onClick = onClickDetails
                )
            }
        }

        // Thin GPU-driven progress indicator along the bottom edge showing time left before the next movie
        if (heroItems.size > 1 && onAutoAdvance != null) {
            val activeAccent = cineAccent
            val progressBrush = remember(activeAccent) {
                Brush.horizontalGradient(
                    colors = listOf(activeAccent, lerp(activeAccent, Color.White, 0.25f))
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = progressAnim.value.coerceIn(0f, 1f)
                        }
                        .background(progressBrush)
                )
            }
        }
    }
}

@Composable
private fun NetflixHeroFallbackTitle(
    title: String,
    isCompact: Boolean
) {
    Text(
        text = title,
        color = Color.White,
        fontSize = if (isCompact) 30.sp else 42.sp,
        lineHeight = if (isCompact) 34.sp else 46.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.8).sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.75f),
                offset = Offset(0f, 3f),
                blurRadius = 10f
            )
        )
    )
}

@Composable
private fun NetflixHeroButton(
    text: String,
    icon: ImageVector,
    isPrimary: Boolean,
    isFocused: Boolean,
    allowNativeFocus: Boolean,
    isCompact: Boolean,
    onClick: () -> Unit
) {
    var nativeFocused by remember { mutableStateOf(false) }
    val effectiveFocused = isFocused || (allowNativeFocus && nativeFocused)
    val shape = RoundedCornerShape(6.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            isPrimary -> Color.White
            effectiveFocused -> NetflixSecondaryFocused
            else -> NetflixSecondarySurface
        },
        animationSpec = tween(durationMillis = 120),
        label = "netflixHeroBtnBg"
    )
    val contentColor = if (isPrimary) NetflixPlayDark else Color.White
    val borderWidth = if (effectiveFocused) 2.5.dp else 0.dp
    val borderColor = if (effectiveFocused) {
        if (isPrimary) cineAccent else Color.White
    } else {
        Color.Transparent
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                val s = if (effectiveFocused) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .height(if (isCompact) 38.dp else 44.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, shape)
                else Modifier
            )
            .focusProperties { canFocus = allowNativeFocus }
            .onFocusChanged { if (allowNativeFocus) nativeFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = if (isPrimary) 24.dp else 20.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(if (isPrimary) 22.dp else 20.dp)
        )
        Text(
            text = text,
            color = contentColor,
            fontSize = if (isCompact) 13.5.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Lightweight, lifecycle-aware timer that automatically pauses when the app moves
 * to the background or when the hero goes off-screen.
 */
@Composable
fun rememberHeroAutoRotate(
    isRunning: Boolean,
    intervalMs: Long = HERO_DEFAULT_ROTATE_INTERVAL_MS,
    resetKey: Any?,
    onElapsed: () -> Unit
) {
    val isAppInForeground = rememberIsAppInForeground()
    val latestOnElapsed by rememberUpdatedState(onElapsed)
    LaunchedEffect(isRunning, isAppInForeground, intervalMs, resetKey) {
        if (!isRunning || !isAppInForeground) return@LaunchedEffect
        delay(intervalMs)
        latestOnElapsed()
    }
}
