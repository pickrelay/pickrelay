package io.github.pickyrelay.recipe

import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Way
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** A recipe is a shortcut that fills the chosen lists, and it never reads more by itself (docs/구상.md §13-1, §4-1). */
class RecipeChoicesTest {
    private val bank = RepoFiles.bank.recipe
    private val server = Destination("https://example.com/hook")
    private val day = LocalDate.parse("2026-12-22")

    private fun book(vararg recipes: LoadedRecipe) = Book(1, day, recipes.toList())

    private fun choose(rows: Set<String>?, way: Way = Way.BOTH, before: RecipeUse? = null, recipe: Recipe = bank, readsTexts: Boolean = true) =
        RecipeChoices.choose(recipe, before, rows, way, details = true, original = true, once = true, readsTexts = readsTexts)

    /** The bank recipe as a newer list could carry it: [change] rewrites its senders and its apps. */
    private fun newer(change: (sms: List<JsonObject>, push: List<JsonObject>) -> Pair<List<JsonObject>, List<JsonObject>>): LoadedRecipe {
        val json = RepoFiles.bankJson
        val sources = json.getValue("sources").jsonObject
        val (sms, push) = change(sources.getValue("sms").jsonArray.map { it.jsonObject }, sources.getValue("push").jsonArray.map { it.jsonObject })
        val changed = JsonObject(
            json + mapOf(
                "version" to JsonPrimitive(json.getValue("version").jsonPrimitive.content.toInt() + 1),
                "sources" to JsonObject(mapOf("sms" to JsonArray(sms), "push" to JsonArray(push))),
            ),
        )
        return checkNotNull(Recipes.load(changed)) { "the changed recipe must still be readable" }
    }

    private fun sender(from: String, row: String) = buildJsonObject {
        put("from", from)
        put("senderMatch", "exact")
        put("label", "새 번호")
        put("basis", "public")
        put("institution", row)
        put("readiness", "raw")
    }

    private fun app(pkg: String, row: String) = buildJsonObject {
        put("app", pkg)
        put("label", "새 앱")
        put("title", null as String?)
        put("basis", "play")
        put("signingCertSha256", null as String?)
        put("until", null as String?)
        put("replacedBy", null as String?)
        put("institution", row)
        put("readiness", "raw")
    }

    @Test
    fun choosingABankReadsItsSendersAndApps() {
        val woori = choose(setOf("woori"))
        assertEquals(setOf("15885000"), woori.senders)
        assertEquals(setOf("com.wooribank.smart.npib"), woori.apps)
        assertTrue(woori.declined.isEmpty())

        assertEquals(emptySet<String>(), choose(setOf("woori"), Way.TEXTS).apps)
        assertEquals(emptySet<String>(), choose(setOf("woori"), Way.APPS).senders)
        // The edition that reads no texts has no senders at all.
        choose(setOf("woori"), Way.BOTH, readsTexts = false).let {
            assertEquals(emptySet<String>(), it.senders)
            assertEquals(setOf("com.wooribank.smart.npib"), it.apps)
        }
    }

    @Test
    fun allBanksReadEverySenderOnce() {
        val all = choose(null)
        // The number of NH is the sender of two rows (the bank and the local co-ops): it is read once.
        assertEquals(setOf("15882100", "15889999", "16449999", "15885000", "15662566"), all.senders)
        assertEquals(bank.sources.push.map { it.app }.toSet(), all.apps)
        assertEquals(6, all.apps.size)
    }

    @Test
    fun eitherNhRowReadsTheSharedNumber() {
        assertEquals(setOf("15882100"), choose(setOf("nh")).senders)
        assertEquals(setOf("nh.smart.banking", "com.nonghyup.nhallonebank"), choose(setOf("nh")).apps)
        assertEquals(setOf("15882100"), choose(setOf("nh-local")).senders)
        assertEquals(setOf("nh.smart.nhcok"), choose(setOf("nh-local")).apps)
    }

    @Test
    fun whichWaysARecipeCanBeRead() {
        assertEquals(listOf(Way.BOTH, Way.TEXTS, Way.APPS), RecipeChoices.ways(bank, readsTexts = true))
        assertEquals(listOf(Way.APPS), RecipeChoices.ways(bank, readsTexts = false))
        val card = RepoFiles.recipe(java.io.File(RepoFiles.root, "recipes/kr/card")).recipe
        assertEquals(listOf(Way.APPS), RecipeChoices.ways(card, readsTexts = true))
    }

