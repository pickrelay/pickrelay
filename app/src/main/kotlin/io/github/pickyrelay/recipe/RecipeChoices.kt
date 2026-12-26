package io.github.pickyrelay.recipe

import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Way

/**
 * New senders and apps a recipe in use would read, which the person has not answered yet (screens 16 and 17).
 *
 * @param sources one for each sender or app, in the order of the recipe
 */
class Pending(val use: RecipeUse, val recipe: LoadedRecipe, val sources: List<RecipeSource>)

/**
 * Putting recipes in use, changing them, and keeping them right when the recipe list changes (docs/구상.md §13-1 and
 * §4-1). Everything here turns settings into settings, and reads nothing else.
 *
 * The rule that matters most: **a recipe never reads more by itself.** What the person chose is noted sender by sender
 * and app by app ([RecipeUse.senders], [RecipeUse.apps]). A newer list that names another sender or app for a chosen
 * bank changes nothing until the person says yes ([pending], [answer]); one that names fewer is followed at once
 * ([settle]).
 *
 * `readsTexts` is false in the edition that never reads texts: there a recipe's senders do not exist.
 */
object RecipeChoices {
    /** How [RecipeUse.declined] and the screens name [source]. */
    fun key(source: RecipeSource): String = when (source) {
        is SmsSource -> RecipeUse.sender(source.from)
        is PushSource -> RecipeUse.app(source.app)
    }

    /** The senders and apps of [recipe] in the rows [rows] (null: every row), for [way]. */
    fun offered(recipe: Recipe, rows: Set<String>?, way: Way, readsTexts: Boolean): List<RecipeSource> {
        fun inRows(source: RecipeSource): Boolean = rows == null || source.institution == null || source.institution in rows
        val texts = if (readsTexts && way != Way.APPS) recipe.sources.sms.filter(::inRows) else emptyList()
        val apps = if (way != Way.TEXTS) recipe.sources.push.filter(::inRows) else emptyList()
        return texts + apps
    }

    /** The ways [recipe] can be read: only one when it has only senders or only apps, or the edition reads no texts. */
    fun ways(recipe: Recipe, readsTexts: Boolean): List<Way> {
        val texts = readsTexts && recipe.sources.sms.isNotEmpty()
        val apps = recipe.sources.push.isNotEmpty()
        return when {
            texts && apps -> listOf(Way.BOTH, Way.TEXTS, Way.APPS)
            texts -> listOf(Way.TEXTS)
            else -> listOf(Way.APPS)
        }
    }

    /** Whether the person reads [source] with [use] already. */
    fun reads(use: RecipeUse, source: RecipeSource): Boolean = when (source) {
        is SmsSource -> Senders.inList(source.from, use.senders)
        is PushSource -> source.app in use.apps
    }

    /**
     * The person's choice for a recipe with rows (banks): which rows, and which way.
     *
     * Every sender and app the choice newly brings is read: the person just chose its bank, or to read that kind of
     * alert. One that was offered before stays as the person left it: read, said no to, or still to be answered
     * ([pending]). Saving the settings again is no answer to a question the person has not seen.
     *
     * @param before the recipe as it was in use; null when it is new
     * @param rows the chosen rows; null for all of them
     */
    fun choose(
        recipe: Recipe,
        before: RecipeUse?,
        rows: Set<String>?,
        way: Way,
        details: Boolean,
        original: Boolean,
        once: Boolean,
        readsTexts: Boolean,
    ): RecipeUse {
        require(details || original) { "one of the two is always sent" }
        val now = offered(recipe, rows, way, readsTexts)
        val was = before?.let { old -> offered(recipe, old.rows, old.way, readsTexts).mapTo(HashSet(), ::key) }.orEmpty()
        val declined = before?.declined.orEmpty()
        val senders = LinkedHashSet<String>()
        val apps = LinkedHashSet<String>()
        for (source in now) {
            val key = key(source)
            val read = when {
                key in declined -> false
                key !in was -> true
                else -> before != null && reads(before, source)
            }
            if (!read) continue
            when (source) {
                is SmsSource -> if (!Senders.inList(source.from, senders)) senders += source.from
                is PushSource -> apps += source.app
            }
        }
        return RecipeUse(
            id = recipe.id, rows = rows, way = way, senders = senders, apps = apps,
            // What the person said no to is remembered only while its row is chosen.
            declined = declined intersect now.mapTo(HashSet(), ::key),
            details = details, original = original, once = once,
        )
    }

