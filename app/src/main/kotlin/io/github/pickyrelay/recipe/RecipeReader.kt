package io.github.pickyrelay.recipe

import io.github.pickyrelay.relay.Senders
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * A text or an app notification as a recipe looks at it.
 *
 * @param from the sender of a text, as the phone wrote it
 * @param app the package name of the app that showed the notification
 * @param title the title of the notification; texts have none
 * @param text the words of the text, or the body of the notification
 * @param receivedAt when the phone got it
 */
data class Incoming(val via: Channel, val from: String?, val app: String?, val title: String?, val text: String?, val receivedAt: Long)

/** What a recipe makes of a text (the `read` of contracts/recipe-tests). */
sealed interface Reading {
    /** No source of the recipe fits: it is not this recipe's text. */
    data object None : Reading

    /** A source fits, but its filter does not want this text. */
    data object Filtered : Reading

    /** The recipe passes it on as it is, with no details. */
    data object Original : Reading

    /**
     * A rule read it.
     *
     * @param parsed the `parsed` object of the event (transaction.v1), every field filled in
     * @param dedupeKey the key of the same transaction, as in [parsed]; null when the text has no time
     * @param strong the balance is in the key, so two different transactions never share it
     */
    class Details(val parsed: JsonObject, val dedupeKey: String?, val strong: Boolean) : Reading
}

/**
 * Reads a text with a recipe, exactly as contracts/recipe/reading.md says. The parsers for servers follow the same
 * document, and the test texts next to every recipe hold all of them to the same results.
 */
object RecipeReader {
    /**
     * The sources of [recipe] that [m] comes from, among those [within] the person's choice.
     * A text fits a source with the same sender ([Senders.same]); a notification one with the same app and, when the
     * source names a title, the same title.
     */
    fun sources(recipe: Recipe, m: Incoming, within: (RecipeSource) -> Boolean = { true }): List<RecipeSource> = wellFormed(m).let { w ->
        when (w.via) {
            Channel.SMS -> w.from?.let { from -> recipe.sources.sms.filter { Senders.same(from, it.from) && within(it) } }.orEmpty()
            Channel.PUSH -> recipe.sources.push.filter { it.app == w.app && (it.title == null || it.title == w.title) && within(it) }
        }
    }

    /**
     * [m] as it is read: a half of a UTF-16 pair without its other half, in the sender, the title or the text, is
     * read as `?` (contracts/recipe/reading.md §1). The same [m] when it has none, which is nearly always.
     */
    private fun wellFormed(m: Incoming): Incoming {
        val from = m.from?.let(RecipeText::wellFormed)
        val title = m.title?.let(RecipeText::wellFormed)
        val text = m.text?.let(RecipeText::wellFormed)
        return if (from === m.from && title === m.title && text === m.text) m else m.copy(from = from, title = title, text = text)
    }

    /** Whether the filter of [source] wants [m]: its words are looked for in the title and the text made one line. */
    fun wants(source: RecipeSource, incoming: Incoming): Boolean {
        val filter = source.filter ?: return true
        val m = wellFormed(incoming)
        val head = if (m.via == Channel.PUSH && !m.title.isNullOrEmpty()) m.title + "\n" else ""
        val hay = RecipeText.flatten(head + m.text.orEmpty())
        if (filter.include != null && filter.include.none { it in hay }) return false
        if (filter.exclude != null && filter.exclude.any { it in hay }) return false
        return true
    }

    /** What [recipe] makes of [m], looking only at the sources [within] the person's choice. */
    fun read(recipe: LoadedRecipe, incoming: Incoming, within: (RecipeSource) -> Boolean = { true }): Reading {
        val m = wellFormed(incoming)
        val fitting = sources(recipe.recipe, m, within)
        if (fitting.isEmpty()) return Reading.None
        val wanted = fitting.filter { wants(it, m) }
        if (wanted.isEmpty()) return Reading.Filtered
        return details(recipe, m, wanted) ?: Reading.Original
    }

