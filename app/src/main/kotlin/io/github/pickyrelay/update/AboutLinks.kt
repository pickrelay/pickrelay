package io.github.pickyrelay.update

import android.content.Context
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.recipe.Recipes
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.util.Locale

/**
 * What the About screen (50), the privacy policy (51) and the screen that asks where to send (3) point to outside the
 * app: `about` in the brand's brand.json, which the build copies into the app (contracts/brand). Every address is
 * opened in the browser, so the app itself connects to none of them. Only https addresses are used, and a row or a
 * button without an address is not shown.
 *
 * @param sourceUrl where the published code is
 * @param issuesUrl where a problem is reported
 * @param updatesUrl where a new version of the direct edition is downloaded; the Play edition never uses it
 * @param privacyUrls the privacy policy of this edition on a website, per language: the tag of a language ("ko",
 *   "pt-BR"), or [EVERY_LANGUAGE] for every language that has no page of its own. Empty: it has no page on the web
 * @param email where to ask about privacy. The policy shows it as text: the app never writes to it
 * @param guideUrls the guide for a person who has no server (how to receive in a Google Sheet), per language the way
 *   [privacyUrls] is. Empty: the app names no guide
 */
class AboutLinks(
    val sourceUrl: HttpUrl?,
    val issuesUrl: HttpUrl?,
    val updatesUrl: HttpUrl?,
    val privacyUrls: Map<String, HttpUrl> = emptyMap(),
    val email: String? = null,
    val guideUrls: Map<String, HttpUrl> = emptyMap(),
) {
    /**
     * The page of the privacy policy for a person who reads the app in [locale]: the page of that language, as closely
     * as the brand names it ("pt-BR" before "pt"), else the page for every language. Null: there is no page to open.
     */
    fun privacyUrl(locale: Locale): HttpUrl? = pageFor(privacyUrls, locale)

    /**
     * The guide "Show me how" opens on the screen that asks where to send (3), for a person who reads the app in
     * [locale]; chosen the way [privacyUrl] is. Null: there is no guide to open, and the screen does not offer one.
     */
    fun guideUrl(locale: Locale): HttpUrl? = pageFor(guideUrls, locale)

    private fun pageFor(pages: Map<String, HttpUrl>, locale: Locale): HttpUrl? {
        var tag = locale.toLanguageTag()
        while (true) {
            pages.entries.firstOrNull { it.key.equals(tag, ignoreCase = true) }?.let { return it.value }
            val cut = tag.lastIndexOf('-')
            if (cut < 0) return pages[EVERY_LANGUAGE]
            tag = tag.substring(0, cut)
        }
    }

    /**
     * The page a problem is reported on.
     *
     * @param url the address to open in the browser
     * @param filled the page opens with the three facts written into it; false: it opens as it is, with nothing of
     *   the phone in its address
     */
    class Report(val url: String, val filled: Boolean)

    /**
     * Where "report a problem" leads (design §56). When the brand names the issues of a GitHub repository, it is
     * GitHub's page for a new issue with [phone], [app] and [android] written into the text, and nothing else: the
     * person sees all of it there before anything is posted. Any other address is opened as it is, since only
     * GitHub's way of filling in a page is known.
     */
    fun report(phone: String, app: String, android: String): Report? {
        val issues = issuesUrl ?: return null
        val path = issues.pathSegments.filter { it.isNotEmpty() }
        val ofRepository = issues.host == GITHUB && issues.query == null &&
            (path.size == 3 && path[2] == "issues" || path.size == 4 && path[2] == "issues" && path[3] == "new")
        if (!ofRepository) return Report(issues.toString(), filled = false)
        // Two empty lines to write in, then the facts under a line.
        val body = "\n\n---\nPhone: $phone\nApp: $app\nAndroid: $android\n"
        val page = HttpUrl.Builder().scheme("https").host(GITHUB)
            .addPathSegment(path[0]).addPathSegment(path[1]).addPathSegment("issues").addPathSegment("new")
            .addQueryParameter("body", body)
            .build()
        return Report(page.toString(), filled = true)
    }

    companion object {
        val NONE = AboutLinks(null, null, null)

        /** How the brand names the page for every language that has no page of its own, as in its `name`. */
        const val EVERY_LANGUAGE = "default"
        private const val BRAND = "brand.json"
        private const val GITHUB = "github.com"

        /** The tag of a language the way the contract writes one: "ko", "pt-BR". */
        private val LANGUAGE = Regex("""[a-z]{2,3}(-[A-Za-z0-9]{2,8})*""")

        /**
         * A mail address as the screen can show it: a name, "@" and a host with a dot, written in the letters, digits
         * and signs such an address is made of (what the contract calls the `email` format). A second line, a space or
         * a letter that only looks like another makes it no address.
         */
        private val MAIL = Regex(
            """[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*""" +
                """@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+""",
        )

        /** The longest a mail address may be, and the longest its part before the "@". */
        private const val MAIL_LENGTH = 254
        private const val MAIL_NAME_LENGTH = 64

        /** How a place is named on a row: a name people know, else the host of the address. Never translated. */
        fun nameOf(url: HttpUrl): String = if (url.host == GITHUB) "GitHub" else url.host.removePrefix("www.")

        /**
         * What [brandJson] says; nothing when it says nothing, or says it in a way that cannot be used.
         *
         * @param play read it for the Play edition, whose privacy policy may have a page of its own
         */
        fun parse(brandJson: ByteArray, play: Boolean = Edition.isPlay): AboutLinks {
            val about = try {
                (Recipes.json.parseToJsonElement(brandJson.toString(Charsets.UTF_8)) as? JsonObject)?.get("about") as? JsonObject
            } catch (e: IllegalArgumentException) {
                null
            } ?: return NONE
            fun text(key: String): String? = (about[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun https(value: JsonElement?): HttpUrl? =
                (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.toHttpUrlOrNull()?.takeIf { it.isHttps }
            fun url(key: String): HttpUrl? = https(about[key])
            // One address for every language, or an address per language.
            fun pages(key: String): Map<String, HttpUrl> = when (val value = about[key]) {
                is JsonObject -> buildMap {
                    for ((language, address) in value) {
                        if (language == EVERY_LANGUAGE || LANGUAGE.matches(language)) https(address)?.let { put(language, it) }
                    }
                }
                else -> https(value)?.let { mapOf(EVERY_LANGUAGE to it) } ?: emptyMap()
            }
            // The Play edition has a page of its own where the brand names one. Named in a way that cannot be used, it
            // has no page at all: the page of the other edition says that the notifications of every app may be read, and
            // this one never reads those of texting apps.
            val ofPlay = about["privacyUrlPlay"]
            val privacy = if (play && ofPlay != null && ofPlay !is JsonNull) pages("privacyUrlPlay") else pages("privacyUrl")
            val email = text("email")?.takeIf {
                it.length <= MAIL_LENGTH && it.substringBefore('@').length <= MAIL_NAME_LENGTH && MAIL.matches(it)
            }
            return AboutLinks(url("sourceUrl"), url("issuesUrl"), url("updatesUrl"), privacy, email, pages("guideUrl"))
        }

        fun of(context: Context): AboutLinks = try {
            context.assets.open(BRAND).use { parse(it.readBytes()) }
        } catch (e: IOException) {
            NONE
        }
    }
}
