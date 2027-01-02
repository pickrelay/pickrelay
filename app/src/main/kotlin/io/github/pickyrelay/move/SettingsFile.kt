package io.github.pickyrelay.move

import io.github.pickyrelay.give.Contributions
import io.github.pickyrelay.relay.Header
import io.github.pickyrelay.send.Webhook
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * A settings file (contracts/settings.md, `settings.v1`): what the person chose on one phone, written out to be used
 * on another ("export settings" and "import settings", screens 20 · 21). Only the person makes one, and it goes
 * nowhere by itself: it is saved where the person says.
 *
 * Every part but [made] may be left out: the person ticks what goes in. A part that is not in the file changes nothing
 * on the phone that reads it.
 *
 * @param made when the file was made, as ISO-8601 in UTC ("2026-12-23T09:12:00Z")
 * @param app the app that made it; told for people who read the file, never used
 * @param options small settings that have no row of their own; always written
 * @param choices the senders and apps chosen by hand
 * @param recipes the recipes in use
 * @param onlyTitles for an app (its package name), the titles whose notifications are sent ("send only these",
 *   screen 9); an app with an empty list sends nothing until titles are chosen. Written for the apps of [choices] and
 *   of [recipes], whichever of the two is in the file: the choice of an app never travels without it
 * @param onlyKinds for a sender, the kinds of its texts that are sent ("send only these texts", screen 14): `in`,
 *   `out`, `code`, `other`, or `word:` and a word a recipe looks for (relay/TextKinds). Written for the senders of
 *   [choices] and of [recipes], as [onlyTitles] is for apps. A sender is there only with at least one kind
 * @param destination the person's server, without anything secret
 * @param secrets the server's key and the values of its headers: whoever has them can send as this phone
 * @param contributions what the person contributed, with the secrets that can ask for its removal
 * @param saved kept notifications and the history: they hold other people's words
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SettingsFile(
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val type: String = SettingsFiles.TYPE,
    val made: String,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val app: Maker? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val options: Options? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val choices: Chosen? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val recipes: List<Recipe>? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val onlyTitles: Map<String, List<String>>? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val onlyKinds: Map<String, List<String>>? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val destination: Place? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val secrets: Secrets? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val contributions: List<Given>? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val saved: Saved? = null,
) {
    /** @param edition "direct" or "play" */
    @Serializable
    data class Maker(val id: String, val version: String, val edition: String)

    /**
     * @param keep app notifications are kept on the phone
     * @param keepDays for how many days; null keeps them until the person deletes them
     * @param listAuto a newer recipe list is downloaded by itself
     */
    @Serializable
    data class Options(val keep: Boolean = false, val keepDays: Int? = 7, val listAuto: Boolean = true)

    @Serializable
    enum class Mode {
        @SerialName("off")
        OFF,

        @SerialName("picked")
        PICKED,

        @SerialName("all")
        ALL,
    }

    /**
     * @param picked with "picked": senders (as the phone shows them) or package names
     * @param skipped with "all": the ones left out
     */
    @Serializable
    data class Reading(val mode: Mode = Mode.OFF, val picked: List<String> = emptyList(), val skipped: List<String> = emptyList())

    @Serializable
    data class Chosen(val texts: Reading = Reading(), val apps: Reading = Reading())

    @Serializable
    enum class Way {
        @SerialName("both")
        BOTH,

        @SerialName("texts")
        TEXTS,

        @SerialName("apps")
        APPS,
    }

    /** The senders and apps of a recipe the person said no to. */
    @Serializable
    data class Declined(val senders: List<String> = emptyList(), val apps: List<String> = emptyList())

    /**
     * A recipe in use (docs/구상.md §13-1).
     *
     * @param rows the chosen rows (banks); null for all of them
     * @param senders the senders of the recipe whose texts are read
     * @param apps the package names of the recipe's apps whose notifications are read
     * @param details what a rule took out of the text is sent
     * @param original the text as it arrived is sent
     * @param once the same transaction that comes as a text and as an app notification is sent once
     */
    @Serializable
    data class Recipe(
        val id: String,
        val rows: List<String>? = null,
        val way: Way = Way.BOTH,
        val senders: List<String> = emptyList(),
        val apps: List<String> = emptyList(),
        val declined: Declined = Declined(),
        val details: Boolean = true,
        val original: Boolean = true,
        val once: Boolean = true,
    )

    /**
     * @param signed the phone signs what it sends with a secret key ([Secrets.key], when the file has it)
     * @param headers the names of the headers sent with everything; their values are in [Secrets.headers]
     */
    @Serializable
    data class Place(val url: String, val signed: Boolean = false, val headers: List<String> = emptyList())

    @Serializable
    data class Secrets(val key: String? = null, val headers: Map<String, String> = emptyMap())

    /**
     * One contribution, as give/Given keeps it. Times are milliseconds since 1970 (UTC).
     *
     * @param from the sender of a text. [app] then holds it too: a version that does not know this field still reads
     *   the file
     */
    @Serializable
    data class Given(
        val issue: Int,
        val at: Long,
        val app: String,
        val name: String,
        val title: String? = null,
        val text: String,
        val named: Boolean = false,
        val secret: String,
        val removalAsked: Boolean = false,
        val gone: Boolean = false,
        val source: Long? = null,
        @EncodeDefault(EncodeDefault.Mode.NEVER) val from: String? = null,
    )

    @Serializable
    data class Saved(val notifications: List<Kept> = emptyList(), val history: List<Line> = emptyList())

    /**
     * A kept notification.
     *
     * @param at when it came, in milliseconds since 1970 (UTC)
     * @param chat it came from a chat
     * @param hidden Android hid its words
     * @param ongoing it kept changing (music, a download), and this is its last look
     */
    @Serializable
    data class Kept(
        val app: String,
        val at: Long,
        val title: String? = null,
        val text: String? = null,
        val chat: Boolean = false,
        val hidden: Boolean = false,
        val ongoing: Boolean = false,
    )

    @Serializable
    enum class Via {
        @SerialName("text")
        TEXT,

        @SerialName("app")
        APP,
    }

    @Serializable
    enum class Result {
        @SerialName("sent")
        SENT,

        @SerialName("not_sent")
        NOT_SENT,
    }

    /**
     * A line of the history: who it came from, when, and what happened. No words of the text or notification.
     *
     * @param from the sender of a text or the package name of an app
     * @param reason why it was not sent, as the app names it (relay/Skip, in small letters)
     * @param recipe the id of the recipe that read it
     */
    @Serializable
    data class Line(
        val at: Long,
        val via: Via,
        val from: String,
        val result: Result,
        val reason: String? = null,
        val hidden: Boolean = false,
        val attempts: Int = 0,
        val sentAt: Long? = null,
        val tookMs: Long? = null,
        val recipe: String? = null,
        val details: Boolean = false,
        val original: Boolean = true,
    )
}

