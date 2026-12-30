package com.cinevault.tv.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class DnsSettingsAndResolverTest {

    @Test
    fun builtInDohProvidersHaveValidHttpsUrlsAndParseableBootstrapIps() {
        val dohProviders = DnsProvider.entries.filter {
            it != DnsProvider.SYSTEM && it != DnsProvider.CUSTOM
        }
        assertTrue(dohProviders.size >= 8)
        for (provider in dohProviders) {
            val url = provider.dohUrl
            assertNotNull("Expected DoH URL for ${provider.name}", url)
            assertTrue(
                "Expected valid https:// DoH URL for ${provider.name}: $url",
                DnsProvider.isValidCustomDohUrl(url!!)
            )
            assertTrue(
                "Expected non-empty bootstrap IPs for ${provider.name}",
                provider.bootstrapIps.isNotEmpty()
            )
            for (ip in provider.bootstrapIps) {
                val parsed = runCatching { InetAddress.getByName(ip) }.getOrNull()
                assertNotNull("Invalid bootstrap IP $ip for ${provider.name}", parsed)
            }
        }
    }

    @Test
    fun fromPrefRoundTripsAndDefaultsToSystem() {
        assertEquals(DnsProvider.SYSTEM, DnsProvider.fromPref(null))
        assertEquals(DnsProvider.SYSTEM, DnsProvider.fromPref("unknown_provider"))
        for (provider in DnsProvider.entries) {
            assertEquals(provider, DnsProvider.fromPref(provider.prefValue))
            assertEquals(provider, DnsProvider.fromPref("  ${provider.prefValue.uppercase()}  "))
        }
    }

    @Test
    fun customDohUrlValidationAcceptsHttpsAndRejectsInvalid() {
        assertTrue(DnsProvider.isValidCustomDohUrl("https://dns.nextdns.io/abc123"))
        assertTrue(DnsProvider.isValidCustomDohUrl("https://cloudflare-dns.com/dns-query"))
        assertTrue(DnsProvider.isValidCustomDohUrl("https://freedns.controld.com/p1"))
        assertFalse(DnsProvider.isValidCustomDohUrl("http://dns.google/dns-query"))
        assertFalse(DnsProvider.isValidCustomDohUrl("https://dns.google/dns query"))
        assertFalse(DnsProvider.isValidCustomDohUrl(""))
        assertFalse(DnsProvider.isValidCustomDohUrl("not a url"))
    }

    @Test
    fun isLocalOrIpHostDetectsLanAndIpLiteralsOnly() {
        assertTrue(AppDnsResolver.isLocalOrIpHost("localhost"))
        assertTrue(AppDnsResolver.isLocalOrIpHost("192.168.1.10"))
        assertTrue(AppDnsResolver.isLocalOrIpHost("::1"))
        assertTrue(AppDnsResolver.isLocalOrIpHost("my-tv.local"))
        assertTrue(AppDnsResolver.isLocalOrIpHost("router.lan"))
        assertFalse(AppDnsResolver.isLocalOrIpHost("api.themoviedb.org"))
        assertFalse(AppDnsResolver.isLocalOrIpHost("torrentio.strem.fun"))
        assertFalse(AppDnsResolver.isLocalOrIpHost("github.com"))
    }
}
