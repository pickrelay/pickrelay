package io.github.pickyrelay.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.pickyrelay.BuildConfig
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.LocalNav
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.Needs
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.ThemeChoice
import io.github.pickyrelay.app.givenNow
import io.github.pickyrelay.app.newerVersionNow
import io.github.pickyrelay.app.rememberAllowed
import io.github.pickyrelay.app.settingsNow
import io.github.pickyrelay.permission.Permissions
import io.github.pickyrelay.sms.Texts
import io.github.pickyrelay.ui.permission.rememberPermissionGrantAction
import io.github.pickyrelay.ui.kit.BoxTone
import io.github.pickyrelay.ui.kit.BrandIcon
import io.github.pickyrelay.ui.kit.CheckMark
import io.github.pickyrelay.ui.kit.DownChevron
import io.github.pickyrelay.ui.kit.ForwardChevron
import io.github.pickyrelay.ui.kit.HalfButton
import io.github.pickyrelay.ui.kit.LabelValue
import io.github.pickyrelay.ui.kit.PickScaffold
import io.github.pickyrelay.ui.kit.PickSwitch
import io.github.pickyrelay.ui.kit.Segmented
import io.github.pickyrelay.ui.kit.Tone
import io.github.pickyrelay.ui.kit.ToneBox
import io.github.pickyrelay.ui.kit.TopBar
import io.github.pickyrelay.ui.kit.TwoButtons
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.WordsAndButton
import io.github.pickyrelay.ui.kit.bottomLine
import io.github.pickyrelay.ui.kit.count
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.iconGrowth
import io.github.pickyrelay.ui.kit.mustStack
import io.github.pickyrelay.ui.kit.pressable
import io.github.pickyrelay.ui.kit.scaled
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.Type
import io.github.pickyrelay.ui.theme.ts
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Sample data: how many formats the sample person contributed.
private const val SettingsDonations = 3

/** How many days saved notifications can be kept. One more choice comes after these: forever. */
private val SettingsDayChoices = listOf(1, 7, 30)

/** The languages the app has. Each one is named in its own language. */
private val SettingsLanguages = listOf("ko", "en")

private val SettingsLabelStyle = ts(16, 600)
private val SettingsValueStyle = ts(15)

/**
 * One line of the "access" list.
 *
 * @param bit its place in the saved state of the screen
 * @param needed nothing is read without it, so "off" is written in orange
 */
private class SettingsPerm(val bit: Int, @param:StringRes val name: Int, val needed: Boolean)

/** A line of the "access" list as it is shown: whether it is on, and what a press does. */
private class SettingsPermLine(@param:StringRes val name: Int, val on: Boolean, val needed: Boolean, val onClick: () -> Unit)

/** How long the real app shows a choice that was pressed before it is stored. */
private const val SettingsStoreMillis = 2000L

/** Which of the choices of days [days] is: the last one stands for "forever" (null). */
private fun settingsDayIndex(days: Int?): Int = when (days) {
    null -> SettingsDayChoices.size
    // A number of days no choice has (from a file of another version): the nearest choice that keeps at least as long.
    else -> SettingsDayChoices.indexOfFirst { days <= it }.takeIf { it >= 0 } ?: SettingsDayChoices.lastIndex
}

// The line about texts is there only where texts are read.
private val SettingsPerms = listOfNotNull(
    if (Edition.readsTexts) SettingsPerm(0, R.string.perm_texts, needed = true) else null,
    SettingsPerm(1, R.string.perm_apps, needed = true),
    SettingsPerm(2, R.string.perm_quiet, needed = false),
    SettingsPerm(3, R.string.perm_battery, needed = false),
)

/** The name of a language, written in that language: "한국어", "English". */
private fun settingsOwnName(tag: String): String {
    val locale = Locale.forLanguageTag(tag)
    return settingsCapitalised(locale.getDisplayLanguage(locale), locale)
}

private fun settingsCapitalised(name: String, locale: Locale): String =
    name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

