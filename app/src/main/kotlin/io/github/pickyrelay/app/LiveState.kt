package io.github.pickyrelay.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.pickyrelay.core.L
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.give.GivenList
import io.github.pickyrelay.notify.AppNames
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.name
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.ui.kit.currentLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * The real app as the state of a screen. Each of these is read again by itself when what it shows changes, so a
 * screen only says what it needs.
 */

/** What the person chose; null for the moment before it was read. */
@Composable
fun Live.settingsNow(): Settings? = produceState(relay.settings.value, this) { settings.collect { value = it } }.value

/** The recipes the app can use right now (recipe/RecipeBook), and every newer list; null for the moment before they were read. */
@Composable
fun Live.bookNow(): Book? = produceState(relay.recipes.book.value, this) {
    try {
        value = relay.recipes.read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        L.w("Live") { "the recipes were not read: ${e.javaClass.simpleName}" }
    }
    relay.recipes.book.collect { if (it != null) value = it }
}.value

/**
 * The newer version of the app to tell the person of (update/Updates), as people read it ("1.1.0"); null when none is
 * known. Always null in the Play edition, and in a build that names no place to get a version from.
 */
@Composable
fun Live.newerVersionNow(): String? {
    val context = LocalContext.current
    val updates = remember(context) { EditionParts.updates(context) }
    val book = bookNow()
    if (updates == null || updates.place == null || book == null) return null
    // Read again when a list came.
    val came by updates.changes.collectAsState()
    return remember(updates, book, came) { updates.news(book).newer?.version }
}

/** What the person contributed ("my contributions"); null for the moment before it was read. */
@Composable
fun Live.givenNow(): GivenList? = produceState(relay.given.value, this) { given.collect { value = it } }.value

/** How sending went lately; null for the moment before it was read. */
@Composable
fun Live.statusNow(): SendStatus? = produceState(relay.status.value, this) { status.collect { value = it } }.value

/**
 * Turns the package name of an app into the name to show (notify/AppNames): what the phone tells, else what a
 * notification of the app told, else the name a recipe gives the app, else the package name.
 */
@Composable
fun Live.appNamer(): (String) -> String {
    val context = LocalContext.current
    val learned = produceState(relay.names.value?.names.orEmpty(), this) { names.collect { value = it.names } }.value
    val book = bookNow()
    val locale = currentLocale
    return remember(context, learned, book, locale) {
        val byRecipe = HashMap<String, String>()
        for (recipe in book?.recipes.orEmpty()) for (source in recipe.recipe.sources.push) byRecipe.getOrPut(source.app) { source.name(locale) }
        val known = byRecipe + learned
        // Asked once for each app while the screen shows: the phone is not asked again for every line of a list.
        val shown = HashMap<String, String>()
        return@remember { pkg: String -> shown.getOrPut(pkg) { AppNames.show(context, pkg, known) } }
    }
}

/**
 * Something read from the database ([read] runs off the main thread), and read again a moment after the database
 * changed. Null until it was read the first time; when it cannot be read just now, what was read before stays.
 *
 * @param keys read again at once when one of these changes
 */
@Composable
fun <T : Any> Live.fromDb(vararg keys: Any?, read: (RelayDb) -> T): T? = produceState<T?>(null, this, *keys) {
    var first = true
    relay.db.changes.collectLatest {
        // Many changes in a row (a look that takes ten notifications) are read once.
        if (!first) delay(DB_SETTLE_MS)
        first = false
        this@fromDb.read(read)?.let { value = it }
    }
}.value

private const val DB_SETTLE_MS = 150L

/** Counts up each time the screen comes back to the front: what the person may have changed elsewhere is read again. */
@Composable
fun rememberResumes(): Int {
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    return resumes
}

/**
 * What Android lets the app do right now (permission/Permissions), and what the app remembers of the two reading
 * permissions (permission/AccessLog).
 *
 * @param texts texts can be read (never in the Play edition)
 * @param apps app notifications can be read
 * @param battery the app is left out of battery saving
 * @param quiet the quiet notification can show
 * @param seen whether each reading permission was ever on, and when it was found turned off
 */
data class Allowed(val texts: Boolean, val apps: Boolean, val battery: Boolean, val quiet: Boolean, val seen: AccessLog.Seen) {
    companion object {
        fun now(context: Context): Allowed = Allowed(
            texts = Permissions.canReadTexts(context),
            apps = Permissions.canReadApps(context),
            battery = Permissions.batteryExempt(context),
            quiet = Permissions.quietShows(context),
            seen = AccessLog.look(context),
        )
    }
}

/**
 * What Android lets the app do, read again each time the screen comes back to the front: from Android's own
 * question, or from the phone's settings, where the person can change it at any time. When reading was allowed or
 * taken away, the parts that read are told ([Live.permissionsChanged]); null on a stage, where nothing reads.
 */
@Composable
fun rememberAllowed(live: Live?): Allowed {
    val context = LocalContext.current
    val resumes = rememberResumes()
    val allowed = remember(context, resumes) { Allowed.now(context) }
    if (live != null) {
        LaunchedEffect(allowed.texts, allowed.apps, allowed.quiet) { live.permissionsChanged() }
    }
    return allowed
}

/**
 * What must be allowed for what the person chose, and what is still missing.
 *
 * @param texts texts are read (never in the Play edition)
 * @param apps app notifications are read: some are sent, or they are kept on the phone
 */
data class Needs(val texts: Boolean, val apps: Boolean) {
    fun missingTexts(allowed: Allowed): Boolean = texts && !allowed.texts
    fun missingApps(allowed: Allowed): Boolean = apps && !allowed.apps

    companion object {
        fun of(settings: Settings): Needs =
            Needs(texts = Edition.readsTexts && settings.texts.mode != Mode.OFF, apps = Chooser.readsApps(settings))
    }
}
