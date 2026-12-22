package io.github.pickrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.MyRecipesView
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.fake.rememberSampleRecipes
import io.github.pickrelay.ui.kit.ForwardChevron
import io.github.pickrelay.ui.kit.HalfButton
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PickSwitch
import io.github.pickrelay.ui.kit.Tone
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.TwoButtons
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.count
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/** An app of the sample list, with what the phone has kept of it. */
private class KeepApp(
    val name: String,
    /** How many of its notifications are kept. */
    val saved: Int,
    /** When the last one came: 0 is "just now", a day or more is "yesterday". */
    val minutesAgo: Int,
    /** Only notifications with this title are sent. That choice is made on the app's own screen, so the row opens it. */
    val onlyTitle: String? = null,
    /** A recipe of the list reads this app. */
    val hasRecipe: Boolean = false,
    /** How many came with their text hidden by Android. */
    val hidden: Int = 0,
)

private val KeepApps = listOf(
    KeepApp("카카오톡", 186, minutesAgo = 0, onlyTitle = "CJ대한통운"),
    KeepApp("스마트스토어센터", 64, minutesAgo = 12, hasRecipe = true),
    KeepApp("인스타그램", 58, minutesAgo = 60),
    KeepApp("NH스마트뱅킹", 31, minutesAgo = 180),
    KeepApp("토스", 22, minutesAgo = 24 * 60, hidden = 4),
    KeepApp("메일", 19, minutesAgo = 24 * 60),
)

/** Everything the sample phone has kept. The list shows the apps with the most. */
private const val KeepTotal = 412
private const val KeepAppCount = 23

/** How long kept notifications stay; the person chooses it in the settings. */
internal const val KeepDays = 7

/** NH스마트뱅킹, the fourth app of the list, is sent from the start. */
private const val KeepSendingAtStart = 1 shl 3

/** The recipe that reads 스마트스토어센터, by its name in the recipe list. */
private const val KeepOrderRecipe = "New store orders"

/**
 * Screens 8, 30 and 23 — "Saved notifications": what the phone has kept without sending it, app by app, each
 * with a switch that starts sending that app. With [empty] it is the view right after saving was turned on
 * (23): nothing has come yet, so it says what will be kept and when to look again.
 */
@Composable
fun KeepScreen(empty: Boolean = false) {
    if (empty) KeepEmptyView() else KeepListView()
}

/** Screens 8 and 30: the apps with the most kept notifications first, and a way to delete all of it. */
@Composable
private fun KeepListView() {
    val nav = LocalNav.current
    val locale = currentLocale
    // Bit n is set while app n of the list is sent.
    var sending by rememberSaveable { mutableIntStateOf(KeepSendingAtStart) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var gone by rememberSaveable { mutableStateOf(false) }
    val orderRecipe = rememberSampleRecipes().of("KR").firstOrNull { it.nameEn == KeepOrderRecipe }?.name(locale)

    // Deleting cannot be undone, so it is asked once, in the place of the button.
    val bottom: @Composable ColumnScope.() -> Unit = {
        if (asking) {
            Txt(
                count(R.plurals.saved_delete_ask, KeepTotal),
                style = ts(15, 600, 1.5),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            TwoButtons {
                HalfButton(text = t(R.string.common_cancel), onClick = { asking = false })
                HalfButton(
                    text = t(R.string.common_delete_all),
                    onClick = {
                        asking = false
                        gone = true
                    },
                    tone = Tone.Orange,
                )
            }
        } else {
            HalfButton(text = t(R.string.common_delete_all), onClick = { asking = true })
        }
    }

    PickScaffold(
        topColor = Pick.colors.yellow,
        topBar = {
            KeepHeader(
                title = count(R.plurals.saved_title, if (gone) 0 else KeepTotal),
                sub = t(R.string.common_only_here) + " " + count(R.plurals.common_days_left, KeepDays, "days" to KeepDays),
            )
        },
        bodyPadding = PaddingValues(start = 24.dp, top = 4.dp, end = 24.dp, bottom = 12.dp),
        bodyGap = 0.dp,
        bottomBar = if (gone) null else bottom,
    ) {
        if (gone) {
            Txt(
                t(R.string.saved_deleted),
                style = Type.body,
                modifier = Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(
                    count(R.plurals.saved_list, KeepAppCount),
                    style = ts(14),
                    color = Pick.colors.sub,
                    modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
                )
                Txt(t(R.string.saved_send), style = ts(14), color = Pick.colors.sub)
            }
            KeepApps.forEachIndexed { index, app ->
                val bit = 1 shl index
                KeepAppRow(
                    app = app,
                    recipe = if (app.hasRecipe) orderRecipe else null,
                    sending = sending and bit != 0,
                    onSend = { on -> sending = if (on) sending or bit else sending and bit.inv() },
                    onOpen = { nav.go(Route.AppDetail) },
                    onRecipe = { nav.go(Route.MyRecipes(MyRecipesView.New)) },
                )
            }
        }
    }
}

/**
 * The yellow top of "Saved notifications". Yellow says that all of this stays on the phone.
 *
 * @param announce read the title aloud when it changes
 * @param extra what a view shows under the two lines, still on yellow
 */
@Composable
internal fun KeepHeader(
    title: String,
    sub: String,
    announce: Boolean = false,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxWidth()) {
        TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back))
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Txt(
                title,
                style = Type.title,
                color = Pick.colors.onYellow,
                modifier = Modifier.semantics {
                    heading()
                    if (announce) liveRegion = LiveRegionMode.Polite
                },
            )
            Txt(sub, style = Type.titleSub, color = Pick.colors.yellowSub)
            extra?.invoke(this)
        }
    }
}

