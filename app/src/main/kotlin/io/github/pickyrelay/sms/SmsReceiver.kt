package io.github.pickyrelay.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Notices a new text (SMS_RECEIVED) or MMS notice (WAP_PUSH_RECEIVED) and wakes [TextSyncWorker]. Only Android may send
 * these (BROADCAST_SMS, in the manifest). The words are never read here.
 *
 * It wakes a look whenever texts are not off: even a sender that was not chosen gets a line in the log (sender and
 * time only). The sender is read only to choose how the look runs. For a sender that may be chosen, or that cannot be
 * read, the look waits a few seconds, because the messaging app may write the text to the store a moment after this
 * broadcast ([SyncWait]). For another sender one quick look is enough; if its text is not written yet, the watch on the
 * message store lists it once it is.
 *
 * The broadcast is always finished within [RUN_MS], whatever the work does: anyone who can send a WAP push chooses the
 * bytes the sender is read from, and a broadcast left unfinished gets the app's process killed.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sms = when (intent.action) {
            Telephony.Sms.Intents.SMS_RECEIVED_ACTION -> true
            Telephony.Sms.Intents.WAP_PUSH_RECEIVED_ACTION -> false
            else -> return
        }
        val app = context.applicationContext
        // Reading the settings may touch the disk: it is done off the main thread, and Android keeps the app
        // running until finish().
        val pending = goAsync()
        scope.launch {
            finishWithin(
                RUN_MS,
                work = { wakeOrAnyway(app, intent, sms) },
                // Settings that cannot be read by then wake a look anyway, as for a chosen sender: the look reads them
                // again itself.
                late = { wakeAnyway(app) },
                finish = { pending?.finish() },
            )
        }
    }

    /** Wakes a look as the settings say ([wake]); when they cannot be read now, wakes one anyway. */
    private suspend fun wakeOrAnyway(app: Context, intent: Intent, sms: Boolean) {
        try {
            wake(app, intent, sms)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The settings could not be read now (the phone's key store, say): wake a look anyway, as when they are
            // slow. The look reads them itself and tries again later; a text is never left for the next round of the
            // watch because of this.
            L.w(TAG) { "could not read the settings: ${e.javaClass.simpleName}" }
            wakeAnyway(app)
        }
    }

    /** A look that waits a little for the text, as for a chosen sender ([SyncWait]). */
    private fun wakeAnyway(app: Context) {
        runCatching { TextSyncWorker.enqueueNow(app, afterReceive = true) }
            .onFailure { L.w(TAG) { "could not wake the text look: ${it.javaClass.simpleName}" } }
    }

    /** Wakes a look unless texts are off. */
    private suspend fun wake(app: Context, intent: Intent, sms: Boolean) {
        val settings = Relay.get(app).settings.read()
        if (settings.texts.mode == Mode.OFF) return
        val senders = if (sms) smsSenders(intent) else listOf(mmsSender(intent))
        TextSyncWorker.enqueueNow(app, afterReceive = mayBeChosen(settings, senders))
    }

    /** Whether the text may come from a chosen sender: also when its sender cannot be read. */
    private fun mayBeChosen(settings: Settings, senders: List<String?>): Boolean {
        val known = senders.mapNotNull { s -> s?.takeIf { it.isNotBlank() } }
        return known.isEmpty() || known.any { Chooser.textChosen(settings, it) }
    }

    /** The sender of each part of a new SMS (a long one comes in parts); null where it cannot be read. */
    private fun smsSenders(intent: Intent): List<String?> {
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull() ?: return emptyList()
        return parts.map { part -> runCatching { part?.originatingAddress }.getOrNull() }
    }

    /** The sender written in an MMS notice; null when the notice has a shape that is not known. */
    private fun mmsSender(intent: Intent): String? =
        MmsNotificationPdu.fromAddress(runCatching { intent.getByteArrayExtra("data") }.getOrNull())

    private companion object {
        const val TAG = "SmsReceiver"
        const val RUN_MS = 8_000L
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

/**
 * Runs [work] as a child that is only waited for, at most [limitMs]: when it takes longer it is cancelled and [late]
 * runs. [finish] always runs, at the latest about [limitMs] after the start, also when the work never gives its thread
 * back (the time limit of a receiver that went async). The call itself returns only once the work has ended.
 */
internal suspend fun finishWithin(limitMs: Long, work: suspend () -> Unit, late: () -> Unit, finish: () -> Unit) =
    coroutineScope {
        val job = launch { work() }
        try {
            if (withTimeoutOrNull(limitMs) { job.join() } == null) {
                job.cancel()
                late()
            }
        } finally {
            finish()
        }
    }
