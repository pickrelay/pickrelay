package io.github.pickyrelay.send

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Addresses that only work inside a home or office network (design §36, §39). */
object Hosts {
    /**
     * Private IPv4 ranges, link-local addresses, IPv6 unique-local and link-local, names with an ending that only a
     * home network knows (.local, .home.arpa, .lan, .home, .internal, .localdomain, and .fritz.box, the name that a
     * common kind of home router gives to the computers behind it), and one-word names such as "nas".
     * The phone itself (localhost, 127.x.x.x, ::1) is not a home address.
     */
    fun isHome(host: String): Boolean {
        val h = host.lowercase().trimEnd('.').removePrefix("[").removeSuffix("]")
        if (h.isEmpty() || h == "localhost" || h.startsWith("localhost.") || h.endsWith(".localhost")) return false
        if (HOME_ENDINGS.any { h.endsWith(it) }) return true
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all { it in '0'..'9' } }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
        }
        if (':' in h) {
            val first = h.substringBefore(':').toIntOrNull(16) ?: return false
            return (first and 0xfe00) == 0xfc00 || (first and 0xffc0) == 0xfe80
        }
        // One word, not a number: only the home network's own name server knows it.
        return '.' !in h && !h.all { it in '0'..'9' }
    }

    /** The phone itself: "localhost", 127.x.x.x or ::1. What is sent there never leaves the phone. */
    fun isPhone(host: String): Boolean {
        val h = host.lowercase().trimEnd('.').removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h == "::1") return true
        val parts = h.split('.')
        return parts.size == 4 && parts[0] == "127" && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all { it in '0'..'9' } }
    }

    /**
     * Whether [url] is an address nothing is ever sent to: one without encryption (http://) that is neither at home
     * nor the phone itself. What the person chose would cross the internet for anyone on the way to read
     * (2026-12-29). send/Webhook refuses it whatever way it came in; the screens say so before.
     */
    fun plainOutside(url: HttpUrl): Boolean = !url.isHttps && !isPhone(url.host) && !isHome(url.host)

    /** The same for an address as it is typed or saved; false when it is no web address with a scheme in front. */
    fun plainOutside(address: String): Boolean = address.trim().toHttpUrlOrNull()?.let(::plainOutside) == true

    /** The host of an address, with or without "http://" or "https://" in front; null when it is not a web address. */
    fun hostOf(address: String): String? {
        val a = address.trim()
        return (if (SCHEME.containsMatchIn(a)) a else "http://$a").toHttpUrlOrNull()?.host
    }

    private val HOME_ENDINGS =
        listOf(".local", ".home.arpa", ".lan", ".home", ".internal", ".localdomain", ".fritz.box")
    private val SCHEME = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)
}