    /** The details a rule of [recipe] reads from [m] as a text of one of [sources]; null when none does. */
    private fun details(recipe: LoadedRecipe, m: Incoming, sources: List<RecipeSource>): Reading.Details? {
        val r = recipe.recipe
        if (r.output != Recipes.TRANSACTION) return null
        val flat = RecipeText.flatten(m.text.orEmpty())
        if (flat.isEmpty() || flat.length > RecipeText.MAX_LENGTH) return null
        for (source in sources) {
            if ((source.readiness ?: r.readiness) == Readiness.RAW) continue
            val code = r.institutionCode(source.institution)
            for (rule in recipe.rules) {
                if (m.via !in rule.rule.via) continue
                if (rule.rule.institution != null && rule.institution != code) continue
                when (val tried = tryRule(recipe, rule, m, flat, code)) {
                    Tried.NoFit -> continue
                    // A word the rule must not take: no details, and no later rule is asked.
                    Tried.Rejected -> return null
                    is Tried.Fit -> return tried.details
                }
            }
        }
        return null
    }

    private sealed interface Tried {
        data object NoFit : Tried
        data object Rejected : Tried
        class Fit(val details: Reading.Details) : Tried
    }

    private fun tryRule(recipe: LoadedRecipe, loaded: LoadedRule, m: Incoming, flat: String, sourceCode: String?): Tried {
        val rule = loaded.rule
        val matcher = RuleRegex.matchEntire(loaded.pattern, flat) ?: return Tried.NoFit
        val read = LinkedHashMap<String, String>()
        var counterpartyAt: IntRange? = null
        for ((name, group) in rule.fields) {
            val value = matcher.group(group) ?: continue
            read[name] = value
            if (name == "counterparty") counterpartyAt = matcher.start(group) until matcher.end(group)
        }
        for ((name, words) in rule.rejectIn) {
            val value = read[name] ?: continue
            if (words.any { it in value }) return Tried.NoFit
        }

        val format = recipe.recipe.numberFormat
        val amount = read["amount"]?.let { number(it, format, signed = false) } ?: return Tried.NoFit
        if (amount.all { it == '0' || it == '.' }) return Tried.NoFit
        var balance: String? = null
        var balanceMasked = false
        val balanceText = read["balance"]
        if (balanceText != null) {
            // A balance the bank hides behind stars is no number: it stays empty, and the event says why.
            if ('*' in balanceText) balanceMasked = true else balance = number(balanceText, format, signed = true) ?: return Tried.NoFit
        }
        var counterparty: String? = null
        if ("counterparty" in rule.fields) counterparty = read["counterparty"].orEmpty().trim(' ').ifEmpty { return Tried.NoFit }
        var accountMask: String? = null
        if ("accountMask" in rule.fields) accountMask = read["accountMask"].orEmpty().trim(' ').ifEmpty { return Tried.NoFit }
        var occurred: Moment? = null
        if ("month" in rule.fields) occurred = moment(read, recipe.zone ?: return Tried.NoFit, m.receivedAt) ?: return Tried.NoFit
        val institution = loaded.institution ?: sourceCode ?: return Tried.NoFit
        val direction = rule.set["direction"] ?: return Tried.NoFit
        val currency = rule.set["currency"] ?: return Tried.NoFit

        // The rule fits. Now the words it must not take, anywhere but in the part read as the counterparty.
        val rest = counterpartyAt?.let { flat.removeRange(it) } ?: flat
        if (rule.reject.any { it in rest }) return Tried.Rejected

        val key = occurred?.let {
            val account = accountMask.orEmpty().filter { c -> c in '0'..'9' || c == '*' }
            val lines = listOf(Recipes.TRANSACTION, institution, account, direction, amount, currency, it.utcMinute, balance.orEmpty())
            sha256Hex(lines.joinToString("\n")).take(KEY_LENGTH)
        }
        val extra = buildJsonObject {
            if (balanceMasked) put("balanceMasked", true)
            for ((name, value) in read) if (name !in STANDARD) put(name, value)
            for ((name, value) in rule.set) if (name !in STANDARD) put(name, value)
            if (m.via == Channel.SMS && m.from != null && Senders.isInternational(m.from)) put("foreignSender", true)
        }
        val parsed = buildJsonObject {
            put("type", Recipes.TRANSACTION)
            put("institution", institution)
            put("direction", direction)
            put("amount", amount)
            put("currency", currency)
            put("counterparty", counterparty)
            put("balance", balance)
            put("accountMask", accountMask)
            put("occurredAt", occurred?.text)
            put("rule", rule.id)
            put("ruleVersion", rule.version)
            put("confidence", if (rule.readiness == Readiness.PARSED) "high" else "low")
            put("dedupeKey", key)
            put("extra", extra)
        }
        return Tried.Fit(Reading.Details(parsed, key, strong = balance != null))
    }

