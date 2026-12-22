package io.github.pickrelay.send

import io.github.pickrelay.core.toHex
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The signature of contracts/signing.md §2. */
object Signing {
    /** The key without spaces, tabs, CR and LF wherever they are, as UTF-8; every other letter stays. */
    fun keyBytes(key: String): ByteArray = key.filterNot { it == ' ' || it == '\t' || it == '\r' || it == '\n' }.toByteArray(Charsets.UTF_8)

    /** Whether [key] has anything left to sign with. */
    fun usable(key: String?): Boolean = key != null && keyBytes(key).isNotEmpty()

    /** `v1=` and the HMAC-SHA256 of `timestamp.body` in small hex letters. [key] must be [usable]. */
    fun sign(key: String, timestamp: Long, body: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes(key), "HmacSHA256"))
        mac.update("$timestamp.".toByteArray(Charsets.US_ASCII))
        return "v1=" + mac.doFinal(body).toHex()
    }
}
