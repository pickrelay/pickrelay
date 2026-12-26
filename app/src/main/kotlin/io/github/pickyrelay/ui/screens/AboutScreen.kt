package io.github.pickyrelay.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.edition.EditionParts
import io.github.pickyrelay.fake.SampleTime
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.recipe.localized
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.BrandIcon
import io.github.pickyrelay.ui.kit.DownChevron
import io.github.pickyrelay.ui.kit.ExternalLinkIcon
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.OutlineButton
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PrimaryButton
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.iconGrowth
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.rememberNow
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.kit.wordsNeedOwnLine
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import io.github.pickyrelay.update.AboutLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The newer version the sample check finds, and the one line about what changed that comes with it. */
private const val AboutNewVersion = "1.1.0"
private const val AboutNewVersionNote = "모은 알림을 앱 이름으로 찾을 수 있어요."

/** Where the code lives and where this copy of the app came from. A name, so it is not translated. */
private const val AboutHost = "GitHub"

/** How many hours ago the sample says the last check was. */
private const val AboutCheckedHours = 3

/** How long the sample check takes. */
private const val AboutCheckMillis = 900L

private val AboutStatusStyle = ts(17, 700, 1.4)
private val AboutRowLabelStyle = ts(16, 600)
private val AboutRowValueStyle = ts(15)
private val AboutLicenseNameStyle = ts(15)
private val AboutLicenseIdStyle = ts(14)

/** What the box about newer versions says (design §54). */
internal sealed interface AboutUpdate {
    /**
     * No newer version is known.
     *
     * @param title what is known: "you have the latest version", or that the app does not look by itself; null while
     *   nothing is known, because no list ever came
     * @param checked when a list last came, as a sentence; null when none came yet
     * @param failed the look the person just asked for brought nothing
     * @param busy a look is under way
     */
    data class Known(val title: String?, val checked: String?, val failed: Boolean = false, val busy: Boolean = false) : AboutUpdate

    /**
     * A newer version is out.
     *
     * @param note one line about what changed; null when none came with it
     * @param store the name of the place it is fetched from
     */
    data class Newer(val version: String, val note: String?, val store: String) : AboutUpdate
}

/**
 * A row that opens a place outside the app, in the browser.
 *
 * @param place the name of the place, at the end of the row
 */
internal class AboutLink(val place: String, val open: () -> Unit)

/**
 * Screen 50 — "About PickyRelay", opened from the bottom of the settings: the version, whether a newer one
 * exists, the privacy policy (51), the open code, a way to report a problem, and the open-source licences.
 */
@Composable
fun AboutScreen() {
    val live = LocalWorld.current.live
    if (live != null) {
        AboutLive(live)
        return
    }
    val locale = currentLocale
    var fresh by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }

    // The sample check always finds a newer version after a moment.
    LaunchedEffect(busy) {
        if (busy) {
            delay(AboutCheckMillis)
            busy = false
            fresh = true
        }
    }

    AboutPage(
        update = if (fresh) {
            AboutUpdate.Newer(AboutNewVersion, AboutNewVersionNote, AboutHost)
        } else {
            AboutUpdate.Known(
                title = t(R.string.about_latest),
                checked = t(R.string.about_checked, "when" to SampleTime.hoursAgo(AboutCheckedHours, locale)),
                busy = busy,
            )
        },
        onCheck = { if (!busy) busy = true },
        onGet = {},
        code = AboutLink(AboutHost) {},
        bug = AboutLink(AboutHost) {},
        bugFilled = true,
        licenses = LicenseEntries,
    )
}

/**
 * The real screen. What it points to comes from the build (the brand's brand.json): a row without an address is not
 * shown. The box about newer versions is there only in the direct edition, and only when the build can look for one
 * (it downloads the recipe list, which says what the newest version is) and names a place to get it from.
 */
