package com.cinevault.tv.data

import android.content.Context
import com.cinevault.tv.model.InstalledAddon
import com.cinevault.tv.model.LastPlayedStreamRecord
import com.cinevault.tv.model.LibraryEntry
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.RecentHistoryItem
import com.cinevault.tv.model.StremioManifest
import com.cinevault.tv.model.WatchTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI
import java.util.concurrent.Executors

enum class LibraryTabKind(val label: String) {
    WATCHLIST("Watchlist"),
    FAVORITES("Favorites"),
    WATCHED("Watched"),
    RECENT("Recent")
}

enum class LibrarySortMode(val label: String) {
    RECENT("Recently Updated"),
    RATING("Highest Rated"),
    YEAR("Release Year")
}

class LibraryStore(
    context: Context,
    private val watchNextManagerProvider: () -> WatchNextManager? = { null }
) {
    private val appContext = context.applicationContext
    private val prefs by lazy { appContext.getSharedPreferences("cinevault_library", Context.MODE_PRIVATE) }
    private val watchNextManager: WatchNextManager?
        get() = watchNextManagerProvider()
    private val json by lazy {
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    // Single-threaded background executor preserves strict write ordering without blocking the main thread.
    private val ioScope by lazy {
        CoroutineScope(
            SupervisorJob() + Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "CineVault-LibraryIO").apply { isDaemon = true }
            }.asCoroutineDispatcher()
        )
    }

    private val stateLock = Any()
    private val initialProfileId = ProfileStore(appContext).activeId
    @Volatile private var suffix = profileSuffix(initialProfileId)
    private var switchGeneration = 0L

    private val _activeProfileId = MutableStateFlow(initialProfileId)
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    fun switchProfile(id: String) {
        val newSuffix = profileSuffix(id)
        val gen = synchronized(stateLock) {
            switchGeneration++
            suffix = newSuffix
            _activeProfileId.value = id
            _entries.value = emptyMap()
            _recentHistory.value = emptyList()
            _continueWatching.value = emptyList()
            _recentSearches.value = emptyList()
            _dismissedIds.value = emptySet()
            _watchedEpisodes.value = emptySet()
            _lastPlayedStreams.value = emptyMap()
            _titleZoomFill.value = emptyMap()
            entriesDirty = false
            recentDirty = false
            continueDirty = false
            searchesDirty = false
            watchedEpisodesDirty = false
            lastPlayedStreamsDirty = false
            titleZoomFillDirty = false
            _isHydrated.value = false
            switchGeneration
        }
        // Queued on the single-threaded ioScope so pending writes for the previous profile finish first.
        ioScope.launch {
            val loadedEntries = loadEntries(newSuffix)
            val loadedRecent = loadRecent(newSuffix)
            val loadedContinue = loadContinueWatching(newSuffix)
            val loadedSearches = loadSearches(newSuffix)
            val loadedDismissed = loadDismissed(newSuffix)
            val loadedWatchedEpisodes = loadWatchedEpisodes(newSuffix)
            val loadedLastPlayed = loadLastPlayedStreams(newSuffix)
            val loadedTitleZoomFill = loadTitleZoomFill(newSuffix)
            val watchNextSnapshot: List<PlaybackProgressItem>? = synchronized(stateLock) {
                if (switchGeneration != gen) {
                    null
                } else {
                    if (!entriesDirty) _entries.value = loadedEntries
                    if (!recentDirty) _recentHistory.value = loadedRecent
                    if (!continueDirty) _continueWatching.value = loadedContinue
                    if (!searchesDirty) _recentSearches.value = loadedSearches
                    _dismissedIds.value = loadedDismissed
                    if (!watchedEpisodesDirty) _watchedEpisodes.value = loadedWatchedEpisodes
                    if (!lastPlayedStreamsDirty) _lastPlayedStreams.value = loadedLastPlayed
                    if (!titleZoomFillDirty) _titleZoomFill.value = loadedTitleZoomFill
                    _isHydrated.value = true
                    _continueWatching.value
                }
            }
            if (watchNextSnapshot != null) {
                watchNextManager?.replaceAllWatchNext(watchNextSnapshot)
            }
        }
    }

    fun deleteProfileData(id: String) {
        if (id == MAIN_PROFILE) return
        ioScope.launch {
            val editor = prefs.edit()
            prefs.all.keys.filter { it.endsWith(profileSuffix(id)) }.forEach { editor.remove(it) }
            editor.apply()
        }
    }
    private var entriesDirty = false
    private var recentDirty = false
    private var continueDirty = false
    private var searchesDirty = false
    private var addonsDirty = false
    private var watchedEpisodesDirty = false
    private var lastPlayedStreamsDirty = false
    private var titleZoomFillDirty = false

    private val entriesKey get() = "cinevault.tv.library.entries.v1" + suffix
    private val recentKey get() = "cinevault.tv.library.recent.v1" + suffix
    private val continueWatchingKey get() = "cinevault.tv.library.continueWatching.v1" + suffix
    private val searchesKey get() = "cinevault.tv.searches.v1" + suffix
    private val addonsKey = "cinevault.tv.addons.v1"
    private val watchedEpisodesKey get() = "cinevault.tv.library.watchedEpisodes.v1" + suffix
    private val lastPlayedStreamsKey get() = "cinevault.tv.library.lastPlayedStreams.v1" + suffix
    private val titleZoomFillKey get() = "cinevault.tv.library.titleZoomFill.v1" + suffix

    private val _entries = MutableStateFlow<Map<String, LibraryEntry>>(emptyMap())
    val entries: StateFlow<Map<String, LibraryEntry>> = _entries.asStateFlow()

    private val _recentHistory = MutableStateFlow<List<RecentHistoryItem>>(emptyList())
    val recentHistory: StateFlow<List<RecentHistoryItem>> = _recentHistory.asStateFlow()

    private val _continueWatching = MutableStateFlow<List<PlaybackProgressItem>>(emptyList())
    val continueWatching: StateFlow<List<PlaybackProgressItem>> = _continueWatching.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _addons = MutableStateFlow<List<InstalledAddon>>(emptyList())
    val addons: StateFlow<List<InstalledAddon>> = _addons.asStateFlow()

    private val _dismissedIds = MutableStateFlow<Set<String>>(emptySet())
    val dismissedIds: StateFlow<Set<String>> = _dismissedIds.asStateFlow()

    private val _watchedEpisodes = MutableStateFlow<Set<String>>(emptySet())
    val watchedEpisodes: StateFlow<Set<String>> = _watchedEpisodes.asStateFlow()

    private val _lastPlayedStreams = MutableStateFlow<Map<String, LastPlayedStreamRecord>>(emptyMap())
    val lastPlayedStreams: StateFlow<Map<String, LastPlayedStreamRecord>> = _lastPlayedStreams.asStateFlow()

    private val _titleZoomFill = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    private val _isHydrated = MutableStateFlow(false)
    val isHydrated: StateFlow<Boolean> = _isHydrated.asStateFlow()

    init {
        val (initGen, initSuffix) = synchronized(stateLock) { switchGeneration to suffix }
        ioScope.launch {
            val loadedEntries = loadEntries(initSuffix)
            val loadedRecent = loadRecent(initSuffix)
            val loadedContinue = loadContinueWatching(initSuffix)
            val loadedSearches = loadSearches(initSuffix)
            val loadedAddons = loadAddons()
            val loadedDismissed = loadDismissed(initSuffix)
            val loadedWatchedEpisodes = loadWatchedEpisodes(initSuffix)
            val loadedLastPlayed = loadLastPlayedStreams(initSuffix)
            val loadedTitleZoomFill = loadTitleZoomFill(initSuffix)
            synchronized(stateLock) {
                if (!addonsDirty) _addons.value = loadedAddons
                if (switchGeneration == initGen) {
                    if (!entriesDirty) _entries.value = loadedEntries
                    if (!recentDirty) _recentHistory.value = loadedRecent
                    if (!continueDirty) _continueWatching.value = loadedContinue
                    if (!searchesDirty) _recentSearches.value = loadedSearches
                    _dismissedIds.value = loadedDismissed
                    if (!watchedEpisodesDirty) _watchedEpisodes.value = loadedWatchedEpisodes
                    if (!lastPlayedStreamsDirty) _lastPlayedStreams.value = loadedLastPlayed
                    if (!titleZoomFillDirty) _titleZoomFill.value = loadedTitleZoomFill
                    _isHydrated.value = true
                }
            }
        }
    }

    private fun loadEntries(targetSuffix: String = suffix): Map<String, LibraryEntry> = runCatching {
        prefs.getString("cinevault.tv.library.entries.v1$targetSuffix", null)
            ?.let { json.decodeFromString<Map<String, LibraryEntry>>(it) }
    }.getOrNull() ?: emptyMap()

    private fun loadRecent(targetSuffix: String = suffix): List<RecentHistoryItem> = runCatching {
        prefs.getString("cinevault.tv.library.recent.v1$targetSuffix", null)
            ?.let { json.decodeFromString<List<RecentHistoryItem>>(it) }
    }.getOrNull() ?: emptyList()

    private fun loadContinueWatching(targetSuffix: String = suffix): List<PlaybackProgressItem> = runCatching {
        prefs.getString("cinevault.tv.library.continueWatching.v1$targetSuffix", null)
            ?.let { json.decodeFromString<List<PlaybackProgressItem>>(it) }
    }.getOrNull() ?: emptyList()

    private fun loadSearches(targetSuffix: String = suffix): List<String> = runCatching {
        prefs.getString("cinevault.tv.searches.v1$targetSuffix", null)
            ?.let { json.decodeFromString<List<String>>(it) }
    }.getOrNull() ?: emptyList()

    private fun loadAddons(): List<InstalledAddon> = runCatching {
        prefs.getString(addonsKey, null)?.let { json.decodeFromString<List<InstalledAddon>>(it) }
    }.getOrNull() ?: emptyList()

    private fun loadDismissed(targetSuffix: String = suffix): Set<String> = runCatching {
        prefs.getString("cinevault.tv.dismissed.v1$targetSuffix", null)
            ?.let { json.decodeFromString<Set<String>>(it) }
    }.getOrNull() ?: emptySet()

    private fun loadWatchedEpisodes(targetSuffix: String = suffix): Set<String> = runCatching {
        prefs.getString("cinevault.tv.library.watchedEpisodes.v1$targetSuffix", null)
            ?.let { json.decodeFromString<Set<String>>(it) }
    }.getOrNull() ?: emptySet()

    private fun loadLastPlayedStreams(targetSuffix: String = suffix): Map<String, LastPlayedStreamRecord> = runCatching {
        prefs.getString("cinevault.tv.library.lastPlayedStreams.v1$targetSuffix", null)
            ?.let { json.decodeFromString<Map<String, LastPlayedStreamRecord>>(it) }
    }.getOrNull() ?: emptyMap()

    private fun loadTitleZoomFill(targetSuffix: String = suffix): Map<String, Boolean> = runCatching {
        prefs.getString("cinevault.tv.library.titleZoomFill.v1$targetSuffix", null)
            ?.let { json.decodeFromString<Map<String, Boolean>>(it) }
    }.getOrNull() ?: emptyMap()

    private fun persistEntries(map: Map<String, LibraryEntry>) {
        synchronized(stateLock) { entriesDirty = true }
        val snapshot = map.toMap()
        val key = entriesKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    private fun persistRecent(list: List<RecentHistoryItem>) {
        synchronized(stateLock) { recentDirty = true }
        val snapshot = list.toList()
        val key = recentKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    private fun persistContinueWatching(list: List<PlaybackProgressItem>) {
        synchronized(stateLock) { continueDirty = true }
        val snapshot = list.toList()
        val key = continueWatchingKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    private fun persistSearches(list: List<String>) {
        synchronized(stateLock) { searchesDirty = true }
        val snapshot = list.toList()
        val key = searchesKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    private fun persistAddons(list: List<InstalledAddon>) {
        synchronized(stateLock) { addonsDirty = true }
        val snapshot = list.toList()
        ioScope.launch { prefs.edit().putString(addonsKey, json.encodeToString(snapshot)).apply() }
    }

    private fun persistWatchedEpisodes(keys: Set<String>) {
        synchronized(stateLock) { watchedEpisodesDirty = true }
        val snapshot = keys.toSet()
        val key = watchedEpisodesKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    private fun persistLastPlayedStreams(map: Map<String, LastPlayedStreamRecord>) {
        synchronized(stateLock) { lastPlayedStreamsDirty = true }
        val snapshot = map.toMap()
        val key = lastPlayedStreamsKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    private fun persistTitleZoomFill(map: Map<String, Boolean>) {
        synchronized(stateLock) { titleZoomFillDirty = true }
        val snapshot = map.toMap()
        val key = titleZoomFillKey
        ioScope.launch { prefs.edit().putString(key, json.encodeToString(snapshot)).apply() }
    }

    fun isTitleZoomedFill(tmdbId: Int, mediaType: MediaType): Boolean {
        if (tmdbId <= 0) return false
        return _titleZoomFill.value["${mediaType.rawValue}:$tmdbId"] == true
    }

    fun setTitleZoomedFill(tmdbId: Int, mediaType: MediaType, zoomedFill: Boolean) {
        if (tmdbId <= 0) return
        val key = "${mediaType.rawValue}:$tmdbId"
        val current = _titleZoomFill.value
        val updated = LinkedHashMap<String, Boolean>(current.size + 1)
        updated.putAll(current)
        if (zoomedFill) {
            updated.remove(key)
            updated[key] = true
        } else {
            updated.remove(key)
        }
        val trimmed = if (updated.size > 200) {
            updated.entries.toList().takeLast(200).associate { it.key to it.value }
        } else {
            updated
        }
        if (trimmed == current) return
        _titleZoomFill.value = trimmed
        persistTitleZoomFill(trimmed)
    }

    fun lastPlayedStreamKey(tmdbId: Int, mediaType: MediaType, season: Int?, episode: Int?): String =
        if (mediaType == MediaType.TV && season != null && episode != null) {
            "tv:$tmdbId:S${season}E${episode}"
        } else {
            "${mediaType.rawValue}:$tmdbId"
        }

    fun lastPlayedStream(
        tmdbId: Int,
        mediaType: MediaType,
        season: Int?,
        episode: Int?
    ): LastPlayedStreamRecord? {
        if (tmdbId <= 0) return null
        val key = lastPlayedStreamKey(tmdbId, mediaType, season, episode)
        _lastPlayedStreams.value[key]?.let { return it }
        // Fallback to existing Continue Watching entry so legacy items immediately match on resume
        val prog = savedProgress(tmdbId, mediaType, season, episode) ?: return null
        if (prog.streamURLString.isBlank()) return null
        return LastPlayedStreamRecord(
            streamUrl = prog.streamURLString,
            addonName = prog.streamTitle,
            updatedAtMillis = prog.updatedAtMillis
        )
    }

    fun recordLastPlayedStream(
        tmdbId: Int,
        mediaType: MediaType,
        season: Int?,
        episode: Int?,
        record: LastPlayedStreamRecord
    ) {
        if (tmdbId <= 0) return
        val key = lastPlayedStreamKey(tmdbId, mediaType, season, episode)
        val updated = LinkedHashMap<String, LastPlayedStreamRecord>(_lastPlayedStreams.value.size + 1)
        updated.putAll(_lastPlayedStreams.value)
        updated[key] = record
        val trimmed = if (updated.size > 100) {
            updated.entries
                .sortedByDescending { it.value.updatedAtMillis }
                .take(100)
                .associate { it.key to it.value }
        } else {
            updated
        }
        _lastPlayedStreams.value = trimmed
        persistLastPlayedStreams(trimmed)
    }

    fun episodeWatchKey(tmdbId: Int, season: Int, episode: Int): String = "$tmdbId:S${season}E${episode}"

    fun markSeasonWatched(tmdbId: Int, season: Int, episodeNumbers: List<Int>, watched: Boolean) {
        if (episodeNumbers.isEmpty()) return
        val seasonKeys = episodeNumbers.mapTo(mutableSetOf()) { episodeWatchKey(tmdbId, season, it) }
        val current = _watchedEpisodes.value
        val next = if (watched) current + seasonKeys else current - seasonKeys
        if (next == current) return
        _watchedEpisodes.value = next
        persistWatchedEpisodes(next)
    }

    // MARK: - Playback Progress

    fun savePlaybackProgress(
        target: WatchTarget,
        streamURL: String,
        streamTitle: String,
        positionSeconds: Double,
        durationSeconds: Double
    ) {
        if (target.tmdbId <= 0 || positionSeconds < 5.0 || durationSeconds <= 30.0) return
        val mediaKey = "${target.mediaType.rawValue}:${target.tmdbId}"
        val fraction = positionSeconds / durationSeconds

        if (fraction >= 0.95 && target.mediaType == MediaType.MOVIE) {
            val next = _continueWatching.value.filterNot { it.id == mediaKey }
            _continueWatching.value = next
            persistContinueWatching(next)
            watchNextManager?.removeWatchNext(mediaKey)
            return
        }

        val backdropPath = target.backdropURL?.let { url ->
            runCatching { URI(url).path.substringAfterLast('/') }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { "/$it" }
        }

        val item = PlaybackProgressItem(
            tmdbId = target.tmdbId,
            mediaType = target.mediaType.rawValue,
            title = target.title,
            year = target.year,
            posterPath = target.posterPath,
            backdropPath = backdropPath,
            imdbId = target.imdbId,
            season = target.season,
            episode = target.episode,
            episodeTitle = target.episodeTitle,
            streamURLString = streamURL,
            streamTitle = streamTitle,
            positionSeconds = positionSeconds,
            durationSeconds = durationSeconds,
            updatedAtMillis = System.currentTimeMillis()
        )
        val updated = listOf(item) + _continueWatching.value.filterNot { it.id == mediaKey }
        val trimmed = updated.take(20)
        _continueWatching.value = trimmed
        persistContinueWatching(trimmed)
        watchNextManager?.syncWatchNext(item)
    }

    fun savedProgress(tmdbId: Int, mediaType: MediaType, season: Int?, episode: Int?): PlaybackProgressItem? {
        val mediaKey = "${mediaType.rawValue}:$tmdbId"
        val item = _continueWatching.value.firstOrNull { it.id == mediaKey } ?: return null
        return if (mediaType == MediaType.TV) {
            if (item.season == season && item.episode == episode) item else null
        } else {
            item
        }
    }

    fun removeContinueWatching(id: String) {
        val next = _continueWatching.value.filterNot { it.id == id }
        _continueWatching.value = next
        persistContinueWatching(next)
        watchNextManager?.removeWatchNext(id)
    }

    // MARK: - Library Entries

    fun keyFor(item: MediaItem): String {
        val type = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
        return "$type:${item.id}"
    }

    fun entryFor(item: MediaItem): LibraryEntry? = _entries.value[keyFor(item)]

    private fun ensureEntry(item: MediaItem): LibraryEntry {
        val k = keyFor(item)
        _entries.value[k]?.let { return it }
        val type = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
        val now = System.currentTimeMillis()
        return LibraryEntry(
            mediaId = item.id,
            mediaType = type,
            title = item.displayTitle,
            posterPath = item.posterPath,
            voteAverage = item.voteAverage,
            year = item.year,
            savedAtMillis = now,
            updatedAtMillis = now
        )
    }

    private fun commitOrPrune(entry: LibraryEntry) {
        val next = _entries.value.toMutableMap()
        if (!entry.isWatchlist && !entry.isFavorite && !entry.isWatched &&
            entry.personalRating == null && entry.note.trim().isEmpty()
        ) {
            next.remove(entry.id)
        } else {
            next[entry.id] = entry
        }
        _entries.value = next
        persistEntries(next)
    }

    fun toggleWatchlist(item: MediaItem) {
        val current = ensureEntry(item)
        commitOrPrune(current.copy(isWatchlist = !current.isWatchlist, updatedAtMillis = System.currentTimeMillis()))
    }

    fun toggleFavorite(item: MediaItem) {
        val current = ensureEntry(item)
        commitOrPrune(current.copy(isFavorite = !current.isFavorite, updatedAtMillis = System.currentTimeMillis()))
    }

    fun toggleWatched(item: MediaItem) {
        val current = ensureEntry(item)
        commitOrPrune(current.copy(isWatched = !current.isWatched, updatedAtMillis = System.currentTimeMillis()))
    }

    fun clearTab(tab: LibraryTabKind) {
        when (tab) {
            LibraryTabKind.RECENT -> {
                _recentHistory.value = emptyList()
                persistRecent(emptyList())
            }
            LibraryTabKind.WATCHLIST, LibraryTabKind.FAVORITES, LibraryTabKind.WATCHED -> {
                val next = _entries.value.toMutableMap()
                var changed = false
                for (k in next.keys.toList()) {
                    val entry = next[k] ?: continue
                    val updated = when (tab) {
                        LibraryTabKind.WATCHLIST -> if (entry.isWatchlist) entry.copy(isWatchlist = false) else entry
                        LibraryTabKind.FAVORITES -> if (entry.isFavorite) entry.copy(isFavorite = false) else entry
                        LibraryTabKind.WATCHED -> if (entry.isWatched) entry.copy(isWatched = false) else entry
                        else -> entry
                    }
                    if (updated === entry) continue
                    changed = true
                    if (!updated.isWatchlist && !updated.isFavorite && !updated.isWatched &&
                        updated.personalRating == null && updated.note.trim().isEmpty()
                    ) {
                        next.remove(k)
                    } else {
                        next[k] = updated
                    }
                }
                if (changed) {
                    _entries.value = next
                    persistEntries(next)
                }
            }
        }
    }

    // MARK: - Recently Viewed

    fun recordViewed(item: MediaItem) {
        if (item.resolvedMediaType == MediaType.PERSON) return
        val type = if (item.resolvedMediaType == MediaType.TV) "tv" else "movie"
        val idKey = "$type:${item.id}"
        val recent = RecentHistoryItem(
            mediaId = item.id,
            mediaType = type,
            title = item.displayTitle,
            posterPath = item.posterPath,
            voteAverage = item.voteAverage,
            year = item.year,
            viewedAtMillis = System.currentTimeMillis()
        )
        val next = (listOf(recent) + _recentHistory.value.filterNot { it.id == idKey }).take(20)
        _recentHistory.value = next
        persistRecent(next)
    }

    // MARK: - Recent Searches

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val next = (listOf(trimmed) + _recentSearches.value.filterNot { it.equals(trimmed, ignoreCase = true) }).take(8)
        _recentSearches.value = next
        persistSearches(next)
    }

    // MARK: - Stremio Addons

    fun installAddon(manifestUrl: String, baseUrl: String, manifest: StremioManifest) {
        val key = "${manifest.id}::$baseUrl"
        val addon = InstalledAddon(
            installKey = key,
            manifestUrl = manifestUrl,
            baseUrl = baseUrl,
            enabled = true,
            installedAtMillis = System.currentTimeMillis(),
            manifest = manifest
        )
        val next = listOf(addon) + _addons.value.filterNot { it.installKey == key }
        _addons.value = next
        persistAddons(next)
    }

    fun toggleAddon(installKey: String) {
        val next = _addons.value.map {
            if (it.installKey == installKey) it.copy(enabled = !it.enabled) else it
        }
        _addons.value = next
        persistAddons(next)
    }

    fun removeAddon(installKey: String) {
        val next = _addons.value.filterNot { it.installKey == installKey }
        _addons.value = next
        persistAddons(next)
    }
}
