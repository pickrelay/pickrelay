package io.github.pickyrelay.shots

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.LocaleList
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.give.Given
import io.github.pickyrelay.give.GivenList
import io.github.pickyrelay.move.SettingsFile
import io.github.pickyrelay.move.SettingsFiles
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Header
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.StoreJson
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant

/**
 * "Export settings" (20) and "import settings" (21) with the real app behind them: the file is written where the
 * phone's own "save a file" screen says and read from where its "choose a file" screen says, and nothing of a file is
 * used before the person says yes. The phone's two screens are acted out: the test answers in their place. Both
 * editions run it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class MoveScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val box = PlainSecretBox()
    private val examples = File(RepoFiles.root, "contracts/settings/examples/valid")
    private val day = Instant.parse("2026-12-23T00:00:00Z").toEpochMilli()
    private var files = 0
    private lateinit var relay: Relay
    private lateinit var world: World

    private val korean: Context by lazy {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocales(LocaleList.forLanguageTags("ko")) }
        compose.activity.createConfigurationContext(config)
    }

    @Before
    fun setUp() {
        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        Relay.forgetForTests()
        relay = Relay.forTests(app, box)
        world = World(Prefs(app), live = Live(app))
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    private val bank = RecipeUse(
        id = BANK, rows = linkedSetOf("nh", "kb"), way = if (Edition.readsTexts) Way.BOTH else Way.APPS,
        senders = if (Edition.readsTexts) linkedSetOf("15882100", "15889999", "16449999") else emptySet(),
        apps = linkedSetOf("nh.smart.banking", "com.kbstar.kbbank"),
    )
    private val chat = RecipeUse(id = CHAT, way = Way.APPS, apps = setOf(KAKAO))

    /** A phone in use, as this edition would have it. */
    private fun fill() = compose.await {
        relay.settings.update {
            Settings(
                texts = if (Edition.readsTexts) Reading(Mode.PICKED, picked = setOf("15885000")) else Reading(),
                apps = Reading(Mode.PICKED, picked = setOf(CARD_APP)),
                keep = Keeping(on = true, days = 7),
                destination = Destination(URL, box.wrapString(KEY), listOf(Header("X-Shop", box.wrapString("12")))),
                recipes = listOf(bank, chat),
                onlyTitles = mapOf(KAKAO to setOf("가족")),
            )
        }
        relay.given.update {
            GivenList(listOf(Given(issue = 128, at = day, app = "com.nonghyup.nhallonebank", name = "NH올원뱅크", text = "입금 58,214원", secret = "Zm9yLWFuLWV4YW1wbGUtb25seS1ub3QtYS1yZWFsLW9")))
        }
        val words = StoreJson.encodeToString(KeptWords.serializer(), KeptWords("결제 알림", "12,300원 결제"))
        relay.db.keep(CARD_APP, null, day, box.wrapString(words), redacted = false, ongoing = false)
        relay.db.addLog(LogRow(at = day, via = Intake.VIA_APP, label = CARD_APP, result = LogResult.SENT, attempts = 1, sentAt = day + 1000, tookMs = 400))
    }

    private fun settings(): Settings = compose.await { relay.settings.read() }

    // ── export ──

    @Test
    fun theRowsAreWhatThisPhoneHas() {
        fill()
        show(Route.Export)
        until { shown(word(R.string.export_choices)) }
        sees(word(R.string.export_title))
        // Chosen by hand and by the recipes, each once.
        sees(if (Edition.readsTexts) plural(R.plurals.common_senders, 4) + ", " + plural(R.plurals.common_apps, 4) else plural(R.plurals.common_apps, 4))
        sees(word(R.string.common_recipe))
        assertTrue(anyWith(word(R.string.home_recipes).substringAfter("{name}").replace("{n}", "1")))
        sees(word(R.string.common_destination))
        sees("hooks.example.com")
        sees(word(R.string.common_secret_key))
        sees(word(R.string.export_key_in))
        sees(word(R.string.settings_mine))
        sees(word(R.string.common_count).replace("{n}", "1"))
        sees(word(R.string.export_saved))
        sees(word(R.string.export_saved_why))
        clickableNow(word(R.string.export_save))
    }

    @Test
    fun aPhoneWithoutSomethingHasNoRowForIt() {
        compose.await { relay.settings.update { Settings(apps = Reading(Mode.ALL), destination = Destination(URL)) } }
        show(Route.Export)
        until { shown(word(R.string.export_choices)) }
        // Every notification, and (in the edition that reads them) no text.
        sees(word(R.string.common_notifications) + " · " + word(R.string.common_all))
        sees("hooks.example.com")
        // No recipe, no key, no contribution, nothing kept: no rows for them (design §27).
        notShown(word(R.string.common_recipe))
        notShown(word(R.string.common_secret_key))
        notShown(word(R.string.settings_mine))
        notShown(word(R.string.export_saved))
    }

    @Test
    fun aNewPhoneHasNothingToPutIn() {
        show(Route.Export)
        until { shown(word(R.string.export_title)) }
        compose.waitForIdle()
        notShown(word(R.string.export_choices))
        notShown(word(R.string.common_destination))
        sees(word(R.string.export_need))
        assertFalse(enabled(word(R.string.export_need)))
    }

    @Test
    fun theFileIsWrittenWhereThePersonSays() {
        fill()
        show(Route.Export)
        until { clickable(word(R.string.export_save)) }
        press(word(R.string.export_save))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, asked.intent.action)
        assertEquals("application/json", asked.intent.type)
        val name = checkNotNull(asked.intent.getStringExtra(Intent.EXTRA_TITLE))
        assertTrue(name, Regex("[A-Za-z0-9]+-settings-[0-9]{4}-[0-9]{2}-[0-9]{2}\\.json").matches(name))
        // Nothing is written before the person chose a place.
        notShown(word(R.string.export_done))

        val out = ByteArrayOutputStream()
        val uri = Uri.parse("content://files.example/settings.json")
        shadowOf(app.contentResolver).registerOutputStream(uri, out)
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(uri))
        until { shown(word(R.string.export_done)) }
        sees(word(R.string.export_done_next))
        clickableNow(word(R.string.common_done))

        val file = (SettingsFiles.read { ByteArrayInputStream(out.toByteArray()) } as SettingsFiles.Read.Ok).file
        assertEquals(app.packageName, file.app?.id)
        assertEquals(if (Edition.isPlay) "play" else "direct", file.app?.edition)
        assertEquals(URL, file.destination?.url)
        assertEquals(KEY, file.secrets?.key)
        assertEquals(mapOf("X-Shop" to "12"), file.secrets?.headers)
        assertEquals(listOf(BANK, CHAT), file.recipes?.map { it.id })
        assertEquals(if (Edition.readsTexts) listOf("15885000") else emptyList(), file.choices?.texts?.picked)
        assertEquals(mapOf(KAKAO to listOf("가족")), file.onlyTitles)
        assertEquals(1, file.contributions?.size)
        // Kept notifications and the history are not settings: they go only when ticked.
        assertNull(file.saved)
    }

    @Test
    fun onlyWhatIsTickedIsWritten() {
        fill()
        show(Route.Export)
        until { clickable(word(R.string.export_save)) }
        // Without the key: the row says what that means, and the address stays.
        press(word(R.string.common_secret_key))
        sees(word(R.string.export_key_out))
        notShown(word(R.string.export_key_in))
        press(word(R.string.export_saved))
        press(word(R.string.settings_mine))
        val file = save()
        assertEquals(URL, file.destination?.url)
        assertTrue(file.destination?.signed == true)
        assertNull(file.secrets)
        assertNull(file.contributions)
        assertEquals(1, file.saved?.notifications?.size)
        assertEquals(1, file.saved?.history?.size)

        // A change after saving: the file no longer holds what is ticked, so it can be saved again.
        press(word(R.string.common_destination))
        notShown(word(R.string.export_done))
        val without = save()
        assertNull(without.destination)
        assertNull(without.secrets)
        // The key brings its address along.
        press(word(R.string.common_secret_key))
        sees(word(R.string.export_key_in))
        val with = save()
        assertEquals(URL, with.destination?.url)
        assertEquals(KEY, with.secrets?.key)
    }

    @Test
    fun withNothingTickedThereIsNothingToSave() {
        compose.await { relay.settings.update { Settings(apps = Reading(Mode.ALL)) } }
        show(Route.Export)
        until { clickable(word(R.string.export_save)) }
        press(word(R.string.export_choices))
        sees(word(R.string.export_need))
        assertFalse(enabled(word(R.string.export_need)))
        notShown(word(R.string.export_save))
    }

    @Test
    fun noPlaceChosenWritesNothing() {
        fill()
        show(Route.Export)
        until { clickable(word(R.string.export_save)) }
        press(word(R.string.export_save))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        notShown(word(R.string.export_done))
        // Closing the phone's screen is no failure.
        notShown(word(R.string.export_failed))
        clickableNow(word(R.string.export_save))
    }

    @Test
    fun aFileThatCouldNotBeWrittenIsNotCalledSaved() {
        fill()
        show(Route.Export)
        until { clickable(word(R.string.export_save)) }
        press(word(R.string.export_save))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        val uri = Uri.parse("content://files.example/full.json")
        val full = object : OutputStream() {
            override fun write(b: Int) = throw IOException("no space left")
        }
        shadowOf(app.contentResolver).registerOutputStream(uri, full)
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(uri))
        // The screen says so: without a word the person would take the file for saved.
        until { shown(word(R.string.export_failed)) }
        notShown(word(R.string.export_done))
        // It can be tried again.
        clickableNow(word(R.string.export_save))

        // Trying again takes the line away, and a file that is written is called saved.
        press(word(R.string.export_save))
        notShown(word(R.string.export_failed))
        val again = shadowOf(compose.activity).nextStartedActivityForResult
        val out = ByteArrayOutputStream()
        val place = Uri.parse("content://files.example/settings.json")
        shadowOf(app.contentResolver).registerOutputStream(place, out)
        shadowOf(compose.activity).receiveResult(again.intent, Activity.RESULT_OK, Intent().setData(place))
        until { shown(word(R.string.export_done)) }
        notShown(word(R.string.export_failed))
        assertTrue(SettingsFiles.read { ByteArrayInputStream(out.toByteArray()) } is SettingsFiles.Read.Ok)
    }

    @Test
    fun changingWhatGoesInTakesTheFailureAway() {
        fill()
        show(Route.Export)
        until { clickable(word(R.string.export_save)) }
        press(word(R.string.export_save))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        val uri = Uri.parse("content://files.example/full.json")
        shadowOf(app.contentResolver).registerOutputStream(uri, object : OutputStream() {
            override fun write(b: Int) = throw IOException("no space left")
        })
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(uri))
        until { shown(word(R.string.export_failed)) }
        // What the line was about is no longer what would be written.
        press(word(R.string.export_saved))
        notShown(word(R.string.export_failed))
        clickableNow(word(R.string.export_save))
    }

    // ── import ──

    @Test
    fun aChosenFileIsShownAndUsedOnlyAfterYes() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        choose(word(R.string.main_import), File(examples, "everything.json").readBytes())
        until { shown(word(R.string.import_title)) }

        // The address is the largest thing on the screen, as the phone would connect to it.
        sees(word(R.string.import_dest))
        sees("hooks.example.com")
        sees("https://hooks.example.com/pickyrelay")
        // On a new phone nothing is replaced.
        assertFalse(anyWith(word(R.string.import_replace)))
        assertTrue(anyWith(Regex("[0-9]+월 23일").find(texts())?.value ?: "no date on the screen"))
        if (Edition.readsTexts) {
            sees(word(R.string.common_texts))
            sees(plural(R.plurals.common_senders, 4))
            assertFalse(anyWith("문자를 읽지 않아서"))
        } else {
            notShown(word(R.string.common_texts))
            sees(plural(R.plurals.import_no_texts_play, 4))
        }
        sees(word(R.string.common_notifications))
        sees(plural(R.plurals.common_apps, 4))
        sees(word(R.string.common_recipe))
        sees(word(R.string.common_secret_key))
        sees(word(R.string.key_state).replace("{key}", "c4Zs"))
        sees(word(R.string.settings_mine))
        sees(word(R.string.common_count).replace("{n}", "1"))
        sees(word(R.string.export_saved))
        sees(word(R.string.common_count).replace("{n}", if (Edition.readsTexts) "4" else "2"))
        sees(word(R.string.import_warn))

        // Nothing of the file is in use yet.
        assertEquals(Settings(), settings())
        assertEquals(0, compose.await { relay.given.read() }.items.size)

        press(word(R.string.import_yes))
        until { settings().destination != null }
        until { shown(word(R.string.perm_apps)) }
        val now = settings()
        assertEquals("https://hooks.example.com/pickyrelay", now.destination?.url)
        assertEquals(KEY, now.destination?.key?.let { box.unwrapString(it) })
        assertEquals(listOf(BANK, CHAT), now.recipes.map { it.id })
        assertEquals(if (Edition.readsTexts) setOf("15885000") else emptySet(), now.texts.picked)
        assertEquals(if (Edition.readsTexts) Mode.PICKED else Mode.OFF, now.texts.mode)
        assertEquals(mapOf(KAKAO to setOf("가족")), now.onlyTitles)
        assertEquals(1, compose.await { relay.given.read() }.items.size)
        assertEquals(1, relay.db.keptCount())
        // The key does not stay in memory once it is stored.
        assertNull(world.live?.memory?.values?.filterIsInstance<androidx.compose.runtime.State<*>>()?.firstNotNullOfOrNull { it.value })
    }

    @Test
    fun notUsingItChangesNothing() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        choose(word(R.string.main_import), File(examples, "everything.json").readBytes())
        until { clickable(word(R.string.import_no)) }
        press(word(R.string.import_no))
        until { clickable(word(R.string.main_import)) }
        assertEquals(Settings(), settings())
        // And the file is forgotten: the screen opened again has none.
        show(Route.Import)
        until { shown(word(R.string.import_wrong_fix)) }
        notShown(word(R.string.import_title))
        notShown("hooks.example.com")
    }

    @Test
    fun closingTheFileChooserChangesNothing() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        press(word(R.string.main_import))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, asked.intent.action)
        assertEquals("*/*", asked.intent.type)
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        clickableNow(word(R.string.main_import))
        notShown(word(R.string.import_title))
    }

    @Test
    fun onAPhoneInUseTheScreenSaysThatTheSettingsAreReplaced() {
        fill()
        val before = settings()
        show(Route.Settings)
        until { clickable(word(R.string.settings_import)) }
        choose(word(R.string.settings_import), File(examples, "choices-only.json").readBytes())
        until { shown(word(R.string.import_title)) }
        assertTrue(anyWith(word(R.string.import_replace)))
        // A file made without the address: there is none to know.
        sees(word(R.string.import_no_dest))
        notShown(word(R.string.import_dest))
        notShown(word(R.string.import_yes))
        // What this phone would read then: the file's choices, next to the recipes that stay.
        if (Edition.readsTexts) sees(word(R.string.common_all))
        sees(word(R.string.common_off))
        assertEquals(before, settings())

        press(word(R.string.common_next))
        until { settings().apps.mode == Mode.OFF }
        val now = settings()
        assertEquals(before.recipes, now.recipes)
        // The server of this phone stays: the file has none.
        assertEquals(before.destination, now.destination)
        assertEquals(if (Edition.readsTexts) Reading(Mode.ALL, skipped = setOf("15662566")) else Reading(), now.texts)
        // On to what the phone must allow; the screen that asked is behind, and back leads to the settings.
        until { !shown(word(R.string.import_title)) && shown(word(R.string.perm_battery)) }
    }

    @Test
    fun aFileWithoutTheKeyLeadsToWhereItIsEntered() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        choose(word(R.string.main_import), File(examples, "without-the-key.json").readBytes())
        until { shown(word(R.string.import_title)) }
        sees("hooks.example.com")
        sees(word(R.string.common_secret_key))
        sees(word(R.string.import_key))
        press(word(R.string.import_yes))
        until { settings().destination != null }
        // "Send to", with the part for the key open: nothing goes out before it is entered.
        until { shown(word(R.string.key_need)) }
        assertEquals(Destination.MISSING, settings().destination?.key)
        assertNull(settings().destination?.key?.let { box.unwrapString(it) })
    }

    @Test
    fun aFileWithoutAnAddressOnANewPhoneLeadsToWhereItIsEntered() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        choose(word(R.string.main_import), File(examples, "choices-only.json").readBytes())
        until { shown(word(R.string.import_no_dest)) }
        press(word(R.string.common_next))
        until { shown(word(R.string.dest_title)) }
        assertNull(settings().destination)
        assertEquals(if (Edition.readsTexts) Mode.ALL else Mode.OFF, settings().texts.mode)
    }

    @Test
    fun aFileThatIsNoSettingsFileIsNotUsed() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        choose(word(R.string.main_import), File(RepoFiles.root, "recipes/list.json").readBytes())
        until { shown(word(R.string.import_wrong)) }
        sees(word(R.string.import_wrong_fix))
        notShown(word(R.string.import_title))
        notShown(word(R.string.import_yes))
        assertEquals(Settings(), settings())

        // Another file can be chosen right there.
        choose(word(R.string.settings_import), """{"type":"settings.v2","made":"2031-01-01T00:00:00Z"}""".toByteArray())
        until { shown(word(R.string.import_newer)) }
        notShown(word(R.string.import_wrong))
        notShown(word(R.string.import_yes))

        choose(word(R.string.settings_import), File(examples, "from-the-play-edition.json").readBytes())
        until { shown(word(R.string.import_title)) }
        sees("192.168.0.20")
        sees("http://192.168.0.20:8080/hook")
        // An address without a key needs none.
        notShown(word(R.string.common_secret_key))
        assertEquals(Settings(), settings())
    }

    @Test
    fun aFileThatCannotBeOpenedIsNotUsed() {
        show(Route.Main())
        until { clickable(word(R.string.main_import)) }
        press(word(R.string.main_import))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        val uri = Uri.parse("content://files.example/gone.json")
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { throw SecurityException("no longer allowed") }
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(uri))
        until { shown(word(R.string.import_wrong)) }
        assertEquals(Settings(), settings())
    }

    // ── helpers ──

    /** Presses [button], and answers the phone's "choose a file" screen with a file that holds [bytes]. */
    private fun choose(button: String, bytes: ByteArray) {
        press(button)
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        assertNotNull("“$button” should open the phone's screen for choosing a file", asked)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, asked.intent.action)
        assertEquals("*/*", asked.intent.type)
        val uri = Uri.parse("content://files.example/chosen-${files++}.json")
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(uri))
    }

    /** Presses "save as a file", answers the phone's "save a file" screen, and reads what was written. */
    private fun save(): SettingsFile {
        until { clickable(word(R.string.export_save)) }
        press(word(R.string.export_save))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        val out = ByteArrayOutputStream()
        val uri = Uri.parse("content://files.example/saved-${files++}.json")
        shadowOf(app.contentResolver).registerOutputStream(uri, out)
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(uri))
        until { shown(word(R.string.export_done)) }
        return (SettingsFiles.read { ByteArrayInputStream(out.toByteArray()) } as SettingsFiles.Read.Ok).file
    }

    /** Which screen is shown, and the how-manieth it is: the same screen shown again starts anew. */
    private var showing by mutableStateOf<Pair<Int, Route>?>(null)

    private fun show(route: Route) {
        val first = showing == null
        showing = (showing?.first ?: 0) + 1 to route
        if (first) compose.setContent { showing?.let { (turn, now) -> key(turn) { Stage(Look("live", now), world) } } }
        compose.waitForIdle()
    }

    private fun word(id: Int): String = korean.getString(id)

    private fun plural(id: Int, n: Int): String = korean.resources.getQuantityString(id, n).replace("{n}", n.toString())

    private fun nodes(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun shown(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    /** Whether any text on the screen holds [part]. */
    private fun anyWith(part: String): Boolean = nodes(hasText(part, substring = true)).isNotEmpty()

    /** Every text on the screen, one after the other. */
    private fun texts(): String = nodes(SemanticsMatcher("has text") { it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) })
        .joinToString("\n") { node -> node.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString(" ") { it.text } }

    private fun clickable(text: String): Boolean = nodes(hasText(text) and hasClickAction()).isNotEmpty()

    /** Whether [text] is on a button that can be pressed now. */
    private fun enabled(text: String): Boolean = nodes(hasText(text) and hasClickAction() and isEnabled()).isNotEmpty()

    private fun clickableNow(text: String) = assertTrue("“$text” should be there to press", clickable(text))

    private fun sees(text: String) = assertTrue("“$text” should be on the screen, which shows:\n${texts()}", shown(text))

    private fun notShown(text: String) = assertFalse("“$text” should not be on the screen", shown(text))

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
        const val BANK = "kr.bank.transactions"
        const val CHAT = "global.messenger.chat"
        const val KAKAO = "com.kakao.talk"
        const val CARD_APP = "com.wooricard.smartapp"
        const val URL = "https://hooks.example.com/pickyrelay"
        const val KEY = "k7Qm 2xLd 9RtA c4Zs"
    }
}
