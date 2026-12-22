package io.github.pickrelay.bank

import com.google.re2j.Pattern
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.OffsetDateTime

/** Files bundled in the app (src/main/resources/pickrelay), read without UI or Context, so unit tests can read them. */
internal object RuleResources {
    /** Unknown keys are rejected, so a rule is never used half-understood (adding a key means raising the schema). */
    val json: Json = Json { ignoreUnknownKeys = false }

    fun text(name: String): String =
        (RuleResources::class.java.classLoader?.getResourceAsStream("pickrelay/$name") ?: error("pickrelay/$name")).use { it.readBytes().toString(Charsets.UTF_8) }
}

@Serializable
data class RuleSource(val bank: String, val via: String, val source: String)

/** Capture group numbers in the pattern. Every field that is set must use a different group. */
@Serializable
data class RuleFields(
    val year: Int? = null,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val mask: Int,
    val amount: Int,
    val name: Int,
    val balance: Int? = null,
) {
    val all: List<Int> get() = listOfNotNull(year, month, day, hour, minute, mask, amount, name, balance)
}

/**
 * One rule. The pattern must match the **whole** text, flattened to one line (SmsText.flatten). List in [via] only the
 * channels on which this shape has been seen. A changed shape gets a new number in [id] (nh-1 → nh-2), so the rule id
 * that a reading carries always names one exact pattern.
 */
class BankRule internal constructor(
    val id: String,
    val bank: String,
    val via: Set<MessageVia>,
    val pattern: String,
    val fields: RuleFields,
    internal val compiled: Pattern,
    val input: RuleInput = RuleInput.TEXT,
)

/**
 * A rule file: the one bundled in the app (resources/pickrelay/rules.json) or a downloaded one (RuleStore), whichever
 * has the higher version. Only files that pass [parse] are used; it checks the shape, that banks/senders/apps are in
 * the bundled bank list, pattern length/size/compilation, group numbers, and the tests inside the file.
 */
