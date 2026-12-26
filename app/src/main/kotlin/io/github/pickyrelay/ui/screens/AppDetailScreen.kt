package io.github.pickyrelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.appNamer
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.fromDb
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.give.GiveNo
import io.github.pickyrelay.give.Giving
import io.github.pickyrelay.relay.Choices
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Sorting
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.store.RelayDb
import io.github.pickyrelay.store.StoreJson
import io.github.pickyrelay.ui.kit.NavRow
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

/** The sample app, how many of its notifications are saved, and one notification of each title. */
private const val AppDetailName = "카카오톡"
private const val AppDetailSaved = 186

private val AppDetailGroups = listOf(
    DetailChoiceGroup("CJ대한통운", 8, "고객님의 상품이 오늘 14~16시에 도착할 예정입니다."),
    DetailChoiceGroup("김민지", 74, "내일 몇 시에 볼까?"),
    DetailChoiceGroup("우리 가족", 61, "저녁 먹고 들어갈게"),
    DetailChoiceGroup("토요 등산 모임", 43, "이번 주는 쉬어 갑니다"),
)

/** The words as the design draws them: for an app that shows conversations with people (a messenger). */
private val AppDetailWords = appDetailWords(allWarn = R.string.one_app_all_warn)

/** The words for any other app: that the chats with friends go too is not said where there are none. */
private val AppDetailPlainWords = appDetailWords(allWarn = null)

/** The words for an app of which only what a recipe reads goes: "all" is what the recipe reads, and that is said. */
private val AppDetailRecipeWords = appDetailWords(allWarn = null, allNote = R.string.one_app_all_recipe)

private fun appDetailWords(allWarn: Int?, allNote: Int? = null) = DetailChoiceWords(
    all = R.string.one_app_all,
    allWarn = allWarn,
    allNote = allNote,
    some = R.string.one_app_some,
    someNote = null,
    past = R.plurals.one_app_past,
    fromNow = R.string.one_app_from_now,
    pastAdded = R.plurals.one_app_past_added,
)

/**
 * Screen 9 — one app's saved notifications, by title. The person sends all of them or only the titles they
 * switch on, sees one notification of each title, and decides whether the saved ones are sent too.
 * From here the shape of a notification can be contributed.
 *
 * @param app in the real app: the package name of the app whose notifications are chosen
 */
@Composable
fun AppDetailScreen(app: String? = null) {
    val live = LocalWorld.current.live
    val nav = LocalNav.current
    if (live != null) {
        if (app != null) {
            AppDetailLive(live, app)
        } else {
            // Nothing in the real app leads here without an app: back to the list of apps.
            LaunchedEffect(Unit) { if (!nav.back()) nav.restart(Route.Keep()) }
            PickScaffold(topColor = Pick.colors.yellow) {}
        }
        return
    }
    // Only the delivery company's notifications start switched on.
    val state = rememberDetailChoiceState(picked = listOf(true, false, false, false))
    DetailChoiceScreen(
        title = AppDetailName,
        sub = count(R.plurals.one_app_sub, AppDetailSaved),
        words = AppDetailWords,
        groups = AppDetailGroups,
        total = AppDetailSaved,
        state = state,
        onBack = { nav.back() },
        // Back to where this screen was opened from: the saved notifications, or a recipe being set up.
        onDone = { if (!nav.back()) nav.go(Route.Keep()) },
        bodyBottom = 16.dp,
        footer = {
            NavRow(
                label = t(R.string.one_app_contribute),
                onClick = { nav.go(Route.Donate()) },
                modifier = Modifier.padding(top = 8.dp),
                minHeight = 52.dp,
                labelStyle = ts(16, 600),
                labelColor = Pick.colors.ink,
                divider = false,
            )
        },
    )
}

/**
 * What is kept of one app: its titles with how many of each and the newest as an example, and how many in all.
 *
 * @param chat one of them came as a conversation (relay/Opened)
 */
private class KeptTitles(val groups: List<DetailChoiceGroup>, val total: Int, val chat: Boolean)

/** More kept notifications of one app than this are not looked through for titles. */
private const val AppDetailLook = 2000

/**
 * The titles of the kept notifications of [app], the one that came last first. A notification whose words Android
 * hid has no title to choose by, and one without a title neither: they only count.
 */
private fun keptTitles(live: Live, db: RelayDb, app: String): KeptTitles {
    val box = live.relay.box
    val rows = db.keptOf(app, AppDetailLook)
    val texts = LinkedHashMap<String, ArrayList<String>>()
    var chat = false
    for (row in rows) {
        if (row.redacted) continue
        val words = try {
            box.unwrapString(row.box)?.let { StoreJson.decodeFromString(KeptWords.serializer(), it) }
        } catch (e: IllegalArgumentException) {
            null
        }
        if (words?.chat == true) chat = true
        val title = words?.title
        if (title.isNullOrEmpty()) continue
        texts.getOrPut(title) { ArrayList() } += words.text.orEmpty()
    }
    return KeptTitles(texts.map { (title, list) -> DetailChoiceGroup(title, list.size, list.first()) }, rows.size, chat)
}

