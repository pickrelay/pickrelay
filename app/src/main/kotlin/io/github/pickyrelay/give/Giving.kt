package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.Channel
import io.github.pickyrelay.recipe.Incoming
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.Reading
import io.github.pickyrelay.recipe.RecipeReader
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/** Why a notification cannot be contributed (docs/화면-설계.md §4: what is public and hard to delete). */
enum class GiveNo {
    /** A conversation with people. */
    CHAT,

    /** A one-time code. */
    CODE,
}

/**
 * What may be contributed, and what is known about it before the person sees the preview.
 *
 * A contribution becomes public and can hardly be deleted, so three things are never offered: conversations with
 * people, one-time codes, and texts from personal numbers. This is no limit on what the person sends to their own
 * server; nothing there is held back.
 */
object Giving {
    /** The category of a recipe that reads conversations (the messenger recipe). */
    private const val MESSAGES = "messages"

    /**
     * Why the notification of [app] with [title] and [text] is not offered for contribution, or null when it is.
     *
     * A notification is a conversation when its app said so ([chat]: it showed it as a conversation, or filed it
     * under messages, e-mail or calls), or when a recipe for conversations reads the app. Two things say otherwise:
     * a recipe that names this very title (a channel of a business inside a messenger), and a recipe of another kind
     * that reads the app (a bank's app that files its notices under messages).
     */
    fun refusal(book: Book?, app: String, title: String?, text: String, chat: Boolean): GiveNo? {
        val naming = naming(book, app)
        val channel = naming.any { recipe -> recipe.recipe.sources.push.any { it.app == app && it.title != null && it.title == title } }
        if (!channel && conversations(naming, chat)) return GiveNo.CHAT
        if (isOneTimeCode(title, text)) return GiveNo.CODE
        return null
    }

    /**
     * Whether [app] shows conversations with people, as far as that can be said of an app as a whole: as [refusal]
     * sees one notification, but for the title a recipe may name.
     *
     * @param chat one of its notifications came as a conversation
     */
    fun showsConversations(book: Book?, app: String, chat: Boolean): Boolean = conversations(naming(book, app), chat)

    /** The recipes of the list that read [app]. */
    private fun naming(book: Book?, app: String): List<LoadedRecipe> =
        book?.recipes.orEmpty().filter { recipe -> recipe.recipe.sources.push.any { it.app == app } }

    /** A recipe for conversations among [naming] says yes, a recipe of another kind no; with no recipe, the app itself ([chat]). */
    private fun conversations(naming: List<LoadedRecipe>, chat: Boolean): Boolean = when {
        naming.any { it.recipe.category == MESSAGES } -> true
        naming.isNotEmpty() -> false
        else -> chat
    }

    private val CODE_WORDS = listOf(
        "인증번호", "인증 번호", "인증코드", "인증 코드", "보안코드", "보안 코드", "일회용", "본인확인", "본인 확인", "otp",
        "verification code", "security code", "one-time", "one time pass", "passcode", "login code", "2fa", "验证码", "認証コード", "確認コード",
    )
    private val CODE_DIGITS = Regex("(?<![0-9])[0-9]{4,8}(?![0-9])")

    /** It names a code (인증번호, verification code…) and carries four to eight digits in a row. */
    fun isOneTimeCode(title: String?, text: String): Boolean {
        val words = (title.orEmpty() + "\n" + text).lowercase(Locale.ROOT)
        return CODE_WORDS.any { it in words } && CODE_DIGITS.containsMatchIn(words)
    }

    private val HIDDEN_KINDS = setOf("name", "phone", "address")

