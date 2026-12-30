package com.cinevault.tv.network

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DnsTestResult(
    val success: Boolean,
    val providerLabel: String,
    val latencyMs: Long,
    val resolvedIp: String? = null,
    val errorMessage: String? = null
)

/**
 * Hot-swappable encrypted DNS-over-HTTPS (DoH) resolver with IPv4-first ordering,
 * bounded in-memory TTL caching, LAN/literal-IP bypass, and safe system DNS fallback.
 */
class AppDnsResolver(
    private val settingsStore: DnsSettingsStore
) : Dns {

    private data class CachedEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    // Dedicated bootstrap client pinned to Dns.SYSTEM so DoH never recurses into itself.
    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .cache(null)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val lock = Any()
    private var cachedProvider: DnsProvider? = null
    private var cachedCustomUrl: String = ""
    private var activeDohDelegate: DnsOverHttps? = null

    private val hostCache = object : LinkedHashMap<String, CachedEntry>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun invalidateCache() {
        synchronized(lock) {
            hostCache.clear()
            cachedProvider = null
            cachedCustomUrl = ""
            activeDohDelegate = null
        }
    }

    private fun getOrBuildDelegate(provider: DnsProvider, customUrl: String): DnsOverHttps? {
        if (provider == DnsProvider.SYSTEM) {
            synchronized(lock) {
                if (cachedProvider != provider) {
                    cachedProvider = provider
                    cachedCustomUrl = ""
                    activeDohDelegate = null
                    hostCache.clear()
                }
            }
            return null
        }

        val normalizedCustomUrl = if (provider == DnsProvider.CUSTOM) customUrl.trim() else ""
        synchronized(lock) {
            if (cachedProvider == provider && cachedCustomUrl == normalizedCustomUrl) {
                return activeDohDelegate
            }
            val urlString = if (provider == DnsProvider.CUSTOM) {
                normalizedCustomUrl.takeIf { DnsProvider.isValidCustomDohUrl(it) }
            } else {
                provider.dohUrl
            }
            val parsedUrl = urlString?.toHttpUrlOrNull()
            val built = if (parsedUrl != null) {
                val builder = DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(parsedUrl)
                    .includeIPv6(true)
                    .post(true)
                if (provider != DnsProvider.CUSTOM && provider.bootstrapIps.isNotEmpty()) {
                    val bootstrapHosts = provider.bootstrapIps.mapNotNull { ip ->
                        runCatching { InetAddress.getByName(ip) }.getOrNull()
                    }
                    if (bootstrapHosts.isNotEmpty()) {
                        builder.bootstrapDnsHosts(bootstrapHosts)
                    }
                }
                runCatching { builder.build() }.getOrNull()
            } else {
                null
            }
            cachedProvider = provider
            cachedCustomUrl = normalizedCustomUrl
            activeDohDelegate = built
            hostCache.clear()
            return built
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val trimmed = hostname.trim()
        if (trimmed.isEmpty()) throw UnknownHostException("Empty hostname")

        if (isLocalOrIpHost(trimmed)) {
            return Ipv4PreferredDns.orderIpv4First(Dns.SYSTEM.lookup(trimmed))
        }

        val provider = settingsStore.provider.value
        val customUrl = settingsStore.customDohUrl.value
        val dohDelegate = getOrBuildDelegate(provider, customUrl)
            ?: return Ipv4PreferredDns.orderIpv4First(Dns.SYSTEM.lookup(trimmed))

        val cacheKey = trimmed.lowercase(Locale.US)
        val nowMs = SystemClock.elapsedRealtime()
        synchronized(lock) {
            val cached = hostCache[cacheKey]
            if (cached != null && nowMs < cached.expiresAtMs && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }
        }

        val resolved = runCatching { dohDelegate.lookup(trimmed) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }

        if (resolved != null) {
            val ordered = Ipv4PreferredDns.orderIpv4First(resolved)
            synchronized(lock) {
                hostCache[cacheKey] = CachedEntry(
                    addresses = ordered,
                    expiresAtMs = SystemClock.elapsedRealtime() + CACHE_TTL_MS
                )
            }
            return ordered
        }

        // Safe fallback so captive portals or temporary DoH outages never brick playback.
        return Ipv4PreferredDns.orderIpv4First(Dns.SYSTEM.lookup(trimmed))
    }

    /**
     * Tests the currently selected DNS provider directly without cache or silent fallback
     * so the user gets an honest reachability & latency reading.
     */
    suspend fun testActiveDns(testHostname: String = "api.themoviedb.org"): DnsTestResult =
        withContext(Dispatchers.IO) {
            val provider = settingsStore.provider.value
            val customUrl = settingsStore.customDohUrl.value
            val label = provider.shortLabel
            val startMs = SystemClock.elapsedRealtime()

            try {
                val addresses = if (provider == DnsProvider.SYSTEM) {
                    Ipv4PreferredDns.orderIpv4First(Dns.SYSTEM.lookup(testHostname))
                } else {
                    if (provider == DnsProvider.CUSTOM && !DnsProvider.isValidCustomDohUrl(customUrl)) {
                        return@withContext DnsTestResult(
                            success = false,
                            providerLabel = label,
                            latencyMs = 0L,
                            errorMessage = "Invalid HTTPS DoH URL."
                        )
                    }
                    val doh = getOrBuildDelegate(provider, customUrl)
                        ?: return@withContext DnsTestResult(
                            success = false,
                            providerLabel = label,
                            latencyMs = 0L,
                            errorMessage = "Could not initialize DoH resolver."
                        )
                    Ipv4PreferredDns.orderIpv4First(doh.lookup(testHostname))
                }
                val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                if (addresses.isEmpty()) {
                    DnsTestResult(
                        success = false,
                        providerLabel = label,
                        latencyMs = elapsedMs,
                        errorMessage = "No IP returned."
                    )
                } else {
                    DnsTestResult(
                        success = true,
                        providerLabel = label,
                        latencyMs = elapsedMs,
                        resolvedIp = addresses.first().hostAddress
                    )
                }
            } catch (t: Throwable) {
                val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                DnsTestResult(
                    success = false,
                    providerLabel = label,
                    latencyMs = elapsedMs,
                    errorMessage = t.localizedMessage?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                )
            }
        }

    companion object {
        private const val CACHE_TTL_MS = 5L * 60L * 1000L
        private const val MAX_CACHE_ENTRIES = 256
        private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")

        internal fun isLocalOrIpHost(hostname: String): Boolean {
            val lower = hostname.trim().lowercase(Locale.US)
            if (lower.isEmpty()) return true
            if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".lan")) {
                return true
            }
            if (lower.contains(':')) return true // IPv6 literal
            if (IPV4_LITERAL_REGEX.matches(lower)) return true
            return false
        }
    }
}
