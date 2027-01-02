package io.github.pickyrelay.ui.screens

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.give.GiveNo
import io.github.pickyrelay.ui.kit.HalfButton
import io.github.pickyrelay.ui.kit.NavRow
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PickSwitch
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.TwoButtons
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.richCount
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/*
 * What screens 9 (one app) and 14 (one sender) share. Both list the kinds of alerts that came from one
 * place, let the person send all of them or only some kinds, and ask whether what already came is sent too.
 */

/** One kind of alert: its name, how many came, and one of them as an example. */
internal data class DetailChoiceGroup(val title: String, val count: Int, val sample: String)

/** The words that differ between a sender's texts (screen 14) and an app's notifications (screen 9). */
internal class DetailChoiceWords(
    @param:StringRes val all: Int,
    /** What sending everything takes along, under [all]; none where that is not known of the place. */
    @param:StringRes val allWarn: Int?,
    /**
     * In the place of [allWarn], where "everything" is less than the word says: what goes then. It warns of nothing,
     * so it is never said in orange. None where everything is everything.
     */
    @param:StringRes val allNote: Int?,
    @param:StringRes val some: Int,
    /** A line under [some], or none. */
    @param:StringRes val someNote: Int?,
    @param:PluralsRes val past: Int,
    @param:StringRes val fromNow: Int,
    @param:PluralsRes val pastAdded: Int,
)

/**
 * What the person chose: everything or some kinds, and whether what already came is sent too.
 * Changing the choice asks that question again.
 */
@Stable
internal class DetailChoiceState(all: Boolean, picked: List<Boolean>, answer: Int = Unanswered) {
    var all by mutableStateOf(all)
        private set
    var picked by mutableStateOf(picked)
        private set

    /** [Unanswered], [OnlyNew] or [PastToo]. */
    var answer by mutableIntStateOf(answer)

    /** A kind is sent when it was picked, or when everything is sent. */
    fun isOn(index: Int): Boolean = all || picked.getOrElse(index) { false }

    fun toggleAll() {
        all = !all
        answer = Unanswered
    }

    /** Turning one kind off while everything is sent keeps the other kinds on. */
    fun toggle(index: Int) {
        picked = List(picked.size) { if (it == index) !isOn(it) else isOn(it) }
        all = false
        answer = Unanswered
    }

    /** How many alerts that already came the choice covers. [total] is everything from this place. */
    fun past(groups: List<DetailChoiceGroup>, total: Int): Int =
        if (all) total else groups.filterIndexed { index, _ -> isOn(index) }.sumOf { it.count }

    companion object {
        const val Unanswered = 0
        const val OnlyNew = 1
        const val PastToo = 2

        val Saver: Saver<DetailChoiceState, Any> = Saver(
            save = { arrayListOf<Any>(it.all, ArrayList(it.picked), it.answer) },
            restore = { saved ->
                val list = saved as List<*>
                @Suppress("UNCHECKED_CAST")
                DetailChoiceState(list[0] as Boolean, list[1] as List<Boolean>, list[2] as Int)
            },
        )
    }
}

/** @param picked the kinds that are switched on when the screen opens */
@Composable
internal fun rememberDetailChoiceState(picked: List<Boolean>): DetailChoiceState =
    rememberSaveable(saver = DetailChoiceState.Saver) { DetailChoiceState(all = false, picked = picked) }

private val DetailGroupTitle = ts(17, 600)
private val DetailGroupCount = ts(14)

/**
 * The whole of screens 9 and 14: a yellow top with the name, a switch that sends everything, the kinds with
 * an example each, and at the bottom the question about what already came. The heading over the kinds is left
 * out when there are none (an app of which nothing is kept).
 *
 * @param total how many alerts there are in all — what "send everything" covers
 * @param bodyBottom free room under the list (the two screens differ)
 * @param groupNote something to say under the example of a kind, by its place in [groups]
 * @param footer what comes after the kinds
 * @param askPast whether what already came can be sent too. The real app sends what arrives from now on, so there the
 *   question is not asked
 * @param onAll the switch that sends everything was pressed; without it [state] changes by itself (so with
 *   [onToggle], for the switch of one kind). The real app changes the person's settings there, and [state] follows
 */
