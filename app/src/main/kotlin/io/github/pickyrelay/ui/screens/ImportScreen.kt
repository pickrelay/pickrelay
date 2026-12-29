package io.github.pickyrelay.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.DestinationStart
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.move.Mover
import io.github.pickyrelay.move.SettingsFiles
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

// Sample data: what the chosen file holds, and the day it was made.
private const val ImportSenders = 3
private const val ImportApps = 2
private const val ImportDonations = 3
private const val ImportMonth = 12
private const val ImportDay = 19

private val ImportLabelStyle = ts(15)
private val ImportValueStyle = ts(16, 600)

/**
 * The settings file the person chose, as it was read; null when none was chosen yet. It is kept in the app's memory
 * and nowhere else (never in saved state): it may hold the server's key.
 */
@Suppress("UNCHECKED_CAST")
internal fun chosenSettingsFile(live: Live): MutableState<SettingsFiles.Read?> =
    live.memory.getOrPut("settings-file") { mutableStateOf<SettingsFiles.Read?>(null) } as MutableState<SettingsFiles.Read?>

/**
 * What "import settings" does when it is pressed: the phone's own screen for choosing a file opens, the chosen file
 * is read, and screen 21 shows what it holds. Nothing changes before the person says yes there.
 *
 * On a stage there is no file to choose: the sample of the design is shown at once.
 *
 * @param open show screen 21 when a file was read; false where that screen is already shown
 */
@Composable
internal fun rememberImportAction(open: Boolean = true): () -> Unit {
    val nav = LocalNav.current
    val live = LocalWorld.current.live ?: return { nav.go(Route.Import) }
    val context = LocalContext.current
    val shows by rememberUpdatedState { if (open) nav.go(Route.Import) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        // No file chosen: nothing happens.
        if (uri != null) {
            val resolver = context.applicationContext.contentResolver
            live.scope.launch {
                val read = withContext(Dispatchers.IO) { SettingsFiles.read { resolver.openInputStream(uri) } }
                chosenSettingsFile(live).value = read
                shows()
            }
        }
    }
    // Every kind of file can be chosen: phones do not agree on what kind a ".json" file is. A wrong one is told apart
    // by what is in it.
    return { picker.launch(arrayOf("*/*")) }
}

/**
 * Screen 21 — import settings, after the person chose a settings file. The address the file sends to is the
 * largest thing on the screen, because a file from a stranger would send this phone's alerts to that stranger.
 * The person reads the address and says that they know it.
 */
@Composable
fun ImportScreen() {
    val live = LocalWorld.current.live
    if (live != null) {
        ImportLive(live)
        return
    }
    val nav = LocalNav.current
    val locale = currentLocale
    val recipe = rememberSampleRecipes().find("KR", "Bank transactions").name(locale)
    val host = Samples.DESTINATION_URL.substringAfter("://").substringBefore('/')
    val rows = listOfNotNull(
        // Where no texts are read, senders are not shown and not brought over.
        if (Edition.readsTexts) t(R.string.common_texts) to count(R.plurals.common_senders, ImportSenders) else null,
        t(R.string.common_notifications) to count(R.plurals.common_apps, ImportApps),
        t(R.string.common_recipe) to recipe,
        t(R.string.common_secret_key) to t(R.string.key_state, "key" to Samples.SECRET_KEY.takeLast(4)),
        t(R.string.settings_mine) to t(R.string.common_count, "n" to ImportDonations),
    )
    ImportPage(
        made = SampleTime.monthDay(ImportMonth, ImportDay, locale),
        host = host,
        url = Samples.DESTINATION_URL,
        rows = rows,
        sendersLeftOut = if (Edition.readsTexts) 0 else ImportSenders,
        yes = t(R.string.import_yes),
        onYes = { nav.go(Route.Permission) },
        // Back to where the person came from: the first screen on a new phone, the settings on a phone in use.
        onNo = { if (!nav.back()) nav.restart(Route.Main()) },
    )
}

/**
 * The real screen: the file the person chose ([rememberImportAction]), or why it cannot be used. Nothing of the file
 * is taken before "yes": until then it is only read, and shown.
 */
