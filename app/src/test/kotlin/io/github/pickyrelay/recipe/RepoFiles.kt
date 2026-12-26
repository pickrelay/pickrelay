package io.github.pickyrelay.recipe

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.OffsetDateTime

/** The recipes and contract examples of this repository, as the tests of the engine read them. */
internal object RepoFiles {
    /** The top folder of the repository: the nearest one above the tests that holds settings.gradle.kts and recipes. */
    val root: File by lazy {
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile && File(it, "recipes").isDirectory }
    }

    fun json(file: File): JsonObject = Json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject

    /** Every folder under recipes/ that holds a recipe, in a fixed order. */
    val recipeFolders: List<File> by lazy {
        File(root, "recipes").walkTopDown().filter { it.name == "recipe.json" }.map { it.parentFile }.sortedBy { it.path }.toList()
    }

    /** The recipe of [folder], which must be readable. */
    fun recipe(folder: File): LoadedRecipe = checkNotNull(Recipes.load(json(File(folder, "recipe.json")))) { "$folder: this app cannot read the recipe" }

    val bank: LoadedRecipe by lazy { recipe(File(root, "recipes/kr/bank")) }
    val bankJson: JsonObject by lazy { json(File(root, "recipes/kr/bank/recipe.json")) }

    /** One text of a tests file (contracts/recipe-tests). */
    class Case(val name: String, val incoming: Incoming, val read: String, val parsed: JsonObject?)

    fun cases(file: File): List<Case> = json(file).getValue("tests").jsonArray.map { it.jsonObject }.map { t ->
        fun text(key: String): String? = (t[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
        val expect = t.getValue("expect").jsonObject
        Case(
            name = t.getValue("name").jsonPrimitive.content,
            incoming = Incoming(
                via = if (text("via") == "sms") Channel.SMS else Channel.PUSH,
                from = text("from"),
                app = text("app"),
                title = text("title"),
                text = text("text"),
                receivedAt = iso(t.getValue("receivedAt").jsonPrimitive.content),
            ),
            read = expect.getValue("read").jsonPrimitive.content,
            parsed = expect["parsed"]?.jsonObject,
        )
    }

    fun iso(text: String): Long = OffsetDateTime.parse(text).toInstant().toEpochMilli()

    /** [element] with the keys of every object in order, so that two results can be told apart by eye. */
    fun sorted(element: JsonElement?): String = when (element) {
        null -> "(nothing)"
        is JsonObject -> element.entries.sortedBy { it.key }.joinToString(", ", "{", "}") { "\"${it.key}\": ${sorted(it.value)}" }
        is JsonArray -> element.joinToString(", ", "[", "]") { sorted(it) }
        else -> element.toString()
    }

    /** What the engine made of a text, in the words of a tests file: none, filtered, original or details. */
    fun word(reading: Reading): String = when (reading) {
        Reading.None -> "none"
        Reading.Filtered -> "filtered"
        Reading.Original -> "original"
        is Reading.Details -> "details"
    }
}
