package io.github.pickyrelay.ui.screens

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.givenNow
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.core.L
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.move.Mover
import io.github.pickyrelay.move.Part
import io.github.pickyrelay.move.SettingsFile
import io.github.pickyrelay.move.SettingsFiles
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.TickBox
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.time.LocalDate
import java.util.Locale

// Sample data: what this phone has to put into the file.
private const val ExportSenders = 3
private const val ExportApps = 2
private const val ExportDonations = 3

/** What is ticked at first: everything except the saved notifications and the history, which are not settings. */
private const val ExportStart = 0b011111

/** A row of the list: what can go into the file, and under its name what it holds or what ticking it means. */
internal class ExportLine(val part: Part, val name: String, val sub: String)

private fun bit(part: Part) = 1 shl part.ordinal

/** [on] after the row of [part] was pressed: without the address the key is left out too, and the key brings its address along. */
private fun flipped(on: Int, part: Part): Int {
    var next = on xor bit(part)
    if (part == Part.DESTINATION && next and bit(Part.DESTINATION) == 0) next = next and bit(Part.KEY).inv()
    if (part == Part.KEY && next and bit(Part.KEY) != 0) next = next or bit(Part.DESTINATION)
    return next
}

/**
 * Screen 20 — export settings. The person ticks what goes into one file for a new phone and saves it.
 * Nothing is held back: the secret key can go into the file too, and the row says what that means.
 */
@Composable
fun ExportScreen() {
    val live = LocalWorld.current.live
    if (live != null) {
        ExportLive(live)
        return
    }
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = rememberSampleRecipes().find("KR", "Bank transactions").name(locale)
    val host = Samples.DESTINATION_URL.substringAfter("://").substringBefore('/')
    // One bit for every row, in the order of the list.
    var on by rememberSaveable { mutableIntStateOf(ExportStart) }
    var saved by rememberSaveable { mutableStateOf(false) }

    // The Play edition never reads texts, so it has no senders to export.
    val chosen = if (Edition.isPlay) {
        count(R.plurals.common_apps, ExportApps)
    } else {
        count(R.plurals.common_senders, ExportSenders) + ", " + count(R.plurals.common_apps, ExportApps)
    }
    val rows = listOf(
        ExportLine(Part.CHOICES, t(R.string.export_choices), chosen),
        ExportLine(Part.RECIPES, t(R.string.common_recipe), recipe),
        ExportLine(Part.DESTINATION, t(R.string.common_destination), host),
        ExportLine(Part.KEY, t(R.string.common_secret_key), t(if (on and bit(Part.KEY) != 0) R.string.export_key_in else R.string.export_key_out)),
        ExportLine(Part.CONTRIBUTIONS, t(R.string.settings_mine), t(R.string.common_count, "n" to ExportDonations)),
        ExportLine(Part.SAVED, t(R.string.export_saved), t(R.string.export_saved_why)),
    )
    ExportPage(
        rows = rows,
        on = on,
        onFlip = {
            on = flipped(on, it)
            saved = false
        },
        saved = saved,
        failed = false,
        // The real app opens the phone's "save a file" screen here.
        onSave = { saved = true },
        onDone = { nav.back() },
    )
}

/**
 * The real screen. A row is there only for what this phone has: someone without a key or without contributions
 * does not see those rows (design §27), and the same goes for the rest. "Save as a file" opens the phone's own
 * screen for saving a file: the app writes the file where the person says, and nowhere else.
 */
@Composable
private fun ExportLive(live: Live) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val locale = currentLocale
    val settings = live.settingsNow()
    val given = live.givenNow()
    var has by remember { mutableStateOf<Mover.Has?>(null) }
    // Read again when what the person chose changes; null for the moment before it was read.
    LaunchedEffect(settings, given) { has = live.mover.has() }
    var on by rememberSaveable { mutableIntStateOf(ExportStart) }
    var saved by rememberSaveable { mutableStateOf(false) }
    // The file could not be written where the person said: told until the next try or the next change.
    var failed by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val h = has
    val rows = if (h == null) {
        emptyList()
    } else {
        buildList {
            val s = h.settings
            if (h.has(Part.CHOICES)) {
                val texts = when (s.texts.mode) {
                    Mode.OFF -> null
                    Mode.PICKED -> count(R.plurals.common_senders, Chooser.chosenSenders(s).size)
                    Mode.ALL -> t(R.string.common_texts) + " · " + t(R.string.common_all)
                }
                val apps = when (s.apps.mode) {
                    Mode.OFF -> null
                    Mode.PICKED -> count(R.plurals.common_apps, Chooser.chosenApps(s).size)
                    Mode.ALL -> t(R.string.common_notifications) + " · " + t(R.string.common_all)
                }
                add(ExportLine(Part.CHOICES, t(R.string.export_choices), listOfNotNull(texts.takeIf { Edition.readsTexts }, apps).joinToString(", ")))
            }
            if (h.has(Part.RECIPES)) {
                val names = s.recipes.map { use -> h.book[use.id]?.let { localized(it.recipe.name, locale) } ?: use.id }
                val value = if (names.size == 1) names[0] else t(R.string.home_recipes, "name" to names[0], "n" to names.size - 1)
                add(ExportLine(Part.RECIPES, t(R.string.common_recipe), value))
            }
            if (h.has(Part.DESTINATION)) add(ExportLine(Part.DESTINATION, t(R.string.common_destination), Hosts.hostOf(h.url.orEmpty()) ?: h.url.orEmpty()))
            if (h.has(Part.KEY)) {
                add(ExportLine(Part.KEY, t(R.string.common_secret_key), t(if (on and bit(Part.KEY) != 0) R.string.export_key_in else R.string.export_key_out)))
            }
            if (h.has(Part.CONTRIBUTIONS)) add(ExportLine(Part.CONTRIBUTIONS, t(R.string.settings_mine), t(R.string.common_count, "n" to h.given)))
            if (h.has(Part.SAVED)) add(ExportLine(Part.SAVED, t(R.string.export_saved), t(R.string.export_saved_why)))
        }
    }
    // Only what has a row goes into the file.
    val parts = rows.map { it.part }.filterTo(LinkedHashSet()) { on and bit(it) != 0 }
    val chosen by rememberUpdatedState(parts)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SettingsFileType)) { uri ->
        // No place chosen: nothing is written.
        if (uri != null && !busy) {
            busy = true
            val app = context.applicationContext
            val into = chosen
            // It is finished also when the screen is left: half a file would be of no use.
            live.scope.launch {
                val written = writeSettingsFile(live, app, uri, into)
                saved = written
                failed = !written
                busy = false
            }
        }
    }
    ExportPage(
        rows = rows,
        on = on,
        onFlip = {
            on = flipped(on, it)
            saved = false
            failed = false
        },
        saved = saved,
        failed = failed,
        onSave = {
            if (!busy) {
                failed = false
                picker.launch(settingsFileName(context))
            }
        },
        onDone = { nav.back() },
    )
}

