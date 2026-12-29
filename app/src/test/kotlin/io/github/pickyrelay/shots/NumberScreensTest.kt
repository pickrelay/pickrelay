package io.github.pickyrelay.shots

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pickyrelay.R
import io.github.pickyrelay.app.Edition
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.TextKinds
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.sms.FakeSmsStore
import io.github.pickyrelay.sms.FakeTextProvider
import io.github.pickyrelay.sms.Texts
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "One sender's texts" (14) and the list of senders that leads to it (7), with the real app behind them and a message
 * store this test fills. What is switched is stored at once, and the words of a text are opened only for the sender
 * the person opened. Only the edition that reads texts has these screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi")
class NumberScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val now = System.currentTimeMillis()
    private val hour = 60 * 60 * 1000L
    private val nh = "15882100"
    private val friend = "01012345678"
    private val deposit = "[Web발신]\n농협 입금150,000원\n12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
    private val depositLine = "[Web발신] 농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
    private val withdrawal = "농협 출금35,000원 12/06 19:20 352-****-1234-56 홍길동 잔액-91,000원"
    private val code = "농협 인증번호 [482913] 3분 안에 입력해 주세요"
    private val ad = "(광고) 12월 적금 행사 안내"
    private lateinit var relay: Relay
    private lateinit var world: World

    private val korean: Context by lazy {
        val config = Configuration(compose.activity.resources.configuration).apply { setLocales(LocaleList.forLanguageTags("ko")) }
        compose.activity.createConfigurationContext(config)
    }

    /** The bank recipe in use for NH: it reads the texts of the NH number. */
    private val bank = RecipeUse(id = BANK, rows = linkedSetOf("nh"), way = Way.BOTH, senders = linkedSetOf(nh), apps = linkedSetOf("nh.smart.banking"))
    private val start = Settings(texts = Reading(Mode.PICKED), apps = Reading(Mode.PICKED), recipes = listOf(bank))

    @Before
    fun setUp() {
        val work = androidx.work.Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, work)
        Relay.forgetForTests()
        relay = Relay.forTests(app, PlainSecretBox())
        world = World(Prefs(app), live = Live(app))
        FakeTextProvider.texts.clear()
        FakeTextProvider.bodyReads.clear()
        Robolectric.buildContentProvider(FakeTextProvider::class.java).create("sms")
        Robolectric.buildContentProvider(FakeTextProvider::class.java).create("mms")
        // Seven texts: five from the bank in the last 30 days, one of them written another way; one older; one from a person.
        FakeTextProvider.texts += listOf(
            FakeSmsStore.Sms(1, nh, deposit, now - hour),
            FakeSmsStore.Sms(2, nh, withdrawal, now - 2 * hour),
            FakeSmsStore.Sms(3, nh, "농협 입금20,000원 12/02 08:00 351-****-5678-90 이영희 잔액1,054,500원", now - 3 * hour),
            FakeSmsStore.Sms(4, "1588-2100", code, now - 4 * hour),
            FakeSmsStore.Sms(5, nh, ad, now - 5 * hour),
            FakeSmsStore.Sms(6, friend, "저녁 먹고 들어갈게", now - hour / 2),
            FakeSmsStore.Sms(7, nh, "농협 입금1,000원 11/01 08:00 351-****-5678-90 오래전 잔액1,000원", now - 40 * 24 * hour),
        )
        compose.await { relay.settings.update { start } }
    }

    @After
    fun tearDown() {
        FakeTextProvider.texts.clear()
        FakeTextProvider.bodyReads.clear()
        WorkManagerTestInitHelper.closeWorkDatabase()
        Relay.forgetForTests()
    }

    private fun allowTexts() = shadowOf(app).grantPermissions(*Texts.textPermissions.toTypedArray())

    // ── one sender's texts (14) ──

    @Test
    fun theTextsOfOneSenderAreListedByKindAndOnlyItsWordsAreOpened() {
        allowTexts()
        show(Route.NumberDetail(nh))
        until { shown(word(R.string.one_sender_all)) }
        // The name is the one the recipe gives the number: contacts are never read.
        sees("농협")
        sees(plural(R.plurals.one_sender_sub, 5).replace("{number}", nh))
        // The four kinds of the design, with how many came and the newest of each as its example, on one line.
        sees(word(R.string.money_in))
        sees(word(R.string.money_out))
        sees(word(R.string.common_codes))
        sees(word(R.string.one_sender_other))
        sees(counted(2))
        assertEquals("one withdrawal, one code, one other text", 3, nodes(hasText(counted(1))).size)
        sees(depositLine)
        sees(withdrawal)
        sees(code)
        sees(ad)
        // What the recipe looks for is on, and the screen says whose choice that is.
        sees(word(R.string.one_sender_recipe))
        assertEquals(listOf(true, true, false, false), listOf(R.string.money_in, R.string.money_out, R.string.common_codes, R.string.one_sender_other).map { on(kind(it)) })
        assertFalse(on(word(R.string.one_sender_all)))
        sees(word(R.string.one_sender_from_now))
        // The real app sends what comes from now on: it does not ask about the texts that already came.
        notShown(word(R.string.one_past_too))
        // Nothing was changed by looking.
        assertEquals(start, stored())

        // The words of this sender's texts of the last 30 days were opened, and of no other text.
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), FakeTextProvider.bodyReads.toSet())
    }

    @Test
    fun everySwitchChangesAtOnceWhatIsSent() {
        allowTexts()
        show(Route.NumberDetail(nh))
        until { shown(word(R.string.one_sender_recipe)) }

        // One-time codes are a kind like any other: switched on, they go.
        flip(kind(R.string.common_codes))
        until { stored().kindsOf(nh) == setOf(TextKinds.IN, TextKinds.OUT, TextKinds.CODE) }
        until { on(kind(R.string.common_codes)) }
        // It is no longer only what the recipe chose.
        notShown(word(R.string.one_sender_recipe))
        assertEquals(start.recipes, stored().recipes)

        // Switched off again, the sender is left to its recipe as before.
        flip(kind(R.string.common_codes))
        until { stored() == start }
        until { shown(word(R.string.one_sender_recipe)) }

        // Money in only.
        flip(kind(R.string.money_out))
        until { stored().kindsOf("1588-2100") == setOf(TextKinds.IN) }
        sees(word(R.string.one_sender_from_now))

        // With every kind off the sender is no longer chosen, and the screen says that nothing goes.
        flip(kind(R.string.money_in))
        until { !Chooser.textChosen(stored(), nh) }
        until { shown(word(R.string.one_nothing)) }
        assertTrue(stored().onlyKinds.isEmpty())
        assertFalse(Senders.inList(nh, stored().recipes.single().senders))
    }

    @Test
    fun sendingAllTextsIsSaidAndCanBeTakenBack() {
        allowTexts()
        show(Route.NumberDetail(nh))
        until { shown(word(R.string.one_sender_recipe)) }

        flip(word(R.string.one_sender_all))
        until { Chooser.textByHand(stored(), nh) }
        until { on(word(R.string.one_sender_all)) }
        // Every kind is on now, ads and codes too, and the line under the switch says so.
        sees(word(R.string.one_sender_all_warn))
        assertTrue(listOf(R.string.money_in, R.string.money_out, R.string.common_codes, R.string.one_sender_other).all { on(kind(it)) })
        assertTrue(stored().onlyKinds.isEmpty())

        // Switched off, what was on before is on again: what the recipe looks for.
        flip(word(R.string.one_sender_all))
        until { stored() == start }
        until { shown(word(R.string.one_sender_recipe)) }

        // Turning one kind off while everything goes keeps the others on.
        flip(word(R.string.one_sender_all))
        until { on(word(R.string.one_sender_all)) }
        flip(kind(R.string.one_sender_other))
        until { stored().kindsOf(nh) == setOf(TextKinds.IN, TextKinds.OUT, TextKinds.CODE) }
        until { !on(word(R.string.one_sender_all)) }
        assertEquals(listOf(true, true, true, false), listOf(R.string.money_in, R.string.money_out, R.string.common_codes, R.string.one_sender_other).map { on(kind(it)) })
    }

    @Test
    fun aSenderNoRecipeNamesHasCodesAndTheRest() {
        allowTexts()
        show(Route.NumberDetail(friend))
        until { shown(word(R.string.one_sender_all)) }
        // No name: the number as it came.
        sees(friend)
        sees(plural(R.plurals.one_sender_sub, 1).replace("{number}", friend))
        sees(word(R.string.common_codes))
        sees(word(R.string.one_sender_other))
        notShown(word(R.string.money_in))
        notShown(word(R.string.one_sender_recipe))
        sees("저녁 먹고 들어갈게")
        // Not chosen: nothing of it goes.
        sees(word(R.string.one_nothing))
        assertEquals(start, stored())

        flip(kind(R.string.one_sender_other))
        until { stored().kindsOf(friend) == setOf(TextKinds.OTHER) }
        assertEquals(setOf(friend), stored().texts.picked)
        until { shown(word(R.string.one_sender_from_now)) }
    }

    @Test
    fun withoutTextAccessNoTextIsOpened() {
        show(Route.NumberDetail(nh))
        // Back at the list, which offers to turn text access on.
        until { shown(word(R.string.senders_ask_title)) }
        assertTrue(FakeTextProvider.bodyReads.isEmpty())
        // The sender the recipe reads is listed with its switch, and its line opens nothing. (Its name comes with the
        // recipe list, which is read a moment after the screen opens.)
        until { shown("농협") }
        assertFalse(clickable("농협"))
        assertTrue(on(switchOf("농협")))
    }

    /**
     * Google Play: right before text access is asked, a box says what is read, where it goes, and that it goes on
     * while the app is closed. The other edition has no such rule, and no such box.
     */
    @Test
    fun beforeTextAccessIsAskedTheListSaysWhatIsReadAndWhereItGoes() {
        compose.await { relay.settings.update { Settings(texts = Reading(Mode.PICKED), apps = Reading(Mode.PICKED)) } }
        show(Route.Numbers())
        until { shown(word(R.string.senders_ask_title)) }
        val closing = word(R.string.perm_tell_both_closed).replace("{app_name}", word(R.string.app_name))
        if (!Edition.isPlay) {
            sees(word(R.string.senders_ask_on))
            notShown(word(R.string.perm_tell_texts_only))
            notShown(closing)
            return
        }
        sees(word(R.string.perm_tell_texts_only))
        sees(closing)
        // Nothing is chosen yet, and there is no server: neither is named.
        notShown(word(R.string.perm_tell_texts))
        notShown(word(R.string.common_destination))
        // The button says what pressing it means, as on the permission screen.
        sees(word(R.string.perm_agree))
        notShown(word(R.string.senders_ask_on))

        // What is chosen since is named, and so is the server.
        compose.await { relay.settings.update { it.copy(texts = Reading(Mode.PICKED, picked = setOf(friend)), destination = Destination("https://example.com/hook")) } }
        until { shown(word(R.string.perm_tell_texts)) }
        sees("example.com")

        // All texts: nothing is said to stay behind.
        compose.await { relay.settings.update { it.copy(texts = Reading(Mode.ALL)) } }
        until { shown(word(R.string.perm_tell_all_texts)) }
        notShown(closing)

        // Once it is on there is nothing left to say.
        allowTexts()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        until { !shown(word(R.string.senders_ask_title)) }
        notShown(word(R.string.perm_tell_texts_only))
    }

    // ── the list of senders (7) ──

    @Test
    fun theListSaysWhichKindsGoAndOpensTheSender() {
        allowTexts()
        show(Route.Numbers())
        until { shown("농협") }
        // The sender the recipe sorts has no switch: its line says in blue what goes, and opens its texts.
        sees(word(R.string.senders_some).replace("{groups}", word(R.string.money_in) + ", " + word(R.string.money_out)))
        assertTrue(nodes(hasContentDescription(switchOf("농협"))).isEmpty())
        // Every other sender has a switch for all of its texts.
        until { shown(friend) }
        assertFalse(on(switchOf(friend)))
        // The list itself opens no words.
        assertTrue(FakeTextProvider.bodyReads.isEmpty())

        press("농협")
        until { shown(word(R.string.one_sender_recipe)) }
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), FakeTextProvider.bodyReads.toSet())

        // "Done" leads back to the list.
        flip(kind(R.string.money_out))
        until { stored().kindsOf(nh) == setOf(TextKinds.IN) }
        press(word(R.string.one_done))
        until { shown(word(R.string.senders_title)) }
        until { shown(word(R.string.senders_some).replace("{groups}", word(R.string.money_in))) }
    }

    @Test
    fun aSenderWithASwitchOpensItsTextsWhenItsLineIsPressed() {
        allowTexts()
        show(Route.Numbers())
        until { shown(friend) }
        press(friend)
        until { shown(word(R.string.one_sender_all)) }
        sees("저녁 먹고 들어갈게")
        // The words of that sender were opened, when the person opened it; the bank's were not.
        assertEquals(setOf(6L), FakeTextProvider.bodyReads.toSet())

        // Switched on in the list, a sender sends every text; kinds chosen before are forgotten.
        press(word(R.string.one_done))
        // The list asks the phone again who sent texts lately.
        until { shown(word(R.string.senders_title)) && shown(friend) }
        flip(switchOf(friend))
        until { Chooser.textByHand(stored(), friend) }
        until { on(switchOf(friend)) }
        assertTrue(stored().onlyKinds.isEmpty())
    }

    @Test
    fun aSenderCutDownToKindsHasNoSwitchUntilNothingOfItGoes() {
        allowTexts()
        compose.await { relay.settings.update { it.copy(texts = Reading(Mode.PICKED, picked = setOf(friend)), onlyKinds = mapOf(friend to setOf(TextKinds.CODE))) } }
        show(Route.Numbers())
        until { shown(friend) }
        sees(word(R.string.senders_some).replace("{groups}", word(R.string.common_codes)))
        assertTrue(nodes(hasContentDescription(switchOf(friend))).isEmpty())

        press(friend)
        until { shown(word(R.string.one_sender_all)) }
        flip(kind(R.string.common_codes))
        until { !Chooser.textChosen(stored(), friend) }
        press(word(R.string.one_done))
        // Nothing of it goes: its line has its switch again, switched off.
        until { shown(word(R.string.senders_title)) && nodes(hasContentDescription(switchOf(friend))).isNotEmpty() }
        assertFalse(on(switchOf(friend)))
    }

    // ── helpers ──

    private fun stored(): Settings = compose.await { relay.settings.read() }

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

    private fun counted(n: Int): String = word(R.string.common_count).replace("{n}", n.toString())

    /** What the switch of a kind is called aloud. */
    private fun kind(id: Int): String = switchOf(word(id))

    private fun switchOf(name: String): String = word(R.string.common_send_label).replace("{name}", name)

    private fun nodes(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun shown(text: String): Boolean = nodes(hasText(text)).isNotEmpty()

    /** Every text on the screen, one after the other. */
    private fun texts(): String = nodes(SemanticsMatcher("has text") { it.config.contains(SemanticsProperties.Text) })
        .joinToString("\n") { node -> node.config[SemanticsProperties.Text].joinToString(" ") { it.text } }

    private fun clickable(text: String): Boolean = nodes(hasText(text) and hasClickAction()).isNotEmpty()

    private fun sees(text: String) = assertTrue("“$text” should be on the screen, which shows:\n${texts()}", shown(text))

    private fun notShown(text: String) = assertFalse("“$text” should not be on the screen", shown(text))

    /** Whether the switch called [label] is switched on. */
    private fun on(label: String): Boolean =
        compose.onNode(hasContentDescription(label) and hasClickAction()).fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On

    /** Presses the switch called [label]. */
    private fun flip(label: String) {
        compose.onNode(hasContentDescription(label) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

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
    }
}
