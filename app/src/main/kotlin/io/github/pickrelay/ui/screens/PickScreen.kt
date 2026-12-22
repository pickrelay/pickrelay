package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.LockIcon
import io.github.pickrelay.ui.kit.NavRow
import io.github.pickrelay.ui.kit.OutlineCard
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PickSwitch
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.Segmented
import io.github.pickrelay.ui.kit.StepBars
import io.github.pickrelay.ui.kit.Tone
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.WordsAndButton
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/** How many senders and apps the sample person has chosen so far. */
private const val PickChosenSenders = 3
private const val PickChosenApps = 2

/** The three ways to read texts or app notifications, in the order the screen shows them. */
private const val PickOff = 0
private const val PickChosen = 1
private const val PickAll = 2

/**
 * Screens 6 and 27 — "Custom setup", step 1 of 4. Texts and app notifications are set separately to
 * off / only chosen / all, and notifications can be saved on the phone first to choose from them later.
 *
 * The Play edition never reads texts: it has no card for texts, no "off" for app notifications (there would
 * be nothing left to read), and a line that says notifications of the texting app are not read either.
 */
@Composable
fun PickScreen() {
    val nav = LocalNav.current
    var texts by rememberSaveable { mutableIntStateOf(if (Edition.readsTexts) PickChosen else PickOff) }
    var apps by rememberSaveable { mutableIntStateOf(PickChosen) }
    var saveFirst by rememberSaveable { mutableStateOf(true) }
    val ways = listOf(t(R.string.common_off), t(R.string.common_chosen), t(R.string.common_all))

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 1, label = t(R.string.common_step, "n" to 1))
            }
        },
        bodyGap = 16.dp,
        bottomBar = {
            if (texts != PickOff || apps != PickOff) {
                // Where to send comes next in both editions, as after the recipe settings.
                PrimaryButton(text = t(R.string.common_next), onClick = { nav.go(Route.Destination()) })
            } else {
                PrimaryButton(text = t(R.string.pick_need), onClick = {}, enabled = false)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.common_custom), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.pick_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        if (Edition.readsTexts) {
            PickCard(title = t(R.string.common_texts)) {
                Segmented(options = ways, selected = texts, onSelect = { texts = it })
                when (texts) {
                    PickChosen -> PickLink(count(R.plurals.pick_senders, PickChosenSenders)) { nav.go(Route.Numbers()) }
                    PickAll -> {
                        // Said once, not asked: the person decides what goes out.
                        Txt(t(R.string.pick_texts_all), style = Type.note, color = Pick.colors.sub)
                        PickLink(t(R.string.pick_senders_except)) { nav.go(Route.Numbers()) }
                    }
                    else -> Txt(t(R.string.pick_texts_off), style = Type.note, color = Pick.colors.sub)
                }
            }
        }
        PickCard(title = t(R.string.common_notifications)) {
            if (Edition.isPlay) {
                Segmented(options = ways.drop(1), selected = apps - 1, onSelect = { apps = it + 1 })
            } else {
                Segmented(options = ways, selected = apps, onSelect = { apps = it })
            }
            when (apps) {
                PickChosen -> PickLink(count(R.plurals.pick_apps, PickChosenApps)) { nav.go(Route.Keep()) }
                PickAll -> {
                    Txt(t(R.string.pick_apps_all), style = Type.note, color = Pick.colors.sub)
                    PickLink(t(R.string.pick_apps_except)) { nav.go(Route.Keep()) }
                }
                else -> Txt(t(R.string.pick_apps_off), style = Type.note, color = Pick.colors.sub)
            }
        }
        // Saving needs app notifications to be read at all.
        if (apps != PickOff) {
            val saveTitle = t(R.string.common_save_first)
            ToneBox(BoxTone.Yellow, corner = 18.dp) {
                WordsAndButton(
                    // The line that says why keeps at least ten of its letters (14) next to the switch;
                    // with less room (a narrow phone with the largest text) the switch goes under the words.
                    wordsMin = 14.scaled * 10,
                    gap = 16.dp,
                    stackGap = 8.dp,
                    words = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Txt(saveTitle, style = ts(17, 700), color = Pick.colors.onYellow)
                            Txt(t(R.string.pick_save_why), style = Type.note, color = Pick.colors.yellowSub)
                        }
                    },
                    // Ink, not blue: what is saved stays on this phone.
                    button = { PickSwitch(checked = saveFirst, onChange = { saveFirst = it }, label = saveTitle, tone = Tone.Ink) },
                )
            }
        }
        if (Edition.isPlay) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LockIcon(color = Pick.colors.ink)
                Txt(t(R.string.pick_texting_play), style = Type.note, color = Pick.colors.sub, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** One thing the app can read: its name, the ways to read it, and what the chosen way means. */
@Composable
private fun PickCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlineCard(gap = 12.dp) {
        Txt(title, style = ts(18, 700), modifier = Modifier.semantics { heading() })
        content()
    }
}

/** A line inside a card that opens the list to choose from. */
@Composable
private fun PickLink(text: String, onClick: () -> Unit) {
    NavRow(
        label = text,
        onClick = onClick,
        minHeight = 52.dp,
        labelStyle = ts(16, 600),
        labelColor = Pick.colors.ink,
        divider = false,
    )
}
