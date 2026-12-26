package io.github.pickyrelay.send

import io.github.pickyrelay.core.toHex
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The signature of contracts/signing.md §2. */
object Signing {
    /** The key without spaces, tabs, CR and LF wherever they are, as UTF-8; every other letter stays. */
    fun keyBytes(key: String): ByteArray = key.filterNot { it == ' ' || it == '\t' || it == '\r' || it == '\n' }.toByteArray(Charsets.UTF_8)

    /** Whether [key] has anything left to sign with. */
    fun usable(key: String?): Boolean = key != null && keyBytes(key).isNotEmpty()

    /**
     * A new key for a person who has none: 16 letters, as the design shows a key (four groups of four). Each letter is
     * one of 32 that are hard to mix up when read or typed (no I, O, 0 or 1), from the phone's secure random numbers:
     * 80 bits.
     */
    fun newKey(random: SecureRandom = SecureRandom()): String =
        String(CharArray(NEW_KEY_LETTERS) { KEY_ALPHABET[random.nextInt(KEY_ALPHABET.length)] })

    private const val NEW_KEY_LETTERS = 16
    private const val KEY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** `v1=` and the HMAC-SHA256 of `timestamp.body` in small hex letters. [key] must be [usable]. */
    fun sign(key: String, timestamp: Long, body: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes(key), "HmacSHA256"))
        mac.update("$timestamp.".toByteArray(Charsets.US_ASCII))
        return "v1=" + mac.doFinal(body).toHex()
    }
}