/**
 * Screen 18 — settings. How long saved notifications stay, the theme, the language, the permissions, the ways
 * to the screens behind the settings, and "delete everything and start over".
 * The theme and the language are real choices and change the whole app. In the real app so are the days, the
 * permissions (read from Android, and changed there) and deleting everything; on a stage they are sample state of
 * this screen. Contributions and the recipe list come with later steps: until then the app has no contributions,
 * and the switch of the list changes nothing yet.
 */
@Composable
fun SettingsScreen() {
    val nav = LocalNav.current
    val world = LocalWorld.current
    val live = world.live
    val context = LocalContext.current
    val locale = currentLocale
    val importSettings = rememberImportAction()
    val settings = live?.settingsNow()
    val allowed = rememberAllowed(live)
    val askTexts = rememberPermissionGrantAction(Texts.textPermissions)
    val askQuiet = rememberPermissionGrantAction(Permissions.notifyPermissions)
    var actedDays by rememberSaveable { mutableIntStateOf(1) }
    // The choice just pressed in the real app, shown until it is stored.
    var pressedDays by remember { mutableStateOf<Int?>(null) }
    val storedDays = if (settings == null) 1 else settingsDayIndex(settings.keep.days)
    if (live != null) {
        LaunchedEffect(pressedDays, storedDays) {
            if (pressedDays != null && pressedDays != storedDays) delay(SettingsStoreMillis)
            pressedDays = null
        }
    }
    val days = if (live == null) actedDays else pressedDays ?: storedDays
    var languageOpen by rememberSaveable { mutableStateOf(false) }
    var permsOpen by rememberSaveable { mutableStateOf(false) }
    // One bit for every permission. All of them start turned on.
    var permsOn by rememberSaveable { mutableIntStateOf(0b1111) }
    var actedList by rememberSaveable { mutableStateOf(true) }
    // The real app downloads the recipe list as the settings say (recipe/ListWorker follows the change by itself).
    var pressedList by remember { mutableStateOf<Boolean?>(null) }
    val storedList = settings?.listAuto ?: true
    if (live != null) {
        LaunchedEffect(pressedList, storedList) {
            if (pressedList != null && pressedList != storedList) delay(SettingsStoreMillis)
            pressedList = null
        }
    }
    val autoList = if (live == null) actedList else pressedList ?: storedList
    var asking by rememberSaveable { mutableStateOf(false) }
    // How many formats this person contributed: the list on this phone ("my contributions").
    val donations = if (live == null) SettingsDonations else live.givenNow()?.items?.size ?: 0
    val connected = connectionPlaces(live)

    val permLines: List<SettingsPermLine> = if (live == null) {
        // The real app opens the phone's settings for this permission. Here it switches the sample.
        SettingsPerms.map { perm ->
            SettingsPermLine(perm.name, on = permsOn and (1 shl perm.bit) != 0, needed = perm.needed) { permsOn = permsOn xor (1 shl perm.bit) }
        }
    } else {
        // "Off" is orange only for what the person's choices read (as on home): nobody is pressed to allow
        // what they do not use.
        val needs = settings?.let { Needs.of(it) }
        // Google Play: before a reading permission is turned on for the first time, the box of screen 28 says what is
        // read and where it goes; home leads there too. That screen asks only for what is chosen, so whoever has
        // chosen nothing of the kind is led to where it is chosen.
        val tellFirst: (Boolean?) -> Unit = { chosen -> nav.go(if (chosen == true) Route.Permission else Route.Pick) }
        listOfNotNull(
            if (Edition.readsTexts) {
                SettingsPermLine(R.string.perm_texts, on = allowed.texts, needed = needs?.texts == true) {
                    when {
                        // It is taken away where it was given, on the phone's page for this app.
                        allowed.texts -> Permissions.open(context, Permissions.appDetailsIntent(context))
                        Edition.isPlay && !allowed.seen.textsEverOn -> tellFirst(needs?.texts)
                        // Android's own question.
                        else -> askTexts()
                    }
                }
            } else {
                null
            },
            SettingsPermLine(R.string.perm_apps, on = allowed.apps, needed = needs?.apps == true) {
                if (Edition.isPlay && !allowed.apps && !allowed.seen.appsEverOn) {
                    tellFirst(needs?.apps)
                } else {
                    Permissions.open(context, Permissions.notificationAccessIntent())
                }
            },
            SettingsPermLine(R.string.perm_quiet, on = allowed.quiet, needed = false) {
                if (!allowed.quiet && !Permissions.mayNotify(context)) {
                    askQuiet()
                } else {
                    Permissions.open(context, Permissions.notificationSettingsIntent(context))
                }
            },
            SettingsPermLine(R.string.perm_battery, on = allowed.battery, needed = false) {
                Permissions.open(context, Permissions.batteryIntent(context))
            },
        )
    }

    // "Delete everything" asks once, at the bottom of the screen.
    val confirm: (@Composable ColumnScope.() -> Unit)? = if (asking) {
        {
            Column(
                modifier = Modifier.padding(bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Txt(t(R.string.settings_reset_ask), style = ts(15, 600, 1.5))
                // Only said when something was contributed.
                if (donations > 0) {
                    Txt(count(R.plurals.settings_reset_public, donations), style = Type.note, color = Pick.colors.sub)
                }
            }
            TwoButtons {
                HalfButton(text = t(R.string.common_cancel), onClick = { asking = false })
                HalfButton(
                    text = t(R.string.common_delete_all),
                    // The theme and the language are settings too: the app follows the phone again.
                    onClick = {
                        if (live == null) {
                            nav.restart(Route.Main())
                            world.reset()
                        } else {
                            // Everything is deleted first, so that no screen shows what is about to go.
                            live.scope.launch {
                                live.wipe()
                                nav.restart(Route.Main())
                                world.reset()
                            }
                        }
                    },
                    tone = Tone.Orange,
                )
            }
        }
    } else {
        null
    }

    PickScaffold(
        topBar = { TopBar(onBack = { nav.back() }, backLabel = t(R.string.common_back)) },
        bottomBar = confirm,
        bodyPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 12.dp),
        bodyGap = 18.dp,
    ) {
        Txt(t(R.string.settings_title), style = Type.title, modifier = Modifier.semantics { heading() })

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.settings_days), style = Type.section, modifier = Modifier.semantics { heading() })
            Segmented(
                options = SettingsDayChoices.map { count(R.plurals.settings_days_one, it, "days" to it) } + t(R.string.settings_days_keep),
                selected = days,
                onSelect = { chosen ->
                    if (live == null) {
                        actedDays = chosen
                    } else {
                        pressedDays = chosen
                        val kept = SettingsDayChoices.getOrNull(chosen)
                        live.change { it.copy(keep = it.keep.copy(days = kept)) }
                    }
                },
            )
            val kept = SettingsDayChoices.getOrNull(days)
            val howLong = if (kept == null) t(R.string.common_days_keep) else count(R.plurals.common_days_left, kept, "days" to kept)
            Txt(howLong + " " + t(R.string.common_only_here), style = Type.note, color = Pick.colors.sub)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(t(R.string.settings_theme), style = Type.section, modifier = Modifier.semantics { heading() })
            Segmented(
                options = listOf(t(R.string.settings_theme_phone), t(R.string.settings_theme_light), t(R.string.settings_theme_dark)),
                selected = when (world.theme) {
                    ThemeChoice.System -> 0
                    ThemeChoice.Light -> 1
                    ThemeChoice.Dark -> 2
                },
                onSelect = {
                    world.chooseTheme(
                        when (it) {
                            1 -> ThemeChoice.Light
                            2 -> ThemeChoice.Dark
                            else -> ThemeChoice.System
                        },
                    )
                },
            )
        }

        BoxWithConstraints {
            val chosenLanguage = world.language
            val languageValue = if (chosenLanguage == null) t(R.string.settings_theme_phone) else settingsOwnName(chosenLanguage)
            // "Phone setting (…)" names the language the app gets by following the phone. While it follows the
            // phone, that is the language on screen; after another one was chosen, the phone has to be asked.
            val context = LocalContext.current
            val phoneLanguage = if (chosenLanguage == null) locale else remember(chosenLanguage) { Prefs.phoneLanguage(context) }
            val offCount = permLines.count { !it.on }
            val neededOff = permLines.any { it.needed && !it.on }
            val permsValue = if (offCount == 0) t(R.string.settings_perms_ok) else t(R.string.settings_perms_off, "n" to offCount)
            val mine = t(R.string.common_count, "n" to donations)
            val places = count(R.plurals.settings_connections_n, connected)
            val exportWhy = t(R.string.settings_export_why)
            // Next to the two texts a row keeps 12 of room and its arrow.
            val stacked = mustStack(
                pairs = listOf(
                    t(R.string.settings_language) to languageValue,
                    t(R.string.settings_perms) to permsValue,
                    t(R.string.settings_mine) to mine,
                    t(R.string.settings_connections) to places,
                    t(R.string.settings_export) to exportWhy,
                ),
                firstStyle = SettingsLabelStyle,
                secondStyle = SettingsValueStyle,
                width = maxWidth - 12.dp - 12.dp * iconGrowth,
            )
            Column {
                SettingsRow(
                    label = t(R.string.settings_language),
                    value = languageValue,
                    stacked = stacked,
                    onClick = { languageOpen = !languageOpen },
                    open = languageOpen,
                )
                if (languageOpen) {
                    SettingsFold {
                        SettingsChoice(
                            text = t(
                                R.string.settings_language_phone,
                                "language" to settingsCapitalised(phoneLanguage.getDisplayLanguage(phoneLanguage), phoneLanguage),
                            ),
                            chosen = chosenLanguage == null,
                            onClick = {
                                languageOpen = false
                                world.chooseLanguage(null)
                            },
                        )
                        SettingsLanguages.forEach { tag ->
                            SettingsChoice(
                                text = settingsOwnName(tag),
                                chosen = chosenLanguage == tag,
                                onClick = {
                                    languageOpen = false
                                    world.chooseLanguage(tag)
                                },
                            )
                        }
                    }
                }
                SettingsRow(
                    label = t(R.string.settings_perms),
                    value = permsValue,
                    stacked = stacked,
                    onClick = { permsOpen = !permsOpen },
                    valueStyle = if (neededOff) ts(15, 600) else SettingsValueStyle,
                    valueColor = if (neededOff) Pick.colors.orange else Pick.colors.sub,
                    open = permsOpen,
                )
                if (permsOpen) {
                    SettingsFold {
                        permLines.forEach { perm ->
                            SettingsPermRow(name = t(perm.name), on = perm.on, needed = perm.needed, onClick = perm.onClick)
                        }
                    }
                }
                SettingsRow(label = t(R.string.settings_mine), value = mine, stacked = stacked, onClick = { nav.go(Route.MyDonations) })
                SettingsRow(label = t(R.string.settings_connections), value = places, stacked = stacked, onClick = { nav.go(Route.Connections) })
                SettingsRow(label = t(R.string.settings_export), value = exportWhy, stacked = stacked, onClick = { nav.go(Route.Export) })
                // The real app lets the person choose a file first.
                SettingsRow(label = t(R.string.settings_import), value = null, stacked = stacked, onClick = importSettings)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bottomLine(Pick.colors.line)
                        .defaultMinSize(minHeight = 74.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The note keeps at least ten of its letters a line next to the switch, as on the screen that
                    // picks what to send; with less room (a narrow phone with the largest text) the switch goes under it.
                    WordsAndButton(
                        wordsMin = 14.scaled * 10,
                        modifier = Modifier.weight(1f),
                        // 12 as in the design: the Korean note fills its line to the last dp, and stays on one line
                        // because letters keep their exact widths (see ts()).
                        gap = 12.dp,
                        stackGap = 8.dp,
                        words = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Txt(t(R.string.settings_list), style = SettingsLabelStyle)
                                Txt(
                                    t(if (autoList) R.string.settings_list_on else R.string.settings_list_off),
                                    style = Type.note,
                                    color = Pick.colors.sub,
                                )
                            }
                        },
                    ) {
                        PickSwitch(
                            checked = autoList,
                            onChange = { on ->
                                if (live == null) {
                                    actedList = on
                                } else {
                                    pressedList = on
                                    live.change { it.copy(listAuto = on) }
                                }
                            },
                            label = t(R.string.settings_list),
                            tone = Tone.Ink,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = { asking = true })
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Txt(t(R.string.settings_reset), style = SettingsLabelStyle, color = Pick.colors.orange)
                }
            }
        }

        // The name and the version of the app lead to "about" (screen 50).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = { nav.go(Route.About) })
                .padding(top = 6.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandIcon(44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(t(R.string.app_name), style = SettingsLabelStyle)
                // A newer version takes the place of the version (design §54): told here and on "about", nowhere else.
                val newer = live?.newerVersionNow()
                Txt(
                    if (newer != null) t(R.string.about_new, "version" to newer) else t(R.string.settings_version, "version" to BuildConfig.VERSION_NAME),
                    style = Type.note,
                    color = Pick.colors.sub,
                )
            }
            ForwardChevron()
        }
    }
}

