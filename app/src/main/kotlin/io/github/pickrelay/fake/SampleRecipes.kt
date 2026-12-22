package io.github.pickrelay.fake

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.pickrelay.app.Edition
import java.text.Collator
import java.util.Locale
import org.json.JSONObject

/**
 * A recipe of the sample list. Until the app downloads the real recipe list, the screens show these:
 * the names and descriptions come from the screen-text document (section 4), built into assets/sample/recipes.json.
 */
data class SampleRecipe(
    /** ISO country code, or null for a recipe that works in every country. */
    val country: String?,
    val nameEn: String,
    val nameKo: String,
    val descriptionEn: String,
    val descriptionKo: String,
) {
    fun name(locale: Locale): String = if (locale.language == "ko") nameKo else nameEn
    fun description(locale: Locale): String = if (locale.language == "ko") descriptionKo else descriptionEn

    /** True when the recipe sorts the text into amounts and names; otherwise it passes the text on as it is. */
    val sortsAmounts: Boolean get() = nameEn == "Bank transactions"

    /** The recipe the design walks through: it has its own settings screen. */
    val isBank: Boolean get() = nameEn == "Bank transactions"

    /** Reads texts only, so the Play edition cannot offer it. */
    val textsOnly: Boolean
        get() = nameEn in TEXTS_ONLY || (country == "IN" && nameEn == "Bank transactions")

    private companion object {
        val TEXTS_ONLY = setOf("M-PESA money received", "bKash and Nagad money received", "Bancolombia transactions")
    }
}

class SampleRecipes(private val all: List<SampleRecipe>) {
    /** The recipes shown for a country: its own first, then the ones for every country. */
    fun of(country: String): List<SampleRecipe> = all.filter { it.country == country } + all.filter { it.country == null }

    /** Countries that have a recipe of their own, in the order of the language shown. */
    fun countries(locale: Locale): List<String> {
        val collator = Collator.getInstance(locale)
        return all.mapNotNull { it.country }.distinct().sortedWith(compareBy(collator) { countryName(it, locale) })
    }

    fun find(country: String?, nameEn: String): SampleRecipe = all.first { it.nameEn == nameEn && (country == null || it.country == country) }

    companion object {
        fun countryName(code: String, locale: Locale): String = Locale.Builder().setRegion(code).build().getDisplayCountry(locale)

        fun load(context: Context): SampleRecipes {
            val text = context.assets.open("sample/recipes.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val array = JSONObject(text).getJSONArray("recipes")
            val list = (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                SampleRecipe(
                    country = if (item.isNull("country")) null else item.getString("country"),
                    nameEn = item.getJSONObject("name").getString("en"),
                    nameKo = item.getJSONObject("name").getString("ko"),
                    descriptionEn = item.getJSONObject("description").getString("en"),
                    descriptionKo = item.getJSONObject("description").getString("ko"),
                )
            }
            // The Play edition never reads texts: recipes that need them are not offered there.
            return SampleRecipes(if (Edition.isPlay) list.filterNot { it.textsOnly } else list)
        }
    }
}

@Composable
fun rememberSampleRecipes(): SampleRecipes {
    val context = LocalContext.current.applicationContext
    return remember(context) { SampleRecipes.load(context) }
}
