package io.github.pickrelay.bank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assume.assumeTrue
import java.time.OffsetDateTime

/**
 * Vector files: invented sample bank messages with the reading each one must give, kept in
 * `src/test/resources/bank-vectors/`. A test whose file is missing is skipped (org.junit.Assume), not failed. The
 * same behaviour is also checked with the tests inside the bundled rules.json and with small invented texts.
 *
 * The bank files are nh.json, kb.json, woori.json and ibk.json, each `{"cases": [ … ]}`. A case has:
 *  - `id` (unique in its file), `sender` (the number the text came from; for a notification, a number of the bank
 *    whose app sent it, as that is how the tests find the bank), `body`, `receivedAt` (ISO-8601 with an offset), and
 *    `via`: missing or "sms" for a text, "push" for a notification from the bank's app;
 *  - `expect.kind`: deposit, drop, unknown or not-bank. A deposit also gives `sender` (the bank's main number),
 *    `bank` (its code), `mask`, `amount`, `name`, `balance` (null when the message hides it or gives none), `smsTime`
 *    (yyyyMMddHHmm, Korea time), `ruleId`, and `"foreign": true` when the text may come from abroad. A drop gives
 *    `why`, a [DropWhy] code.
 * BankRulesVectorsTest also looks up cases by id: in nh.json nh-time-too-far (a deposit of 352-****-1234-56 whose
 * time is too far off), nh-withdrawal, nh-deposit-cancel, nh-deposit-scheduled, nh-international and
 * nh-app-push-deposit; in ibk.json ibk-wrong-year (a deposit of 123***45678901 with a wrong printed year) and
 * ibk-withdrawal; in woori.json woori-app-push-deposit, woori-push-shape-by-sms and woori-sms-shape-by-push.
 * SmsTimeTest reads year.json (its shape is described there). Every value must be invented: no real names, account
 * numbers or phone numbers.
 */
object Vectors {
    /** Where [name] is looked for on the test class path: "nh" and "nh.json" both give `bank-vectors/nh.json`. */
    fun path(name: String): String = "bank-vectors/" + if (name.endsWith(".json")) name else "$name.json"

    /** The text of the vector file [name], or null while that file is not in this repository. */
    fun load(name: String): String? = Vectors::class.java.classLoader?.getResource(path(name))?.readText()

    /**
     * The `cases` of the vector file [name]. Call it first in a test: while the file is missing, it skips the test
     * instead of failing it.
     */
    fun cases(name: String): List<JsonObject> {
        val data = load(name)
        assumeTrue("${path(name)} is not in this repository yet", data != null)
        return Json.parseToJsonElement(data!!).jsonObject.getValue("cases").jsonArray.map { it.jsonObject }
    }

    /** An ISO-8601 time with an offset, such as 2026-11-28T22:30:00+09:00, in epoch milliseconds. */
    fun iso(s: String): Long = OffsetDateTime.parse(s).toInstant().toEpochMilli()
}
