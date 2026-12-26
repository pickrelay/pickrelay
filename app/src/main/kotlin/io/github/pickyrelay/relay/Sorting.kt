package io.github.pickyrelay.relay

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.Channel
import io.github.pickyrelay.recipe.Incoming
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.PushSource
import io.github.pickyrelay.recipe.Reading
import io.github.pickyrelay.recipe.RecipeReader
import io.github.pickyrelay.recipe.RecipeSource
import io.github.pickyrelay.recipe.SmsSource

/** What becomes of one alert whose sender or app is chosen ([Chooser]), now that its words are open. */
sealed interface Sorted {
    /** It goes as it arrived, with no recipe: the person chose the sender or app by hand, or sends everything. */
    data object ByHand : Sorted

    /**
     * A recipe in use reads it.
     *
     * @param details what a rule took out of it; null when the recipe passes it on as it is, or no rule could read it
     */
    class ByRecipe(val use: RecipeUse, val recipe: LoadedRecipe, val details: Reading.Details?) : Sorted

    /** The sender or app is chosen, but not this kind of alert: it is not sent ([Skip.NOT_KIND]). */
    data object NotKind : Sorted
}

/**
 * Decides what an alert of a chosen sender or app is sent as (docs/구상.md §13-1).
 *
 * - A recipe in use that reads it wins: the event names the recipe and carries what its rule took out. Of several
 *   recipes, the first one whose rule reads the details; else the first that passes it on.
 * - What no recipe reads goes as it arrived when the person chose the sender or app by hand, or sends everything. A
 *   recipe's filter is never a limit of the app.
 * - What only a recipe brought, and the recipe does not want (an ad from the bank's number), is not sent.
 *
 * An app the person sends only some titles of (screen 9) is asked first: another title is not sent, whoever chose
 * the app. So is a sender the person sends only some kinds of texts of (screen 14, [TextKinds]): another kind is not
 * sent, and a kind that is switched on goes also when no recipe wants it.
 */
object Sorting {
    fun text(settings: Settings, book: Book?, from: String?, body: String, receivedAt: Long): Sorted {
        val m = Incoming(Channel.SMS, from, null, null, body, receivedAt)
        val kinds = from?.let(settings::kindsOf)
        if (kinds != null) {
            if (TextKinds.of(TextKinds.known(settings, book, from), body) !in kinds) return Sorted.NotKind
            // The person switched this kind on: a recipe in use reads it when it can, else it goes as it arrived.
            return byRecipe(settings, book, m, hidden = false) ?: Sorted.ByHand
        }
        return byRecipe(settings, book, m, hidden = false)
            ?: if (Chooser.textByHand(settings, from.orEmpty())) Sorted.ByHand else Sorted.NotKind
    }

    /**
     * @param opened the notification as the reader opened it. When Android hid its words, no title can be compared and
     *   no filter can look for its words: it counts as none of the chosen titles, and as wanted by the recipe that
     *   reads its app (it goes marked as hidden, without words).
     */
    fun app(settings: Settings, book: Book?, pkg: String, opened: Opened, postedAt: Long): Sorted {
        val titles = settings.onlyTitles[pkg]
        if (titles != null && (opened.redacted || opened.title !in titles)) return Sorted.NotKind
        val m = Incoming(Channel.PUSH, null, pkg, opened.title, if (opened.redacted) null else opened.text, postedAt)
        return byRecipe(settings, book, m, hidden = opened.redacted)
            ?: if (Chooser.appByHand(settings, pkg)) Sorted.ByHand else Sorted.NotKind
    }

    /**
     * Whether of the app [pkg] only what a recipe reads is sent, and that is less than all of it: only recipes in use
     * bring the app (the person did not choose it by hand, and does not send every app), and every line they read it
     * with looks for words or for one title. Then "all notifications" of the app (screen 9) are the ones a recipe
     * wants, and the screen says so. As [app] decides it, so the screen and the sender cannot disagree.
     *
     * False as long as the recipes are not read: what they want is not known then.
     */
    fun appOnlyByRecipe(settings: Settings, book: Book?, pkg: String): Boolean {
        if (book == null || !Chooser.appChosen(settings, pkg) || Chooser.appByHand(settings, pkg)) return false
        return settings.recipes.none { use ->
            val recipe = book[use.id] ?: return@none false
            // A line without words to look for and without a title takes every notification of the app.
            recipe.recipe.sources.push.any { it.app == pkg && it.title == null && wantsAll(it) && use.reads(it) }
        }
    }

    /** Whether the filter of [source] can leave nothing out ([RecipeReader.wants]). */
    private fun wantsAll(source: RecipeSource): Boolean {
        val filter = source.filter ?: return true
        return filter.include == null && filter.exclude.isNullOrEmpty()
    }

    /** The recipe in use that reads [m]; null when none does. */
    private fun byRecipe(settings: Settings, book: Book?, m: Incoming, hidden: Boolean): Sorted.ByRecipe? {
        if (book == null) return null
        var passedOn: Sorted.ByRecipe? = null
        for (use in settings.recipes) {
            val recipe = book[use.id] ?: continue
            val within = { source: RecipeSource -> use.reads(source) }
            if (hidden) {
                if (passedOn == null && RecipeReader.sources(recipe.recipe, m, within).isNotEmpty()) passedOn = Sorted.ByRecipe(use, recipe, null)
                continue
            }
            when (val reading = RecipeReader.read(recipe, m, within)) {
                is Reading.Details -> return Sorted.ByRecipe(use, recipe, reading)
                Reading.Original -> if (passedOn == null) passedOn = Sorted.ByRecipe(use, recipe, null)
                Reading.Filtered, Reading.None -> Unit
            }
        }
        return passedOn
    }
}

/**
 * Whether the person reads [source] with this recipe: its row is chosen, the recipe reads that kind of alert, and the
 * person agreed to the sender or app.
 */
fun RecipeUse.reads(source: RecipeSource): Boolean {
    val row = source.institution
    if (rows != null && row != null && row !in rows) return false
    return when (source) {
        is SmsSource -> way != Way.APPS && Senders.inList(source.from, senders)
        is PushSource -> way != Way.TEXTS && source.app in apps
    }
}
