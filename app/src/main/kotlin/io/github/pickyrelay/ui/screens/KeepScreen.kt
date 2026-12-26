package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.appNamer
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.fromDb
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.relay.Choices
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.fake.rememberSampleRecipes
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.HalfButton
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PickSwitch
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.TwoButtons
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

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
    val live = LocalWorld.current.live
    when {
        live != null -> KeepLiveView(live)
        empty -> KeepEmptyView()
        else -> KeepListView()
    }
}

/**
 * The same screen in the real app: the notifications this phone has kept, app by app, and the apps the person
 * chose although nothing of them is kept now (so that each of them can still be switched off here). A switch
 * changes at once what is sent, as [Chooser] decides it. While there is nothing to list, it is the view of
 * screen 23, where keeping is turned on and off.
 *
 * The name of an app opens its own screen (9), where its notifications are chosen by title and the format of one can
 * be contributed; the switch stays a switch, as on the list of senders (7). An app of which only some titles are
 * sent ([Settings.onlyTitles]) has an arrow to that screen where its switch would be, and says which titles; an app
 * that a recipe of the list reads, and that recipe is not in use, offers the recipe.
 */
@Composable
private fun KeepLiveView(live: Live) {
    val nav = LocalNav.current
    val settings = live.settingsNow()
    val book = live.bookNow()
    val kept = live.fromDb { it.keptApps() }
    val nameOf = live.appNamer()
    val now by rememberNow()
    val locale = currentLocale
    var asking by rememberSaveable { mutableStateOf(false) }
    // "Delete all" was pressed. What is kept is read again a moment later, and until then the list is still the old one.
    var deleting by rememberSaveable { mutableStateOf(false) }
    // Everything was deleted: said until something is kept again.
    var gone by rememberSaveable { mutableStateOf(false) }

    // The moment before the real app has read what was chosen and kept: nothing can be said yet.
    if (settings == null || kept == null) {
        PickScaffold(topColor = Pick.colors.yellow, topBar = { KeepHeader(title = "", sub = "") }) {}
        return
    }
    val total = kept.sumOf { it.count }
    // Chosen (or, with "all", left out) apps of which nothing is kept: listed after the others, by name.
    // The chosen ones are the ones chosen by hand and the ones the recipes in use read.
    val stored = if (settings.apps.mode == Mode.ALL) settings.apps.skipped else Chooser.chosenApps(settings)
    val others = (stored - kept.mapTo(HashSet()) { it.app }).sortedBy { nameOf(it).lowercase(locale) }
    // The first recipe of the list that reads an app, for the apps no recipe in use reads: its id and its name.
    val fits = remember(book, settings.recipes, locale) {
        val used = settings.recipes.mapTo(HashSet()) { it.id }
        val read = settings.recipes.flatMapTo(HashSet()) { it.apps }
        val found = HashMap<String, Pair<String, String>>()
        for (loaded in book?.offered().orEmpty()) {
            if (loaded.id in used) continue
            val name = localized(loaded.recipe.name, locale) ?: loaded.id
            for (source in loaded.recipe.sources.push) if (source.app !in read) found.getOrPut(source.app) { loaded.id to name }
        }
        found
    }
    // The titles an app is sent by, said only while the app is sent at all.
    val titlesOf: (String) -> Set<String>? = { pkg -> settings.onlyTitles[pkg]?.takeIf { Chooser.appChosen(settings, pkg) } }
    if (deleting && kept.isEmpty()) {
        SideEffect {
            deleting = false
            gone = true
        }
    } else if (gone && kept.isNotEmpty()) {
        SideEffect { gone = false }
    }

    if (kept.isEmpty() && others.isEmpty() && !gone && !deleting) {
        KeepEmptyView(
            saving = settings.keep.on,
            days = settings.keep.days,
            onSaving = { on -> live.change { it.copy(keep = it.keep.copy(on = on)) } },
        )
        return
    }

    // Deleting cannot be undone, so it is asked once, in the place of the button.
    val bottom: @Composable ColumnScope.() -> Unit = {
        if (asking) {
            Txt(
                count(R.plurals.saved_delete_ask, total),
                style = ts(15, 600, 1.5),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            TwoButtons {
                HalfButton(text = t(R.string.common_cancel), onClick = { asking = false })
                HalfButton(
                    text = t(R.string.common_delete_all),
                    onClick = {
                        asking = false
                        deleting = true
                        live.write { it.clearKept() }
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
        topBar = { KeepHeader(title = count(R.plurals.saved_title, total), sub = t(R.string.common_only_here) + " " + keptFor(settings.keep.days)) },
        bodyPadding = PaddingValues(start = 24.dp, top = 4.dp, end = 24.dp, bottom = 12.dp),
        bodyGap = 0.dp,
        // Nothing kept, nothing to delete.
        bottomBar = if (total == 0) null else bottom,
    ) {
        if (gone) {
            Txt(
                t(R.string.saved_deleted),
                style = Type.body,
                modifier = Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (kept.isNotEmpty() || others.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(
                    count(R.plurals.saved_list, kept.size + others.size),
                    style = ts(14),
                    color = Pick.colors.sub,
                    modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
                )
                Txt(t(R.string.saved_send), style = ts(14), color = Pick.colors.sub)
            }
            kept.forEach { app ->
                key(app.app) {
                    KeepAppRow(
                        name = nameOf(app.app),
                        sub = t(
                            R.string.saved_row,
                            "n" to app.count,
                            "when" to Times.ago(app.lastAt, now, locale, justNow = t(R.string.common_just_now)),
                        ),
                        hidden = app.hidden,
                        sending = Chooser.appChosen(settings, app.app),
                        onSend = { on -> live.change { Choices.app(it, app.app, on) } },
                        onlyTitle = titlesOf(app.app)?.takeIf { it.isNotEmpty() }?.sorted()?.joinToString(", "),
                        noneYet = titlesOf(app.app)?.isEmpty() == true,
                        recipe = fits[app.app]?.second,
                        onOpen = { nav.go(Route.AppDetail(app.app)) },
                        onRecipe = { fits[app.app]?.let { nav.go(Route.MyRecipes(MyRecipesView.New, recipe = it.first)) } },
                    )
                }
            }
            others.forEach { pkg ->
                key(pkg) {
                    KeepAppRow(
                        name = nameOf(pkg),
                        sub = t(R.string.common_count, "n" to 0),
                        sending = Chooser.appChosen(settings, pkg),
                        onSend = { on -> live.change { Choices.app(it, pkg, on) } },
                        onlyTitle = titlesOf(pkg)?.takeIf { it.isNotEmpty() }?.sorted()?.joinToString(", "),
                        noneYet = titlesOf(pkg)?.isEmpty() == true,
                        onOpen = { nav.go(Route.AppDetail(pkg)) },
                    )
                }
            }
        }
    }
}

/** How long kept notifications stay: "7일이 지나면 저절로 지워져요." or, without an end, "지우기 전까지 계속 둬요." */
@Composable
private fun keptFor(days: Int?): String =
    if (days == null) t(R.string.common_days_keep) else count(R.plurals.common_days_left, days, "days" to days)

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
                    name = app.name,
                    sub = t(R.string.saved_row, "n" to app.saved, "when" to keepWhen(app.minutesAgo)),
                    onlyTitle = app.onlyTitle,
                    hidden = app.hidden,
                    recipe = if (app.hasRecipe) orderRecipe else null,
                    sending = sending and bit != 0,
                    onSend = { on -> sending = if (on) sending or bit else sending and bit.inv() },
                    // The design draws one app's own screen: the one of the row with the arrow.
                    onOpen = if (app.onlyTitle != null) ({ nav.go(Route.AppDetail()) }) else null,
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
 * One app: its name, how many notifications are kept and when the last one came ([sub]). At the end a switch
 * that sends the app's notifications from now on — or, for an app where only some titles are sent, an arrow to
 * the screen where they are chosen.
 *
 * @param onlyTitle only notifications with this title are sent
 * @param noneYet the titles to send are still to be chosen: nothing of the app is sent yet
 * @param hidden how many came with their text hidden by Android
 * @param recipe the name of a recipe that reads this app, if the list has one
 * @param onOpen opens the app's own screen. A row with the arrow opens it wherever it is pressed; on a row with a
 *   switch the words open it and the switch stays a switch
 */
@Composable
private fun KeepAppRow(
    name: String,
    sub: String,
    sending: Boolean,
    onSend: (Boolean) -> Unit,
    onlyTitle: String? = null,
    noneYet: Boolean = false,
    hidden: Int = 0,
    recipe: String? = null,
    onOpen: (() -> Unit)? = null,
    onRecipe: () -> Unit = {},
) {
    val opensDetail = onlyTitle != null || noneYet
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (opensDetail && onOpen != null) Modifier.pressable(onClick = onOpen) else Modifier)
            .bottomLine(Pick.colors.line)
            .heightIn(min = 76.dp)
            // 1 more under the text for the divider, which takes room in the design.
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Column(
                // Next to a switch the words are what opens the app's own screen; the link to a recipe under them is not part of that.
                modifier = Modifier.fillMaxWidth().then(if (!opensDetail && onOpen != null) Modifier.pressable(onClick = onOpen) else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Txt(name, style = ts(17, 600))
                Txt(sub, style = ts(14), color = Pick.colors.sub)
                if (onlyTitle != null) {
                    Txt(t(R.string.saved_some, "title" to onlyTitle), style = ts(14, 600), color = Pick.colors.blue)
                } else if (noneYet) {
                    Txt(t(R.string.one_nothing), style = ts(14, 600), color = Pick.colors.blue)
                }
                if (hidden > 0) {
                    Txt(t(R.string.saved_hidden, "n" to hidden), style = ts(14, 600), color = Pick.colors.orange)
                }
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
            PickSwitch(checked = sending, onChange = onSend, label = t(R.string.common_send_label, "name" to name))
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
