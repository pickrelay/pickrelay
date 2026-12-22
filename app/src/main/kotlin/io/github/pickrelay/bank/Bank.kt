package io.github.pickrelay.bank

import kotlinx.serialization.Serializable

/**
 * A bank whose texts and app notifications BankRules can read. The **list bundled in the app**
 * (resources/pickrelay/banks.json) is the limit: a rule file can turn on only senders and apps from it (RuleBook), so
 * even a faulty downloaded file cannot make texts from other numbers, or notifications from other apps, count as a
 * bank's. New numbers, apps and banks join the list only with an app update. [code] names the bank in rule files, and
 * its rule ids start with it (nh-1, nh-2).
 *
 * [sender] is the bank's **main number**: every deposit read for this bank carries it as its sender. [alsoFrom] are
 * other numbers the same bank sends from: their texts are read as that bank's too, and their deposits carry [sender].
 * [apps] are the package names of the bank's apps whose notifications may be read.
 * (KB deposit texts also come from 1644-9999. NH 1544-2100 / 1661-2100 and Woori 1599-5000 are left out: only
 * verification codes and notices come from them.)
 */
@Serializable
data class Bank(val code: String, val label: String, val sender: String, val alsoFrom: List<String>, val apps: List<String>) {
    /** All sender numbers of this bank */
    val senders: List<String> get() = listOf(sender) + alsoFrom

    companion object {
        val entries: List<Bank> by lazy { BankCatalog.parse(RuleResources.text("banks.json")) }

        fun ofCode(code: String): Bank? = entries.firstOrNull { it.code == code }
    }
}

/** Reads and checks the bundled bank list. A faulty list throws (a unit test can catch that before a release). */
internal object BankCatalog {
    @Serializable
    private data class File(val schema: Int, val banks: List<Bank>)

    fun parse(json: String): List<Bank> {
        val f = RuleResources.json.decodeFromString(File.serializer(), json)
        require(f.schema == 1 && f.banks.isNotEmpty()) { "schema" }
        for (b in f.banks) {
            require(CODE.matches(b.code) && b.label.isNotBlank()) { "bank ${b.code}" }
            require(b.senders.all { SENDER.matches(it) }) { "sender ${b.code}" }
            require(b.apps.all { PACKAGE.matches(it) }) { "app ${b.code}" }
        }
        fun unique(xs: List<String>) = xs.size == xs.toSet().size
        require(unique(f.banks.map { it.code }) && unique(f.banks.flatMap { it.senders }) && unique(f.banks.flatMap { it.apps })) { "duplicate" }
        return f.banks
    }

    private val CODE = Regex("[a-z]{2,10}")
    /** Only Korean 8-digit service numbers (starting 15, 16 or 18): a personal number cannot be put on the list. */
    private val SENDER = Regex("1[568][0-9]{6}")
    private val PACKAGE = Regex("[a-zA-Z][a-zA-Z0-9_]*([.][a-zA-Z0-9_]+)+")
}

/**
 * Sender number → bank. Only digits are compared, after +82 and 0082 become 0. A service number such as 1588…
 * gains a leading 0 when it comes with the country code (+82 1588… → 01588…), so it also counts with that 0.
 * Only an exact match counts, not a number that merely contains one (0215882100 and so on).
 */
object BankSenders {
    fun normalize(address: String): String {
        val t = address.trim()
        val digits = t.filter { it in '0'..'9' }
        return when {
            t.startsWith("+82") -> "0" + digits.removePrefix("82")
            digits.startsWith("0082") -> "0" + digits.removePrefix("0082")
            else -> digits
        }
    }

    /**
     * Whether the sender number as received is in international form: trimmed, it starts with `+` or `00` (checked
     * **before** [normalize] turns `+82`/`0082` into a domestic number). Such a text may come from abroad even if it
     * matches a bank number (`+82 1588-2100`), so its deposit is only marked [ParsedDeposit.foreign], not dropped.
     */
    fun isInternationalForm(address: String?): Boolean {
        val t = address?.trim() ?: return false
        return t.startsWith("+") || t.startsWith("00")
    }

    fun bankOf(address: String?): Bank? {
        if (address.isNullOrBlank()) return null
        val n = normalize(address)
        if (n.isEmpty()) return null
        return Bank.entries.firstOrNull { b -> b.senders.any { (n == it || n == "0$it") && RuleBook.current.isEnabled(b, MessageVia.SMS, it) } }
    }

    fun isBank(address: String?): Boolean = bankOf(address) != null
}
