package io.github.pickyrelay.send

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pickyrelay.alive.Beat
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.work.expeditedOnS
import io.github.pickyrelay.work.sendingNetwork
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Runs a round of [SendEngine], then books the next one for when the first waiting item is due. A round that fails
 * (a full disk, for example) is tried again in a minute, as when the key store cannot be used, and never with
 * WorkManager's own retry: its wait grows to hours, and a round booked to send now would wait behind it.
 */
class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val relay = Relay.get(applicationContext)
        return try {
            val end = relay.sender.round()
            // Tidy before the next round is booked: booking replaces the booked round, which is this worker itself when
            // it is that round, and so cancels it. A worker cancelled here books nothing: a newer round was booked
            // meanwhile, or this one runs again later.
            try {
                relay.intake.tidy()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "tidy failed: ${e.javaClass.simpleName}" }
            }
            val next = end.nextAt
            if (next == null) {
                // Nothing to try again: nothing waits, or nothing can go until the person changes something (sending
                // paused, no server, the key to enter again). No wake-ups for nothing: a new alert, a new network or
                // the person's change wakes the sender again.
                Beat.cancel(applicationContext)
            } else {
                later(applicationContext, next - System.currentTimeMillis())
                // Also after a force stop, which clears alarms while WorkManager keeps its own jobs.
                Beat.arm(applicationContext)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // What waits stays on the list, and is tried again in a minute.
            L.w(TAG) { "round failed: ${e.javaClass.simpleName}" }
            later(applicationContext, FAILED_RETRY_MS)
            Beat.arm(applicationContext)
            Result.success()
        }
    }

    companion object {
        private const val TAG = "SendWorker"

        /** A round that failed: the next one in a minute. */
        private const val FAILED_RETRY_MS = 60_000L
        internal const val NOW = "send-now"

        /** [NOW] for a server inside the home, which has its own line of rounds ([enqueueNow]). */
        internal const val NOW_HOME = "send-now-home"
        internal const val LATER = "send-later"

        /** Sends now, or as soon as the phone is online. A round already running is followed by another one. */
        fun enqueueNow(context: Context) {
            enqueueNow(context, homeServer(context))
        }

        /**
         * [enqueueNow], for a server inside the home or not ([sendingNetwork]). Each kind has its own line of rounds,
         * so a round for a server inside the home never waits behind one booked for a server on the internet, which
         * waits for the internet: booked before another server was saved, or before the settings were first read.
         */
        internal fun enqueueNow(context: Context, home: Boolean) {
            val request = OneTimeWorkRequestBuilder<SendWorker>()
                .setConstraints(sendingNetwork(home))
                .expeditedOnS()
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(if (home) NOW_HOME else NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** Books a round after [delayMs], replacing the one booked before. */
        fun later(context: Context, delayMs: Long) {
            later(context, delayMs, homeServer(context))
        }

        /** [later], for a server inside the home or not ([sendingNetwork]). */
        internal fun later(context: Context, delayMs: Long, home: Boolean) {
            val request = OneTimeWorkRequestBuilder<SendWorker>()
                .setConstraints(sendingNetwork(home))
                .setInitialDelay(delayMs.coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(LATER, ExistingWorkPolicy.REPLACE, request)
        }

        /**
         * Whether the saved server is inside the home (design §36): then a Wi-Fi without internet will do. Before the
         * settings were first read this is not known, and the rule for a server on the internet stays.
         */
        private fun homeServer(context: Context): Boolean =
            Relay.get(context).settings.value?.destination?.url?.let(Hosts::hostOf)?.let(Hosts::isHome) == true
    }
}
