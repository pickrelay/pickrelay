package io.github.pickrelay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleRecipes
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.PrimaryButton
import io.github.pickrelay.ui.kit.TextButton
import io.github.pickrelay.ui.kit.Tone
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.mustStack
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.kit.widestText
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts
import java.util.Locale

// The notification whose format is contributed: a delivery notice that came through a messenger app.
private const val DonateAppName = "카카오톡"
private const val DonatePackage = "com.kakao.talk"
private const val DonateCountry = "KR"
private const val DonateLanguage = "ko"
private const val DonateHead = "CJ대한통운"
private val DonateWords = listOf("홍길동", "고객님의", "상품이", "오늘", "17~19시에", "도착할", "예정입니다.", "운송장 5820-1174-3096")

/** The code GitHub gives for "post with my GitHub name", and how long it can be used. */
private const val DonateCode = "WDJB-MJHT"
private const val DonateCodeMinutes = 15

private val DonateValueStyle = ts(15, line = 1.4)
private val DonateWordStyle = ts(17, 500)
private val DonateColumnGap = 14.dp

/** How far the contribution got: choosing what to hide, entering the code on GitHub, or posted. */
private enum class DonateStep { Ready, Code, Sent }

/**
 * Screen 13 — "This is what goes public". Before the format of a notification is contributed, the person
 * sees exactly what will be posted (app, country, title, text) and can hide more words by pressing them.
 * It is posted without a name, or with their GitHub name after they entered a code on GitHub.
 */
