package io.github.pickrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Opens a downloaded recipe list (contracts/list.md §3): the list wrapped together with the maintainer's signatures.
 * Whoever serves the file, or stands between the phone and that place, cannot change what the app reads without the
 * maintainer's private key. ECDSA P-256 with SHA-256; Ed25519 is not used because Android has it only from 13 on.
 */
object ListSignature {
    /** A downloaded file is never bigger than this. */
    const val MAX_BYTES = 2 * 1024 * 1024

    /** The wrapping this app opens. */
    private const val SCHEMA = 1

    /** In front of the signed bytes, so that something else signed with the same key cannot pass for a recipe list. */
    private val PREFIX = "pickrelay-recipes/1\n".toByteArray(Charsets.US_ASCII)

    /** Only this many signatures are looked at, the first ones: a file cannot make the phone check thousands. */
    const val MAX_SIGNATURES = 8

    /** The prime of the curve P-256 (secp256r1): a key of another curve of the same size is not one of ours. */
    private val P256_PRIME = BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16)

    /**
     * The bytes of the list inside [file], when one of its signatures is by one of [publicKeys]; else null. Nothing of
     * a file that is not taken is used. A file, a key or a signature that is broken gives null, never an exception.
     *
     * @param publicKeys the keys this app was built with: X.509 SubjectPublicKeyInfo in Base64, one line each.
     *   With none, no downloaded list is ever taken.
     */
    fun open(file: ByteArray, publicKeys: List<String>): ByteArray? {
        if (file.size > MAX_BYTES || publicKeys.isEmpty()) return null
        val keys = publicKeys.mapNotNull(::publicKey)
        if (keys.isEmpty()) return null
        val wrapping = try {
            Recipes.json.parseToJsonElement(file.toString(Charsets.UTF_8)) as? JsonObject
        } catch (e: IllegalArgumentException) {
            // A SerializationException is one too: the file is no JSON.
            null
        } ?: return null
        val schema = (wrapping["schema"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        val list = (wrapping["list"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val signatures = wrapping["signatures"] as? JsonArray
        if (schema != SCHEMA || list == null || signatures == null) return null
        val bytes = decode(list) ?: return null
        for (entry in signatures.take(MAX_SIGNATURES)) {
            val text = (entry as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
            val signature = decode(text) ?: continue
            if (keys.any { signs(it, bytes, signature) }) return bytes
        }
        return null
    }

    private fun signs(key: PublicKey, list: ByteArray, signature: ByteArray): Boolean = try {
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(PREFIX)
            update(list)
            verify(signature)
        }
    } catch (e: GeneralSecurityException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    /** The key of [line], or null when the line is no P-256 key. */
    private fun publicKey(line: String): PublicKey? = try {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(line.trim())))
        key.takeIf { it is ECPublicKey && (it.params.curve.field as? ECFieldFp)?.p == P256_PRIME }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun decode(base64: String): ByteArray? = try {
        Base64.getDecoder().decode(base64)
    } catch (e: IllegalArgumentException) {
        null
    }
}
