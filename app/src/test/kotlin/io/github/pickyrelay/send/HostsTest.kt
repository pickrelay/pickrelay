package io.github.pickyrelay.send

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostsTest {
    @Test
    fun homeAddresses() {
        val hosts = listOf(
            "192.168.0.10", "10.0.0.2", "172.16.5.4", "172.31.255.255", "169.254.1.1",
            "nas.local", "pi.home.arpa", "NAS.LOCAL.", "fd12:3456::1", "fe80::1", "[fd00::5]",
            "nas.lan", "router.home", "db.internal", "printer.localdomain", "nas.fritz.box",
        )
        for (h in hosts) assertTrue(h, Hosts.isHome(h))
    }

    @Test
    fun oneWordIsANameOnlyTheHomeNetworkKnows() {
        for (h in listOf("nas", "NAS.", "my-pi")) assertTrue(h, Hosts.isHome(h))
    }

    @Test
    fun addressesOnTheInternet() {
        val hosts = listOf(
            "example.com", "8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.0.1", "local.example.com", "2001:db8::1", "1.2.3",
            "lan.example.com", "home.example.com", "internal.example.com", "example.box", "12345", "",
        )
        for (h in hosts) assertFalse(h, Hosts.isHome(h))
    }

    @Test
    fun thePhoneItselfIsNotHome() {
        for (h in listOf("localhost", "LOCALHOST", "localhost.", "127.0.0.1", "127.1.2.3", "::1", "[::1]", "app.localhost", "localhost.localdomain")) {
            assertFalse(h, Hosts.isHome(h))
        }
    }

    @Test
    fun theHostOfAnAddressAsItIsTyped() {
        assertEquals("nas.lan", Hosts.hostOf("nas.lan:8080/hook"))
        assertEquals("192.168.0.10", Hosts.hostOf("http://me:pw@192.168.0.10:3000/hook"))
        assertEquals("fd00::5", Hosts.hostOf("[fd00::5]:8080/hook"))
        assertEquals("example.com", Hosts.hostOf(" https://Example.com/hook "))
        assertEquals("nas", Hosts.hostOf("NAS:8080"))
        assertEquals(null, Hosts.hostOf("ftp://example.com/x"))
        assertEquals(null, Hosts.hostOf(""))
    }
}
