package com.cinevault.tv.network

import androidx.compose.runtime.Immutable
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.model.InstalledAddon
import com.cinevault.tv.model.MediaType
import com.cinevault.tv.model.ParsedStream
import com.cinevault.tv.model.StremioManifest
import com.cinevault.tv.model.SubtitleTrackItem
import com.cinevault.tv.player.SourceFilterEngine
import com.cinevault.tv.player.SubtitleDisplayHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

@Immutable
data class FetchStreamsResult(
    val streams: List<ParsedStream>,
    val subtitles: List<SubtitleTrackItem>,
    val errors: List<String>
)

@Immutable
data class FailedAddonInfo(
    val installKey: String,
    val addonName: String,
    val reason: String
)

@Immutable
data class ProgressiveStreamsState(
    val streams: List<ParsedStream> = emptyList(),
    val errors: List<String> = emptyList(),
    val failedAddons: List<FailedAddonInfo> = emptyList(),
    val totalStreamAddons: Int = 0,
    val completedStreamAddons: Int = 0,
    val isComplete: Boolean = false,
    val fromCache: Boolean = false
) {
    val pendingAddonCount: Int
        get() = (totalStreamAddons - completedStreamAddons).coerceAtLeast(0)
    val isLoading: Boolean
        get() = !isComplete && totalStreamAddons > 0
}

@Immutable
data class SubtitlesLoadState(
    val subtitles: List<SubtitleTrackItem> = emptyList(),
    val isLoading: Boolean = false,
    val isComplete: Boolean = false
)

@Immutable
data class FetchedManifest(
    val manifestUrl: String,
    val baseUrl: String,
    val manifest: StremioManifest
)

object AddonService {
    private const val ADDON_STREAM_TIMEOUT_MS = 60_000L
    private const val ADDON_FAST_TIMEOUT_RETRY_THRESHOLD_MS = 30_000L
    private const val ADDON_RETRY_DELAY_MS = 400L
    private const val ADDON_SUBTITLE_TIMEOUT_MS = 25_000L
    private const val ADDON_SUBTITLE_RETRY_DELAY_MS = 500L
    private const val PREFETCH_CACHE_TTL_MS = 10L * 60L * 1000L
    private const val PREFETCH_CACHE_MAX_ENTRIES = 4
    private const val USER_AGENT = "CineVaultTV/1.0"

    private data class CachedStreamsEntry(
        val mediaKey: String?,
        val state: ProgressiveStreamsState,
        val cachedAtMs: Long
    )

    private data class CachedSubtitlesEntry(
        val mediaKey: String?,
        val state: SubtitlesLoadState,
        val cachedAtMs: Long
    )

    private class InFlightStreamsEntry(
        val mediaKey: String?,
        val stateFlow: MutableStateFlow<ProgressiveStreamsState>,
        val jobs: MutableList<Job> = ArrayList(),
        val sessionLock: Any = Any(),
        val seenKeys: HashSet<String> = HashSet(),
        val collectedStreams: MutableList<ParsedStream> = ArrayList(),
        val errorMap: LinkedHashMap<String, FailedAddonInfo> = LinkedHashMap(),
        var totalAddons: Int = 0,
        var completedAddons: Int = 0
    )

    private class InFlightSubtitlesEntry(
        val mediaKey: String?,
        val stateFlow: MutableStateFlow<SubtitlesLoadState>,
        @Volatile var job: Job? = null,
        val sessionLock: Any = Any(),
        val urlIndexByUrl: HashMap<String, Int> = HashMap(),
        val collectedSubtitles: MutableList<SubtitleTrackItem> = ArrayList(),
        var totalAddons: Int = 0,
        var completedAddons: Int = 0,
        var failedAddons: Int = 0
    )

    private data class SubtitleAddonAttempt(
        val items: List<SubtitleTrackItem>,
        val succeeded: Boolean,
        val retryable: Boolean
    )

    private data class StreamAddonAttempt(
        val streams: List<ParsedStream>,
        val error: String?,
        val retryable: Boolean,
        val elapsedMs: Long
    )

    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheLock = Any()
    private var activeMediaKeys: Set<String> = emptySet()

