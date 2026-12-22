package io.github.pickrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * A recipe list as its file holds it (contracts/list.md §2): the one built into the app, or one that was downloaded
 * and passed [ListSignature]. The recipes are kept as written; which of them this app can read is found out when they
 * are loaded ([RecipeBook]), so that a later version of the app can read more of the same list.
 *
 * @param version goes up with every list the maintainer publishes; a list is only ever replaced by a higher one
 * @param published the day the maintainer checked it
 * @param recipes every recipe of the list in the order of the screens, also those this app cannot read
 */
class RecipeList(val version: Int, val published: LocalDate, val recipes: List<JsonObject>) {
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
            return RecipeList(version, published, recipes)
        }
    }
}
