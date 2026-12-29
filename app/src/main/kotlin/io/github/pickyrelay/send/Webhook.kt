package io.github.pickyrelay.send

import io.github.pickyrelay.core.L
import io.github.pickyrelay.relay.Header
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Credentials
import okhttp3.EventListener
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Why a send did not reach the server, one for each failure text of the screens (`fail_*`, screen texts §3-5).
 * [HEADER] and [SECRET] have no text of their own yet.
 */
enum class Fail {
    FORMAT,

    /** A header the person entered that HTTP does not allow. */
    HEADER,

    /** The server's key or a header value can no longer be unwrapped on this phone: they must be entered again. */
    SECRET,
    OFFLINE,
    PORTAL,
    ADDRESS,
    SILENT,
    CLOSED,
    HOME,
    SECURE,

    /** An http:// address outside the home: nothing is sent there ([Hosts.plainOutside]). */
    PLAIN,
    REFUSED,
    PATH,
    SERVER,
    MOVED,
    SHEET,
    OTHER,
}

/** The server, with the key and header values unwrapped. */
data class Ready(val url: String, val key: String?, val headers: List<Header>)

sealed interface Sent {
    data class Ok(val code: Int) : Sent

    /**
     * @param code the server's answer; null when there was none
     * @param said the start of what the server wrote in its answer
     * @param movedTo where the server said to send instead ([Fail.MOVED])
     * @param waitedSec how long the app waited for an answer ([Fail.SILENT])
     */
    data class Failed(
        val fail: Fail,
        val code: Int? = null,
        val said: String? = null,
        val retryAfterSec: Long? = null,
        val movedTo: String? = null,
        val waitedSec: Int? = null,
    ) : Sent {
        /** No answer at all (or nothing could be sent): the next ones would fail the same way. */
        val unreached: Boolean get() = code == null
    }
}

/**
 * Which addresses are a Google Sheet (an Apps Script), and where its answer may be read (signing.md §3).
 * Tests use their own rule for a local server.
 */
class SheetRule(val isSheet: (HttpUrl) -> Boolean, val isAnswer: (HttpUrl) -> Boolean) {
    companion object {
        val GOOGLE = SheetRule(
            isSheet = { it.isHttps && it.host == Webhook.SHEET_HOST },
            isAnswer = { it.isHttps && it.host == Webhook.SHEET_ANSWER_HOST },
        )
    }
}

/**
 * Sends one event as contracts/signing.md says: the headers, the signature, Google Sheets, and when it counts as received.
 * Redirects are never followed, except Google's answer for a Google Sheet.
 */
