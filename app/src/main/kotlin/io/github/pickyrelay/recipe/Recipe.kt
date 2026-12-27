package io.github.pickyrelay.recipe

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

/**
 * A recipe as its file describes it (contracts/recipe, schema 1): what to read, and how to take details out of the
 * text. It is a description, never code, and it has no field that could say where to send. A field this app does not
 * know is skipped; a value it does not know makes the whole recipe unreadable ([Recipes.load]).
 */
@Serializable
data class Recipe(
    val schema: Int,
    val id: String,
    val version: Int,
    val name: Map<String, String>,
    val description: Map<String, String>? = null,
    /** Shown in place of [description] by an edition that reads no texts. */
    val descriptionApps: Map<String, String>? = null,
    /** ISO 3166-1 codes; empty for a recipe that works in every country. */
    val country: List<String>,
    val category: String,
    val readiness: Readiness,
    /** The rows of the list the person chooses from (banks). Empty when the sources themselves are chosen. */
    val institutions: List<Institution> = emptyList(),
    val sources: Sources,
    val parse: List<Rule>,
    val numberFormat: NumberFormat? = null,
    val timeZone: String? = null,
    val output: String,
)

/** raw: the original text is passed on. draft: a rule not checked against real texts. parsed: a checked rule. */
@Serializable
enum class Readiness {
    @SerialName("raw") RAW,
    @SerialName("draft") DRAFT,
    @SerialName("parsed") PARSED,
}

@Serializable
enum class Channel {
    @SerialName("sms") SMS,
    @SerialName("push") PUSH,
}

@Serializable
enum class SenderMatch {
    @SerialName("exact") EXACT,
    @SerialName("dltHeader") DLT_HEADER,
    @SerialName("prefixTag") PREFIX_TAG,
}

/**
 * A row of the list of institutions.
 *
 * @param sameAs for a second row that is the same institution to a server: the id of the row whose name events carry
 */
@Serializable
data class Institution(
    val id: String,
    val name: Map<String, String>,
    val howToTurnOn: Map<String, String>? = null,
    val sameAs: String? = null,
)

@Serializable
data class Sources(val sms: List<SmsSource> = emptyList(), val push: List<PushSource> = emptyList())

/**
 * One place a recipe reads: the texts of a sender, or the notifications of an app.
 *
 * @property institution the row of [Recipe.institutions] it belongs to; null in a recipe without rows
 * @property readiness how far this source is read, when it differs from the recipe's: an app whose notifications are
 *   passed on as they are, in a recipe that reads amounts elsewhere
 */
sealed interface RecipeSource {
    val label: String
    val institution: String?
    val readiness: Readiness?
    val filter: Filter?
}

/** Words that pick the texts a recipe needs. Never a limit of the app: what the person chose by hand still goes. */
@Serializable
data class Filter(val include: List<String>? = null, val exclude: List<String>? = null)

@Serializable
data class SmsSource(
    val from: String,
    val senderMatch: SenderMatch,
    override val label: String,
    val basis: String,
    override val institution: String? = null,
    override val readiness: Readiness? = null,
    override val filter: Filter? = null,
) : RecipeSource

/**
 * @param labels the app's name in the languages where it is another than [label] (카카오톡 for KakaoTalk)
 * @param home the country of the app's maker: a phone of that country lists the app first among those of its recipe
 * @param title for apps that carry many channels: only notifications with this title; null for every title
 */
@Serializable
data class PushSource(
    val app: String,
    override val label: String,
    val labels: Map<String, String>? = null,
    val home: String? = null,
    val title: String?,
    val basis: String,
    val signingCertSha256: String?,
    val until: String?,
    val replacedBy: String?,
    override val institution: String? = null,
    override val readiness: Readiness? = null,
    override val filter: Filter? = null,
) : RecipeSource

/**
 * A rule that takes details out of a text (contracts/recipe/reading.md).
 *
 * @param fields which group of [pattern] holds which field
 * @param set fields that are the same for every text the rule reads
 * @param reject words that must not be anywhere outside the counterparty: such a text gets no details at all
 * @param rejectIn words a field must not hold: then this rule does not fit and the next is tried
 * @param readiness parsed makes the event's confidence high; a draft, or nothing, low
 * @param pii which field holds a name, a phone number, an address or an account: what is hidden when a format is
 *   contributed (give/Giving). Reading does not use it
 */
@Serializable
data class Rule(
    val id: String,
    val version: Int,
    val institution: String? = null,
    val via: List<Channel>,
    val pattern: String,
    val fields: Map<String, Int>,
    val set: Map<String, String> = emptyMap(),
    val reject: List<String>,
    val rejectIn: Map<String, List<String>> = emptyMap(),
    val readiness: Readiness? = null,
    val pii: Map<String, String> = emptyMap(),
)

@Serializable
data class NumberFormat(val group: String?, val decimal: String?)

/** The text of [texts] for [locale]: its language, else English, else any. */
fun localized(texts: Map<String, String>?, locale: Locale): String? {
    if (texts.isNullOrEmpty()) return null
    return texts[locale.toLanguageTag()] ?: texts[locale.language] ?: texts["en"] ?: texts.values.first()
}

/**
 * The name of a source as lists show it to a person who reads [locale]: an app's name of that language where the
 * recipe gives one, else its [RecipeSource.label]. Unlike [localized] it never takes the name of another language:
 * the label is the name for every language that has none of its own.
 */
fun RecipeSource.name(locale: Locale): String {
    val names = (this as? PushSource)?.labels ?: return label
    return names[locale.toLanguageTag()] ?: names[locale.language] ?: label
}

/** The id events carry for the row [row]: the row it is the same as, or itself. */
fun Recipe.institutionCode(row: String?): String? {
    if (row == null) return null
    return institutions.firstOrNull { it.id == row }?.sameAs ?: row
}
