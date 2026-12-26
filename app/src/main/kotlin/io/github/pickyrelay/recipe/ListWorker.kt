package io.github.pickyrelay.recipe

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pickyrelay.alive.Alive
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.store.JsonFile
import io.github.pickyrelay.work.networkConnected
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads the recipe list once a day (contracts/list.md §6), while the person lets it ("update recipes
 * automatically" in the settings) and the build says where lists come from and whose signature they carry
 * ([ListSource]). It only downloads: nothing of the phone or of the person is sent.
 *
 * A day without an answer is not made up for. The next try is the next day, never WorkManager's own retry: once a day
 * is what the person was told.
 */
class ListWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            val app = applicationContext
            val relay = Relay.get(app)
            val end = round(relay.settings, relay.recipes, relay.listSource, relay.listFetch)
            L.i(TAG) { "the daily list: $end" }
            // The new list may read less than the one before: what the person chose is made to fit it at once.
            if (end == End.NEW) relay.settleRecipes()
            // A list signed by the maintainer came: the list in use now says what the newest version of the app is.
            if (end == End.NEW || end == End.NOT_NEWER) EditionParts.listCame(app, System.currentTimeMillis())
            // Booked although it should not be (the settings were changed while nothing followed them): it stops.
            if (end == End.OFF) WorkManager.getInstance(app).cancelUniqueWork(NAME)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "no list today: ${e.javaClass.simpleName}" }
        }
        return Result.success()
    }

    /** How a round ended. */
    enum class End {
        /** Nothing was asked for: the person turned it off, or this build downloads no lists. */
        OFF,

        /** No file came (no answer, or not a plain one). */
        NO_FILE,

        /** A newer list came and is in use. */
        NEW,

        /** The list that came is the one in use, or an older one. */
        NOT_NEWER,

        /** What came is not a list signed by the maintainer. Nothing of it is used. */
        REFUSED,
    }

    companion object {
        private const val TAG = "ListWorker"
        internal const val NAME = "recipe-list"
        private val following = AtomicBoolean(false)

        /** How long [follow] waits before it tries the settings again, the first time and at most. */
        private const val RETRY_FIRST_MS = 60_000L
        private const val RETRY_LAST_MS = 60L * 60 * 1000

        /**
         * One download: the file of [source] is asked for once, and taken into use when it is signed by the
         * maintainer and newer than the list in use ([RecipeBook.take]).
         */
        suspend fun round(settings: JsonFile<Settings>, book: RecipeBook, source: ListSource, fetch: ListFetch): End {
            val url = source.url
            // Asked right before connecting: the person may have turned it off after this was booked.
            if (url == null || !source.downloads || !settings.read().listAuto) return End.OFF
            val file = withContext(Dispatchers.IO) { fetch.get(url) } ?: return End.NO_FILE
            return when (book.take(file)) {
                RecipeBook.Taken.NEW -> End.NEW
                RecipeBook.Taken.NOT_NEWER -> End.NOT_NEWER
                RecipeBook.Taken.REFUSED -> End.REFUSED
            }
        }

        /**
         * Books the daily download, or cancels it: it is booked only while the person lets it ([auto]) and the build
         * downloads lists at all. One already booked stays as it is, so opening the app often asks no more often.
         * The first download comes as soon as the phone is online, the next ones a day apart.
         */
        fun match(context: Context, source: ListSource, auto: Boolean) {
            val work = WorkManager.getInstance(context)
            if (auto && source.downloads) {
                val request = PeriodicWorkRequestBuilder<ListWorker>(1, TimeUnit.DAYS).setConstraints(networkConnected()).build()
                work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } else {
                work.cancelUniqueWork(NAME)
            }
        }

        /**
         * Books or cancels the daily download to match the settings, and from then on follows every change of the
         * switch in this process by itself. It also makes the recipes in use fit the list the app has
         * ([Relay.settleRecipes]). Call it when the app starts. Safe to call often.
         */
        fun start(context: Context) {
            if (!following.compareAndSet(false, true)) return
            val app = context.applicationContext
            // A new version of the app may have brought a newer list, and a list taken just before the app was stopped
            // may not have been followed yet.
            Alive.scope.launch {
                try {
                    Relay.get(app).settleRecipes()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    L.w(TAG) { "the recipes in use were not checked: ${e.javaClass.simpleName}" }
                }
            }
            follow(app, Alive.scope) { Relay.get(app).listSource }
        }

        /**
         * The settings may not open at first (the phone's key store cannot be used just now): it tries again a while
         * later, waiting longer each time up to an hour, for as long as the app runs.
         */
        internal fun follow(app: Context, scope: CoroutineScope, source: () -> ListSource): Job = scope.launch {
            var wait = RETRY_FIRST_MS
            while (true) {
                try {
                    val settings = Relay.get(app).settings
                    settings.read() // the flow starts with the first read
                    settings.flow.map { it.listAuto }.distinctUntilChanged().collect { auto -> match(app, source(), auto) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    L.w(TAG) { "cannot follow the settings yet: ${e.javaClass.simpleName}" }
                }
                // Only a failure gets here: following the settings never ends by itself.
                delay(wait)
                wait = (wait * 2).coerceAtMost(RETRY_LAST_MS)
            }
        }
    }
}