    /**
     * The person's choice for a recipe without rows: its senders and apps ticked one by one ([picked] holds their
     * [key]s).
     */
    fun chooseSources(recipe: Recipe, before: RecipeUse?, picked: Set<String>, readsTexts: Boolean): RecipeUse {
        val senders = LinkedHashSet<String>()
        if (readsTexts) for (source in recipe.sources.sms) if (key(source) in picked && !Senders.inList(source.from, senders)) senders += source.from
        val apps = recipe.sources.push.filter { key(it) in picked }.mapTo(LinkedHashSet()) { it.app }
        val way = ways(recipe, readsTexts).first()
        return (before ?: RecipeUse(id = recipe.id)).copy(rows = null, way = way, senders = senders, apps = apps, declined = emptySet())
    }

    /**
     * [settings] with [use] in use: new at the end of the list, or in the place of the same recipe.
     *
     * What the recipe reads is taken off the lists of the ones left out: the person just chose it. Texts or app
     * notifications that are off stay off unless [textsOn] or [appsOn] says to turn them on as "only chosen"; the
     * screens ask before they pass true (docs/구상.md §13-1).
     */
    fun put(settings: Settings, use: RecipeUse, textsOn: Boolean = false, appsOn: Boolean = false): Settings {
        val recipes = if (settings.recipes.any { it.id == use.id }) {
            settings.recipes.map { if (it.id == use.id) use else it }
        } else {
            settings.recipes + use
        }
        var texts = settings.texts
        if (use.senders.isNotEmpty()) {
            texts = texts.copy(
                mode = if (texts.mode == Mode.OFF && textsOn) Mode.PICKED else texts.mode,
                skipped = texts.skipped.filterNotTo(LinkedHashSet()) { Senders.inList(it, use.senders) },
            )
        }
        var apps = settings.apps
        if (use.apps.isNotEmpty()) {
            apps = apps.copy(mode = if (apps.mode == Mode.OFF && appsOn) Mode.PICKED else apps.mode, skipped = apps.skipped - use.apps)
        }
        // Kinds once chosen for a sender that nothing reads any more are forgotten before the recipe reads it: they are
        // not what the person chooses now. Afterwards, a sender the recipe read before and reads no more takes along
        // the kinds chosen for it.
        val clean = tidyKinds(settings.copy(texts = texts))
        return tidyKinds(clean.copy(recipes = recipes, apps = apps))
    }

    /** [settings] without the recipe [id]: only what the recipe brought goes; what was chosen by hand stays. */
    fun remove(settings: Settings, id: String): Settings {
        val recipes = settings.recipes.filterNot { it.id == id }
        return if (recipes.size == settings.recipes.size) settings else tidyTitles(settings.copy(recipes = recipes), settings.recipes)
    }

    /**
     * "No title chosen yet" of an app ([Settings.onlyTitles] with an empty list) is how a messenger waits for its chats
     * to be chosen. It goes with the last recipe that read the app: left behind, it would keep everything of the app
     * back when the person later chooses the app by hand. Titles the person did choose stay.
     *
     * @param before the recipes that were in use
     */
    private fun tidyTitles(settings: Settings, before: List<RecipeUse>): Settings {
        val left = before.flatMapTo(HashSet()) { it.apps }.filter { app -> settings.recipes.none { app in it.apps } }
        val titles = settings.onlyTitles.filterNot { (app, chosen) -> chosen.isEmpty() && app in left }
        return tidyKinds(if (titles.size == settings.onlyTitles.size) settings else settings.copy(onlyTitles = titles))
    }

