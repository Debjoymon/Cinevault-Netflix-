package com.cinevault.tv.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

class Ipv4PreferredDnsTest {

    @Test
    fun orderIpv4First_putsIpv4BeforeIpv6WhilePreservingRelativeOrder() {
        val v6a = InetAddress.getByName("2606:4700:4700::1111")
        val v4a = InetAddress.getByName("1.1.1.1")
        val v6b = InetAddress.getByName("2606:4700:4700::1001")
        val v4b = InetAddress.getByName("1.0.0.1")

        val ordered = Ipv4PreferredDns.orderIpv4First(listOf(v6a, v4a, v6b, v4b))
        assertEquals(listOf(v4a, v4b, v6a, v6b), ordered)
        assertTrue(ordered[0] is Inet4Address)
        assertTrue(ordered[1] is Inet4Address)
        assertTrue(ordered[2] is Inet6Address)
        assertTrue(ordered[3] is Inet6Address)
    }

    @Test
    fun orderIpv4First_preservesIpv6OnlyAndIpv4OnlyLists() {
        val v6Only = listOf(
            InetAddress.getByName("2001:4860:4860::8888"),
            InetAddress.getByName("2001:4860:4860::8844")
        )
        assertEquals(v6Only, Ipv4PreferredDns.orderIpv4First(v6Only))

        val v4Only = listOf(
            InetAddress.getByName("8.8.8.8"),
            InetAddress.getByName("8.8.4.4")
        )
        assertEquals(v4Only, Ipv4PreferredDns.orderIpv4First(v4Only))
    }
}