/**
 * Screen 9 in the real app: which notifications of one app are sent — all of them, or only the titles (chats,
 * channels) the person switches on ([Settings.onlyTitles], relay/Sorting). The titles are those of the notifications
 * kept on this phone; one that is chosen stays on the list when nothing of it is kept any more. Every switch changes
 * the settings at once ([Choices.appTitles]). What was kept before is not sent.
 *
 * Every app of the saved notifications (screen 8) opens here, also one that is not sent: then nothing is switched
 * on, and the first switch turned on is what makes the app sent. The design draws a messenger; of any other app it
 * is not said that other people's words are in it ([Giving.showsConversations]).
 *
 * Of an app only a recipe brings, "send all" sends what the recipe reads. Where that is not everything (a bank's
 * app the recipe looks for words in), a line under that switch says so ([Sorting.appOnlyByRecipe]). An app of which
 * nothing is kept has no titles to list, and no heading for them.
 *
 * At the bottom the format of a notification can be contributed, when this build names a place for contributions
 * and a kept notification of the app may be contributed. When none may (conversations with people, one-time codes),
 * the reason stands in that place.
 */
@Composable
private fun AppDetailLive(live: Live, app: String) {
    val nav = LocalNav.current
    val settings = live.settingsNow()
    val book = live.bookNow()
    val nameOf = live.appNamer()
    val kept = live.fromDb(app) { db -> keptTitles(live, db, app) }
    val offer = live.giveOffer(app)
    // The titles that were on before "send all" was switched on: they are on again when it is switched off.
    var before by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    // The moment before the real app has read what was chosen and kept: nothing can be said yet.
    if (settings == null || kept == null) {
        PickScaffold(topColor = Pick.colors.yellow) {}
        return
    }
    val sent = Chooser.appChosen(settings, app)
    // Titles chosen for an app say something only while the app is sent: of one that is not, nothing is switched on.
    val chosen = settings.onlyTitles[app]?.takeIf { sent }
    val groups = remember(kept, chosen) {
        kept.groups + chosen.orEmpty().filter { title -> kept.groups.none { it.title == title } }.sorted().map { DetailChoiceGroup(it, 0, "") }
    }
    val state = remember(groups, chosen, sent) {
        DetailChoiceState(all = sent && chosen == null, picked = groups.map { chosen != null && it.title in chosen })
    }
    // Until the recipes are read it is not known what the app is, and the words stay the design's.
    val plain = book != null && !Giving.showsConversations(book, app, kept.chat)
    // What "send all" comes to once it is on: of an app only a recipe brings, what that recipe reads. Asked of the
    // settings as that switch leaves them, so the line is there before the switch is pressed, like the warning.
    val byRecipe = remember(settings, book, app) { Sorting.appOnlyByRecipe(Choices.appTitles(settings, app, null), book, app) }
    DetailChoiceScreen(
        title = nameOf(app),
        sub = count(if (plain) R.plurals.one_app_sub_plain else R.plurals.one_app_sub, kept.total),
        words = if (byRecipe) AppDetailRecipeWords else if (plain) AppDetailPlainWords else AppDetailWords,
        groups = groups,
        total = kept.total,
        state = state,
        onBack = { nav.back() },
        onDone = { if (!nav.back()) nav.go(Route.Keep()) },
        bodyBottom = 16.dp,
        askPast = false,
        footer = {
            when (offer) {
                is Giving.Offer.Give -> NavRow(
                    label = t(R.string.one_app_contribute),
                    onClick = {
                        live.startGiving()
                        nav.go(Route.Donate(app))
                    },
                    modifier = Modifier.padding(top = 8.dp),
                    minHeight = 52.dp,
                    labelStyle = ts(16, 600),
                    labelColor = Pick.colors.ink,
                    divider = false,
                )
                is Giving.Offer.Refused -> Column(
                    modifier = Modifier.padding(top = 8.dp).padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Txt(t(if (offer.why == GiveNo.CHAT) R.string.give_no_chat else R.string.give_no_code), style = ts(16, 600))
                    Txt(t(R.string.give_no_why), style = Type.note, color = Pick.colors.sub)
                }
                else -> Unit
            }
        },
        onAll = {
            if (chosen != null) before = ArrayList(chosen)
            val back = before.toSet()
            live.change { now ->
                val all = Chooser.appChosen(now, app) && now.onlyTitles[app] == null
                // Off: back to the titles that were on before. On: the app is sent, whole.
                Choices.appTitles(now, app, if (all) back else null)
            }
        },
        onToggle = { index ->
            val title = groups[index].title
            val listed = groups.mapTo(LinkedHashSet()) { it.title }
            live.change { now ->
                val titles = now.onlyTitles[app]
                val next = when {
                    // Nothing of the app was sent: from now on this title is.
                    !Chooser.appChosen(now, app) -> setOf(title)
                    // Everything was sent: turning one off keeps the others on.
                    titles == null -> listed - title
                    title in titles -> titles - title
                    else -> titles + title
                }
                Choices.appTitles(now, app, next)
            }
        },
    )
}
