package io.github.pickyrelay.edition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.RecentSender
import io.github.pickyrelay.relay.RecentSenders
import io.github.pickyrelay.relay.SenderText
import io.github.pickyrelay.sms.AndroidSmsStore
import io.github.pickyrelay.sms.SenderTexts
import io.github.pickyrelay.sms.TextSyncWorker
import io.github.pickyrelay.update.DirectUpdates
import io.github.pickyrelay.update.Updates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What only one of the two apps does. This edition reads texts, and asks right away to lift the battery limit.
 * The Play edition has an object with the same name and the same functions in src/play.
 */
object EditionParts {
    /**
     * What this edition knows and does about newer versions of itself (update/Updates): it tells of one on the About
     * screen and says where to get it.
     */
    fun updates(context: Context): Updates? = DirectUpdates(context)

    /** The daily download brought a recipe list signed by the maintainer: it also says what the newest version is. */
    fun listCame(context: Context, at: Long) = DirectUpdates.listCame(context, at)

    /** The permissions texts need, to ask Android for: reading the message store, and being told of new SMS and MMS. */
    val textPermissions: List<String> =
        listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One change at a time, so each one acts on the settings as they are when it runs and none undoes a later one. */
    private val oneAtATime = Mutex()
    private val following = AtomicBoolean(false)

    /**
     * Starts or stops watching for new texts, from the texts setting and the permissions as they are now: watching
     * while texts are not off and can be read, stopped otherwise. Turning texts off also forgets where reading got to,
     * so turning them on again starts from the newest text, never the inbox's history. A missing permission keeps the
     * place: what comes meanwhile is read once the permission is back. The look every 15 minutes stays booked meanwhile,
     * so a permission granted again in the phone's settings (which gives the app no call) is found within 15 minutes.
     *
     * Call it when the app starts, after the phone restarts, and after the text permissions are granted or taken away
     * (that is not a change of the settings). From the first call on, it follows every change of the texts setting in
     * this process by itself. It returns at once; the settings are read and the work is booked in the background.
     */
    fun watchTexts(context: Context) {
        val app = context.applicationContext
        follow(app)
        scope.launch { refresh(app) }
    }

    /** Matches the watch to the texts setting and the permissions as they are when it runs. */
    private suspend fun refresh(app: Context) {
        oneAtATime.withLock {
            try {
                val off = Relay.get(app).settings.read().texts.mode == Mode.OFF
                when {
                    off -> TextSyncWorker.stop(app)
                    !canReadTexts(app) -> TextSyncWorker.cancel(app)
                    else -> TextSyncWorker.schedule(app)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                L.w(TAG) { "could not change the text watch: ${e.javaClass.simpleName}" }
            }
        }
    }

    /**
     * From the first [watchTexts] on, texts turned on or off anywhere in the app (a screen, an imported settings file)
     * start or stop the watch at once. The place must be forgotten while texts are off: if they came back on before
     * the next look, the texts that came while they were off would be sent.
     *
     * The settings may not open at first (the phone's key store cannot be used just now): it tries again a while
     * later, waiting longer each time up to an hour, for as long as the app runs. The first value it gets matches the
     * watch to the settings, as the [watchTexts] that could not read them did not.
     */
    private fun follow(app: Context) {
        if (!following.compareAndSet(false, true)) return
        scope.launch {
            var wait = RETRY_FIRST_MS
            while (true) {
                try {
                    val settings = Relay.get(app).settings
                    settings.read() // the flow starts with the first read
                    settings.flow
                        .map { it.texts.mode == Mode.OFF }
                        .distinctUntilChanged()
                        .collect { refresh(app) }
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

    /** Whether texts can be read: reading the message store, and being told of new SMS and MMS. */
    fun canReadTexts(context: Context): Boolean =
        textPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /**
     * Where to lift the battery limit for this app: Android's own question while the limit is on (the same effect as
     * "unrestricted" on many phones), the phone's battery list once it is off. A phone may have neither screen, so
     * the caller opens it with a fallback.
     */
    @SuppressLint("BatteryLife")
    fun batteryIntent(context: Context): Intent {
        val exempt = context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
        return if (exempt) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))
        }
    }

    /**
     * The senders texts came from since [sinceMs], for the list to choose senders from: only who sent each text and
     * when, never its words. Empty while texts cannot be read. Asks the phone's message store: call it off the main
     * thread.
     */
    fun recentSenders(context: Context, sinceMs: Long): List<RecentSender> {
        val store = AndroidSmsStore(context.applicationContext)
        val texts = ArrayList<Pair<String, Long>>()
        for (head in store.smsHeadsSince(sinceMs, RECENT_SMS)) head.address?.let { texts += it to head.date }
        // A long text comes as an MMS; its sender is asked for one by one.
        for (head in store.mmsHeadsSince(sinceMs, RECENT_MMS)) store.mmsSender(head.id)?.let { texts += it to head.dateSec * 1000 }
        return RecentSenders.group(texts)
    }

    /**
     * The texts that came from [sender] since [sinceMs], the newest first, with their words: for the screen that lists
     * one sender's texts by kind (14), when the person opens that sender (sms/SenderTexts). Only the texts of this
     * sender are opened. Empty while texts cannot be read. Asks the phone's message store: call it off the main thread.
     */
    fun textsOf(context: Context, sender: String, sinceMs: Long): List<SenderText> =
        SenderTexts.of(AndroidSmsStore(context.applicationContext), sender, sinceMs)

    private const val TAG = "EditionParts"

    /** The most texts [recentSenders] looks at: the newest ones. */
    private const val RECENT_SMS = SenderTexts.SMS
    private const val RECENT_MMS = SenderTexts.MMS

    /** How long [follow] waits before it tries the settings again, the first time and at most. */
    private const val RETRY_FIRST_MS = 60_000L
    private const val RETRY_LAST_MS = 60L * 60 * 1000
}
