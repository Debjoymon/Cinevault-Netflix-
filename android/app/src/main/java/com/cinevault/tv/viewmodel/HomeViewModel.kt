package com.cinevault.tv.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.MediaItem
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.PlaybackProgressItem
import com.cinevault.tv.model.StreamingPlatform
import com.cinevault.tv.network.HomeFeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeCategory(val label: String) {
    HOME("Home"),
    SHOWS("Shows"),
    MOVIES("Movies"),
    ANIME("Anime")
}

@Immutable
data class HomeRow(
    val id: String,
    val title: String,
    val items: List<MediaItem> = emptyList(),
    val platforms: List<StreamingPlatform> = emptyList(),
    val isContinueWatching: Boolean = false,
    val isPersonalRow: Boolean = false,
    val isRanked: Boolean = false,
    val slotSlug: String? = null,
    val canLoadMore: Boolean = false
) {
    val isPlatformRow: Boolean get() = platforms.isNotEmpty()
    val itemCount: Int get() = if (isPlatformRow) platforms.size else items.size
}

@Immutable
data class HomeUiState(
    val feed: HomeFeed? = null,
    val isLoading: Boolean = true,
    val isFromCache: Boolean = false,
    val errorMessage: String? = null,
    val category: HomeCategory = HomeCategory.HOME,
    val rows: List<HomeRow> = emptyList(),
    val heroItems: List<MediaItem> = emptyList(),
    val progressByKey: Map<String, PlaybackProgressItem> = emptyMap(),
    val providerLogos: Map<Int, String> = emptyMap(),
    val isKeyMissing: Boolean = false
)

data class HomeShowcaseState(
    val isHeroActive: Boolean = true,
    val heroIndex: Int = 0,
    val heroButtonIndex: Int = 0,
    val activeRowIndex: Int = 0,
    val activeRowId: String? = null,
    val selectedColByRowId: Map<String, Int> = emptyMap(),
    val lastSelectedCardKey: String? = null,
    val wasHeroSelected: Boolean = false
)

class HomeViewModel : ViewModel() {
    companion object {
        const val HERO_RESTORE_PREFIX = "__hero__:"

        fun heroRestoreKey(heroIndex: Int, buttonIndex: Int): String =
            "$HERO_RESTORE_PREFIX$heroIndex:$buttonIndex"

        fun parseHeroRestoreKey(key: String?): Pair<Int, Int>? {
            if (key == null || !key.startsWith(HERO_RESTORE_PREFIX)) return null
            val parts = key.removePrefix(HERO_RESTORE_PREFIX).split(":")
            if (parts.size != 2) return null
            val hIdx = parts[0].toIntOrNull() ?: return null
            val bIdx = parts[1].toIntOrNull() ?: return null
            return hIdx to bIdx
        }
    }
    private val app = CineVaultApplication.instance
    private val tmdb = app.tmdbService
    private val store = app.libraryStore
    private val platformPrefs = app.platformPreferencesStore

    private val _feed = MutableStateFlow<HomeFeed?>(tmdb.currentCachedHomeFeed())
    private val _isLoading = MutableStateFlow(_feed.value == null)
    private val _isLoadingAnime = MutableStateFlow(false)
    private val _isFromCache = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _category = MutableStateFlow(HomeCategory.HOME)
    private val _personalizedRecs = MutableStateFlow<Map<String, List<MediaItem>>>(emptyMap())
    private val _extraSlotItems = MutableStateFlow<Map<String, List<MediaItem>>>(emptyMap())
    private val _exhaustedSlots = MutableStateFlow<Set<String>>(emptySet())
    private val _providerLogos = MutableStateFlow<Map<Int, String>>(emptyMap())
    private val _orderedPlatforms = MutableStateFlow(
        platformPrefs.resolveOrderedPlatforms(store.activeProfileId.value, includeHidden = false)
    )

    private val _pendingFocusRestoreKey = MutableStateFlow<String?>(null)
    val pendingFocusRestoreKey: StateFlow<String?> = _pendingFocusRestoreKey.asStateFlow()

    private val showcaseStates = HashMap<HomeCategory, HomeShowcaseState>()
    private val heroCacheLock = Any()
    private var heroSessionSeed: Long = HeroSelectionHelper.processSessionSeed
    private val sessionHeroCache = HashMap<HomeCategory, List<MediaItem>>()
    private val sessionHeroPinnedFromNetwork = HashSet<HomeCategory>()

