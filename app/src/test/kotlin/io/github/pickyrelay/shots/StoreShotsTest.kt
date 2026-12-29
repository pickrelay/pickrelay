package io.github.pickyrelay.shots

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.LocaleList
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.fake.Samples
import io.github.pickyrelay.notify.AppNameList
import io.github.pickyrelay.permission.AccessLog
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.send.NetNow
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.send.TestSend
import io.github.pickyrelay.send.Webhook
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.StoreJson
import io.github.pickyrelay.ui.kit.BrandIcon
import io.github.pickyrelay.ui.kit.Times
import io.github.pickyrelay.ui.kit.Txt
import io.github.pickyrelay.ui.kit.t
import io.github.pickyrelay.ui.theme.Pick
import io.github.pickyrelay.ui.theme.PickTheme
import io.github.pickyrelay.ui.theme.ts
import java.io.File
import java.util.Random
import java.util.SimpleTimeZone
import java.util.TimeZone
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pictures of the app on its store pages (fastlane/metadata/…/images/phoneScreenshots), in Korean and in English.
 *
 * They are photos of the real app (app/Live) with the recipes of this repository, on a phone that holds one day of
 * a small shop: six alerts about money went to the shop's server, the other 42 alerts of the day stayed on the phone.
 * The Korean page shows a phone of South Korea, the English page a phone of the United States: its apps, its numbers,
 * its dollars, and not one Korean letter or Korean service. No recipe reads the banks there yet, so that phone chose
 * the senders and the apps by hand. The
 * samples of the design are not used here: they show recipes that do not exist yet, and a store page must show what
 * the app does.
 *
 * The size is the one Google Play asks of pictures it may recommend: 1080 × 1920 pixels (9:16), with no
 * transparency. The window is 432 × 768 dp at 2.5 pixels per dp, a little wider than the design (412 dp).
 *
 * The wide picture at the top of a store page (featureGraphic.png, 1024 × 500 pixels) is made here too. It is not a
 * screen of the app: it is the small picture at the top of the first screen, drawn large with the app's own parts.
 *
 * Taken only when the build is told where the store page of this edition is kept: -Ppickyrelay.store=<folder>, which
 * tools/store-shots.sh does for both editions. The pictures go to <folder>/<language>/images/. A picture that is
 * already there and looks the same is left as it is, so that a run that changes nothing leaves no changed file.
 * Without the folder the test does nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w432dp-h768dp-400dpi")
class StoreShotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val server = Destination("https://example.com/hook")
    private val mail = "com.example.mail"
    private val calendar = "com.example.calendar"
    private val weather = "com.example.weather"

    private lateinit var relay: Relay
    private lateinit var world: World
    private lateinit var zoneBefore: TimeZone

    /**
     * What differs between the two pages: the folder of the store page, the country of the phone, the apps and the
     * senders of that country, the names the phone would give the apps, and what the saved notifications say.
     *
     * @param firstRecipe the first recipe the first screen suggests there
     * @param banks the banks ticked in the bank recipe of that country; empty where there is none: then the senders
     *   and the apps about money are chosen by hand, and the picture of the banks is the one of choosing by hand
     * @param money the apps about money; the first two sent something today
     * @param senders the numbers that sent a text about money today, in the order of the first two of [money]
     * @param talk the messenger
     * @param chats the chats of the messenger with a saved notification each and how many are saved; the first is
     *   the one that is sent
     */
    private class Words(
        val folder: String,
        val language: String,
        val simCountry: String,
        val firstRecipe: String,
        val banks: List<String>,
        val money: List<String>,
        val senders: List<String>,
        val talk: String,
        val apps: Map<String, String>,
        val chats: List<Triple<String, String, Int>>,
        val bankAlert: Pair<String, String>,
        val mailAlert: Pair<String, String>,
        val calendarAlert: Pair<String, String>,
        val weatherAlert: Pair<String, String>,
    )

    private val korean = Words(
        folder = "ko-KR",
        language = "ko",
        simCountry = "kr",
        firstRecipe = "은행 거래내역 저장",
        banks = listOf("농협은행", "우리은행"),
        money = listOf("nh.smart.banking", "com.wooribank.smart.npib", "com.nonghyup.nhallonebank"),
        senders = listOf("15882100", "15885000"),
        talk = "com.kakao.talk",
        apps = mapOf(
            "com.kakao.talk" to "카카오톡", "nh.smart.banking" to "NH스마트뱅킹", "com.nonghyup.nhallonebank" to "NH올원뱅크",
            "com.wooribank.smart.npib" to "우리WON뱅킹",
            mail to "메일", calendar to "캘린더", weather to "날씨",
        ),
        chats = listOf(
            Triple("CJ대한통운", "고객님의 상품이 오늘 14~16시에 도착할 예정입니다.", 14),
            Triple("우리 가족", "저녁 먹고 들어갈게", 11),
            Triple("토요 등산 모임", "이번 주는 쉬어 갑니다", 8),
            Triple("엄마", "내일 몇 시에 올 거니?", 5),
        ),
        bankAlert = "입금" to "홍길동 73,000원",
        mailAlert = "새 메일" to "이번 주 소식",
        calendarAlert = "오후 3시" to "거래처 방문",
        weatherAlert = "오늘 날씨" to "맑음, 낮 기온 4도",
    )

    private val english = Words(
        folder = "en-US",
        // With the country, as a phone there is set: numbers are written the way it writes them.
        language = "en-US",
        simCountry = "us",
        firstRecipe = "Messenger notifications",
        banks = emptyList(),
        // The apps and the example number the home page for the United States shows (www/src/countries/us.mjs,
        // recipes/us/example.json). 555-01xx are the numbers kept for made-up ones.
        money = listOf("com.usbank.mobilebanking", "com.venmo", "com.squareup.cash"),
        senders = listOf("12345", "2125550147"),
        talk = "com.whatsapp",
        apps = mapOf(
            "com.whatsapp" to "WhatsApp", "com.usbank.mobilebanking" to "U.S. Bank", "com.venmo" to "Venmo", "com.squareup.cash" to "Cash App",
            mail to "Mail", calendar to "Calendar", weather to "Weather",
        ),
        chats = listOf(
            Triple("Store orders", "Two more boxes of cups by Friday, please", 14),
            Triple("Family", "I’ll be home after dinner", 11),
            Triple("Saturday hiking club", "No hike this week", 8),
            Triple("Mom", "What time will you come tomorrow?", 5),
        ),
        bankAlert = "You received a Zelle® payment" to "Jane Doe sent you \$120.00. Memo: Order 1042",
        mailAlert = "New mail" to "This week’s news",
        calendarAlert = "3 PM" to "Visit a customer",
        weatherAlert = "Today" to "Clear, 39°F",
    )

    @Before
    fun setUp() {
        assumeTrue("store pictures are taken only when asked for (-Ppickyrelay.store=1)", asked)
        // The time of day on the phone is 14:32 whenever this runs, so that the pictures do not change with the hour
        // they are taken at: the app reads the clock itself, so the phone is given a time zone in which it is 14:32 now.
        zoneBefore = TimeZone.getDefault()
        TimeZone.setDefault(zoneWhereItIs(14, 32, System.currentTimeMillis()))

        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        relay = Relay.forTests(app, PlainSecretBox())
        world = World(Prefs(app), live = Live(app, TestSend(Webhook(Webhook.client()), { NetNow.OK })))
        // Everything the app asks for is allowed, as on a phone that has been set up.
        notificationAccess(true)
        if (Edition.readsTexts) {
            shadowOf(app).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.RECEIVE_MMS)
        }
        AccessLog.forget(app)
    }

    @After
    fun tearDown() {
        if (!asked) return
        notificationAccess(false)
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
        TimeZone.setDefault(zoneBefore)
    }

    @Test
    fun korean() = take(korean)

    @Test
    fun english() = take(english)

    @Test
    @Config(qualifiers = GRAPHIC_WINDOW)
    fun koreanGraphic() = graphic(korean)

    @Test
    @Config(qualifiers = GRAPHIC_WINDOW)
    fun englishGraphic() = graphic(english)

    /** Where the pictures of one language are kept: the `images` folder of its store page. */
    private fun images(words: Words): File = File(File(checkNotNull(place), words.folder), "images")

    /**
     * Saves what the window shows. Google Play takes no picture with transparency, so the picture is saved without it.
     *
     * A picture that is already there and looks the same stays as it is. Two runs never draw every pixel alike: the
     * lines of today's drawing on Home stand where the time of day puts them, a hair's breadth elsewhere at every
     * run, and another computer smooths the edges of letters a little differently.
     */
    private fun save(file: File, width: Int, height: Int) {
        compose.waitForIdle()
        val bitmap = photograph(compose.activity)
        assertEquals("the width of ${file.name}", width, bitmap.width)
        assertEquals("the height of ${file.name}", height, bitmap.height)
        bitmap.setHasAlpha(false)
        if (file.isFile && looksTheSame(BitmapFactory.decodeFile(file.path), bitmap)) return
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * Whether two pictures are the same to the eye: no pixel differs by more than a faint shade, and few differ at
     * all. A colour of the design that changed a little changes a whole area, which is more than a few.
     */
    private fun looksTheSame(old: Bitmap?, new: Bitmap): Boolean {
        if (old == null || old.width != new.width || old.height != new.height) return false
        val before = IntArray(new.width * new.height).also { old.getPixels(it, 0, new.width, 0, 0, new.width, new.height) }
        val after = IntArray(before.size).also { new.getPixels(it, 0, new.width, 0, 0, new.width, new.height) }
        var differing = 0
        for (index in before.indices) {
            val a = before[index]
            val b = after[index]
            if (a == b) continue
            for (shift in intArrayOf(16, 8, 0)) {
                if (abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) > FAINT) return false
            }
            differing++
        }
        return differing <= before.size / 100
    }

    /**
     * The seven pictures of the app. The numbers are the order on the store page, which is not the order they are
     * taken in: the page begins with what the app promises (the first screen, then Home after a day), and the
     * screens of setting it up come after.
     */
    private fun take(words: Words) {
        shadowOf(app.getSystemService(TelephonyManager::class.java)).setSimCountryIso(words.simCountry)
        val folder = File(images(words), "phoneScreenshots")
        val taken = mutableSetOf<String>()
        val local = localized(words.language)
        var focus: FocusManager? = null
        var look by mutableStateOf(Look("store", Route.Main(), language = words.language))
        compose.setContent {
            val manager = LocalFocusManager.current
            SideEffect { focus = manager }
            key(look) { Stage(look, world) }
        }

        fun show(route: Route) {
            look = look.copy(route = route)
            compose.waitForIdle()
        }

        fun photo(order: Int, name: String) {
            taken += "$order-$name.png"
            save(File(folder, taken.last()), 1080, 1920)
        }

        // The first screen of a new phone: the recipes of this country.
        show(Route.Main())
        until { shown(words.firstRecipe) }
        photo(1, "first")

        if (words.banks.isNotEmpty()) {
            // The banks of the bank recipe, two of them ticked.
            show(Route.Recipe("kr.bank.transactions"))
            until { clickable(words.banks.first()) }
            words.banks.forEach { press(it) }
            until { clickable(local.getString(R.string.common_next)) }
            photo(5, "choose")
            chosen { money(words, it) }
        } else {
            // Choosing by hand: which senders and which apps.
            chosen { money(words, it) }
            show(Route.Pick)
            until { clickable(local.getString(R.string.common_next)) }
            photo(5, "choose")
        }

        // Where it goes, and what the server gets.
        show(Route.Destination())
        until { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(server.url)
        // The field is left again, so that the mark that blinks where one types is not in the picture.
        compose.runOnUiThread { focus?.clearFocus() }
        photo(6, "server")

        // Home after a day of use.
        fill(words, System.currentTimeMillis())
        show(Route.Home())
        until { shown(local.getString(R.string.home_ok)) }
        photo(2, "home")

        // What was saved on the phone, app by app.
        show(Route.Keep())
        until { shown(words.apps.getValue(words.talk)) }
        photo(3, "saved")

        // One messenger: only the chosen chat is sent.
        show(Route.AppDetail(words.talk))
        until { shown(words.chats.first().first) }
        photo(4, "chats")

        // What was sent and what was not.
        show(Route.Log)
        until { shown(words.apps.getValue(mail)) }
        photo(7, "history")

        // A picture that is no longer taken does not stay on the store page.
        folder.listFiles { file -> file.extension == "png" && file.name !in taken }?.forEach { it.delete() }
    }

    /** The wide picture at the top of a store page. */
    private fun graphic(words: Words) {
        compose.setContent { FeatureGraphic(words.language) }
        save(File(images(words), "featureGraphic.png"), 1024, 500)
    }

    /**
     * Puts one day of a small shop on the phone: alerts about money and one chat of the messenger go to the shop's
     * server, saving is on, and of the 48 alerts that came today six went out. Yesterday is there too.
     */
    private fun fill(words: Words, now: Long) {
        val day = Times.startOfDay(now)
        fun at(hour: Int, minute: Int, daysAgo: Int = 0): Long = day - daysAgo * DAY + hour * HOUR + minute * MINUTE

        chosen { before ->
            val withMoney = money(words, before.copy(destination = server, keep = Keeping(on = true)))
            val withTalk = RecipeChoices.put(withMoney, RecipeUse(id = "global.messenger.chat", way = Way.APPS, apps = setOf(words.talk)), appsOn = true)
            withTalk.copy(onlyTitles = mapOf(words.talk to setOf(words.chats.first().first)))
        }
        compose.await { relay.names.update { AppNameList(words.apps) } }
        compose.await { relay.status.update { SendStatus(lastOkAt = now - 3 * MINUTE - 20_000) } }

        // Six alerts about money went out today. The edition that reads texts got half of them as texts.
        val byRecipe = words.banks.isNotEmpty()
        val recipe = if (byRecipe) "kr.bank.transactions" else null
        val times = listOf(at(8, 41), at(9, 58), at(11, 20), at(12, 47), at(13, 36), at(14, 29))
        val rows = ArrayList<LogRow>()
        times.forEachIndexed { index, time ->
            val byText = Edition.readsTexts && index % 2 == 0
            rows += LogRow(
                at = time, via = if (byText) Intake.VIA_TEXT else Intake.VIA_APP,
                // Where a recipe reads one bank by text and the other by its app; by hand, both senders sent a text.
                label = if (!byText) words.money[index % 2] else if (byRecipe) words.senders[0] else words.senders[index / 2 % 2],
                result = LogResult.SENT, eventId = "S$index", attempts = 1, sentAt = time + 900, tookMs = 640,
                recipe = recipe, details = byRecipe,
            )
        }
        // The other 42 stayed on the phone: chats that were not chosen, and apps that were not chosen.
        val random = Random(20261225)
        repeat(42) { index ->
            // Five of them at night, the others from seven in the morning on.
            val first = if (index % 8 == 7) 10 else 7 * 60 + 5
            val last = if (index % 8 == 7) 6 * 60 + 50 else 14 * 60 + 31
            val time = day + (first + random.nextInt(last - first)) * MINUTE + random.nextInt(60) * 1000L
            rows += when (index % 7) {
                0, 1, 2 -> LogRow(at = time, via = Intake.VIA_APP, label = words.talk, result = LogResult.NOT_SENT, reason = Skip.NOT_KIND.name)
                3, 4 -> LogRow(at = time, via = Intake.VIA_APP, label = mail, result = LogResult.NOT_SENT, reason = Skip.NOT_APP.name)
                5 -> LogRow(at = time, via = Intake.VIA_APP, label = calendar, result = LogResult.NOT_SENT, reason = Skip.NOT_APP.name)
                else -> LogRow(at = time, via = Intake.VIA_APP, label = weather, result = LogResult.NOT_SENT, reason = Skip.NOT_APP.name)
            }
        }
        // Yesterday.
        rows += LogRow(
            at = at(18, 31, daysAgo = 1), via = Intake.VIA_APP, label = words.money[0], result = LogResult.SENT, eventId = "Y1", attempts = 1,
            sentAt = at(18, 31, daysAgo = 1) + 900, tookMs = 700, recipe = recipe, details = byRecipe,
        )
        rows += LogRow(at = at(16, 2, daysAgo = 1), via = Intake.VIA_APP, label = mail, result = LogResult.NOT_SENT, reason = Skip.NOT_APP.name)
        rows += LogRow(
            at = at(9, 15, daysAgo = 1), via = Intake.VIA_APP, label = words.money[1], result = LogResult.SENT, eventId = "Y2", attempts = 1,
            sentAt = at(9, 15, daysAgo = 1) + 900, tookMs = 810, recipe = recipe, details = byRecipe,
        )
        relay.db.addLogs(rows.sortedBy { it.at })

        // What saving kept, newest first within an app.
        var key = 0
        fun keep(pkg: String, words: Pair<String, String>, count: Int, lastMinutesAgo: Int, everyMinutes: Int) {
            repeat(count) { index ->
                val wrapped = relay.box.wrapString(StoreJson.encodeToString(KeptWords.serializer(), KeptWords(words.first, words.second)))
                relay.db.keep(pkg, "k${key++}", now - (lastMinutesAgo + index * everyMinutes) * MINUTE, wrapped, redacted = false, ongoing = false)
            }
        }
        words.chats.forEachIndexed { index, (title, text, count) ->
            keep(words.talk, title to text, count, lastMinutesAgo = if (index == 1) 0 else 40 + index * 25, everyMinutes = 53)
        }
        keep(mail, words.mailAlert, 21, lastMinutesAgo = 12, everyMinutes = 47)
        keep(words.money[0], words.bankAlert, 12, lastMinutesAgo = 56, everyMinutes = 131)
        keep(calendar, words.calendarAlert, 9, lastMinutesAgo = 180, everyMinutes = 190)
        keep(words.money[1], words.bankAlert, 7, lastMinutesAgo = 3, everyMinutes = 215)
        keep(weather, words.weatherAlert, 6, lastMinutesAgo = 26 * 60, everyMinutes = 24 * 60)
        keep(words.money[2], words.bankAlert, 4, lastMinutesAgo = 2 * 24 * 60, everyMinutes = 24 * 60)
    }

    /** The settings with the alerts about money chosen: by the bank recipe of the country, or by hand where it has none. */
    private fun money(words: Words, settings: Settings): Settings =
        if (words.banks.isNotEmpty()) {
            RecipeChoices.put(settings, bankUse("nh", "woori"), textsOn = true, appsOn = true)
        } else {
            settings.copy(
                texts = if (Edition.readsTexts) Reading(Mode.PICKED, picked = words.senders.toSet()) else Reading(),
                apps = Reading(Mode.PICKED, picked = words.money.toSet()),
            )
        }

    /** The bank recipe of this repository with the banks [rows] chosen, read every way this edition can. */
    private fun bankUse(vararg rows: String): RecipeUse = RecipeChoices.choose(
        recipe = RepoFiles.bank.recipe,
        before = null,
        rows = rows.toSet(),
        way = if (Edition.readsTexts) Way.BOTH else Way.APPS,
        details = true,
        original = true,
        once = true,
        readsTexts = Edition.readsTexts,
    )

    private fun chosen(change: (Settings) -> Settings) {
        compose.await { relay.settings.update(change) }
    }

    /** Puts this app on the phone's list of apps that may read notifications, or takes it off. */
    private fun notificationAccess(on: Boolean) {
        io.github.pickyrelay.permission.TestAccess.set(app, on)
        android.provider.Settings.Secure.putString(
            app.contentResolver,
            "enabled_notification_listeners",
            if (on) "${app.packageName}/io.github.pickyrelay.notify.NotificationReader" else "",
        )
    }

    private fun localized(language: String): Context {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(language)) }
        return compose.activity.createConfigurationContext(config)
    }

    private fun shown(text: String): Boolean = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun clickable(text: String): Boolean = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    /** Waits for what the real app does off the screen's thread: the screen follows a moment later. */
    private fun until(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }

    private companion object {
        /** The window of the wide picture: one pixel per dp, so that the window is the picture. */
        const val GRAPHIC_WINDOW = "w1024dp-h500dp-mdpi"

        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR

        /** How much one colour of a pixel may differ, of 255, in two pictures that look the same. */
        const val FAINT = 24

        /** The folder of this edition's store page (fastlane/metadata/…), when the pictures were asked for. */
        val place: String? get() = System.getProperty("pickyrelay.shots.store")?.takeIf { it.isNotEmpty() }

        val asked: Boolean get() = place != null

        /**
         * A time zone in which the clock shows [hour]:[minute] and no seconds at the moment [now]. To the second, so
         * that the pictures of two runs are the same: the lines of today's drawing on Home stand where the time of
         * day puts them.
         */
        fun zoneWhereItIs(hour: Int, minute: Int, now: Long): TimeZone {
            val wanted = hour * HOUR + minute * MINUTE
            val inUtc = Math.floorMod(now, DAY) / 1000 * 1000
            var offset = wanted - inUtc
            if (offset > 12 * HOUR) offset -= DAY
            if (offset < -12 * HOUR) offset += DAY
            val sign = if (offset < 0) "-" else "+"
            val seconds = Math.abs(offset) / 1000
            return SimpleTimeZone(offset.toInt(), "GMT%s%02d:%02d:%02d".format(sign, seconds / 3600, seconds / 60 % 60, seconds % 60))
        }
    }
}