/** The kind of file a settings file is, for the phone's screens that save and choose files. */
private const val SettingsFileType = "application/json"

/**
 * The name the phone's "save a file" screen starts with; the person can change it there. The app's name in plain
 * letters, then the day: "PickyRelay-settings-2026-12-23.json".
 */
private fun settingsFileName(context: Context): String {
    val english = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.ROOT) })
    val name = english.getString(R.string.app_name).filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }.ifEmpty { "app" }
    return "$name-settings-${LocalDate.now()}.json"
}

/** Writes the file with [parts] where the person said. False when it could not be written: then no file is left there. */
private suspend fun writeSettingsFile(live: Live, context: Context, uri: Uri, parts: Set<Part>): Boolean = try {
    val file = live.mover.make(parts, SettingsFile.Maker(context.packageName, BuildConfig.VERSION_NAME, BuildConfig.EDITION))
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        // "wt" empties a file that is written over; a place that does not know it takes "w".
        val out = try {
            resolver.openOutputStream(uri, "wt")
        } catch (e: FileNotFoundException) {
            resolver.openOutputStream(uri, "w")
        } catch (e: IllegalArgumentException) {
            resolver.openOutputStream(uri, "w")
        }
        (out ?: throw IOException("no place to write to")).use { SettingsFiles.write(file, it) }
    }
    true
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    L.w("Export") { "the settings file was not written: ${e.javaClass.simpleName}" }
    // What is there now is empty or cut off: it would only be taken for a settings file later.
    withContext(Dispatchers.IO) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } catch (e: Exception) {
            L.w("Export") { "the unfinished file was not removed: ${e.javaClass.simpleName}" }
        }
    }
    false
}

/**
 * The screen as it is drawn, for the samples of the design and for the real app.
 *
 * @param on one bit for every [Part], by its place in the list
 * @param saved the file was saved just now, with what is ticked
 * @param failed the file could not be written just now: nothing was saved, and it can be tried again
 */
@Composable
private fun ExportPage(
    rows: List<ExportLine>,
    on: Int,
    onFlip: (Part) -> Unit,
    saved: Boolean,
    failed: Boolean,
    onSave: () -> Unit,
    onDone: () -> Unit,
) {
    val nav = LocalNav.current
    val any = rows.any { on and bit(it.part) != 0 }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            when {
                !any -> PrimaryButton(text = t(R.string.export_need), onClick = {}, enabled = false)
                saved -> PrimaryButton(text = t(R.string.common_done), onClick = onDone)
                else -> PrimaryButton(text = t(R.string.export_save), onClick = onSave)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.export_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.export_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        Column {
            Txt(
                t(R.string.export_in),
                style = Type.section,
                modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
            )
            rows.forEach { row ->
                ExportRow(name = row.name, sub = row.sub, checked = on and bit(row.part) != 0, onChange = { onFlip(row.part) })
            }
        }
        if (saved && any) {
            ToneBox(
                tone = BoxTone.Grey,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                corner = 14.dp,
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                gap = 2.dp,
            ) {
                Txt(t(R.string.export_done), style = ts(16, 700))
                Txt(t(R.string.export_done_next), style = Type.note, color = Pick.colors.sub)
            }
        }
        // Said in orange and read aloud at once: the person thinks a file is there, and none is.
        if (failed && !saved && any) DestinationAlert(t(R.string.export_failed))
    }
}

/** Something that can go into the file: a tick box, its name and, under the name, what it holds or what it means. */
@Composable
private fun ExportRow(name: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .bottomLine(Pick.colors.line)
            .defaultMinSize(minHeight = 64.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickBox(checked)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(name, style = ts(16, 600))
            Txt(sub, style = ts(14), color = Pick.colors.sub)
        }
    }
}
