package io.github.pickrelay.bank

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Checks the signature of a downloaded rule file: ECDSA P-256 with SHA-256, so that whoever serves the file cannot
 * change the rules without the signing key. Ed25519 is not used because Android has it only from 13 (the app starts at 8).
 */
object RuleSignature {
    /** Put in front of the signed bytes, so that something else signed with the same key cannot pass for a rule file. */
    private val PREFIX = "pickrelay-rules/1\n".toByteArray(Charsets.UTF_8)
    private const val MAX_SIG = 200

    /**
     * The public keys that may sign a rule file, one line each (not secret). Empty until PickRelay has its own signing
     * key: who keeps it and where is decided with the recipe list (stage 4). Until then no downloaded file is accepted
     * and the app keeps the rules it was built with.
     */
    val PUBLIC_KEYS: List<String> = emptyList()

    /** Whether [signature] signs exactly the bytes of [file]. A bad key or signature gives false, never an exception. */
    fun verify(file: ByteArray, signature: String, keys: List<String> = PUBLIC_KEYS): Boolean {
        val sig = signature.trim()
        if (sig.isEmpty() || sig.length > MAX_SIG) return false
        val bytes = try {
            Base64.getDecoder().decode(sig)
        } catch (e: IllegalArgumentException) {
            return false
        }
        return keys.any { key ->
            try {
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(publicKey(key))
                    update(PREFIX)
                    update(file)
                    verify(bytes)
                }
            } catch (e: GeneralSecurityException) {
                false
            } catch (e: IllegalArgumentException) {
                false
            }
        }
    }

    private fun publicKey(line: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(line)))
}
