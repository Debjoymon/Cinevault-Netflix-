package com.cinevault.tv.network

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Prefers IPv4 addresses before IPv6 while preserving full IPv6 fallback on IPv6-only networks.
 * Prevents multi-second startup/API stalls on home Android TV routers that advertise broken IPv6 routes.
 */
class Ipv4PreferredDns(
    private val delegate: Dns = Dns.SYSTEM
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        return orderIpv4First(delegate.lookup(hostname))
    }

    companion object {
        internal fun orderIpv4First(addresses: List<InetAddress>): List<InetAddress> {
            if (addresses.size <= 1) return addresses
            val ipv4 = ArrayList<InetAddress>(addresses.size)
            val others = ArrayList<InetAddress>(addresses.size)
            for (addr in addresses) {
                if (addr is Inet4Address) {
                    ipv4.add(addr)
                } else {
                    others.add(addr)
                }
            }
            if (ipv4.isEmpty() || others.isEmpty()) return addresses
            ipv4.addAll(others)
            return ipv4
        }
    }
}
