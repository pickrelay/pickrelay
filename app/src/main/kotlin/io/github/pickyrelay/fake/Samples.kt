package io.github.pickyrelay.fake

import android.content.Context
import io.github.pickyrelay.recipe.CountryExample
import io.github.pickyrelay.recipe.RecipeBook
import io.github.pickyrelay.recipe.RecipeList
import java.io.IOException

/**
 * Made-up examples that the screens show while the app has no engine yet. They are sample data, not screen
 * text: a notification is shown the way its sender wrote it, so these do not follow the app's language.
 */
object Samples {
    @Volatile
    private var examples: Map<String, CountryExample>? = null

    /**
     * What an alert about money looks like in each country, by country code: the examples of the recipe list built
     * into the app (contracts/list.md §2-3). The screens of the design show the one of their country; the real app
     * takes the examples from the list in use (recipe/Book), which may be a newer one.
     */
    fun examples(context: Context): Map<String, CountryExample> = examples ?: read(context).also { examples = it }

    private fun read(context: Context): Map<String, CountryExample> = try {
        context.assets.open(RecipeBook.ASSET).use { RecipeList.parse(it.readBytes()) }?.examples.orEmpty()
    } catch (e: IOException) {
        emptyMap()
    }

    const val DESTINATION_URL = "https://example.com/hook"

    /** The server's name inside [DESTINATION_URL]: what the screens show for "send to". */
    const val DESTINATION_HOST = "example.com"
    const val SECRET_KEY = "K7QF2M4X9RTD7Q2F"
    const val SECOND_SECRET_KEY = "W3HN8BVC5JZPM4XK"
}
