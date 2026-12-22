package io.github.pickrelay.bank

import com.google.re2j.Matcher

/** The result of reading one message. Rule file tests name it in `expect.kind`: deposit, drop or unknown. */
sealed interface SmsReading {
    /**
     * The account read from the message (bank and masked number), or null. Set for a deposit, and for a drop that
     * came after a deposit rule matched (for example when the time in the message is too far off).
     */
    val account: MaskedAccount? get() = null

    data class Deposit(val deposit: ParsedDeposit) : SmsReading {
        override val account: MaskedAccount get() = MaskedAccount(deposit.bank, deposit.mask)
    }

    /**
     * Dropped. [account] is set only when a deposit rule matched before the drop. When no rule matches (for example
     * a withdrawal or a cancelled deposit), the account is not read.
     */
    data class Drop(val why: DropWhy, override val account: MaskedAccount? = null) : SmsReading
    /** From a bank, but in a shape no rule reads, and nothing drops it. */
    data object Unknown : SmsReading
    /** The sender is not an enabled bank number ([BankSenders.bankOf]), so the body was not read. */
    data object NotBank : SmsReading
}

/**
 * How a text came in: as an SMS (the bank is known from the sender number) or as a bank app notification (from its
 * package name). Each rule says which of these it is for, and only those rules are tried, so a rule written for
 * notifications cannot wrongly match an SMS, or the other way round.
 */
enum class MessageVia { SMS, PUSH }

/** The account read from a message: the bank, and the masked number exactly as the message prints it. */
data class MaskedAccount(val bank: Bank, val mask: String)

enum class DropWhy(val code: String) {
    WITHDRAWAL("withdrawal"),
    CANCEL("cancel"),
    CORRECTION("correction"),
    SCHEDULED("scheduled"),
    INTERNATIONAL("international"),
    TIME("time"),
    /** A drop word added by the rule file */
    EXTRA("extra"),
}

/** The values read from a deposit message. */
data class ParsedDeposit(
    val sender: String,
    val bank: Bank,
    val mask: String,
    val amount: Long,
    val name: String,
    val balance: Long?,
    val smsTime: String,
    val receivedAt: Long,
    val ruleId: String,
    /**
     * May have been sent from abroad. Only [BankRules.read] sets it, for an SMS whose original sender number is in
     * international form or whose body says 국제·국외·해외 발신. Always false for bank app notifications.
     */
    val foreign: Boolean = false,
)

/**
 * Reads bank texts. The rules are in the rule file ([RuleBook]); this object holds the order of reading and the
 * **safety checks no rule can change**: drop words, masked number, amount, name and time.
 */
object BankRules {

    /**
     * Reads one SMS: finds the bank by the sender number, then reads with the SMS rules. A deposit is marked
     * [ParsedDeposit.foreign], not dropped, when the original sender number is in international form
     * ([BankSenders.isInternationalForm]) or the body has a foreign-sender mark ([SmsText.hasForeignMark]).
     */
    fun read(sender: String?, body: String, receivedAt: Long): SmsReading {
        val bank = BankSenders.bankOf(sender) ?: return SmsReading.NotBank
        val reading = readFor(bank, body, receivedAt, MessageVia.SMS)
        if (reading !is SmsReading.Deposit) return reading
        val foreign = BankSenders.isInternationalForm(sender) || SmsText.hasForeignMark(body)
        return if (foreign) SmsReading.Deposit(reading.deposit.copy(foreign = true)) else reading
    }

    /**
     * Reads a text whose bank is already known, trying only the rules for [via]. For a bank app notification, find
     * the bank from the package name first ([BankApps.bankOf]).
     */
    fun readFor(bank: Bank, body: String, receivedAt: Long, via: MessageVia): SmsReading = readFor(bank, BankText(body), receivedAt, via)

    fun readFor(bank: Bank, message: BankText, receivedAt: Long, via: MessageVia): SmsReading {
        val book = RuleBook.current
        return try {
            readWith(book, bank, message, receivedAt, via)
        } catch (e: RuntimeException) {
            // If downloaded rules throw unexpectedly, fall back to the bundled ones: a crash here would stop reading
            if (book === RuleBook.bundled) throw e
            readWith(RuleBook.bundled, bank, message, receivedAt, via)
        }
    }

    internal fun readWith(book: RuleBook, bank: Bank, body: String, receivedAt: Long, via: MessageVia): SmsReading =
        readWith(book, bank, BankText(body), receivedAt, via)

