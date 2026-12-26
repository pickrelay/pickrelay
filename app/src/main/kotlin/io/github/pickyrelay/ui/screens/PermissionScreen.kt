package io.github.pickyrelay.ui.screens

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.HomeState
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Needs
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.appNamer
import io.github.pickyrelay.app.rememberAllowed
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.ui.permission.rememberPermissionGrantAction
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.Expander
import io.github.pickyrelay.ui.kit.LaterButton
import io.github.pickyrelay.ui.kit.LockIcon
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
import io.github.pickyrelay.ui.kit.topLine
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/** The banks of the sample recipe that the first-run screens talk about. */
internal val ChosenSampleBanks: List<SampleBank> get() = SampleBanks.filter { it.id == "nh" || it.id == "wr" }

/**
 * What the app needs to be allowed (4): reading texts, reading app notifications, and running without
 * battery limits. The Play edition (28) never asks for texts and first says, in a blue box, what will be
 * read and where it goes.
 *
 * In the real app only what the person's choices need is asked (texts while texts are read, app notifications while
 * some are sent or kept), the buttons open Android's own question or the phone's settings, and what is on is read
 * from the phone each time the screen comes back. On a stage the switches only act out the answers.
 */
@Composable
fun PermissionScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    val live = LocalWorld.current.live
    val settings = live?.settingsNow()
    val allowed = rememberAllowed(live)
    val askTexts = rememberPermissionGrantAction(EditionParts.textPermissions)

    // The stage: both are needed, as for the sample recipe, and the answers are acted out.
    var actedTexts by rememberSaveable { mutableStateOf(true) }
    var actedApps by rememberSaveable { mutableStateOf(false) }
    var actedBattery by rememberSaveable { mutableStateOf(false) }
    var helpOpen by rememberSaveable { mutableStateOf(true) }

    val needs = if (settings != null) Needs.of(settings) else Needs(texts = Edition.readsTexts, apps = true)
    val texts = if (live != null) allowed.texts else actedTexts
    val apps = if (live != null) allowed.apps else actedApps
    val battery = if (live != null) allowed.battery else actedBattery
    val textsOn = needs.texts && texts
    val appsOn = needs.apps && apps
    val ready = (textsOn || !needs.texts) && (appsOn || !needs.apps)
    // The moment before the real app has read what was chosen: nothing can be said yet.
    val known = live == null || settings != null

    val flipTexts: () -> Unit = {
        when {
            live == null -> actedTexts = !actedTexts
            !texts -> askTexts()
            // Taken away where it was given: the phone's page for this app.
            else -> Permissions.open(context, Permissions.appDetailsIntent(context))
        }
    }
    val flipApps: () -> Unit = {
        if (live == null) actedApps = !actedApps else Permissions.open(context, Permissions.notificationAccessIntent())
    }
    val flipBattery: () -> Unit = {
        if (live == null) actedBattery = !actedBattery else Permissions.open(context, Permissions.batteryIntent(context))
    }

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 3, label = t(R.string.common_step, "n" to 3))
            }
        },
        bottomBar = {
            if (!known) return@PickScaffold
            if (ready) {
                PrimaryButton(text = t(R.string.common_next), onClick = { nav.go(Route.Ready) })
            } else {
                // Turns on the first one that is still off.
                val textsFirst = needs.texts && !texts
                PrimaryButton(
                    text = t(
                        when {
                            Edition.isPlay -> R.string.perm_agree
                            textsFirst -> R.string.perm_need_texts
                            else -> R.string.perm_need_apps
                        },
                    ),
                    onClick = { if (textsFirst) flipTexts() else flipApps() },
                )
                LaterButton(
                    text = t(R.string.perm_later),
                    note = t(
                        when {
                            textsOn -> R.string.perm_later_apps
                            appsOn -> R.string.perm_later_texts
                            else -> R.string.perm_later_none
                        },
                    ),
                    onClick = {
                        // The real home finds out by itself what is off.
                        val state = when {
                            live != null -> HomeState.Normal
                            Edition.readsTexts -> HomeState.PermissionOff
                            else -> HomeState.NeverTurnedOn
                        }
                        nav.restart(Route.Home(state))
                    },
                )
            }
        },
    ) {
        if (!known) return@PickScaffold
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                count(R.plurals.perm_title, 1 + (if (needs.texts) 1 else 0) + (if (needs.apps) 1 else 0)),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            // Android's question names sending for texts and replying for notifications: said for what is asked.
            Txt(
                t(
                    when {
                        needs.texts && needs.apps -> R.string.perm_sub
                        needs.texts -> R.string.perm_sub_texts
                        else -> R.string.perm_sub_apps
                    },
                ),
                style = Type.titleSub,
                color = Pick.colors.sub,
            )
        }

        if (Edition.isPlay) PermissionTellFirst(if (live != null && settings != null) tellOf(settings, live.appNamer()) else sampleTell())

        BoxWithConstraints {
            // Decided for all rows at once, and for both words a button can show, so that no row jumps when it is pressed.
            val below = stateButtonsGoBelow(
                labels = listOf(t(R.string.common_on), t(R.string.common_turn_on)),
                wordsMin = PermissionWordsMin,
                width = maxWidth,
            )
            Column {
                if (needs.texts) {
                    // "Only the senders you chose" is said only while it is true (design §44).
                    val why = if (settings?.texts?.mode == Mode.ALL) R.string.perm_texts_why_all else R.string.perm_texts_why
                    PermissionRow(t(R.string.perm_texts), t(why), on = texts, below = below, onFlip = flipTexts)
                }
                if (needs.apps) {
                    val why = when {
                        settings?.keep?.on == true -> R.string.perm_apps_why_saving
                        settings?.apps?.mode == Mode.ALL -> R.string.perm_apps_why_all
                        else -> R.string.perm_apps_why
                    }
                    PermissionRow(t(R.string.perm_apps), t(why), on = apps, below = below, onFlip = flipApps)
                }
                PermissionRow(t(R.string.perm_battery), t(R.string.perm_battery_why), on = battery, below = below, onFlip = flipBattery)
            }
        }

        // An app installed from the Play Store is never held back by "restricted settings".
        if (!Edition.isPlay && needs.apps) {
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
 * What the box of the Play edition says before notification access is turned on.
 *
 * @param saving nothing leaves the phone: the box is yellow, as everything that stays on the phone is
 * @param rows "what — value": the apps that are read, and where their notifications go
 */
private class Tell(val saving: Boolean, val title: String, val rows: List<Pair<String, String>>, val closing: String)

/** The box of the design (28): the apps of the sample recipe, sent to the sample server. */
@Composable
private fun sampleTell(): Tell = Tell(
    saving = false,
    title = t(R.string.perm_tell),
    rows = listOf(
        t(R.string.perm_tell_apps) to ChosenSampleBanks.flatMap { it.apps }.joinToString(", "),
        t(R.string.common_destination) to Samples.DESTINATION_HOST,
    ),
    closing = t(R.string.perm_tell_closed, "app_name" to t(R.string.app_name)),
)

/** The box for what the person chose (design §40): what is read, where it goes, and that it goes on while the app is closed. */
@Composable
private fun tellOf(settings: Settings, nameOf: (String) -> String): Tell {
    val appName = t(R.string.app_name)
    val host = settings.destination?.let { Hosts.hostOf(it.url) ?: it.url }
    val all = settings.apps.mode == Mode.ALL
    val chosen = if (settings.apps.mode == Mode.PICKED) Chooser.chosenApps(settings) else emptySet()
    val sends = host != null && (all || chosen.isNotEmpty())
    val destination = listOfNotNull(host?.let { t(R.string.common_destination) to it })
    return when {
        // No server, or no app chosen yet: notifications are only kept on this phone.
        !sends && settings.keep.on -> Tell(
            saving = true,
            title = t(R.string.perm_tell_only_save),
            rows = emptyList(),
            closing = t(R.string.perm_tell_only_save_closed, "app_name" to appName),
        )
        all -> Tell(
            saving = false,
            title = t(R.string.perm_tell_all),
            rows = listOf(t(R.string.perm_tell_apps) to t(R.string.perm_tell_all_apps)) + destination,
            closing = t(R.string.perm_tell_all_closed, "app_name" to appName),
        )
        else -> Tell(
            saving = false,
            title = t(R.string.perm_tell),
            rows = listOf(
                t(R.string.perm_tell_apps) to
                    if (chosen.isEmpty()) count(R.plurals.common_apps, 0) else chosen.map(nameOf).sorted().joinToString(", "),
            ) + destination,
            closing = t(if (settings.keep.on) R.string.perm_tell_saving else R.string.perm_tell_closed, "app_name" to appName),
        )
    }
}

/**
 * The box of the Play edition: before the switch is turned on it says what is read, where it goes, and
 * that this also happens while the app is closed. Google Play asks for this, so it is never left out.
 */
@Composable
private fun PermissionTellFirst(tell: Tell) {
    val sub = if (tell.saving) Pick.colors.yellowSub else Pick.colors.blueSub
    ToneBox(tone = if (tell.saving) BoxTone.Yellow else BoxTone.Blue, gap = 4.dp) {
        Txt(
            tell.title,
            style = ts(16, 700, 1.5),
            color = if (tell.saving) Pick.colors.onYellow else Pick.colors.ink,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (tell.rows.isEmpty()) {
            // Nothing to list: nothing is sent anywhere.
            Txt(tell.closing, style = Type.note, color = sub)
        } else {
            FactRows(rows = tell.rows, labelColor = sub)
            Txt(
                tell.closing,
                style = Type.note,
                color = sub,
                // 6 more above the line, 1 for the line itself and 10 under it.
                modifier = Modifier.padding(top = 6.dp).topLine(Pick.colors.blueLine).padding(top = 11.dp),
            )
        }
    }
}
