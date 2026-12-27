package com.cinevault.tv.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import com.cinevault.tv.model.EpisodeItem
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.PersonDetail
import com.cinevault.tv.model.TitleReview
import com.cinevault.tv.network.StreamingPlatformFeed
import com.cinevault.tv.network.StreamingPlatformRow
import kotlinx.coroutines.delay

/**
 * Guards a screen's saved focus key against being overwritten by Android TV's automatic
 * frame-0 focus assignment (e.g. item #0 or a top header) before the screen's restoration
 * coroutine moves focus back to the exact saved item.
 */
class PendingFocusRestoreGuard(initialPendingKey: String? = null) {
    var pendingKey: String? = initialPendingKey
        private set

    val isRestoring: Boolean
        get() = pendingKey != null

    fun arm(key: String?) {
        pendingKey = key
    }

    /**
     * Returns true if this focus event should be recorded as the user's new last-focused item.
     * While a restoration is pending, only the expected target key is accepted (clearing the guard);
     * stray focus on any other item is ignored so the saved key is never clobbered.
     */
    fun shouldRecordFocus(itemKey: String): Boolean {
        val target = pendingKey ?: return true
        if (target == itemKey) {
            pendingKey = null
            return true
        }
        return false
    }

    fun markRestored() {
        pendingKey = null
    }
}

/**
 * Repeatedly attempts to focus [focusRequester] across layout/animation frames until it succeeds
 * or [maxAttempts] elapses. Prevents silent one-shot focus drops during route transitions or
 * lazy list re-attachment.
 */
suspend fun requestFocusWithRetry(
    focusRequester: FocusRequester,
    maxAttempts: Int = 20,
    delayMs: Long = 25L,
    isStillValid: () -> Boolean = { true }
): Boolean {
    for (attempt in 0 until maxAttempts) {
        withFrameNanos { }
        if (!isStillValid()) return false
        val focused = runCatching {
            focusRequester.requestFocus()
            true
        }.getOrDefault(false)
        if (focused) return true
        if (attempt + 1 < maxAttempts) {
            delay(delayMs)
        }
    }
    return false
}

/**
 * Scrolls [LazyGridState] to [index] ONLY if [index] is not already visible in the viewport.
 * Preserves exact scroll offset on Back instead of yanking the focused item to the top edge.
 */
suspend fun LazyGridState.scrollIfNeededForFocus(index: Int) {
    if (index < 0) return
    if (layoutInfo.visibleItemsInfo.isEmpty()) {
        withFrameNanos { }
    }
    val alreadyVisible = layoutInfo.visibleItemsInfo.any { it.index == index }
    if (!alreadyVisible) {
        scrollToItem(index)
        withFrameNanos { }
    }
}

/**
 * Scrolls [LazyListState] to [index] ONLY if [index] is not already visible in the viewport.
 * Preserves exact scroll offset on Back instead of yanking the focused item to the top edge.
 */
suspend fun LazyListState.scrollIfNeededForFocus(index: Int) {
    if (index < 0) return
    if (layoutInfo.visibleItemsInfo.isEmpty()) {
        withFrameNanos { }
    }
    val alreadyVisible = layoutInfo.visibleItemsInfo.any { it.index == index }
    if (!alreadyVisible) {
        scrollToItem(index)
        withFrameNanos { }
    }
}

data class PagedMediaSnapshot(
    val filterKey: String,
    val items: List<MediaItem>,
    val page: Int,
    val canLoadMore: Boolean
)

data class SearchSessionSnapshot(
    val criteriaKey: String,
    val results: List<MediaItem>,
    val currentPage: Int,
    val canLoadMore: Boolean,
    val recommendations: List<MediaItem>,
    val recommendationsPage: Int,
    val recommendationsHasMore: Boolean
)

data class PersonSessionSnapshot(
    val person: PersonDetail,
    val movies: List<MediaItem>,
    val shows: List<MediaItem>,
    val directing: List<MediaItem>
)

data class ReviewsSessionSnapshot(
    val reviews: List<TitleReview>,
    val page: Int,
    val hasMore: Boolean
)

data class PlatformHubSessionSnapshot(
    val feed: StreamingPlatformFeed,
    val rows: List<StreamingPlatformRow>,
    val region: String
)

/**
 * Lightweight bounded in-memory session cache so paginated grids, filmographies, episodes,
 * and hub rows survive AnimatedContent disposal during forward/back navigation.
 * Eliminates loading-spinner flashes and preserves page 2+ items on frame 0 of Back return,
 * allowing exact focus restoration to any scrolled item without jumping to the top.
 */
object ScreenSessionCache {
    private const val MAX_ENTRIES = 24

    private fun <V> lruMap(): LinkedHashMap<String, V> =
        object : LinkedHashMap<String, V>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean =
                size > MAX_ENTRIES
        }

    private val lock = Any()
    private val pagedMedia = lruMap<PagedMediaSnapshot>()
    private val searchSessions = lruMap<SearchSessionSnapshot>()
    private val personSessions = lruMap<PersonSessionSnapshot>()
    private val reviewsSessions = lruMap<ReviewsSessionSnapshot>()
    private val episodesSessions = lruMap<List<EpisodeItem>>()
    private val platformHubs = lruMap<PlatformHubSessionSnapshot>()

    fun getPagedMedia(key: String): PagedMediaSnapshot? = synchronized(lock) { pagedMedia[key] }
    fun putPagedMedia(key: String, snapshot: PagedMediaSnapshot) = synchronized(lock) { pagedMedia[key] = snapshot }

    fun getSearch(key: String = "default"): SearchSessionSnapshot? = synchronized(lock) { searchSessions[key] }
    fun putSearch(snapshot: SearchSessionSnapshot, key: String = "default") = synchronized(lock) { searchSessions[key] = snapshot }

    fun getPerson(personId: Int): PersonSessionSnapshot? = synchronized(lock) { personSessions["person_$personId"] }
    fun putPerson(personId: Int, snapshot: PersonSessionSnapshot) = synchronized(lock) { personSessions["person_$personId"] = snapshot }

    fun getReviews(mediaKey: String): ReviewsSessionSnapshot? = synchronized(lock) { reviewsSessions[mediaKey] }
    fun putReviews(mediaKey: String, snapshot: ReviewsSessionSnapshot) = synchronized(lock) { reviewsSessions[mediaKey] = snapshot }

    fun getEpisodes(mediaKey: String, season: Int): List<EpisodeItem>? = synchronized(lock) { episodesSessions["${mediaKey}_s$season"] }
    fun putEpisodes(mediaKey: String, season: Int, episodes: List<EpisodeItem>) = synchronized(lock) { episodesSessions["${mediaKey}_s$season"] = episodes }

    fun getPlatformHub(key: String): PlatformHubSessionSnapshot? = synchronized(lock) { platformHubs[key] }
    fun putPlatformHub(key: String, snapshot: PlatformHubSessionSnapshot) = synchronized(lock) { platformHubs[key] = snapshot }

    fun clearAll() = synchronized(lock) {
        pagedMedia.clear()
        searchSessions.clear()
        personSessions.clear()
        reviewsSessions.clear()
        episodesSessions.clear()
        platformHubs.clear()
    }
}