/**
 * The wide picture at the top of a store page: the app's name, and the small picture of the first screen (ui/screens/
 * MainScreen) — grey lines stay, one blue line leaves. It is drawn on a sheet of 368 × 180 dp with the parts of the
 * app and enlarged to the 1024 × 500 pixels that Google Play asks for. The blue line touches the edge as it does in
 * the app; nothing that must be read is near an edge.
 */
@Composable
private fun FeatureGraphic(language: String) {
    val base = LocalContext.current
    val current = LocalConfiguration.current
    val config = remember(language, current) {
        Configuration(current).apply {
            setLocales(LocaleList.forLanguageTags(language))
            fontScale = 1f
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        }
    }
    val context = remember(config) { base.createConfigurationContext(config) }
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides config,
        LocalDensity provides Density(1024f / 368f, 1f),
    ) {
        PickTheme(dark = false) {
            Box(Modifier.fillMaxSize().background(Pick.colors.box).clipToBounds()) {
                Row(
                    modifier = Modifier.padding(start = 28.dp, top = 26.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrandIcon(40.dp)
                    Txt(t(R.string.app_name), style = ts(24, 700, line = 1.25, tracking = -0.01))
                }
                val bar = RoundedCornerShape(9.dp)
                Box(Modifier.offset(28.dp, 84.dp).width(180.dp).height(30.dp).clip(bar).background(Pick.colors.stepOff))
                Box(Modifier.offset(28.dp, 122.dp).width(112.dp).height(30.dp).clip(bar).background(Pick.colors.stepOff))
                Box(Modifier.offset(28.dp, 160.dp).width(160.dp).height(30.dp).clip(bar).background(Pick.colors.stepOff))
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 120.dp)
                        .widthIn(min = 188.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(topStart = 9.dp, bottomStart = 9.dp))
                        .background(Pick.colors.blue)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // The Korean page carries the example of South Korea. The other page is read in many countries, so
                    // this picture, which stands for the whole app, carries the band of a phone of no country.
                    val band = if (language.startsWith("ko")) {
                        t(R.string.main_flow, "sample" to Samples.examples(LocalContext.current).getValue("KR").sample.orEmpty())
                    } else {
                        t(R.string.main_flow_any)
                    }
                    Txt(band, style = ts(14, 600), color = Pick.colors.onFilled, maxLines = 1)
                }
            }
        }
    }
}