class RuleBook private constructor(
    val version: Int,
    val rules: List<BankRule>,
    val dropWords: List<String>,
    private val enabled: Set<RuleSource>,
) {
    internal class DropSample(val bank: String, val via: MessageVia, val message: BankText, val at: Long)

    /** Texts from the file's tests that are expected to be dropped */
    internal var dropSamples: List<DropSample> = emptyList()
        private set

    private val byBank: Map<String, List<BankRule>> = rules.groupBy { it.bank }

    fun rulesFor(bank: Bank, via: MessageVia): List<BankRule> = byBank[bank.code].orEmpty().filter { via in it.via }

    fun isEnabled(bank: Bank, via: MessageVia, source: String): Boolean = RuleSource(bank.code, code(via), source) in enabled

    @Serializable
    private data class RuleJson(val id: String, val bank: String, val via: List<String>, val note: String = "", val input: String = "text", val pattern: String, val fields: RuleFields)

    @Serializable
    private data class Expect(
        val kind: String,
        val ruleId: String? = null,
        val amount: Long? = null,
        val name: String? = null,
        val mask: String? = null,
        val balance: Long? = null,
    )

    @Serializable
    private data class TestJson(
        val bank: String,
        val via: String,
        val at: String,
        val text: String,
        val title: String = "",
        val short: String = "",
        val lines: String = "",
        val expect: Expect,
    ) {
        val message: BankText get() = BankText(text, title, short, lines)
    }

    @Serializable
    private data class File(
        val schema: Int,
        val version: Int,
        val enabled: List<RuleSource>,
        val rules: List<RuleJson>,
        val dropWords: List<String>,
        val tests: List<TestJson>,
    )

    companion object {
        const val SCHEMA = 1
        const val MAX_BYTES = 200 * 1024
        const val MAX_RULES = 200
        const val MAX_DROP_WORDS = 30
        const val MAX_TESTS = 1000

        private val ID = Regex("([a-z]{2,10})-[1-9][0-9]{0,2}")

        /** The rules bundled in the app, for when there is no downloaded file or it cannot be used. */
        val bundled: RuleBook by lazy { parse(RuleResources.text("rules.json")) }

        @Volatile private var active: RuleBook? = null

        /**
         * Loads the stored downloaded rules; until the app sets it (e.g. to RuleStore.load) there are none.
         * Called once, on first use.
         */
        @Volatile var loader: () -> RuleBook? = { null }

        /** The rules in use: the higher version of downloaded and bundled (so an app update with newer rules wins). */
        val current: RuleBook
            get() = active ?: synchronized(this) { active ?: newer(runCatching { loader() }.getOrNull()).also { active = it } }

        private fun newer(loaded: RuleBook?): RuleBook = if (loaded != null && loaded.version > bundled.version) loaded else bundled

        /** Switches to new rules that passed the checks, only if their version is higher. */
        fun install(book: RuleBook): Boolean = synchronized(this) {
            if (book.version <= current.version) return false
            active = book
            true
        }

        internal fun resetForTest() = synchronized(this) {
            active = null
            loader = { null }
        }

        /**
         * Whether [book] still reads none of the bundled "must drop" texts as a deposit (for example a rule whose
         * name group swallows a withdrawal). The tests inside a file are chosen by whoever made it, so the app checks
         * its own as well.
         */
        fun keepsDrops(book: RuleBook): Boolean = bundled.dropSamples.all { d ->
            Bank.ofCode(d.bank)?.let { BankRules.readWith(book, it, d.message, d.at, d.via) !is SmsReading.Deposit } ?: true
        }

        fun code(via: MessageVia): String = if (via == MessageVia.SMS) "sms" else "push"

        private fun via(code: String): MessageVia = when (code) {
            "sms" -> MessageVia.SMS
            "push" -> MessageVia.PUSH
            else -> throw IllegalArgumentException("via $code")
        }

        /** Throws if anything in the file is wrong; a file is never used in part. */
        fun parse(json: String, banks: List<Bank> = Bank.entries): RuleBook {
            require(json.length <= MAX_BYTES && json.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "too big" }
            val f = RuleResources.json.decodeFromString(File.serializer(), json)
            require(f.schema == SCHEMA) { "schema ${f.schema}" }
            require(f.version >= 1) { "version" }
            require(f.rules.size in 1..MAX_RULES && f.tests.size <= MAX_TESTS) { "size" }
            val bankOf = banks.associateBy { it.code }
            for (s in f.enabled) {
                val b = requireNotNull(bankOf[s.bank]) { "enabled bank ${s.bank}" }
                require(s.source in if (via(s.via) == MessageVia.SMS) b.senders else b.apps) { "enabled source ${s.source}" }
            }
            require(f.enabled.isNotEmpty() && f.enabled.toSet().size == f.enabled.size) { "enabled" }
            // An empty or one-letter word would drop almost every text
            require(f.dropWords.size <= MAX_DROP_WORDS && f.dropWords.all { it.length in 2..20 && it == it.trim() }) { "dropWords" }
            require(f.rules.map { it.id }.toSet().size == f.rules.size) { "duplicate id" }
            val rules = f.rules.map { r ->
                require(ID.matchEntire(r.id)?.groupValues?.get(1) == r.bank && r.bank in bankOf) { "id ${r.id}" }
                require(r.via.isNotEmpty() && r.via.toSet().size == r.via.size) { "via ${r.id}" }
                val input = requireNotNull(RuleInput.of(r.input)) { "input ${r.id}" }
                // An SMS has only the text, no title or other parts
                require(input == RuleInput.TEXT || r.via == listOf("push")) { "input ${r.id}" }
                val compiled = RuleRegex.compile(r.pattern)
                val g = r.fields.all
                require(g.toSet().size == g.size && g.all { it in 1..compiled.groupCount() }) { "fields ${r.id}" }
                BankRule(r.id, r.bank, r.via.mapTo(LinkedHashSet(), ::via), r.pattern, r.fields, compiled, input)
            }
            val book = RuleBook(f.version, rules, f.dropWords.toList(), f.enabled.toSet())
            runTests(book, f.tests, bankOf)
            book.dropSamples = f.tests.filter { it.expect.kind == "drop" }.map { DropSample(it.bank, via(it.via), it.message, OffsetDateTime.parse(it.at).toInstant().toEpochMilli()) }
            return book
        }

        /**
         * Runs the tests inside the file. All must pass, and for each rule and each channel it reads there must be at
         * least one deposit read by that rule and at least one dropped text of the same bank on that channel.
         */
        private fun runTests(book: RuleBook, tests: List<TestJson>, bankOf: Map<String, Bank>) {
            val proven = HashSet<Pair<String, String>>()
            val dropped = HashSet<Pair<String, String>>()
            for ((n, t) in tests.withIndex()) {
                val bank = requireNotNull(bankOf[t.bank]) { "test $n bank" }
                val e = t.expect
                val at = OffsetDateTime.parse(t.at).toInstant().toEpochMilli()
                val r = BankRules.readWith(book, bank, t.message, at, via(t.via))
                val ok = when (e.kind) {
                    "deposit" -> r is SmsReading.Deposit && r.deposit.let { d ->
                        d.ruleId == e.ruleId && d.amount == e.amount && d.name == e.name && d.mask == e.mask && d.balance == e.balance
                    }
                    "drop" -> r is SmsReading.Drop
                    "unknown" -> r == SmsReading.Unknown
                    else -> false
                }
                require(ok) { "test $n (${t.bank} ${t.via})" }
                if (r is SmsReading.Deposit) proven += r.deposit.ruleId to t.via
                if (r is SmsReading.Drop) dropped += t.bank to t.via
            }
            for (r in book.rules) for (v in r.via) {
                require((r.id to code(v)) in proven) { "no deposit test for ${r.id} ${code(v)}" }
                require((r.bank to code(v)) in dropped) { "no drop test for ${r.bank} ${code(v)}" }
            }
        }
    }
}
