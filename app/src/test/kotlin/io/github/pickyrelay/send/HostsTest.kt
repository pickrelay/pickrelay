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
    fun thePhoneItself() {
        for (h in listOf("localhost", "LOCALHOST", "localhost.", "127.0.0.1", "127.1.2.3", "::1", "[::1]")) assertTrue(h, Hosts.isPhone(h))
        for (h in listOf("localhost.example.com", "127.example.com", "127.0.0.1.example.com", "128.0.0.1", "nas", "192.168.0.10", "")) {
            assertFalse(h, Hosts.isPhone(h))
        }
    }

    @Test
    fun withoutEncryptionOnlyHomeAndThePhoneItself() {
        val refused = listOf(
            "http://example.com/hook", "HTTP://Example.com", " http://8.8.8.8:8080/hook ", "http://[2001:db8::1]/hook",
            // The name before the @ is a user name, not the server.
            "http://192.168.0.10@example.com/hook", "http://localhost:80@example.com/", "http://nas.local.example.com/",
        )
        for (a in refused) assertTrue(a, Hosts.plainOutside(a))
        val allowed = listOf(
            "https://example.com/hook", "http://192.168.0.10:3000/hook", "http://nas.local/hook", "http://nas/hook", "http://[fd00::5]:8080/",
            "http://localhost:8080/hook", "http://127.0.0.1/", "http://me:pw@10.0.0.2/hook",
            // No address yet, or none at all: said in another way.
            "example.com/hook", "http://", "",
        )
        for (a in allowed) assertFalse(a, Hosts.plainOutside(a))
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