/**
 * One app: its name, how many notifications are kept and when the last one came. At the end a switch that
 * sends the app's notifications from now on — or, for an app where only some titles are sent, an arrow to
 * the screen where they are chosen.
 *
 * @param recipe the name of a recipe that reads this app, if the list has one
 */
@Composable
private fun KeepAppRow(
    app: KeepApp,
    recipe: String?,
    sending: Boolean,
    onSend: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onRecipe: () -> Unit,
) {
    val opensDetail = app.onlyTitle != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (opensDetail) Modifier.pressable(onClick = onOpen) else Modifier)
            .bottomLine(Pick.colors.line)
            .heightIn(min = 76.dp)
            // 1 more under the text for the divider, which takes room in the design.
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(app.name, style = ts(17, 600))
            Txt(
                t(R.string.saved_row, "n" to app.saved, "when" to keepWhen(app.minutesAgo)),
                style = ts(14),
                color = Pick.colors.sub,
            )
            if (app.onlyTitle != null) {
                Txt(t(R.string.saved_some, "title" to app.onlyTitle), style = ts(14, 600), color = Pick.colors.blue)
            }
            if (app.hidden > 0) {
                Txt(t(R.string.saved_hidden, "n" to app.hidden), style = ts(14, 600), color = Pick.colors.orange)
            }
            if (recipe != null) {
                Row(
                    modifier = Modifier
                        .keepReachDown(9.dp)
                        .pressable(onClick = onRecipe)
                        .heightIn(min = 44.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(
                        t(R.string.saved_recipe, "recipe" to recipe),
                        style = ts(14, 600),
                        modifier = Modifier.weight(1f, fill = false).marksWordsEnd(),
                    )
                    ForwardChevron()
                }
            }
        }
        if (opensDetail) {
            ForwardChevron()
        } else {
            PickSwitch(checked = sending, onChange = onSend, label = t(R.string.common_send_label, "name" to app.name))
        }
    }
}

/** When the last notification came, in the app's language: "방금", "12분 전", "3시간 전" or "어제". */
@Composable
private fun keepWhen(minutesAgo: Int): String {
    val locale = currentLocale
    return when {
        minutesAgo < 1 -> t(R.string.common_just_now)
        minutesAgo < 60 -> SampleTime.minutesAgo(minutesAgo, locale)
        minutesAgo < 24 * 60 -> SampleTime.hoursAgo(minutesAgo / 60, locale)
        else -> SampleTime.yesterday(locale)
    }
}

/** Where the words of a link end, counted from its top. [marksWordsEnd] says it and [keepReachDown] reads it. */
private val WordsEnd = HorizontalAlignmentLine(::maxOf)

/** Tells the things around the words where they end. */
private fun Modifier.marksWordsEnd(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height, mapOf(WordsEnd to placeable.height)) {
        placeable.place(0, 0)
    }
}

/**
 * Lets a link at the end of a row be high enough to press without pushing the divider under it away: the
 * empty room which that height leaves under the words reaches into the row's own room below, by at most [by].
 * The link is drawn whole but counts that much less in height. One line of words then ends as far above the
 * divider as in the design (`margin-bottom: -9px` on a link of 44). Words that fill the height (two lines, or
 * the largest text) leave no empty room, so nothing reaches down and the row keeps the same room under them
 * as the other rows.
 */
private fun Modifier.keepReachDown(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val wordsEnd = placeable[WordsEnd]
    val emptyUnder = if (wordsEnd == AlignmentLine.Unspecified) 0 else placeable.height - wordsEnd
    val reach = minOf(by.roundToPx(), emptyUnder).coerceAtLeast(0)
    layout(placeable.width, placeable.height - reach) {
        placeable.place(0, 0)
    }
}
