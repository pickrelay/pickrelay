package io.github.pickrelay.app

import android.content.Context
import androidx.annotation.VisibleForTesting
import io.github.pickrelay.alive.Beat
import io.github.pickrelay.notify.AppNameList
import io.github.pickrelay.recipe.ListFetch
import io.github.pickrelay.recipe.ListSource
import io.github.pickrelay.recipe.RecipeBook
import io.github.pickrelay.recipe.RecipeChoices
import io.github.pickrelay.relay.Intake
import io.github.pickrelay.relay.Settings
import io.github.pickrelay.relay.TidyWorker
import io.github.pickrelay.security.KeystoreSecretBox
import io.github.pickrelay.security.SecretBox
import io.github.pickrelay.send.AndroidNetCheck
import io.github.pickrelay.send.ConnectionLog
import io.github.pickrelay.send.SendEngine
import io.github.pickrelay.send.SendStatus
import io.github.pickrelay.send.SendWorker
import io.github.pickrelay.send.Webhook
import io.github.pickrelay.store.JsonFile
import io.github.pickrelay.store.RelayDb
import java.io.File

/**
 * The parts that read, keep and send, made once for the whole app. What they store is in the folder Android never
 * backs up (with backups also turned off in the manifest), so "only on this phone" stays true (design §6).
 *
 * What tells about the person is wrapped by [box]: the words of texts and notifications, the senders and apps, the
 * settings (with the server's key and header values), how sending went (send-status.json) and the names of the apps
 * whose notifications were listed or kept (app-names.json). What is only looked up
 * is stored as a keyed digest: the keys of notifications, what a notification showed, where a text is in the phone,
 * and the app its kept notifications are found by. What stays readable, so it can be sorted and counted: the times,
 * kinds, results, attempts and ids in the database ([RelayDb]), and where reading got to (app-read.json,
 * text-read.json), which holds only ids and times. A downloaded recipe list (recipe-list.json) is the file everyone
 * downloads.
 */
class Relay private constructor(context: Context, val box: SecretBox, listSource: ListSource?, listFetch: ListFetch?) {
    private val dir: File = context.noBackupFilesDir

    val db = RelayDb(context, box, File(dir, RelayDb.NAME).path)
    val settings = JsonFile(File(dir, "settings.json"), Settings.serializer(), box) { Settings() }
    val status = JsonFile(File(dir, "send-status.json"), SendStatus.serializer(), box) { SendStatus() }

    /** The names of the apps whose notifications were listed or kept (notify/AppNames). */
    val names = JsonFile(File(dir, "app-names.json"), AppNameList.serializer(), box) { AppNameList() }

    /** Where this build gets newer recipe lists and whose signature they must carry (the brand's brand.json). */
    val listSource: ListSource by lazy { listSource ?: ListSource.of(context) }

    /** Downloads the list. Every request is counted for the screen that tells where the app connects. */
    val listFetch: ListFetch by lazy { listFetch ?: ListFetch(onCall = { ConnectionLog.count(context, ConnectionLog.Place.RECIPES) }) }

    /**
     * The recipes: those of the list built into the app, or of a newer one that was downloaded and is signed by the
     * maintainer. The downloaded file tells nothing about the person (everyone gets the same), so it is not wrapped.
     */
    val recipes: RecipeBook by lazy {
        RecipeBook(
            bundled = { context.assets.open(RecipeBook.ASSET).use { it.readBytes() } },
            file = File(dir, "recipe-list.json"),
            publicKeys = this.listSource.publicKeys,
        )
    }

    val intake = Intake(
        db, settings, box,
        // A new alert on the list: send now, and set the local wake-up that tries again while something waits.
        wake = { SendWorker.enqueueNow(context); Beat.arm(context) },
        // Kept notifications are deleted after the chosen days even when nothing is sent.
        kept = { TidyWorker.schedule(context) },
        recipes = { recipes.read() },
    )

    /**
     * Makes what the person chose fit the recipes the app has now ([RecipeChoices.settle]): after a newer list came,
     * and when the app starts (a new version of the app may bring a newer list). Nothing is ever added to what is read.
     */
    suspend fun settleRecipes() {
        val book = recipes.read()
        settings.update { RecipeChoices.settle(it, book, Edition.readsTexts) }
    }
    val sender: SendEngine by lazy {
        // Every request to the person's server is counted for the screen that tells where the app connects.
        val webhook = Webhook(Webhook.client(), onCall = { ConnectionLog.count(context, ConnectionLog.Place.SERVER) })
        SendEngine(db, settings, status, box, webhook, AndroidNetCheck(context))
    }

    companion object {
        @Volatile
        private var made: Relay? = null

        fun get(context: Context): Relay = made ?: synchronized(this) {
            made ?: context.applicationContext.let { app -> Relay(app, KeystoreSecretBox(app.noBackupFilesDir), null, null) }.also { made = it }
        }

        /**
         * Tests only: the parts for this test's app, with a [box] that works without the Android Keystore.
         *
         * Tests never download the real recipe list, whatever address the build names: unless a test gives its own
         * place ([listSource], with a [listFetch] that may ask its local server), there is none.
         */
        @VisibleForTesting
        internal fun forTests(
            context: Context, box: SecretBox, listSource: ListSource = ListSource.NONE, listFetch: ListFetch? = null,
        ): Relay = synchronized(this) {
            made?.db?.close()
            Relay(context.applicationContext, box, listSource, listFetch).also { made = it }
        }

        /** Tests only: forgets the parts made for an earlier test. */
        @VisibleForTesting
        internal fun forgetForTests() = synchronized(this) {
            made?.db?.close()
            made = null
        }
    }
}
