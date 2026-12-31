package com.cinevault.tv

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import com.cinevault.tv.data.AppUpdateSettingsStore
import com.cinevault.tv.data.LibraryStore
import com.cinevault.tv.data.StreamingPlatformPreferencesStore
import com.cinevault.tv.data.TrailerRepository
import com.cinevault.tv.data.WatchNextManager
import com.cinevault.tv.network.AppDnsResolver
import com.cinevault.tv.network.DnsSettingsStore
import com.cinevault.tv.network.NetworkMonitor
import com.cinevault.tv.network.TMDBService
import com.cinevault.tv.player.AudioSettingsStore
import com.cinevault.tv.player.PlaybackCacheSettingsStore
import com.cinevault.tv.player.StreamDataSourceManager
import com.cinevault.tv.player.SourceFilterStore
import com.cinevault.tv.player.SpeedMeterSettingsStore
import com.cinevault.tv.player.SubtitleSettingsStore
import com.cinevault.tv.player.VideoSettingsStore
import com.cinevault.tv.ui.theme.LayoutModeStore
import com.cinevault.tv.util.PosterColorExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class CineVaultApplication : Application(), ImageLoaderFactory {
    val baseOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(appDnsResolver)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .dispatcher(Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            })
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val tmdbOkHttpClient: OkHttpClient by lazy {
        val defaultGetCacheControl = CacheControl.Builder()
            .maxAge(5, TimeUnit.MINUTES)
            .build()
            .toString()
        baseOkHttpClient.newBuilder()
            .cache(Cache(cacheDir.resolve("tmdb_http_cache"), 24L * 1024L * 1024L))
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                val response = chain.proceed(request)
                if (request.method.equals("GET", ignoreCase = true) &&
                    response.isSuccessful &&
                    !request.cacheControl.noCache &&
                    !request.cacheControl.noStore
                ) {
                    response.newBuilder()
                        .removeHeader("Pragma")
                        .header("Cache-Control", defaultGetCacheControl)
                        .build()
                } else {
                    response
                }
            }
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(this).also { it.start() } }
    val tmdbService: TMDBService by lazy { TMDBService(this) { tmdbOkHttpClient } }
    val trailerRepository: TrailerRepository by lazy { TrailerRepository(tmdbService) }
    val watchNextManager: WatchNextManager by lazy { WatchNextManager(this) }
    val libraryStore: LibraryStore by lazy { LibraryStore(this) { watchNextManager } }
    val streamDataSourceManager: StreamDataSourceManager by lazy { StreamDataSourceManager(this) { baseOkHttpClient } }
    val layoutModeStore: LayoutModeStore by lazy { LayoutModeStore(this) }
    val audioSettingsStore: AudioSettingsStore by lazy { AudioSettingsStore(this) }
    val videoSettingsStore: VideoSettingsStore by lazy { VideoSettingsStore(this) }
    val sourceFilterStore: SourceFilterStore by lazy { SourceFilterStore(this) }
    val subtitleSettingsStore: SubtitleSettingsStore by lazy { SubtitleSettingsStore(this) }
    val speedMeterSettingsStore: SpeedMeterSettingsStore by lazy { SpeedMeterSettingsStore(this) }
    val playbackCacheSettingsStore: PlaybackCacheSettingsStore by lazy { PlaybackCacheSettingsStore(this) }
    val platformPreferencesStore: StreamingPlatformPreferencesStore by lazy { StreamingPlatformPreferencesStore(this) }
    val appUpdateSettingsStore: AppUpdateSettingsStore by lazy { AppUpdateSettingsStore(this) }
    val dnsSettingsStore: DnsSettingsStore by lazy { DnsSettingsStore(this) }
    val appDnsResolver: AppDnsResolver by lazy { AppDnsResolver(dnsSettingsStore) }

    fun onDnsSettingsChanged() {
        appDnsResolver.invalidateCache()
        runCatching { baseOkHttpClient.connectionPool.evictAll() }
    }

    val isLowRamTv: Boolean by lazy {
        computeIsLowRamDevice(this)
    }

    private val appWarmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        appWarmupScope.launch {
            // Pre-warm SharedPreferences, stores & Coil ImageLoader off the main thread before first frame.
            layoutModeStore
            platformPreferencesStore
            tmdbService
            libraryStore
            imageLoader
            streamDataSourceManager.cleanupLegacyDiskCaches()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { PosterColorExtractor.clear() }
            runCatching { tmdbService.trimMemory(aggressive = aggressive) }
            runCatching { trailerRepository.trimMemory(aggressive = aggressive) }
        }
        if (aggressive) {
            runCatching { imageLoader.memoryCache?.clear() }
            runCatching { baseOkHttpClient.connectionPool.evictAll() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { PosterColorExtractor.clear() }
        runCatching { tmdbService.trimMemory(aggressive = true) }
        runCatching { trailerRepository.trimMemory(aggressive = true) }
        runCatching { imageLoader.memoryCache?.clear() }
        runCatching { baseOkHttpClient.connectionPool.evictAll() }
    }

    override fun newImageLoader(): ImageLoader {
        val lowRam = isLowRamTv
        val decodeParallelism = if (lowRam) 2 else Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val memoryPercent = if (lowRam) 0.15 else 0.25
        val diskBytes = if (lowRam) 128L * 1024L * 1024L else 200L * 1024L * 1024L
        return ImageLoader.Builder(this)
            .okHttpClient {
                // Reuse OkHttp connection pool/dispatcher while keeping Coil's DiskCache as the single image cache.
                baseOkHttpClient.newBuilder().cache(null).build()
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(memoryPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            .allowHardware(true)
            .allowRgb565(true)
            .bitmapFactoryMaxParallelism(decodeParallelism)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    companion object {
        // Classifies 1.5-2 GB Android TV boxes/sticks (where largeHeap=true inflates JVM maxMemory
        // to 512 MB while physical RAM remains constrained for 4K hardware codecs + remux buffers).
        private const val LOW_RAM_PHYSICAL_THRESHOLD_BYTES = 2_300_000_000L

        lateinit var instance: CineVaultApplication
            private set

        fun isLowRamDevice(context: Context): Boolean {
            if (::instance.isInitialized) return instance.isLowRamTv
            return computeIsLowRamDevice(context)
        }

        private fun computeIsLowRamDevice(context: Context): Boolean {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            return am?.isLowRamDevice == true ||
                (memInfo.totalMem in 1L until LOW_RAM_PHYSICAL_THRESHOLD_BYTES) ||
                Runtime.getRuntime().maxMemory() <= 200L * 1024L * 1024L
        }
    }
}