    private val streamsCache = object : LinkedHashMap<String, CachedStreamsEntry>(PREFETCH_CACHE_MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedStreamsEntry>?): Boolean =
            size > PREFETCH_CACHE_MAX_ENTRIES
    }
    private val inFlightFetches = HashMap<String, InFlightStreamsEntry>()

    private val subtitleCache = object : LinkedHashMap<String, CachedSubtitlesEntry>(PREFETCH_CACHE_MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSubtitlesEntry>?): Boolean =
            size > PREFETCH_CACHE_MAX_ENTRIES
    }
    private val inFlightSubtitles = HashMap<String, InFlightSubtitlesEntry>()

    private fun buildStreamCacheKey(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>
    ): String {
        val stremioType = if (mediaType == MediaType.TV) "series" else "movie"
        val addonSig = addons
            .filter { it.enabled && it.supportsStreams }
            .map { "${it.installKey}|${it.baseUrl}" }
            .sorted()
            .joinToString(";")
        val epKey = if (mediaType == MediaType.TV) "${season ?: 0}:${episode ?: 0}" else "0:0"
        return "stream:$stremioType:$imdbId:$epKey#$addonSig"
    }

    private fun buildSubtitleCacheKey(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>
    ): String {
        val stremioType = if (mediaType == MediaType.TV) "series" else "movie"
        val addonSig = addons
            .filter { it.enabled && it.supportsSubtitles }
            .map { "${it.installKey}|${it.baseUrl}" }
            .sorted()
            .joinToString(";")
        val epKey = if (mediaType == MediaType.TV) "${season ?: 0}:${episode ?: 0}" else "0:0"
        return "sub:$stremioType:$imdbId:$epKey#$addonSig"
    }

    private fun getFreshStreamCachedLocked(key: String, nowMs: Long): ProgressiveStreamsState? {
        val entry = streamsCache[key] ?: return null
        return if (nowMs - entry.cachedAtMs <= PREFETCH_CACHE_TTL_MS) {
            entry.state.copy(fromCache = true)
        } else {
            streamsCache.remove(key)
            null
        }
    }

    private fun getFreshSubtitleCachedLocked(key: String, nowMs: Long): SubtitlesLoadState? {
        val entry = subtitleCache[key] ?: return null
        return if (nowMs - entry.cachedAtMs <= PREFETCH_CACHE_TTL_MS) {
            entry.state
        } else {
            subtitleCache.remove(key)
            null
        }
    }

    /**
     * Retains cached/in-flight sources and subtitles only for [keepMediaKeys], cancelling pending
     * addon network requests for titles that are no longer on the navigation backStack.
     */
    fun retainOnlyTitles(keepMediaKeys: Set<String>) {
        val toCancel = synchronized(cacheLock) {
            if (activeMediaKeys == keepMediaKeys) return
            activeMediaKeys = keepMediaKeys

            val sCacheIter = streamsCache.entries.iterator()
            while (sCacheIter.hasNext()) {
                val entry = sCacheIter.next()
                val key = entry.value.mediaKey
                if (key != null && key !in keepMediaKeys) {
                    sCacheIter.remove()
                }
            }

            val subCacheIter = subtitleCache.entries.iterator()
            while (subCacheIter.hasNext()) {
                val entry = subCacheIter.next()
                val key = entry.value.mediaKey
                if (key != null && key !in keepMediaKeys) {
                    subCacheIter.remove()
                }
            }

            val cancelled = mutableListOf<Job>()
            val sFlightIter = inFlightFetches.entries.iterator()
            while (sFlightIter.hasNext()) {
                val entry = sFlightIter.next()
                val key = entry.value.mediaKey
                if (key != null && key !in keepMediaKeys) {
                    synchronized(entry.value.sessionLock) {
                        cancelled.addAll(entry.value.jobs)
                        entry.value.jobs.clear()
                    }
                    sFlightIter.remove()
                }
            }

            val subFlightIter = inFlightSubtitles.entries.iterator()
            while (subFlightIter.hasNext()) {
                val entry = subFlightIter.next()
                val key = entry.value.mediaKey
                if (key != null && key !in keepMediaKeys) {
                    entry.value.job?.let { cancelled.add(it) }
                    subFlightIter.remove()
                }
            }
            cancelled
        }
        toCancel.forEach { it.cancel() }
    }

    /**
     * Convenience wrapper retaining cached/in-flight sources only for [mediaKey].
     */
    fun focusTitle(mediaKey: String) {
        retainOnlyTitles(setOf(mediaKey))
    }

    private fun buildProgressiveSnapshotLocked(session: InFlightStreamsEntry): ProgressiveStreamsState {
        val sorted = session.collectedStreams.sortedWith(
            compareByDescending<ParsedStream> { it.isDirectInAppPlayable }
                .thenBy { it.isTorrent }
        )
        val failedList = session.errorMap.values.toList()
        val errorsList = failedList.map { "${it.addonName}: ${it.reason}" }
        val complete = session.completedAddons >= session.totalAddons
        return ProgressiveStreamsState(
            streams = sorted,
            errors = errorsList,
            failedAddons = failedList,
            totalStreamAddons = session.totalAddons,
            completedStreamAddons = session.completedAddons,
            isComplete = complete,
            fromCache = false
        )
    }

    private fun startStreamSessionLocked(
        key: String,
        mediaKey: String?,
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>
    ): InFlightStreamsEntry {
        val stremioType = if (mediaType == MediaType.TV) "series" else "movie"
        val mediaId = if (mediaType == MediaType.TV && season != null && episode != null) {
            "$imdbId:$season:$episode"
        } else {
            imdbId
        }
        val encodedId = URLEncoder.encode(mediaId, "UTF-8").replace("+", "%20")
        val streamAddons = addons.filter {
            it.enabled &&
                it.supportsStreams &&
                it.supportsIdPrefix(imdbId) &&
                (it.manifest.types.isEmpty() || it.manifest.types.any { t -> t.equals(stremioType, ignoreCase = true) })
        }

        if (streamAddons.isEmpty()) {
            val doneState = ProgressiveStreamsState(
                streams = emptyList(),
                errors = emptyList(),
                failedAddons = emptyList(),
                totalStreamAddons = 0,
                completedStreamAddons = 0,
                isComplete = true,
                fromCache = false
            )
            return InFlightStreamsEntry(
                mediaKey = mediaKey,
                stateFlow = MutableStateFlow(doneState)
            )
        }

        val initialState = ProgressiveStreamsState(
            totalStreamAddons = streamAddons.size,
            completedStreamAddons = 0,
            isComplete = false,
            fromCache = false
        )
        val session = InFlightStreamsEntry(
            mediaKey = mediaKey,
            stateFlow = MutableStateFlow(initialState),
            totalAddons = streamAddons.size,
            completedAddons = 0
        )
        inFlightFetches[key] = session
        launchStreamAddonsForSession(key, session, stremioType, encodedId, streamAddons)
        return session
    }

    private fun launchStreamAddonsForSession(
        key: String,
        session: InFlightStreamsEntry,
        stremioType: String,
        encodedId: String,
        targetAddons: List<InstalledAddon>
    ) {
        val batchJob = prefetchScope.launch {
            targetAddons.forEach { addon ->
                launch(Dispatchers.IO) {
                    val outcome = fetchSingleStreamAddonWithRetry(addon, stremioType, encodedId)
                    var finalSnapshot: ProgressiveStreamsState? = null
                    synchronized(session.sessionLock) {
                        for (item in outcome.streams) {
                            val dedupKey = item.url ?: item.infoHash ?: item.externalUrl ?: item.id
                            if (session.seenKeys.add(dedupKey)) {
                                session.collectedStreams.add(item)
                            }
                        }
                        if (outcome.error != null) {
                            session.errorMap[addon.installKey] = FailedAddonInfo(
                                installKey = addon.installKey,
                                addonName = addon.manifest.name,
                                reason = outcome.error
                            )
                        } else {
                            session.errorMap.remove(addon.installKey)
                        }
                        session.completedAddons += 1
                        val snapshot = buildProgressiveSnapshotLocked(session)
                        session.stateFlow.value = snapshot
                        if (snapshot.isComplete) {
                            finalSnapshot = snapshot
                        }
                    }
                    finalSnapshot?.let { done ->
                        synchronized(cacheLock) {
                            if (inFlightFetches[key] === session) {
                                inFlightFetches.remove(key)
                            }
                            val canKeep = session.mediaKey == null ||
                                activeMediaKeys.isEmpty() ||
                                session.mediaKey in activeMediaKeys
                            if (canKeep && (done.streams.isNotEmpty() || done.errors.isEmpty())) {
                                streamsCache[key] = CachedStreamsEntry(
                                    mediaKey = session.mediaKey,
                                    state = done.copy(fromCache = false),
                                    cachedAtMs = System.currentTimeMillis()
                                )
                            }
                        }
                    }
                }
            }
        }
        synchronized(session.sessionLock) {
            session.jobs.add(batchJob)
        }
    }

    fun observeStreams(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>,
        forceRefresh: Boolean = false,
        mediaKey: String? = null
    ): StateFlow<ProgressiveStreamsState> {
        if (imdbId.isBlank()) {
            return MutableStateFlow(ProgressiveStreamsState(isComplete = true)).asStateFlow()
        }
        val key = buildStreamCacheKey(mediaType, imdbId, season, episode, addons)
        val now = System.currentTimeMillis()
        val staleToCancel = mutableListOf<Job>()
        val flow = synchronized(cacheLock) {
            if (!forceRefresh) {
                val cached = getFreshStreamCachedLocked(key, now)
                if (cached != null) {
                    return@synchronized MutableStateFlow(cached).asStateFlow()
                }
                val existing = inFlightFetches[key]
                if (existing != null && !existing.stateFlow.value.isComplete) {
                    return@synchronized existing.stateFlow.asStateFlow()
                }
            } else {
                inFlightFetches.remove(key)?.let { old ->
                    synchronized(old.sessionLock) {
                        staleToCancel.addAll(old.jobs)
                        old.jobs.clear()
                    }
                }
                streamsCache.remove(key)
            }
            val started = startStreamSessionLocked(key, mediaKey, mediaType, imdbId, season, episode, addons)
            started.stateFlow.asStateFlow()
        }
        staleToCancel.forEach { it.cancel() }
        return flow
    }

    fun retryFailedAddons(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>,
        failedInstallKeys: Set<String>,
        mediaKey: String? = null
    ): StateFlow<ProgressiveStreamsState> {
        if (imdbId.isBlank() || failedInstallKeys.isEmpty()) {
            return observeStreams(mediaType, imdbId, season, episode, addons, forceRefresh = false, mediaKey = mediaKey)
        }
        val stremioType = if (mediaType == MediaType.TV) "series" else "movie"
        val mediaId = if (mediaType == MediaType.TV && season != null && episode != null) {
            "$imdbId:$season:$episode"
        } else {
            imdbId
        }
        val encodedId = URLEncoder.encode(mediaId, "UTF-8").replace("+", "%20")
        val retryAddons = addons.filter {
            it.enabled &&
                it.supportsStreams &&
                it.installKey in failedInstallKeys &&
                (it.manifest.types.isEmpty() || it.manifest.types.any { t -> t.equals(stremioType, ignoreCase = true) })
        }
        if (retryAddons.isEmpty()) {
            return observeStreams(mediaType, imdbId, season, episode, addons, forceRefresh = false, mediaKey = mediaKey)
        }

        val key = buildStreamCacheKey(mediaType, imdbId, season, episode, addons)
        val now = System.currentTimeMillis()
        val session = synchronized(cacheLock) {
            val active = inFlightFetches[key]
            if (active != null && !active.stateFlow.value.isComplete) {
                synchronized(active.sessionLock) {
                    val actualRetry = retryAddons.filter { it.installKey in active.errorMap }
                    if (actualRetry.isNotEmpty()) {
                        actualRetry.forEach { active.errorMap.remove(it.installKey) }
                        active.totalAddons += actualRetry.size
                        active.stateFlow.value = buildProgressiveSnapshotLocked(active)
                        launchStreamAddonsForSession(key, active, stremioType, encodedId, actualRetry)
                    }
                }
                active
            } else {
                val baseState = getFreshStreamCachedLocked(key, now)
                    ?: ProgressiveStreamsState(isComplete = true)
                val newSession = InFlightStreamsEntry(mediaKey = mediaKey, stateFlow = MutableStateFlow(baseState))
                synchronized(newSession.sessionLock) {
                    baseState.streams.forEach { item ->
                        val dedupKey = item.url ?: item.infoHash ?: item.externalUrl ?: item.id
                        if (newSession.seenKeys.add(dedupKey)) {
                            newSession.collectedStreams.add(item)
                        }
                    }
                    baseState.failedAddons.forEach { info ->
                        if (info.installKey !in failedInstallKeys) {
                            newSession.errorMap[info.installKey] = info
                        }
                    }
                    val previousDone = (baseState.completedStreamAddons - retryAddons.size).coerceAtLeast(0)
                    newSession.completedAddons = previousDone
                    newSession.totalAddons = previousDone + retryAddons.size
                    newSession.stateFlow.value = buildProgressiveSnapshotLocked(newSession)
                }
                inFlightFetches[key] = newSession
                launchStreamAddonsForSession(key, newSession, stremioType, encodedId, retryAddons)
                newSession
            }
        }
        return session.stateFlow.asStateFlow()
    }

    private fun startSubtitleSessionLocked(
        key: String,
        mediaKey: String?,
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>
    ): InFlightSubtitlesEntry {
        val stremioType = if (mediaType == MediaType.TV) "series" else "movie"
        val mediaId = if (mediaType == MediaType.TV && season != null && episode != null) {
            "$imdbId:$season:$episode"
        } else {
            imdbId
        }
        val encodedId = URLEncoder.encode(mediaId, "UTF-8").replace("+", "%20")
        val subtitleAddons = addons.filter {
            it.enabled &&
                it.supportsSubtitles &&
                it.supportsIdPrefix(imdbId) &&
                (it.manifest.types.isEmpty() || it.manifest.types.any { t -> t.equals(stremioType, ignoreCase = true) })
        }
        if (subtitleAddons.isEmpty()) {
            return InFlightSubtitlesEntry(
                mediaKey = mediaKey,
                stateFlow = MutableStateFlow(SubtitlesLoadState(isLoading = false, isComplete = true))
            )
        }

        val session = InFlightSubtitlesEntry(
            mediaKey = mediaKey,
            stateFlow = MutableStateFlow(SubtitlesLoadState(isLoading = true, isComplete = false)),
            totalAddons = subtitleAddons.size,
            completedAddons = 0
        )
        inFlightSubtitles[key] = session

        val batchJob = prefetchScope.launch {
            subtitleAddons.forEach { addon ->
                launch(Dispatchers.IO) {
                    val attempt = fetchSingleSubtitleAddonWithRetry(addon, stremioType, encodedId)
                    var finalSnapshot: SubtitlesLoadState? = null
                    var hadFailure = false
                    synchronized(session.sessionLock) {
                        var changed = false
                        if (!attempt.succeeded) {
                            session.failedAddons += 1
                        }
                        for (sub in attempt.items) {
                            val normUrl = sub.url.trim()
                            val existingIdx = session.urlIndexByUrl[normUrl]
                            if (existingIdx == null) {
                                session.urlIndexByUrl[normUrl] = session.collectedSubtitles.size
                                session.collectedSubtitles.add(sub)
                                changed = true
                            } else {
                                val existing = session.collectedSubtitles[existingIdx]
                                if (existing.fileName.isNullOrBlank() && !sub.fileName.isNullOrBlank()) {
                                    session.collectedSubtitles[existingIdx] = existing.copy(
                                        fileName = sub.fileName,
                                        label = existing.label ?: sub.label
                                    )
                                    changed = true
                                }
                            }
                        }
                        session.completedAddons += 1
                        val complete = session.completedAddons >= session.totalAddons
                        if (changed || complete) {
                            val snapshot = SubtitlesLoadState(
                                subtitles = session.collectedSubtitles.toList(),
                                isLoading = !complete,
                                isComplete = complete
                            )
                            session.stateFlow.value = snapshot
                            if (complete) {
                                finalSnapshot = snapshot
                                hadFailure = session.failedAddons > 0
                            }
                        }
                    }
                    finalSnapshot?.let { done ->
                        synchronized(cacheLock) {
                            if (inFlightSubtitles[key] === session) {
                                inFlightSubtitles.remove(key)
                            }
                            val canKeep = session.mediaKey == null ||
                                activeMediaKeys.isEmpty() ||
                                session.mediaKey in activeMediaKeys
                            // Never cache an empty subtitle list when any subtitle addon failed/timed out,
                            // so opening WatchScreen or retrying will fetch fresh subtitles automatically.
                            val worthCaching = done.subtitles.isNotEmpty() || !hadFailure
                            if (canKeep && worthCaching) {
                                subtitleCache[key] = CachedSubtitlesEntry(
                                    mediaKey = session.mediaKey,
                                    state = done,
                                    cachedAtMs = System.currentTimeMillis()
                                )
                            }
                        }
                    }
                }
            }
        }
        session.job = batchJob
        return session
    }

    fun observeSubtitles(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>,
        forceRefresh: Boolean = false,
        mediaKey: String? = null
    ): StateFlow<SubtitlesLoadState> {
        if (imdbId.isBlank()) {
            return MutableStateFlow(SubtitlesLoadState(isComplete = true)).asStateFlow()
        }
        val key = buildSubtitleCacheKey(mediaType, imdbId, season, episode, addons)
        val now = System.currentTimeMillis()
        var staleToCancel: Job? = null
        val flow = synchronized(cacheLock) {
            if (!forceRefresh) {
                val cached = getFreshSubtitleCachedLocked(key, now)
                if (cached != null) {
                    return@synchronized MutableStateFlow(cached).asStateFlow()
                }
                val existing = inFlightSubtitles[key]
                if (existing != null && !existing.stateFlow.value.isComplete) {
                    return@synchronized existing.stateFlow.asStateFlow()
                }
            } else {
                staleToCancel = inFlightSubtitles.remove(key)?.job
                subtitleCache.remove(key)
            }
            val started = startSubtitleSessionLocked(key, mediaKey, mediaType, imdbId, season, episode, addons)
            started.stateFlow.asStateFlow()
        }
        staleToCancel?.cancel()
        return flow
    }

    fun prefetchSubtitles(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>,
        mediaKey: String? = null
    ) {
        if (imdbId.isBlank()) return
        if (addons.none { it.enabled && it.supportsSubtitles }) return
        observeSubtitles(
            mediaType = mediaType,
            imdbId = imdbId,
            season = season,
            episode = episode,
            addons = addons,
            forceRefresh = false,
            mediaKey = mediaKey
        )
    }

    fun getCachedStreams(
        mediaType: MediaType,
        imdbId: String,
        season: Int?,
        episode: Int?,
        addons: List<InstalledAddon>
    ): FetchStreamsResult? {
        if (imdbId.isBlank()) return null
        val sKey = buildStreamCacheKey(mediaType, imdbId, season, episode, addons)
        val subKey = buildSubtitleCacheKey(mediaType, imdbId, season, episode, addons)
        val now = System.currentTimeMillis()
        return synchronized(cacheLock) {
            val streamState = getFreshStreamCachedLocked(sKey, now)
                ?: inFlightFetches[sKey]?.stateFlow?.value?.takeIf { it.streams.isNotEmpty() }
                ?: return@synchronized null
            val subs = getFreshSubtitleCachedLocked(subKey, now)?.subtitles
                ?: inFlightSubtitles[subKey]?.stateFlow?.value?.subtitles
                ?: emptyList()
            FetchStreamsResult(
                streams = streamState.streams,
                subtitles = subs,
                errors = streamState.errors
            )
        }
    }

    private val LANG_PAIRS = listOf(
        "dual audio" to "Dual Audio",
        "dual-audio" to "Dual Audio",
        "dual.audio" to "Dual Audio",
        "dual_audio" to "Dual Audio",
        "multi audio" to "Multi",
        "multi-audio" to "Multi",
        "multi.audio" to "Multi",
        "multi_audio" to "Multi",
        "multilingual" to "Multi",
        "multi" to "Multi",
        "hindi" to "Hindi",
        "english" to "English",
        "tamil" to "Tamil",
        "telugu" to "Telugu",
        "malayalam" to "Malayalam",
        "kannada" to "Kannada",
        "bengali" to "Bengali",
        "punjabi" to "Punjabi",
        "marathi" to "Marathi",
        "japanese" to "Japanese",
        "korean" to "Korean",
        "spanish" to "Spanish",
        "latino" to "Spanish",
        "castellano" to "Spanish",
        "french" to "French",
        "german" to "German",
        "italian" to "Italian",
        "portuguese" to "Portuguese",
        "russian" to "Russian",
        "arabic" to "Arabic",
        "chinese" to "Chinese"
    )

    private val SHORT_LANG_REGEXES = listOf(
        Regex("(?<![a-z0-9])dual(?![a-z0-9])") to "Dual Audio",
        Regex("(?<![a-z0-9])hin(?![a-z0-9])") to "Hindi",
        Regex("(?<![a-z0-9])eng(?![a-z0-9])") to "English",
        Regex("(?<![a-z0-9])tam(?![a-z0-9])") to "Tamil",
        Regex("(?<![a-z0-9])tel(?![a-z0-9])") to "Telugu",
        Regex("(?<![a-z0-9])mal(?![a-z0-9])") to "Malayalam",
        Regex("(?<![a-z0-9])kan(?![a-z0-9])") to "Kannada",
        Regex("(?<![a-z0-9])ben(?![a-z0-9])") to "Bengali",
        Regex("(?<![a-z0-9])pun(?![a-z0-9])") to "Punjabi",
        Regex("(?<![a-z0-9])(?:jpn|jap)(?![a-z0-9])") to "Japanese",
        Regex("(?<![a-z0-9])kor(?![a-z0-9])") to "Korean",
        Regex("(?<![a-z0-9])(?:spa|esp)(?![a-z0-9])") to "Spanish",
        Regex("(?<![a-z0-9])(?:fre|fra|vff|vfq)(?![a-z0-9])") to "French",
        Regex("(?<![a-z0-9])(?:ger|deu)(?![a-z0-9])") to "German",
        Regex("(?<![a-z0-9])ita(?![a-z0-9])") to "Italian",
        Regex("(?<![a-z0-9])por(?![a-z0-9])") to "Portuguese",
        Regex("(?<![a-z0-9])rus(?![a-z0-9])") to "Russian"
    )

    private val FLAG_LANG_PAIRS = listOf(
        "🇬🇧" to "English",
        "🇺🇸" to "English",
        "🇯🇵" to "Japanese",
        "🇰🇷" to "Korean",
        "🇪🇸" to "Spanish",
        "🇲🇽" to "Spanish",
        "🇫🇷" to "French",
        "🇩🇪" to "German",
        "🇮🇹" to "Italian",
        "🇵🇹" to "Portuguese",
        "🇧🇷" to "Portuguese",
        "🇷🇺" to "Russian",
        "🇨🇳" to "Chinese"
    )

    private val NON_HINDI_INDIAN_LANGS = setOf(
        "Tamil", "Telugu", "Malayalam", "Kannada", "Bengali", "Punjabi", "Marathi"
    )

    private val SIZE_REGEX = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:TiB|TB|GiB|GB|MiB|MB)\\b", RegexOption.IGNORE_CASE)
    private val CODEC_HEVC_REGEX = Regex("(?<![a-z0-9])(?:x265|hevc|h[ ._-]?265)(?![a-z0-9])")
    private val CODEC_H264_REGEX = Regex("(?<![a-z0-9])(?:x264|h[ ._-]?264|avc)(?![a-z0-9])")
    private val CODEC_AV1_REGEX = Regex("(?<![a-z0-9])av1(?![a-z0-9])")

    private val RELEASE_REMUX_REGEX = Regex("(?<![a-z0-9])(?:bd[ ._-]?remux|uhd[ ._-]?remux|remux)(?![a-z0-9])")
    private val RELEASE_BLURAY_REGEX = Regex("(?<![a-z0-9])(?:blu[ ._-]?ray|bdrip|brrip|uhdbd)(?![a-z0-9])")
    private val RELEASE_WEBDL_REGEX = Regex("(?<![a-z0-9])(?:web[ ._-]?dl|webdl)(?![a-z0-9])")
    private val RELEASE_WEBRIP_REGEX = Regex("(?<![a-z0-9])(?:web[ ._-]?rip|webrip)(?![a-z0-9])")
    private val RELEASE_WEB_REGEX = Regex("(?<![a-z0-9])web(?![a-z0-9])")
    private val RELEASE_HDTV_REGEX = Regex("(?<![a-z0-9])hdtv(?![a-z0-9])")
    private val RELEASE_HDRIP_REGEX = Regex("(?<![a-z0-9])hdrip(?![a-z0-9])")
    private val RELEASE_CAM_REGEX = Regex("(?<![a-z0-9])(?:cam|camrip|hdcam|hdts|telesync|telecine|tsrip)(?![a-z0-9])")

    private val AUDIO_ATMOS_REGEX = Regex("(?<![a-z0-9])atmos(?![a-z0-9])")
    private val AUDIO_DTSX_REGEX = Regex("(?<![a-z0-9])dts[ .:_-]?x(?![a-z0-9])")
    private val AUDIO_DTSHD_REGEX = Regex("(?<![a-z0-9])dts[ ._-]?hd(?:[ ._-]?ma)?(?![a-z0-9])")
    private val AUDIO_TRUEHD_REGEX = Regex("(?<![a-z0-9])true[ ._-]?hd(?![a-z0-9])")
    private val AUDIO_DDP_REGEX = Regex("(?<![a-z0-9])(?:ddp|dd\\+|e[ ._-]?ac[ ._-]?3|eac3)(?![a-z0-9])")
    private val AUDIO_DTS_REGEX = Regex("(?<![a-z0-9])dts(?![a-z0-9])")
    private val AUDIO_AC3_REGEX = Regex("(?<![a-z0-9])(?:dd5\\.1|dd[ ._-]?5\\.1|ac[ ._-]?3|dolby[ ._-]?digital)(?![a-z0-9])")
    private val AUDIO_FLAC_REGEX = Regex("(?<![a-z0-9])flac(?![a-z0-9])")
    private val AUDIO_OPUS_REGEX = Regex("(?<![a-z0-9])opus(?![a-z0-9])")
    private val AUDIO_AAC_REGEX = Regex("(?<![a-z0-9])aac(?![a-z0-9])")
    private val AUDIO_71_REGEX = Regex("(?<![a-z0-9])7\\.1(?![a-z0-9])")
    private val AUDIO_51_REGEX = Regex("(?<![a-z0-9])5\\.1(?![a-z0-9])")
    private val AUDIO_20_REGEX = Regex("(?<![a-z0-9])2\\.0(?![a-z0-9])")
    private val VIDEO_EXT_REGEX = Regex("\\.(?:mkv|mp4|m4v|avi|mov|ts|webm|flv|3gp|m3u8|mpd)$", RegexOption.IGNORE_CASE)
    private val RES_4K_FALLBACK_REGEX = Regex("(?<![a-z0-9])(?:4k|uhd)(?![a-z0-9])")
    private val RES_TOKEN_STRIP_REGEX = Regex("(?i)(?<![a-z0-9])(?:2160p|4k|uhd|1080[pi]|720p|480p|576p|sd)(?![a-z0-9])")
    private val STAT_LINE_PREFIX_REGEX = Regex("^(?:👤|💾|⚙️?|🔍|🌐|🔊|📦|⚡|🕒|🌱|🧲)")
    private val FILE_LINE_PREFIX_REGEX = Regex("^(?:📁|📄|🎬|🎞️?|🎥|▶|•|\\|)+\\s*")

    private val json by lazy {
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }
    }

    private val client: OkHttpClient by lazy {
        CineVaultApplication.instance.baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private val streamClient: OkHttpClient by lazy {
        CineVaultApplication.instance.baseOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(65, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun <T> executeCancellable(
        request: Request,
        httpClient: OkHttpClient = client,
        block: (Response) -> T
    ): T {
        val call = httpClient.newCall(request)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { call.cancel() }
            }
        }
        return try {
            call.execute().use(block)
        } catch (e: IOException) {
            coroutineContext.ensureActive()
            throw e
        } finally {
            cancelHandle?.dispose()
        }
    }

    @Serializable
    private data class RawProxyHeaders(
        val request: Map<String, String>? = null
    )

    @Serializable
    private data class RawBehaviorHints(
        val proxyHeaders: RawProxyHeaders? = null,
        val filename: String? = null,
        val videoSize: Long? = null
    )

    @Serializable
    private data class RawStream(
        val name: String? = null,
        val title: String? = null,
        val description: String? = null,
        val url: String? = null,
        val externalUrl: String? = null,
        val infoHash: String? = null,
        val fileIdx: Int? = null,
        val behaviorHints: RawBehaviorHints? = null,
        val subtitles: List<RawSubtitle>? = null
    )

    @Serializable
    private data class StreamListResponse(val streams: List<RawStream>? = null)

    @Serializable
    private data class RawSubtitle(
        val id: JsonElement? = null,
        val lang: String? = null,
        val url: String? = null,
        val name: String? = null,
        val title: String? = null,
        val label: String? = null,
        val description: String? = null,
        val release: String? = null,
        val releaseName: String? = null,
        @SerialName("release_name") val releaseNameSnake: String? = null,
        val filename: String? = null,
        val fileName: String? = null,
        @SerialName("file_name") val fileNameSnake: String? = null,
        val format: String? = null,
        @SerialName("SubFileName") val subFileName: String? = null
    )

    @Serializable
    private data class SubtitleListResponse(val subtitles: List<RawSubtitle>? = null)

    fun normalizeManifestURL(raw: String): Pair<String, String>? {
        var trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.lowercase(Locale.US).startsWith("stremio://")) {
            trimmed = "https://" + trimmed.substring("stremio://".length)
        }
        if (!trimmed.lowercase(Locale.US).startsWith("http://") && !trimmed.lowercase(Locale.US).startsWith("https://")) {
            trimmed = "https://$trimmed"
        }

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (uri.host.isNullOrBlank()) return null

        var clean = trimmed.trimEnd('/')
        if (clean.lowercase(Locale.US).endsWith("/configure")) {
            clean = clean.dropLast("/configure".length).trimEnd('/')
        }
        return if (clean.lowercase(Locale.US).endsWith("/manifest.json")) {
            val base = clean.dropLast("/manifest.json".length)
            clean to base
        } else {
            "$clean/manifest.json" to clean
        }
    }

    suspend fun fetchManifest(rawUrl: String): FetchedManifest = withContext(Dispatchers.IO) {
        val (manifestUrl, baseUrl) = normalizeManifestURL(rawUrl)
            ?: throw IOException("Invalid Stremio addon URL.")

        val req = Request.Builder()
            .url(manifestUrl)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        executeCancellable(req) { res ->
            if (!res.isSuccessful) {
                throw IOException("Failed to fetch addon manifest.json (HTTP ${res.code}).")
            }
            val body = res.body?.string() ?: throw IOException("Empty manifest response.")
            val manifest = json.decodeFromString<StremioManifest>(body)
            FetchedManifest(manifestUrl = manifestUrl, baseUrl = baseUrl, manifest = manifest)
        }
    }

    private suspend fun fetchSingleStreamAddonOnce(
        addon: InstalledAddon,
        stremioType: String,
        encodedId: String
    ): StreamAddonAttempt {
        val endpoint = "${addon.baseUrl}/stream/$stremioType/$encodedId.json"
        val startMs = System.currentTimeMillis()
        return try {
            val result = withTimeoutOrNull(ADDON_STREAM_TIMEOUT_MS) {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .build()
                executeCancellable(req, httpClient = streamClient) { res ->
                    val elapsed = System.currentTimeMillis() - startMs
                    if (!res.isSuccessful) {
                        val is4xx = res.code in 400..499
                        return@executeCancellable StreamAddonAttempt(
                            streams = emptyList(),
                            error = "HTTP ${res.code}",
                            retryable = !is4xx,
                            elapsedMs = elapsed
                        )
                    }
                    val body = res.body?.string().orEmpty()
                    val decoded = json.decodeFromString<StreamListResponse>(body)
                    val parsed = decoded.streams.orEmpty().mapIndexedNotNull { idx, raw ->
                        val item = parseRawStream(raw, addon.manifest.name, idx)
                        if (SourceFilterEngine.isUnsupportedOrNonVideoStream(item)) null else item
                    }
                    StreamAddonAttempt(
                        streams = parsed,
                        error = null,
                        retryable = false,
                        elapsedMs = elapsed
                    )
                }
            }
            result ?: StreamAddonAttempt(
                streams = emptyList(),
                error = "Timed out",
                retryable = false,
                elapsedMs = System.currentTimeMillis() - startMs
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            val isTimeout = e is java.net.SocketTimeoutException || e.cause is java.net.SocketTimeoutException
            val reason = if (isTimeout) "Timed out" else (e.localizedMessage ?: "Error")
            val shouldRetry = !isTimeout || elapsed < ADDON_FAST_TIMEOUT_RETRY_THRESHOLD_MS
            StreamAddonAttempt(
                streams = emptyList(),
                error = reason,
                retryable = shouldRetry,
                elapsedMs = elapsed
            )
        }
    }

    private suspend fun fetchSingleStreamAddonWithRetry(
        addon: InstalledAddon,
        stremioType: String,
        encodedId: String
    ): StreamAddonAttempt {
        val first = fetchSingleStreamAddonOnce(addon, stremioType, encodedId)
        if (first.error == null || !first.retryable) return first
        delay(ADDON_RETRY_DELAY_MS)
        return fetchSingleStreamAddonOnce(addon, stremioType, encodedId)
    }

    private suspend fun fetchSingleSubtitleAddonOnce(
        addon: InstalledAddon,
        stremioType: String,
        encodedId: String
    ): SubtitleAddonAttempt {
        val endpoint = "${addon.baseUrl}/subtitles/$stremioType/$encodedId.json"
        return try {
            val result = withTimeoutOrNull(ADDON_SUBTITLE_TIMEOUT_MS) {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .build()
                executeCancellable(req) { res ->
                    if (!res.isSuccessful) {
                        val retryable = res.code == 429 || res.code >= 500
                        return@executeCancellable SubtitleAddonAttempt(
                            items = emptyList(),
                            succeeded = false,
                            retryable = retryable
                        )
                    }
                    val body = res.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@executeCancellable SubtitleAddonAttempt(
                            items = emptyList(),
                            succeeded = true,
                            retryable = false
                        )
                    }
                    val decoded = json.decodeFromString<SubtitleListResponse>(body)
                    val parsed = decoded.subtitles.orEmpty().mapIndexedNotNull { idx, raw ->
                        parseRawSubtitle(
                            raw = raw,
                            baseUrl = addon.baseUrl,
                            idPrefix = addon.installKey,
                            addonName = addon.manifest.name,
                            idx = idx
                        )
                    }
                    SubtitleAddonAttempt(items = parsed, succeeded = true, retryable = false)
                }
            }
            result ?: SubtitleAddonAttempt(items = emptyList(), succeeded = false, retryable = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SubtitleAddonAttempt(items = emptyList(), succeeded = false, retryable = true)
        }
    }

    private suspend fun fetchSingleSubtitleAddonWithRetry(
        addon: InstalledAddon,
        stremioType: String,
        encodedId: String
    ): SubtitleAddonAttempt {
        val first = fetchSingleSubtitleAddonOnce(addon, stremioType, encodedId)
        if (first.succeeded || !first.retryable) return first
        delay(ADDON_SUBTITLE_RETRY_DELAY_MS)
        return fetchSingleSubtitleAddonOnce(addon, stremioType, encodedId)
    }

    private fun parseRawSubtitle(
        raw: RawSubtitle,
        baseUrl: String,
        idPrefix: String,
        addonName: String,
        idx: Int
    ): SubtitleTrackItem? {
        val rawSubUrl = raw.url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val resolvedUrl = resolveSubtitleUrl(baseUrl, rawSubUrl)
        val rawId = (raw.id as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val rawLang = raw.lang?.trim()?.takeIf { it.isNotBlank() } ?: "und"
        val extractedFileName = SubtitleDisplayHelper.extractSubtitleFileName(
            explicitCandidates = listOf(
                raw.subFileName,
                raw.filename,
                raw.fileName,
                raw.fileNameSnake,
                raw.releaseName,
                raw.releaseNameSnake,
                raw.release,
                raw.label,
                raw.title,
                raw.name,
                raw.description
            ),
            url = resolvedUrl,
            rawId = rawId,
            language = rawLang,
            addonName = addonName
        )
        val displayDetail = listOf(
            raw.label,
            raw.title,
            raw.name,
            raw.subFileName,
            raw.filename,
            raw.fileName,
            raw.fileNameSnake,
            raw.releaseName,
            raw.releaseNameSnake,
            raw.release
        ).firstOrNull { !it.isNullOrBlank() }?.trim()
        val fmt = raw.format?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
            ?: inferSubtitleFormat(resolvedUrl, extractedFileName ?: displayDetail)
        return SubtitleTrackItem(
            id = "$idPrefix:${rawId ?: "$idx-$rawLang"}",
            language = rawLang,
            url = resolvedUrl,
            addonName = addonName,
            label = displayDetail,
            fileName = extractedFileName,
            formatHint = fmt
        )
    }

    private fun resolveSubtitleUrl(baseUrl: String, rawUrl: String): String {
        val lower = rawUrl.lowercase(Locale.US)
        if (lower.startsWith("http://") || lower.startsWith("https://")) return rawUrl
        return runCatching {
            URI(baseUrl.trimEnd('/') + "/").resolve(rawUrl).toString()
        }.getOrDefault(rawUrl)
    }

    private fun inferSubtitleFormat(url: String, label: String?): String? {
        val combined = "${url.substringBefore('?')} ${label.orEmpty()}".lowercase(Locale.US)
        return when {
            combined.contains(".vtt") -> "vtt"
            combined.contains(".ass") -> "ass"
            combined.contains(".ssa") -> "ssa"
            combined.contains(".srt") -> "srt"
            else -> null
        }
    }

    private fun parseRawStream(raw: RawStream, addonName: String, index: Int): ParsedStream {
        val primaryTitle = raw.name?.trim()?.takeIf { it.isNotEmpty() } ?: addonName
        val detailText = listOfNotNull(
            raw.title?.trim()?.takeIf { it.isNotEmpty() },
            raw.description?.trim()?.takeIf { it.isNotEmpty() }
        ).distinct().joinToString("\n")
        val hintFilenameRaw = raw.behaviorHints?.filename?.trim().orEmpty()
        val combined = "$primaryTitle $detailText $hintFilenameRaw ${raw.url.orEmpty()}"
        val lower = combined.lowercase()

        val streamUrl = raw.url?.trim()?.takeIf { it.isNotBlank() }
        val extUrl = raw.externalUrl?.trim()?.takeIf { it.isNotBlank() }
        val isTorrent = streamUrl == null && !raw.infoHash.isNullOrBlank()
        val isHLS = lower.contains(".m3u8")

        val reason = when {
            streamUrl != null -> null
            isTorrent -> "P2P BitTorrent source. Requires a Debrid HTTP stream for ExoPlayer."
            else -> "External link only"
        }

        val qualityText = "$primaryTitle $detailText ${raw.behaviorHints?.filename.orEmpty()}"
            .lowercase(Locale.US)
        val resolution = when {
            qualityText.contains("2160p") -> "4K"
            qualityText.contains("1080p") -> "1080p"
            qualityText.contains("720p") -> "720p"
            qualityText.contains("480p") -> "480p"
            RES_4K_FALLBACK_REGEX.containsMatchIn(qualityText) -> "4K"
            else -> null
        }

        val codec = when {
            CODEC_HEVC_REGEX.containsMatchIn(lower) -> "HEVC"
            CODEC_H264_REGEX.containsMatchIn(lower) -> "H.264"
            CODEC_AV1_REGEX.containsMatchIn(lower) -> "AV1"
            else -> null
        }

        val releaseType = when {
            RELEASE_REMUX_REGEX.containsMatchIn(lower) -> "Remux"
            RELEASE_BLURAY_REGEX.containsMatchIn(lower) -> "BluRay"
            RELEASE_WEBDL_REGEX.containsMatchIn(lower) -> "WEB-DL"
            RELEASE_WEBRIP_REGEX.containsMatchIn(lower) -> "WEBRip"
            RELEASE_WEB_REGEX.containsMatchIn(lower) -> "WEB-DL"
            RELEASE_HDTV_REGEX.containsMatchIn(lower) -> "HDTV"
            RELEASE_HDRIP_REGEX.containsMatchIn(lower) -> "HDRip"
            RELEASE_CAM_REGEX.containsMatchIn(lower) -> "CAM"
            else -> null
        }

        val audioFormat = when {
            AUDIO_ATMOS_REGEX.containsMatchIn(lower) -> "Atmos"
            AUDIO_DTSX_REGEX.containsMatchIn(lower) -> "DTS:X"
            AUDIO_DTSHD_REGEX.containsMatchIn(lower) -> "DTS-HD"
            AUDIO_TRUEHD_REGEX.containsMatchIn(lower) -> "TrueHD"
            AUDIO_DDP_REGEX.containsMatchIn(lower) -> if (AUDIO_51_REGEX.containsMatchIn(lower)) "DD+ 5.1" else "DD+"
            AUDIO_DTS_REGEX.containsMatchIn(lower) -> "DTS"
            AUDIO_AC3_REGEX.containsMatchIn(lower) -> if (AUDIO_51_REGEX.containsMatchIn(lower)) "DD 5.1" else "AC3"
            AUDIO_FLAC_REGEX.containsMatchIn(lower) -> "FLAC"
            AUDIO_OPUS_REGEX.containsMatchIn(lower) -> "Opus"
            AUDIO_AAC_REGEX.containsMatchIn(lower) -> "AAC"
            AUDIO_71_REGEX.containsMatchIn(lower) -> "7.1"
            AUDIO_51_REGEX.containsMatchIn(lower) -> "5.1"
            AUDIO_20_REGEX.containsMatchIn(lower) -> "2.0"
            else -> null
        }

        val audioTags = mutableListOf<String>()
        for ((needle, label) in LANG_PAIRS) {
            if (lower.contains(needle) && !audioTags.contains(label)) {
                audioTags.add(label)
            }
        }
        for ((regex, label) in SHORT_LANG_REGEXES) {
            if (!audioTags.contains(label) && regex.containsMatchIn(lower)) {
                audioTags.add(label)
            }
        }
        for ((flag, label) in FLAG_LANG_PAIRS) {
            if (!audioTags.contains(label) && combined.contains(flag)) {
                audioTags.add(label)
            }
        }
        if (combined.contains("🇮🇳") && !audioTags.contains("Hindi") && audioTags.none { it in NON_HINDI_INDIAN_LANGS }) {
            audioTags.add("Hindi")
        }

        val hintSizeBytes = raw.behaviorHints?.videoSize?.takeIf { it > 0L } ?: 0L
        val rawSizeMatch = SIZE_REGEX.find(combined)?.value?.replace(',', '.')
        val sizeBytes = SourceFilterEngine.parseSizeString(rawSizeMatch ?: combined)
            .takeIf { it > 0L }
            ?: hintSizeBytes
        val sizeLabel = rawSizeMatch ?: formatStreamSize(hintSizeBytes)
        val videoFormatTags = SourceFilterEngine.extractVideoFormatTags(lower)
        val fileName = extractStreamFileName(
            hintFilename = raw.behaviorHints?.filename,
            detailText = detailText,
            primaryTitle = primaryTitle,
            addonName = addonName,
            streamUrl = streamUrl
        )
        val containerFormat = SourceFilterEngine.extractContainerFormat(
            url = streamUrl,
            fileName = fileName,
            title = primaryTitle,
            subtitle = detailText
        ) ?: if (isHLS) "HLS" else null
        val blockedHeaders = setOf("host", "content-length", "range", "connection", "accept-encoding")
        val safeHeaders = raw.behaviorHints?.proxyHeaders?.request
            ?.entries
            ?.mapNotNull { (k, v) ->
                val cleanKey = k.trim()
                val cleanVal = v.trim()
                if (cleanKey.isEmpty() || cleanVal.isEmpty()) null
                else if (cleanKey.lowercase(Locale.US) in blockedHeaders) null
                else cleanKey to cleanVal
            }
            ?.toMap()
            ?: emptyMap()

        val stableKey = streamUrl
            ?: raw.infoHash?.trim()?.takeIf { it.isNotEmpty() }
            ?: extUrl
            ?: "$addonName|$primaryTitle|$detailText"

        val inlineSubtitles = raw.subtitles.orEmpty().mapIndexedNotNull { subIdx, rawSub ->
            parseRawSubtitle(
                raw = rawSub,
                baseUrl = streamUrl ?: "",
                idPrefix = "stream-$addonName-$index",
                addonName = addonName,
                idx = subIdx
            )
        }

        return ParsedStream(
            id = stableKey,
            addonName = addonName,
            title = primaryTitle,
            subtitle = detailText.ifEmpty { addonName },
            fileName = fileName,
            url = streamUrl,
            externalUrl = extUrl,
            infoHash = raw.infoHash,
            fileIdx = raw.fileIdx,
            resolution = resolution,
            releaseType = releaseType,
            codec = codec,
            videoFormatTags = videoFormatTags,
            audioFormat = audioFormat,
            audioTags = audioTags,
            sizeLabel = sizeLabel,
            sizeBytes = sizeBytes,
            containerFormat = containerFormat,
            isHLS = isHLS,
            isTorrent = isTorrent,
            incompatibilityReason = reason,
            requestHeaders = safeHeaders,
            subtitles = inlineSubtitles
        )
    }

    private fun formatStreamSize(bytes: Long): String? {
        if (bytes <= 0L) return null
        val gb = bytes / 1_073_741_824.0
        if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb).replace(".00 GB", " GB")
        val mb = bytes / 1_048_576.0
        return if (mb >= 1.0) String.format(Locale.US, "%.0f MB", mb) else null
    }

    private fun extractStreamFileName(
        hintFilename: String?,
        detailText: String,
        primaryTitle: String,
        addonName: String,
        streamUrl: String?
    ): String? {
        hintFilename?.trim()?.takeIf { it.isNotBlank() }?.let { rawHint ->
            val tail = rawHint.substringAfterLast('/').substringAfterLast('\\').trim()
            if (tail.isNotBlank()) return tail
        }

        if (detailText.isNotBlank()) {
            val lines = detailText.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            val candidate = lines.firstOrNull { line ->
                !STAT_LINE_PREFIX_REGEX.containsMatchIn(line) &&
                    !line.equals(addonName, ignoreCase = true)
            } ?: lines.firstOrNull()
            val cleaned = candidate
                ?.replace(FILE_LINE_PREFIX_REGEX, "")
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals(addonName, ignoreCase = true) }
            if (cleaned != null) {
                val tail = if (cleaned.contains('/') && VIDEO_EXT_REGEX.containsMatchIn(cleaned)) {
                    cleaned.substringAfterLast('/').trim()
                } else {
                    cleaned
                }
                if (tail.isNotBlank()) return tail
            }
        }

        if (!streamUrl.isNullOrBlank()) {
            val rawSegment = streamUrl
                .substringBefore('?')
                .substringBefore('#')
                .substringAfterLast('/')
            if (rawSegment.isNotBlank()) {
                val decoded = runCatching { URLDecoder.decode(rawSegment, "UTF-8") }.getOrDefault(rawSegment).trim()
                if (decoded.isNotBlank() && VIDEO_EXT_REGEX.containsMatchIn(decoded)) {
                    return decoded
                }
            }
        }

        // Strip redundant add-on name and resolution from raw.name fallback so neither repeats in the UI.
        var fallback = primaryTitle.replace('\n', ' ').trim()
        if (addonName.isNotBlank()) {
            fallback = fallback.replace(Regex(Regex.escape(addonName), RegexOption.IGNORE_CASE), "")
        }
        fallback = fallback
            .replace(RES_TOKEN_STRIP_REGEX, "")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '-', '|', '·', '•', ':', '/', '[', ']')
        return fallback.takeIf { it.isNotBlank() }
    }
}