@Composable
internal fun DetailChoiceScreen(
    title: String,
    sub: String,
    words: DetailChoiceWords,
    groups: List<DetailChoiceGroup>,
    total: Int,
    state: DetailChoiceState,
    onBack: () -> Unit,
    onDone: () -> Unit,
    bodyBottom: Dp = 12.dp,
    groupNote: @Composable (index: Int) -> Unit = {},
    footer: @Composable ColumnScope.() -> Unit = {},
    askPast: Boolean = true,
    onAll: (() -> Unit)? = null,
    onToggle: ((index: Int) -> Unit)? = null,
) {
    val past = state.past(groups, total)
    PickScaffold(
        topColor = Pick.colors.yellow,
        topBar = { DetailChoiceHeader(title = title, sub = sub, onBack = onBack) },
        bottomBar = { DetailChoiceBar(words = words, past = past, state = state, onDone = onDone, askPast = askPast) },
        bodyPadding = PaddingValues(start = 24.dp, top = 4.dp, end = 24.dp, bottom = bodyBottom),
        bodyGap = 0.dp,
    ) {
        val allTitle = t(words.all)
        val allNote = words.allNote
        DetailSwitchRow(
            title = allTitle,
            sub = (allNote ?: words.allWarn)?.let { t(it) },
            checked = state.all,
            onChange = { if (onAll != null) onAll() else state.toggleAll() },
            switchLabel = allTitle,
            // A warning is said in orange once everything really goes out. A note warns of nothing.
            subColor = if (allNote == null && state.all) Pick.colors.orange else Pick.colors.sub,
        )
        // With no kinds to choose from, the heading would stand over nothing.
        if (groups.isNotEmpty()) {
            val someNote = words.someNote
            Column(
                modifier = Modifier.padding(top = 12.dp, bottom = if (someNote == null) 0.dp else 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Txt(t(words.some), style = Type.section, modifier = Modifier.semantics { heading() })
                if (someNote != null) Txt(t(someNote), style = Type.note, color = Pick.colors.sub)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val counts = groups.map { t(R.string.common_count, "n" to it.count) }
            // The switch and the room next to it take 52 + 12 of a row.
            val stacked = mustStack(
                pairs = groups.mapIndexed { index, group -> group.title to counts[index] },
                firstStyle = DetailGroupTitle,
                secondStyle = DetailGroupCount,
                width = maxWidth - 64.dp,
                gap = 8.scaled,
            )
            Column {
                groups.forEachIndexed { index, group ->
                    DetailChoiceGroupRow(
                        group = group,
                        countText = counts[index],
                        on = state.isOn(index),
                        stacked = stacked,
                        onChange = { if (onToggle != null) onToggle(index) else state.toggle(index) },
                        note = { groupNote(index) },
                    )
                }
            }
        }
        footer()
    }
}

/** The yellow top: what the screen lists is on this phone, and nothing of it has left yet. */
@Composable
private fun DetailChoiceHeader(title: String, sub: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        TopBar(onBack = onBack, backLabel = t(R.string.common_back), contentColor = Pick.colors.onYellow)
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Txt(title, style = Type.title, color = Pick.colors.onYellow, modifier = Modifier.semantics { heading() })
            Txt(sub, style = Type.titleSub, color = Pick.colors.yellowSub)
        }
    }
}

/**
 * The design gives a switch 44 of a row's height, while the kit's switch keeps 48 for the finger.
 * This hands 44 to the row and lets the touch area reach 2 over the edge above and below.
 */
private fun Modifier.detailSwitchSlot(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val height = minOf(placeable.height, 44.dp.roundToPx())
    layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
}

/**
 * A row with a name, a line under it and a switch at the end, with a divider under it. At least 72 high.
 * The list of senders (screen 7) uses it too.
 *
 * @param switchLabel what the switch turns on — read aloud, not shown
 * @param onOpen pressing the words opens something (the sender's texts, from the list of senders); the switch stays
 *   a switch
 */
@Composable
internal fun DetailSwitchRow(
    title: String,
    sub: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    switchLabel: String,
    modifier: Modifier = Modifier,
    subColor: Color = Pick.colors.sub,
    onOpen: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .bottomLine(Pick.colors.line)
            .heightIn(min = 72.dp)
            // 9 above and below, and 1 more for the divider, which takes room in the design.
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).then(if (onOpen != null) Modifier.pressable(onClick = onOpen) else Modifier),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Txt(title, style = ts(17, 600))
            if (sub != null) Txt(sub, style = ts(14), color = subColor)
        }
        PickSwitch(checked = checked, onChange = onChange, label = switchLabel, modifier = Modifier.detailSwitchSlot())
    }
}

