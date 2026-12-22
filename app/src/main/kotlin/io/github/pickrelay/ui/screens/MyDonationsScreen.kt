package io.github.pickrelay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickrelay.R
import io.github.pickrelay.app.LocalNav
import io.github.pickrelay.app.LocalWorld
import io.github.pickrelay.app.Route
import io.github.pickrelay.fake.SampleTime
import io.github.pickrelay.ui.kit.BoxTone
import io.github.pickrelay.ui.kit.OutlineButton
import io.github.pickrelay.ui.kit.PickScaffold
import io.github.pickrelay.ui.kit.ToneBox
import io.github.pickrelay.ui.kit.TopBar
import io.github.pickrelay.ui.kit.Txt
import io.github.pickrelay.ui.kit.bottomLine
import io.github.pickrelay.ui.kit.currentLocale
import io.github.pickrelay.ui.kit.mustStack
import io.github.pickrelay.ui.kit.pressable
import io.github.pickrelay.ui.kit.scaled
import io.github.pickrelay.ui.kit.t
import io.github.pickrelay.ui.theme.Pick
import io.github.pickrelay.ui.theme.Type
import io.github.pickrelay.ui.theme.ts

/**
 * A format the person contributed.
 *
 * @param month the month it was posted in; 0 when it was posted today
 * @param stage how far it got: 1 waiting for review, 2 a rule is being made, 3 it is part of a recipe
 * @param text what was posted, with the hidden words as ○○○
 * @param issue the number of the public GitHub issue
 */
private data class MyDonation(val name: String, val month: Int, val day: Int, val stage: Int, val text: String, val issue: String)

private val MyDonationsList = listOf(
    MyDonation("CJ대한통운 알림톡", 0, 0, 1, "○○○ 고객님의 상품이 오늘 17~19시에 도착할 예정입니다. 운송장 5820-1174-3096", "128"),
    MyDonation("스마트스토어센터", 12, 11, 2, "새 주문이 들어왔습니다. ○○○ 외 1건", "97"),
    MyDonation("NH올원뱅크", 11, 28, 3, "입금 58,214원 ○○○ 잔액 901,337원", "61"),
)

/** The app whose contributed format became part of a recipe. */
private const val MyDonationsNewsApp = "NH올원뱅크"

private const val MyDonationsStages = 3

private val MyDonationsNameStyle = ts(17, 600)
private val MyDonationsStageStyle = ts(14, 600)

@Composable
private fun myDonationsStage(stage: Int): String = t(
    when (stage) {
        1 -> R.string.mine_waiting
        2 -> R.string.mine_making
        else -> R.string.mine_added
    },
)

/**
 * Screen 15 — "My contributions". The formats this person posted, how far each one got on the way into a
 * recipe, and a way to see one on GitHub or to ask for its removal. The list is kept on this phone only.
 */
