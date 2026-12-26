package io.github.pickyrelay.give

import android.content.Context
import io.github.pickyrelay.recipe.Recipes
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

/**
 * Where this build's contributions go: `give` in the brand's brand.json, which the build copies into the app
 * (contracts/brand, contracts/contribution.md). A build that names no place offers no contributing at all.
 *
 * @param repository the GitHub repository whose issues the contributions become, as "owner/name"
 * @param relayUrl the address of the relay that posts without a name, always https
 * @param githubClientId the client id of the project's GitHub App (not secret); without it nothing is posted under
 *   a person's own GitHub name
 */
class GivePlace private constructor(val repository: String?, val relayUrl: HttpUrl?, val githubClientId: String?) {
    /** Whether this build takes contributions at all. */
    val takes: Boolean get() = repository != null && relayUrl != null

    /** Whether a contribution can also be posted under the person's own GitHub name. */
    val takesNamed: Boolean get() = takes && githubClientId != null

    /**
     * The public page of a contribution. Made from the repository this build names and the number alone: an address
     * a server answered with is never opened.
     */
    fun issueUrl(issue: Int): String? = repository?.takeIf { issue >= 1 }?.let { "https://github.com/$it/issues/$issue" }

    companion object {
        val NONE = GivePlace(null, null, null)
        private const val BRAND = "brand.json"

        // The same shapes the build holds brand.json to (build-logic Brand, contracts/brand/brand.schema.json).
        private val REPOSITORY = Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9._-]{1,100}")
        private val RELAY_URL = Regex("https://[^\\s/?#]+(/[^\\s?#]*[^\\s/?#])?")
        private val CLIENT_ID = Regex("[A-Za-z0-9.]{16,40}")

        /** A place as a brand.json names it; [NONE] unless both the repository and the relay can be used. */
        fun of(repository: String?, relayUrl: String?, githubClientId: String?): GivePlace {
            val repo = repository?.takeIf(REPOSITORY::matches) ?: return NONE
            val relay = relayUrl?.takeIf(RELAY_URL::matches)?.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return NONE
            return GivePlace(repo, relay, githubClientId?.takeIf(CLIENT_ID::matches))
        }

        /** What [brandJson] says; no place when it says nothing, or says it in a way that cannot be used. */
        fun parse(brandJson: ByteArray): GivePlace {
            val give = try {
                (Recipes.json.parseToJsonElement(brandJson.toString(Charsets.UTF_8)) as? JsonObject)?.get("give") as? JsonObject
            } catch (e: IllegalArgumentException) {
                null
            } ?: return NONE
            fun text(key: String): String? = (give[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
            return of(text("repository"), text("relayUrl"), text("githubClientId"))
        }

        fun of(context: Context): GivePlace = try {
            context.assets.open(BRAND).use { parse(it.readBytes()) }
        } catch (e: IOException) {
            NONE
        }

        /** Tests only: a place whose relay is a local server (http). */
        @androidx.annotation.VisibleForTesting
        internal fun forTests(repository: String, relayUrl: HttpUrl, githubClientId: String?): GivePlace =
            GivePlace(repository, relayUrl, githubClientId)
    }
}
