package io.github.pickyrelay.update

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** What the About screen and the privacy policy point to, as the brand names it. */
class AboutLinksTest {
    private fun links(about: String, play: Boolean = false) = AboutLinks.parse("""{"about":$about}""".toByteArray(Charsets.UTF_8), play)

    /** The page of the policy for a person who reads the app in the language [tag] names. */
    private fun AboutLinks.policy(tag: String = "en-US"): String? = privacyUrl(Locale.forLanguageTag(tag))?.toString()

    @Test
    fun readsTheAddressesTheBrandNames() {
        val links = links(
            """{"sourceUrl":"https://github.com/example-org/example-repo","issuesUrl":"https://github.com/example-org/example-repo/issues",
               "updatesUrl":"https://github.com/example-org/example-repo/releases","privacyUrl":null,"email":"help@example.com"}""",
        )
        assertEquals("https://github.com/example-org/example-repo", links.sourceUrl.toString())
        assertEquals("https://github.com/example-org/example-repo/issues", links.issuesUrl.toString())
        assertEquals("https://github.com/example-org/example-repo/releases", links.updatesUrl.toString())
        assertNull(links.policy())
        assertEquals("help@example.com", links.email)

        val policy = links("""{"privacyUrl":"https://example.com/privacy","email":"privacy+app@mail.example.org"}""")
        assertEquals("https://example.com/privacy", policy.policy())
        assertEquals("privacy+app@mail.example.org", policy.email)
    }

    @Test
    fun thePolicyHasOnePageForEveryLanguageOrAPagePerLanguage() {
        val one = links("""{"privacyUrl":"https://example.com/privacy"}""")
        for (tag in listOf("en", "en-US", "ko", "ko-KR", "ja-JP", "und")) assertEquals(tag, "https://example.com/privacy", one.policy(tag))

        val perLanguage = links(
            """{"privacyUrl":{"default":"https://example.com/privacy","ko":"https://example.com/ko/privacy",
               "pt-BR":"https://example.com/pt-br/privacy","zh-Hant":"https://example.com/zh-hant/privacy"}}""",
        )
        val pages = mapOf(
            "ko" to "https://example.com/ko/privacy",
            "ko-KR" to "https://example.com/ko/privacy",
            "pt-BR" to "https://example.com/pt-br/privacy",
            // Only the page of Brazil is named: Portuguese elsewhere gets the page for every language.
            "pt-PT" to "https://example.com/privacy",
            "pt" to "https://example.com/privacy",
            "zh-Hant-TW" to "https://example.com/zh-hant/privacy",
            "zh-Hans-CN" to "https://example.com/privacy",
            "en-US" to "https://example.com/privacy",
            "ja-JP" to "https://example.com/privacy",
            "und" to "https://example.com/privacy",
        )
        for ((tag, page) in pages) assertEquals(tag, page, perLanguage.policy(tag))

        // Large or small letters in a tag name the same language.
        val small = links("""{"privacyUrl":{"default":"https://example.com/privacy","pt-br":"https://example.com/pt-br/privacy"}}""")
        assertEquals("https://example.com/pt-br/privacy", small.policy("pt-BR"))
        // Without a page for every language, only the languages that are named have one.
        val koreanOnly = links("""{"privacyUrl":{"ko":"https://example.com/ko/privacy"}}""")
        assertEquals("https://example.com/ko/privacy", koreanOnly.policy("ko-KR"))
        assertNull(koreanOnly.policy("en-US"))
    }

    @Test
    fun aPageOfThePolicyThatCannotBeUsedIsNoPage() {
        // Not https, not an address, not a text, or a name that is no language: that language has no page of its own.
        val links = links(
            """{"privacyUrl":{"default":"https://example.com/privacy","ko":"http://example.com/ko/privacy","ja":"somewhere","de":7,
               "fr":null,"Korean":"https://example.com/korean/privacy","":"https://example.com/none/privacy"}}""",
        )
        assertEquals(mapOf("default" to "https://example.com/privacy"), links.privacyUrls.mapValues { it.value.toString() })
        for (tag in listOf("ko-KR", "ja-JP", "de-DE", "fr-FR", "en-US")) assertEquals(tag, "https://example.com/privacy", links.policy(tag))
        for (not in listOf("7", "[]", "{}", "[\"https://example.com/privacy\"]", "{\"default\":\"http://example.com/privacy\"}")) {
            assertNull(not, links("""{"privacyUrl":$not}""").policy())
            assertTrue(not, links("""{"privacyUrl":$not}""").privacyUrls.isEmpty())
        }
    }

