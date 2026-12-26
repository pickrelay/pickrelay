package io.github.pickyrelay.recipe

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.time.DateTimeException
import java.time.ZoneId

/** A rule with its pattern compiled. [institution]: the id events carry for it, or null when the source's is used. */
class LoadedRule internal constructor(val rule: Rule, internal val pattern: Pattern, internal val institution: String?)

/**
 * A recipe this app can read, ready to read with.
 *
 * @param json the recipe as it stands in the list, kept so that it can be stored again unchanged
 * @param kindOfWord which words of the filters of its senders mean money coming in ([Recipes.KIND_IN]) and which money
 *   going out ([Recipes.KIND_OUT]): the recipe's `kinds`. Reading a text never looks at it; the screen that lists one
 *   sender's texts by kind does (relay/TextKinds)
 */
class LoadedRecipe internal constructor(
    val recipe: Recipe,
    val json: JsonObject,
    internal val rules: List<LoadedRule>,
    internal val zone: ZoneId?,
    val kindOfWord: Map<String, String> = emptyMap(),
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

    /** The kinds a recipe can name words for (`kinds`): money coming in, and money going out. */
    const val KIND_IN = "in"
    const val KIND_OUT = "out"
    private val KINDS = listOf(KIND_IN, KIND_OUT)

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

    /**
     * UTC, or a name of the time zone database that starts with a continent or an ocean. The other names of the
     * database (EST, ROK, Etc/GMT+9, US/…) are not known to every engine that reads recipes, so recipes do not use them.
     */
    private val ZONE = Regex("UTC|(Africa|America|Antarctica|Asia|Atlantic|Australia|Europe|Indian|Pacific)(/[A-Za-z0-9_+-]+){1,2}")
    private val WHOLE = Regex("0|[1-9][0-9]{0,9}")

    internal val json = Json { ignoreUnknownKeys = true }

    private fun fieldName(name: String): Boolean = FIELD.matches(name) && name !in RESERVED

    /**
     * The whole number [element] is, when it is written with digits only: not `"1"`, not `1.0`, not `1e0`. Recipes
     * and lists write their numbers so (contracts/recipe/reading.md §1), and every engine reads them the same.
     */
    fun whole(element: JsonElement?): Int? =
        (element as? JsonPrimitive)?.takeIf { !it.isString && WHOLE.matches(it.content) }?.content?.toIntOrNull()

    /** The `schema` number of a recipe in a list; null when it has none. */
    fun schemaOf(element: JsonElement): Int? = whole((element as? JsonObject)?.get("schema"))

    /** The `id` of a recipe in a list, whatever its schema; null when it has none. */
    fun idOf(element: JsonElement): String? =
        ((element as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ID.matches(it) }

    /**
     * The recipe, or null when this app cannot read it: another schema, a value it does not know, a pattern RE2 does
     * not take, or something that does not hang together. Such a recipe is skipped; nothing of it is used.
     */
    fun load(element: JsonElement): LoadedRecipe? {
        if (element !is JsonObject || schemaOf(element) != SCHEMA || !wholeNumbers(element) || !wellFormedTexts(element)) return null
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

    /** Whether the numbers of [recipe] are written as whole numbers: its version, and the version and groups of its rules. */
    private fun wholeNumbers(recipe: JsonObject): Boolean {
        if (whole(recipe["version"]) == null) return false
        for (rule in recipe["parse"] as? JsonArray ?: return true) {
            if (rule !is JsonObject) continue
            if (whole(rule["version"]) == null) return false
            val fields = rule["fields"] as? JsonObject ?: continue
            if (fields.values.any { whole(it) == null }) return false
        }
        return true
    }

    /**
     * Whether no name and no text anywhere in [recipe] holds half of a UTF-16 pair without its other half
     * (contracts/recipe/reading.md §1). A file can only spell one as an escape, and what it would mean is not the
     * same in every language, so such a recipe is not read.
     */
    private fun wellFormedTexts(recipe: JsonObject): Boolean {
        val left = ArrayDeque<JsonElement>().apply { add(recipe) }
        while (left.isNotEmpty()) {
            when (val element = left.removeLast()) {
                is JsonObject -> for ((name, value) in element) {
                    if (RecipeText.wellFormed(name) != name) return false
                    left.add(value)
                }
                is JsonArray -> left.addAll(element)
                is JsonPrimitive -> if (RecipeText.wellFormed(element.content) != element.content) return false
            }
        }
        return true
    }

    private fun named(text: String?): Boolean = text != null && !RecipeText.isAllBlank(text)

    private fun check(r: Recipe, json: JsonObject): LoadedRecipe {
        require(ID.matches(r.id) && r.version >= 1)
        require(named(r.name["en"]))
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
            require(named(row.name["en"]))
            row.sameAs?.let { other -> require(other != row.id && rows[other]?.sameAs == null && other in rows) }
        }
        fun rowOk(row: String?) = if (rows.isEmpty()) row == null || ROW.matches(row) else row != null && row in rows
        for (s in r.sources.sms) {
            // How a signature in front of the text names its sender (prefixTag) is not written down yet.
            require(named(s.from) && named(s.label) && s.senderMatch != SenderMatch.PREFIX_TAG && rowOk(s.institution))
        }
        for (s in r.sources.push) require(PACKAGE.matches(s.app) && named(s.label) && rowOk(s.institution))

        val zone = r.timeZone?.let {
            // Only as the database spells it: this device may know other names too (JST, an offset such as UTC+9).
            require(ZONE.matches(it) && it in ZoneId.getAvailableZoneIds())
            try {
                ZoneId.of(it)
            } catch (e: DateTimeException) {
                throw IllegalArgumentException(e)
            }
        }
        val ids = HashSet<String>()
        val rules = r.parse.map { rule ->
            require(ids.add(rule.id) && rule.version >= 1 && rule.via.isNotEmpty() && rule.readiness != Readiness.RAW)
            require(rule.institution == null || if (rows.isEmpty()) ROW.matches(rule.institution) else rule.institution in rows)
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
        return LoadedRecipe(r, json, rules, zone, kinds(json))
    }

    /**
     * The `kinds` of a recipe: for a word, the kind it stands under. Only the screens use it, so it is read as far as
     * it can be and never makes a recipe unreadable: the parsers for servers skip the field, and all engines must
     * agree on which recipes can be read. A word under both kinds counts as the first.
     */
    private fun kinds(recipe: JsonObject): Map<String, String> {
        val kinds = recipe["kinds"] as? JsonObject ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (kind in KINDS) {
            for (word in kinds[kind] as? JsonArray ?: continue) {
                val text = (word as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
                if (text.isNotEmpty()) out.putIfAbsent(text, kind)
            }
        }
        return out
    }
}
