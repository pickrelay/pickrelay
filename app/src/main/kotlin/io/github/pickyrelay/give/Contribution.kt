package io.github.pickyrelay.give

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * A contributed format as it leaves the phone (contracts/contribution.md): the words after masking, and where they
 * came from. Nothing else goes with it: no id of the phone, no version of the app, no time.
 *
 * The relay (relay/src/contribution.mjs) follows the same document, and contracts/contribution/vectors.json holds
 * both to the same answers.
 *
 * @param app the package name of the app, for a notification; null for a text
 * @param label the app's name as the phone shows it, for a notification
 * @param from the sender of a text; null for a notification
 * @param country ISO 3166-1 alpha-2, in capitals
 * @param language a BCP 47 tag
 * @param removal the mark of the removal secret ([Contributions.markOf]); the secret itself stays on the phone
 */
data class Contribution(
    val app: String?,
    val label: String?,
    val from: String?,
    val country: String,
    val language: String,
    val samples: List<Sample>,
    val removal: String,
) {
    /** @param title the title of a notification; null when it has none, and for a text */
    data class Sample(val title: String?, val text: String)

    val isText: Boolean get() = app == null

    /** The JSON the relay takes. */
    fun toJson(): JsonObject = buildJsonObject {
        put("type", Contributions.TYPE)
        put("via", if (isText) "sms" else "push")
        if (app != null) put("app", app)
        if (label != null) put("label", label)
        if (from != null) put("from", from)
        put("country", country)
        put("language", language)
        put("samples", buildJsonArray {
            for (sample in samples) {
                add(buildJsonObject {
                    // A text has no title at all; a notification says so when it has none.
                    if (!isText) put("title", sample.title?.let(::JsonPrimitive) ?: JsonNull)
                    put("text", sample.text)
                })
            }
        })
        put("removal", removal)
    }
}

object Contributions {
    const val TYPE = "contribution.v1"

    /** A request is never longer than this many bytes. */
    const val MAX_BYTES = 16 * 1024
    const val MAX_SAMPLES = 10
    const val MAX_LABEL = 60
    const val MAX_APP = 150
    const val MAX_TITLE = 200
    const val MAX_TEXT = 2000

    /** The first line of every issue a contribution becomes. */
    const val MARKER = "<!-- pickyrelay:contribution.v1 -->"

    private val FIELDS = setOf("type", "via", "app", "label", "from", "country", "language", "samples", "removal")
    private val SAMPLE_FIELDS = setOf("title", "text")
    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
    private val SENDER_NAME = Regex("[A-Za-z0-9][A-Za-z0-9 ._&-]{0,13}[A-Za-z0-9]")
    private val SHORT_NUMBER = Regex("[0-9]{3,6}")

