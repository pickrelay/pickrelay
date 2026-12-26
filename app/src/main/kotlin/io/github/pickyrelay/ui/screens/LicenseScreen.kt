package io.github.pickyrelay.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.recipe.Recipes
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

private const val LicenseApacheAsset = "licenses/apache-2.0.txt"
private const val LicenseOflAsset = "licenses/ofl-1.1.txt"

/**
 * Something the app is made of, and the licence it comes under.
 *
 * @param name null for the app itself, whose name is a screen text
 * @param id the short name of the licence; a name, so it is never translated
 * @param title the full name of the licence; never translated either
 * @param asset where the text of the licence is, inside the app
 */
internal data class LicenseEntry(val name: String?, val id: String, val title: String, val asset: String)

/** The four the design shows, in its order. The real app shows what it is made of ([realLicenses]). */
internal val LicenseEntries = listOf(
    LicenseEntry(null, "Apache-2.0", "Apache License 2.0", LicenseApacheAsset),
    LicenseEntry("IBM Plex Sans", "OFL-1.1", "SIL Open Font License 1.1", LicenseOflAsset),
    LicenseEntry("Kotlin", "Apache-2.0", "Apache License 2.0", LicenseApacheAsset),
    LicenseEntry("AndroidX", "Apache-2.0", "Apache License 2.0", LicenseApacheAsset),
)

private const val LicenseListAsset = "licenses/list.json"

/**
 * What this very build of the app is made of, and under which licences: the list the build gathered from the
 * libraries it holds (build-logic LicenseList), the app itself first. Empty when the list cannot be read.
 */
internal fun realLicenses(context: Context): List<LicenseEntry> = try {
    val list = Recipes.json.parseToJsonElement(readLicense(context, LicenseListAsset)) as? JsonArray
    list.orEmpty().mapNotNull { entry ->
        val fields = entry as? JsonObject ?: return@mapNotNull null
        fun text(name: String): String? = (fields[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        LicenseEntry(text("name"), text("id") ?: return@mapNotNull null, text("title") ?: return@mapNotNull null, text("text") ?: return@mapNotNull null)
    }
} catch (e: IllegalArgumentException) {
    emptyList()
}

private val LicenseTextStyle = ts(13, 400, 1.5)

/** The room between two paragraphs: about one empty line of the text. It grows with the text size. */
private const val LicenseParagraphGap = 20

/** Licence files are cut at about 75 letters a line. A line at least this long was cut because it was full. */
private const val LicenseFullLine = 56

/**
 * The whole text of one open-source licence, opened from the list on screen 50. The licences ask that their
 * text comes with the app, so it is read from the app itself and needs no internet.
 *
 * @param index which entry of the list: of [LicenseEntries] on a stage, of [realLicenses] in the real app
 */
@Composable
fun LicenseScreen(index: Int) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val real = LocalWorld.current.live != null
    val entry = remember(context, real, index) { (if (real) realLicenses(context) else LicenseEntries).getOrNull(index) }
    val paragraphs = remember(context, entry) {
        if (entry == null) emptyList<String>() else licenseParagraphs(readLicense(context, entry.asset))
    }
    PickScaffold(topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) }) {
        if (entry != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(entry.name ?: t(R.string.app_name), style = Type.title, modifier = Modifier.semantics { heading() })
                Txt(entry.title, style = Type.titleSub, color = Pick.colors.sub)
            }
        }
        // One text for each paragraph, so that a screen reader can go through them one by one.
        if (paragraphs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(LicenseParagraphGap.scaled)) {
                paragraphs.forEach { Txt(it, style = LicenseTextStyle) }
            }
        }
    }
}

/** The text of a licence as the app carries it, or nothing when the file is not there. */
private fun readLicense(context: Context, asset: String): String =
    try {
        context.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: IOException) {
        ""
    }

/**
 * Turns a licence file into paragraphs. The files are written for a screen 80 letters wide, with every line
 * cut by hand; on a phone that would leave a short stub after each line. So among lines that have no empty
 * line between them, a line that was cut because it was full is joined to the next one. Short lines — titles,
 * the headings of a list — and lines drawn with dashes stay on their own. No word is added or removed.
 */
private fun licenseParagraphs(text: String): List<String> {
    val paragraphs = ArrayList<String>()
    val current = StringBuilder()
    var full = false
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty()) {
            if (current.isNotEmpty()) paragraphs.add(current.toString())
            current.setLength(0)
            full = false
            continue
        }
        val drawn = line.none { it.isLetterOrDigit() }
        if (current.isNotEmpty()) current.append(if (full && !drawn) ' ' else '\n')
        current.append(line)
        full = !drawn && raw.trimEnd().length >= LicenseFullLine
    }
    if (current.isNotEmpty()) paragraphs.add(current.toString())
    return paragraphs
}