@Composable
fun DonateScreen() {
    val nav = LocalNav.current
    val locale = currentLocale
    var step by rememberSaveable { mutableStateOf(DonateStep.Ready) }
    var headHidden by rememberSaveable { mutableStateOf(false) }
    // One bit per word of the text. The name was hidden before the screen opened.
    var hiddenWords by rememberSaveable { mutableIntStateOf(1) }
    val sent = step == DonateStep.Sent
    val place = SampleRecipes.countryName(DonateCountry, locale) + ", " + Locale.forLanguageTag(DonateLanguage).getDisplayLanguage(locale)

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = {
            when (step) {
                DonateStep.Ready -> {
                    PrimaryButton(text = t(R.string.give_send), onClick = { step = DonateStep.Sent }, tone = Tone.Blue)
                    TextButton(text = t(R.string.give_send_github), onClick = { step = DonateStep.Code })
                }
                DonateStep.Code -> {
                    Column(
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Txt(t(R.string.give_code), style = ts(17, 700, 1.4))
                        Txt(t(R.string.give_code_why, "min" to DonateCodeMinutes), style = Type.note, color = Pick.colors.sub)
                    }
                    Box(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .background(Pick.colors.box, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Txt(DonateCode, style = ts(28, 700, tracking = 0.08), align = TextAlign.Center)
                    }
                    // Will copy the code and open GitHub's page for entering it; it is posted once the person allowed it there.
                    PrimaryButton(text = t(R.string.give_code_open), onClick = { step = DonateStep.Sent }, tone = Tone.Blue)
                    TextButton(text = t(R.string.common_cancel), onClick = { step = DonateStep.Ready })
                }
                DonateStep.Sent -> {
                    PrimaryButton(text = t(R.string.give_see), onClick = { nav.go(Route.MyDonations) })
                    TextButton(text = t(R.string.common_done), onClick = { nav.backTo(Route.AppDetail()) })
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                t(if (sent) R.string.give_done else R.string.give_title),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            Txt(
                t(if (sent) R.string.give_thanks else R.string.give_sub),
                style = Type.titleSub,
                color = Pick.colors.sub,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ToneBox(tone = BoxTone.Blue, corner = 18.dp, padding = PaddingValues(18.dp)) {
            BoxWithConstraints {
                val names = listOf(t(R.string.give_app), t(R.string.give_country), t(R.string.give_head), t(R.string.give_body))
                // The longest word must fit on one line next to the names (a word keeps 10 at each side);
                // when it cannot, every name goes above its value and the words get the whole width.
                val stacked = mustStack(
                    pairs = (DonateWords + DonateHead).map { "" to it },
                    firstStyle = Type.note,
                    secondStyle = DonateWordStyle,
                    width = maxWidth - 20.dp,
                    firstWidth = widestText(names, Type.note),
                    gap = DonateColumnGap,
                )
                DonateGrid(rowGap = 10.dp, columnGap = DonateColumnGap, stacked = stacked) {
                    DonateLabel(names[0])
                    Column {
                        Txt(DonateAppName, style = DonateValueStyle)
                        Txt(DonatePackage, style = Type.note, color = Pick.colors.blueSub)
                    }
                    DonateLabel(names[1])
                    Txt(place, style = DonateValueStyle)
                    DonateLabel(names[2], besideChips = !stacked)
                    DonateWrap(gap = 6.dp) {
                        DonateChip(word = DonateHead, hidden = headHidden, enabled = !sent, onFlip = { headHidden = !headHidden })
                    }
                    DonateLabel(names[3], besideChips = !stacked)
                    DonateWrap(gap = 6.dp) {
                        DonateWords.forEachIndexed { index, word ->
                            val bit = 1 shl index
                            DonateChip(
                                word = word,
                                hidden = (hiddenWords and bit) != 0,
                                enabled = !sent,
                                onFlip = { hiddenWords = hiddenWords xor bit },
                            )
                        }
                    }
                }
            }
        }
        if (!sent) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(t(R.string.give_hide), style = Type.section)
                Txt(t(R.string.give_hide_why), style = Type.note, color = Pick.colors.sub)
            }
            ToneBox(
                tone = BoxTone.Orange,
                corner = 14.dp,
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                gap = 2.dp,
            ) {
                Txt(t(R.string.give_warn), style = ts(16, 700), color = Pick.colors.orangeDeep)
                Txt(t(R.string.give_warn_why), style = Type.note, color = Pick.colors.orangeSub)
            }
        }
    }
}

/** The name of a row of the blue box. Next to a row of words it sits level with the first line of them. */
@Composable
private fun DonateLabel(text: String, besideChips: Boolean = false) {
    Txt(
        text,
        modifier = if (besideChips) Modifier.padding(top = 11.dp) else Modifier,
        style = Type.note,
        color = Pick.colors.blueSub,
    )
}

/**
 * A word of the notification. Pressing it hides it (it is posted as ○○○) or shows it again.
 * Once posted, nothing can be changed any more.
 */
@Composable
private fun DonateChip(word: String, hidden: Boolean, enabled: Boolean, onFlip: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val label = t(R.string.give_word_label, "word" to word)
    Box(
        modifier = Modifier
            .pressable(onClick = onFlip, enabled = enabled, shape = shape)
            .clearAndSetSemantics {
                contentDescription = label
                selected = hidden
            }
            .background(if (hidden) Pick.colors.ink else Pick.colors.bg, shape)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(
            if (hidden) t(R.string.give_hidden) else word,
            style = DonateWordStyle,
            color = if (hidden) Pick.colors.onFilled else Pick.colors.ink,
        )
    }
}

/**
 * Rows of a name and a value, given as name, value, name, value… The first column is as wide as its widest
 * name, so the values line up; the values take the rest of the width.
 *
 * @param stacked every name goes above its value, and both get the whole width (large text)
 */
@Composable
private fun DonateGrid(
    rowGap: Dp,
    columnGap: Dp,
    modifier: Modifier = Modifier,
    stacked: Boolean = false,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val rows = measurables.size / 2
        val rowGapPx = rowGap.roundToPx()
        val columnGapPx = columnGap.roundToPx()
        if (stacked && constraints.hasBoundedWidth) {
            val whole = Constraints(maxWidth = constraints.maxWidth)
            val placeables = measurables.map { it.measure(whole) }
            // A name sits close to its own value (4) and further from the row before it.
            val nameGapPx = 4.dp.roundToPx()
            val height = placeables.sumOf { it.height } + rows * nameGapPx + rowGapPx * (rows - 1).coerceAtLeast(0)
            return@Layout layout(constraints.maxWidth, height) {
                var y = 0
                for (row in 0 until rows) {
                    placeables[row * 2].placeRelative(0, y)
                    y += placeables[row * 2].height + nameGapPx
                    placeables[row * 2 + 1].placeRelative(0, y)
                    y += placeables[row * 2 + 1].height + rowGapPx
                }
            }
        }
        val nameWidth = (0 until rows).maxOfOrNull { measurables[it * 2].maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val valueWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - nameWidth - columnGapPx).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }
        val names = List(rows) { measurables[it * 2].measure(Constraints(maxWidth = nameWidth)) }
        val values = List(rows) { measurables[it * 2 + 1].measure(Constraints(maxWidth = valueWidth)) }
        val heights = List(rows) { maxOf(names[it].height, values[it].height) }
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            nameWidth + columnGapPx + (values.maxOfOrNull { it.width } ?: 0)
        }
        val height = heights.sum() + rowGapPx * (rows - 1).coerceAtLeast(0)
        layout(width, height) {
            var y = 0
            for (row in 0 until rows) {
                names[row].placeRelative(0, y)
                values[row].placeRelative(nameWidth + columnGapPx, y)
                y += heights[row] + rowGapPx
            }
        }
    }
}

/**
 * Children side by side, going on in the next line when a line is full — the way words fill lines.
 * A child wider than a whole line gets the line to itself and wraps its own text.
 * The contribution screens (13, 15) and the changed-recipe screen (17) use it for words, sources and buttons.
 */
@Composable
internal fun DonateWrap(gap: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val maxWidth = constraints.maxWidth
        val placeables = measurables.map { it.measure(Constraints(maxWidth = maxWidth)) }
        val xs = IntArray(placeables.size)
        val ys = IntArray(placeables.size)
        var x = 0
        var y = 0
        var lineHeight = 0
        var widest = 0
        placeables.forEachIndexed { index, placeable ->
            if (x > 0 && x + placeable.width > maxWidth) {
                x = 0
                y += lineHeight + gapPx
                lineHeight = 0
            }
            xs[index] = x
            ys[index] = y
            lineHeight = maxOf(lineHeight, placeable.height)
            widest = maxOf(widest, x + placeable.width)
            x += placeable.width + gapPx
        }
        val width = widest.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (y + lineHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(xs[index], ys[index]) }
        }
    }
}