@Composable
fun MyDonationsScreen() {
    val nav = LocalNav.current
    val locale = currentLocale
    if (LocalWorld.current.live != null) {
        // Contributing comes with a later step: the real app has nothing to list yet, and says so.
        PickScaffold(
            topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(t(R.string.mine_empty), style = Type.title, modifier = Modifier.semantics { heading() })
                Txt(t(R.string.mine_empty_why), style = Type.titleSub, color = Pick.colors.sub)
            }
        }
        return
    }
    // Which contribution is open: the newest one at first, -1 when all are closed.
    var open by rememberSaveable { mutableIntStateOf(0) }
    // One bit per contribution the person asked to have removed.
    var asked by rememberSaveable { mutableIntStateOf(0) }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                t(R.string.mine_title, "n" to MyDonationsList.size),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            Txt(t(R.string.mine_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        ToneBox(tone = BoxTone.Blue, corner = 18.dp, gap = 12.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(t(R.string.mine_news), style = ts(18, 700, 1.4))
                Txt(t(R.string.mine_news_why, "app" to MyDonationsNewsApp), style = Type.note, color = Pick.colors.blueSub)
            }
            // A filled button: its outline has the colour of its background.
            OutlineButton(
                text = t(R.string.mine_turn_on),
                onClick = { nav.go(Route.RecipeUpdate) },
                color = Pick.colors.onFilled,
                borderColor = Pick.colors.ink,
                background = Pick.colors.ink,
            )
        }
        BoxWithConstraints {
            // When one name does not fit next to its state, every state goes under its name.
            val stacked = mustStack(
                pairs = MyDonationsList.map { it.name to myDonationsStage(it.stage) },
                firstStyle = MyDonationsNameStyle,
                secondStyle = MyDonationsStageStyle,
                width = maxWidth,
                gap = 12.scaled,
            )
            Column {
                MyDonationsList.forEachIndexed { index, item ->
                    val bit = 1 shl index
                    MyDonationsItem(
                        item = item,
                        date = if (item.month == 0) SampleTime.today(locale, capital = true) else SampleTime.monthDay(item.month, item.day, locale),
                        open = open == index,
                        asked = (asked and bit) != 0,
                        stacked = stacked,
                        onToggle = { open = if (open == index) -1 else index },
                        onAskRemoval = { asked = asked or bit },
                    )
                }
            }
        }
    }
}

/**
 * One contribution: its name, when it was posted, how far it got, and — when open — what was posted.
 *
 * @param asked the person already asked to have it removed
 * @param stacked the state goes under the name; decided once for the whole list
 */
@Composable
private fun MyDonationsItem(
    item: MyDonation,
    date: String,
    open: Boolean,
    asked: Boolean,
    stacked: Boolean,
    onToggle: () -> Unit,
    onAskRemoval: () -> Unit,
) {
    val stage = myDonationsStage(item.stage)
    val stageColor = if (item.stage == 1) Pick.colors.sub else Pick.colors.blue
    val stepLabel = t(R.string.mine_step, "n" to item.stage, "state" to stage)
    // The line under it takes 1 of room, as it does in the design.
    Column(Modifier.fillMaxWidth().bottomLine(Pick.colors.line).padding(bottom = 1.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = onToggle)
                .semantics {
                    if (open) collapse { onToggle(); true } else expand { onToggle(); true }
                }
                .padding(top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(item.name, style = MyDonationsNameStyle)
                    Txt(date, style = ts(14), color = Pick.colors.sub)
                    Txt(stage, style = MyDonationsStageStyle, color = stageColor)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(item.name, style = MyDonationsNameStyle)
                        Txt(date, style = ts(14), color = Pick.colors.sub)
                    }
                    Txt(stage, style = MyDonationsStageStyle, color = stageColor, modifier = Modifier.alignByBaseline())
                }
            }
            // Three bars, one for each step on the way into a recipe; the reached ones are blue.
            Row(
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = stepLabel },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(MyDonationsStages) { index ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .background(if (index < item.stage) Pick.colors.blue else Pick.colors.stepOff, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
        if (open) {
            ToneBox(
                tone = BoxTone.Grey,
                modifier = Modifier.padding(bottom = 14.dp),
                corner = 12.dp,
                padding = PaddingValues(14.dp),
                gap = 10.dp,
            ) {
                Txt(item.text, style = ts(14, line = 1.55))
                Txt(
                    if (asked) t(R.string.mine_remove_sent) else t(R.string.mine_issue, "n" to item.issue),
                    style = Type.note,
                    color = Pick.colors.sub,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                DonateWrap(gap = 8.dp) {
                    // Will open this contribution's issue on GitHub in the browser.
                    OutlineButton(text = t(R.string.mine_open), onClick = {}, minHeight = 48.dp)
                    if (!asked) {
                        OutlineButton(
                            text = t(R.string.mine_remove),
                            onClick = onAskRemoval,
                            color = Pick.colors.removeText,
                            borderColor = Pick.colors.orange,
                            minHeight = 48.dp,
                        )
                    }
                }
            }
        }
    }
}
