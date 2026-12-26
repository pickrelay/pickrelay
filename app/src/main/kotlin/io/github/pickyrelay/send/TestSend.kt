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
    /** Sends the test to [dest]. A send that fails is answered as [Tested.Failed], never thrown. */
    suspend fun run(dest: Ready, zone: ZoneId = ZoneId.systemDefault()): Tested = withContext(Dispatchers.IO) {
        // The same looks as before a round of real sending (send/SendEngine): no network, or a Wi-Fi sign-in page.
        when (net.now()) {
            NetNow.OFFLINE -> return@withContext Tested.Failed(Sent.Failed(Fail.OFFLINE))
            NetNow.PORTAL -> return@withContext Tested.Failed(Sent.Failed(Fail.PORTAL))
            NetNow.OK -> Unit
        }
        val started = clock()
        val first = send(dest, zone)
        val took = clock() - started
        if (first is Sent.Failed) return@withContext Tested.Failed(first)
        val key = dest.key?.takeIf(Signing::usable) ?: return@withContext Tested.Ok(took, checksKey = null)
        ensureActive()
        val checks = when (val second = send(dest.copy(key = wrongKey(key)), zone)) {
            is Sent.Ok -> false
            // An answer that is not "received" shows the server looked at the signature. No answer shows nothing.
            is Sent.Failed -> if (second.unreached) null else true
        }
        Tested.Ok(took, checks)
    }

    private fun send(dest: Ready, zone: ZoneId): Sent {
        val id = newId()
        val event = Events.text(id, from = TEST_FROM, text = TEST_TEXT, receivedAt = clock(), zone = zone, test = true)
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
        /** The made-up alert of a test: the one the "what will be sent" preview shows (fake/Samples.RAW_TEXT). */
        const val TEST_FROM = "15882100"
        const val TEST_TEXT = "농협 입금73,000원 11/04 23:34 352-****-4054-93 홍길동 잔액123,189원"

        private val random = SecureRandom()
    }
}
