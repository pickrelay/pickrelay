package io.github.pickyrelay.update

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.RecipeBook
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.recipe.Release
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The direct edition's [Updates].
 *
 * What it keeps on the phone (the preferences `update`): when a list signed by the maintainer last came, and what the
 * last list the person asked for said about this app, with that list's number. The second is needed because a list
 * the person asked for is not always taken into use: with "update recipes automatically" turned off the app goes on
 * with the list it has, and still tells of the version the person just looked for. None of it tells about the person,
 * and none of it leaves the phone. Like the downloaded list itself, it stays when everything else is deleted.
 *
 * @param own the version code of this app
 */
class DirectUpdates internal constructor(
    context: Context,
    private val relay: () -> Relay,
    private val installer: () -> String?,
    private val own: Int = BuildConfig.VERSION_CODE,
    private val clock: () -> Long = System::currentTimeMillis,
) : Updates {
    constructor(context: Context) : this(context, { Relay.get(context.applicationContext) }, { installerOf(context.applicationContext) })

    private val app = context.applicationContext
    private val store = app.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    override val place: UpdatePlace? by lazy { placeOf(installer(), app.packageName, relay().aboutLinks) }

    override val checks: Boolean get() = relay().listSource.downloads

    override val changes: StateFlow<Int> get() = changed

    override fun news(book: Book): UpdateNews {
        val asked = asked()
        // What the newer of the two lists says: a version the maintainer took back is no longer told of.
        val told = if (asked != null && asked.list > book.version) asked.release else book.releases[app.packageName]
        return UpdateNews(told?.takeIf { it.code > own }, checkedAt())
    }

    override suspend fun checkNow(): Boolean {
        val relay = relay()
        val source = relay.listSource
        val url = source.url
        if (url == null || !source.downloads) return false
        // Off the screen's thread: the download, and the check of the signature over the whole file.
        val (file, list) = withContext(Dispatchers.IO) {
            val file = relay.listFetch.get(url) ?: return@withContext null
            relay.recipes.peek(file)?.let { file to it }
        } ?: return false
        remember(list.version, list.releases[app.packageName])
        // The same file the daily download would have brought: it is taken into use only while the person lets
        // recipes be updated by themselves ("uses only the list you have now" otherwise).
        if (relay.settings.read().listAuto && relay.recipes.take(file) == RecipeBook.Taken.NEW) relay.settleRecipes()
        return true
    }

    private fun checkedAt(): Long? = store.getLong(KEY_CHECKED, 0L).takeIf { it > 0 }

    /** What the last list the person asked for said about this app, and the number of that list. */
    private class Asked(val list: Int, val release: Release?)

    private fun asked(): Asked? {
        val list = store.getInt(KEY_LIST, 0).takeIf { it >= 1 } ?: return null
        val version = store.getString(KEY_VERSION, null)
        val code = store.getInt(KEY_CODE, 0)
        if (version == null || code < 1) return Asked(list, null)
        val notes = try {
            (Recipes.json.parseToJsonElement(store.getString(KEY_NOTES, null) ?: "{}") as? JsonObject).orEmpty()
                .mapNotNull { (language, line) -> (line as? JsonPrimitive)?.takeIf { it.isString }?.let { language to it.content } }.toMap()
        } catch (e: IllegalArgumentException) {
            emptyMap()
        }
        return Asked(list, Release(version, code, notes))
    }

    /** A list signed by the maintainer came just now; an older one than was asked for before tells nothing new. */
    private fun remember(list: Int, release: Release?) {
        val before = store.getInt(KEY_LIST, 0)
        store.edit {
            putLong(KEY_CHECKED, clock())
            if (list >= before) {
                putInt(KEY_LIST, list)
                if (release == null) {
                    remove(KEY_VERSION).remove(KEY_CODE).remove(KEY_NOTES)
                } else {
                    putString(KEY_VERSION, release.version)
                    putInt(KEY_CODE, release.code)
                    putString(KEY_NOTES, JsonObject(release.notes.mapValues { JsonPrimitive(it.value) }).toString())
                }
            }
        }
        changed.update { it + 1 }
    }

    companion object {
        private const val STORE = "update"
        private const val KEY_CHECKED = "checked_at"
        private const val KEY_LIST = "list"
        private const val KEY_VERSION = "version"
        private const val KEY_CODE = "code"
        private const val KEY_NOTES = "notes"

        /** The F-Droid app, its basic edition and the part of it that installs without asking. */
        private val FDROID = setOf("org.fdroid.fdroid", "org.fdroid.basic", "org.fdroid.fdroid.privileged")

        private val changed = MutableStateFlow(0)

        /**
         * The daily download brought a list signed by the maintainer (recipe/ListWorker): that counts as a look for
         * a new version too, since the list in use now says what the newest one is.
         */
        fun listCame(context: Context, at: Long) {
            context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit { putLong(KEY_CHECKED, at) }
            changed.update { it + 1 }
        }

        /**
         * Where a new version is fetched from (design §55). A copy installed by F-Droid gets it from F-Droid: the
         * page of this very app there, made from the app's own id. Every other copy gets it from the place the brand
         * names. No address ever comes from a downloaded file.
         */
        internal fun placeOf(installer: String?, appId: String, links: AboutLinks): UpdatePlace? {
            if (installer in FDROID) return UpdatePlace("F-Droid", "https://f-droid.org/packages/$appId/")
            return links.updatesUrl?.let { UpdatePlace(AboutLinks.nameOf(it), it.toString()) }
        }

        /** The app that installed this one, as Android tells it; null when it tells none. */
        private fun installerOf(context: Context): String? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        } catch (e: Exception) {
            null
        }
    }
}