@Composable
private fun ImportLive(live: Live) {
    val nav = LocalNav.current
    val locale = currentLocale
    val scope = rememberCoroutineScope()
    val read by chosenSettingsFile(live)
    val chooseAgain = rememberImportAction(open = false)
    val now = live.settingsNow()
    val book = live.bookNow()
    var busy by remember { mutableStateOf(false) }
    val today by rememberNow()

    val file = (read as? SettingsFiles.Read.Ok)?.file
    if (file == null) {
        ImportNoFile(newer = read == SettingsFiles.Read.Newer, wrong = read == SettingsFiles.Read.Wrong, onChoose = chooseAgain)
        return
    }
    // Shown is what this phone would go by: the file's part of it, fitted to this phone's recipes and edition.
    if (now == null || book == null) return
    val after = remember(now, file, book) { Mover.merged(now, file, book, Edition.readsTexts) }
    val made = remember(file, today, locale) {
        val at = SettingsFiles.madeAt(file) ?: Instant.EPOCH
        Times.date(at.atZone(ZoneId.systemDefault()).toLocalDate(), today, locale)
    }
    val place = file.destination
    val saved = Mover.saved(file, Edition.readsTexts)
    val rows = buildList {
        if (file.choices != null || file.recipes != null) {
            if (Edition.readsTexts) {
                add(
                    t(R.string.common_texts) to when (after.texts.mode) {
                        Mode.OFF -> t(R.string.common_off)
                        Mode.PICKED -> count(R.plurals.common_senders, Chooser.chosenSenders(after).size)
                        Mode.ALL -> t(R.string.common_all)
                    },
                )
            }
            add(
                t(R.string.common_notifications) to when (after.apps.mode) {
                    Mode.OFF -> t(R.string.common_off)
                    Mode.PICKED -> count(R.plurals.common_apps, Chooser.chosenApps(after).size)
                    Mode.ALL -> t(R.string.common_all)
                },
            )
        }
        if (file.recipes != null) {
            val names = after.recipes.map { use -> book[use.id]?.let { localized(it.recipe.name, locale) } ?: use.id }
            add(
                t(R.string.common_recipe) to when (names.size) {
                    0 -> t(R.string.common_custom)
                    1 -> names[0]
                    else -> t(R.string.home_recipes, "name" to names[0], "n" to names.size - 1)
                },
            )
        }
        val key = file.secrets?.key
        when {
            // The address came without its key, or without the value of a header: it is entered again on the next screen.
            Mover.secretsMissing(file) -> add(t(R.string.common_secret_key) to t(R.string.import_key))
            key != null -> add(t(R.string.common_secret_key) to t(R.string.key_state, "key" to DestinationState.tailOf(key)))
        }
        file.contributions?.takeIf { it.isNotEmpty() }?.let { add(t(R.string.settings_mine) to t(R.string.common_count, "n" to it.size)) }
        if (saved > 0) add(t(R.string.export_saved) to t(R.string.common_count, "n" to saved))
    }
    ImportPage(
        made = made,
        host = place?.let { Mover.hostOf(file) ?: it.url },
        url = place?.url,
        rows = rows,
        sendersLeftOut = if (Edition.readsTexts) 0 else Mover.senders(file),
        // Without an address in the file there is none to know: the next screen asks for it.
        yes = t(if (place != null) R.string.import_yes else R.string.common_next),
        onYes = {
            if (!busy) {
                busy = true
                val next = when {
                    place == null && now.destination == null -> Route.Destination()
                    Mover.secretsMissing(file) -> Route.Destination(DestinationStart.KeyOpen)
                    // Nothing is sent to the address in the file: the next screen says so and takes another.
                    place != null && Hosts.plainOutside(place.url) -> Route.Destination()
                    else -> Route.Permission
                }
                // Using the file is finished also when the screen is left; going on waits for it.
                val used = live.scope.async { live.mover.use(file) }
                scope.launch {
                    if (used.await()) {
                        // The file is in use now: it need not stay in memory, and this screen is done. Back from the
                        // next screen leads to where the person came from, not to a "don't use it" that is too late.
                        chosenSettingsFile(live).value = null
                        nav.back()
                        nav.go(next)
                    }
                    busy = false
                }
            }
        },
        onNo = {
            chosenSettingsFile(live).value = null
            if (!nav.back()) nav.restart(Route.Main())
        },
    )
}

/**
 * No file to show: none was chosen yet, or the chosen one is not a settings file this app can read. The design has no
 * picture of this.
 *
 * @param newer the file was made by a later version of the app
 * @param wrong the file is not a settings file of this app
 */