    /** Reads with the given rule file; used to check a new rule file before it is used (RuleBook.parse). */
    internal fun readWith(book: RuleBook, bank: Bank, message: BankText, receivedAt: Long, via: MessageVia): SmsReading {
        if (SmsText.isInternational(message.all)) return SmsReading.Drop(DropWhy.INTERNATIONAL)
        fun flat(input: RuleInput): String? = SmsText.flatten(message.part(input)).takeIf { it.isNotEmpty() && it.length <= SmsText.MAX_LENGTH }
        for (rule in book.rulesFor(bank, via)) {
            val text = flat(rule.input) ?: continue
            val m = RuleRegex.matchEntire(rule.compiled, text) ?: continue
            val f = fieldsOf(rule, m) ?: continue
            if (!f.valid()) continue
            val account = MaskedAccount(bank, f.mask)
            // Drop if the text outside the name has 출금·취소·정정·예정; letters inside a name (as in '이예정') do not count.
            val rest = text.removeRange(f.nameStart, f.nameEnd)
            val why = if (rule.input == RuleInput.TEXT) dropWhy(rest, book)
            else {
                // Non-text rules also check the other parts, not to miss a 출금 in the text. '입출금' is not a withdrawal.
                dropWhy(withoutBoth(rest), book)
                    ?: RuleInput.entries.filter { it != rule.input }.firstNotNullOfOrNull { dropWhy(withoutBoth(SmsText.flatten(otherThan(message, rule.input, it))), book) }
            }
            why?.let { return SmsReading.Drop(it, account) }
            val time = SmsTime.resolve(f.year, f.month, f.day, f.hour, f.minute, receivedAt)
                ?: return SmsReading.Drop(DropWhy.TIME, account)
            return SmsReading.Deposit(
                ParsedDeposit(
                    sender = bank.sender,
                    bank = bank,
                    mask = f.mask,
                    amount = f.amount!!,
                    name = f.name,
                    balance = f.balance,
                    smsTime = time.smsTime,
                    receivedAt = receivedAt,
                    ruleId = rule.id,
                ),
            )
        }
        val main = flat(RuleInput.TEXT) ?: return SmsReading.Unknown
        return dropWhy(main, book)?.let { SmsReading.Drop(it) } ?: SmsReading.Unknown
    }

    private fun withoutBoth(text: String): String = text.replace("입출금", "")

    /**
     * The [other] part, or "" when that text is already in the part the rule read: that part was checked without the
     * name, and the name must not cause a drop. The joined title+text part is checked as its two pieces instead.
     */
    private fun otherThan(message: BankText, read: RuleInput, other: RuleInput): String {
        if (other == RuleInput.TITLE_TEXT) return ""
        if (read == RuleInput.TITLE_TEXT && (other == RuleInput.TITLE || other == RuleInput.TEXT)) return ""
        val part = message.part(other)
        return if (part == message.part(read)) "" else part
    }

    private val DROP_WORDS = listOf(
        "출금" to DropWhy.WITHDRAWAL,
        "취소" to DropWhy.CANCEL,
        "정정" to DropWhy.CORRECTION,
        "예정" to DropWhy.SCHEDULED,
    )

    /** The words fixed in the app come first; a rule file can only add words. */
    private fun dropWhy(text: String, book: RuleBook): DropWhy? =
        DROP_WORDS.firstOrNull { text.contains(it.first) }?.second ?: DropWhy.EXTRA.takeIf { book.dropWords.any(text::contains) }

    /**
     * The fields of one rule's match, or null (as if it did not match) when a date or time is not a number or a
     * required group is empty, so a wrong rule file cannot crash the app.
     */
    private fun fieldsOf(rule: BankRule, m: Matcher): Fields? {
        val g = rule.fields
        fun int(i: Int): Int? = m.group(i)?.toIntOrNull()
        return Fields(
            year = g.year?.let { int(it) ?: return null },
            month = int(g.month) ?: return null,
            day = int(g.day) ?: return null,
            hour = int(g.hour) ?: return null,
            minute = int(g.minute) ?: return null,
            mask = m.group(g.mask) ?: return null,
            amount = parseAmount(m.group(g.amount) ?: return null),
            name = (m.group(g.name) ?: return null).trim(),
            balanceText = g.balance?.let { m.group(it) },
            nameStart = m.start(g.name),
            nameEnd = m.end(g.name),
        )
    }

    /** For tests: each rule's id and pattern. */
    internal val patterns: List<Pair<String, String>> get() = RuleBook.current.rules.map { it.id to it.pattern }

    /** The ids of all rules in use now ([RuleBook.current]). */
    val ruleIds: List<String> get() = RuleBook.current.rules.map { it.id }

    private class Fields(
        val year: Int?, val month: Int, val day: Int, val hour: Int, val minute: Int,
        val mask: String, val amount: Long?, val name: String, val balanceText: String?,
        val nameStart: Int, val nameEnd: Int,
    ) {
        /** The balance came masked with '*', so its value is unknown (null). */
        val balanceMasked: Boolean = balanceText?.contains('*') == true
        val balance: Long? = if (balanceMasked) null else balanceText?.let { parseSigned(it) }

        /** The masked number has a '*' and 4+ visible digits, the amount is 1 or more, the name has a letter. */
        fun valid(): Boolean =
            amount != null && amount > 0 &&
                mask.length <= 30 && mask.contains('*') && mask.count { it in '0'..'9' } >= 4 &&
                name.isNotEmpty() && name.length <= 40 && name.any { Character.isLetter(it) } &&
                // If the balance group misses, the lazy name can swallow " 잔액…"; such a reading counts as no match
                !name.contains("잔액") &&
                (balanceText == null || balanceMasked || balance != null)
    }

    private fun parseAmount(s: String): Long? = s.replace(",", "").toLongOrNull()?.takeIf { it in 0..MAX_WON }

    private fun parseSigned(s: String): Long? = s.replace(",", "").toLongOrNull()?.takeIf { it in -MAX_WON..MAX_WON }

    private const val MAX_WON = 10_000_000_000_000L
}