/**
 * A row of the settings list: a name, a value at the end and an arrow, with a divider under it.
 *
 * @param stacked the value goes under the name; decided once for all rows
 * @param open `null` for a row that leads to another screen; otherwise whether the list under the row is open
 */
@Composable
private fun SettingsRow(
    label: String,
    value: String?,
    stacked: Boolean,
    onClick: () -> Unit,
    valueStyle: TextStyle = SettingsValueStyle,
    valueColor: Color = Pick.colors.sub,
    open: Boolean? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .then(
                if (open == null) {
                    Modifier
                } else {
                    Modifier.semantics {
                        if (open) collapse { onClick(); true } else expand { onClick(); true }
                    }
                },
            )
            .bottomLine(Pick.colors.line)
            .defaultMinSize(minHeight = 52.dp)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LabelValue(
            modifier = Modifier.weight(1f),
            stacked = stacked,
            label = { Txt(label, style = SettingsLabelStyle) },
            value = {
                if (value != null) {
                    // At the end of the row; under the name it starts where the name starts.
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (stacked) Alignment.CenterStart else Alignment.CenterEnd) {
                        Txt(value, style = valueStyle, color = valueColor)
                    }
                }
            },
        )
        if (open == null) ForwardChevron() else DownChevron(open = open)
    }
}

