package io.github.pickyrelay.give

import io.github.pickyrelay.core.L
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.send.NetCheck
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.send.Webhook
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

/** How posting a contribution, or asking for its removal, went. */
sealed interface GiveResult {
    /** Posted: it is the public issue with this number. */
    data class Posted(val issue: Int) : GiveResult

    /** The removal was asked for. */
    data object Asked : GiveResult

    /** A maintainer already deleted the issue. */
    data object Gone : GiveResult

    /** The phone has no internet right now. Nothing was asked. */
    data object Offline : GiveResult

    /** The place did not take it: no answer, too many contributions within the hour, or an answer that says no. */
    data object Busy : GiveResult
}

/**
 * A code GitHub made for approving the app in a browser (the device flow).
 *
 * @param device what the app asks GitHub with; never shown
 * @param user what the person types on GitHub
 * @param lastsMs how long the code works
 * @param everyMs how long to wait between two questions whether it was approved
 */
class DeviceCode(val device: String, val user: String, val lastsMs: Long, val everyMs: Long)

/** What GitHub says when it is asked whether the person approved. */
sealed interface Approval {
    /** Approved. [token] lets the app post as that person for a while; it is used once and never stored. */
    class Yes(val token: String) : Approval

    /** Not yet. */
    data object NotYet : Approval

    /** Not yet, and the app must ask less often. */
    data object Slower : Approval

    /** The code no longer works. */
    data object Late : Approval

    /** The person said no on GitHub. */
    data object No : Approval

    data object Offline : Approval
    data object Busy : Approval
}

/** The two places a contribution goes through. */
enum class GiveHost {
    /** The relay of this build. */
    RELAY,

    /** GitHub itself: only when the person posts under their own GitHub name. */
    GITHUB,
}

/**
 * Talks to the two places a contribution goes through (contracts/contribution.md §4 · §5):
 *
 * - the relay of this build, which posts a contribution without a name, and takes a request for removal;
 * - GitHub itself, when the person wants it posted under their own GitHub name: the app asks GitHub for a code, the
 *   person approves it in the browser, and the app opens the issue with the token it gets. The token stays in memory
 *   for that one request.
 *
 * A request carries the words the person saw in the preview and nothing about the phone: no cookie, no id, no
 * version of the app. An answer that points elsewhere is not followed, and no address from an answer is ever opened.
 *
 * @param net whether the phone has internet now; without it nothing is asked
 * @param onCall called right before every request with the place it goes to: the app counts its connections
 *   (send/ConnectionLog)
 * @param allowed which addresses may be asked; tests allow their local server
 * @param gitHub where GitHub's sign-in pages are; tests give their local server
 * @param gitHubApi where GitHub's API is; tests give their local server
 */
