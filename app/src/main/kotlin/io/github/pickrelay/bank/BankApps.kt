package io.github.pickrelay.bank

/**
 * Bank apps whose notifications the rules may read: packages in the bundled bank list (Bank.apps) that the rule file
 * enables for notifications. Other packages give null, so find the bank here before reading a notification with the
 * rules. Notification text is read only with the rules marked for notifications (BankRules.readFor, MessageVia.PUSH).
 */
object BankApps {
    fun bankOf(packageName: String?): Bank? =
        packageName?.let { p -> Bank.entries.firstOrNull { p in it.apps && RuleBook.current.isEnabled(it, MessageVia.PUSH, p) } }

    val packages: Set<String> get() = Bank.entries.flatMapTo(LinkedHashSet()) { b -> b.apps.filter { RuleBook.current.isEnabled(b, MessageVia.PUSH, it) } }
}
