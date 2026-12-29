package io.github.pickyrelay.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.pickyrelay.R
import io.github.pickyrelay.app.LocalWorld
import io.github.pickyrelay.app.bookNow
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.recipe.CountryExample
import io.github.pickyrelay.recipe.ExampleAlert
import io.github.pickyrelay.send.TestAlert
import io.github.pickyrelay.ui.kit.currentLocale
import io.github.pickyrelay.ui.kit.t

/*
 * The examples the screens show before the app has read anything: the band of the first screen, the preview "what
 * will be sent" with the test that sends it, and the hint of the field where a sender is typed. They follow the
 * country of the phone and come with the recipe list (contracts/list.md §2-3), so a country is added without a new
 * version of the app. A phone of a country without one is shown the app's own example of no country, in the language
 * of the screens: it must never see the example of another country. The one exception is [exampleCountry].
 */

/** The country whose example the screens of the design show: the design was drawn for it. */
internal const val StageCountry = "KR"

/**
 * The country whose example the screens show on a phone of the country [home] whose app is in [language].
 *
 * It is the phone's own, but for one: the example of South Korea is written in Korean (a bank's text, a name, won),
 * and screens in another language must show nothing Korean. They are given the example of the United States, with
 * its dollars and its numbers. What the phone can really do does not change with it: the recipes of South Korea are
 * still the ones that are suggested first there.
 */
internal fun exampleCountry(home: String, language: String): String =
    if (home == SOUTH_KOREA && language != KOREAN) UNITED_STATES else home

private const val SOUTH_KOREA = "KR"
private const val KOREAN = "ko"
private const val UNITED_STATES = "US"

/**
 * The example of this phone's country ([exampleCountry]), or null when the recipe list has none for it.
 *
 * @param stageCountry on a stage (the gallery, the pictures and the tests of the screens), where there is no phone to
 *   ask: the country whose example of the list built into the app is shown
 */
@Composable
internal fun exampleNow(stageCountry: String = StageCountry): CountryExample? {
    val live = LocalWorld.current.live
    val context = LocalContext.current.applicationContext
    val language = currentLocale.language
    if (live == null) return remember(context, stageCountry, language) { Samples.examples(context)[exampleCountry(stageCountry, language)] }
    val book = live.bookNow()
    val home = rememberHomeCountry()
    return book?.examples?.get(exampleCountry(home.code, language))
}

/**
 * The made-up alert of the "send to" screen: its preview shows [alert] and its test sends [alert], so the two can
 * never be two alerts.
 *
 * @param by where it comes from, as the preview names it when the alert is shown as it arrives: the app's name, or
 *   the sender of a text
 * @param sorted the alert as a recipe of the country sorts it; then the preview shows that, above the alert
 * @param ofCountry it is the example of the phone's country; else the app's own, of no country
 */
internal class ShownAlert(val alert: TestAlert, val by: String, val sorted: ExampleAlert.Sorted?, val ofCountry: Boolean) {
    /** The title of a notification; a text has none. */
    val title: String? get() = (alert as? TestAlert.App)?.title
}

/** The alert the "send to" screen shows and sends on this phone. */
@Composable
internal fun shownAlert(): ShownAlert {
    val example = exampleNow()?.alert
    val pkg = LocalContext.current.packageName
    val ownName = t(R.string.app_name)
    val ownTitle = t(R.string.test_alert_title)
    val ownText = t(R.string.test_alert_text)
    return remember(example, pkg, ownName, ownTitle, ownText) {
        when (example) {
            is ExampleAlert.Text -> ShownAlert(TestAlert.Text(example.from, example.text), example.from, example.sorted, ofCountry = true)
            is ExampleAlert.App ->
                ShownAlert(TestAlert.App(example.app, example.title, example.text), example.label, example.sorted, ofCountry = true)
            // No example for this country: a notification of this very app that says what it is, in the person's language.
            null -> ShownAlert(TestAlert.App(pkg, ownTitle, ownText), ownName, sorted = null, ofCountry = false)
        }
    }
}