/** Writing and reading [SettingsFile]s. */
object SettingsFiles {
    const val TYPE = "settings.v1"

    /** Fields a later version of the app adds are skipped; every field is written, so the file explains itself. */
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** What reading a chosen file came to. */
    sealed interface Read {
        class Ok(val file: SettingsFile) : Read

        /** Not a settings file of this app, or one that does not hold what a settings file must. */
        data object Wrong : Read

        /** A settings file of a later kind (`settings.v2`…): this app cannot read it. */
        data object Newer : Read
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun write(file: SettingsFile, out: OutputStream) = json.encodeToStream(SettingsFile.serializer(), file, out)

    /**
     * Reads a file the person chose. It is read twice, and never held whole in memory: first only for what kind of
     * file it says it is, then for what it holds.
     *
     * A file that someone else made may hold anything. It is taken only when [problem] finds nothing wrong with it:
     * a wrong value is not repaired, the file is refused.
     *
     * @param open opens the file anew; null when it cannot be opened
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun read(open: () -> InputStream?): Read {
        return try {
            val head = (open() ?: return Read.Wrong).use { json.decodeFromStream(Head.serializer(), Limited(it)) }
            val version = head.type?.let { KIND.matchEntire(it) }?.groupValues?.get(1)?.toIntOrNull() ?: return Read.Wrong
            if (version > 1) return Read.Newer
            val file = (open() ?: return Read.Wrong).use { json.decodeFromStream(SettingsFile.serializer(), Limited(it)) }
            if (problem(file) == null) Read.Ok(file) else Read.Wrong
        } catch (e: SerializationException) {
            Read.Wrong
        } catch (e: IllegalArgumentException) {
            Read.Wrong
        } catch (e: IOException) {
            Read.Wrong
        } catch (e: SecurityException) {
            Read.Wrong
        } catch (e: OutOfMemoryError) {
            // Far too large to be what "export settings" writes.
            Read.Wrong
        }
    }

    /** When [SettingsFile.made] says the file was made; null when it does not say a moment. */
    fun madeAt(file: SettingsFile): Instant? = try {
        Instant.parse(file.made)
    } catch (e: DateTimeParseException) {
        null
    }

