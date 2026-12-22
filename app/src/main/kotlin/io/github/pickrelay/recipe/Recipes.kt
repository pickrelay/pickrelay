package io.github.pickrelay.recipe

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.DateTimeException
import java.time.ZoneId

/** A rule with its pattern compiled. [institution]: the id events carry for it, or null when the source's is used. */
class LoadedRule internal constructor(val rule: Rule, internal val pattern: Pattern, internal val institution: String?)

/**
 * A recipe this app can read, ready to read with.
 *
 * @param json the recipe as it stands in the list, kept so that it can be stored again unchanged
 */
class LoadedRecipe internal constructor(
    val recipe: Recipe,
    val json: JsonObject,
    internal val rules: List<LoadedRule>,
    internal val zone: ZoneId?,
) {
    val id: String get() = recipe.id

    /** Whether some rule of it takes details out of texts ("Reads amounts"); else it passes the original text on. */
    val readsDetails: Boolean get() = recipe.output != Recipes.RAW
}

object Recipes {
    /** The recipe shape this app reads. A recipe with another number is skipped. */
    const val SCHEMA = 1
    const val TRANSACTION = "transaction.v1"
    const val RAW = "raw.v1"

    /** Fields a rule can never set: the app fills them in, and the institution comes from the rows of the recipe. */
    private val RESERVED = setOf("type", "rule", "ruleVersion", "confidence", "dedupeKey", "extra", "institution")
    internal val TIME = setOf("year", "month", "day", "hour", "minute", "second")
    private val TIME_NEEDED = listOf("month", "day", "hour", "minute")

    /** Fields that are read from the text, so `set` cannot hold them. */
    private val FROM_TEXT = setOf("amount", "balance", "counterparty", "accountMask") + TIME

    /** Fields that are the same for every text of a rule, so `fields` cannot hold them. */
    private val FIXED = setOf("direction", "currency")
    private val DIRECTIONS = setOf("in", "out", "payment")
    private val CURRENCY = Regex("[A-Z]{3}")
    private val ID = Regex("[a-z]{2,10}(\\.[a-z0-9]+){1,4}")
    private val ROW = Regex("[a-z][a-z0-9-]{0,39}")
    private val FIELD = Regex("[a-z][A-Za-z0-9]*")
    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    internal val json = Json { ignoreUnknownKeys = true }

    private fun fieldName(name: String): Boolean = FIELD.matches(name) && name !in RESERVED

    /** The `schema` number of a recipe in a list; null when it has none. */
    fun schemaOf(element: JsonElement): Int? = ((element as? JsonObject)?.get("schema") as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    /** The `id` of a recipe in a list, whatever its schema; null when it has none. */
    fun idOf(element: JsonElement): String? =
        ((element as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ID.matches(it) }

    /**
     * The recipe, or null when this app cannot read it: another schema, a value it does not know, a pattern RE2 does
     * not take, or something that does not hang together. Such a recipe is skipped; nothing of it is used.
     */
    fun load(element: JsonElement): LoadedRecipe? {
        if (element !is JsonObject || schemaOf(element) != SCHEMA) return null
        val recipe = try {
            json.decodeFromJsonElement(Recipe.serializer(), element)
        } catch (e: IllegalArgumentException) {
            // A SerializationException is one too: a missing field, a wrong type, a value of a list we do not know.
            return null
        }
        return try {
            check(recipe, element)
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: PatternSyntaxException) {
            null
        } catch (e: StackOverflowError) {
            // A pattern nested too deep for the regex compiler.
            null
        }
    }

    private fun check(r: Recipe, json: JsonObject): LoadedRecipe {
        require(ID.matches(r.id) && r.version >= 1)
        require(!r.name["en"].isNullOrBlank())
        require(r.country.all { it.length == 2 && it.all { c -> c in 'A'..'Z' } })
        require(r.sources.sms.isNotEmpty() || r.sources.push.isNotEmpty())
        // Only raw and transactions are read so far; how a message.v1 is made is not written down yet.
        when (r.output) {
            RAW -> require(r.readiness == Readiness.RAW && r.parse.isEmpty())
            TRANSACTION -> require(r.readiness != Readiness.RAW && r.parse.isNotEmpty())
            else -> throw IllegalArgumentException("unknown output")
        }
        r.numberFormat?.let {
            val group = it.group.orEmpty()
            val decimal = it.decimal.orEmpty()
            require(group.length <= 1 && decimal.length <= 1 && (group.isEmpty() || group != decimal))
        }

        val rows = r.institutions.associateBy { it.id }
        require(rows.size == r.institutions.size && rows.keys.all { ROW.matches(it) })
        for (row in r.institutions) {
            require(!row.name["en"].isNullOrBlank())
            row.sameAs?.let { other -> require(other != row.id && rows[other]?.sameAs == null && other in rows) }
        }
        fun rowOk(row: String?) = if (rows.isEmpty()) row == null || ROW.matches(row) else row != null && row in rows
        for (s in r.sources.sms) {
            // How a signature in front of the text names its sender (prefixTag) is not written down yet.
            require(s.from.isNotBlank() && s.label.isNotBlank() && s.senderMatch != SenderMatch.PREFIX_TAG && rowOk(s.institution))
        }
        for (s in r.sources.push) require(PACKAGE.matches(s.app) && s.label.isNotBlank() && rowOk(s.institution))

        val zone = r.timeZone?.let {
            try {
                ZoneId.of(it)
            } catch (e: DateTimeException) {
                throw IllegalArgumentException(e)
            }
        }
        val ids = HashSet<String>()
        val rules = r.parse.map { rule ->
            require(ids.add(rule.id) && rule.version >= 1 && rule.via.isNotEmpty() && rule.readiness != Readiness.RAW)
            require(rule.institution == null || rows.isEmpty() || rule.institution in rows)
            val pattern = RuleRegex.compile(rule.pattern)
            require(rule.fields.isNotEmpty())
            for ((name, group) in rule.fields) require(fieldName(name) && name !in FIXED && group in 1..pattern.groupCount())
            for (name in rule.set.keys) require(fieldName(name) && name !in FROM_TEXT && name !in rule.fields)
            for (name in rule.rejectIn.keys) require(name in rule.fields)
            require("amount" in rule.fields)
            require(rule.set["direction"] in DIRECTIONS && rule.set["currency"]?.let { CURRENCY.matches(it) } == true)
            if (rule.fields.keys.any { it in TIME }) {
                // A rule reads the whole time or none of it, and the recipe says in which zone the texts tell time.
                require(TIME_NEEDED.all { it in rule.fields } && zone != null)
            }
            LoadedRule(rule, pattern, r.institutionCode(rule.institution))
        }
        return LoadedRecipe(r, json, rules, zone)
    }
}