    /**
     * A number as texts write it, made a decimal written as text: the thousands sign taken out, the decimal sign made
     * a dot, zeros in front of the whole part dropped. Null when what is left is not a number.
     */
    internal fun number(text: String, format: NumberFormat?, signed: Boolean): String? {
        var t = text.trim(' ')
        var negative = false
        if (signed && t.startsWith("-")) {
            negative = true
            t = t.substring(1)
        }
        format?.group?.takeIf { it.isNotEmpty() }?.let { t = t.replace(it, "") }
        format?.decimal?.takeIf { it.isNotEmpty() }?.let { t = t.replace(it, ".") }
        if (t.length > MAX_NUMBER || !DECIMAL.matches(t)) return null
        val dot = t.indexOf('.')
        val whole = (if (dot < 0) t else t.substring(0, dot)).trimStart('0').ifEmpty { "0" }
        val result = if (dot < 0) whole else whole + t.substring(dot)
        val zero = result.all { it == '0' || it == '.' }
        return if (negative && !zero) "-$result" else result
    }

    /** @param text the moment with its offset; @param utcMinute the same moment in UTC, to the minute: yyyyMMddHHmm */
    internal class Moment(val text: String, val utcMinute: String, val ms: Long)

    /**
     * When the text says it happened, in [zone]. A text without a year gets the year, among the one it was received
     * in and the ones before and after, that brings the moment closest to [receivedAt]. Null when the numbers are no
     * date, or no such year is within half a year.
     */
    internal fun moment(read: Map<String, String>, zone: ZoneId, receivedAt: Long): Moment? {
        fun int(name: String): Int? = read[name]?.takeIf { it.length in 1..4 && it.all { c -> c in '0'..'9' } }?.toInt()
        val month = int("month") ?: return null
        val day = int("day") ?: return null
        val hour = int("hour") ?: return null
        val minute = int("minute") ?: return null
        val second = if ("second" in read) int("second") ?: return null else 0
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        fun at(year: Int): Moment? {
            // Only this century: outside it the engines no longer agree on the rules of a zone or on how a year is written.
            if (year !in FIRST_YEAR..LAST_YEAR) return null
            val local = try {
                LocalDateTime.of(year, month, day, hour, minute, second)
            } catch (e: DateTimeException) {
                return null
            }
            // For a time the zone skips or has twice, the offset before the change.
            val offset = zone.rules.getOffset(local)
            val seconds = local.toEpochSecond(offset)
            return Moment(local.atOffset(offset).format(TIME), UTC_MINUTE.format(Instant.ofEpochSecond(seconds)), seconds * 1000)
        }
        if ("year" in read) {
            val year = int("year") ?: return null
            return at(if (year < 100) year + 2000 else year)
        }
        // The receipt counts to the second, as an event carries it: a server reading the event finds the same year.
        val received = Math.floorDiv(receivedAt, 1000L) * 1000L
        val now = Instant.ofEpochSecond(received / 1000L).atZone(zone).year
        val best = listOf(now - 1, now, now + 1).mapNotNull { at(it) }.minByOrNull { abs(it.ms - received) } ?: return null
        return best.takeIf { abs(it.ms - received) <= MAX_YEAR_GAP_MS }
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** The fields with a place of their own in transaction.v1; what else a rule reads or sets goes into `extra`. */
    private val STANDARD = setOf("amount", "balance", "counterparty", "accountMask", "direction", "currency") + Recipes.TIME
    private val DECIMAL = Regex("[0-9]+(\\.[0-9]+)?")
    private const val MAX_NUMBER = 30
    private const val KEY_LENGTH = 32

    /** The years a text can tell (contracts/recipe/reading.md §6). */
    private const val FIRST_YEAR = 2000
    private const val LAST_YEAR = 2099

    /** A text without a year is never read as further from its receipt than this (a 29 February of another year). */
    private const val MAX_YEAR_GAP_MS = 183L * 24 * 60 * 60 * 1000
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssXXX")
    private val UTC_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMddHHmm").withZone(ZoneOffset.UTC)
}