    private var lastLoadedApiKey: String? = null
    private var lastObservedProfileId: String? = null
    private var lastFetchedRecSeedKeys: List<String> = emptyList()
    private var loadJob: Job? = null
    private var remainingJob: Job? = null
    private var animeJob: Job? = null
    private var personalizedJob: Job? = null
    private var remainingPending = false
    private var remainingPriority = "home"
    private var remainingBypassHttpCache = false
    private var hasNetworkRefreshCompleted = false
    private val slotPages = HashMap<String, Int>()
    private val loadingSlots = HashSet<String>()

    private data class FeedDataState(
        val feed: HomeFeed?,
        val isLoading: Boolean,
        val isFromCache: Boolean,
        val errorMessage: String?,
        val category: HomeCategory
    )

    private data class RecSeed(
        val key: String,
        val id: Int,
        val mediaType: MediaType,
        val title: String,
        val isLikedOnly: Boolean
    )

    private data class LibrarySignals(
        val watchlistItems: List<MediaItem>,
        val recentItems: List<MediaItem>,
        val continueWatching: List<PlaybackProgressItem>,
        val progressByKey: Map<String, PlaybackProgressItem>,
        val dismissedIds: Set<String>,
        val recSeeds: List<RecSeed>
    )

    private val effectiveLoadingFlow = combine(
        _isLoading,
        _isLoadingAnime,
        _category
    ) { baseLoading, animeLoading, cat ->
        baseLoading || (cat == HomeCategory.ANIME && animeLoading)
    }

    private val feedDataFlow = combine(
        _feed,
        effectiveLoadingFlow,
        _isFromCache,
        _errorMessage,
        _category
    ) { feed, isLoading, isFromCache, errorMessage, category ->
        FeedDataState(feed, isLoading, isFromCache, errorMessage, category)
    }