    /** Numbers of a shape a country gives to businesses only. Korea: 15xx-xxxx, 16xx-xxxx, 18xx-xxxx. */
    private val BUSINESS_NUMBER = mapOf("KR" to Regex("1[568][0-9]{6}"))
    private val COUNTRY = Regex("[A-Z]{2}")
    private val LANGUAGE = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8}){0,3}")
    private val MARK = Regex("[0-9a-f]{64}")
    private val SECRET = Regex("[A-Za-z0-9_-]{43}")
    private val SHORT_LINK = Regex("[A-Za-z0-9]\\.[A-Za-z]{2,}/")

    /**
     * What is wrong with a contribution as JSON: the name of the first rule it breaks, in the order of
     * contracts/contribution.md §2, or null when it can be posted.
     */
    fun problem(c: JsonElement?): String? {
        if (c !is JsonObject) return "shape"
        if (c.keys.any { it !in FIELDS }) return "unknown-field"
        if (string(c["type"]) != TYPE) return "type"
        val via = string(c["via"])
        if (via != "push" && via != "sms") return "via"
        val country = string(c["country"])
        if (country == null || !COUNTRY.matches(country)) return "country"
        val language = string(c["language"])
        if (language == null || !LANGUAGE.matches(language)) return "language"
        if (via == "push") {
            val app = string(c["app"])
            if (app == null || app.length > MAX_APP || !PACKAGE.matches(app)) return "app"
            if (!isLabel(string(c["label"]))) return "label"
            if ("from" in c) return "from"
        } else {
            val from = string(c["from"])
            if (from == null || !isSender(from, country)) return "from"
            if ("app" in c) return "app"
            if ("label" in c) return "label"
        }
        val samples = c["samples"] as? JsonArray
        if (samples == null || samples.isEmpty() || samples.size > MAX_SAMPLES) return "samples"
        for (sample in samples) {
            if (sample !is JsonObject || sample.keys.any { it !in SAMPLE_FIELDS }) return "samples"
            val title = sample["title"]
            if (title != null && title !is JsonNull) {
                if (via != "push") return "title"
                val words = string(title)
                if (words == null || !isOneLine(words) || !lengthWithin(words, 1, MAX_TITLE)) return "title"
            }
            val text = string(sample["text"])
            if (text == null || !isText(text) || !lengthWithin(text, 1, MAX_TEXT)) return "text"
        }
        val removal = string(c["removal"])
        if (removal == null || !MARK.matches(removal)) return "removal"
        // What the app always hides must never leave: a link or a mail address means the words were not masked.
        val words = ArrayList<String>()
        if (via == "push") words += string(c["label"]).orEmpty()
        for (sample in samples) {
            sample as JsonObject
            string(sample["title"])?.let { words += it }
            words += string(sample["text"]).orEmpty()
        }
        if (words.any(::hasLink)) return "link"
        if (words.any(::hasMailAddress)) return "mail"
        return null
    }

    private fun string(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun isLabel(label: String?): Boolean =
        label != null && isOneLine(label) && lengthWithin(label, 1, MAX_LABEL) &&
            '`' !in label && !label.startsWith(' ') && !label.endsWith(' ')

    /** A sender that is surely no person's number (contracts/contribution.md §2-1). */
    fun isSender(from: String, country: String): Boolean {
        if (SHORT_NUMBER.matches(from)) return true
        if (SENDER_NAME.matches(from) && from.any { it in 'A'..'Z' || it in 'a'..'z' }) return true
        return BUSINESS_NUMBER[country]?.matches(from) == true
    }

    /** No control character, no line break of any kind, and no half of a UTF-16 pair. */
    fun isOneLine(text: String): Boolean = isText(text) && '\n' !in text

    /** As [isOneLine], but a line feed (U+000A) is fine: the words of a text or a notification may have lines. */
    fun isText(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val c = text[i].code
            if (c == 0x0a) {
                i++
                continue
            }
            if (c < 0x20 || c == 0x7f || c == 0x85 || c == 0x2028 || c == 0x2029) return false
            if (c in 0xd800..0xdbff) {
                val next = if (i + 1 < text.length) text[i + 1].code else 0
                if (next !in 0xdc00..0xdfff) return false
                i++
            } else if (c in 0xdc00..0xdfff) {
                return false
            }
            i++
        }
        return true
    }

    /** Lengths are counted in characters (Unicode code points), as JSON Schema counts them: an emoji is one. */
    private fun lengthWithin(text: String, min: Int, max: Int): Boolean {
        if (text.length > max * 2) return false
        return text.codePointCount(0, text.length) in min..max
    }

    /**
     * "://" anywhere, "www." in any case, or a name with a dot and a path right after it ("han.gl/x"): a short link
     * can lead to one person's parcel or bill.
     */
    fun hasLink(text: String): Boolean =
        "://" in text || text.contains("www.", ignoreCase = true) || SHORT_LINK.containsMatchIn(text)

    /**
     * A word (what stands between spaces and line feeds) with an "@" that has something before it, and after it a "."
     * that has something on both sides.
     */
    fun hasMailAddress(text: String): Boolean {
        for (word in text.split(' ', '\n')) {
            val at = word.indexOf('@')
            if (at < 1) continue
            val dot = word.indexOf('.', at + 2)
            if (dot >= 0 && dot < word.length - 1) return true
        }
        return false
    }

    /** The title of the issue a contribution becomes. */
    fun issueTitle(c: Contribution): String {
        val what = if (c.isText) c.from else "${c.label} (${c.app})"
        return "모양 기부 · Format: $what · ${c.country}"
    }

    /** The line of an issue that carries its removal mark: always its last. */
    fun markLine(mark: String): String = "- 지움 표식 · Removal mark: `$mark`"

    /**
     * The body of the issue a contribution becomes.
     *
     * @param named it is posted under the contributor's own GitHub name (by the app, never by the relay)
     */
    fun issueBody(c: Contribution, named: Boolean): String {
        val lines = ArrayList<String>()
        lines += MARKER
        if (c.isText) {
            lines += "- 종류 · Kind: 문자 · text message"
            lines += "- 보낸 번호 · Sender: `${c.from}`"
        } else {
            lines += "- 종류 · Kind: 앱 알림 · app notification"
            lines += "- 앱 · App: `${c.app}`"
            lines += "- 앱 이름 · App name: `${c.label}`"
        }
        lines += "- 나라 · Country: `${c.country}`"
        lines += "- 언어 · Language: `${c.language}`"
        c.samples.forEachIndexed { index, sample ->
            lines += ""
            lines += "### 예시 ${index + 1} · Sample ${index + 1}"
            if (sample.title != null) {
                lines += listOf("", "제목 · Title", "")
                lines += fenced(sample.title)
            }
            lines += listOf("", "내용 · Text", "")
            lines += fenced(sample.text)
        }
        lines += listOf(
            "",
            "---",
            "",
            "- 숫자는 다른 숫자로 바꾼 것이고, ○○○는 가린 낱말입니다. · Digits were replaced, and ○○○ stands for hidden words.",
            "- 올린 길 · Posted: " + if (named) "내 GitHub 이름으로 · with a GitHub name" else "이름 없이 · without a name",
            markLine(c.removal),
        )
        return lines.joinToString("\n") + "\n"
    }

    /** The words in a code block whose fence is longer than any run of backticks in them, so nothing in them is read as Markdown. */
    private fun fenced(text: String): List<String> {
        var longest = 0
        var run = 0
        for (ch in text) {
            run = if (ch == '`') run + 1 else 0
            if (run > longest) longest = run
        }
        val fence = "`".repeat(maxOf(3, longest + 1))
        return listOf(fence, text, fence)
    }

    /** A new removal secret: 32 random bytes in Base64 for URLs, without padding. Made anew for every contribution. */
    fun newSecret(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun isSecret(secret: String): Boolean = SECRET.matches(secret)

    /** The removal mark of a secret: the SHA-256 of its UTF-8 bytes, in lower-case hex. */
    fun markOf(secret: String): String =
        MessageDigest.getInstance("SHA-256").digest(secret.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
