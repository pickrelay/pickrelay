package io.github.pickyrelay.sms

import android.content.Context
import android.provider.Telephony
import androidx.annotation.VisibleForTesting
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.work.expeditedOnS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Looks for new texts ([TextSync]), woken three ways:
 *  1. right away: by [SmsReceiver] when a text comes, and when watching starts ([enqueueNow], [schedule]);
 *  2. when the phone's message store changes (a content URI trigger): the run woken this way books the next watch as
 *     it ends;
 *  3. every 15 minutes, to catch up when the phone held 1 and 2 back to save battery, and to find the permission back
 *     when it was granted again in the phone's settings (see [cancel]).
 * However they overlap, one look runs at a time (a lock). Reading stays on the phone, so no network is needed:
 * [io.github.pickyrelay.relay.Intake] wakes the sender for what goes on the list to send.
 */
class TextSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val source = inputData.getString(KEY_SOURCE)
        // A run woken by a store change used its watch up: it books a new one as it ends, replacing itself (it is still
        // the running watch). A run woken another way leaves the waiting watch alone: replacing it would drop a change
        // the watch already saw, such as the one of a text that just came.
        val fromContent = source == SOURCE_CONTENT || triggeredContentUris.isNotEmpty() || triggeredContentAuthorities.isNotEmpty()
        var watching = true
        return try {
            LOCK.withLock { watching = looks(sync(applicationContext), afterReceive = source == SOURCE_RECEIVER) }
            Result.success()
        } catch (e: CancellationException) {
            // Not a failure, and the next look starts from the saved place. No watch is booked from here: cancel() or
            // stop() ended the watching (booking one would bring it back), a newer wake-up that replaced this run books
            // it as it ends, and a run Android stopped is run again by WorkManager later.
            watching = false
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "look failed attempt=$runAttemptCount ${e.javaClass.simpleName}" }
            // The watch booked as this run ends replaces this run, and its retry with it: a look right away takes the
            // retry over, with tries and back-off of its own. The watch is still booked.
            if (fromContent) {
                runCatching { enqueueNow(applicationContext) }
                    .onFailure { L.w(TAG) { "could not book the look again: ${it.javaClass.simpleName}" } }
            }
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        } finally {
            if (watching) watch(applicationContext, replace = fromContent)
        }
    }

    /**
     * Looks, and looks again while a text may still be being written ([SyncWait]). A look that reached a limit is
     * followed right away by another. False when texts are off or cannot be read: then there is nothing to watch.
     */
    private suspend fun looks(sync: TextSync, afterReceive: Boolean): Boolean {
        var foundAny = false
        var round = 0
        var catchUps = 0
        while (true) {
            val r = sync.once()
            if (!r.looked) return false
            foundAny = foundAny || r.sawChosen
            if (r.more && catchUps < MAX_CATCH_UPS) {
                catchUps++
                continue
            }
            if (!SyncWait.shouldRecheck(round, afterReceive, foundAny, r.waitingFresh)) return true
            delay(SyncWait.STEP_MS)
            round++
        }
    }

    companion object {
        private const val TAG = "TextSyncWorker"
        internal const val WATCH = "text-watch"
        internal const val NOW = "text-now"
        internal const val PERIODIC = "text-periodic"

        private const val KEY_SOURCE = "source"
        private const val SOURCE_CONTENT = "content"
        private const val SOURCE_RECEIVER = "receiver"

        private const val MAX_ATTEMPTS = 5

        /** Looks one right after another when a limit was reached: about 10,000 texts in one wake-up, then the next. */
        private const val MAX_CATCH_UPS = 50

        private const val POSITION_FILE = "text-read.json"

        /** One look at a time, however it was woken; forgetting the place waits for it too. */
        private val LOCK = Mutex()

        @Volatile
        private var positionFile: JsonFile<TextPosition>? = null

        /**
         * Starts watching (texts are on and can be read): a look right away, which also catches up on what came while
         * nothing watched; a look at every change of the message store; and one every 15 minutes. Calling it again
         * changes nothing that is already booked.
         */
        fun schedule(context: Context) {
            watch(context, replace = false)
            everyQuarterHour(context)
            enqueueNow(context)
        }

        /**
         * Texts are on, but the permission is missing: stops watching the store and keeps the place, so what comes
         * meanwhile is read later. The look every 15 minutes stays, and is booked if it was not. A permission granted
         * again in the phone's settings gives the app no call, and nothing else may run a look for a long time: that
         * look finds the permission back within 15 minutes, reads what came, and books the watch again. Without the
         * permission it reads nothing (only the settings and the permission check).
         */
        fun cancel(context: Context) {
            val works = WorkManager.getInstance(context)
            for (name in listOf(WATCH, NOW)) works.cancelUniqueWork(name)
            everyQuarterHour(context)
        }

        /**
         * Texts were turned off: stops every look and forgets the place, so turning them on starts from the newest
         * text. The place is forgotten without reading it first ([JsonFile.reset]), so this works also while its file
         * cannot be read just now: a place that stayed would send what came while texts were off. The look every 15
         * minutes is stopped only once the place is forgotten: if the file cannot be written now, that look finds texts
         * off and forgets the place itself.
         */
        suspend fun stop(context: Context) {
            val works = WorkManager.getInstance(context)
            for (name in listOf(WATCH, NOW)) works.cancelUniqueWork(name)
            LOCK.withLock { position(context.applicationContext).reset() }
            works.cancelUniqueWork(PERIODIC)
        }

        /**
         * A look right away. [afterReceive]: woken for a text that may be from a chosen sender, so the look waits a
         * little for the messaging app to write it ([SyncWait]); it replaces a look already booked or running, so a
         * quick run of texts is read in one go. Otherwise a look is added only when none is booked or running, so a
         * look that waits for a chosen sender's text is not cut short.
         */
        fun enqueueNow(context: Context, afterReceive: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<TextSyncWorker>()
                .expeditedOnS()
                .apply { if (afterReceive) setInputData(Data.Builder().putString(KEY_SOURCE, SOURCE_RECEIVER).build()) }
                .build()
            val policy = if (afterReceive) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, policy, request)
        }

        /** The look every 15 minutes; one already booked stays as it is. */
        private fun everyQuarterHour(context: Context) {
            val periodic = PeriodicWorkRequestBuilder<TextSyncWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic)
        }

        /** Watches the message store; [replace] only from the run that this watch woke (see [doWork]). */
        private fun watch(context: Context, replace: Boolean) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(Telephony.Sms.CONTENT_URI, true)
                .addContentUriTrigger(Telephony.Mms.CONTENT_URI, true)
                .setTriggerContentUpdateDelay(0, TimeUnit.MILLISECONDS)
                .setTriggerContentMaxDelay(5, TimeUnit.SECONDS)
                .build()
            val request = OneTimeWorkRequestBuilder<TextSyncWorker>()
                .setConstraints(constraints)
                .setInputData(Data.Builder().putString(KEY_SOURCE, SOURCE_CONTENT).build())
                .build()
            val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(WATCH, policy, request)
        }

        private fun sync(context: Context): TextSync {
            val app = context.applicationContext
            return TextSync(
                store = AndroidSmsStore(app),
                intake = Relay.get(app).intake,
                position = position(app),
                canRead = { EditionParts.canReadTexts(app) },
            )
        }

        /** The one place file of the process: a [JsonFile] keeps its value in memory, so a second one would go stale. */
        /** Tests only: forgets the place file made for an earlier test's app. */
        @VisibleForTesting
        internal fun forgetForTests() = synchronized(this) { positionFile = null }

        private fun position(context: Context): JsonFile<TextPosition> = positionFile ?: synchronized(this) {
            positionFile ?: JsonFile(File(context.noBackupFilesDir, POSITION_FILE), TextPosition.serializer()) { TextPosition() }
                .also { positionFile = it }
        }
    }
}