@Composable
private fun AboutLive(live: Live) {
    val context = LocalContext.current
    val locale = currentLocale
    val links = remember(live) { live.relay.aboutLinks }
    val updates = remember(context) { EditionParts.updates(context) }
    val licenses = remember(context) { realLicenses(context) }
    val settings = live.settingsNow()
    val book = live.bookNow()
    val now by rememberNow()
    var busy by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    // Read again when a list came: from the daily download, or from the look the person just asked for.
    val came = updates?.changes?.collectAsState()?.value
    val place = updates?.place

    val update: AboutUpdate? = if (updates == null || place == null || book == null || settings == null) {
        null
    } else {
        val news = remember(updates, book, came) { updates.news(book) }
        val newer = news.newer
        when {
            newer != null -> AboutUpdate.Newer(newer.version, localized(newer.notes, locale), place.store)
            !updates.checks -> null
            else -> AboutUpdate.Known(
                title = when {
                    !settings.listAuto -> t(R.string.about_auto_off)
                    news.checkedAt != null -> t(R.string.about_latest)
                    else -> null
                },
                checked = news.checkedAt?.let { t(R.string.about_checked, "when" to Times.passed(it, now, locale)) },
                failed = failed,
                busy = busy,
            )
        }
    }

    // Only these three facts are written into the report, and the person sees them on the page before posting.
    val report = remember(links) {
        links.report(
            phone = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            app = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.EDITION})",
            android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
    }
    val open = { url: String -> Permissions.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)), fallback = null) }

    AboutPage(
        update = update,
        onCheck = {
            if (!busy && updates != null) {
                busy = true
                failed = false
                // It goes on when the screen is left: what the list said is kept for the next time.
                live.scope.launch {
                    val listCame = try {
                        updates.checkNow()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                    failed = !listCame
                    busy = false
                }
            }
        },
        onGet = { place?.let { open(it.url) } },
        code = links.sourceUrl?.let { url -> AboutLink(AboutLinks.nameOf(url)) { open(url.toString()) } },
        bug = links.issuesUrl?.let { url -> report?.let { AboutLink(AboutLinks.nameOf(url)) { open(it.url) } } },
        bugFilled = report?.filled == true,
        licenses = licenses,
    )
}

/**
 * The screen as it is drawn, for the samples of the design and for the real app.
 *
 * @param update what the box about newer versions says; null leaves the box out. The Play edition never has the box:
 *   it says where its versions come from instead
 * @param code the row that opens the published code; null leaves the row out
 * @param bug the row that opens the page for a report; null leaves the row out
 * @param bugFilled the report opens with the phone model, the app version and the Android version written into it
 */
@Composable
private fun AboutPage(
    update: AboutUpdate?,
    onCheck: () -> Unit,
    onGet: () -> Unit,
    code: AboutLink?,
    bug: AboutLink?,
    bugFilled: Boolean,
    licenses: List<LicenseEntry>,
) {
    val nav = LocalNav.current
    var licensesOpen by rememberSaveable { mutableStateOf(false) }

    PickScaffold(topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandIcon(64.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(t(R.string.app_name), style = Type.title, modifier = Modifier.semantics { heading() })
                Txt(
                    t(R.string.settings_version, "version" to BuildConfig.VERSION_NAME),
                    style = Type.titleSub,
                    color = Pick.colors.sub,
                )
            }
        }
        Txt(t(R.string.about_what), style = ts(16, 400, 1.55))

        if (Edition.isPlay) {
            // An app from Google Play is updated by Google Play only: nothing to check, no button.
            ToneBox(BoxTone.Grey) {
                Txt(t(R.string.about_play), style = ts(15, line = 1.5))
            }
        } else if (update != null) {
            AboutUpdateBox(update = update, onCheck = onCheck, onGet = onGet)
        }

        BoxWithConstraints {
            val rowWidth = maxWidth
            val licenseCount = t(R.string.head_count, "n" to licenses.size)
            // The drawing at the end of a row takes up to 14, and 12 of room before it.
            val stacked = mustStack(
                pairs = listOfNotNull(
                    code?.let { t(R.string.about_code) to it.place },
                    bug?.let { t(R.string.about_bug) to it.place },
                    t(R.string.about_licenses) to licenseCount,
                ),
                firstStyle = AboutRowLabelStyle,
                secondStyle = AboutRowValueStyle,
                width = rowWidth - 14.dp * iconGrowth - 12.dp,
            ) ||
                // The line under "report a problem" shares its column with the value: it keeps at least
                // twelve of its letters (14) a line, or the values of the list go under the labels.
                bug != null && bugFilled && wordsNeedOwnLine(
                    buttons = listOf(bug.place),
                    buttonStyle = AboutRowValueStyle,
                    wordsMin = 14.scaled * 12,
                    width = rowWidth - 14.dp * iconGrowth - 12.dp,
                    buttonPadding = 0.dp,
                )
            Column {
                AboutRow(label = t(R.string.about_privacy), onClick = { nav.go(Route.Privacy) }) { ForwardChevron() }
                // Opens the project's code in the browser.
                if (code != null) {
                    AboutRow(label = t(R.string.about_code), value = code.place, stacked = stacked, onClick = code.open) {
                        ExternalLinkIcon()
                    }
                }
                // Opens the page for a new report in the browser, with the phone model, the app version and the
                // Android version filled in. Nothing is sent before the person posts it there.
                if (bug != null) {
                    AboutRow(
                        label = t(R.string.about_bug),
                        sub = if (bugFilled) t(R.string.about_bug_why) else null,
                        value = bug.place,
                        stacked = stacked,
                        minHeight = if (bugFilled) 74.dp else 53.dp,
                        onClick = bug.open,
                    ) {
                        ExternalLinkIcon()
                    }
                }
                AboutRow(
                    label = t(R.string.about_licenses),
                    value = licenseCount,
                    stacked = stacked,
                    onClick = { licensesOpen = !licensesOpen },
                    modifier = Modifier.semantics {
                        if (licensesOpen) collapse { licensesOpen = false; true } else expand { licensesOpen = true; true }
                    },
                ) {
                    DownChevron(open = licensesOpen)
                }
                if (licensesOpen) AboutLicenseList(licenses = licenses, rowWidth = rowWidth, onOpen = { nav.go(Route.License(it)) })
            }
        }
    }
}

