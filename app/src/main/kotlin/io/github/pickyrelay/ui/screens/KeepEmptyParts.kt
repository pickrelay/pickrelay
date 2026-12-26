package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.TextButton
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.dashedBorder
import io.github.pickyrelay.ui.kit.iconGrowth
import io.github.pickyrelay.ui.kit.lineAtTextSize
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.kit.topLine
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/** How much of the width each of the three empty outlines takes. */
private val KeepPlaceholderWidths = listOf(0.58f, 0.74f, 0.44f)

private val KeepDaysStyle = ts(16, 600)
private val KeepChangeStyle = ts(15)
private val KeepBulletStyle = ts(15, line = 1.5)

/**
 * Screen 23 — "Saved notifications" right after saving was turned on. Nothing has come yet, so the screen says
 * what will be kept, what will not, and when to look again. Saving can be turned off and on again here.
 *
 * On a stage the screen acts it out. The real app gives what is chosen: whether notifications are kept
 * ([saving]), for how many [days] (null: until they are deleted), and [onSaving], which turns keeping on or off.
 */
@Composable
internal fun KeepEmptyView(saving: Boolean? = null, days: Int? = KeepDays, onSaving: (Boolean) -> Unit = {}) {
    val nav = LocalNav.current
    var acted by rememberSaveable { mutableStateOf(true) }
    @Suppress("NAME_SHADOWING")
    val saving = saving ?: acted

    PickScaffold(
        topColor = Pick.colors.yellow,
        topBar = {
            KeepHeader(
                title = t(if (saving) R.string.saved_start else R.string.saved_off),
                sub = t(if (saving) R.string.saved_start_sub else R.string.saved_off_sub),
                announce = true,
            ) {
                if (saving) KeepPlaceholders()
            }
        },
        bodyPadding = PaddingValues(start = 24.dp, top = 22.dp, end = 24.dp, bottom = 20.dp),
        bodyGap = 22.dp,
        bottomBar = {
            PrimaryButton(text = t(R.string.common_home), onClick = { nav.backToHome() })
            TextButton(
                text = t(if (saving) R.string.saved_turn_off else R.string.saved_turn_on),
                onClick = {
                    acted = !saving
                    onSaving(!saving)
                },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(t(if (saving) R.string.saved_wait else R.string.saved_off_again), style = ts(17, 600, 1.5))
            Txt(
                t(if (saving) R.string.saved_wait_why else R.string.saved_off_again_why),
                style = ts(14, line = 1.5),
                color = Pick.colors.sub,
            )
        }
        KeepBullets(
            title = t(R.string.saved_what),
            items = listOf(t(R.string.saved_what_list), t(R.string.saved_what_changing)),
        )
        // The Play edition does not read the texting app's notifications either, so it does not keep them.
        KeepBullets(
            title = t(R.string.saved_not),
            items = if (Edition.isPlay) {
                listOf(t(R.string.saved_not_self), t(R.string.saved_not_texting_play))
            } else {
                listOf(t(R.string.saved_not_self))
            },
        )
        KeepDaysRow(days = days, onClick = { nav.go(Route.Settings) })
    }
}

/** Three empty outlines where the kept notifications will show up. Dashed means "not yet". Decoration only. */
@Composable
private fun KeepPlaceholders() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp).clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KeepPlaceholderWidths.forEach { part ->
            Box(Modifier.fillMaxWidth(part).height(30.dp).dashedBorder(Pick.colors.yellowDash, corner = 9.dp))
        }
    }
}

/** A small title and a list of short lines with a dot before each. */
@Composable
private fun KeepBullets(title: String, items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(title, style = Type.section, modifier = Modifier.semantics { heading() })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { item -> KeepBullet(item) }
        }
    }
}

@Composable
private fun KeepBullet(text: String) {
    // The dot stays in the middle of the first line, also when the text takes more lines.
    val firstLine = 15.scaled * lineAtTextSize(1.5f)
    // The dot and the room around it grow with the text, so that the dot never crowds the words.
    val grow = 5.scaled / 5.dp
    Row {
        Box(Modifier.width(18.dp * grow).height(firstLine), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.padding(start = 4.dp * grow).size(5.dp * grow).background(Pick.colors.ink, CircleShape))
        }
        Txt(text, style = KeepBulletStyle, modifier = Modifier.weight(1f))
    }
}

/** How long kept notifications stay, and the way to the settings, where that is changed. */
@Composable
private fun KeepDaysRow(days: Int?, onClick: () -> Unit) {
    val label = if (days == null) t(R.string.saved_days_keep) else count(R.plurals.saved_days, days, "days" to days)
    val change = t(R.string.saved_days_change)
    val line = Pick.colors.line
    BoxWithConstraints {
        // The arrow and the room before it take 10 + 12 of the row.
        val stacked = mustStack(
            pairs = listOf(label to change),
            firstStyle = KeepDaysStyle,
            secondStyle = KeepChangeStyle,
            width = maxWidth - 10.dp * iconGrowth - 12.dp,
            gap = 12.scaled,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = onClick)
                .topLine(line)
                .bottomLine(line)
                .heightIn(min = 52.dp)
                // 9 above and below, and 1 more for each line, which takes room in the design.
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabelValue(
                modifier = Modifier.weight(1f),
                stacked = stacked,
                label = { Txt(label, style = KeepDaysStyle) },
                value = {
                    // At the end of the row; under the label it starts where the label starts.
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (stacked) Alignment.CenterStart else Alignment.CenterEnd) {
                        Txt(change, style = KeepChangeStyle, color = Pick.colors.sub)
                    }
                },
            )
            ForwardChevron()
        }
    }
}