    private val librarySignalsFlow = combine(
        store.entries,
        store.recentHistory,
        store.continueWatching,
        store.dismissedIds
    ) { entries, recentHistory, continueWatching, dismissedIds ->
        val watchlist = entries.values
            .asSequence()
            .filter { it.isWatchlist }
            .sortedByDescending { it.updatedAtMillis }
            .map { it.toMediaItem() }
            .toList()
        val recent = recentHistory
            .map { it.toMediaItem() }
            .filterNot { dismissedIds.contains(store.keyFor(it)) }

        val seedMap = LinkedHashMap<String, RecSeed>()
        fun addSeed(item: MediaItem, isLikedOnly: Boolean) {
            val type = item.resolvedMediaType
            if (type == MediaType.PERSON || item.id <= 0) return
            val title = item.displayTitle.trim()
            if (title.isEmpty()) return
            val key = "${type.rawValue}:${item.id}"
            if (!seedMap.containsKey(key)) {
                seedMap[key] = RecSeed(
                    key = key,
                    id = item.id,
                    mediaType = type,
                    title = title,
                    isLikedOnly = isLikedOnly
                )
            }
        }
        // Prioritize recently watched/in-progress titles, then completed watched, then liked titles.
        continueWatching.take(4).forEach { addSeed(it.toMediaItem(), isLikedOnly = false) }
        entries.values
            .asSequence()
            .filter { it.isWatched }
            .sortedByDescending { it.updatedAtMillis }
            .take(4)
            .forEach { addSeed(it.toMediaItem(), isLikedOnly = false) }
        entries.values
            .asSequence()
            .filter { it.isFavorite }
            .sortedByDescending { it.updatedAtMillis }
            .take(4)
            .forEach { addSeed(it.toMediaItem(), isLikedOnly = true) }

        LibrarySignals(
            watchlistItems = watchlist,
            recentItems = recent,
            continueWatching = continueWatching,
            progressByKey = continueWatching.associateBy { "${it.resolvedMediaType.rawValue}:${it.tmdbId}" },
            dismissedIds = dismissedIds,
            recSeeds = seedMap.values.take(6)
        )
    }
        .flowOn(Dispatchers.Default)
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            replay = 1
        )

    private data class ExtraRowState(
        val extraSlotItems: Map<String, List<MediaItem>>,
        val exhaustedSlots: Set<String>,
        val providerLogos: Map<Int, String>,
        val orderedPlatforms: List<StreamingPlatform>
    )

    private val extraRowStateFlow = combine(
        _extraSlotItems,
        _exhaustedSlots,
        _providerLogos,
        _orderedPlatforms
    ) { extra, exhausted, logos, platforms ->
        ExtraRowState(extra, exhausted, logos, platforms)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        feedDataFlow,
        librarySignalsFlow,
        _personalizedRecs,
        extraRowStateFlow
    ) { feedState, signals, personalizedRecs, extraState ->
        val feed = feedState.feed
        val category = feedState.category
        val rows = if (feed != null) {
            buildCategoryRows(
                category = category,
                feed = feed,
                signals = signals,
                personalizedRecs = personalizedRecs,
                extraSlotItems = extraState.extraSlotItems,
                exhaustedSlots = extraState.exhaustedSlots,
                orderedPlatforms = extraState.orderedPlatforms
            )
        } else {
            emptyList()
        }
        val heroItems = if (feed != null) {
            resolveStableHeroItems(
                category = category,
                feed = feed,
                dismissedKeys = signals.dismissedIds,
                isFromCache = feedState.isFromCache
            )
        } else {
            emptyList()
        }
        val err = feedState.errorMessage
        HomeUiState(
            feed = feed,
            isLoading = feedState.isLoading,
            isFromCache = feedState.isFromCache,
            errorMessage = err,
            category = category,
            rows = rows,
            heroItems = heroItems,
            progressByKey = signals.progressByKey,
            providerLogos = extraState.providerLogos,
            isKeyMissing = !tmdb.hasKey || err.orEmpty().contains("401") || err.orEmpty().contains("API key")
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = HomeUiState(
                feed = _feed.value,
                isLoading = _isLoading.value,
                isFromCache = _isFromCache.value
            )
        )

    init {
        viewModelScope.launch {
            tmdb.userApiKey.collect { key ->
                if (lastLoadedApiKey != key || _feed.value == null) {
                    val keyChanged = lastLoadedApiKey != null && lastLoadedApiKey != key
                    lastLoadedApiKey = key
                    if (keyChanged) {
                        rotateHeroSession()
                        hasNetworkRefreshCompleted = false
                        lastFetchedRecSeedKeys = emptyList()
                        _personalizedRecs.value = emptyMap()
                        _extraSlotItems.value = emptyMap()
                        _exhaustedSlots.value = emptySet()
                        slotPages.clear()
                        loadingSlots.clear()
                    }
                    loadFeed(forceRefresh = keyChanged)
                    if (tmdb.hasKey) {
                        launch(Dispatchers.IO) {
                            val logos = tmdb.fetchWatchProviderLogos()
                            if (logos.isNotEmpty()) {
                                _providerLogos.value = logos
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            store.activeProfileId.collect { profileId ->
                if (lastObservedProfileId != null && lastObservedProfileId != profileId) {
                    resetForProfileSwitch(profileId)
                }
                lastObservedProfileId = profileId
            }
        }
        viewModelScope.launch {
            platformPrefs.settingsRevision.collect { rev ->
                if (rev > 0) {
                    refreshPlatformOrderSnapshot()
                }
            }
        }
        viewModelScope.launch {
            librarySignalsFlow.collect { signals ->
                refreshPersonalizedRecommendations(signals.recSeeds)
            }
        }
    }

    fun refreshPlatformOrderSnapshot(profileId: String = store.activeProfileId.value) {
        val next = platformPrefs.resolveOrderedPlatforms(profileId, includeHidden = false)
        if (_orderedPlatforms.value != next) {
            _orderedPlatforms.value = next
        }
    }

    fun recordPlatformOpened(platformId: String) {
        platformPrefs.recordPlatformOpen(store.activeProfileId.value, platformId)
    }

    fun resetForProfileSwitch(profileId: String = store.activeProfileId.value) {
        personalizedJob?.cancel()
        personalizedJob = null
        lastFetchedRecSeedKeys = emptyList()
        _personalizedRecs.value = emptyMap()
        _extraSlotItems.value = emptyMap()
        _exhaustedSlots.value = emptySet()
        _pendingFocusRestoreKey.value = null
        _category.value = HomeCategory.HOME
        animeJob?.cancel()
        animeJob = null
        _isLoadingAnime.value = false
        showcaseStates.clear()
        rotateHeroSession()
        slotPages.clear()
        loadingSlots.clear()
        refreshPlatformOrderSnapshot(profileId)
    }

    /**
     * Loads the next TMDB page for a horizontal Home showcase row when the viewer scrolls
     * near its right edge, enabling smooth infinite horizontal browsing.
     */
    fun loadMoreForRow(slotSlug: String) {
        if (!tmdb.hasKey) return
        if (_exhaustedSlots.value.contains(slotSlug)) return
        if (!loadingSlots.add(slotSlug)) return
        val nextPage = (slotPages[slotSlug] ?: 1) + 1
        viewModelScope.launch {
            try {
                val paged = tmdb.fetchHomeSlotPage(slotSlug, nextPage)
                if (paged.items.isNotEmpty()) {
                    val currentExtra = _extraSlotItems.value[slotSlug].orEmpty()
                    val existingKeys = currentExtra.mapTo(HashSet(currentExtra.size + paged.items.size)) {
                        "${it.resolvedMediaType.rawValue}:${it.id}"
                    }
                    val unique = paged.items.filter { existingKeys.add("${it.resolvedMediaType.rawValue}:${it.id}") }
                    if (unique.isNotEmpty()) {
                        val updatedMap = LinkedHashMap<String, List<MediaItem>>(_extraSlotItems.value)
                        updatedMap[slotSlug] = currentExtra + unique
                        _extraSlotItems.value = updatedMap
                        slotPages[slotSlug] = paged.page
                    }
                    if (!paged.hasMore || unique.isEmpty()) {
                        _exhaustedSlots.value = _exhaustedSlots.value + slotSlug
                    }
                } else {
                    _exhaustedSlots.value = _exhaustedSlots.value + slotSlug
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing items intact if a background page load fails.
            } finally {
                loadingSlots.remove(slotSlug)
            }
        }
    }

    private fun refreshPersonalizedRecommendations(seeds: List<RecSeed>) {
        if (!tmdb.hasKey) return
        if (seeds.isEmpty()) {
            personalizedJob?.cancel()
            personalizedJob = null
            if (lastFetchedRecSeedKeys.isNotEmpty() || _personalizedRecs.value.isNotEmpty()) {
                lastFetchedRecSeedKeys = emptyList()
                _personalizedRecs.value = emptyMap()
            }
            return
        }
        val seedKeys = seeds.map { it.key }
        if (seedKeys == lastFetchedRecSeedKeys && seeds.all { _personalizedRecs.value.containsKey(it.key) }) {
            return
        }
        lastFetchedRecSeedKeys = seedKeys

        val immediate = LinkedHashMap<String, List<MediaItem>>(_personalizedRecs.value)
        val missing = mutableListOf<RecSeed>()
        for (seed in seeds) {
            val cached = tmdb.cachedRecommendations(seed.id, seed.mediaType)
            if (cached != null) {
                immediate[seed.key] = cached
            } else if (!immediate.containsKey(seed.key)) {
                missing.add(seed)
            }
        }
        if (immediate.size != _personalizedRecs.value.size) {
            _personalizedRecs.value = immediate
        }
        if (missing.isEmpty()) return

        personalizedJob?.cancel()
        personalizedJob = viewModelScope.launch {
            delay(600L)
            val fetched = try {
                coroutineScope {
                    missing.map { seed ->
                        async(Dispatchers.IO) {
                            val list = runCatching {
                                tmdb.fetchRecommendations(seed.id, seed.mediaType)
                            }.getOrDefault(emptyList())
                            seed.key to list
                        }
                    }.awaitAll()
                }
            } catch (e: CancellationException) {
                throw e
            }
            val next = LinkedHashMap<String, List<MediaItem>>(_personalizedRecs.value)
            var changed = false
            for ((key, list) in fetched) {
                if (list.isNotEmpty() || !next.containsKey(key)) {
                    next[key] = list
                    changed = true
                }
            }
            if (changed) {
                _personalizedRecs.value = next
            }
        }
    }

    fun selectCategory(category: HomeCategory) {
        if (_category.value != category) {
            _category.value = category
            if (category == HomeCategory.ANIME) {
                requestAnimeRows(forceRefresh = false)
            } else {
                requestRemainingRows()
            }
        } else if (category == HomeCategory.ANIME && _feed.value?.animeTrendingTV.isNullOrEmpty()) {
            requestAnimeRows(forceRefresh = false)
        }
    }

    fun requestAnimeRows(forceRefresh: Boolean = false) {
        if (!tmdb.hasKey) return
        if (!forceRefresh && _feed.value?.animeTrendingTV?.isNotEmpty() == true) return
        if (!forceRefresh && animeJob?.isActive == true) return
        animeJob?.cancel()
        _isLoadingAnime.value = true
        animeJob = viewModelScope.launch {
            try {
                val merged = tmdb.fetchAnimeHomeFeed(
                    base = _feed.value,
                    bypassHttpCache = forceRefresh
                )
                _feed.value = merged
                prefetchFirstRowArt(merged, "anime", isFromCache = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep any existing feed rows visible; HomeScreen shows retry state if Anime rows remain empty.
            } finally {
                _isLoadingAnime.value = false
            }
        }
    }

    fun requestRemainingRows() {
        val current = _feed.value ?: return
        if (!remainingPending && current.isFullFeed) return
        if (remainingJob?.isActive == true && !remainingPending) return
        remainingPending = false
        val previousJob = remainingJob
        val priority = remainingPriority
        val bypass = remainingBypassHttpCache
        remainingJob = viewModelScope.launch {
            try {
                val full = tmdb.fetchRemainingHomeFeed(base = current, priority = priority, bypassHttpCache = bypass)
                _feed.value = full
                _isFromCache.value = false
                hasNetworkRefreshCompleted = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep initial rows visible if deferred lower-fold refresh fails.
            }
        }
        previousJob?.cancel()
    }

    fun loadFeed(forceRefresh: Boolean = false) {
        loadJob?.cancel()
        remainingJob?.cancel()
        animeJob?.cancel()
        animeJob = null
        _isLoadingAnime.value = false
        remainingPending = false
        val priority = _category.value.name.lowercase()
        loadJob = viewModelScope.launch {
            if (!tmdb.hasKey) {
                _feed.value = null
                _isFromCache.value = false
                _isLoading.value = false
                _errorMessage.value = "TMDB API Key missing. Please add your free TMDB API key in Settings."
                return@launch
            }

            if (!forceRefresh) {
                val mem = tmdb.currentCachedHomeFeed()
                if (mem != null) {
                    _feed.value = mem
                    _isLoading.value = false
                    _errorMessage.value = null
                    if (hasNetworkRefreshCompleted && mem.isFullFeed) {
                        return@launch
                    }
                } else {
                    if (_feed.value == null) _isLoading.value = true
                    val disk = tmdb.loadCachedHomeFeedFromDisk()
                    if (disk != null) {
                        _feed.value = disk
                        _isFromCache.value = true
                        _isLoading.value = false
                        _errorMessage.value = null
                        prefetchFirstRowArt(disk, priority, isFromCache = true)
                    }
                }
            } else {
                rotateHeroSession()
                _isLoading.value = true
                _errorMessage.value = null
            }

            try {
                val initial = tmdb.fetchInitialHomeFeed(priority = priority, bypassHttpCache = forceRefresh)
                _feed.value = initial
                _isFromCache.value = false
                _errorMessage.value = null
                _isLoading.value = false
                prefetchFirstRowArt(initial, priority, isFromCache = false)
                if (_category.value == HomeCategory.ANIME) {
                    requestAnimeRows(forceRefresh = forceRefresh)
                }

                // Defer the remaining lower-fold rows briefly so above-the-fold posters decode first;
                // scrolling down or switching tabs calls requestRemainingRows() to load immediately.
                remainingPending = true
                remainingPriority = priority
                remainingBypassHttpCache = forceRefresh
                remainingJob = viewModelScope.launch {
                    delay(1200L)
                    if (remainingPending) {
                        requestRemainingRows()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_feed.value == null) {
                    _errorMessage.value = e.localizedMessage ?: "Failed to load TMDB feed."
                }
                _isLoading.value = false
            }
        }
    }

    fun getShowcaseState(category: HomeCategory): HomeShowcaseState? = showcaseStates[category]

    fun saveShowcaseState(category: HomeCategory, state: HomeShowcaseState) {
        showcaseStates[category] = state
    }

    fun recordHeroSelection(category: HomeCategory, heroIndex: Int, heroButtonIndex: Int) {
        val current = showcaseStates[category] ?: HomeShowcaseState()
        showcaseStates[category] = current.copy(
            isHeroActive = true,
            heroIndex = heroIndex,
            heroButtonIndex = heroButtonIndex,
            wasHeroSelected = true,
            lastSelectedCardKey = null
        )
        _pendingFocusRestoreKey.value = heroRestoreKey(heroIndex, heroButtonIndex)
    }

    fun recordCardSelection(cardKey: String) {
        val cat = _category.value
        val current = showcaseStates[cat] ?: HomeShowcaseState()
        showcaseStates[cat] = current.copy(
            isHeroActive = false,
            wasHeroSelected = false,
            lastSelectedCardKey = cardKey
        )
        _pendingFocusRestoreKey.value = cardKey
    }

    fun clearPendingFocusRestore() {
        _pendingFocusRestoreKey.value = null
    }

    private fun rotateHeroSession() {
        synchronized(heroCacheLock) {
            sessionHeroCache.clear()
            sessionHeroPinnedFromNetwork.clear()
            heroSessionSeed = HeroSelectionHelper.nextSeed(heroSessionSeed)
        }
    }

    private fun resolveStableHeroItems(
        category: HomeCategory,
        feed: HomeFeed,
        dismissedKeys: Set<String>,
        isFromCache: Boolean = false
    ): List<MediaItem> = synchronized(heroCacheLock) {
        val cached = sessionHeroCache[category]
        val canReuseCache = cached != null &&
            cached.isNotEmpty() &&
            cached.none { HeroSelectionHelper.itemKey(it) in dismissedKeys } &&
            (isFromCache || category in sessionHeroPinnedFromNetwork)
        if (canReuseCache) {
            return@synchronized cached!!
        }
        val homeLeadKeys = if (category == HomeCategory.MOVIES || category == HomeCategory.SHOWS) {
            sessionHeroCache[HomeCategory.HOME]
                ?.take(2)
                ?.mapTo(HashSet(2)) { HeroSelectionHelper.itemKey(it) }
                .orEmpty()
        } else {
            emptySet()
        }
        val selected = HeroSelectionHelper.selectHomeHeroItems(
            category = category,
            feed = feed,
            dismissedKeys = dismissedKeys,
            excludeLeadKeys = homeLeadKeys,
            sessionSeed = heroSessionSeed
        )
        val readyToPin = selected.size >= HeroSelectionHelper.DEFAULT_MAX_HERO_ITEMS ||
            (category == HomeCategory.ANIME && feed.animeTrendingTV.isNotEmpty()) ||
            (category != HomeCategory.ANIME && feed.isFullFeed && selected.isNotEmpty())
        if (readyToPin) {
            sessionHeroCache[category] = selected
            if (!isFromCache) {
                sessionHeroPinnedFromNetwork.add(category)
            }
        }
        selected
    }

    private fun prefetchFirstRowArt(feed: HomeFeed, priority: String, isFromCache: Boolean = false) {
        val category = when (priority) {
            "shows" -> HomeCategory.SHOWS
            "movies" -> HomeCategory.MOVIES
            "anime" -> HomeCategory.ANIME
            else -> HomeCategory.HOME
        }
        val heroLead = resolveStableHeroItems(
            category = category,
            feed = feed,
            dismissedKeys = store.dismissedIds.value,
            isFromCache = isFromCache
        ).firstOrNull()
        val source = when (priority) {
            "shows" -> feed.trendingTV.ifEmpty { feed.trending.filter { it.resolvedMediaType == MediaType.TV } }
            "movies" -> feed.trending.filter { it.resolvedMediaType == MediaType.MOVIE }
            "anime" -> feed.animeTrendingTV
            else -> feed.trending
        }
        val topItems = source.take(6)
        if (topItems.isEmpty() && heroLead == null) return
        val loader = app.imageLoader
        val backdropUrls = listOfNotNull(
            heroLead?.cardBackdropURL,
            topItems.firstOrNull()?.cardBackdropURL
        ).distinct()
        for (url in backdropUrls) {
            loader.enqueue(
                ImageRequest.Builder(app)
                    .data(url)
                    .size(780, 439)
                    .scale(Scale.FILL)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            )
        }
        for (item in topItems) {
            val url = item.cardPosterURL ?: continue
            loader.enqueue(
                ImageRequest.Builder(app)
                    .data(url)
                    .size(342, 513)
                    .scale(Scale.FILL)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            )
        }
    }

    private fun buildCategoryRows(
        category: HomeCategory,
        feed: HomeFeed,
        signals: LibrarySignals,
        personalizedRecs: Map<String, List<MediaItem>>,
        extraSlotItems: Map<String, List<MediaItem>>,
        exhaustedSlots: Set<String>,
        orderedPlatforms: List<StreamingPlatform>
    ): List<HomeRow> = buildList {
        val prefix = category.name.lowercase()
        val dismissed = signals.dismissedIds

        fun matchesCategory(type: MediaType): Boolean = when (category) {
            HomeCategory.HOME -> type != MediaType.PERSON
            HomeCategory.SHOWS -> type == MediaType.TV
            HomeCategory.MOVIES -> type == MediaType.MOVIE
            HomeCategory.ANIME -> type != MediaType.PERSON
        }

        fun addRow(
            slug: String,
            title: String,
            source: List<MediaItem>,
            isContinueWatching: Boolean = false,
            isPersonalRow: Boolean = false,
            isRanked: Boolean = false,
            maxItems: Int? = null,
            skipDismissed: Boolean = false,
            paginateSlot: String? = null
        ) {
            val extra = if (paginateSlot != null) extraSlotItems[paginateSlot].orEmpty() else emptyList()
            val combinedSource = if (extra.isNotEmpty()) source + extra else source
            var seq = combinedSource
                .asSequence()
                .filter { matchesCategory(it.resolvedMediaType) }
                .filter { skipDismissed || !dismissed.contains(store.keyFor(it)) }
                .distinctBy { "${it.resolvedMediaType.rawValue}:${it.id}" }
            if (maxItems != null) {
                seq = seq.take(maxItems)
            }
            val cleaned = seq.toList()
            if (cleaned.isNotEmpty()) {
                add(
                    HomeRow(
                        id = "${prefix}_$slug",
                        title = title,
                        items = cleaned,
                        isContinueWatching = isContinueWatching,
                        isPersonalRow = isPersonalRow,
                        isRanked = isRanked,
                        slotSlug = paginateSlot,
                        canLoadMore = paginateSlot != null && !exhaustedSlots.contains(paginateSlot)
                    )
                )
            }
        }

        fun addPersonalizedRows(maxRows: Int = 2) {
            val matchingSeeds = signals.recSeeds.filter { matchesCategory(it.mediaType) }
            // Mix up to one watched and one liked seed on Home when both exist.
            val orderedSeeds = buildList {
                if (category == HomeCategory.HOME) {
                    matchingSeeds.firstOrNull { !it.isLikedOnly }?.let(::add)
                    matchingSeeds.firstOrNull { it.isLikedOnly }?.let(::add)
                }
                for (seed in matchingSeeds) {
                    if (none { it.key == seed.key }) add(seed)
                }
            }
            var added = 0
            for (seed in orderedSeeds) {
                if (added >= maxRows) break
                val recs = personalizedRecs[seed.key]
                    ?.filter { it.id != seed.id && matchesCategory(it.resolvedMediaType) }
                    .orEmpty()
                if (recs.size >= 3) {
                    val label = if (seed.isLikedOnly) {
                        "Because you liked ${seed.title}"
                    } else {
                        "Because you watched ${seed.title}"
                    }
                    addRow(
                        slug = "because_${seed.mediaType.rawValue}_${seed.id}",
                        title = label,
                        source = recs,
                        isPersonalRow = true
                    )
                    added++
                }
            }
        }

        fun remainingAfterTop10(source: List<MediaItem>): List<MediaItem> {
            val cleaned = source
                .asSequence()
                .filter { matchesCategory(it.resolvedMediaType) }
                .filter { !dismissed.contains(store.keyFor(it)) }
                .distinctBy { "${it.resolvedMediaType.rawValue}:${it.id}" }
                .toList()
            return cleaned.drop(10).ifEmpty { cleaned }
        }

        if (category != HomeCategory.ANIME) {
            val cwItems = signals.continueWatching
                .filter { matchesCategory(it.resolvedMediaType) }
                .map { it.toMediaItem() }
            addRow(
                "continue_watching",
                "Continue Watching",
                cwItems,
                isContinueWatching = true,
                isPersonalRow = true,
                skipDismissed = true
            )
            addRow(
                "my_list",
                "My List",
                signals.watchlistItems,
                isPersonalRow = true,
                skipDismissed = true
            )
        }

        when (category) {
            HomeCategory.HOME -> {
                addRow("top10_today", "Today", feed.trending, isRanked = true, maxItems = 10)
                addPersonalizedRows(maxRows = 2)
                addRow("trending", "Trending Now", remainingAfterTop10(feed.trending), paginateSlot = "trending")
                addRow("popular_movies", "Popular Movies", feed.popularMovies, paginateSlot = "popularMovies")
                addRow("popular_tv", "Popular TV Shows", feed.popularTV, paginateSlot = "popularTV")
                addRow("comedy_movies", "Comedy Movies", feed.comedyMovies, paginateSlot = "comedyMovies")
                addRow("action_movies", "Action & Adrenaline", feed.actionMovies, paginateSlot = "actionMovies")
                addRow("tv_dramas", "TV Dramas", feed.dramaTV, paginateSlot = "dramaTV")
                addRow("thriller_movies", "Crime & Thrillers", feed.thrillerMovies, paginateSlot = "thrillerMovies")
                addRow("scifi_movies", "Sci-Fi & Cyberpunk", feed.sciFiMovies, paginateSlot = "sciFiMovies")
                addRow("animation_movies", "Animation & Anime", feed.animationMovies, paginateSlot = "animationMovies")
                addRow("horror_movies", "Horror & Suspense", feed.horrorMovies, paginateSlot = "horrorMovies")
                addRow("now_playing", "Now Playing in Theaters", feed.nowPlaying, paginateSlot = "nowPlaying")
                addRow("top_rated_movies", "Top Rated Movies", feed.topRated, paginateSlot = "topRated")
                addRow("top_rated_tv", "Top Rated TV Shows", feed.topTV, paginateSlot = "topTV")
                addRow("recent_browsing", "Continue Browsing", signals.recentItems, isPersonalRow = true)
            }
            HomeCategory.SHOWS -> {
                val trendingShows = feed.trendingTV.ifEmpty {
                    feed.trending.filter { it.resolvedMediaType == MediaType.TV }
                }
                addRow("top10_shows", "Shows Today", trendingShows, isRanked = true, maxItems = 10)
                addPersonalizedRows(maxRows = 2)
                addRow("trending_tv", "Trending TV Shows", remainingAfterTop10(trendingShows), paginateSlot = "trendingTV")
                addRow("popular_tv", "Popular TV Shows", feed.popularTV, paginateSlot = "popularTV")
                addRow("tv_dramas", "TV Dramas", feed.dramaTV, paginateSlot = "dramaTV")
                addRow("tv_comedies", "TV Comedies", feed.comedyTV, paginateSlot = "comedyTV")
                addRow("tv_scifi", "Sci-Fi & Fantasy TV", feed.sciFiTV, paginateSlot = "sciFiTV")
                addRow("tv_crime", "Crime & Mystery TV", feed.crimeTV, paginateSlot = "crimeTV")
                addRow("top_rated_tv", "Top Rated TV Shows", feed.topTV, paginateSlot = "topTV")
            }
            HomeCategory.MOVIES -> {
                val trendingMovies = feed.trending.filter { it.resolvedMediaType == MediaType.MOVIE }
                addRow("top10_movies", "Movies Today", trendingMovies, isRanked = true, maxItems = 10)
                addPersonalizedRows(maxRows = 2)
                addRow("trending_movies", "Trending Movies", remainingAfterTop10(trendingMovies), paginateSlot = "trending")
                addRow("now_playing", "Now Playing in Theaters", feed.nowPlaying, paginateSlot = "nowPlaying")
                addRow("popular_movies", "Popular Movies", feed.popularMovies, paginateSlot = "popularMovies")
                addRow("action_movies", "Action & Adrenaline", feed.actionMovies, paginateSlot = "actionMovies")
                addRow("comedy_movies", "Comedy Movies", feed.comedyMovies, paginateSlot = "comedyMovies")
                addRow("thriller_movies", "Crime & Thrillers", feed.thrillerMovies, paginateSlot = "thrillerMovies")
                addRow("scifi_movies", "Sci-Fi & Cyberpunk", feed.sciFiMovies, paginateSlot = "sciFiMovies")
                addRow("animation_movies", "Animation & Anime", feed.animationMovies, paginateSlot = "animationMovies")
                addRow("horror_movies", "Horror & Suspense", feed.horrorMovies, paginateSlot = "horrorMovies")
                addRow("top_rated_movies", "Top Rated Movies", feed.topRated, paginateSlot = "topRated")
            }
            HomeCategory.ANIME -> {
                addRow("top10_anime", "Anime Today", feed.animeTrendingTV, isRanked = true, maxItems = 10)
                addRow("popular_anime_tv", "Popular Anime Series", remainingAfterTop10(feed.animeTrendingTV), paginateSlot = "animeTrendingTV")
                addRow("action_anime", "Action & Shonen Anime", feed.animeActionTV, paginateSlot = "animeActionTV")
                addRow("scifi_fantasy_anime", "Sci-Fi & Fantasy Anime", feed.animeSciFiFantasyTV, paginateSlot = "animeSciFiFantasyTV")
                addRow("popular_anime_movies", "Popular Anime Movies", feed.animePopularMovies, paginateSlot = "animePopularMovies")
                addRow("top_rated_anime_tv", "Top Rated Anime Series", feed.animeTopRatedTV, paginateSlot = "animeTopRatedTV")
                addRow("top_rated_anime_movies", "Top Rated Anime Films", feed.animeTopRatedMovies, paginateSlot = "animeTopRatedMovies")
            }
        }

        // Place Streaming Platforms below Continue Watching and the first two poster rows
        // (or right after the first two poster rows when Continue Watching is absent).
        if (category != HomeCategory.ANIME && orderedPlatforms.isNotEmpty()) {
            var posterRowsSeen = 0
            var insertIndex = size
            for (idx in indices) {
                if (!this[idx].isContinueWatching) {
                    posterRowsSeen++
                    if (posterRowsSeen == 2) {
                        insertIndex = idx + 1
                        break
                    }
                }
            }
            add(
                insertIndex,
                HomeRow(
                    id = "${prefix}_streaming_platforms",
                    title = "Streaming Platforms",
                    platforms = orderedPlatforms
                )
            )
        }
    }
}