    @Test
    fun tickingAnotherBankReadsItAtOnceAndUntickingOneStopsIt() {
        val kb = choose(setOf("kb"))
        val both = choose(setOf("kb", "woori"), before = kb)
        assertEquals(setOf("15889999", "16449999", "15885000"), both.senders)
        assertEquals(setOf("com.kbstar.kbbank", "com.wooribank.smart.npib"), both.apps)

        val wooriOnly = choose(setOf("woori"), before = both)
        assertEquals(setOf("15885000"), wooriOnly.senders)
        assertEquals(setOf("com.wooribank.smart.npib"), wooriOnly.apps)

        // Reading texts too, after app notifications only.
        val appsOnly = choose(setOf("kb"), Way.APPS)
        assertEquals(setOf("15889999", "16449999"), choose(setOf("kb"), Way.BOTH, before = appsOnly).senders)
    }

    /**
     * The Play edition read no texts up to 0.1.1. Someone who set it up then and gets the version that does: no text is
     * read, and nothing is asked about texts, until they choose texts themselves.
     */
    @Test
    fun anUpdateThatCanReadTextsReadsNoneByItself() {
        val before = Settings(
            apps = Reading(Mode.PICKED),
            destination = server,
            recipes = listOf(choose(setOf("kb"), Way.APPS, readsTexts = false)),
        )
        val after = RecipeChoices.settle(before, book(RepoFiles.bank), readsTexts = true)
        assertSame("nothing about the settings changes", before, after)
        assertEquals(Mode.OFF, after.texts.mode)
        assertEquals(emptyList<String>(), Chooser.chosenSenders(after))
        assertEquals(emptyList<Pending>(), RecipeChoices.pending(after, book(RepoFiles.bank), readsTexts = true))
        // Nor when texts are turned on for something else: the recipe still reads the bank's app alone.
        val textsOn = after.copy(texts = Reading(Mode.PICKED, picked = setOf("15771577")))
        assertEquals(listOf("15771577"), Chooser.chosenSenders(textsOn))
        assertEquals(emptyList<Pending>(), RecipeChoices.pending(textsOn, book(RepoFiles.bank), readsTexts = true))
    }

    @Test
    fun aNewerListNeverReadsMoreByItself() {
        val use = choose(setOf("kb"))
        val settings = RecipeChoices.put(Settings(destination = server), use, textsOn = true, appsOn = true)
        val next = newer { sms, push -> (sms + sender("15880001", "kb") + sender("15880002", "woori")) to (push + app("com.example.newkb", "kb")) }
        val book = book(next)

        // Nothing changes by itself.
        assertSame(settings, RecipeChoices.settle(settings, book, readsTexts = true))
        assertFalse(Chooser.textChosen(settings, "15880001"))
        assertFalse(Chooser.appChosen(settings, "com.example.newkb"))

        // The person is asked about the new sender and app of the chosen bank only.
        val pending = RecipeChoices.pending(settings, book, readsTexts = true).single()
        assertEquals(listOf("sms:15880001", "push:com.example.newkb"), pending.sources.map(RecipeChoices::key))
        assertEquals(listOf("push:com.example.newkb"), RecipeChoices.pending(settings, book, readsTexts = false).single().sources.map(RecipeChoices::key))

        // Saving the recipe's settings again is no answer.
        val saved = RecipeChoices.put(settings, choose(setOf("kb"), before = use, recipe = next.recipe))
        assertEquals(use, saved.recipes.single())
        assertEquals(1, RecipeChoices.pending(saved, book, readsTexts = true).size)

        // Yes to the sender, no to the app.
        val asked = pending.sources.map(RecipeChoices::key).toSet()
        val answered = RecipeChoices.answer(settings, use.id, asked, yes = setOf("sms:15880001"))
        assertTrue(Chooser.textChosen(answered, "1588-0001"))
        assertFalse(Chooser.appChosen(answered, "com.example.newkb"))
        assertEquals(setOf("push:com.example.newkb"), answered.recipes.single().declined)
        assertTrue("nothing is asked twice", RecipeChoices.pending(answered, book, readsTexts = true).isEmpty())

        // What the person said no to stays so when the settings are saved again.
        val again = choose(setOf("kb"), before = answered.recipes.single(), recipe = next.recipe)
        assertEquals(answered.recipes.single(), again)
        // Ticking the other bank reads its new sender at once: the person chooses that bank now.
        val withWoori = choose(setOf("kb", "woori"), before = answered.recipes.single(), recipe = next.recipe)
        assertTrue("15880002" in withWoori.senders)
        assertFalse("com.example.newkb" in withWoori.apps)
    }