@Composable
private fun ImportNoFile(newer: Boolean, wrong: Boolean, onChoose: () -> Unit) {
    val nav = LocalNav.current
    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = { PrimaryButton(text = t(R.string.settings_import), onClick = onChoose) },
    ) {
        Column(
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                newer -> Txt(t(R.string.import_newer), style = Type.titleSub)
                else -> {
                    if (wrong) Txt(t(R.string.import_wrong), style = Type.title, modifier = Modifier.semantics { heading() })
                    Txt(t(R.string.import_wrong_fix), style = Type.titleSub, color = if (wrong) Pick.colors.sub else Color.Unspecified)
                }
            }
        }
    }
}

/**
 * The screen as it is drawn, for the samples of the design and for the real app.
 *
 * @param made the day the file was made, as the app's language writes it
 * @param host the server's name inside the address, shown large; null when the file has no address
 * @param rows what else the file holds: a name and a value each
 * @param sendersLeftOut how many senders of the file the edition that reads no texts leaves out
 * @param yes the words of the button that takes the file
 */
@Composable
private fun ImportPage(
    made: String,
    host: String?,
    url: String?,
    rows: List<Pair<String, String>>,
    sendersLeftOut: Int,
    yes: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
) {
    val nav = LocalNav.current
    // Opened from the settings, the phone is already set up: the file replaces what is there.
    val replaces = nav.routes.any { it is Route.Settings }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            PrimaryButton(text = yes, onClick = onYes)
            TextButton(text = t(R.string.import_no), onClick = onNo)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.import_title), style = Type.title, modifier = Modifier.semantics { heading() })
            val madeOn = t(R.string.import_sub, "date" to made)
            Txt(
                if (replaces) madeOn + " " + t(R.string.import_replace) else madeOn,
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        if (host != null && url != null) {
            ToneBox(
                tone = BoxTone.Blue,
                corner = 18.dp,
                padding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                gap = 4.dp,
            ) {
                Txt(t(R.string.import_dest), style = ts(15, 600), color = Pick.colors.blueSub)
                Txt(host, style = ts(32, 700, 1.25, -0.02), color = Pick.colors.blue)
                Txt(url, style = ts(14), color = Pick.colors.blueSub)
            }
        } else {
            // A file made without the address. (The design has no picture of this; the place is ours.)
            ToneBox(tone = BoxTone.Grey, corner = 18.dp, padding = PaddingValues(horizontal = 18.dp, vertical = 20.dp)) {
                Txt(t(R.string.import_no_dest), style = ts(15, line = 1.5))
            }
        }
        if (rows.isNotEmpty() || sendersLeftOut > 0) {
            BoxWithConstraints {
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                // The names share one column: as wide as the widest name of the language, at least the design's 84.
                val labelWidth = remember(rows, measurer, density) {
                    with(density) {
                        val widest = rows.maxOfOrNull { measurer.measure(it.first, ImportLabelStyle, maxLines = 1).size.width } ?: 0
                        maxOf(84.dp.roundToPx(), widest).toDp()
                    }
                }
                val stacked = mustStack(
                    pairs = rows,
                    firstStyle = ImportLabelStyle,
                    secondStyle = ImportValueStyle,
                    width = maxWidth,
                    firstWidth = labelWidth,
                    gap = 12.dp,
                )
                Column {
                    rows.forEach { (label, value) ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                                .bottomLine(Pick.colors.line)
                                .defaultMinSize(minHeight = 52.dp)
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            LabelValue(
                                modifier = Modifier.fillMaxWidth(),
                                gap = 12.dp,
                                labelWidth = labelWidth,
                                stacked = stacked,
                                label = { Txt(label, style = ImportLabelStyle, color = Pick.colors.sub) },
                                value = { Txt(value, style = ImportValueStyle) },
                            )
                        }
                    }
                    // A file made by the edition that reads texts, opened in one that reads none: its senders stay out,
                    // and the screen says so under the list. (The design has no picture of this; the place is ours.)
                    if (sendersLeftOut > 0) {
                        Txt(
                            count(R.plurals.import_no_texts_play, sendersLeftOut),
                            style = Type.note,
                            color = Pick.colors.sub,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
        ToneBox(
            tone = BoxTone.Orange,
            corner = 14.dp,
            padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            gap = 2.dp,
        ) {
            Txt(t(R.string.import_warn), style = ts(16, 700), color = Pick.colors.orangeDeep)
            Txt(t(R.string.import_warn_why), style = Type.note, color = Pick.colors.orangeSub)
        }
    }
}
