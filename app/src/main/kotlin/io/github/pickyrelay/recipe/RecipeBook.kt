package io.github.pickyrelay.recipe

import androidx.core.util.AtomicFile
import io.github.pickyrelay.core.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.Base64

/**
 * The recipes the app can use right now: those of the list in use that this app can read, in the order of the list.
 *
 * @param version the number of the list they come from
 * @param published the day the maintainer checked that list
 * @param contributions how far contributed formats got, by the number of their issue
 * @param releases the newest version of the apps that read the list, by application id
 * @param examples what an alert about money looks like in each country, by country code: what the screens show
 *   before anything was read, and what a test sends
 */
class Book(
    val version: Int,
    val published: LocalDate,
    val recipes: List<LoadedRecipe>,
    val contributions: Map<Int, ContributionState> = emptyMap(),
    val releases: Map<String, Release> = emptyMap(),
    val examples: Map<String, CountryExample> = emptyMap(),
) {
    private val byId: Map<String, LoadedRecipe> = recipes.associateBy { it.id }

    operator fun get(id: String): LoadedRecipe? = byId[id]
}

/**
 * Which recipe list the app uses, and where it keeps a downloaded one (contracts/list.md).
 *
 * The app always has the list it was built with. A downloaded list replaces it only when the maintainer's signature
 * fits ([ListSignature]) and its number is higher than that of the list in use, so nobody can hand the app an older
 * list again. The downloaded file is kept as it came and checked again every time it is read: a file that was changed
 * on the disk, or one signed with a key a later version of the app no longer has, is not used.
 *
 * Nothing here tells about the person: the file holds only what everyone can download.
 *
 * @param bundled the list built into the app (the bytes of the asset)
 * @param file where the downloaded list is kept
 * @param publicKeys the keys a downloaded list may be signed with; with none, only the bundled list is ever used
 */
class RecipeBook(private val bundled: () -> ByteArray, private val file: File, private val publicKeys: List<String>) {
    private val lock = Mutex()
    private val state = MutableStateFlow<Book?>(null)

    /** The recipes in use; null until they were first read ([read]). */
    val book: StateFlow<Book?> get() = state

    /** What became of a downloaded file. */
    enum class Taken {
        /** It is the list in use from now on. */
        NEW,

        /** It is a real list, but not newer than the one in use. Nothing changed. */
        NOT_NEWER,

        /** It is not a list signed by the maintainer. Nothing of it is used. */
        REFUSED,
    }

    suspend fun read(): Book = state.value ?: lock.withLock { state.value ?: withContext(Dispatchers.IO) { load() }.also { state.value = it } }

    /**
     * A file that was downloaded just now. It becomes the list in use when it is signed by the maintainer and newer
     * than the list in use; then it is stored, and [book] changes.
     */
    suspend fun take(downloaded: ByteArray): Taken = lock.withLock {
        val now = state.value ?: withContext(Dispatchers.IO) { load() }.also { state.value = it }
        val list = ListSignature.open(downloaded, publicKeys)?.let(RecipeList::parse) ?: return@withLock Taken.REFUSED
        if (list.version <= now.version) return@withLock Taken.NOT_NEWER
        // Stored and taken into use as one step: a caller cancelled in between must not leave the two apart.
        withContext(NonCancellable + Dispatchers.IO) {
            val kept = keptCopies(list, now)
            write(Stored(downloaded, kept))
            state.value = book(list, kept)
        }
        Taken.NEW
    }

    /**
     * What a file that was downloaded just now holds, without taking it into use: the list when it is signed by the
     * maintainer, else null. For reading what a list says while the list in use stays as it is.
     */
    fun peek(downloaded: ByteArray): RecipeList? = ListSignature.open(downloaded, publicKeys)?.let(RecipeList::parse)

    private fun load(): Book {
        val own = checkNotNull(RecipeList.parse(bundled())) { "the recipe list built into the app cannot be read" }
        val stored = stored()
        val got = stored?.downloaded?.let { ListSignature.open(it, publicKeys) }?.let(RecipeList::parse)
        val list = if (got != null && got.version > own.version) got else own
        return book(list, stored?.copies.orEmpty())
    }

    /**
     * The recipes of [list] this app can read. Of several copies of one id (one for each recipe shape) the app uses
     * the one with the highest shape number it can read. An id whose copies it cannot read at all goes on with the
     * copy it read before ([kept]), if there is one: a newer shape must not take away a recipe the person uses.
     */
    private fun book(list: RecipeList, kept: Map<String, JsonObject>): Book {
        val order = list.recipes.mapNotNull(Recipes::idOf).distinct()
        val byId = list.recipes.groupBy { Recipes.idOf(it) }
        val recipes = order.mapNotNull { id ->
            byId.getValue(id).sortedByDescending { Recipes.schemaOf(it) ?: 0 }.firstNotNullOfOrNull { Recipes.load(it) }
                ?: kept[id]?.let { Recipes.load(it) }?.takeIf { it.id == id }
        }
        return Book(list.version, list.published, recipes, list.contributions, list.releases, list.examples)
    }

    /** For every id of [list] that this app cannot read there: the copy in use until now, to go on with. */
    private fun keptCopies(list: RecipeList, now: Book): Map<String, JsonObject> {
        val readable = book(list, emptyMap()).recipes.mapTo(HashSet()) { it.id }
        return list.recipes.mapNotNull(Recipes::idOf).distinct().filter { it !in readable }
            .mapNotNull { id -> now[id]?.let { id to it.json } }.toMap()
    }

    /**
     * What the phone keeps: the downloaded file exactly as it came, and for the ids this app cannot read in it the
     * copies to go on with. One file, written in one step, so the two always belong together.
     */
    private class Stored(val downloaded: ByteArray, val copies: Map<String, JsonObject>)

    private fun stored(): Stored? = try {
        if (!file.isFile || file.length() > MAX_STORED) {
            null
        } else {
            val root = Recipes.json.parseToJsonElement(AtomicFile(file).readFully().toString(Charsets.UTF_8)) as? JsonObject
            val downloaded = (root?.get("file") as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { Base64.getDecoder().decode(it) }
            val copies = (root?.get("copies") as? JsonObject).orEmpty().mapNotNull { (id, recipe) -> (recipe as? JsonObject)?.let { id to it } }.toMap()
            downloaded?.let { Stored(it, copies) }
        }
    } catch (e: IOException) {
        L.w(TAG) { "the downloaded list cannot be read: ${e.javaClass.simpleName}" }
        null
    } catch (e: IllegalArgumentException) {
        // Not JSON, or not Base64: the file is of no use, and the list built into the app goes on.
        null
    }

    private fun write(stored: Stored) {
        val json = buildJsonObject {
            put("file", Base64.getEncoder().encodeToString(stored.downloaded))
            put("copies", JsonObject(stored.copies))
        }
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(json.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(out)
        } catch (e: IOException) {
            atomic.failWrite(out)
            throw e
        }
    }

    companion object {
        /** Where the build puts the list every app starts with (build-logic: BuildRecipeListTask). */
        const val ASSET = "recipes/list.json"

        private const val TAG = "RecipeBook"

        /** The downloaded file in Base64, and room for the copies. */
        private const val MAX_STORED = 8L * 1024 * 1024
    }
}
