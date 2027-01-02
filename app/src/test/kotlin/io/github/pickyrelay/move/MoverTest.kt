package io.github.pickyrelay.move

import android.app.Application
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.give.Given
import io.github.pickyrelay.give.GivenList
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
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.StoreJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant

/**
 * Moving to another phone (screens 20 · 21): what "export settings" puts into the file, and what a phone becomes that
 * uses one. The file a phone writes is held against the example of the contract, which the contract's own test holds
 * against the schema.
 */
@RunWith(RobolectricTestRunner::class)
class MoverTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val box = PlainSecretBox()
    private val made = Instant.parse("2026-12-23T09:12:00Z").toEpochMilli()
    private val day = Instant.parse("2026-12-23T00:00:00Z").toEpochMilli()
    private val maker = SettingsFile.Maker("io.github.pickyrelay", "0.1.0", "direct")
    private val examples = File(RepoFiles.root, "contracts/settings/examples/valid")
    private lateinit var relay: Relay
    private var woken = 0

    @Before
    fun setUp() {
        relay = Relay.forTests(app, box)
    }

    @After
    fun tearDown() = Relay.forgetForTests()

    private fun mover(readsTexts: Boolean = true) = Mover(relay = { relay }, readsTexts = readsTexts, wake = { woken++ }, clock = { made })

    private fun at(hour: Int, minute: Int, second: Int = 0): Long = day + ((hour * 60L + minute) * 60 + second) * 1000

    private val bank = RecipeUse(
        id = BANK, rows = linkedSetOf("nh", "kb"), way = Way.BOTH,
        senders = linkedSetOf("15882100", "15889999", "16449999"),
        apps = linkedSetOf("nh.smart.banking", "com.kbstar.kbbank"),
        declined = setOf(RecipeUse.app("com.nonghyup.nhallonebank")),
    )
    private val chat = RecipeUse(id = CHAT, way = Way.APPS, apps = setOf(KAKAO))
    private val given = Given(
        issue = 128, at = at(8, 40), app = "com.nonghyup.nhallonebank", name = "NH올원뱅크", title = "입금",
        text = "입금 58,214원 ○○○ 잔액 901,337원", secret = "Zm9yLWFuLWV4YW1wbGUtb25seS1ub3QtYS1yZWFsLW9", source = at(8, 31),
    )
    private val givenText = Given(
        issue = 97, at = at(7, 40), app = "15882100", name = "농협은행", title = null,
        text = "농협 입금58,214원 03/27 08:51 614-****-7302-58 ○○○ 잔액901,337원",
        secret = "YW5vdGhlci1tYWRlLXVwLXNlY3JldC1ub3QtcmVhbC0", from = "15882100",
    )

    /** The phone of the contract's example "everything.json". */
    private fun fill() = runBlocking {
        relay.settings.update {
            Settings(
                texts = Reading(Mode.PICKED, picked = setOf("15885000")),
                apps = Reading(Mode.PICKED, picked = setOf(CARD_APP)),
                keep = Keeping(on = true, days = 7),
                destination = Destination(
                    URL, box.wrapString(KEY),
                    listOf(Header("Authorization", box.wrapString("Bearer made-up-token-1")), Header("X-Shop", box.wrapString("12"))),
                ),
                recipes = listOf(bank, chat),
                onlyTitles = mapOf(KAKAO to setOf("가족")),
                // Of the sender chosen by hand only money coming in; of one the bank recipe reads, one-time codes too.
                onlyKinds = mapOf("15885000" to setOf("in"), "15889999" to linkedSetOf("in", "code")),
            )
        }
        relay.given.update { GivenList(listOf(given, givenText)) }
        keep(CARD_APP, at(7, 5), "결제 알림", "12,300원 결제")
        relay.db.addLog(LogRow(at = at(7, 5), via = Intake.VIA_APP, label = CARD_APP, result = LogResult.SENT, attempts = 1, sentAt = at(7, 5, 1), tookMs = 412))
        relay.db.addLog(
            LogRow(
                at = at(8, 2), via = Intake.VIA_TEXT, label = "15889999", result = LogResult.SENT, attempts = 1, sentAt = at(8, 2, 2), tookMs = 388,
                recipe = BANK, details = true,
            ),
        )
        relay.db.addLog(LogRow(at = at(8, 20), via = Intake.VIA_TEXT, label = "15889999", result = LogResult.NOT_SENT, reason = Skip.NOT_KIND.name))
        // What still waits is no history yet.
        relay.db.addLog(LogRow(at = at(9, 0), via = Intake.VIA_APP, label = CARD_APP, result = LogResult.WAITING, eventId = "01JF8M30000000000000100001"))
    }

    private fun keep(app: String, at: Long, title: String?, text: String?) {
        val words = StoreJson.encodeToString(KeptWords.serializer(), KeptWords(title, text))
        relay.db.keep(app, null, at, box.wrapString(words), redacted = false, ongoing = false)
    }

    /** A phone on which nothing was chosen yet. */
    private fun newPhone() = runBlocking {
        relay.settings.update { Settings() }
        relay.given.update { GivenList() }
        relay.status.update { SendStatus() }
        relay.db.wipe()
        woken = 0
    }

    private fun settings(): Settings = runBlocking { relay.settings.read() }

    private fun make(vararg parts: Part, readsTexts: Boolean = true): SettingsFile = runBlocking { mover(readsTexts).make(parts.toSet(), maker) }

    private fun makeAll(readsTexts: Boolean = true): SettingsFile = make(*Part.entries.toTypedArray(), readsTexts = readsTexts)

    private fun use(file: SettingsFile, readsTexts: Boolean = true) = assertTrue(runBlocking { mover(readsTexts).use(file) })

    /** [file] as another phone gets it: written out and read again. */
    private fun moved(file: SettingsFile): SettingsFile {
        val bytes = ByteArrayOutputStream().also { SettingsFiles.write(file, it) }.toByteArray()
        return (SettingsFiles.read { ByteArrayInputStream(bytes) } as SettingsFiles.Read.Ok).file
    }

    private fun example(name: String): SettingsFile = (SettingsFiles.read { File(examples, name).inputStream() } as SettingsFiles.Read.Ok).file

    private fun key(s: Settings = settings()): String? = s.destination?.key?.let { box.unwrapString(it) }

    private fun headers(s: Settings = settings()): List<Pair<String, String?>> = s.destination?.headers.orEmpty().map { it.name to box.unwrapString(it.value) }

    private fun kept(): List<List<Any?>> = relay.db.keptApps().flatMap { a -> relay.db.keptOf(a.app, 100) }
        .map { row -> listOf(row.app, row.at, box.unwrapString(row.box), row.redacted, row.ongoing) }
        .sortedBy { it[1] as Long }

    private fun history(): List<LogRow> = relay.db.wholeLog(listOf(BANK, CHAT, CARD)).map { it.copy(id = 0) }

    // ── writing ──

    @Test
    fun whatThePhoneWritesIsTheExampleOfTheContract() {
        fill()
        val expected = Json.parseToJsonElement(File(examples, "everything.json").readText(Charsets.UTF_8))
        assertEquals(expected, SettingsFiles.json.encodeToJsonElement(SettingsFile.serializer(), makeAll()))
        assertNull(SettingsFiles.problem(makeAll()))
    }

    @Test
    fun onlyWhatIsTickedGoesIntoTheFile() {
        fill()
        val none = make()
        assertEquals(SettingsFile(made = "2026-12-23T09:12:00Z", app = maker, options = SettingsFile.Options(keep = true, keepDays = 7, listAuto = true)), none)

        val choices = make(Part.CHOICES)
        assertNotNull(choices.choices)
        assertNull(choices.recipes)
        assertNull(choices.destination)
        assertNull(choices.secrets)
        assertNull(choices.contributions)
        assertNull(choices.saved)

        // The key goes only with its address.
        assertNull(make(Part.KEY).secrets)
        assertNull(make(Part.KEY).destination)
        val place = make(Part.DESTINATION)
        assertEquals(SettingsFile.Place(URL, signed = true, headers = listOf("Authorization", "X-Shop")), place.destination)
        assertNull(place.secrets)
        assertEquals(KEY, make(Part.DESTINATION, Part.KEY).secrets?.key)

        assertEquals(2, make(Part.CONTRIBUTIONS).contributions?.size)
        assertEquals(1, make(Part.SAVED).saved?.notifications?.size)
        // Without the waiting line.
        assertEquals(3, make(Part.SAVED).saved?.history?.size)
    }

    @Test
    fun whatThePhoneHasDecidesTheRows() {
        val mover = mover()
        val empty = checkNotNull(runBlocking { mover.has() })
        for (part in Part.entries) assertFalse("$part on a new phone", empty.has(part))

        fill()
        val full = checkNotNull(runBlocking { mover.has() })
        for (part in Part.entries) assertTrue("$part", full.has(part))
        assertEquals(URL, full.url)
        assertEquals(2, full.given)

        // An address without a key and without headers has nothing secret.
        runBlocking { relay.settings.update { it.copy(destination = Destination(URL)) } }
        val plain = checkNotNull(runBlocking { mover.has() })
        assertTrue(plain.has(Part.DESTINATION))
        assertFalse(plain.has(Part.KEY))
        assertEquals(SettingsFile.Place(URL), make(Part.DESTINATION, Part.KEY).destination)
        assertNull(make(Part.DESTINATION, Part.KEY).secrets)
    }

    @Test
    fun aSecretThatCanNoLongerBeReadIsLeftOut() {
        fill()
        // As after the phone lost its key store, and as after a file that came without the key.
        runBlocking {
            relay.settings.update {
                it.copy(destination = Destination(URL, Destination.MISSING, listOf(Header("Authorization", box.wrapString("Bearer 1")), Header("X-Shop", Destination.MISSING))))
            }
        }
        val file = make(Part.DESTINATION, Part.KEY)
        assertEquals(SettingsFile.Place(URL, signed = true, headers = listOf("Authorization", "X-Shop")), file.destination)
        assertEquals(SettingsFile.Secrets(key = null, headers = mapOf("Authorization" to "Bearer 1")), file.secrets)
        assertNull(SettingsFiles.problem(file))
        assertTrue(Mover.secretsMissing(file))
    }

    @Test
    fun theEditionWithoutTextsWritesNoSenders() {
        fill()
        val file = makeAll(readsTexts = false)
        assertEquals(SettingsFile.Reading(), file.choices?.texts)
        assertEquals(listOf(CARD_APP), file.choices?.apps?.picked)
        // No text of the history either.
        assertEquals(listOf(SettingsFile.Via.APP), file.saved?.history?.map { it.via })
    }

    // ── using a file ──

    @Test
    fun everythingMovesToAnotherPhone() {
        fill()
        val before = settings()
        val givenBefore = runBlocking { relay.given.read() }
        val keptBefore = kept()
        val historyBefore = history().filter { it.result != LogResult.WAITING }
        val file = moved(makeAll())

        newPhone()
        use(file)

        val after = settings()
        assertEquals(before.copy(destination = null), after.copy(destination = null))
        assertEquals(URL, after.destination?.url)
        assertEquals(KEY, key())
        assertEquals(listOf("Authorization" to "Bearer made-up-token-1", "X-Shop" to "12"), headers())
        assertEquals(givenBefore, runBlocking { relay.given.read() })
        assertEquals(keptBefore, kept())
        assertEquals(historyBefore, history())
        // The new server gets what waits, at once.
        assertEquals(1, woken)
        // And the phone would write the same file again.
        assertEquals(file, moved(makeAll()))
    }

    @Test
    fun theSameFileTwiceAddsNothingTwice() {
        fill()
        val file = moved(makeAll())
        newPhone()
        use(file)
        use(file)
        assertEquals(2, runBlocking { relay.given.read() }.items.size)
        assertEquals(1, kept().size)
        assertEquals(3, history().size)
        // What this phone had is kept next to what the file brings.
        keep(KAKAO, at(10, 0), "가족", "저녁 먹자")
        relay.db.addLog(LogRow(at = at(10, 0), via = Intake.VIA_APP, label = KAKAO, result = LogResult.SENT, attempts = 1))
        runBlocking { relay.given.update { GivenList(listOf(given.copy(issue = 300, at = at(11, 0))) + it.items) } }
        use(file)
        assertEquals(listOf(300, 128, 97), runBlocking { relay.given.read() }.items.map { it.issue })
        assertEquals(2, kept().size)
        assertEquals(4, history().size)
    }

    @Test
    fun withoutTheKeyNothingIsSentUntilItIsEnteredAgain() {
        fill()
        val file = moved(make(Part.CHOICES, Part.RECIPES, Part.DESTINATION))
        assertTrue(Mover.secretsMissing(file))
        newPhone()
        use(file)
        val place = checkNotNull(settings().destination)
        assertEquals(URL, place.url)
        // A key and two values belong here, and none is on this phone: they read as lost.
        assertEquals(Destination.MISSING, place.key)
        assertNull(key())
        assertEquals(listOf("Authorization" to null, "X-Shop" to null), headers())
    }

    @Test
    fun anAddressThatNeverHadAKeyNeedsNone() {
        runBlocking { relay.settings.update { Settings(destination = Destination(URL)) } }
        val file = moved(make(Part.DESTINATION))
        assertFalse(Mover.secretsMissing(file))
        newPhone()
        use(file)
        assertEquals(Destination(URL), settings().destination)
    }

    @Test
    fun whatIsNotInTheFileStaysAsItIs() {
        fill()
        val before = settings()
        // Only the choices by hand, from a phone that reads all texts.
        val file = example("choices-only.json")
        use(file)
        val after = settings()
        assertEquals(Reading(Mode.ALL, skipped = setOf("15662566")), after.texts)
        assertEquals(Reading(Mode.OFF), after.apps)
        assertEquals(Keeping(on = false, days = null), after.keep)
        assertFalse(after.listAuto)
        assertEquals(before.recipes, after.recipes)
        assertEquals(before.destination, after.destination)
        // The chats chosen for the messenger's recipe stay with it.
        assertEquals(before.onlyTitles, after.onlyTitles)
        assertEquals(2, runBlocking { relay.given.read() }.items.size)
        // No other server: nothing to wake the sender for.
        assertEquals(0, woken)
    }

    @Test
    fun theSmallestFileChangesNothing() {
        fill()
        val before = settings()
        use(example("smallest.json"))
        assertEquals(before, settings())
        assertEquals(0, woken)
    }

    @Test
    fun aRecipeReadsNoMoreThanThisPhonesListLetsIt() {
        val file = SettingsFile(
            made = "2026-12-23T09:12:00Z",
            choices = SettingsFile.Chosen(texts = SettingsFile.Reading(SettingsFile.Mode.PICKED), apps = SettingsFile.Reading(SettingsFile.Mode.PICKED)),
            recipes = listOf(
                // Someone wrote a sender and an app into the file that the recipe does not name.
                SettingsFile.Recipe(id = BANK, rows = listOf("kb", "no-such-bank"), senders = listOf("15889999", "01012345678"), apps = listOf("com.kbstar.kbbank", "com.example.other")),
                SettingsFile.Recipe(id = "xx.no.such.recipe", senders = listOf("15889999"), apps = listOf("com.example.other")),
                // The same recipe twice: the first counts.
                SettingsFile.Recipe(id = BANK, rows = null, senders = listOf("15882100")),
            ),
        )
        assertNull(SettingsFiles.problem(file))
        use(file)
        val uses = settings().recipes
        assertEquals(listOf(BANK), uses.map { it.id })
        assertEquals(setOf("kb"), uses[0].rows)
        assertEquals(setOf("15889999"), uses[0].senders)
        assertEquals(setOf("com.kbstar.kbbank"), uses[0].apps)
    }

    @Test
    fun aRecipeOnlyBringsBackWhatItReadsItself() {
        // This phone reads all texts but two senders, and all app notifications but one.
        runBlocking {
            relay.settings.update {
                Settings(texts = Reading(Mode.ALL, skipped = setOf("15889999", "01012345678")), apps = Reading(Mode.ALL, skipped = setOf("com.kbstar.kbbank", "com.example.other")))
            }
        }
        val file = SettingsFile(
            made = "2026-12-23T09:12:00Z",
            recipes = listOf(SettingsFile.Recipe(id = BANK, rows = listOf("kb"), senders = listOf("15889999", "01012345678"), apps = listOf("com.kbstar.kbbank", "com.example.other"))),
        )
        use(file)
        val after = settings()
        // As where a recipe is put in use on the screens, its own sender and app are read again; nothing else is.
        assertEquals(setOf("01012345678"), after.texts.skipped)
        assertEquals(setOf("com.example.other"), after.apps.skipped)
        assertEquals(Mode.ALL, after.texts.mode)
    }

    @Test
    fun theChatsOfAMessengerTravelWithItsRecipe() {
        // The messenger's recipe is in use and no chat was chosen yet: nothing of the app is sent.
        runBlocking { relay.settings.update { Settings(apps = Reading(Mode.PICKED, picked = setOf(CARD_APP)), recipes = listOf(chat), onlyTitles = mapOf(KAKAO to emptySet(), CARD_APP to setOf("결제"))) } }
        val recipes = make(Part.RECIPES)
        assertEquals(mapOf(KAKAO to emptyList<String>()), recipes.onlyTitles)
        // Without the recipe, "nothing yet" stays behind: on another phone it would keep the app back for no reason.
        val choices = make(Part.CHOICES)
        assertEquals(mapOf(CARD_APP to listOf("결제")), choices.onlyTitles)
        assertEquals(mapOf(KAKAO to emptyList(), CARD_APP to listOf("결제")), make(Part.CHOICES, Part.RECIPES).onlyTitles)
        assertNull(make(Part.DESTINATION).onlyTitles)

        // On a phone that sends every notification of the messenger by hand, the recipe still brings its "nothing yet".
        newPhone()
        runBlocking { relay.settings.update { Settings(apps = Reading(Mode.PICKED, picked = setOf(KAKAO))) } }
        use(moved(recipes))
        assertEquals(mapOf(KAKAO to emptySet<String>()), settings().onlyTitles)
        assertEquals(listOf(CHAT), settings().recipes.map { it.id })

        // And choices alone leave the chats of a recipe that stays as they are.
        runBlocking { relay.settings.update { it.copy(onlyTitles = mapOf(KAKAO to setOf("가족"), "com.example.other" to setOf("a"))) } }
        use(moved(choices))
        assertEquals(mapOf(KAKAO to setOf("가족"), CARD_APP to setOf("결제")), settings().onlyTitles)
    }

    @Test
    fun theKindsChosenForASenderTravelWithWhoeverChoseTheSender() {
        fill()
        // 15885000 is chosen by hand; 15889999 is read by the bank recipe.
        assertEquals(mapOf("15885000" to listOf("in")), make(Part.CHOICES).onlyKinds)
        assertEquals(mapOf("15889999" to listOf("in", "code")), make(Part.RECIPES).onlyKinds)
        assertEquals(setOf("15885000", "15889999"), make(Part.CHOICES, Part.RECIPES).onlyKinds?.keys)
        assertNull(make(Part.DESTINATION).onlyKinds)
        // A sender that is read by a recipe and chosen by hand too goes with both.
        runBlocking { relay.settings.update { it.copy(texts = Reading(Mode.PICKED, picked = setOf("15885000", "1588-9999"))) } }
        assertEquals(setOf("15885000", "15889999"), make(Part.CHOICES).onlyKinds?.keys)

        // The edition that reads no texts writes no kinds, and takes none.
        assertNull(makeAll(readsTexts = false).onlyKinds)
        val file = moved(makeAll())
        newPhone()
        use(file, readsTexts = false)
        assertTrue(settings().onlyKinds.isEmpty())
    }

    @Test
    fun theKindsOfTheFileTakeThePlaceOfTheOnesHere() {
        fill()
        val file = moved(makeAll())
        // Here the same senders were cut down otherwise, and one more sender chosen by hand has kinds.
        runBlocking {
            relay.settings.update {
                it.copy(
                    texts = Reading(Mode.PICKED, picked = setOf("15885000", "0212345678")),
                    onlyKinds = mapOf("1588-9999" to setOf("out"), "0212345678" to setOf("other"), "1588-5000" to setOf("code")),
                )
            }
        }
        use(file)
        // The sender that is no longer chosen loses its kinds, and each of the others is named once.
        assertEquals(mapOf("15885000" to setOf("in"), "15889999" to setOf("in", "code")), settings().onlyKinds)

        // Choices alone leave the kinds of a recipe that stays as they are.
        runBlocking { relay.settings.update { it.copy(onlyKinds = mapOf("15889999" to setOf("out"), "15885000" to setOf("code"))) } }
        use(moved(make(Part.CHOICES)).copy(onlyKinds = mapOf("15885000" to listOf("other"))))
        assertEquals(mapOf("15889999" to setOf("out"), "15885000" to setOf("other")), settings().onlyKinds)
    }

    @Test
    fun kindsForASenderNothingReadsHereAreNotKept() {
        // The file names kinds for a sender that neither its choices nor a recipe of this phone's list reads.
        val file = example("everything.json")
        use(file.copy(onlyKinds = file.onlyKinds.orEmpty() + ("19990000" to listOf("code"))))
        assertEquals(setOf("15885000", "15889999"), settings().onlyKinds.keys)
        // Left behind, they would come back unasked the day that sender is chosen.
        assertNull(settings().kindsOf("1999-0000"))
    }

    @Test
    fun aRecipeThatGoesTakesItsNothingYetAlong() {
        runBlocking { relay.settings.update { Settings(apps = Reading(Mode.PICKED), recipes = listOf(chat), onlyTitles = mapOf(KAKAO to emptySet())) } }
        // The file's recipes take the place of the ones here: the messenger's recipe is no longer in use.
        use(SettingsFile(made = "2026-12-23T09:12:00Z", recipes = listOf(SettingsFile.Recipe(id = CARD, way = SettingsFile.Way.APPS, apps = listOf(CARD_APP)))))
        assertEquals(listOf(CARD), settings().recipes.map { it.id })
        assertEquals(emptyMap<String, Set<String>>(), settings().onlyTitles)
    }

    @Test
    fun theEditionWithoutTextsTakesNoSenders() {
        fill()
        val file = moved(makeAll())
        assertEquals(4, Mover.senders(file))
        newPhone()
        use(file, readsTexts = false)
        val after = settings()
        assertEquals(Reading(), after.texts)
        assertEquals(setOf(CARD_APP), after.apps.picked)
        val uses = after.recipes.associateBy { it.id }
        assertEquals(Way.APPS, uses.getValue(BANK).way)
        assertEquals(emptySet<String>(), uses.getValue(BANK).senders)
        assertEquals(setOf("nh.smart.banking", "com.kbstar.kbbank"), uses.getValue(BANK).apps)
        assertEquals(setOf(RecipeUse.app("com.nonghyup.nhallonebank")), uses.getValue(BANK).declined)
        // The lines of texts stay out of the history.
        assertEquals(listOf(Intake.VIA_APP), history().map { it.via })
        // The whole example of the other edition is taken the same way.
        newPhone()
        use(example("from-the-play-edition.json"), readsTexts = false)
        assertEquals(listOf(BANK, CHAT), settings().recipes.map { it.id })
        assertEquals("http://192.168.0.20:8080/hook", settings().destination?.url)
        assertNull(settings().destination?.key)
    }

    @Test
    fun aRecipeReadByTextsOnlyAsksAboutItsAppsInTheEditionWithoutTexts() {
        val file = SettingsFile(
            made = "2026-12-23T09:12:00Z",
            choices = SettingsFile.Chosen(texts = SettingsFile.Reading(SettingsFile.Mode.PICKED), apps = SettingsFile.Reading(SettingsFile.Mode.PICKED)),
            recipes = listOf(SettingsFile.Recipe(id = BANK, rows = listOf("kb"), way = SettingsFile.Way.TEXTS, senders = listOf("15889999", "16449999"))),
        )
        use(file, readsTexts = false)
        val use = settings().recipes.single()
        assertEquals(Way.APPS, use.way)
        // Nothing is read by itself: the person never chose the bank's app.
        assertEquals(emptySet<String>(), use.senders)
        assertEquals(emptySet<String>(), use.apps)
    }

    @Test
    fun whatTheScreenShowsBeforeYesIsWhatThePhoneBecomes() {
        fill()
        val file = moved(makeAll())
        newPhone()
        val book = runBlocking { relay.recipes.read() }
        val shown = Mover.merged(Settings(), file, book, readsTexts = true)
        use(file)
        assertEquals(shown, settings().copy(destination = null))
        assertEquals("hooks.example.com", Mover.hostOf(file))
        assertFalse(Mover.secretsMissing(file))
        // The name a person would be fooled by is not the host.
        val fake = file.copy(destination = SettingsFile.Place("https://hooks.example.com@evil.example/x"), secrets = null)
        assertEquals("evil.example", Mover.hostOf(fake))
    }

    @Test
    fun pausedStaysAsThisPhoneHasIt() {
        fill()
        val file = moved(makeAll())
        newPhone()
        runBlocking { relay.settings.update { it.copy(paused = true) } }
        use(file)
        assertTrue(settings().paused)
    }

    private companion object {
        const val BANK = "kr.bank.transactions"
        const val CARD = "kr.card.payments"
        const val CHAT = "global.messenger.chat"
        const val KAKAO = "com.kakao.talk"
        const val CARD_APP = "com.wooricard.smartapp"
        const val URL = "https://hooks.example.com/pickyrelay"
        const val KEY = "k7Qm 2xLd 9RtA c4Zs"
    }
}