    /**
     * Why [file] is not one this app takes; null when it is fine.
     *
     * Checked is what could do harm or could never be used: an address that is none, a header HTTP cannot carry, a
     * time before 1970, a value far longer than any real one. Everything else is taken as it is written: a file this
     * app made is always read back, whatever odd name a sender or an app has.
     */
    fun problem(file: SettingsFile): String? {
        if (file.type != TYPE) return "type"
        if (madeAt(file) == null) return "made"
        file.options?.let { o -> if (o.keepDays != null && o.keepDays !in 1..MAX_DAYS) return "options.keepDays" }
        file.choices?.let { c ->
            if (!names(c.texts.picked) || !names(c.texts.skipped)) return "choices.texts"
            if (!names(c.apps.picked) || !names(c.apps.skipped)) return "choices.apps"
        }
        file.onlyTitles?.let { only ->
            if (only.size > MAX_LIST) return "onlyTitles"
            for ((app, titles) in only) if (!name(app) || titles.size > MAX_LIST || titles.any { it.length > MAX_WORDS }) return "onlyTitles"
        }
        file.onlyKinds?.let { only ->
            if (only.size > MAX_LIST) return "onlyKinds"
            // A sender with no kind at all is not chosen: the app never writes one, and would show it as sent.
            for ((sender, kinds) in only) if (!name(sender) || kinds.isEmpty() || !names(kinds)) return "onlyKinds"
        }
        file.recipes?.let { recipes ->
            if (recipes.size > MAX_LIST) return "recipes"
            for (r in recipes) {
                if (!name(r.id) || (r.rows != null && !names(r.rows))) return "recipes.id"
                if (!names(r.senders) || !names(r.declined.senders)) return "recipes.senders"
                if (!names(r.apps) || !names(r.declined.apps)) return "recipes.apps"
                // One of the two is always sent.
                if (!r.details && !r.original) return "recipes.parts"
            }
        }
        file.destination?.let { d ->
            if (d.url.length > MAX_URL || d.url.any { it.isWhitespace() || it.isISOControl() }) return "destination.url"
            val url = d.url.toHttpUrlOrNull() ?: return "destination.url"
            if (url.host.isEmpty()) return "destination.url"
            if (d.headers.size > MAX_HEADERS || d.headers.distinct().size != d.headers.size || d.headers.any { !header(it, "x") }) return "destination.headers"
        }
        file.secrets?.let { s ->
            // Secrets belong to an address: without one there is nothing they could be for.
            val d = file.destination ?: return "secrets"
            if (s.key != null && (!d.signed || s.key.isEmpty() || s.key.length > MAX_SECRET)) return "secrets.key"
            for ((name, value) in s.headers) if (name !in d.headers || value.isEmpty() || value.length > MAX_SECRET || !header(name, value)) return "secrets.headers"
        }
        file.contributions?.let { given ->
            if (given.size > MAX_LIST) return "contributions"
            for (g in given) {
                if (g.issue < 1 || g.at < 0 || (g.source != null && g.source < 0)) return "contributions.issue"
                if (!name(g.app) || (g.from != null && g.from != g.app) || g.name.length > MAX_WORDS || (g.title?.length ?: 0) > MAX_WORDS || g.text.length > MAX_WORDS) return "contributions.words"
                if (!Contributions.isSecret(g.secret)) return "contributions.secret"
            }
        }
        file.saved?.let { s ->
            for (k in s.notifications) {
                if (!name(k.app) || k.at < 0 || (k.title?.length ?: 0) > MAX_WORDS || (k.text?.length ?: 0) > MAX_WORDS) return "saved.notifications"
            }
            for (l in s.history) {
                if (l.at < 0 || l.attempts < 0 || (l.sentAt != null && l.sentAt < 0) || (l.tookMs != null && l.tookMs < 0)) return "saved.history"
                // A text may have come from no sender at all, and a name may no longer have been readable.
                if (l.from.length > MAX_NAME || (l.reason?.length ?: 0) > MAX_NAME || (l.recipe != null && !name(l.recipe))) return "saved.history"
            }
        }
        return null
    }

    /** A sender, a package name, the id of a recipe or of one of its rows: something, and not endless. */
    private fun name(value: String): Boolean = value.isNotBlank() && value.length <= MAX_NAME

    private fun names(values: List<String>): Boolean = values.size <= MAX_LIST && values.all(::name)

    /**
     * Whether HTTP can carry a header with this name and value, by the rule the sender goes by (send/Webhook). The
     * name is as "send to" keeps it: without spaces around it.
     */
    private fun header(name: String, value: String): Boolean =
        name.isNotBlank() && name == name.trim() && name.length <= MAX_NAME && Webhook.headers("0", 0L, null, listOf(Header(name, value))) != null

    /** Only what kind of file it is: everything else in it is passed over. */
    @Serializable
    private class Head(val type: String? = null)

    /** A file larger than any that "export settings" writes is not read to its end. */
    private class Limited(stream: InputStream) : FilterInputStream(stream) {
        private var left = MAX_BYTES

        override fun read(): Int {
            val b = super.read()
            if (b >= 0 && --left < 0) throw IOException("too large")
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                left -= n
                if (left < 0) throw IOException("too large")
            }
            return n
        }
    }

    private val KIND = Regex("""settings\.v([1-9][0-9]{0,8})""")

    private const val MAX_BYTES = 256L * 1024 * 1024
    private const val MAX_LIST = 100_000
    private const val MAX_HEADERS = 50
    private const val MAX_NAME = 1_000
    private const val MAX_WORDS = 200_000
    private const val MAX_URL = 2_048
    private const val MAX_SECRET = 8_192

    /** The longest the app keeps notifications when it is not "until deleted": well above the 30 days it offers. */
    private const val MAX_DAYS = 3_650
}
