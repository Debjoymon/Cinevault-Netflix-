package com.cinevault.tv.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.model.StreamingPlatformCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class PlatformProfilePrefs(
    val openCounts: Map<String, Int> = emptyMap(),
    val manualOrder: List<String>? = null,
    val hiddenIds: Set<String> = emptySet()
) {
    val isManualOrder: Boolean get() = manualOrder != null
}

/**
 * Per-profile persistence for Streaming Platforms ordering and visibility:
 * - Tracks open counts per profile for automatic "most opened first" ordering.
 * - Supports a manual custom order (overriding automatic sorting) and hidden platforms
 *   configured from Settings.
 * - Open-count increments deliberately do NOT bump [settingsRevision], so the Home row
 *   never reorders while on screen and only applies updated open counts next time Home opens.
 */
class StreamingPlatformPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "cinevault_platform_prefs",
        Context.MODE_PRIVATE
    )
    private val lock = Any()
    private val cache = HashMap<String, PlatformProfilePrefs>()

    private val _settingsRevision = MutableStateFlow(0)
    val settingsRevision: StateFlow<Int> = _settingsRevision.asStateFlow()

    fun getPrefs(profileId: String): PlatformProfilePrefs = synchronized(lock) {
        loadLocked(profileId)
    }

    fun recordPlatformOpen(profileId: String, platformId: String) {
        if (platformId.isBlank()) return
        synchronized(lock) {
            val current = loadLocked(profileId)
            val nextCounts = LinkedHashMap(current.openCounts)
            nextCounts[platformId] = (nextCounts[platformId] ?: 0) + 1
            val updated = current.copy(openCounts = nextCounts)
            cache[profileId] = updated
            saveCountsLocked(profileId, nextCounts)
        }
    }

    fun resolveOrderedPlatforms(
        profileId: String,
        includeHidden: Boolean = false,
        allPlatforms: List<StreamingPlatform> = StreamingPlatformCatalog.platforms
    ): List<StreamingPlatform> {
        val current = getPrefs(profileId)
        val orderedAll = resolveAllOrdered(current, allPlatforms)
        return if (includeHidden || current.hiddenIds.isEmpty()) {
            orderedAll
        } else {
            orderedAll.filterNot { current.hiddenIds.contains(it.id) }
        }
    }

    fun movePlatform(profileId: String, platformId: String, delta: Int) {
        if (delta == 0) return
        val changed = synchronized(lock) {
            val current = loadLocked(profileId)
            val orderedIds = resolveAllOrdered(current, StreamingPlatformCatalog.platforms)
                .mapTo(ArrayList(StreamingPlatformCatalog.platforms.size)) { it.id }
            val fromIndex = orderedIds.indexOf(platformId)
            if (fromIndex < 0) return@synchronized false
            val toIndex = (fromIndex + delta).coerceIn(0, orderedIds.lastIndex)
            if (toIndex == fromIndex) return@synchronized false
            val moved = orderedIds.removeAt(fromIndex)
            orderedIds.add(toIndex, moved)
            val updated = current.copy(manualOrder = orderedIds.toList())
            cache[profileId] = updated
            saveManualOrderLocked(profileId, updated.manualOrder)
            true
        }
        if (changed) {
            _settingsRevision.value++
        }
    }

    fun toggleHidden(profileId: String, platformId: String) {
        if (platformId.isBlank()) return
        synchronized(lock) {
            val current = loadLocked(profileId)
            val nextHidden = LinkedHashSet(current.hiddenIds)
            if (!nextHidden.add(platformId)) {
                nextHidden.remove(platformId)
            }
            val updated = current.copy(hiddenIds = nextHidden.toSet())
            cache[profileId] = updated
            saveHiddenLocked(profileId, updated.hiddenIds)
        }
        _settingsRevision.value++
    }

    fun resetToAutomaticOrder(profileId: String) {
        val changed = synchronized(lock) {
            val current = loadLocked(profileId)
            if (current.manualOrder == null) return@synchronized false
            val updated = current.copy(manualOrder = null)
            cache[profileId] = updated
            saveManualOrderLocked(profileId, null)
            true
        }
        if (changed) {
            _settingsRevision.value++
        }
    }

    fun showAllPlatforms(profileId: String) {
        val changed = synchronized(lock) {
            val current = loadLocked(profileId)
            if (current.hiddenIds.isEmpty()) return@synchronized false
            val updated = current.copy(hiddenIds = emptySet())
            cache[profileId] = updated
            saveHiddenLocked(profileId, emptySet())
            true
        }
        if (changed) {
            _settingsRevision.value++
        }
    }

    private fun resolveAllOrdered(
        current: PlatformProfilePrefs,
        allPlatforms: List<StreamingPlatform>
    ): List<StreamingPlatform> {
        val manual = current.manualOrder
        if (manual != null) {
            val byId = allPlatforms.associateBy { it.id }
            val result = ArrayList<StreamingPlatform>(allPlatforms.size)
            val seen = HashSet<String>(allPlatforms.size)
            for (id in manual) {
                val p = byId[id]
                if (p != null && seen.add(id)) {
                    result.add(p)
                }
            }
            for (p in allPlatforms) {
                if (seen.add(p.id)) {
                    result.add(p)
                }
            }
            return result
        }
        if (current.openCounts.isEmpty()) {
            return allPlatforms
        }
        // Kotlin's sortedByDescending is stable: ties preserve default catalog order.
        return allPlatforms.sortedByDescending { current.openCounts[it.id] ?: 0 }
    }

    private fun loadLocked(profileId: String): PlatformProfilePrefs {
        cache[profileId]?.let { return it }
        val suffix = profileSuffix(profileId)
        val counts = parseCounts(prefs.getString("$KEY_COUNTS$suffix", null))
        val manual = parseStringList(prefs.getString("$KEY_MANUAL_ORDER$suffix", null))
        val hidden = parseStringSet(prefs.getString("$KEY_HIDDEN$suffix", null))
        return PlatformProfilePrefs(
            openCounts = counts,
            manualOrder = manual,
            hiddenIds = hidden
        ).also { cache[profileId] = it }
    }

    private fun saveCountsLocked(profileId: String, counts: Map<String, Int>) {
        val suffix = profileSuffix(profileId)
        val obj = JSONObject()
        counts.forEach { (id, count) ->
            if (count > 0) obj.put(id, count)
        }
        prefs.edit().putString("$KEY_COUNTS$suffix", obj.toString()).apply()
    }

    private fun saveManualOrderLocked(profileId: String, order: List<String>?) {
        val suffix = profileSuffix(profileId)
        val editor = prefs.edit()
        if (order == null) {
            editor.remove("$KEY_MANUAL_ORDER$suffix")
        } else {
            val arr = JSONArray()
            order.forEach { arr.put(it) }
            editor.putString("$KEY_MANUAL_ORDER$suffix", arr.toString())
        }
        editor.apply()
    }

    private fun saveHiddenLocked(profileId: String, hiddenIds: Set<String>) {
        val suffix = profileSuffix(profileId)
        val editor = prefs.edit()
        if (hiddenIds.isEmpty()) {
            editor.remove("$KEY_HIDDEN$suffix")
        } else {
            val arr = JSONArray()
            hiddenIds.forEach { arr.put(it) }
            editor.putString("$KEY_HIDDEN$suffix", arr.toString())
        }
        editor.apply()
    }

    private fun parseCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optInt(key, 0)
                if (value > 0) {
                    result[key] = value
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun parseStringList(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrNull()
    }

    private fun parseStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val set = LinkedHashSet<String>(arr.length())
            for (idx in 0 until arr.length()) {
                val value = arr.optString(idx)
                if (value.isNotBlank()) set.add(value)
            }
            set
        }.getOrDefault(emptySet())
    }

    companion object {
        private const val KEY_COUNTS = "open_counts"
        private const val KEY_MANUAL_ORDER = "manual_order"
        private const val KEY_HIDDEN = "hidden_ids"
    }
}