/** The list that opens under a row: a grey box with room above and below. */
@Composable
private fun SettingsFold(content: @Composable ColumnScope.() -> Unit) {
    ToneBox(
        tone = BoxTone.Grey,
        modifier = Modifier.padding(vertical = 10.dp),
        corner = 12.dp,
        padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
        content = content,
    )
}

/** One choice of a list where exactly one is chosen: the chosen one is bold and has a tick. */
@Composable
private fun SettingsChoice(text: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .semantics { selected = chosen }
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(text, style = ts(15, if (chosen) 600 else 400), modifier = Modifier.weight(1f))
        if (chosen) CheckMark(Pick.colors.ink)
    }
}

/** A permission and whether it is on. "Turn on" is bold; orange when nothing is read without it. */
@Composable
private fun SettingsPermRow(name: String, on: Boolean, needed: Boolean, onClick: () -> Unit) {
    val spoken = t(if (on) R.string.common_on_label else R.string.common_turn_on_label, "name" to name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken }
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(name, style = ts(15), modifier = Modifier.weight(1f))
        Txt(
            t(if (on) R.string.common_on else R.string.common_turn_on),
            style = ts(15, if (on) 400 else 600),
            color = when {
                on -> Pick.colors.sub
                needed -> Pick.colors.orange
                else -> Pick.colors.ink
            },
        )
    }
}
