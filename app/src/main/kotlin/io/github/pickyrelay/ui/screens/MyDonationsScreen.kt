package io.github.pickyrelay.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.MyRecipesView
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.givenNow
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.recipe.ContributionState
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import kotlinx.coroutines.launch

/** How far a contribution got. The first three are the steps on the way into a recipe. */
private enum class MyDonationState {
    Waiting,
    Making,
    Added,

    /** A recipe already read this format: the contribution was closed and counted as a confirmation. */
    Known,

    /** A maintainer deleted it. */
    Removed,
    ;

    /** The step reached, 1 to 3; 0 when it is not on that way any more. */
    val step: Int get() = if (this == Known || this == Removed) 0 else ordinal + 1
}

/**
 * A format the person contributed.
 *
 * @param date when it was posted, as the screen writes it
 * @param text what was posted, with the hidden words as ○○○
 * @param issue the number of the public GitHub issue
 * @param asked the person asked to have it removed
 */
private class MyDonation(val name: String, val date: String, val state: MyDonationState, val text: String, val issue: Int, val asked: Boolean = false)

/** The sample of the design: name, month and day (0 for today), step, words, issue. */
private class MyDonationSample(val name: String, val month: Int, val day: Int, val state: MyDonationState, val text: String, val issue: Int)

private val MyDonationsList = listOf(
    MyDonationSample("CJ대한통운 알림톡", 0, 0, MyDonationState.Waiting, "○○○ 고객님의 상품이 오늘 17~19시에 도착할 예정입니다. 운송장 5820-1174-3096", 128),
    MyDonationSample("스마트스토어센터", 12, 11, MyDonationState.Making, "새 주문이 들어왔습니다. ○○○ 외 1건", 97),
    MyDonationSample("NH올원뱅크", 11, 28, MyDonationState.Added, "입금 58,214원 ○○○ 잔액 901,337원", 61),
)

/** The app whose contributed format became part of a recipe. */
private const val MyDonationsNewsApp = "NH올원뱅크"

private const val MyDonationsStages = 3

private val MyDonationsNameStyle = ts(17, 600)
private val MyDonationsStageStyle = ts(14, 600)

