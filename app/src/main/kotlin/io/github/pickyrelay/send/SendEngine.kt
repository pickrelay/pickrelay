package io.github.pickyrelay.send

import io.github.pickyrelay.core.L
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Header
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.SecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.store.RelayDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * How a round ended.
 *
 * @param nextAt when to look again; null when nothing waits, or nothing can go until the person changes something
 *   (sending paused, no server, or the server's key or a header to enter again)
 */
data class RoundEnd(val sent: Int, val failed: Int, val nextAt: Long?)

/**
 * Sends what waits on the phone (design §37): nothing is dropped (only one that can never be read on this phone again
 * leaves the list, as `Skip.UNREADABLE`), each one is tried again with a growing gap of at most an hour, and one that
 * the server refuses does not hold back the ones after it.
 *
 * When one gets no answer, or an answer that says the server cannot take any now ([BUSY_ANSWERS]: it is busy, or a
 * gateway in front of it cannot reach it), the round stops and the others wait with it: they would mostly fail the same
 * way. But a server may also fail on one body only (a back end that dies on it), so one that failed before waits alone,
 * with its own next turn, and the next one is tried to tell. Only when the next one fails so too do the others wait: as
 * long as the server said (Retry-After), or else at least as long as the one held alone. A back end may also answer a
 * body with an error (500, for example) and then die: so when one gets no answer, or a busy one, right after one that
 * the server answered with an error in the same round, that one waits alone too, after this one ([RelayDb.holdAlone]),
 * with the turn its own failure set, unless the turns are brought together as below. But once a request in the round
 * got no answer, or a busy one, the errors the server answers until one goes through are taken as the server still
 * coming back (a back end may answer with errors for a while as it starts): they do not end the wait of the one held
 * alone, so should a later request get no answer, or a busy one, all wait, and the ones answered so are not held alone
 * for that. As any one the server answered, they no longer wait alone themselves.
 *
 * One held alone goes after the others in every round that follows ([RelayDb.due]), until the server answers it. A back
 * end that dies on it and needs a moment to come back has then taken the others first. The ones held alone go in the
 * order they were held, and one held alone again goes last, so they take turns: in an outage, or while the phone is
 * away from a home server, every one may come to be held alone. So ones that always fail so, one or two or more, hold
 * back none of the ones that wait with them for good, also those held alone themselves, when the server is back by the
 * time these come again (half a minute or more later): a round that stops at them holds the first of them alone again,
 * behind all the others, so each such round lets the others pass one more of them. New ones go before all of them in
 * every round (one that comes while they are being tried may wait with them once).
 *
 * Each one has a turn of its own, and the gaps all grow to the same hour, so turns that came apart would stay apart.
 * So the turns are brought together, and this only ever moves a turn later, never sooner. When a round stops so that
 * the others wait, every one whose turn comes before theirs waits with them ([RelayDb.noTurnBefore]): the one held
 * alone in that round, and ones held alone before, too. When one is held alone after its own busy answer, or none, the
 * ones whose turn has not come yet and comes less than two minutes before its own wait for it ([RelayDb.joinTurn]):
 * one request can take up to a minute, so such turns were set in the same round, or in rounds a moment apart. So in a
 * long outage in which the server does not answer, or answers that it cannot take any now, the ones waiting come to
 * share one turn, and a round makes two requests at most; and one whose turn came just after that of one that takes
 * the server down goes in one round with it again, where the ones held alone take turns as above.
 *
 * The limit: when the server itself answers every one with an error while it is down (a back end that answers 500 while
 * its database is down, for example), none waits for the others, so the turns come apart: each one waiting is tried
 * once an hour, mostly in a round of its own, and one whose turn comes a moment after that of one that takes the server
 * down, before the server is back, can fail every time it comes; and one that gets such an error right before one that
 * takes the server down gets its busy answer, in a round that had not found the server down before (or saw one go
 * through since), is held alone as if it had taken the server down. One whose turn comes more than two minutes after
 * that of one that takes the server down for longer keeps a turn of its own, and can fail every time it comes, until a
 * new network or "Send again now" ([allDueNow]) brings all the turns together. And when two or more wait that the
 * server answers with an error and that then take it down, the ones of them tried while it is down, or answered after
 * the round found it down and before one went through, are not held alone for it (the latter no longer wait alone at
 * all, as any one the server answered): one of them can come right before a good one in every round, for as long as
 * they stay on the list.
 *
 * One that reached the server is not sent again, also when it could not be taken off the list then (a full disk): the
 * rounds that follow only take it off and mark its line sent. That note lasts as long as the process does. Should the
 * process end before, the alert may go once more, and the server drops the copy by its eventId (contracts/signing.md).
 *
 * [round], [allDueNow] and [newServer] take turns, so a round that is sending cannot undo what the other two did.
 */
class SendEngine(
    private val db: RelayDb,
    private val settings: JsonFile<Settings>,
    private val status: JsonFile<SendStatus>,
    private val box: SecretBox,
    private val webhook: Webhook,
    private val net: NetCheck,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    /**
     * The ones that reached the server but could not be taken off the list then, by their id on it. Only a round reads
     * or changes it, so only under [lock]. It lasts as long as the process does.
     */
    private val delivered = LinkedHashMap<Long, Delivered>()

    /**
     * Sends what was due when the round began, oldest first, then the ones held alone in the order they were held.
     * Before each one it stops if the round was cancelled (it then throws CancellationException), or if sending was
     * paused, the server removed or another server saved meanwhile: the ones it did not reach then stay due. What
     * happened is always recorded, also when the round fails on the way (a full disk, for example): it then throws that
     * failure.
     *
     * It also stops when the server cannot take any now (see the class), or when the phone is offline or behind a Wi-Fi
     * sign-in page: then every one whose turn comes before the next turn it sets waits until then, the ones it did not
     * reach included. When it holds one alone after its own busy answer, or none, the ones whose turn comes after now
     * and less than two minutes before that one's next turn wait for it, so they come in one round; the ones whose turn
     * has come are not moved (nor the ones whose turn had come when the round began, also when the clock was set back
     * since), and may still go in this round. Turns only ever move later this way, never sooner. One that the server
     * answered with an error right before a request that gets no answer, or a busy one, is held alone too (not when
     * the round had found the server down before that error, and none went through since: see the class), and keeps
     * the turn its failure set, unless one of these moves it.
     *
     * One that reached the server in an earlier round but could not be taken off the list then is only taken off now,
     * before anything is sent. When that fails again, the round throws before it sends anything.
     *
     * No wait is longer than an hour ([Retry.MAX_MS]): a turn further ahead was set before the phone's clock was set
     * back, and comes when the round begins. The next turn it answers is at most an hour away too.
     */
    suspend fun round(): RoundEnd = lock.withLock {
        withContext(Dispatchers.IO) {
            try {
                roundLocked()
            } catch (e: BoxUnavailable) {
                keyStoreLater()
            }
        }
    }

    /** "Send again now", or the internet came back: every one waiting gets its turn at once (design §37). */
    suspend fun allDueNow() {
        lock.withLock { withContext(Dispatchers.IO) { db.allDueNow() } }
    }

    /**
     * A new server was saved: everything waiting goes to it at once, and the tries are counted again from the start,
     * so the old server's failures do not make the new one wait (design §35, §36). None waits alone after the others
     * any more. Once called, it is done even if the caller is cancelled while it waits for a round. Throws
     * [BoxUnavailable] when the status cannot be written now.
     */
    suspend fun newServer() {
        withContext(Dispatchers.IO + NonCancellable) {
            lock.withLock {
                db.newServer()
                status.update { it.copy(failingSince = null, last = null) }
            }
        }
    }

    private suspend fun roundLocked(): RoundEnd {
        val s = settings.read()
        val target = s.destination
        // Paused, or no server: everything waits and goes once sending is on again or a server is saved.
        if (s.paused || target == null) return RoundEnd(0, 0, null)
        // Reached the server in an earlier round, but could not be taken off the list then: it is only taken off, and
        // is not counted again. Should that fail again, the round fails here, before it sends anything.
        for ((id, done) in delivered.toList()) takeOff(id, done)
        val start = clock()
        // A turn more than an hour ahead was set before the clock was set back: it comes now.
        db.noTurnAfter(start + Retry.MAX_MS, start)
        // Only what is due now goes in this round: one that fails gets a later turn, and waits for a later round.
        if (db.due(start, 1).isEmpty()) return RoundEnd(0, 0, nextTurn())
        val dest = ready(target) ?: return secretLost()

        when (net.now()) {
            NetNow.OFFLINE -> return stopAll(Sent.Failed(Fail.OFFLINE), NO_NETWORK_RETRY_MS)
            NetNow.PORTAL -> return stopAll(Sent.Failed(Fail.PORTAL), NO_NETWORK_RETRY_MS)
            NetNow.OK -> Unit
        }

        var sent = 0
        var failed = 0
        var last: Sent? = null
        var firstFail: Long? = null
        var okAt: Long? = null
        // Set when one that failed before got no answer, or was told the server is busy: until when it waits. The
        // server may fail on that one only (design §37), so the next one is tried to tell. Only one that goes through
        // ends it: the server's errors meanwhile do not show that it is back.
        var heldUntil: Long? = null
        // The one the server answered with an error, when that was this round's last request so far and the round had
        // not found the server down (foundDown): should the next one get no answer, or a busy one, it may be what took
        // the server down. One dropped as unreadable makes no request, and leaves it as it is.
        var answeredBefore: Long? = null
        // Whether a request in this round got no answer, or a busy one, and none went through since. The errors the
        // server answers meanwhile are taken as the server still coming back, so the ones they answered are not taken
        // as ones that may have taken the server down (answeredBefore). Only one that goes through ends it; one dropped
        // as unreadable leaves it as it is. While the round goes on, it is set just when one is held alone (heldUntil):
        // a busy answer, or none, either holds one alone or ends the round, and only one that goes through ends both.
        var foundDown = false
        var stop = Stop.DONE
        val tried = HashSet<Long>()
        // What the round threw on the way, if anything: recording what it did must not hide it.
        var thrown: Throwable? = null
        try {
            rounds@ while (true) {
                // Never one twice in a round, even if its turn did not move.
                val batch = db.due(start, BATCH).filter { tried.add(it.id) }
                if (batch.isEmpty()) break
                for (row in batch) {
                    val why = reasonToStop(target)
                    if (why != null) {
                        stop = why
                        break@rounds
                    }
                    val body = box.unwrap(row.body)
                    if (body == null) {
                        // Wrapped with a key this phone no longer has: it can never be sent.
                        L.w(TAG) { "a waiting item can never be unwrapped" }
                        db.dropUnreadable(row.id)
                        continue
                    }
                    val result = webhook.send(dest, row.eventId, body)
                    val now = clock()
                    // Noted before the list is changed: when that fails, what reached the server is still recorded.
                    last = result
                    when (result) {
                        is Sent.Ok -> {
                            sent++
                            okAt = now
                            firstFail = null
                            heldUntil = null
                            answeredBefore = null
                            foundDown = false
                            takeOff(row.id, Delivered(row.logId, now, now - row.receivedAt, row.attempts + 1))
                        }
                        is Sent.Failed -> {
                            failed++
                            if (firstFail == null) firstFail = now
                            val attempts = row.attempts + 1
                            var next = now + Retry.delayMs(attempts, result.retryAfterSec)
                            val held = heldUntil
                            // No answer, or the server, or a gateway in front of it, says it cannot take any now.
                            val busy = isBusy(result)
                            // When it was held alone: from now on it goes after the others, and after the ones held
                            // before it, in every round. 0: it no longer waits alone; null: as it was.
                            var heldAt: Long? = null
                            val othersWait = when {
                                // One that failed before: it waits alone, and the next one is tried.
                                busy && held == null && row.attempts > 0 -> {
                                    heldUntil = next
                                    heldAt = now
                                    false
                                }
                                // Its first failure, or a second one in this round after one held already: the server
                                // cannot take any now. All wait with it: as long as the server said, or else at least
                                // as long as the one held, when there is one.
                                busy -> {
                                    if (held != null && !saidHowLong(result)) next = maxOf(next, held)
                                    true
                                }
                                // The server answered: this one has a problem of its own, and no longer waits alone.
                                // The one held alone in this round, if any, stays held until one goes through, so a
                                // later busy answer, or none, makes all wait: it was held when the round found the
                                // server down, and a back end that is coming back may answer with errors for a while
                                // (500 while its database is not up yet, for example).
                                else -> {
                                    heldAt = 0L
                                    false
                                }
                            }
                            db.failed(row.id, attempts, next, row.firstFailAt ?: now, result.fail.name, heldAt)
                            row.logId?.let { db.logWaiting(it, attempts, next, result.fail.name) }
                            if (busy) {
                                // The one answered with an error right before may have taken the server down (a back
                                // end that answers with an error, then dies): it waits alone too, after this one, with
                                // the turn its own failure set.
                                answeredBefore?.let { db.holdAlone(it, now) }
                                answeredBefore = null
                            } else {
                                // Once the round found the server down, and until one goes through, an error is taken
                                // as the server still coming back, not as a sign that this one took it down.
                                answeredBefore = if (foundDown) null else row.id
                            }
                            if (busy) foundDown = true
                            if (othersWait) {
                                // The others wait with this one, and so do the ones whose turn would come before then:
                                // the one held alone in this round, and ones held alone before.
                                db.noTurnBefore(next)
                                stop = Stop.ALL_WAIT
                                break@rounds
                            }
                            if (heldAt == now) {
                                // Held alone: the ones whose turn comes a moment before its own wait for it, so turns
                                // set in this round, or in rounds a moment apart, come together again. Never one whose
                                // turn had come when the round began, also when the clock was set back since: this
                                // round may still read it.
                                db.joinTurn(next, maxOf(now, start), SAME_ROUND_MS)
                            }
                        }
                    }
                }
            }
        } catch (e: BoxUnavailable) {
            L.w(TAG) { "the key store or a stored file cannot be used now" }
            stop = Stop.KEY_STORE
        } catch (e: Throwable) {
            thrown = e
            throw e
        } finally {
            // What happened is recorded even when the round was cancelled (design §36) or failed on the way.
            try {
                withContext(NonCancellable) { last?.let { record(it, firstFail, okAt) } }
            } catch (e: Throwable) {
                // The round's own failure goes on, carrying this one.
                val first = thrown ?: throw e
                first.addSuppressed(e)
            }
        }
        // Cancelled: the rest stay due for the round that comes next.
        currentCoroutineContext().ensureActive()
        val nextAt = when (stop) {
            Stop.PAUSED -> null
            Stop.KEY_STORE -> clock() + KEY_STORE_RETRY_MS
            else -> nextTurn()
        }
        return RoundEnd(sent, failed, nextAt)
    }

    /**
     * When the first one waiting is due; null when nothing waits. At most an hour from now ([Retry.MAX_MS]), even when
     * the clock was set back during the round: the next round brings a turn that is further ahead to now.
     */
    private fun nextTurn(): Long? = db.nextTurn()?.let { minOf(it, clock() + Retry.MAX_MS) }

    /**
     * Takes one that reached the server off the list, and marks its line sent as [done] says. It is noted first, and
     * forgotten once both are written: should the list not change now (a full disk), the rounds that follow only try
     * this again, and do not send it again.
     */
    private fun takeOff(id: Long, done: Delivered) {
        delivered[id] = done
        db.removeFromOutbox(id)
        done.logId?.let { db.logSent(it, done.sentAt, done.tookMs, done.attempts) }
        delivered.remove(id)
    }

    /** Whether the server said how long to wait: a Retry-After that [Retry] goes by. */
    private fun saidHowLong(f: Sent.Failed): Boolean = (f.retryAfterSec ?: 0L) > 0

    /** No answer at all ([Sent.Failed.unreached]), or one that says the server cannot take any now ([BUSY_ANSWERS]). */
    private fun isBusy(f: Sent.Failed): Boolean {
        val code = f.code ?: return true
        return code in BUSY_ANSWERS
    }

    /** Why the round stops before the next one: it was cancelled, or the person changed the settings meanwhile. */
    private suspend fun reasonToStop(target: Destination): Stop? {
        if (!currentCoroutineContext().isActive) return Stop.CANCELLED
        val s = settings.read()
        return when {
            s.paused || s.destination == null -> Stop.PAUSED
            s.destination != target -> Stop.NEW_SERVER
            else -> null
        }
    }

    /**
     * Nothing can be sent from here now: every one whose turn comes within [delayMs] waits until then, and no attempt
     * is counted.
     */
    private suspend fun stopAll(why: Sent.Failed, delayMs: Long): RoundEnd {
        val now = clock()
        db.noTurnBefore(now + delayMs)
        withContext(NonCancellable) { record(why, now, null) }
        return RoundEnd(0, 0, nextTurn())
    }

    /**
     * The server's key or a header value was wrapped with a key this phone no longer has: nothing is sent until they
     * are entered again, and nothing wakes the sender for it meanwhile.
     */
    private suspend fun secretLost(): RoundEnd {
        L.w(TAG) { "the server's key or a header can never be unwrapped" }
        withContext(NonCancellable) { record(Sent.Failed(Fail.SECRET), clock(), null) }
        return RoundEnd(0, 0, null)
    }

    /**
     * The phone's key store cannot be used just now (for example before the first unlock after a restart), or a stored
     * file cannot be read just now (the settings or the status, [JsonFile]): nothing is counted, and the sender looks
     * again in a minute.
     */
    private fun keyStoreLater(): RoundEnd {
        L.w(TAG) { "the key store or a stored file cannot be used now" }
        return RoundEnd(0, 0, clock() + KEY_STORE_RETRY_MS)
    }

    /**
     * @param failingFrom when the failures at the end of this round began
     * @param okAt when the server last got one in this round
     */
    private suspend fun record(last: Sent, failingFrom: Long?, okAt: Long?) {
        val now = clock()
        status.update { old ->
            val lastOk = okAt ?: old.lastOkAt
            when (last) {
                is Sent.Ok -> SendStatus(lastOkAt = lastOk)
                is Sent.Failed -> SendStatus(
                    lastOkAt = lastOk,
                    // After a success in this round, the failing starts again from this round's first failure.
                    failingSince = if (okAt != null) failingFrom ?: now else old.failingSince ?: failingFrom ?: now,
                    last = LastFail(now, last.fail, last.code, last.said, last.waitedSec, last.movedTo),
                )
            }
        }
    }

    /**
     * The server with its key and header values unwrapped; null when one of them can never be unwrapped on this phone.
     * Throws [BoxUnavailable] when the key store cannot be used just now.
     */
    private fun ready(d: Destination): Ready? {
        val key = d.key?.let { box.unwrapString(it) ?: return null }
        val headers = d.headers.map { h -> Header(h.name, box.unwrapString(h.value) ?: return null) }
        return Ready(d.url, key, headers)
    }

    /**
     * One that reached the server, as its line is to say: when it went, how long after it came, and in how many tries.
     */
    private class Delivered(val logId: Long?, val sentAt: Long, val tookMs: Long, val attempts: Int)

    /** Why a round ended early, or [DONE] when nothing due was left. */
    private enum class Stop {
        DONE,

        /** The server could not be reached, or is busy: the others wait. */
        ALL_WAIT,

        /** Sending was paused, or the server removed. */
        PAUSED,

        /** Another server was saved: the next round sends the rest to it. */
        NEW_SERVER,
        CANCELLED,

        /** The key store, or a stored file, could not be used. */
        KEY_STORE,
    }

    private companion object {
        const val TAG = "Send"
        const val BATCH = 50

        /** Offline or behind a Wi-Fi sign-in page: look again in a minute (a new network also wakes the sender). */
        const val NO_NETWORK_RETRY_MS = 60_000L

        /** The key store, or a stored file, could not be used: look again in a minute. */
        const val KEY_STORE_RETRY_MS = 60_000L

        /**
         * How little before the turn of one held alone another turn must come to wait for it ([RelayDb.joinTurn]). One
         * request can take up to a minute (Webhook's call timeout), so turns set a request or two apart, in one round
         * or in rounds a moment apart, come this close; the gaps grow to an hour, so turns this close belong together.
         */
        const val SAME_ROUND_MS = 2 * 60_000L

        /**
         * The answers that say the server cannot take any now. They count as busy, as no answer does: the next ones
         * would mostly fail the same way, so the others wait (see the class). Every other answer counts as answered,
         * 500 too: the server could be reached, and failed on this one. The [Fail] a code shows as is Webhook's, and
         * does not change with this.
         *
         * - 429 Too Many Requests: the server asks to be sent less for a while.
         * - 503 Service Unavailable: the server is down, or too busy, for now.
         * - 502 Bad Gateway and 504 Gateway Timeout: a gateway in front of the server (nginx, Caddy) answers for it.
         *   It could not reach the server, or got no answer from it in time.
         * - 520, 521, 522, 523 and 524: Cloudflare answers for the server. It got an empty or broken answer from it
         *   (520), was refused by it (521), could not connect to it in time (522), found no way to it (523), or got
         *   no answer from it in time (524).
         * - 530: Cloudflare answers for the server, and cannot reach it at all: the tunnel to it is down, for
         *   example.
         */
        val BUSY_ANSWERS = setOf(429, 502, 503, 504, 520, 521, 522, 523, 524, 530)
    }
}
