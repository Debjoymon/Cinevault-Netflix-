package com.cinevault.tv.network

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

enum class DnsProvider(
    val prefValue: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val dohUrl: String?,
    val bootstrapIps: List<String>
) {
    SYSTEM(
        prefValue = "system",
        label = "System Default (Router / ISP)",
        shortLabel = "System",
        description = "Uses your Android TV or router DNS with IPv4-first ordering.",
        dohUrl = null,
        bootstrapIps = emptyList()
    ),
    CLOUDFLARE(
        prefValue = "cloudflare",
        label = "Cloudflare (1.1.1.1)",
        shortLabel = "Cloudflare",
        description = "Fastest global encrypted DNS-over-HTTPS (no filtering).",
        dohUrl = "https://cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")
    ),
    CLOUDFLARE_SECURITY(
        prefValue = "cloudflare_security",
        label = "Cloudflare Security (1.1.1.2)",
        shortLabel = "Cloudflare Sec",
        description = "Fast Cloudflare encrypted DNS with malware blocking.",
        dohUrl = "https://security.cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.2", "1.0.0.2", "2606:4700:4700::1112", "2606:4700:4700::1002")
    ),
    GOOGLE(
        prefValue = "google",
        label = "Google Public DNS (8.8.8.8)",
        shortLabel = "Google",
        description = "High-reliability Google encrypted DNS-over-HTTPS.",
        dohUrl = "https://dns.google/dns-query",
        bootstrapIps = listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844")
    ),
    ADGUARD(
        prefValue = "adguard",
        label = "AdGuard DNS (Ad-Blocking)",
        shortLabel = "AdGuard",
        description = "Encrypted DNS that blocks ads and trackers across add-ons.",
        dohUrl = "https://dns.adguard-dns.com/dns-query",
        bootstrapIps = listOf("94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff")
    ),
    QUAD9(
        prefValue = "quad9",
        label = "Quad9 (9.9.9.9)",
        shortLabel = "Quad9",
        description = "Privacy-focused encrypted DNS with security threat blocking.",
        dohUrl = "https://dns.quad9.net/dns-query",
        bootstrapIps = listOf("9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9")
    ),
    OPENDNS(
        prefValue = "opendns",
        label = "OpenDNS (Cisco)",
        shortLabel = "OpenDNS",
        description = "Reliable Cisco public encrypted DNS-over-HTTPS.",
        dohUrl = "https://doh.opendns.com/dns-query",
        bootstrapIps = listOf("208.67.222.222", "208.67.220.220", "2620:0:ccc::2", "2620:0:ccd::2")
    ),
    MULLVAD(
        prefValue = "mullvad",
        label = "Mullvad DNS (No-Log)",
        shortLabel = "Mullvad",
        description = "Strict privacy, unfiltered encrypted DNS with zero logging.",
        dohUrl = "https://dns.mullvad.net/dns-query",
        bootstrapIps = listOf("194.242.2.2", "2a07:e340::2")
    ),
    CONTROL_D(
        prefValue = "controld",
        label = "Control D (Unfiltered)",
        shortLabel = "Control D",
        description = "Fast unfiltered anycast public encrypted DNS.",
        dohUrl = "https://freedns.controld.com/p0",
        bootstrapIps = listOf("76.76.2.0", "76.76.10.0")
    ),
    CLEANBROWSING(
        prefValue = "cleanbrowsing",
        label = "CleanBrowsing (Security)",
        shortLabel = "CleanBrowsing",
        description = "Encrypted DNS with malware and phishing protection.",
        dohUrl = "https://doh.cleanbrowsing.org/doh/security-filter/",
        bootstrapIps = listOf("185.228.168.9", "185.228.169.9")
    ),
    CUSTOM(
        prefValue = "custom",
        label = "Custom DoH URL",
        shortLabel = "Custom",
        description = "Use your own HTTPS DNS endpoint (e.g. NextDNS or Control D profile).",
        dohUrl = null,
        bootstrapIps = emptyList()
    );

    companion object {
        fun fromPref(value: String?): DnsProvider {
            val normalized = value?.trim()?.lowercase(Locale.US) ?: return SYSTEM
            return entries.firstOrNull { it.prefValue == normalized } ?: SYSTEM
        }

        fun isValidCustomDohUrl(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
            if (!trimmed.startsWith("https://", ignoreCase = true)) return false
            val parsed = trimmed.toHttpUrlOrNull() ?: return false
            return parsed.scheme.equals("https", ignoreCase = true) && parsed.host.isNotBlank()
        }
    }
}

class DnsSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _provider = MutableStateFlow(
        DnsProvider.fromPref(prefs.getString(KEY_SELECTED_DNS_PROVIDER, null))
    )
    val provider: StateFlow<DnsProvider> = _provider.asStateFlow()

    private val _customDohUrl = MutableStateFlow(
        prefs.getString(KEY_CUSTOM_DOH_URL, "").orEmpty().trim()
    )
    val customDohUrl: StateFlow<String> = _customDohUrl.asStateFlow()

    fun setProvider(provider: DnsProvider) {
        if (_provider.value == provider) return
        _provider.value = provider
        prefs.edit().putString(KEY_SELECTED_DNS_PROVIDER, provider.prefValue).apply()
    }

    fun setCustomDohUrl(url: String) {
        val trimmed = url.trim()
        _customDohUrl.value = trimmed
        val editor = prefs.edit().putString(KEY_CUSTOM_DOH_URL, trimmed)
        if (DnsProvider.isValidCustomDohUrl(trimmed)) {
            _provider.value = DnsProvider.CUSTOM
            editor.putString(KEY_SELECTED_DNS_PROVIDER, DnsProvider.CUSTOM.prefValue)
        }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "cinevault_dns_settings"
        private const val KEY_SELECTED_DNS_PROVIDER = "selected_dns_provider"
        private const val KEY_CUSTOM_DOH_URL = "custom_doh_url"
    }
}
