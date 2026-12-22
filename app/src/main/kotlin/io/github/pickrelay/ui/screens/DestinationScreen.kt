package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.DestinationStart
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.ui.kit.LaterButton
import io.github.pickrelay.ui.kit.PickInput
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.StepBars
import io.github.pickrelay.ui.kit.TextButton
import io.github.pickrelay.ui.kit.Tone
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts
import java.text.NumberFormat
import kotlinx.coroutines.delay

/** How long the acted-out test shows "sending". */
private const val TestMillis = 700L

/**
 * Where to send (3), with the secret key open (35) and the three ways a test fails that the design draws
 * (36 · 37 · 38). Opened from Home it changes a destination that is already in use (44): nothing changes
 * until "save".
 *
 * @param start the state the screen opens in
 * @param edit true when it is opened from Home
 */
@Composable
fun DestinationScreen(start: DestinationStart = DestinationStart.Plain, edit: Boolean = false) {
    val nav = LocalNav.current
    val locale = currentLocale
    val state = rememberSaveable(saver = DestinationState.Saver) { DestinationState(edit, start) }

    LaunchedEffect(state.phase) {
        if (state.phase == 1) {
            delay(TestMillis)
            state.finishTest()
        }
    }

    val toHome = { if (!nav.back()) nav.restart(Route.Home()) }
    val testLabel = t(
        when {
            state.phase == 1 -> R.string.test_sending
            state.failure != null -> R.string.test_again
            else -> R.string.test_send
        },
    )

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                if (!edit) StepBars(step = 2, label = t(R.string.common_step, "n" to 2))
            }
        },
        bottomBar = {
            if (state.changed) {
                Txt(
                    t(R.string.dest_edit_note),
                    style = Type.note,
                    color = Pick.colors.sub,
                    align = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.phase != 2 && !state.saved) {
                PrimaryButton(text = testLabel, onClick = { state.test() }, tone = Tone.Blue)
            }
            if (edit) {
                when {
                    state.changed && state.phase == 0 -> TextButton(text = t(R.string.dest_save_untested), onClick = { state.save() })
                    state.changed && state.phase == 2 -> PrimaryButton(text = t(R.string.common_save), onClick = { state.save() })
                    !state.changed && (state.phase == 2 || state.saved) -> PrimaryButton(text = t(R.string.common_home), onClick = toHome)
                }
            } else {
                if (state.failure != null) {
                    LaterButton(text = t(R.string.test_later), note = t(R.string.test_later_why), onClick = { nav.go(Route.Permission) })
                }
                if (state.phase == 2) PrimaryButton(text = t(R.string.common_next), onClick = { nav.go(Route.Permission) })
            }
        },
        bodyGap = 18.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                t(if (edit) R.string.common_destination else R.string.dest_title),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            Txt(
                if (edit) t(R.string.home_last, "when" to SampleTime.minutesAgo(3, locale)) else t(R.string.dest_sub),
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }
        if (state.saved) {
            Txt(
                t(if (state.url.isBlank()) R.string.dest_saved_none else R.string.common_saved),
                style = ts(16, 600, 1.5),
                color = Pick.colors.blue,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The field itself is named after this label; read aloud once is enough.
            Txt(t(R.string.dest_address), style = Type.section, modifier = Modifier.clearAndSetSemantics {})
            PickInput(
                value = state.url,
                onValueChange = { state.typeUrl(it) },
                label = t(R.string.dest_address),
                error = state.problem != null || state.failure == TestFailure.Address,
                // An address must be readable to its last letter (a mistyped one is found by reading it):
                // one that does not fit on a line goes on to the next line instead of being cut at the edge.
                singleLine = false,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { state.test() }),
            )
            state.problem?.let { problem ->
                DestinationAlert(t(if (problem == AddressProblem.Empty) R.string.dest_empty else R.string.fail_format))
            }
            if (state.unencrypted) Txt(t(R.string.dest_plain), style = Type.note, color = Pick.colors.sub)
        }

        state.failure?.let { DestinationFailure(it, state) }

        if (state.phase == 2) {
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Txt(t(R.string.test_ok), style = ts(16, 600), color = Pick.colors.blue)
                Txt(
                    if (state.key.isNotEmpty()) {
                        t(R.string.test_ok_key)
                    } else {
                        t(R.string.test_ok_note, "sec" to NumberFormat.getInstance(locale).format(0.3))
                    },
                    style = Type.note,
                    color = Pick.colors.sub,
                )
            }
        }

        DestinationOptions(state = state, onStartWithout = { nav.go(Route.Permission) })

        if (!edit && state.failure == null) DestinationPreview()
    }
}
