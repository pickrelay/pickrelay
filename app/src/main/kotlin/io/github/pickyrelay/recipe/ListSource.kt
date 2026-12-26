package io.github.pickyrelay.recipe

import android.content.Context
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

/**
 * Where this build gets newer recipe lists, and whose signature it takes: `recipes` in the brand's brand.json, which
 * the build copies into the app (contracts/brand, contracts/list.md §5). A build that names no address or no key
 * never downloads a list: it uses the one it was built with.
 *
 * @param url the address of the signed list, always https
 * @param publicKeys the keys a downloaded list may be signed with (not secret)
 */
class ListSource(val url: HttpUrl?, val publicKeys: List<String>) {
    /** Whether this build downloads lists at all. */
    val downloads: Boolean get() = url != null && publicKeys.isNotEmpty()

    companion object {
        val NONE = ListSource(null, emptyList())
        private const val BRAND = "brand.json"

        /** What [brandJson] says; nothing when it says nothing, or says it in a way that cannot be used. */
        fun parse(brandJson: ByteArray): ListSource {
            val recipes = try {
                (Recipes.json.parseToJsonElement(brandJson.toString(Charsets.UTF_8)) as? JsonObject)?.get("recipes") as? JsonObject
            } catch (e: IllegalArgumentException) {
                null
            } ?: return NONE
            val url = (recipes["listUrl"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.toHttpUrlOrNull()?.takeIf { it.isHttps }
            val keys = (recipes["publicKeys"] as? JsonArray).orEmpty().mapNotNull { key -> (key as? JsonPrimitive)?.takeIf { it.isString }?.content }
            return ListSource(url, keys)
        }

        fun of(context: Context): ListSource = try {
            context.assets.open(BRAND).use { parse(it.readBytes()) }
        } catch (e: IOException) {
            NONE
        }
    }
}
