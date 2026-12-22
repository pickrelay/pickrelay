package io.github.pickrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * How far a contributed format got on its way into a recipe, as the maintainer wrote it into the list.
 *
 * @param recipe the id of the recipe it became part of, or that already read it
 * @param app the package name of the app whose format it is, when the recipe reads it as an app notification
 * @param from the sender whose format it is, when the recipe reads it as a text
 */
class ContributionState(val stage: Stage, val recipe: String?, val app: String?, val from: String?) {
    enum class Stage(val written: String) {
        /** A rule is being made from it. */
        MAKING("making"),

        /** It is part of a recipe. */
        ADDED("added"),

        /** A recipe already read this format; the contribution was counted as one more confirmation. */
        KNOWN("known"),

        /** A maintainer deleted it. */
        REMOVED("removed"),
    }
}

/**
 * A recipe list as its file holds it (contracts/list.md §2): the one built into the app, or one that was downloaded
 * and passed [ListSignature]. The recipes are kept as written; which of them this app can read is found out when they
 * are loaded ([RecipeBook]), so that a later version of the app can read more of the same list.
 *
 * @param version goes up with every list the maintainer publishes; a list is only ever replaced by a higher one
 * @param published the day the maintainer checked it
 * @param recipes every recipe of the list in the order of the screens, also those this app cannot read
 * @param contributions how far contributed formats got, by the number of their issue (contracts/list.md §2-1)
 */
class RecipeList(
    val version: Int,
    val published: LocalDate,
    val recipes: List<JsonObject>,
    val contributions: Map<Int, ContributionState> = emptyMap(),
) {
    companion object {
        /** The list shape this app reads. A list with another number is served at another address. */
        const val SCHEMA = 1

        private val DAY = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

        /**
         * The list in [bytes], or null when it is not a list of this shape. Fields this app does not know are left
         * alone. An entry of `recipes` that is not even an object with an id is dropped: nothing can be said about it.
         */
        fun parse(bytes: ByteArray): RecipeList? {
            val root = try {
                Recipes.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
            } catch (e: IllegalArgumentException) {
                null
            } ?: return null
            fun number(key: String): Int? = Recipes.whole(root[key])
            if (number("schema") != SCHEMA) return null
            val version = number("version")?.takeIf { it >= 1 } ?: return null
            // A day of the years 0001 to 9999, written 2026-12-22 and no other way: every engine reads the same days.
            val published = (root["published"] as? JsonPrimitive)?.takeIf { it.isString && DAY.matches(it.content) }?.content?.let {
                try {
                    LocalDate.parse(it).takeIf { day -> day.year >= 1 }
                } catch (e: DateTimeParseException) {
                    null
                }
            } ?: return null
            val recipes = (root["recipes"] as? JsonArray ?: return null).mapNotNull { entry ->
                (entry as? JsonObject)?.takeIf { Recipes.idOf(it) != null && Recipes.schemaOf(it) != null }
            }
            return RecipeList(version, published, recipes, contributions(root["contributions"]))
        }

        private val ISSUE = Regex("[1-9][0-9]{0,9}")

        /**
         * What the list tells about contributions. An entry this app cannot read (a state a later list added, a
         * number that is none) is left out: for the app that contribution is still waiting.
         */
        private fun contributions(element: kotlinx.serialization.json.JsonElement?): Map<Int, ContributionState> {
            val out = LinkedHashMap<Int, ContributionState>()
            for ((key, value) in (element as? JsonObject).orEmpty()) {
                val issue = key.takeIf(ISSUE::matches)?.toIntOrNull() ?: continue
                val entry = value as? JsonObject ?: continue
                fun text(name: String): String? = (entry[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val stage = ContributionState.Stage.entries.firstOrNull { it.written == text("state") } ?: continue
                out[issue] = ContributionState(stage, text("recipe"), text("app"), text("from"))
            }
            return out
        }
    }
}
