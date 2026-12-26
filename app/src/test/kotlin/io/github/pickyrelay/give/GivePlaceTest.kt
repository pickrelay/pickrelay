package io.github.pickyrelay.give

import io.github.pickyrelay.recipe.RepoFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GivePlaceTest {
    private fun place(give: String) = GivePlace.parse("""{"schema":1,"id":"default","give":$give}""".toByteArray())

    @Test
    fun whatABrandSaysAboutContributions() {
        val full = place("""{"repository":"example-org/example-repo","relayUrl":"https://give.example.org","githubClientId":"Iv23liEXAMPLEclientid"}""")
        assertTrue(full.takes)
        assertTrue(full.takesNamed)
        assertEquals("example-org/example-repo", full.repository)
        assertEquals("https://give.example.org/", full.relayUrl.toString())
        assertEquals("Iv23liEXAMPLEclientid", full.githubClientId)
        assertEquals("https://github.com/example-org/example-repo/issues/128", full.issueUrl(128))
        assertNull(full.issueUrl(0))

        val anonymousOnly = place("""{"repository":"example-org/example-repo","relayUrl":"https://give.example.org/relay","githubClientId":null}""")
        assertTrue(anonymousOnly.takes)
        assertFalse(anonymousOnly.takesNamed)
        assertEquals("https://give.example.org/relay", anonymousOnly.relayUrl.toString())
    }

    @Test
    fun aBrandThatNamesNoPlaceOffersNoContributing() {
        val none = listOf(
            """{"repository":null,"relayUrl":null,"githubClientId":null}""",
            """{"repository":"example-org/example-repo","relayUrl":null,"githubClientId":null}""",
            """{"repository":null,"relayUrl":"https://give.example.org","githubClientId":null}""",
            """{"repository":"example-org/example-repo","relayUrl":"http://give.example.org","githubClientId":null}""",
            """{"repository":"example-org/example-repo","relayUrl":"https://give.example.org/","githubClientId":null}""",
            """{"repository":"example-org/example-repo","relayUrl":"https://give.example.org/?to=x","githubClientId":null}""",
            """{"repository":"https://github.com/example-org/example-repo","relayUrl":"https://give.example.org","githubClientId":null}""",
            """{"repository":"example-org","relayUrl":"https://give.example.org","githubClientId":null}""",
            """{"repository":7,"relayUrl":true,"githubClientId":null}""",
            """[]""",
            """null""",
        )
        for (give in none) {
            val place = place(give)
            assertFalse(give, place.takes)
            assertFalse(give, place.takesNamed)
            assertNull(give, place.issueUrl(128))
        }
        assertFalse(GivePlace.parse("""{"schema":1,"id":"default"}""".toByteArray()).takes)
        assertFalse(GivePlace.parse("not json".toByteArray()).takes)
        assertFalse(GivePlace.NONE.takes)
        // A client id alone is of no use, and one that is none is left out.
        assertFalse(place("""{"repository":null,"relayUrl":null,"githubClientId":"Iv23liEXAMPLEclientid"}""").takesNamed)
        assertFalse(place("""{"repository":"example-org/example-repo","relayUrl":"https://give.example.org","githubClientId":"no"}""").takesNamed)
    }

    @Test
    fun readsTheExamplesOfTheContract() {
        fun example(name: String) = GivePlace.parse(File(RepoFiles.root, "contracts/brand/examples/valid/$name").readBytes())
        assertTrue(example("takes-contributions.json").takesNamed)
        assertTrue(example("takes-contributions-without-a-name-only.json").takes)
        assertFalse(example("takes-contributions-without-a-name-only.json").takesNamed)
        assertFalse(example("no-contributions.json").takes)
    }
}