    /**
     * What recipes read from this notification as a name, a phone number or an address (the `pii` of the rule that
     * read it). An account number is not among them: its digits are replaced like all others.
     */
    fun hints(book: Book?, app: String, title: String?, text: String, at: Long): List<String> {
        val incoming = Incoming(Channel.PUSH, from = null, app = app, title = title, text = text, receivedAt = at)
        val out = ArrayList<String>()
        for (recipe in book?.recipes.orEmpty()) {
            val details = RecipeReader.read(recipe, incoming) as? Reading.Details ?: continue
            val id = (details.parsed["rule"] as? JsonPrimitive)?.content
            val rule = recipe.recipe.parse.firstOrNull { it.id == id } ?: continue
            for ((field, kind) in rule.pii) {
                if (kind !in HIDDEN_KINDS) continue
                (details.parsed[field] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let(out::add)
            }
        }
        return out
    }

    private val COUNTRY = Regex("[A-Z]{2}")
    private val LANGUAGE = Regex("[a-z]{2,3}")

    /** No country is known. ISO 3166 leaves ZZ to mean that. */
    const val NO_COUNTRY = "ZZ"

    /**
     * The country the format belongs to: that of the recipes that read the app when they agree on one, else the
     * country of the phone ([phone]: its SIM's, or the region it is set to).
     */
    fun country(book: Book?, app: String, phone: String?): String {
        val ofRecipes = book?.recipes.orEmpty()
            .filter { recipe -> recipe.recipe.sources.push.any { it.app == app } }
            .flatMap { it.recipe.country }
            .toSet()
        if (ofRecipes.size == 1 && COUNTRY.matches(ofRecipes.first())) return ofRecipes.first()
        val code = phone.orEmpty().uppercase(Locale.ROOT)
        return if (COUNTRY.matches(code)) code else NO_COUNTRY
    }

    /** The language of the words: Korean or Japanese when their letters say so, else the language of the phone. */
    fun language(words: String, locale: Locale): String {
        if (words.any { it in '\uAC00'..'\uD7A3' }) return "ko"
        if (words.any { it in '\u3040'..'\u30FF' }) return "ja"
        return locale.language.lowercase(Locale.ROOT).takeIf { LANGUAGE.matches(it) } ?: "und"
    }

    // ── which notification, and its preview ──

    /**
     * A kept notification that might be contributed.
     *
     * @param at when the phone got it
     * @param chat the app showed it as a conversation (relay/Opened)
     */
    class Candidate(val at: Long, val title: String?, val text: String, val chat: Boolean)

    /** What the screen of one app offers. */
    sealed interface Offer {
        /** Nothing: nothing readable is kept, or all of it was contributed already. */
        data object None : Offer

        /** This notification: the newest that may be contributed and was not yet. */
        class Give(val of: Candidate) : Offer

        /** None of them may be contributed. [why] is the reason for the newest. */
        class Refused(val why: GiveNo) : Offer
    }

    /**
     * What to offer of the [kept] notifications of [app], the newest first.
     *
     * @param given the times ([Candidate.at]) of those this person contributed already
     */
    fun offer(book: Book?, app: String, kept: List<Candidate>, given: Set<Long>): Offer {
        var refused: GiveNo? = null
        for (candidate in kept) {
            val why = refusal(book, app, candidate.title, candidate.text, candidate.chat)
            if (why != null) {
                if (refused == null) refused = why
                continue
            }
            if (candidate.at in given) continue
            return Offer.Give(candidate)
        }
        return refused?.let { Offer.Refused(it) } ?: Offer.None
    }

    /**
     * What the preview shows before anything is posted: the words after masking, one chip each.
     *
     * @param label the app's name as it will be posted
     * @param source the time of the notification it was made from
     * @param head the words of the title; empty when the notification has none
     * @param body the words of the text
     */
    class Preview(
        val app: String,
        val label: String,
        val country: String,
        val language: String,
        val source: Long,
        val head: List<Masking.Word>,
        val body: List<Masking.Word>,
    ) {
        /**
         * What is posted when the person presses the button now.
         *
         * @param headHidden whether each word of the title is hidden now
         * @param bodyHidden whether each word of the text is hidden now
         */
        fun draft(headHidden: (Int) -> Boolean, bodyHidden: (Int) -> Boolean): Draft = Draft(
            app = app, label = label, country = country, language = language,
            title = if (head.isEmpty()) null else Masking.compose(head, headHidden),
            text = Masking.compose(body, bodyHidden),
            source = source,
        )
    }

    /**
     * The preview of [candidate]; null when it has no words that can be posted.
     *
     * @param name the app's name as the phone shows it; the package name stands in when it cannot be posted
     * @param phone the country of the phone
     * @param random makes the digits that replace the real ones
     */
    fun preview(book: Book?, app: String, name: String?, candidate: Candidate, phone: String?, locale: Locale, random: java.util.Random): Preview? {
        val numbers = Masking.Numbers(random)
        val hints = hints(book, app, candidate.title, candidate.text, candidate.at)
        // A title is one line: its lines, if it has any, are joined.
        val head = candidate.title?.let { Masking.words(it, numbers, hints, Contributions.MAX_TITLE) }.orEmpty()
            .map { if (it.joined == Masking.Joined.LINE) it.copy(joined = Masking.Joined.SPACE) else it }
        val body = Masking.words(candidate.text, numbers, hints, Contributions.MAX_TEXT)
        if (body.isEmpty()) return null
        val label = Masking.label(name) ?: Masking.label(app) ?: Masking.label(app.substringAfterLast('.')) ?: "-"
        return Preview(
            app = app, label = label, country = country(book, app, phone),
            language = language(candidate.title.orEmpty() + "\n" + candidate.text, locale),
            source = candidate.at, head = head, body = body,
        )
    }
}