class Webhook(
    private val client: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sheet: SheetRule = SheetRule.GOOGLE,
    /** Called for every request, right before it is made: the app counts its connections ([ConnectionLog]). */
    private val onCall: () -> Unit = {},
) {
    /**
     * Sends [body] as the event [eventId]. A send that fails on the way is answered as [Sent.Failed], never thrown,
     * also when the call throws something other than an IOException: a phone that does not let this app on the network
     * throws a SecurityException from the name lookup. That counts as no answer, as silence does. A
     * CancellationException goes through.
     */
    fun send(dest: Ready, eventId: String, body: ByteArray): Sent {
        val given = dest.url.trim().toHttpUrlOrNull() ?: return Sent.Failed(Fail.FORMAT)
        // Before any connection is made. An address can also come from a settings file or from an older build.
        if (Hosts.plainOutside(given)) return Sent.Failed(Fail.PLAIN)
        // A user name or password in the address goes the standard way, as a sign-in header, and never in the address.
        val url = given.withoutUser()
        val ts = clock() / 1000
        val signature = dest.key?.takeIf(Signing::usable)?.let { Signing.sign(it, ts, body) }
        val toSheet = sheet.isSheet(url)
        val target = if (toSheet && signature != null) {
            url.newBuilder()
                .setQueryParameter(SHEET_TS, ts.toString())
                .setQueryParameter(SHEET_SIG, signature)
                .build()
        } else {
            url
        }
        val own = basicSignIn(given, dest.headers)?.let { dest.headers + it } ?: dest.headers
        val headers = headers(eventId, ts, signature, own) ?: return Sent.Failed(Fail.HEADER)
        val request = Request.Builder().url(target).headers(headers).post(body.toRequestBody(JSON)).build()
        val reach = Reach()
        val started = clock()
        return try {
            call(request, reach).use { if (toSheet) sheetAnswer(it, reach) else answer(it) }
        } catch (e: IOException) {
            failure(e, url, started, reach.connected)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // Let through by the client, as a SecurityException from the name lookup is. It counts as no answer.
            L.w(TAG) { "the call failed: ${e.javaClass.simpleName}" }
            Sent.Failed(Fail.SILENT, waitedSec = waitedSec(started))
        }
    }

    /** How long the send that started at [started] waited, in whole seconds. */
    private fun waitedSec(started: Long): Int = ((clock() - started + 500) / 1000).toInt()

    private fun call(request: Request, reach: Reach): Response {
        // Counting must never keep anything from being sent.
        runCatching(onCall)
        return client.newCall(request).apply { addEventListener(reach) }.execute()
    }

    private fun answer(r: Response): Sent = if (r.code in 200..299) Sent.Ok(r.code) else refused(r)

    /** Google answers a POST with a redirect to the result, which is read once with a GET (signing.md §3). */
    private fun sheetAnswer(r: Response, reach: Reach): Sent {
        if (r.code in REDIRECTS) {
            val next = r.header("Location")?.let { r.request.url.resolve(it) }
            if (next == null || !sheet.isAnswer(next)) return sheetFailed(r)
            val get = Request.Builder().url(next).header("User-Agent", USER_AGENT).get().build()
            return call(get, reach).use { sheetResult(it) }
        }
        return sheetResult(r)
    }

    /**
     * Not JSON (a sign-in page): the sheet is not open to the app. JSON means the script ran: it took the event only
     * when the whole answer is an object with `"ok": true`, and otherwise refused it (a wrong key, for example).
     */
    private fun sheetResult(r: Response): Sent {
        if (r.code in REDIRECTS || r.code !in 200..299) return sheetFailed(r)
        val text = r.peekBody(SHEET_BYTES).string()
        val answer = runCatching { Json.parseToJsonElement(text) }.getOrNull() ?: return Sent.Failed(Fail.SHEET, r.code, said(text))
        val ok = ((answer as? JsonObject)?.get("ok") as? JsonPrimitive)?.let { !it.isString && it.booleanOrNull == true } == true
        return if (ok) Sent.Ok(r.code) else Sent.Failed(Fail.REFUSED, r.code, said(text))
    }

    /**
     * A sign-in page, a redirect elsewhere, or Google's own 401 or 403 means the sheet is not open to the app. The
     * script never chooses the code of its answer, so those two codes are Google's: a sheet deployed for "Only me" or
     * for "Anyone with a Google account" answers a send with 401 and a page of its own (seen on a real sheet,
     * 2026-12-28). Other answers keep their meaning.
     */
    private fun sheetFailed(r: Response): Sent.Failed =
        if (r.code in REDIRECTS || r.code in 200..299 || r.code in SHEET_CLOSED) Sent.Failed(Fail.SHEET, r.code, said(r)) else refused(r)

    private fun refused(r: Response): Sent.Failed {
        val code = r.code
        val retryAfter = r.header("Retry-After")?.trim()?.toLongOrNull()
        val said = said(r)
        val fail = when {
            code in REDIRECTS -> Fail.MOVED
            code == 401 || code == 403 -> Fail.REFUSED
            code == 404 || code == 405 -> Fail.PATH
            code in 500..599 -> Fail.SERVER
            else -> Fail.OTHER
        }
        val movedTo = if (fail == Fail.MOVED) r.header("Location")?.let { r.request.url.resolve(it)?.withoutUser()?.toString() } else null
        return Sent.Failed(fail, code, said, retryAfter, movedTo)
    }

    /**
     * @param connected whether the call had its connection to the server when it failed: then the server was reached,
     *   and only did not answer in time or cut the answer
     */
    private fun failure(e: IOException, url: HttpUrl, started: Long, connected: Boolean): Sent.Failed {
        val home = Hosts.isHome(url.host)
        val waited = waitedSec(started)
        return when {
            // The secure connection could not be made. Once connected, the secure layer only passes on a cut connection.
            e is SSLException && !connected -> Sent.Failed(Fail.SECURE)
            e is UnknownHostException -> Sent.Failed(if (home) Fail.HOME else Fail.ADDRESS)
            e is ConnectException && refusedConnection(e) -> Sent.Failed(Fail.CLOSED)
            // No way to that computer from here: the phone is not on the network the server is on (design §36).
            home && !connected -> Sent.Failed(Fail.HOME)
            // A timeout, a connection that could not be made, or an answer that was cut: no answer.
            else -> Sent.Failed(Fail.SILENT, waitedSec = waited)
        }
    }

    /** The computer answered at once that nothing listens on that port. */
    private fun refusedConnection(e: Throwable): Boolean =
        generateSequence(e) { it.cause }.take(5).any { t -> t.message?.let { "ECONNREFUSED" in it || "Connection refused" in it } == true }

    private fun said(r: Response): String? = runCatching { said(r.peekBody(SAID_BYTES).string()) }.getOrNull()

    private fun said(text: String): String? = text.trim().take(SAID_CHARS).ifEmpty { null }

    /**
     * Follows one send: whether the call had its connection to the server when it failed. Writing the request and
     * reading the answer fail only on a connection the call had; a new attempt to connect starts without one.
     */
    private class Reach : EventListener() {
        @Volatile
        var connected = false
            private set

        override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
            connected = false
        }

        override fun connectFailed(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?, ioe: IOException) {
            connected = false
        }

        override fun connectionAcquired(call: Call, connection: Connection) {
            connected = true
        }

        override fun requestFailed(call: Call, ioe: IOException) {
            connected = true
        }

        override fun responseFailed(call: Call, ioe: IOException) {
            connected = true
        }
    }

    companion object {
        const val USER_AGENT = "PickyRelay"
        const val SHEET_HOST = "script.google.com"
        const val SHEET_ANSWER_HOST = "script.googleusercontent.com"
        const val SHEET_TS = "pickyrelay_ts"
        const val SHEET_SIG = "pickyrelay_sig"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)

        /** What Google answers for a sheet that is not open to everyone ([sheetFailed]). */
        private val SHEET_CLOSED = setOf(401, 403)
        private val APP_HEADERS = setOf("idempotency-key", "content-type", "host", "content-length", "transfer-encoding", "connection")
        private const val SAID_BYTES = 4096L
        private const val SAID_CHARS = 200
        private const val SHEET_BYTES = 65_536L
        private const val TAG = "Webhook"

        /** The signs a header name may have besides letters and digits: an HTTP token (RFC 9110 §5.6.2). */
        private const val TOKEN_SIGNS = "!#\$%&'*+-.^_`|~"

        fun client(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()

        /** A header name as it is sent: without the spaces around it, and without one ':' at its end ("Name:" copied from "Name: value"). */
        fun headerName(entered: String): String = entered.trim().removeSuffix(":")

        /** Names whose value is always the app's: `X-PickyRelay-*` and the ones HTTP itself decides (signing.md §1). */
        fun appOnly(name: String): Boolean = headerName(name).lowercase(Locale.ROOT).let { it in APP_HEADERS || it.startsWith("x-pickyrelay-") }

        /**
         * The headers of one send; null when a header the person entered cannot be sent: its name is not an HTTP token
         * (letters, digits and the signs of [TOKEN_SIGNS]) or its value has a control character.
         */
        fun headers(eventId: String, timestamp: Long, signature: String?, own: List<Header>): Headers? {
            val mine = ArrayList<Header>()
            for (h in own) {
                if (h.name.isBlank()) continue
                val name = headerName(h.name)
                if (!isToken(name)) return null
                if (appOnly(name)) continue
                if (h.value.any { it == '\u007f' || (it < ' ' && it != '\t') }) return null
                mine += Header(name, h.value)
            }
            val b = Headers.Builder()
            if (mine.none { it.name.equals("User-Agent", ignoreCase = true) }) b.add("User-Agent", USER_AGENT)
            b.add("Idempotency-Key", eventId)
            b.add("X-PickyRelay-Timestamp", timestamp.toString())
            if (signature != null) b.add("X-PickyRelay-Signature", signature)
            return try {
                for (h in mine) b.addUnsafeNonAscii(h.name, h.value)
                b.build()
            } catch (e: IllegalArgumentException) {
                null
            }
        }

        private fun isToken(name: String): Boolean =
            name.isNotEmpty() && name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in TOKEN_SIGNS }

        /**
         * A user name or password in the address as the standard "Authorization: Basic" header (signing.md §1); null
         * when the address has none, or when the person entered an Authorization header of their own.
         */
        private fun basicSignIn(url: HttpUrl, own: List<Header>): Header? {
            if (url.encodedUsername.isEmpty() && url.encodedPassword.isEmpty()) return null
            if (own.any { headerName(it.name).equals("Authorization", ignoreCase = true) }) return null
            return Header("Authorization", Credentials.basic(url.username, url.password, Charsets.UTF_8))
        }

        /** The address without a user name or password in it. */
        private fun HttpUrl.withoutUser(): HttpUrl =
            if (encodedUsername.isEmpty() && encodedPassword.isEmpty()) this else newBuilder().username("").password("").build()
    }
}
