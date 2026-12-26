package com.cinevault.tv.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import com.cinevault.tv.model.MediaItem
import kotlinx.coroutines.delay

/**
 * Stable identity key for a poster item across recompositions, list updates, and navigation.
 */
fun stableMediaKey(item: MediaItem): String = "${item.resolvedMediaType.rawValue}:${item.id}"

/**
 * Saveable focus & scroll memory shared by poster grids, horizontal rows, and overlays.
 * Remembers items by stable key (mediaType:id) with fallback index so removed items
 * (such as Continue Watching titles finished in the player) cleanly focus the nearest neighbor.
 */
@Stable
class PosterFocusMemory(
    initialItemKey: String? = null,
    initialRowKey: String? = null,
    initialIndex: Int = -1,
    initialRowIndex: Int = 0,
    initialPendingRestore: Boolean = false
) {
    var lastItemKey by mutableStateOf(initialItemKey)
        private set
    var lastRowKey by mutableStateOf(initialRowKey)
        private set
    var lastIndex by mutableIntStateOf(initialIndex)
        private set
    var lastRowIndex by mutableIntStateOf(initialRowIndex)
        private set
    var hasPendingRestore by mutableStateOf(initialPendingRestore)
        private set

    // Preserves horizontal scroll (firstVisibleItemIndex, scrollOffset) per row id
    val rowScrollPositions = mutableStateMapOf<String, Pair<Int, Int>>()

    fun recordSelection(
        item: MediaItem,
        index: Int,
        rowKey: String? = null,
        rowIndex: Int = 0
    ) {
        recordSelection(
            itemKey = stableMediaKey(item),
            index = index,
            rowKey = rowKey,
            rowIndex = rowIndex
        )
    }

    fun recordSelection(
        itemKey: String,
        index: Int,
        rowKey: String? = null,
        rowIndex: Int = 0
    ) {
        lastItemKey = itemKey
        lastRowKey = rowKey
        lastIndex = index
        lastRowIndex = rowIndex
        hasPendingRestore = true
    }

    fun saveRowScroll(rowKey: String, listState: LazyListState) {
        rowScrollPositions[rowKey] = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }

    fun clearPending() {
        hasPendingRestore = false
    }

    fun resolveTargetIndex(
        items: List<MediaItem>,
        keySelector: (MediaItem) -> String = ::stableMediaKey
    ): Int? {
        if (items.isEmpty()) return null
        val targetKey = lastItemKey
        if (targetKey != null) {
            val exact = items.indexOfFirst { keySelector(it) == targetKey }
            if (exact >= 0) return exact
        }
        if (lastIndex >= 0) {
            return lastIndex.coerceIn(0, items.lastIndex)
        }
        return null
    }

    fun resolveTargetIndexByKeys(keys: List<String>): Int? {
        if (keys.isEmpty()) return null
        val targetKey = lastItemKey
        if (targetKey != null) {
            val exact = keys.indexOf(targetKey)
            if (exact >= 0) return exact
        }
        if (lastIndex >= 0) {
            return lastIndex.coerceIn(0, keys.lastIndex)
        }
        return null
    }

    companion object {
        val Saver: Saver<PosterFocusMemory, Any> = listSaver(
            save = { mem ->
                val encodedRows = mem.rowScrollPositions.entries.joinToString(";") { (k, v) ->
                    "${k.replace(";", "").replace("=", "")}=${v.first},${v.second}"
                }
                listOf(
                    mem.lastItemKey ?: "",
                    mem.lastRowKey ?: "",
                    mem.lastIndex,
                    mem.lastRowIndex,
                    mem.hasPendingRestore,
                    encodedRows
                )
            },
            restore = { saved ->
                val itemKey = (saved.getOrNull(0) as? String)?.takeIf { it.isNotEmpty() }
                val rowKey = (saved.getOrNull(1) as? String)?.takeIf { it.isNotEmpty() }
                val idx = (saved.getOrNull(2) as? Int) ?: -1
                val rIdx = (saved.getOrNull(3) as? Int) ?: 0
                val pending = (saved.getOrNull(4) as? Boolean) ?: false
                val mem = PosterFocusMemory(
                    initialItemKey = itemKey,
                    initialRowKey = rowKey,
                    initialIndex = idx,
                    initialRowIndex = rIdx,
                    initialPendingRestore = pending
                )
                val encodedRows = saved.getOrNull(5) as? String
                if (!encodedRows.isNullOrBlank()) {
                    encodedRows.split(";").forEach { entry ->
                        val eq = entry.indexOf('=')
                        if (eq > 0) {
                            val key = entry.substring(0, eq)
                            val vals = entry.substring(eq + 1).split(",")
                            val fi = vals.getOrNull(0)?.toIntOrNull()
                            val so = vals.getOrNull(1)?.toIntOrNull()
                            if (fi != null && so != null) {
                                mem.rowScrollPositions[key] = fi to so
                            }
                        }
                    }
                }
                mem
            }
        )
    }
}