/**
 * One kind of alert with its switch and an example. The example turns blue while the kind is sent.
 *
 * @param stacked the count goes under the name; decided once for all kinds of the list
 */
@Composable
private fun DetailChoiceGroupRow(
    group: DetailChoiceGroup,
    countText: String,
    on: Boolean,
    stacked: Boolean,
    onChange: (Boolean) -> Unit,
    note: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bottomLine(Pick.colors.line)
            // 10 under the example and 1 more for the divider, which takes room in the design.
            .padding(top = 7.dp, bottom = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (stacked) {
                Column(Modifier.weight(1f)) {
                    Txt(group.title, style = DetailGroupTitle)
                    Txt(countText, style = DetailGroupCount, color = Pick.colors.sub)
                }
            } else {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Txt(group.title, style = DetailGroupTitle, modifier = Modifier.alignByBaseline())
                    Txt(countText, style = DetailGroupCount, color = Pick.colors.sub, modifier = Modifier.alignByBaseline())
                }
            }
            PickSwitch(
                checked = on,
                onChange = onChange,
                label = t(R.string.common_send_label, "name" to group.title),
                modifier = Modifier.detailSwitchSlot(),
            )
        }
        // A kind of which nothing is on the phone any more has no example to show.
        if (group.sample.isNotEmpty()) {
            Txt(
                group.sample,
                style = ts(14, line = 1.5),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (on) Pick.colors.blueBox else Pick.colors.box, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        note()
    }
}

/**
 * The bottom of the screen. While something is chosen it asks once whether what already came is sent too;
 * after the answer, or when nothing is chosen, it says what will happen and offers the way out.
 */
@Composable
private fun DetailChoiceBar(words: DetailChoiceWords, past: Int, state: DetailChoiceState, onDone: () -> Unit, askPast: Boolean = true) {
    val style = ts(15, line = 1.5)
    if (!askPast) {
        // Whether something is chosen is told by the choice itself: what was kept before may be none of it.
        val chosen = state.all || state.picked.any { it }
        Txt(t(if (chosen) words.fromNow else R.string.one_nothing), style = style, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        PrimaryButton(text = t(R.string.one_done), onClick = onDone)
    } else if (past > 0 && state.answer == DetailChoiceState.Unanswered) {
        Txt(richCount(words.past, past), style = style)
        TwoButtons {
            HalfButton(text = t(R.string.one_only_new), onClick = { state.answer = DetailChoiceState.OnlyNew })
            HalfButton(text = t(R.string.one_past_too), onClick = { state.answer = DetailChoiceState.PastToo }, tone = Tone.Blue)
        }
    } else {
        val said = when {
            past == 0 -> t(R.string.one_nothing)
            state.answer == DetailChoiceState.OnlyNew -> t(words.fromNow)
            else -> count(words.pastAdded, past)
        }
        Txt(said, style = style, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        PrimaryButton(text = t(R.string.one_done), onClick = onDone)
    }
}

/** The line at the end of an app (9) or a sender (14) that leads to contributing its format. */
@Composable
internal fun DetailGive(label: String, onClick: () -> Unit) {
    NavRow(
        label = label,
        onClick = onClick,
        modifier = Modifier.padding(top = 8.dp),
        minHeight = 52.dp,
        labelStyle = ts(16, 600),
        labelColor = Pick.colors.ink,
        divider = false,
    )
}

/** What stands in its place when the format cannot be contributed: why not. */
@Composable
internal fun DetailGiveRefused(why: GiveNo) {
    Column(
        modifier = Modifier.padding(top = 8.dp).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val words = when (why) {
            GiveNo.CHAT -> R.string.give_no_chat
            GiveNo.CODE -> R.string.give_no_code
            GiveNo.PERSON -> R.string.give_no_person
        }
        Txt(t(words), style = ts(16, 600))
        Txt(t(R.string.give_no_why), style = Type.note, color = Pick.colors.sub)
    }
}