@Composable
private fun myDonationsStage(state: MyDonationState): String = t(
    when (state) {
        MyDonationState.Waiting -> R.string.mine_waiting
        MyDonationState.Making -> R.string.mine_making
        MyDonationState.Added -> R.string.mine_added
        MyDonationState.Known -> R.string.mine_known
        MyDonationState.Removed -> R.string.mine_removed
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
    val live = LocalWorld.current.live
    if (live != null) {
        MyDonationsLive(live)
        return
    }
    // One bit per contribution the person asked to have removed.
    var asked by rememberSaveable { mutableIntStateOf(0) }
    MyDonationsView(
        items = MyDonationsList.mapIndexed { index, item ->
            MyDonation(
                name = item.name,
                date = if (item.month == 0) SampleTime.today(locale, capital = true) else SampleTime.monthDay(item.month, item.day, locale),
                state = item.state,
                text = item.text,
                issue = item.issue,
                asked = (asked and (1 shl index)) != 0,
            )
        },
        sub = t(R.string.mine_sub),
        newsApp = MyDonationsNewsApp,
        onTurnOn = { nav.go(Route.RecipeUpdate) },
        // Will open this contribution's issue on GitHub in the browser.
        onOpen = {},
        onAskRemoval = { issue -> asked = asked or (1 shl MyDonationsList.indexOfFirst { it.issue == issue }) },
    )
}

/**
 * Screen 15 in the real app: what this person posted, from the list on this phone, with how far each one got as the
 * recipe list tells it (contracts/list.md §2-1; the app asks GitHub nothing). Asking for removal goes to the relay
 * with the secret only this phone has.
 */
@Composable
private fun MyDonationsLive(live: Live) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val locale = currentLocale
    val given = live.givenNow()
    val book = live.bookNow()
    val settings = live.settingsNow()
    val now by rememberNow()
    // The contributions whose removal could not be asked for just now.
    var failed by remember { mutableStateOf(emptySet<Int>()) }
    var asking by remember { mutableStateOf(emptySet<Int>()) }
    // The moment before the real app has read the list: nothing can be said yet.
    if (given == null || book == null || settings == null) {
        PickScaffold(topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) }) {}
        return
    }
    if (given.items.isEmpty()) {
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
    val place = remember(live) { live.relay.givePlace }
    val items = given.items.map { item ->
        val told = book.contributions[item.issue]?.stage
        MyDonation(
            name = item.name,
            date = Times.day(item.at, now, locale, capital = true),
            state = when {
                item.gone || told == ContributionState.Stage.REMOVED -> MyDonationState.Removed
                told == ContributionState.Stage.KNOWN -> MyDonationState.Known
                told == ContributionState.Stage.ADDED -> MyDonationState.Added
                told == ContributionState.Stage.MAKING -> MyDonationState.Making
                else -> MyDonationState.Waiting
            },
            // What is public: the title, when one was posted, and the words.
            text = listOfNotNull(item.title, item.text).joinToString("\n"),
            issue = item.issue,
            asked = item.removalAsked,
        )
    }
    // A format of mine became part of a recipe that does not read that app or that sender on this phone yet.
    val news = given.items.firstNotNullOfOrNull { item ->
        val told = book.contributions[item.issue]?.takeIf { it.stage == ContributionState.Stage.ADDED } ?: return@firstNotNullOfOrNull null
        val recipe = told.recipe?.let { book[it] } ?: return@firstNotNullOfOrNull null
        val source = when (val from = item.from) {
            null -> recipe.recipe.sources.push.firstOrNull { it.app == (told.app ?: item.app) }
            // A number the list tells of may be one this edition reads no texts from.
            else -> recipe.recipe.sources.sms.firstOrNull { Edition.readsTexts && Senders.same(it.from, told.from ?: from) }
        } ?: return@firstNotNullOfOrNull null
        val use = settings.recipes.firstOrNull { it.id == recipe.id }
        when {
            use == null -> item to Route.MyRecipes(MyRecipesView.New, recipe.id)
            RecipeChoices.reads(use, source) || RecipeChoices.key(source) in use.declined -> null
            RecipeChoices.pending(settings, book, Edition.readsTexts).any { it.use.id == use.id } -> item to Route.RecipeUpdate
            else -> item to Route.MyRecipes(MyRecipesView.Edit, recipe.id)
        }
    }
    val open: (Int) -> Unit = { issue ->
        // The page of the issue in the phone's internet app: this app connects nowhere for it.
        place.issueUrl(issue)?.let { Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(it)), fallback = null) }
    }
    val askRemoval: (Int) -> Unit = { issue ->
        if (issue !in asking) {
            asking = asking + issue
            failed = failed - issue
            live.scope.launch {
                val asked = live.giver.askRemoval(issue)
                asking = asking - issue
                if (!asked) failed = failed + issue
            }
        }
    }
    MyDonationsView(
        items = items,
        sub = t(if (given.items.any { it.named }) R.string.mine_sub_github else R.string.mine_sub),
        newsApp = news?.first?.name,
        newsIsText = news?.first?.from != null,
        onTurnOn = { news?.second?.let(nav::go) },
        onOpen = open.takeIf { place.takes },
        onAskRemoval = askRemoval.takeIf { place.takes },
        failed = failed,
    )
}

/**
 * The screen itself, the same for the sample of the design and for the real app.
 *
 * @param newsApp the app whose contributed format became part of a recipe that is not on here yet; null for none
 * @param newsIsText it is a sender of texts, not an app
 * @param onOpen opens the public page of an issue; null when this build names no place for contributions
 * @param onAskRemoval asks to have an issue removed; null when this build names no place
 * @param failed the issues whose removal could not be asked for just now
 */