@Composable
fun rememberPosterFocusMemory(scopeKey: String = "default"): PosterFocusMemory {
    return rememberSaveable(scopeKey, saver = PosterFocusMemory.Saver) {
        PosterFocusMemory()
    }
}

/**
 * Provides a stable [FocusRequester] per item key without allocating inside Lazy layouts.
 */
@Composable
fun rememberItemFocusRequesters(resetKey: Any? = Unit): MutableMap<String, FocusRequester> {
    return remember(resetKey) { LinkedHashMap() }
}

fun MutableMap<String, FocusRequester>.requesterFor(key: String): FocusRequester {
    return getOrPut(key) { FocusRequester() }
}

/**
 * Restores both vertical scroll position and D-pad focus inside a [LazyVerticalGrid]
 * when returning from Details, Player, or an overlay without flashing focus elsewhere.
 */
@Composable
fun RestoreGridFocusEffect(
    isActive: Boolean,
    memory: PosterFocusMemory,
    gridState: LazyGridState,
    itemKeys: List<String>,
    requesters: Map<String, FocusRequester>,
    gridIndexOffset: Int = 0
) {
    LaunchedEffect(isActive, memory.hasPendingRestore, itemKeys.size) {
        if (!isActive || !memory.hasPendingRestore || itemKeys.isEmpty()) return@LaunchedEffect
        val targetIdx = memory.resolveTargetIndexByKeys(itemKeys) ?: run {
            memory.clearPending()
            return@LaunchedEffect
        }
        val targetKey = itemKeys[targetIdx]
        val absoluteGridIdx = targetIdx + gridIndexOffset
        val isVisible = gridState.layoutInfo.visibleItemsInfo.any { it.index == absoluteGridIdx }
        if (!isVisible) {
            runCatching { gridState.scrollToItem(absoluteGridIdx) }
        }
        for (attempt in 0 until 12) {
            withFrameNanos { }
            val requester = requesters[targetKey]
            val ok = if (requester != null) {
                runCatching {
                    requester.requestFocus()
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (ok) {
                memory.clearPending()
                return@LaunchedEffect
            }
            delay(25L)
        }
        memory.clearPending()
    }
}

/**
 * Restores both scroll position and D-pad focus inside a [LazyColumn] / [LazyRow]
 * when returning from Details, Player, or an overlay without flashing focus elsewhere.
 */
@Composable
fun RestoreListFocusEffect(
    isActive: Boolean,
    memory: PosterFocusMemory,
    listState: LazyListState,
    itemKeys: List<String>,
    requesters: Map<String, FocusRequester>,
    listIndexForItem: (Int) -> Int = { it }
) {
    LaunchedEffect(isActive, memory.hasPendingRestore, itemKeys.size) {
        if (!isActive || !memory.hasPendingRestore || itemKeys.isEmpty()) return@LaunchedEffect
        val targetIdx = memory.resolveTargetIndexByKeys(itemKeys) ?: run {
            memory.clearPending()
            return@LaunchedEffect
        }
        val targetKey = itemKeys[targetIdx]
        val targetListIdx = listIndexForItem(targetIdx)
        val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetListIdx }
        if (!isVisible) {
            runCatching { listState.scrollToItem(targetListIdx) }
        }
        for (attempt in 0 until 12) {
            withFrameNanos { }
            val requester = requesters[targetKey]
            val ok = if (requester != null) {
                runCatching {
                    requester.requestFocus()
                    true
                }.getOrDefault(false)
            } else {
                false
            }
            if (ok) {
                memory.clearPending()
                return@LaunchedEffect
            }
            delay(25L)
        }
        memory.clearPending()
    }
}