    @Test
    fun allBanksAskAboutANewBankToo() {
        val settings = RecipeChoices.put(Settings(destination = server), choose(null), textsOn = true, appsOn = true)
        val next = newer { sms, push -> (sms + sender("15880002", "woori")) to push }
        assertEquals(listOf("sms:15880002"), RecipeChoices.pending(settings, book(next), readsTexts = true).single().sources.map(RecipeChoices::key))
    }

    @Test
    fun nothingIsAskedForWhatIsTurnedOff() {
        val use = choose(setOf("kb"))
        val next = newer { sms, push -> (sms + sender("15880001", "kb")) to (push + app("com.example.newkb", "kb")) }
        val textsOff = RecipeChoices.put(Settings(destination = server), use, appsOn = true)
        assertEquals(Mode.OFF, textsOff.texts.mode)
        assertEquals(listOf("push:com.example.newkb"), RecipeChoices.pending(textsOff, book(next), readsTexts = true).single().sources.map(RecipeChoices::key))
        assertTrue(RecipeChoices.pending(Settings(recipes = listOf(use)), book(next), readsTexts = true).isEmpty())
    }

    @Test
    fun aNewerListThatReadsLessIsFollowedAtOnce() {
        val use = choose(setOf("kb", "woori"))
        val settings = RecipeChoices.put(Settings(destination = server), use, textsOn = true, appsOn = true)
        val next = newer { sms, push ->
            sms.filterNot { it.getValue("from").jsonPrimitive.content == "16449999" } to
                push.filterNot { it.getValue("app").jsonPrimitive.content == "com.wooribank.smart.npib" }
        }
        val settled = RecipeChoices.settle(settings, book(next), readsTexts = true)
        assertEquals(setOf("15889999", "15885000"), settled.recipes.single().senders)
        assertEquals(setOf("com.kbstar.kbbank"), settled.recipes.single().apps)
        assertFalse(Chooser.textChosen(settled, "16449999"))
        assertTrue(Chooser.textChosen(settled, "15889999"))

        // A recipe that left the list is no longer in use; what was chosen by hand stays.
        val byHand = settings.copy(texts = settings.texts.copy(picked = setOf("010-1234-5678")))
        val without = RecipeChoices.settle(byHand, book(), readsTexts = true)
        assertTrue(without.recipes.isEmpty())
        assertTrue(Chooser.textChosen(without, "01012345678"))
        assertFalse(Chooser.textChosen(without, "15889999"))

        // In the edition that reads no texts, senders that came with imported settings are dropped.
        assertTrue(RecipeChoices.settle(settings, book(RepoFiles.bank), readsTexts = false).recipes.single().senders.isEmpty())
    }

    @Test
    fun aRecipeTurnsNothingOnUnlessThePersonSaysSo() {
        val use = choose(setOf("kb"))
        val off = RecipeChoices.put(Settings(destination = server), use)
        assertEquals(Mode.OFF, off.texts.mode)
        assertEquals(Mode.OFF, off.apps.mode)
        assertFalse(Chooser.textChosen(off, "15889999"))

        val on = RecipeChoices.put(Settings(destination = server), use, textsOn = true, appsOn = true)
        assertEquals(Mode.PICKED, on.texts.mode)
        assertEquals(Mode.PICKED, on.apps.mode)
        assertTrue(Chooser.textChosen(on, "1588-9999"))
        assertTrue(Chooser.appChosen(on, "com.kbstar.kbbank"))
        assertTrue("nothing was put on the list chosen by hand", on.texts.picked.isEmpty() && on.apps.picked.isEmpty())

        // With everything read, the recipe takes its senders and apps off the list of the ones left out.
        val all = Settings(
            texts = Reading(Mode.ALL, skipped = setOf("1588-9999", "010-1234-5678")),
            apps = Reading(Mode.ALL, skipped = setOf("com.kbstar.kbbank", "com.example.game")),
        )
        val put = RecipeChoices.put(all, use)
        assertEquals(setOf("010-1234-5678"), put.texts.skipped)
        assertEquals(setOf("com.example.game"), put.apps.skipped)
        assertEquals(Mode.ALL, put.texts.mode)
    }