    @Test
    fun thePlayEditionOpensItsOwnPageWhereTheBrandNamesOne() {
        val both = """"privacyUrl":{"default":"https://example.com/privacy","ko":"https://example.com/ko/privacy"}"""
        val named = """{$both,"privacyUrlPlay":{"default":"https://example.com/privacy/play","ko":"https://example.com/ko/privacy/play"}}"""
        assertEquals("https://example.com/privacy", links(named, play = false).policy("en-US"))
        assertEquals("https://example.com/ko/privacy", links(named, play = false).policy("ko-KR"))
        assertEquals("https://example.com/privacy/play", links(named, play = true).policy("en-US"))
        assertEquals("https://example.com/ko/privacy/play", links(named, play = true).policy("ko-KR"))

        // One page for the Play edition, whatever the language.
        val one = """{$both,"privacyUrlPlay":"https://example.com/privacy/play"}"""
        for (tag in listOf("en-US", "ko-KR")) assertEquals(tag, "https://example.com/privacy/play", links(one, play = true).policy(tag))
        assertEquals("https://example.com/ko/privacy", links(one, play = false).policy("ko-KR"))

        // Not named, or null: the Play edition opens the page the brand names for both editions.
        for (none in listOf("{$both}", """{$both,"privacyUrlPlay":null}""")) {
            assertEquals(none, "https://example.com/privacy", links(none, play = true).policy("en-US"))
            assertEquals(none, "https://example.com/ko/privacy", links(none, play = true).policy("ko-KR"))
        }
        // Named in a way that cannot be used: no page, rather than the page of the edition that reads texts.
        for (broken in listOf("7", "[]", "{}", "\"\"", "\"http://example.com/privacy/play\"", "{\"default\":\"somewhere\"}")) {
            val links = links("""{$both,"privacyUrlPlay":$broken}""", play = true)
            assertNull(broken, links.policy("en-US"))
            assertNull(broken, links.policy("ko-KR"))
            // The direct edition never reads what is named for the Play edition.
            assertEquals(broken, "https://example.com/privacy", links("""{$both,"privacyUrlPlay":$broken}""", play = false).policy("en-US"))
        }
        // Only the Play edition has a page.
        val playOnly = """{"privacyUrl":null,"privacyUrlPlay":"https://example.com/privacy/play"}"""
        assertEquals("https://example.com/privacy/play", links(playOnly, play = true).policy())
        assertNull(links(playOnly, play = false).policy())
    }

    @Test
    fun readWithoutSayingForWhichEditionItIsTheEditionOfThisBuild() {
        val about = """{"about":{"privacyUrl":"https://example.com/privacy","privacyUrlPlay":"https://example.com/privacy/play"}}"""
        val page = if (io.github.pickyrelay.app.Edition.isPlay) "https://example.com/privacy/play" else "https://example.com/privacy"
        assertEquals(page, AboutLinks.parse(about.toByteArray(Charsets.UTF_8)).policy())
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
        assertNull(links("""{"privacyUrl":"http://example.com/privacy"}""").policy())
        assertNull(links("""{"privacyUrl":"example.com/privacy"}""").policy())
        for (broken in listOf("", "[]", "{", """{"about":"https://example.com"}""", """{"about":null}""")) {
            val none = AboutLinks.parse(broken.toByteArray(Charsets.UTF_8))
            assertNull(broken, none.sourceUrl)
            assertNull(broken, none.issuesUrl)
            assertNull(broken, none.updatesUrl)
            assertNull(broken, none.policy())
            assertTrue(broken, none.privacyUrls.isEmpty())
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
