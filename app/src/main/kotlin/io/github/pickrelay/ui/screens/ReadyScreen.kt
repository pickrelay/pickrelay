package io.github.pickrelay.ui.screens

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
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.HomeState
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.LocalWorld
import io.github.pickrelay.app.Route
import io.github.pickrelay.app.rememberAllowed
import io.github.pickrelay.app.settingsNow
import io.github.pickrelay.app.statusNow
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.permission.Permissions
import io.github.pickrelay.relay.Mode
import io.github.pickrelay.relay.Settings
import io.github.pickrelay.send.Hosts
import io.github.pickrelay.ui.permission.rememberPermissionGrantAction
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.StateButton
import io.github.pickrelay.ui.kit.StepBars
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.WordsAndButton
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.stateButtonsGoBelow
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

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
                    readsOf(settings)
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
 * What is read, for what the person chose by hand: how many senders and apps, or all of them. App notifications
 * that are only kept (no app chosen yet) are said to stay on this phone.
 */
@Composable
private fun readsOf(settings: Settings): String {
    val texts = settings.texts
    val apps = settings.apps
    val lines = buildList {
        if (Edition.readsTexts) {
            when {
                texts.mode == Mode.ALL -> add(t(R.string.common_texts) + " · " + t(R.string.common_all))
                texts.mode == Mode.PICKED && texts.picked.isNotEmpty() ->
                    add(t(R.string.ready_reads_texts, "names" to count(R.plurals.common_senders, texts.picked.size)))
            }
        }
        when {
            apps.mode == Mode.ALL -> add(t(R.string.common_notifications) + " · " + t(R.string.common_all))
            apps.mode == Mode.PICKED && apps.picked.isNotEmpty() ->
                add(t(R.string.ready_reads_apps, "names" to count(R.plurals.common_apps, apps.picked.size)))
            settings.keep.on -> add(t(R.string.perm_tell_only_save))
        }
    }
    return if (lines.isEmpty()) t(R.string.one_nothing) else lines.joinToString("\n")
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