    @Test
    fun takingARecipeAwayTakesOnlyWhatItBrought() {
        val use = choose(setOf("kb"))
        val settings = RecipeChoices.put(
            Settings(texts = Reading(Mode.PICKED, setOf("1644-9999", "010-1234-5678")), destination = server), use, appsOn = true,
        )
        val removed = RecipeChoices.remove(settings, use.id)
        assertTrue(removed.recipes.isEmpty())
        assertFalse(Chooser.textChosen(removed, "15889999"))
        assertTrue("chosen by hand too: it stays", Chooser.textChosen(removed, "16449999"))
        assertTrue(Chooser.textChosen(removed, "01012345678"))
        assertFalse(Chooser.appChosen(removed, "com.kbstar.kbbank"))
        assertSame(removed, RecipeChoices.remove(removed, use.id))

        // Putting it back (the "undo" of the list) brings everything back as it was.
        assertEquals(settings, RecipeChoices.put(removed, use))
    }

    @Test
    fun aRecipeWithoutRowsReadsWhatIsTicked() {
        val card = RepoFiles.recipe(java.io.File(RepoFiles.root, "recipes/kr/card"))
        val use = RecipeChoices.chooseSources(card.recipe, null, setOf("push:com.shcard.smartpay", "push:com.lcacApp", "push:not.in.the.recipe"), readsTexts = true)
        assertEquals(setOf("com.shcard.smartpay", "com.lcacApp"), use.apps)
        assertEquals(Way.APPS, use.way)
        assertEquals(null, use.rows)
        // Its apps are ticked one by one, so a newer list asks nothing.
        val settings = RecipeChoices.put(Settings(), use, appsOn = true)
        assertTrue(RecipeChoices.pending(settings, book(card), readsTexts = true).isEmpty())
        // Ticked again with fewer: only those are read.
        assertEquals(setOf("com.lcacApp"), RecipeChoices.chooseSources(card.recipe, use, setOf("push:com.lcacApp"), readsTexts = true).apps)
    }

    @Test
    fun aMessengersUnansweredChatsGoWithItAndChosenOnesStay() {
        val talk = "com.kakao.talk"
        val messenger = RepoFiles.recipe(java.io.File(RepoFiles.root, "recipes/global/messenger"))
        val use = RecipeChoices.chooseSources(messenger.recipe, null, setOf("push:$talk"), readsTexts = true)
        assertEquals(setOf(talk), use.apps)
        val other = "com.example.chat"

        // "No title chosen yet" is how the messenger waits for its chats: without the recipe it would keep everything of
        // the app back when the person later chooses the app by hand.
        val waiting = RecipeChoices.put(Settings(onlyTitles = mapOf(talk to emptySet(), other to emptySet())), use, appsOn = true)
        val removed = RecipeChoices.remove(waiting, use.id)
        assertEquals("only the apps the recipe read are tidied", mapOf(other to emptySet<String>()), removed.onlyTitles)

        // Titles the person chose are theirs: they stay.
        val chosen = waiting.copy(onlyTitles = mapOf(talk to setOf("CJ대한통운")))
        assertEquals(mapOf(talk to setOf("CJ대한통운")), RecipeChoices.remove(chosen, use.id).onlyTitles)

        // Another recipe in use still reads the app: its chats are still to be chosen.
        val twice = waiting.copy(recipes = waiting.recipes + RecipeUse(id = "another.messenger", way = Way.APPS, apps = setOf(talk)))
        assertEquals(mapOf(talk to emptySet<String>(), other to emptySet()), RecipeChoices.remove(twice, use.id).onlyTitles)

        // A list that no longer has the recipe takes it out of use, and the unanswered chats with it.
        val settled = RecipeChoices.settle(waiting, book(RepoFiles.bank), readsTexts = true)
        assertTrue(settled.recipes.isEmpty())
        assertEquals(mapOf(other to emptySet<String>()), settled.onlyTitles)
    }

    @Test
    fun oneOfTheTwoIsAlwaysSent() {
        val failed = runCatching { RecipeChoices.choose(bank, null, null, Way.BOTH, details = false, original = false, once = true, readsTexts = true) }
        assertTrue(failed.exceptionOrNull() is IllegalArgumentException)
    }
}