/**
 * The box that says whether a newer version exists. The app only tells: it never downloads or installs a
 * version itself. "Get it" opens the place this copy of the app came from.
 */
@Composable
private fun AboutUpdateBox(update: AboutUpdate, onCheck: () -> Unit, onGet: () -> Unit) {
    ToneBox(BoxTone.Grey, gap = 14.dp) {
        when (update) {
            is AboutUpdate.Known -> WordsAndButton(
                // Nine letters of the size of the first line (17).
                wordsMin = 17.scaled * 9,
                words = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (update.title != null) Txt(update.title, style = AboutStatusStyle)
                        if (update.checked != null) Txt(update.checked, style = Type.note, color = Pick.colors.sub)
                        if (update.failed) DestinationAlert(t(R.string.about_failed))
                    }
                },
                button = {
                    OutlineButton(
                        text = t(if (update.busy) R.string.about_checking else R.string.about_check),
                        onClick = onCheck,
                        background = Pick.colors.bg,
                        minHeight = 48.dp,
                    )
                },
            )
            is AboutUpdate.Newer -> {
                Column(
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Txt(t(R.string.about_new, "version" to update.version), style = AboutStatusStyle)
                    if (update.note != null) Txt(update.note, style = ts(15, line = 1.5))
                }
                // Opens, in the browser, the place this copy of the app came from (GitHub or F-Droid).
                PrimaryButton(
                    text = t(R.string.about_get, "store" to update.store),
                    onClick = onGet,
                    minHeight = 52.dp,
                    style = ts(16, 600),
                )
                Txt(t(R.string.about_keep), style = Type.note, color = Pick.colors.sub)
            }
        }
    }
}

/**
 * One row of the list: a label, perhaps a line under it and a short value, and a small drawing at the end
 * that says what pressing does (opens a screen, opens outside the app, opens in place).
 *
 * @param stacked the value goes under the label; decided once for all rows of the list
 */
@Composable
private fun AboutRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sub: String? = null,
    value: String? = null,
    stacked: Boolean = false,
    minHeight: Dp = 53.dp,
    end: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .bottomLine(Pick.colors.line)
            .heightIn(min = minHeight)
            // 9 above and below the words, and 1 more below for the line, which takes room in the design.
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(label, style = AboutRowLabelStyle)
            if (sub != null) Txt(sub, style = Type.note, color = Pick.colors.sub)
            if (stacked && value != null) Txt(value, style = AboutRowValueStyle, color = Pick.colors.sub)
        }
        if (!stacked && value != null) Txt(value, style = AboutRowValueStyle, color = Pick.colors.sub)
        end()
    }
}

/**
 * What the app is made of and under which licence, shown when the row above it is opened. Pressing one shows
 * the whole text of its licence: the licences ask that their text comes with the app.
 *
 * @param licenses the list: the four of the design on a stage, in the real app what this build is made of
 * @param rowWidth the width of the list, to decide whether the licences go under the names
 */
@Composable
private fun AboutLicenseList(licenses: List<LicenseEntry>, rowWidth: Dp, onOpen: (Int) -> Unit) {
    val appName = t(R.string.app_name)
    val names = licenses.map { it.name ?: appName }
    // The grey box keeps 14 at each side; the arrow takes 10, and 12 of room before it.
    val stacked = mustStack(
        pairs = licenses.mapIndexed { index, entry -> names[index] to entry.id },
        firstStyle = AboutLicenseNameStyle,
        secondStyle = AboutLicenseIdStyle,
        width = rowWidth - 28.dp - 10.dp * iconGrowth - 12.dp,
    )
    ToneBox(
        tone = BoxTone.Grey,
        modifier = Modifier.padding(vertical = 10.dp),
        corner = 12.dp,
        padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
    ) {
        licenses.forEachIndexed { index, entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = { onOpen(index) })
                    .heightIn(min = 48.dp)
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stacked) {
                    Column(modifier = Modifier.weight(1f)) {
                        Txt(names[index], style = AboutLicenseNameStyle)
                        Txt(entry.id, style = AboutLicenseIdStyle, color = Pick.colors.sub)
                    }
                } else {
                    Txt(names[index], style = AboutLicenseNameStyle, modifier = Modifier.weight(1f))
                    Txt(entry.id, style = AboutLicenseIdStyle, color = Pick.colors.sub)
                }
                ForwardChevron()
            }
        }
    }
}
