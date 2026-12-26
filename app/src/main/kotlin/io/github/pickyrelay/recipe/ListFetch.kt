package io.github.pickyrelay.recipe

import io.github.pickyrelay.core.L
import io.github.pickyrelay.send.Webhook
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads the signed recipe list (contracts/list.md §6): one GET that says nothing about the phone or the person —
 * no cookie, no id, no version of the app. Only over https, and an answer that points elsewhere is not followed.
 * Whether what came is really the maintainer's list is decided afterwards ([ListSignature]), never here.
 *
 * @param onCall called right before the request is made: the app counts its connections (send/ConnectionLog)
 * @param allowed which addresses may be asked; tests allow their local server
 */
class ListFetch(
    private val client: OkHttpClient = client(),
    private val onCall: () -> Unit = {},
    private val allowed: (HttpUrl) -> Boolean = { it.isHttps },
) {
    /** The file at [url]; null when there is none to be had now (no answer, another answer than 200, or too big). */
    fun get(url: HttpUrl): ByteArray? {
        if (!allowed(url)) return null
        val request = Request.Builder().url(url).header("User-Agent", Webhook.USER_AGENT).get().build()
        // Counting must never keep the list from being asked for.
        runCatching(onCall)
        return try {
            client.newCall(request).execute().use { response ->
                if (response.code != 200) {
                    L.i(TAG) { "no list: the answer was ${response.code}" }
                    null
                } else {
                    // Read no further than a list can be long, also when the server packed the answer.
                    val source = response.body.source()
                    val buffer = Buffer()
                    while (buffer.size <= ListSignature.MAX_BYTES && source.read(buffer, CHUNK) != -1L) Unit
                    if (buffer.size > ListSignature.MAX_BYTES) null else buffer.readByteArray()
                }
            }
        } catch (e: IOException) {
            L.i(TAG) { "no list: ${e.javaClass.simpleName}" }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // As for sending: a phone that does not let this app on the network throws from the name lookup.
            L.i(TAG) { "no list: ${e.javaClass.simpleName}" }
            null
        }
    }

    companion object {
        private const val TAG = "ListFetch"
        private const val CHUNK = 64L * 1024

        fun client(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
