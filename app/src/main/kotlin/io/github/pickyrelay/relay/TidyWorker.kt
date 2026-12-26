package io.github.pickyrelay.relay

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Deletes what is past its days once a day ([Intake.tidy]): kept notifications go after the days the person chose, even
 * when nothing is ever sent (docs/구상.md §13-6). It needs no network and no other condition. It is booked when
 * something is kept ([schedule]), and stops itself once keeping is off and nothing is kept any more: the next thing
 * kept books it again ([Intake.stopTidyWhenIdle]).
 */
class TidyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val relay = Relay.get(applicationContext)
        relay.intake.tidy()
        if (relay.intake.stopTidyWhenIdle { WorkManager.getInstance(applicationContext).cancelUniqueWork(NAME) }) {
            L.i(TAG) { "nothing is kept: the daily tidy stops" }
        }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        L.w(TAG) { "tidy failed: ${e.javaClass.simpleName}" }
        Result.retry()
    }

    companion object {
        private const val TAG = "TidyWorker"
        internal const val NAME = "tidy"

        /**
         * Books the daily tidy; one already booked stays as it is. The first one runs a day later: the hand-in that
         * kept something tidies right away by itself.
         */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<TidyWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
