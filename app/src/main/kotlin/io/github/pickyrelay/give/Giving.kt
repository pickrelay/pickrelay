package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.Channel
import io.github.pickyrelay.recipe.Incoming
import io.github.pickyrelay.recipe.LoadedRecipe
import io.github.pickyrelay.recipe.Reading
import io.github.pickyrelay.recipe.RecipeReader
import io.github.pickyrelay.relay.Senders
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/** Why a notification cannot be contributed (docs/화면-설계.md §4: what is public and hard to delete). */
enum class GiveNo {
    /** A conversation with people. */
    CHAT,

    /** A one-time code. */
    CODE,

    /** A text from a number that may be a person's. */
    PERSON,
}

/**
 * What may be contributed, and what is known about it before the person sees the preview.
 *
 * A contribution becomes public and can hardly be deleted, so three things are never offered: conversations with
 * people, one-time codes, and texts from personal numbers. This is no limit on what the person sends to their own
 * server; nothing there is held back.
 *
 * The words of a text are the ones the person copied and pasted ([ofText]). The texts this app reads from the phone are
 * for the person's own server and are never offered: Google Play allows what an app reads with the text permission to
 * be used for that only, and not to be made public (docs/화면-설계.md §4).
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
    fun hints(book: Book?, app: String, title: String?, text: String, at: Long): List<String> =
        hints(book, Incoming(Channel.PUSH, from = null, app = app, title = title, text = text, receivedAt = at))

    private fun hints(book: Book?, incoming: Incoming): List<String> {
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
    fun country(book: Book?, app: String, phone: String?): String = country(naming(book, app), phone)

    private fun country(naming: List<LoadedRecipe>, phone: String?): String {
        val ofRecipes = naming.flatMap { it.recipe.country }.toSet()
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
     * @param app the package name of the app; null for a text
     * @param label the app's name as it will be posted. For a text, whose sender it is, which is not posted
     * @param source the time of the notification it was made from; null for a text
     * @param from the sender of a text, as it will be posted; null for a notification
     * @param head the words of the title; empty when the notification has none
     * @param body the words of the text
     */
    class Preview(
        val app: String?,
        val label: String,
        val country: String,
        val language: String,
        val source: Long?,
        val head: List<Masking.Word>,
        val body: List<Masking.Word>,
        val from: String? = null,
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
            source = source, from = from,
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
        val all = candidate.title.orEmpty() + "\n" + candidate.text
        val head = candidate.title?.let { Masking.words(it, numbers, hints, Contributions.MAX_TITLE, all) }.orEmpty()
            .map { if (it.joined == Masking.Joined.LINE) it.copy(joined = Masking.Joined.SPACE) else it }
        val body = Masking.words(candidate.text, numbers, hints, Contributions.MAX_TEXT, all)
        if (body.isEmpty()) return null
        val label = Masking.label(name) ?: Masking.label(app) ?: Masking.label(app.substringAfterLast('.')) ?: "-"
        return Preview(
            app = app, label = label, country = country(book, app, phone),
            language = language(candidate.title.orEmpty() + "\n" + candidate.text, locale),
            source = candidate.at, head = head, body = body,
        )
    }

    // ── the format of a text ──

    /**
     * How [sender] is written in a contribution (contracts/contribution.md §2-1); null when texts from it are not
     * taken, because the number may be a person's.
     *
     * Phones write one number in different ways (1588-2100, +82 1588 2100), so a number a recipe names is written as
     * that recipe writes it. Any other is its digits. One that came the international way and that no recipe names is
     * not taken: where its country code ends cannot be told for sure.
     */
    fun sender(book: Book?, sender: String, phone: String?): String? {
        val named = book?.recipes.orEmpty().flatMap { it.recipe.sources.sms }.map { it.from }.firstOrNull { Senders.same(it, sender) }
        val written = (named ?: sender).trim()
        val plain = when {
            written.any { it.isLetter() } -> written
            Senders.isInternational(written) -> return null
            else -> Senders.key(written)
        }
        return plain.takeIf { Contributions.isSender(it, country(namingSender(book, sender), phone)) }
    }

    /**
     * Whether a recipe of the list names [sender], so that it is public already. The sender of any other text comes
     * from the texts on the phone, and is posted only as the person typed it (screen 52).
     */
    fun knows(book: Book?, sender: String): Boolean = namingSender(book, sender).isNotEmpty()

    /** The recipes of the list that read texts from [sender]. */
    private fun namingSender(book: Book?, sender: String): List<LoadedRecipe> =
        book?.recipes.orEmpty().filter { recipe -> recipe.recipe.sources.sms.any { Senders.same(it.from, sender) } }

    /** What became of a text the person pasted. */
    sealed interface TextOffer {
        class Ready(val preview: Preview) : TextOffer

        class Refused(val why: GiveNo) : TextOffer

        /** It has no words that can be posted. */
        data object Empty : TextOffer
    }

    /**
     * The preview of the [pasted] words of a text from [sender], or why it cannot be contributed.
     *
     * @param name whose sender it is, as the phone shows it: for the list of contributions on this phone
     * @param phone the country of the phone
     * @param at now: a rule may need the day to read a date
     * @param random makes the digits that replace the real ones
     */
    fun ofText(
        book: Book?, sender: String, name: String, pasted: String, phone: String?, at: Long, locale: Locale, random: java.util.Random,
    ): TextOffer {
        val from = sender(book, sender, phone) ?: return TextOffer.Refused(GiveNo.PERSON)
        if (isOneTimeCode(null, pasted)) return TextOffer.Refused(GiveNo.CODE)
        val hints = hints(book, Incoming(Channel.SMS, from = from, app = null, title = null, text = pasted, receivedAt = at))
        val body = Masking.words(pasted, Masking.Numbers(random), hints, Contributions.MAX_TEXT)
        if (body.isEmpty()) return TextOffer.Empty
        return TextOffer.Ready(
            Preview(
                app = null, label = name, country = country(namingSender(book, sender), phone), language = language(pasted, locale),
                source = null, head = emptyList(), body = body, from = from,
            ),
        )
    }
}
