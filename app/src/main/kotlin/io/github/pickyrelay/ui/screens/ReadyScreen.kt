package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.HomeState
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.rememberAllowed
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.app.statusNow
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.RecipeSource
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.recipe.name
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.ui.permission.rememberPermissionGrantAction
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.StateButton
import io.github.pickyrelay.ui.kit.StepBars
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.stateButtonsGoBelow
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.util.Locale

/**
 * Ready (5): what is read and where it goes, at a glance, and the one question that is left — whether to
 * keep a quiet notification that shows the app is working.
 *
 * The real app shows what the person chose and asks Android to let the notification show (from Android 13 on;
 * before that it shows without asking, and there is no button). On a stage the button only acts out the answer.
 */
@Composable
fun ReadyScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    val live = LocalWorld.current.live
    val settings = live?.settingsNow()
    val status = live?.statusNow()
    val book = live?.bookNow()
    val allowed = rememberAllowed(live)
    val askQuiet = rememberPermissionGrantAction(Permissions.notifyPermissions)
    var actedQuiet by rememberSaveable { mutableStateOf(false) }
    val quiet = if (live != null) allowed.quiet else actedQuiet
    // Nothing to press where Android shows the notification without asking, and it shows.
    val quietButton = live == null || !(quiet && Permissions.notifyPermissions.isEmpty())
    val flipQuiet: () -> Unit = {
        when {
            live == null -> actedQuiet = !actedQuiet
            // Android's own question; once it was refused for good, the phone's page for this app opens instead.
            !quiet && !Permissions.mayNotify(context) -> askQuiet()
            else -> Permissions.open(context, Permissions.notificationSettingsIntent(context))
        }
    }
    val banks = ChosenSampleBanks.joinToString(", ") { it.name }
    // The moment before the real app has read what was chosen: nothing can be said yet.
    val known = live == null || settings != null

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 4, label = t(R.string.common_step, "n" to 4))
            }
        },
        bottomBar = {
            // The setup is over: Home is where the app starts from now on. The real home finds its own state.
            PrimaryButton(
                text = t(R.string.common_home),
                onClick = { nav.restart(Route.Home(if (live != null) HomeState.Normal else HomeState.Empty)) },
            )
        },
    ) {
        if (!known) return@PickScaffold
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.ready_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.ready_sub), style = Type.titleSub, color = Pick.colors.sub)
        }

        Column {
            ReadyRow(
                label = t(R.string.ready_reads),
                value = if (settings != null) {
                    readsOf(settings, book)
                } else {
                    t(if (Edition.readsTexts) R.string.ready_reads_both else R.string.ready_reads_apps, "names" to banks)
                },
            )
            val destination = settings?.destination
            when {
                settings == null ->
                    ReadyRow(label = t(R.string.common_destination), value = Samples.DESTINATION_HOST, valueColor = Pick.colors.blue)
                // Started without a server: what comes is kept on this phone.
                destination == null -> ReadyRow(label = t(R.string.common_destination), value = t(R.string.ready_no_dest))
                else -> ReadyRow(
                    label = t(R.string.common_destination),
                    value = Hosts.hostOf(destination.url) ?: destination.url,
                    valueColor = Pick.colors.blue,
                    // "Test later": said until the server got something for the first time.
                    note = if (status != null && status.lastOkAt == null) t(R.string.ready_untested) else null,
                )
            }
        }

        ToneBox(tone = BoxTone.Grey) {
            val name = t(R.string.perm_quiet)
            val label = t(if (quiet) R.string.common_on_label else R.string.common_turn_on_label, "name" to name)
            BoxWithConstraints {
                // The words keep at least twelve letters of the line that says why (14) next to the button.
                // Decided for both words the button can show, so that the box does not jump when it is pressed.
                val wordsMin = 14.scaled * 12
                val below = stateButtonsGoBelow(
                    labels = listOf(t(R.string.common_on), t(R.string.common_turn_on)),
                    wordsMin = wordsMin,
                    width = maxWidth,
                )
                val words: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(t(if (quiet) R.string.ready_quiet else R.string.ready_quiet_ask), style = ts(16, 600, 1.5))
                        Txt(t(R.string.ready_quiet_why), style = Type.note, color = Pick.colors.sub)
                    }
                }
                if (!quietButton) {
                    words()
                } else {
                    WordsAndButton(
                        wordsMin = wordsMin,
                        gap = 16.dp,
                        stackGap = 12.dp,
                        stacked = below,
                        words = words,
                        button = {
                            StateButton(
                                text = t(if (quiet) R.string.common_on else R.string.common_turn_on),
                                on = quiet,
                                onClick = flipQuiet,
                                modifier = Modifier.semantics { contentDescription = label },
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * What is read: the banks or apps of the recipes in use by name, as the design says it ("Texts and app notifications
 * from …"), when everything chosen came with a recipe; else how many senders and apps, or all of them. App
 * notifications that are only kept (no app chosen yet) are said to stay on this phone.
 */
@Composable
private fun readsOf(settings: Settings, book: Book?): String {
    val locale = currentLocale
    val texts = settings.texts
    val apps = settings.apps
    // With the ones the recipes in use read.
    val senders = Chooser.chosenSenders(settings).size
    val chosenApps = Chooser.chosenApps(settings).size
    val textNames = if (texts.mode == Mode.PICKED && texts.picked.isEmpty()) recipeNames(settings, book, locale, texts = true) else null
    val appNames = if (apps.mode == Mode.PICKED && apps.picked.isEmpty()) recipeNames(settings, book, locale, texts = false) else null
    val readsTexts = Edition.readsTexts && texts.mode == Mode.PICKED && senders > 0
    val readsApps = apps.mode == Mode.PICKED && chosenApps > 0
    // The same banks both ways: one line says it.
    if (readsTexts && readsApps && textNames != null && textNames == appNames) return t(R.string.ready_reads_both, "names" to textNames)
    val lines = buildList {
        if (Edition.readsTexts) {
            when {
                texts.mode == Mode.ALL -> add(t(R.string.common_texts) + " · " + t(R.string.common_all))
                readsTexts -> add(t(R.string.ready_reads_texts, "names" to (textNames ?: count(R.plurals.common_senders, senders))))
            }
        }
        when {
            apps.mode == Mode.ALL -> add(t(R.string.common_notifications) + " · " + t(R.string.common_all))
            readsApps -> add(t(R.string.ready_reads_apps, "names" to (appNames ?: count(R.plurals.common_apps, chosenApps))))
            settings.keep.on -> add(t(R.string.perm_tell_only_save))
        }
    }
    return if (lines.isEmpty()) t(R.string.one_nothing) else lines.joinToString("\n")
}

/**
 * The names of what the recipes in use read through one channel: the bank of a sender or an app where the recipe has
 * banks, else the name the recipe gives it. Null when there is nothing to name, or the list is not read yet.
 */
private fun recipeNames(settings: Settings, book: Book?, locale: Locale, texts: Boolean): String? {
    if (book == null) return null
    val names = LinkedHashSet<String>()
    for (use in settings.recipes) {
        val recipe = book[use.id]?.recipe ?: continue
        val sources: List<RecipeSource> = if (texts) recipe.sources.sms else recipe.sources.push
        for (source in sources) {
            if (!RecipeChoices.reads(use, source)) continue
            // A number two banks share is named by the banks the person chose.
            if (use.rows != null && source.institution != null && source.institution !in use.rows) continue
            val row = source.institution?.let { id -> recipe.institutions.firstOrNull { it.id == id } }
            names += row?.let { localized(it.name, locale) } ?: source.name(locale)
        }
    }
    return names.takeIf { it.isNotEmpty() }?.joinToString(", ")
}

/** A small label with its answer under it, and a line below. [note] says more about the answer, in small letters. */
@Composable
private fun ReadyRow(label: String, value: String, valueColor: Color = Pick.colors.ink, note: String? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .bottomLine(Pick.colors.line)
            // 1 more below for the line, which takes room in the design.
            .padding(top = 16.dp, bottom = 17.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Txt(label, style = ts(14), color = Pick.colors.sub)
        Txt(value, style = ts(17, 600, 1.45), color = valueColor)
        if (note != null) Txt(note, style = Type.note, color = Pick.colors.sub)
    }
}
