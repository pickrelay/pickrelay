package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.HomeState
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.Samples
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.Expander
import io.github.pickrelay.ui.kit.LaterButton
import io.github.pickrelay.ui.kit.LockIcon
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
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.stateButtonsGoBelow
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.kit.topLine
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/** The banks of the sample recipe that the first-run screens talk about. */
internal val ChosenSampleBanks: List<SampleBank> get() = SampleBanks.filter { it.id == "nh" || it.id == "wr" }

/**
 * What the app needs to be allowed (4): reading texts, reading app notifications, and running without
 * battery limits. The Play edition (28) never asks for texts and first says, in a blue box, what will be
 * read and where it goes.
 *
 * The switches here only act out the answers; the real questions to Android come with the engine.
 */
@Composable
fun PermissionScreen() {
    val nav = LocalNav.current
    val readsTexts = Edition.readsTexts
    var texts by rememberSaveable { mutableStateOf(true) }
    var apps by rememberSaveable { mutableStateOf(false) }
    var battery by rememberSaveable { mutableStateOf(false) }
    var helpOpen by rememberSaveable { mutableStateOf(true) }
    val textsOn = readsTexts && texts
    val ready = apps && (textsOn || !readsTexts)

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 3, label = t(R.string.common_step, "n" to 3))
            }
        },
        bottomBar = {
            if (ready) {
                PrimaryButton(text = t(R.string.common_next), onClick = { nav.go(Route.Ready) })
            } else {
                PrimaryButton(
                    text = t(
                        when {
                            !readsTexts -> R.string.perm_agree
                            textsOn -> R.string.perm_need_apps
                            else -> R.string.perm_need_texts
                        },
                    ),
                    // Turns on the first one that is still off.
                    onClick = { if (readsTexts && !texts) texts = true else apps = true },
                )
                LaterButton(
                    text = t(R.string.perm_later),
                    note = t(
                        when {
                            textsOn -> R.string.perm_later_apps
                            apps -> R.string.perm_later_texts
                            else -> R.string.perm_later_none
                        },
                    ),
                    onClick = { nav.restart(Route.Home(if (readsTexts) HomeState.PermissionOff else HomeState.NeverTurnedOn)) },
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                count(R.plurals.perm_title, if (readsTexts) 3 else 2),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            Txt(t(if (readsTexts) R.string.perm_sub else R.string.perm_sub_apps), style = Type.titleSub, color = Pick.colors.sub)
        }

        if (!readsTexts) PermissionTellFirst()

        BoxWithConstraints {
            // Decided for all rows at once, and for both words a button can show, so that no row jumps when it is pressed.
            val below = stateButtonsGoBelow(
                labels = listOf(t(R.string.common_on), t(R.string.common_turn_on)),
                wordsMin = PermissionWordsMin,
                width = maxWidth,
            )
            Column {
                if (readsTexts) {
                    PermissionRow(t(R.string.perm_texts), t(R.string.perm_texts_why), on = texts, below = below, onFlip = { texts = !texts })
                }
                PermissionRow(t(R.string.perm_apps), t(R.string.perm_apps_why), on = apps, below = below, onFlip = { apps = !apps })
                PermissionRow(t(R.string.perm_battery), t(R.string.perm_battery_why), on = battery, below = below, onFlip = { battery = !battery })
            }
        }

        // An app installed from the Play Store is never held back by "restricted settings".
        if (readsTexts) {
            ToneBox(tone = BoxTone.Grey, corner = 14.dp, padding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                Expander(
                    title = t(R.string.perm_stuck),
                    open = helpOpen,
                    onToggle = { helpOpen = !helpOpen },
                    minHeight = 52.dp,
                ) {
                    PermissionSteps(listOf(t(R.string.perm_stuck_1), t(R.string.perm_stuck_2), t(R.string.perm_stuck_3)))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LockIcon(color = Pick.colors.ink)
            Txt(t(R.string.perm_no_screen), style = Type.note, color = Pick.colors.sub)
        }
    }
}

/** The words of a row keep at least twelve letters of the line that says why (14) next to the button. */
private val PermissionWordsMin: Dp
    @Composable
    @ReadOnlyComposable
    get() = 14.scaled * 12

/**
 * One thing to allow: its name, why, and the switch that shows whether it is on.
 *
 * @param below the button goes under the words (large text); the same for every row
 */
@Composable
private fun PermissionRow(name: String, why: String, on: Boolean, below: Boolean, onFlip: () -> Unit) {
    val label = t(if (on) R.string.common_on_label else R.string.common_turn_on_label, "name" to name)
    WordsAndButton(
        wordsMin = PermissionWordsMin,
        modifier = Modifier
            .fillMaxWidth()
            .bottomLine(Pick.colors.line)
            // 1 more below for the line, which takes room in the design.
            .padding(top = 18.dp, bottom = 19.dp),
        gap = 16.dp,
        stackGap = 12.dp,
        stacked = below,
        words = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(name, style = ts(17, 600))
                Txt(why, style = Type.note, color = Pick.colors.sub)
            }
        },
        button = {
            StateButton(
                text = t(if (on) R.string.common_on else R.string.common_turn_on),
                on = on,
                onClick = onFlip,
                modifier = Modifier.semantics { contentDescription = label },
            )
        },
    )
}

/** Numbered steps, the numbers in their own narrow column. */
@Composable
private fun PermissionSteps(steps: List<String>) {
    val locale = currentLocale
    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { index, step ->
            Row(Modifier.semantics(mergeDescendants = true) {}) {
                Txt(
                    String.format(locale, "%d.", index + 1),
                    style = Type.note,
                    color = Pick.colors.sub,
                    align = TextAlign.End,
                    modifier = Modifier.width(20.scaled).padding(end = 4.scaled),
                )
                Txt(step, style = Type.note, color = Pick.colors.sub, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * The blue box of the Play edition: before the switch is turned on it says what is read, where it goes, and
 * that this also happens while the app is closed. Google Play asks for this, so it is never left out.
 */
@Composable
private fun PermissionTellFirst() {
    ToneBox(tone = BoxTone.Blue, gap = 4.dp) {
        Txt(t(R.string.perm_tell), style = ts(16, 700, 1.5), modifier = Modifier.padding(bottom = 4.dp))
        FactRows(
            rows = listOf(
                t(R.string.perm_tell_apps) to ChosenSampleBanks.flatMap { it.apps }.joinToString(", "),
                t(R.string.common_destination) to Samples.DESTINATION_HOST,
            ),
            labelColor = Pick.colors.blueSub,
        )
        Txt(
            t(R.string.perm_tell_closed, "app_name" to t(R.string.app_name)),
            style = Type.note,
            color = Pick.colors.blueSub,
            // 6 more above the line, 1 for the line itself and 10 under it.
            modifier = Modifier.padding(top = 6.dp).topLine(Pick.colors.blueLine).padding(top = 11.dp),
        )
    }
}
