package io.github.pickyrelay.send

import io.github.pickyrelay.core.Ulid
import io.github.pickyrelay.core.toHex
import io.github.pickyrelay.relay.Events
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.time.ZoneId

/** What a test of the server found. */
sealed interface Tested {
    /**
     * The server took the test.
     *
     * @param tookMs how long its answer took
     * @param checksKey with a key: true when the server refused the same test signed with a wrong key, false when it
     *   took that one too (it does not check the key). Null without a key, and when the second one got no answer at
     *   all: then nothing can be said about the key.
     */
    data class Ok(val tookMs: Long, val checksKey: Boolean?) : Tested

    data class Failed(val why: Sent.Failed) : Tested
}

/**
 * The made-up alert a test sends: the one the preview "what will be sent" shows. It is the example of the phone's
 * country, which comes with the recipe list (recipe/CountryExample), or the app's own of no country.
 */
sealed interface TestAlert {
    val text: String

    /** A text of the sender [from]. */
    data class Text(val from: String, override val text: String) : TestAlert

    /** A notification of the app [app] (its package name). */
    data class App(val app: String, val title: String?, override val text: String) : TestAlert
}

/**
 * The test of the "send to" screen (design §4, §14, §38): one made-up alert marked `"test": true`, sent the way a real
 * one is, with the same headers and signature (contracts/signing.md). With a key it is sent once more, signed with a
 * key that cannot be the server's: a server that checks the signature refuses that one, and one that takes it can be
 * sent to by anyone who knows its address.
 *
 * Nothing of a test is stored on the phone, and nothing but the made-up alert leaves it. It needs no permission:
 * nothing is read for it.
 */
class TestSend(
    private val webhook: Webhook,
    private val net: NetCheck,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { Ulid.next() },
) {
    /** Sends [alert] as a test to [dest]. A send that fails is answered as [Tested.Failed], never thrown. */
    suspend fun run(dest: Ready, alert: TestAlert, zone: ZoneId = ZoneId.systemDefault()): Tested = withContext(Dispatchers.IO) {
        // The same looks as before a round of real sending (send/SendEngine): no network, or a Wi-Fi sign-in page.
        when (net.now()) {
            NetNow.OFFLINE -> return@withContext Tested.Failed(Sent.Failed(Fail.OFFLINE))
            NetNow.PORTAL -> return@withContext Tested.Failed(Sent.Failed(Fail.PORTAL))
            NetNow.OK -> Unit
        }
        val started = clock()
        val first = send(dest, alert, zone)
        val took = clock() - started
        if (first is Sent.Failed) return@withContext Tested.Failed(first)
        val key = dest.key?.takeIf(Signing::usable) ?: return@withContext Tested.Ok(took, checksKey = null)
        ensureActive()
        val checks = when (val second = send(dest.copy(key = wrongKey(key)), alert, zone)) {
            is Sent.Ok -> false
            // An answer that is not "received" shows the server looked at the signature. No answer shows nothing.
            is Sent.Failed -> if (second.unreached) null else true
        }
        Tested.Ok(took, checks)
    }

    /** The alert goes as it would have arrived: a recipe is never applied to a test. */
    private fun send(dest: Ready, alert: TestAlert, zone: ZoneId): Sent {
        val id = newId()
        val event = when (alert) {
            is TestAlert.Text -> Events.text(id, from = alert.from, text = alert.text, receivedAt = clock(), zone = zone, test = true)
            is TestAlert.App -> Events.app(
                id, pkg = alert.app, title = alert.title, text = alert.text, receivedAt = clock(), redacted = false, zone = zone, test = true,
            )
        }
        return webhook.send(dest, id, Events.encode(event))
    }

    /** A key that is not [key]: random, so it is no key the server could have either. */
    private fun wrongKey(key: String): String {
        while (true) {
            val wrong = "wrong-" + ByteArray(16).also(random::nextBytes).toHex()
            if (!Signing.keyBytes(wrong).contentEquals(Signing.keyBytes(key))) return wrong
        }
    }

    companion object {
        private val random = SecureRandom()
    }
}