@Composable
private fun MyDonationsView(
    items: List<MyDonation>,
    sub: String,
    newsApp: String?,
    newsIsText: Boolean = false,
    onTurnOn: () -> Unit,
    onOpen: ((Int) -> Unit)?,
    onAskRemoval: ((Int) -> Unit)?,
    failed: Set<Int> = emptySet(),
) {
    val nav = LocalNav.current
    // Which contribution is open: the newest one at first, -1 when all are closed.
    var open by rememberSaveable { mutableIntStateOf(0) }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                t(R.string.mine_title, "n" to items.size),
                style = Type.title,
                modifier = Modifier.semantics { heading() },
            )
            Txt(sub, style = Type.titleSub, color = Pick.colors.sub)
        }
        if (newsApp != null) {
            ToneBox(tone = BoxTone.Blue, corner = 18.dp, gap = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(t(R.string.mine_news), style = ts(18, 700, 1.4))
                    Txt(if (newsIsText) t(R.string.mine_news_why_text, "name" to newsApp) else t(R.string.mine_news_why, "app" to newsApp), style = Type.note, color = Pick.colors.blueSub)
                }
                // A filled button: its outline has the colour of its background.
                OutlineButton(
                    text = t(R.string.mine_turn_on),
                    onClick = onTurnOn,
                    color = Pick.colors.onFilled,
                    borderColor = Pick.colors.ink,
                    background = Pick.colors.ink,
                )
            }
        }
        BoxWithConstraints {
            // When one name does not fit next to its state, every state goes under its name.
            val stacked = mustStack(
                pairs = items.map { it.name to myDonationsStage(it.state) },
                firstStyle = MyDonationsNameStyle,
                secondStyle = MyDonationsStageStyle,
                width = maxWidth,
                gap = 12.scaled,
            )
            Column {
                items.forEachIndexed { index, item ->
                    MyDonationsItem(
                        item = item,
                        open = open == index,
                        stacked = stacked,
                        failed = item.issue in failed,
                        onToggle = { open = if (open == index) -1 else index },
                        onOpen = onOpen?.let { { it(item.issue) } },
                        onAskRemoval = onAskRemoval?.let { { it(item.issue) } },
                    )
                }
            }
        }
    }
}

/**
 * One contribution: its name, when it was posted, how far it got, and — when open — what was posted.
 *
 * @param stacked the state goes under the name; decided once for the whole list
 * @param failed its removal could not be asked for just now
 */
@Composable
private fun MyDonationsItem(
    item: MyDonation,
    open: Boolean,
    stacked: Boolean,
    failed: Boolean,
    onToggle: () -> Unit,
    onOpen: (() -> Unit)?,
    onAskRemoval: (() -> Unit)?,
) {
    val stage = myDonationsStage(item.state)
    val step = item.state.step
    val stageColor = if (item.state == MyDonationState.Waiting || item.state == MyDonationState.Removed) Pick.colors.sub else Pick.colors.blue
    val stepLabel = t(R.string.mine_step, "n" to step, "state" to stage)
    val removed = item.state == MyDonationState.Removed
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
                    Txt(item.date, style = ts(14), color = Pick.colors.sub)
                    Txt(stage, style = MyDonationsStageStyle, color = stageColor)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(item.name, style = MyDonationsNameStyle)
                        Txt(item.date, style = ts(14), color = Pick.colors.sub)
                    }
                    Txt(stage, style = MyDonationsStageStyle, color = stageColor, modifier = Modifier.alignByBaseline())
                }
            }
            // Three bars, one for each step on the way into a recipe; the reached ones are blue. One that left
            // that way (deleted, or a format a recipe already read) has its state in words only.
            if (step > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = stepLabel },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(MyDonationsStages) { index ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(6.dp)
                                .background(if (index < step) Pick.colors.blue else Pick.colors.stepOff, RoundedCornerShape(3.dp)),
                        )
                    }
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
                if (item.state == MyDonationState.Known) Txt(t(R.string.mine_known_why), style = Type.note, color = Pick.colors.sub)
                Txt(
                    when {
                        removed -> t(R.string.mine_removed_why)
                        item.asked -> t(R.string.mine_remove_sent)
                        else -> t(R.string.mine_issue, "n" to item.issue.toString())
                    },
                    style = Type.note,
                    color = Pick.colors.sub,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (failed && !item.asked && !removed) DestinationAlert(t(R.string.give_busy))
                // Nothing is left to look at or to ask for once it is deleted.
                if (!removed && (onOpen != null || (onAskRemoval != null && !item.asked))) {
                    DonateWrap(gap = 8.dp) {
                        if (onOpen != null) OutlineButton(text = t(R.string.mine_open), onClick = onOpen, minHeight = 48.dp)
                        if (onAskRemoval != null && !item.asked) {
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
}
