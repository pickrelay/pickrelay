package io.github.pickyrelay.update

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the About screen and the privacy policy point to, as the brand names it. */
class AboutLinksTest {
    private fun links(about: String) = AboutLinks.parse("""{"about":$about}""".toByteArray(Charsets.UTF_8))

    @Test
    fun readsTheAddressesTheBrandNames() {
        val links = links(
            """{"sourceUrl":"https://github.com/example-org/example-repo","issuesUrl":"https://github.com/example-org/example-repo/issues",
               "updatesUrl":"https://github.com/example-org/example-repo/releases","privacyUrl":null,"email":"help@example.com"}""",
        )
        assertEquals("https://github.com/example-org/example-repo", links.sourceUrl.toString())
        assertEquals("https://github.com/example-org/example-repo/issues", links.issuesUrl.toString())
        assertEquals("https://github.com/example-org/example-repo/releases", links.updatesUrl.toString())
        assertNull(links.privacyUrl)
        assertEquals("help@example.com", links.email)

        val policy = links("""{"privacyUrl":"https://example.com/privacy","email":"privacy+app@mail.example.org"}""")
        assertEquals("https://example.com/privacy", policy.privacyUrl.toString())
        assertEquals("privacy+app@mail.example.org", policy.email)
    }

    @Test
    fun anAddressThatCannotBeUsedIsNoAddress() {
        // Left out, null, not a text, not an address, or not https: the row is not shown.
        val links = links("""{"sourceUrl":null,"issuesUrl":"http://example.com/issues","updatesUrl":"somewhere"}""")
        assertNull(links.sourceUrl)
        assertNull(links.issuesUrl)
        assertNull(links.updatesUrl)
        assertNull(links("""{"sourceUrl":7}""").sourceUrl)
        assertNull(links("""{"sourceUrl":"intent://example.com/#Intent;end"}""").sourceUrl)
        assertNull(links("""{"privacyUrl":"http://example.com/privacy"}""").privacyUrl)
        assertNull(links("""{"privacyUrl":"example.com/privacy"}""").privacyUrl)
        for (broken in listOf("", "[]", "{", """{"about":"https://example.com"}""", """{"about":null}""")) {
            val none = AboutLinks.parse(broken.toByteArray(Charsets.UTF_8))
            assertNull(broken, none.sourceUrl)
            assertNull(broken, none.issuesUrl)
            assertNull(broken, none.updatesUrl)
            assertNull(broken, none.privacyUrl)
            assertNull(broken, none.email)
        }
    }

    @Test
    fun onlyAMailAddressIsShownAsOne() {
        // 64 letters before the "@" and 254 in all are the most an address may have.
        val longest = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61)
        assertEquals(254, longest.length)
        for (mail in listOf("help@example.com", "first.last@mail.example.org", "privacy+app@mail.example.org", "o'neil@example.com", "a@b.example", longest)) {
            assertEquals(mail, links("""{"email":"$mail"}""").email)
        }
        // Not a text, not an address, more than an address, or letters that only look like those of one.
        for (not in listOf(
            "7", "null", "[\"help@example.com\"]", "\"\"", "\"help at example.com\"", "\"help@example\"", "\"@example.com\"", "\"help@\"",
            "\"help@example.com \"", "\"help@example.com\\nmore\"", "\"Help <help@example.com>\"", "\"mailto:help@example.com\"",
            "\"help@@example.com\"", "\"help.@example.com\"", "\"help@example..com\"", "\"help@-example.com\"", "\"h\u0435lp@example.com\"",
            "\"a$longest\"", "\"${longest}e\"",
        )) {
            assertNull(not, links("""{"email":$not}""").email)
        }
    }

    @Test
    fun aPlaceIsNamedByANameThePersonKnowsOrByItsHost() {
        assertEquals("GitHub", AboutLinks.nameOf("https://github.com/example-org".toHttpUrl()))
        assertEquals("example.com", AboutLinks.nameOf("https://www.example.com/code".toHttpUrl()))
        assertEquals("git.example.org", AboutLinks.nameOf("https://git.example.org/app".toHttpUrl()))
        // A host that only looks like it is another place.
        assertEquals("github.com.example.net", AboutLinks.nameOf("https://github.com.example.net/x".toHttpUrl()))
    }

    @Test
    fun aReportOnGitHubOpensWithTheThreeFactsAndNothingElse() {
        for (issues in listOf("https://github.com/example-org/example-repo/issues", "https://github.com/example-org/example-repo/issues/new")) {
            val report = links("""{"issuesUrl":"$issues"}""").report(phone = "Example Phone 9", app = "1.2.3 (45, direct)", android = "15 (API 35)")!!
            assertTrue(report.filled)
            val url = report.url.toHttpUrl()
            assertEquals("https://github.com/example-org/example-repo/issues/new", url.newBuilder().query(null).build().toString())
            assertEquals(setOf("body"), url.queryParameterNames)
            assertEquals("\n\n---\nPhone: Example Phone 9\nApp: 1.2.3 (45, direct)\nAndroid: 15 (API 35)\n", url.queryParameter("body"))
        }
    }

    @Test
    fun whatAModelNameHoldsStaysInsideTheText() {
        // A phone names itself: nothing it says can add a field to the page or change where it goes.
        val report = links("""{"issuesUrl":"https://github.com/example-org/example-repo/issues"}""")
            .report(phone = "X&title=Hi#frag ?labels=a\nApp: fake", app = "1", android = "2")!!
        val url = report.url.toHttpUrl()
        assertEquals("github.com", url.host)
        assertEquals(listOf("example-org", "example-repo", "issues", "new"), url.pathSegments)
        assertEquals(setOf("body"), url.queryParameterNames)
        assertNull(url.fragment)
        assertTrue(url.queryParameter("body")!!.contains("Phone: X&title=Hi#frag ?labels=a\nApp: fake\nApp: 1\n"))
    }

    @Test
    fun anyOtherPlaceIsOpenedAsItIsWithNothingOfThePhone() {
        for (issues in listOf(
            "https://github.com/example-org",
            "https://github.com/example-org/example-repo",
            "https://github.com/example-org/example-repo/issues/new?template=bug.yml",
            "https://github.com/example-org/example-repo/issues/128",
            "https://git.example.org/app/issues",
            "https://example.com/contact",
        )) {
            val report = links("""{"issuesUrl":"$issues"}""").report(phone = "Example Phone 9", app = "1.2.3", android = "15")!!
            assertFalse(issues, report.filled)
            assertEquals(issues, report.url)
            assertFalse(issues, "Example" in report.url.substringAfter("//").substringAfter("/").replace("example-org", "").replace("example-repo", ""))
        }
        assertNull(links("""{"issuesUrl":null}""").report("a", "b", "c"))
    }
}
