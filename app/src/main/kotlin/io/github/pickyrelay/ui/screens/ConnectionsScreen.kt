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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.givenNow
import io.github.pickyrelay.app.rememberResumes
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.send.ConnectionLog
import io.github.pickyrelay.send.Hosts
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.fill
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.kit.wordsNeedOwnLine
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts

// Sample data: how often the app connected to each of its three places in the last 7 days.
private const val ConnectionsToServer = 38
private const val ConnectionsToGive = 1
private const val ConnectionsToRecipes = 7

/** The places every copy of this app connects to: the person's server, where contributions go, and the recipe list. */
private const val ConnectionsPlaces = 3

/** The name of the fourth place, as the company writes it in every language. */
private const val ConnectionsGitHub = "GitHub"

private val ConnectionsNameStyle = ts(17, 600)
private val ConnectionsStepStyle = ts(15, line = 1.5)

/**
 * How many places this app connects to. The settings tell it on the line that leads to this screen.
 *
 * GitHub is a fourth place only for a person who chose "post with my GitHub name" (docs/화면-설계.md §4, 9): the app
 * connected to it in these days, or a contribution on this phone's list was posted that way. Nobody else's app ever
 * connects there.
 */
@Composable
internal fun connectionPlaces(live: Live?): Int {
    val context = LocalContext.current
    val resumes = rememberResumes()
    val toGitHub = remember(live, resumes) { if (live == null) 0 else ConnectionLog.lately(context, ConnectionLog.Place.GITHUB) }
    val named = live?.givenNow()?.items?.any { it.named } == true
    return if (toGitHub > 0 || named) ConnectionsPlaces + 1 else ConnectionsPlaces
}

/**
 * Screen 19 — where this app connects. The only places the app talks to, how often it did in the last 7 days,
 * and how to check from outside the app that the app is the real one.
 */
@Composable
fun ConnectionsScreen() {
    val nav = LocalNav.current
    val locale = currentLocale
    val live = LocalWorld.current.live
    val context = LocalContext.current
    // The real app counts every request when it makes it (send/ConnectionLog), and reads the counts again when the
    // screen comes back to the front. "Contributions" counts what goes to the relay of this build.
    val resumes = rememberResumes()
    val settings = live?.settingsNow()
    val counted = remember(live, resumes) {
        if (live == null) null else ConnectionLog.Place.entries.associateWith { ConnectionLog.lately(context, it) }
    }
    val toServer = counted?.getValue(ConnectionLog.Place.SERVER) ?: ConnectionsToServer
    val toGive = counted?.getValue(ConnectionLog.Place.GIVE) ?: ConnectionsToGive
    val toRecipes = counted?.getValue(ConnectionLog.Place.RECIPES) ?: ConnectionsToRecipes
    val toGitHub = counted?.getValue(ConnectionLog.Place.GITHUB) ?: 0
    val places = connectionPlaces(live)
    val withGitHub = places > ConnectionsPlaces
    val host = if (live == null) {
        Samples.DESTINATION_URL.substringAfter("://").substringBefore('/')
    } else {
        // Before a server is entered the place has no address yet: it is named as on home.
        settings?.destination?.let { Hosts.hostOf(it.url) ?: it.url } ?: t(R.string.common_destination)
    }
    val most = maxOf(toServer, toGive, toRecipes, toGitHub, 1)
    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(count(R.plurals.links_title, places), style = Type.title, modifier = Modifier.semantics { heading() })
            Txt(t(R.string.links_sub), style = Type.titleSub, color = Pick.colors.sub)
        }
        BoxWithConstraints {
            // What goes to a place is written under its name, next to the number of times. When that column
            // would get narrower than twelve letters of the line (14), the line takes the whole width instead,
            // under the name and the number. Decided once for all the places.
            val whyBelow = wordsNeedOwnLine(
                buttons = listOfNotNull(toServer, toGive, toRecipes, toGitHub.takeIf { withGitHub }).map { count(R.plurals.links_times, it) },
                buttonStyle = ConnectionsNameStyle,
                wordsMin = 14.scaled * 12,
                width = maxWidth,
                buttonPadding = 0.dp,
            )
            Column {
                ConnectionsPlace(host, t(R.string.links_dest), toServer, most, sends = true, whyBelow = whyBelow)
                ConnectionsPlace(t(R.string.links_give), t(R.string.links_give_why), toGive, most, sends = true, whyBelow = whyBelow)
                ConnectionsPlace(
                    name = t(R.string.links_recipes),
                    why = t(R.string.links_recipes_why),
                    times = toRecipes,
                    most = most,
                    sends = false,
                    whyBelow = whyBelow,
                )
                // The design names this line but gives it no words of its own: it says when the app connects
                // there with the words of the line for contributions.
                if (withGitHub) {
                    ConnectionsPlace(ConnectionsGitHub, t(R.string.links_give_why), toGitHub, most, sends = true, whyBelow = whyBelow)
                }
            }
        }
        ToneBox(tone = BoxTone.Grey, corner = 16.dp, padding = PaddingValues(16.dp), gap = 8.dp) {
            Txt(t(R.string.links_real), style = ts(17, 700), modifier = Modifier.semantics { heading() })
            Txt(t(R.string.links_real_why), style = Type.note, color = Pick.colors.sub)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.links_real_1, R.string.links_real_2, R.string.links_real_3).forEachIndexed { index, step ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                        // The number sits at the end of a column of 20, which grows with the text size.
                        Box(Modifier.widthIn(min = 20.scaled), contentAlignment = Alignment.TopEnd) {
                            Txt(
                                fill("{n}.", locale, "n" to index + 1),
                                style = ConnectionsStepStyle,
                                modifier = Modifier.padding(end = 4.scaled),
                            )
                        }
                        Txt(t(step), style = ConnectionsStepStyle, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Txt(t(R.string.links_watch), style = Type.note, color = Pick.colors.sub)
    }
}

/**
 * A place the app connects to: its name, what goes there, how often, and a bar that shows the same number.
 *
 * @param most the number of the busiest place: its bar takes the whole width
 * @param sends something leaves the phone here (blue); otherwise the app only downloads (grey)
 * @param whyBelow what goes there is written across the whole width, under the name and the number (large text)
 */
@Composable
private fun ConnectionsPlace(name: String, why: String, times: Int, most: Int, sends: Boolean, whyBelow: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(name, style = ConnectionsNameStyle, color = if (sends) Pick.colors.blue else Pick.colors.ink)
                    if (!whyBelow) Txt(why, style = Type.note, color = Pick.colors.sub)
                }
                Txt(count(R.plurals.links_times, times), style = ConnectionsNameStyle)
            }
            if (whyBelow) Txt(why, style = Type.note, color = Pick.colors.sub)
        }
        // The bar is as long as the place's share of the busiest one; a single connection is a dot, and a place
        // the app never connected to has none.
        if (times > 0) {
            Box(
                Modifier
                    .widthIn(min = 10.dp)
                    .fillMaxWidth(times.toFloat() / most)
                    .height(10.dp)
                    .background(if (sends) Pick.colors.blue else Pick.colors.barOff, RoundedCornerShape(5.dp)),
            )
        }
    }
}