class GiveClient(
    private val client: OkHttpClient = client(),
    private val net: NetCheck = NetCheck { NetNow.OK },
    private val onCall: (GiveHost) -> Unit = {},
    private val allowed: (HttpUrl) -> Boolean = { it.isHttps },
    private val gitHub: HttpUrl = GITHUB.toHttpUrl(),
    private val gitHubApi: HttpUrl = GITHUB_API.toHttpUrl(),
) {
    /** Posts [contribution] without a name, through the relay. */
    fun post(place: GivePlace, contribution: Contribution): GiveResult {
        val url = place.relayUrl?.newBuilder()?.addPathSegments("v1/contributions")?.build() ?: return GiveResult.Busy
        val answer = ask(GiveHost.RELAY, Request.Builder().url(url).post(json(contribution.toJson()))) ?: return failed()
        if (answer.code != 201) return GiveResult.Busy
        val issue = Recipes.whole(answer.json?.get("issue"))?.takeIf { it >= 1 } ?: return GiveResult.Busy
        return GiveResult.Posted(issue)
    }

    /** Asks the relay to have the contribution that is [issue] removed, proving with [secret] to be its contributor. */
    fun askRemoval(place: GivePlace, issue: Int, secret: String): GiveResult {
        val url = place.relayUrl?.newBuilder()?.addPathSegments("v1/removals")?.build() ?: return GiveResult.Busy
        val body = buildJsonObject {
            put("issue", issue)
            put("secret", secret)
        }
        val answer = ask(GiveHost.RELAY, Request.Builder().url(url).post(json(body))) ?: return failed()
        return when {
            answer.code == 200 && (answer.json?.get("asked") as? JsonPrimitive)?.let { !it.isString && it.content == "true" } == true -> GiveResult.Asked
            answer.code == 410 -> GiveResult.Gone
            else -> GiveResult.Busy
        }
    }

    /** Asks GitHub for a code the person approves the app with; null when none is to be had ([failed] tells why). */
    fun deviceCode(place: GivePlace): DeviceCode? {
        val id = place.githubClientId ?: return null
        val form = FormBody.Builder().add("client_id", id).build()
        val request = Request.Builder().url(resolve(gitHub, "login/device/code")).header("Accept", "application/json").post(form)
        val answer = ask(GiveHost.GITHUB, request) ?: return null
        val said = answer.json?.takeIf { answer.code == 200 } ?: return null
        val device = text(said["device_code"])?.takeIf { it.isNotEmpty() && it.length <= MAX_CODE } ?: return null
        // What the person reads and types: letters, digits and hyphens, as GitHub writes it (WDJB-MJHT).
        val user = text(said["user_code"])?.takeIf { USER_CODE.matches(it) } ?: return null
        val lasts = Recipes.whole(said["expires_in"])?.takeIf { it >= 60 } ?: return null
        val every = Recipes.whole(said["interval"]) ?: DEFAULT_INTERVAL_S
        return DeviceCode(device, user, lasts.coerceAtMost(MAX_LASTS_S) * 1000L, every.coerceIn(MIN_INTERVAL_S, MAX_INTERVAL_S) * 1000L)
    }

    /** Asks GitHub whether the person approved [code] yet. */
    fun approval(place: GivePlace, code: DeviceCode): Approval {
        val id = place.githubClientId ?: return Approval.Busy
        val form = FormBody.Builder()
            .add("client_id", id)
            .add("device_code", code.device)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
        val request = Request.Builder().url(resolve(gitHub, "login/oauth/access_token")).header("Accept", "application/json").post(form)
        val answer = ask(GiveHost.GITHUB, request) ?: return if (offline()) Approval.Offline else Approval.Busy
        val said = answer.json?.takeIf { answer.code == 200 } ?: return Approval.Busy
        val token = text(said["access_token"])
        if (token != null) return if (TOKEN.matches(token)) Approval.Yes(token) else Approval.Busy
        return when (text(said["error"])) {
            "authorization_pending" -> Approval.NotYet
            "slow_down" -> Approval.Slower
            "expired_token" -> Approval.Late
            "access_denied" -> Approval.No
            else -> Approval.Busy
        }
    }

    /**
     * Opens the issue for [contribution] as the person [token] stands for. The issue is the same as the relay would
     * open, but for the line that tells how it was posted.
     */
    fun postNamed(place: GivePlace, token: String, contribution: Contribution): GiveResult {
        val repository = place.repository ?: return GiveResult.Busy
        val body = buildJsonObject {
            put("title", Contributions.issueTitle(contribution))
            put("body", Contributions.issueBody(contribution, named = true))
        }
        val request = Request.Builder()
            .url(resolve(gitHubApi, "repos/$repository/issues"))
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", API_VERSION)
            .header("Authorization", "Bearer $token")
            .post(json(body))
        val answer = ask(GiveHost.GITHUB, request) ?: return failed()
        if (answer.code != 201) return GiveResult.Busy
        val issue = Recipes.whole(answer.json?.get("number"))?.takeIf { it >= 1 } ?: return GiveResult.Busy
        return GiveResult.Posted(issue)
    }

    /** Why the last request got no answer: the phone has no internet, or the place does not answer. */
    fun failed(): GiveResult = if (offline()) GiveResult.Offline else GiveResult.Busy

    private fun offline(): Boolean = net.now() != NetNow.OK

    private fun resolve(base: HttpUrl, path: String): HttpUrl = base.newBuilder().addPathSegments(path).build()

    private fun json(body: JsonObject): RequestBody = body.toString().toRequestBody(JSON)

    private fun text(element: Any?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** @param json the answer when it is a JSON object, else null */
    private class Answer(val code: Int, val json: JsonObject?)

    /** Makes the request; null when it got no answer at all (or was not made: no internet, or not an address to ask). */
    private fun ask(host: GiveHost, builder: Request.Builder): Answer? {
        val request = builder.header("User-Agent", Webhook.USER_AGENT).build()
        if (!allowed(request.url) || offline()) return null
        // Counting must never keep a contribution from being posted.
        runCatching { onCall(host) }
        return try {
            client.newCall(request).execute().use { response ->
                // Read no further than an answer can be long, also when the server packed it.
                val source = response.body.source()
                val buffer = Buffer()
                while (buffer.size <= MAX_ANSWER && source.read(buffer, CHUNK) != -1L) Unit
                val json = if (buffer.size > MAX_ANSWER) {
                    null
                } else {
                    try {
                        Recipes.json.parseToJsonElement(buffer.readUtf8()) as? JsonObject
                    } catch (e: IllegalArgumentException) {
                        null
                    }
                }
                Answer(response.code, json)
            }
        } catch (e: IOException) {
            // Only the kind of failure is written down: an exception may carry the address.
            L.i(TAG) { "no answer: ${e.javaClass.simpleName}" }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // As for sending: a phone that does not let this app on the network throws from the name lookup.
            L.i(TAG) { "no answer: ${e.javaClass.simpleName}" }
            null
        }
    }

    companion object {
        private const val TAG = "GiveClient"

        /** The page where the person types the code. Always this one: the address GitHub answers with is not used. */
        const val CODE_PAGE = "https://github.com/login/device"

        private const val GITHUB = "https://github.com/"
        private const val GITHUB_API = "https://api.github.com/"
        private const val API_VERSION = "2026-03-10"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val USER_CODE = Regex("[A-Za-z0-9]{1,12}(-[A-Za-z0-9]{1,12}){0,3}")
        private val TOKEN = Regex("[A-Za-z0-9_.-]{20,512}")
        private const val MAX_CODE = 200
        private const val MAX_ANSWER = 256L * 1024
        private const val CHUNK = 16L * 1024
        private const val DEFAULT_INTERVAL_S = 5
        private const val MIN_INTERVAL_S = 1
        private const val MAX_INTERVAL_S = 60
        private const val MAX_LASTS_S = 30 * 60

        fun client(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
