package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.LockIcon
import io.github.pickyrelay.ui.kit.NavRow
import io.github.pickyrelay.ui.kit.OutlineCard
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PickSwitch
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.Segmented
import io.github.pickyrelay.ui.kit.StepBars
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import kotlinx.coroutines.delay

/** How many senders and apps the sample person has chosen so far. */
private const val PickChosenSenders = 3
private const val PickChosenApps = 2

/** The longest the screen shows what was pressed while it is not stored yet. */
private const val PickStoreMillis = 2_000L

/** The three ways to read texts or app notifications, in the order the screen shows them. */
private const val PickOff = 0
private const val PickChosen = 1
private const val PickAll = 2

/**
 * Screens 6 and 27 — "Custom setup", step 1 of 4. Texts and app notifications are set separately to
 * off / only chosen / all, and notifications can be saved on the phone first to choose from them later.
 *
 * Where no texts are read ([Edition.readsTexts]) there is no card for texts, and no "off" for app notifications (there
 * would be nothing left to read). The Play edition has a line that says notifications of the texting app are not read.
 */
@Composable
fun PickScreen() {
    val nav = LocalNav.current
    val world = LocalWorld.current
    val live = world.live
    val settings = live?.settingsNow()
    // The stage: the three choices live in the screen, and start as the design draws them.
    var actedTexts by rememberSaveable { mutableIntStateOf(if (Edition.readsTexts) PickChosen else PickOff) }
    var actedApps by rememberSaveable { mutableIntStateOf(PickChosen) }
    var actedSave by rememberSaveable { mutableStateOf(true) }
    // The real app: something was changed here, so the screen shows what is stored from then on.
    var touched by rememberSaveable { mutableStateOf(false) }
    // What the saving switch said when app notifications were turned off: it comes back so when they are turned on.
    var saveWas by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val ways = listOf(t(R.string.common_off), t(R.string.common_chosen), t(R.string.common_all))

    // Someone who has chosen nothing yet sees the design's start (only chosen, saving first). It is stored with the
    // first thing that is pressed, "next" included: looking at this screen changes nothing.
    val fresh = settings != null && !touched && !world.started && settings == Settings()
    // What was just pressed, shown until it is stored (a moment later), so the screen never shows the old choice
    // in between.
    var pressed by remember { mutableStateOf<Triple<Int, Int, Boolean>?>(null) }
    val stored = settings?.let { Triple(it.texts.mode.ordinal, it.apps.mode.ordinal, it.keep.on) }
    LaunchedEffect(pressed, stored) {
        if (pressed != null) {
            // Stored, or it could not be stored: what is stored is shown again.
            if (pressed != stored) delay(PickStoreMillis)
            pressed = null
        }
    }
    val shown = pressed
    val texts = when {
        shown != null -> shown.first
        settings == null || fresh -> actedTexts
        Edition.readsTexts -> settings.texts.mode.ordinal
        else -> PickOff
    }
    val apps = when {
        shown != null -> shown.second
        settings == null || fresh -> actedApps
        // Without texts there is no "off" for app notifications: there would be nothing left to read.
        !Edition.readsTexts && settings.apps.mode == Mode.OFF -> PickChosen
        else -> settings.apps.mode.ordinal
    }
    val saveFirst = when {
        shown != null -> shown.third
        settings == null || fresh -> actedSave
        else -> settings.keep.on
    }
    // With the ones the recipes in use read: they are sent too while "only chosen" is on.
    val sendersChosen = if (settings == null) PickChosenSenders else Chooser.chosenSenders(settings).size
    val appsChosen = if (settings == null) PickChosenApps else Chooser.chosenApps(settings).size

    // Every change is stored at once: the screens to choose senders and apps, which open from here, show it.
    val set: (Int, Int, Boolean) -> Unit = { newTexts, newApps, newSave ->
        if (live == null) {
            actedTexts = newTexts
            actedApps = newApps
            actedSave = newSave
        } else {
            touched = true
            // Saving needs app notifications to be read at all: with them off, nothing is read.
            val save = newSave && newApps != PickOff
            pressed = Triple(newTexts, newApps, save)
            live.change {
                it.copy(
                    texts = it.texts.copy(mode = Mode.entries[newTexts]),
                    apps = it.apps.copy(mode = Mode.entries[newApps]),
                    keep = it.keep.copy(on = save),
                )
            }
        }
    }
    val setApps: (Int) -> Unit = { new ->
        when {
            live == null -> set(texts, new, saveFirst)
            new == PickOff -> {
                if (apps != PickOff) saveWas = saveFirst
                set(texts, new, false)
            }
            apps == PickOff -> set(texts, new, saveWas ?: true)
            else -> set(texts, new, saveFirst)
        }
    }
    val keepShown = { set(texts, apps, saveFirst) }
    // The moment before the real app has read what was chosen: nothing can be said yet.
    val known = live == null || settings != null

    PickScaffold(
        topBar = {
            TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) {
                StepBars(step = 1, label = t(R.string.common_step, "n" to 1))
            }
        },
        bodyGap = 16.dp,
        bottomBar = {
            if (!known) return@PickScaffold
            if (texts != PickOff || apps != PickOff) {
                // Where to send comes next in both editions, as after the recipe settings.
                PrimaryButton(
                    text = t(R.string.common_next),
                    onClick = {
                        keepShown()
                        nav.go(Route.Destination())
                    },
                )
            } else {
                PrimaryButton(text = t(R.string.pick_need), onClick = {}, enabled = false)
            }
        },
    ) {
        if (!known) return@PickScaffold
        val toNumbers = {
            keepShown()
            nav.go(Route.Numbers())
        }
        val toApps = {
            keepShown()
            nav.go(Route.Keep())
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.common_custom), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.pick_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        if (Edition.readsTexts) {
            PickCard(title = t(R.string.common_texts)) {
                Segmented(options = ways, selected = texts, onSelect = { set(it, apps, saveFirst) })
                when (texts) {
                    PickChosen -> PickLink(count(R.plurals.pick_senders, sendersChosen), toNumbers)
                    PickAll -> {
                        // Said once, not asked: the person decides what goes out.
                        Txt(t(R.string.pick_texts_all), style = Type.note, color = Pick.colors.sub)
                        PickLink(t(R.string.pick_senders_except), toNumbers)
                    }
                    else -> Txt(t(R.string.pick_texts_off), style = Type.note, color = Pick.colors.sub)
                }
            }
        }
        PickCard(title = t(R.string.common_notifications)) {
            if (!Edition.readsTexts) {
                Segmented(options = ways.drop(1), selected = apps - 1, onSelect = { setApps(it + 1) })
            } else {
                Segmented(options = ways, selected = apps, onSelect = setApps)
            }
            when (apps) {
                PickChosen -> PickLink(count(R.plurals.pick_apps, appsChosen), toApps)
                PickAll -> {
                    Txt(t(R.string.pick_apps_all), style = Type.note, color = Pick.colors.sub)
                    PickLink(t(R.string.pick_apps_except), toApps)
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
                    button = {
                        PickSwitch(checked = saveFirst, onChange = { set(texts, apps, it) }, label = saveTitle, tone = Tone.Ink)
                    },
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
