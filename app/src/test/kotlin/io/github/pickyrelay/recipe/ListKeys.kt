package io.github.pickyrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Keys made afresh for a test, and files signed with them the way the maintainer's command signs a list
 * (contracts/list.md §3). The maintainer's real key is never in the repository, so tests make their own.
 */
internal class ListKeys(curve: String = "secp256r1") {
    private val pair: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec(curve)) }.generateKeyPair()

    /** The public half as the app carries it: one line of Base64. */
    val publicKey: String = Base64.getEncoder().encodeToString(pair.public.encoded)

    fun sign(list: ByteArray, prefix: String = PREFIX): String = Base64.getEncoder().encodeToString(
        Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(prefix.toByteArray(Charsets.US_ASCII))
            update(list)
            sign()
        },
    )

    /** The file to download: [list] wrapped with this key's signature. */
    fun file(list: ByteArray): ByteArray = wrap(list, listOf(sign(list)))

    companion object {
        const val PREFIX = "pickyrelay-recipes/1\n"

        fun wrap(list: ByteArray, signatures: List<String>, schema: Int = 1): ByteArray = buildJsonObject {
            put("schema", schema)
            put("list", Base64.getEncoder().encodeToString(list))
            put("signatures", JsonArray(signatures.map(::JsonPrimitive)))
        }.toString().toByteArray(Charsets.UTF_8)

        /** A list file with [recipes] in it. */
        fun list(version: Int, recipes: List<JsonObject>, published: String = "2026-12-22"): ByteArray = buildJsonObject {
            put("schema", 1)
            put("version", version)
            put("published", published)
            put("recipes", JsonArray(recipes))
        }.toString().toByteArray(Charsets.UTF_8)
    }
}
