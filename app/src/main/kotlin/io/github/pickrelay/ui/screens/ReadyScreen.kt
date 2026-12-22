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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.Edition
import io.github.pickrelay.app.HomeState
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.Samples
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
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.stateButtonsGoBelow
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/**
 * Ready (5): what is read and where it goes, at a glance, and the one question that is left — whether to
 * keep a quiet notification that shows the app is working.
 */
@Composable
fun ReadyScreen() {
    val nav = LocalNav.current
    var quiet by rememberSaveable { mutableStateOf(false) }
    val banks = ChosenSampleBanks.joinToString(", ") { it.name }

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 4, label = t(R.string.common_step, "n" to 4))
            }
        },
        bottomBar = {
            // The setup is over: Home is where the app starts from now on.
            PrimaryButton(text = t(R.string.common_home), onClick = { nav.restart(Route.Home(HomeState.Empty)) })
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.ready_title), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.ready_sub), style = Type.titleSub, color = Pick.colors.sub)
        }

        Column {
            ReadyRow(
                label = t(R.string.ready_reads),
                value = t(if (Edition.readsTexts) R.string.ready_reads_both else R.string.ready_reads_apps, "names" to banks),
            )
            ReadyRow(label = t(R.string.common_destination), value = Samples.DESTINATION_HOST, valueColor = Pick.colors.blue)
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
                WordsAndButton(
                    wordsMin = wordsMin,
                    gap = 16.dp,
                    stackGap = 12.dp,
                    stacked = below,
                    words = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Txt(t(if (quiet) R.string.ready_quiet else R.string.ready_quiet_ask), style = ts(16, 600, 1.5))
                            Txt(t(R.string.ready_quiet_why), style = Type.note, color = Pick.colors.sub)
                        }
                    },
                    button = {
                        StateButton(
                            text = t(if (quiet) R.string.common_on else R.string.common_turn_on),
                            on = quiet,
                            onClick = { quiet = !quiet },
                            modifier = Modifier.semantics { contentDescription = label },
                        )
                    },
                )
            }
        }
    }
}

/** A small label with its answer under it, and a line below. */
@Composable
private fun ReadyRow(label: String, value: String, valueColor: Color = Pick.colors.ink) {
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
    }
}