    /**
     * The kinds chosen for a sender ([Settings.onlyKinds], screen 14) are kept only while the sender is chosen: by hand,
     * or by a recipe that reads it. They go with the last recipe that read the sender. Left behind, they would come
     * back unasked when a recipe reads that sender later, and send other kinds than that recipe looks for.
     *
     * Only with texts set to "only chosen": with "all" every sender is read, and while texts are off nothing tells
     * which senders will be read when they are turned on again.
     */
    fun tidyKinds(settings: Settings): Settings {
        if (settings.onlyKinds.isEmpty() || settings.texts.mode != Mode.PICKED) return settings
        val kinds = settings.onlyKinds.filterKeys { sender ->
            Senders.inList(sender, settings.texts.picked) || settings.recipes.any { Senders.inList(sender, it.senders) }
        }
        return if (kinds.size == settings.onlyKinds.size) settings else settings.copy(onlyKinds = kinds)
    }

    /**
     * [settings] made to fit the recipes of [book], after the list changed and when the app starts.
     *
     * A sender, an app or a row that the recipe no longer has is read no more, and a recipe that is no longer on the
     * list is no longer in use. Nothing is ever added here.
     */
    fun settle(settings: Settings, book: Book, readsTexts: Boolean): Settings {
        val recipes = settings.recipes.mapNotNull { use ->
            val recipe = book[use.id]?.recipe ?: return@mapNotNull null
            val rows = if (recipe.institutions.isEmpty()) null else use.rows?.intersect(recipe.institutions.mapTo(HashSet()) { it.id })
            val now = offered(recipe, rows, use.way, readsTexts)
            val settled = use.copy(
                rows = rows,
                senders = use.senders.filterTo(LinkedHashSet()) { sender -> now.any { it is SmsSource && Senders.same(it.from, sender) } },
                apps = use.apps.filterTo(LinkedHashSet()) { app -> now.any { it is PushSource && it.app == app } },
                declined = use.declined intersect now.mapTo(HashSet(), ::key),
            )
            if (settled == use) use else settled
        }
        return if (recipes == settings.recipes) tidyKinds(settings) else tidyTitles(settings.copy(recipes = recipes), settings.recipes)
    }

    /**
     * What the recipes in use would newly read, and the person has not answered: senders and apps of the chosen rows
     * that are neither read nor said no to. A recipe without rows asks nothing: its senders and apps are ticked one by
     * one where it is set up. Nothing is asked for texts or app notifications that are off.
     */
    fun pending(settings: Settings, book: Book, readsTexts: Boolean): List<Pending> = settings.recipes.mapNotNull { use ->
        val recipe = book[use.id] ?: return@mapNotNull null
        if (recipe.recipe.institutions.isEmpty()) return@mapNotNull null
        val new = offered(recipe.recipe, use.rows, use.way, readsTexts)
            .filter { source ->
                when (source) {
                    is SmsSource -> settings.texts.mode != Mode.OFF
                    is PushSource -> settings.apps.mode != Mode.OFF
                }
            }
            .filter { key(it) !in use.declined && !reads(use, it) }
            .distinctBy(::key)
        if (new.isEmpty()) null else Pending(use, recipe, new)
    }

    /**
     * The person's answer to [Pending]: of the [asked] senders and apps (their [key]s), the ones in [yes] are read from
     * now on, the others are not, and none of them is asked about again.
     */
    fun answer(settings: Settings, id: String, asked: Set<String>, yes: Set<String>): Settings {
        val use = settings.recipes.firstOrNull { it.id == id } ?: return settings
        val on = asked intersect yes
        val senders = LinkedHashSet(use.senders)
        for (sender in on.mapNotNull(RecipeUse::senderOf)) if (!Senders.inList(sender, senders)) senders += sender
        val answered = use.copy(
            senders = senders,
            apps = use.apps + on.mapNotNull(RecipeUse::appOf),
            declined = use.declined + (asked - on),
        )
        return put(settings, answered)
    }
}
