package io.github.pickyrelay.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.DestinationStart
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.send.Fail
import io.github.pickyrelay.send.Tested
import io.github.pickyrelay.ui.kit.LaterButton
import io.github.pickyrelay.ui.kit.PickInput
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.StepBars
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.text.NumberFormat
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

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
    val context = LocalContext.current
    val locale = currentLocale
    val world = LocalWorld.current
    val live = world.live
    val state = rememberSaveable(saver = remember(live) { DestinationState.saver(live?.memory) }) {
        DestinationState(edit, start, real = live != null)
    }
    // The made-up alert of this phone's country: the preview shows it, and the test sends this very one.
    val shown = shownAlert()

    // The real app starts from the saved server, and from why nothing reaches it when that is so (design §36).
    if (live != null) {
        LaunchedEffect(state) {
            if (!state.loaded) state.load(live.server(), live.failing(), live.lastOkAt())
        }
    }

    LaunchedEffect(state.phase) {
        if (state.phase == 1) {
            if (live == null) {
                // On a stage nothing is sent: the test is acted out.
                delay(TestMillis)
                state.finishTest()
            } else {
                val result = live.test(state.url, state.key, state.headers, shown.alert)
                // Home tells how many tests the server took, until something else was sent.
                if (result is Tested.Ok) world.countTest()
                state.finish(result)
            }
        }
    }

    // Stores what the fields hold, or that there is no server, and goes on ([then]) only once it is stored: a phone
    // that is full stores nothing, and then the screen stays and says so. The storing itself is finished also when the
    // screen is left meanwhile. On a stage there is nothing to store.
    val scope = rememberCoroutineScope()
    fun keep(tested: Boolean, withoutServer: Boolean = false, then: () -> Unit) {
        if (live == null) return then()
        if (!state.startStoring()) return
        val url = if (withoutServer) "" else state.url
        val key = state.key
        val headers = state.headers
        val stored = live.scope.async { live.saveServer(url, key, headers, tested) }
        scope.launch { if (state.endStoring(stored.await())) then() }
    }
    val save = { if (state.mayBeUsed()) keep(tested = state.phase == 2) { state.save() } }
    val toPermission: () -> Unit = { nav.go(Route.Permission) }

    // "Show me how", for a person who has no server: the guide this build names (the brand's brand.json), in the
    // language the app is shown in, opened in the phone's internet app. A build that names none does not offer it.
    // On a sample of the design the button only acts.
    fun open(url: HttpUrl) {
        Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())), fallback = null)
    }
    val onGuide: (() -> Unit)? = if (live == null) {
        {}
    } else {
        remember(live, locale) { live.relay.aboutLinks.guideUrl(locale) }?.let { url -> { open(url) } }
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
            if (state.saveFailed) {
                // In the place of the note, right above the buttons: what was pressed did not happen.
                DestinationAlert(t(R.string.dest_save_failed), Modifier.fillMaxWidth(), TextAlign.Center)
            } else if (state.changed) {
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
            } else if (state.unchecked) {
                // The server took it, but does not check the key: after its code is fixed the test can be sent again.
                PrimaryButton(text = t(R.string.test_again), onClick = { state.test() }, tone = Tone.Blue)
            }
            if (edit) {
                when {
                    state.changed && state.phase == 0 -> TextButton(text = t(R.string.dest_save_untested), onClick = save)
                    state.changed && state.phase == 2 -> PrimaryButton(text = t(R.string.common_save), onClick = save)
                    !state.changed && (state.phase == 2 || state.saved) -> PrimaryButton(text = t(R.string.common_home), onClick = toHome)
                }
            } else {
                if (state.failure != null) {
                    LaterButton(
                        text = t(R.string.test_later),
                        note = t(R.string.test_later_why),
                        onClick = { keep(tested = false, then = toPermission) },
                    )
                }
                if (state.phase == 2) {
                    PrimaryButton(text = t(R.string.common_next), onClick = { keep(tested = true, then = toPermission) })
                }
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
                when {
                    !edit -> t(R.string.dest_sub)
                    live == null -> t(R.string.home_last, "when" to SampleTime.minutesAgo(3, locale))
                    else -> editNote(state)
                },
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
                error = state.problem != null || state.failure?.fail == Fail.ADDRESS,
                // An address must be readable to its last letter (a mistyped one is found by reading it):
                // one that does not fit on a line goes on to the next line instead of being cut at the edge.
                singleLine = false,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { state.test() }),
            )
            state.problem?.let { problem ->
                DestinationAlert(
                    t(
                        when (problem) {
                            AddressProblem.Empty -> R.string.dest_empty
                            AddressProblem.Format -> R.string.fail_format
                            AddressProblem.Plain -> R.string.fail_plain_fix
                        },
                    ),
                )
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
                // How many were sent and what became of them. When the server took the one with a wrong key too,
                // the box under this says so instead.
                // The example of a country is an alert about money; the app's own, of no country, is only an alert.
                val note = when (state.keyChecked) {
                    true -> t(if (shown.ofCountry) R.string.test_ok_key else R.string.test_ok_key_alert)
                    false -> null
                    null -> t(
                        if (shown.ofCountry) R.string.test_ok_note else R.string.test_ok_note_alert,
                        "sec" to NumberFormat.getInstance(locale).apply { maximumFractionDigits = 1 }.format(state.tookMs / 1000.0),
                    )
                }
                if (note != null) Txt(note, style = Type.note, color = Pick.colors.sub)
            }
            if (state.unchecked) DestinationUnchecked()
        }

        DestinationOptions(
            state = state,
            onGuide = onGuide,
            onStartWithout = { keep(tested = false, withoutServer = true, then = toPermission) },
        )

        if (!edit && state.failure == null) DestinationPreview(shown)
    }
}

/**
 * The line under the title of the edit screen (44) in the real app: when the server last got something, that it was
 * not tested yet, or that there is no server.
 */
@Composable
@ReadOnlyComposable
private fun editNote(state: DestinationState): String {
    val last = state.lastOkAt
    return when {
        !state.hasServer -> t(R.string.home_no_dest_sub)
        last == null -> t(R.string.ready_untested)
        else -> t(R.string.home_last, "when" to Times.passed(last, System.currentTimeMillis(), currentLocale))
    }
}
