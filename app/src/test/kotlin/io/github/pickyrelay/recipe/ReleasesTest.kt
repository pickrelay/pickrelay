package io.github.pickyrelay.recipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** What a recipe list tells about new versions of the apps that use it (contracts/list.md §2-2). */
class ReleasesTest {
    private fun list(releases: String?): RecipeList = checkNotNull(
        RecipeList.parse(
            ("""{"schema":1,"version":3,"published":"2026-12-23","recipes":[]""" + (releases?.let { ""","releases":$it""" } ?: "") + "}").toByteArray(),
        ),
    )

    @Test
    fun readsTheNewestVersionOfEachAppByItsId() {
        val releases = list(
            """{
              "io.example.app":{"version":"1.1.0","code":2,"notes":{"ko":"더 빨리 다시 보내요.","en":"Retries sooner."}},
              "org.example.branded":{"version":"4.0-beta+7","code":40}
            }""",
        ).releases
        assertEquals(setOf("io.example.app", "org.example.branded"), releases.keys)
        val app = releases.getValue("io.example.app")
        assertEquals("1.1.0", app.version)
        assertEquals(2, app.code)
        assertEquals(mapOf("ko" to "더 빨리 다시 보내요.", "en" to "Retries sooner."), app.notes)
        val branded = releases.getValue("org.example.branded")
        assertEquals("4.0-beta+7", branded.version)
        assertEquals(40, branded.code)
        assertTrue(branded.notes.isEmpty())
    }

    @Test
    fun aListWithoutThemHasNone() {
        assertTrue(list(null).releases.isEmpty())
        assertTrue(list("{}").releases.isEmpty())
        // Not what the contract says: the rest of the list is read all the same.
        assertTrue(list("[]").releases.isEmpty())
        assertTrue(list("null").releases.isEmpty())
        assertEquals(3, list("\"1.1.0\"").version)
    }

    @Test
    fun anEntryThisAppCannotReadIsLeftOut() {
        val releases = list(
            """{
              "a.ok":{"version":"2.0","code":2},
              "b.text":"2.0",
              "c.noCode":{"version":"2.0"},
              "d.noVersion":{"code":2},
              "e.codeAsText":{"version":"2.0","code":"2"},
              "f.codeWithPoint":{"version":"2.0","code":2.5},
              "g.codeZero":{"version":"2.0","code":0},
              "h.codeBelow":{"version":"2.0","code":-3},
              "i.codeTooBig":{"version":"2.0","code":99999999999},
              "j.versionAsNumber":{"version":2,"code":2},
              "k.versionEmpty":{"version":"","code":2},
              "l.versionOfTwoLines":{"version":"2.0\n<b>","code":2},
              "m.versionWithSpace":{"version":"2.0 final","code":2},
              "n.versionTooLong":{"version":"123456789012345678901234567890123","code":2}
            }""",
        ).releases
        assertEquals("only the entry this app can read", setOf("a.ok"), releases.keys)
    }

    @Test
    fun onlyTheVersionItsCodeAndTheLinesAreRead() {
        // What a later list adds, and an address above all, is not looked at: where a version is fetched from is
        // written in the app.
        val release = list(
            """{"io.example.app":{"version":"2.0","code":2,"url":"https://elsewhere.example/app.apk","store":"Elsewhere","must":true}}""",
        ).releases.getValue("io.example.app")
        assertEquals("2.0", release.version)
        assertEquals(2, release.code)
        assertTrue(release.notes.isEmpty())
    }

    @Test
    fun aLineThatCannotBeShownAsItIsIsDropped() {
        val long = "가".repeat(201)
        val longest = "가".repeat(200)
        val notes = list(
            """{"io.example.app":{"version":"2.0","code":2,"notes":{
              "en":"Fine.",
              "ko":"$longest",
              "ja":"$long",
              "de":"two\nlines",
              "fr":"   ",
              "es":"",
              "it":7,
              "pt":"tab\there",
              "nl":"line\u2028separator",
              "sv":"paragraph\u2029separator",
              "fi":{"text":"x"}
            }}}""",
        ).releases.getValue("io.example.app").notes
        assertEquals(mapOf("en" to "Fine.", "ko" to longest), notes)
        // Notes that are no object at all: the version is told without a line.
        assertTrue(list("""{"io.example.app":{"version":"2.0","code":2,"notes":"Faster"}}""").releases.getValue("io.example.app").notes.isEmpty())
    }

    @Test
    fun theLineIsShownInTheLanguageOfThePerson() {
        val notes = mapOf("ko" to "한국어", "en" to "English", "pt-BR" to "Brasil")
        assertEquals("한국어", localized(notes, Locale.forLanguageTag("ko-KR")))
        assertEquals("Brasil", localized(notes, Locale.forLanguageTag("pt-BR")))
        // No line in that language: English, the language every line of the list has.
        assertEquals("English", localized(notes, Locale.forLanguageTag("de-DE")))
        assertNull(localized(emptyMap(), Locale.forLanguageTag("ko-KR")))
    }

    @Test
    fun theExampleOfTheContractIsRead() {
        val list = checkNotNull(RecipeList.parse(File(RepoFiles.root, "contracts/list/examples/valid/with-a-new-version.json").readBytes()))
        val release = list.releases.getValue("io.github.pickyrelay")
        assertEquals("1.1.0", release.version)
        assertEquals(2, release.code)
        assertEquals(setOf("ko", "en"), release.notes.keys)
        assertEquals(40, list.releases.getValue("org.example.branded").code)
    }
}
