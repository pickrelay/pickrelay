package io.github.pickyrelay.relay

import io.github.pickyrelay.give.Giving
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.Channel
import io.github.pickyrelay.recipe.Incoming
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.RecipeReader
import io.github.pickyrelay.recipe.RecipeText
import io.github.pickyrelay.recipe.SmsSource

/**
 * The kinds of one sender's texts: what the person sends or leaves out apart from each other on screen 14.
 *
 * The design names four: money in, money out, one-time codes, other texts. How a text is told to be one of them:
 *
 * - **What a recipe wants of this sender**, by the word of its filter that the text holds. The recipe says which of
 *   its words mean money coming in and which money going out (`kinds`, [LoadedRecipe.kindOfWord]): those texts are
 *   [IN] or [OUT]. A word the recipe gives no kind is a kind of its own ([word]), named by the word. Of several words
 *   in one text, the one that comes first decides.
 * - **Of the rest**, what reads like a one-time code ([Giving.isOneTimeCode]) is [CODE], and everything else [OTHER].
 *
 * So the words of the recipe come before the look for a code: a text the recipe wants today stays what the recipe
 * wants, and what leaves the phone does not change until the person changes a switch.
 *
 * A text has exactly one kind, and the same text always the same one: the screen counts by it and the sender sorts by
 * it ([Sorting.text]). The words are looked for in the text made one line, as the filter does it
 * (contracts/recipe/reading.md §2 · §4). Nothing of this is in an event: a server never sees the kind.
 */
object TextKinds {
    const val IN = "in"
    const val OUT = "out"
    const val CODE = "code"
    const val OTHER = "other"
    private const val WORD = "word:"

    /** The kind of the texts a filter picks by [word], when the recipe gives that word no kind of its own. */
    fun word(word: String): String = WORD + word

    /** The word a kind made by [word] stands for; null for the four named kinds. */
    fun wordOf(kind: String): String? = if (kind.startsWith(WORD)) kind.substring(WORD.length) else null

    /**
     * What the recipe list knows of one sender's texts.
     *
     * @param sources the lines of recipes whose words tell the kinds of this sender's texts, each with its recipe. When
     *   the person reads the sender with recipes, the lines they read it with, in the order of their recipes. Else the
     *   lines of every recipe of the list that names this sender: nothing reads it then, they only lend their words
     * @param inUse the person reads the sender with a recipe: [sources] are the lines it is read with
     */
    class Known(val sources: List<Pair<LoadedRecipe, SmsSource>>, val inUse: Boolean) {
        /** A line the sender is read with has no words to look for: that recipe wants every text of it. */
        val wantsAll: Boolean = inUse && sources.any { it.second.filter?.include == null }

        /**
         * The kinds the recipes in use want of the sender: what is sent while only a recipe reads it and the person
         * changed nothing. None when no recipe in use reads it.
         *
         * A line that only names words to leave out (`exclude` without `include`) counts as wanting everything
         * ([wantsAll]), though the texts with those words are not sent as long as the person changes no switch.
         */
        val wanted: Set<String> = if (inUse) kindsOfWords(sources) else emptySet()

        /** The kinds the screen lists for the sender, in its order: what the recipes look for, then codes, then the rest. */
        val kinds: List<String> = (kindsOfWords(sources) + CODE + OTHER).toList()
    }

    private fun kindsOfWords(sources: List<Pair<LoadedRecipe, SmsSource>>): LinkedHashSet<String> {
        val kinds = LinkedHashSet<String>()
        for ((recipe, source) in sources) for (word in source.filter?.include.orEmpty()) kinds += kindOf(recipe, word)
        return kinds
    }

    private fun kindOf(recipe: LoadedRecipe, word: String): String = recipe.kindOfWord[word] ?: word(word)

    fun known(settings: Settings, book: Book?, sender: String): Known {
        if (book == null) return Known(emptyList(), inUse = false)
        val read = ArrayList<Pair<LoadedRecipe, SmsSource>>()
        for (use in settings.recipes) {
            val recipe = book[use.id] ?: continue
            for (source in recipe.recipe.sources.sms) if (Senders.same(sender, source.from) && use.reads(source)) read += recipe to source
        }
        if (read.isNotEmpty()) return Known(read, inUse = true)
        val named = ArrayList<Pair<LoadedRecipe, SmsSource>>()
        for (recipe in book.recipes) for (source in recipe.recipe.sources.sms) if (Senders.same(sender, source.from)) named += recipe to source
        return Known(named, inUse = false)
    }

    /** The kind of the text [body] from the sender [known] tells about. */
    fun of(known: Known, body: String): String {
        if (known.sources.isNotEmpty()) {
            val text = Incoming(Channel.SMS, null, null, null, body, 0L)
            val line = RecipeText.flatten(RecipeText.wellFormed(body))
            for ((recipe, source) in known.sources) {
                val include = source.filter?.include ?: continue
                // The whole filter is asked, so a text it leaves out by another word is none of the recipe's kinds.
                if (!RecipeReader.wants(source, text)) continue
                var first: String? = null
                var at = Int.MAX_VALUE
                for (word in include) {
                    val index = line.indexOf(word)
                    // Of two words at the same place, the longer one: it says more.
                    if (index >= 0 && (index < at || index == at && word.length > first.orEmpty().length)) {
                        first = word
                        at = index
                    }
                }
                if (first != null) return kindOf(recipe, first)
            }
        }
        return if (Giving.isOneTimeCode(null, body)) CODE else OTHER
    }

    /**
     * What is sent of one sender's texts right now.
     *
     * @param all every text: the person chose the sender by hand or sends all texts, or the recipe that reads it wants
     *   every text
     * @param kinds the kinds that are sent; none when the sender is not chosen
     * @param byRecipe what is sent is what a recipe in use wants, and the person changed nothing about it
     */
    class Now(val all: Boolean, val kinds: Set<String>, val byRecipe: Boolean) {
        /** Some texts go and some do not: the person chose kinds, or a recipe that looks for words reads the sender. */
        val some: Boolean get() = !all && kinds.isNotEmpty()
    }

    /** As [Sorting.text] decides it, so the screens and the sender cannot disagree. */
    fun now(settings: Settings, known: Known, sender: String): Now {
        if (!Chooser.textChosen(settings, sender)) return Now(all = false, kinds = emptySet(), byRecipe = false)
        settings.kindsOf(sender)?.let { return Now(all = false, kinds = it, byRecipe = false) }
        if (Chooser.textByHand(settings, sender)) return Now(all = true, kinds = known.kinds.toSet(), byRecipe = false)
        return if (known.wantsAll) {
            Now(all = true, kinds = known.kinds.toSet(), byRecipe = true)
        } else {
            Now(all = false, kinds = known.wanted, byRecipe = true)
        }
    }
}
