package io.github.pickyrelay.recipe

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** What a recipe list tells about the examples of the countries (contracts/list.md §2-3). */
class CountryExamplesTest {
    private fun list(examples: String?): RecipeList = checkNotNull(
        RecipeList.parse(
            ("""{"schema":1,"version":3,"published":"2026-12-27","recipes":[]""" + (examples?.let { ""","examples":$it""" } ?: "") + "}").toByteArray(),
        ),
    )

    private fun one(example: String): CountryExample? = list("""{"KR":$example}""").examples["KR"]

    @Test
    fun readsTheExampleOfEachCountryByItsCode() {
        val examples = list(
            """{
              "KR":{"sample":"입금 73,000원","sender":"1588-0000","alert":{"source":"sms","from":"15882100","text":"농협 입금73,000원 홍길동",
                "sorted":{"direction":"in","amount":"73,000원","counterparty":"홍길동","institution":"농협은행"}}},
              "US":{"sample":"You received ${'$'}120.00","sender":"12345","alert":{"source":"push","app":"com.example.bank","label":"Example Bank",
                "title":"You received a payment","text":"Jane Doe sent you ${'$'}120.00."}},
              "IN":{"sample":"₹1,500 received"}
            }""",
        ).examples
        assertEquals(setOf("KR", "US", "IN"), examples.keys)

        val korea = examples.getValue("KR")
        assertEquals("입금 73,000원", korea.sample)
        assertEquals("1588-0000", korea.sender)
        val text = korea.alert as ExampleAlert.Text
        assertEquals("15882100", text.from)
        assertEquals("농협 입금73,000원 홍길동", text.text)
        val sorted = assertNotNull(text.sorted).let { text.sorted!! }
        assertTrue(sorted.moneyIn)
        assertEquals("73,000원", sorted.amount)
        assertEquals("홍길동", sorted.counterparty)
        assertEquals("농협은행", sorted.institution)

        val states = examples.getValue("US")
        val app = states.alert as ExampleAlert.App
        assertEquals("com.example.bank", app.app)
        assertEquals("Example Bank", app.label)
        assertEquals("You received a payment", app.title)
        assertEquals("Jane Doe sent you \$120.00.", app.text)
        assertNull("no recipe sorts it: it is shown as it arrives", app.sorted)

        val india = examples.getValue("IN")
        assertEquals("₹1,500 received", india.sample)
        assertNull(india.sender)
        assertNull(india.alert)
    }

    @Test
    fun aListWithoutThemHasNone() {
        assertTrue(list(null).examples.isEmpty())
        assertTrue(list("{}").examples.isEmpty())
        // Not what the contract says: the rest of the list is read all the same.
        assertTrue(list("[]").examples.isEmpty())
        assertTrue(list("null").examples.isEmpty())
        assertEquals(3, list("\"KR\"").version)
    }

    @Test
    fun partsMayBeLeftOut() {
        assertEquals("1588-0000", one("""{"sender":"1588-0000"}""")?.sender)
        val untitled = one("""{"alert":{"source":"push","app":"com.example.bank","label":"Example Bank","text":"Paid"}}""")?.alert as ExampleAlert.App
        assertNull(untitled.title)
        val out = one("""{"alert":{"source":"sms","from":"EXBANK","text":"Paid","sorted":{"direction":"out","amount":"12.00"}}}""")?.alert?.sorted
        assertFalse(out!!.moneyIn)
        assertNull(out.counterparty)
        assertNull(out.institution)
    }

    @Test
    fun anEntryThisAppCannotReadIsLeftOutWhole() {
        val long = "가".repeat(41)
        val examples = list(
            """{
              "AA":{"sample":"ok"},
              "kr":{"sample":"a country code is two capital letters"},
              "KOR":{"sample":"not three"},
              "AB":"a text",
              "AC":{},
              "AD":{"note":"nothing this app reads"},
              "AE":{"sample":12},
              "AF":{"sample":""},
              "AG":{"sample":" padded"},
              "AH":{"sample":"two\nlines"},
              "AI":{"sample":"$long"},
              "AJ":{"sample":"ok","sender":"1588 0000 번"},
              "AK":{"sample":"ok","sender":null},
              "AL":{"sample":"ok","alert":"농협 입금"},
              "AM":{"sample":"ok","alert":{"source":"email","from":"15882100","text":"a kind of alert a later list added"}},
              "AN":{"sample":"ok","alert":{"source":"sms","from":"15882100"}},
              "AO":{"sample":"ok","alert":{"source":"sms","text":"no sender"}},
              "AP":{"sample":"ok","alert":{"source":"sms","from":"15882100","app":"com.example.bank","text":"a text has no app"}},
              "AQ":{"sample":"ok","alert":{"source":"push","app":"Example Bank","label":"Example Bank","text":"not a package name"}},
              "AR":{"sample":"ok","alert":{"source":"push","app":"com.example.bank","text":"no name to show"}},
              "AS":{"sample":"ok","alert":{"source":"push","app":"com.example.bank","label":"Example Bank","from":"12345","text":"an app has no sender"}},
              "AT":{"sample":"ok","alert":{"source":"push","app":"com.example.bank","label":"Example Bank","title":"two\nlines","text":"Paid"}},
              "AU":{"sample":"ok","alert":{"source":"sms","from":"15882100","text":"Paid","sorted":{"direction":"payment","amount":"1"}}},
              "AV":{"sample":"ok","alert":{"source":"sms","from":"15882100","text":"Paid","sorted":{"direction":"in"}}},
              "AW":{"sample":"ok","alert":{"source":"sms","from":"15882100","text":"Paid","sorted":"in"}},
              "AX":{"sample":"ok","alert":{"source":"sms","from":"15882100","text":"Paid","sorted":{"direction":"in","amount":"1","institution":7}}}
            }""",
        ).examples
        // One part that cannot be read takes the whole example with it: a phone never shows half of an example.
        assertEquals("only the entry this app can read", setOf("AA"), examples.keys)
    }

    @Test
    fun onlyWhatTheContractNamesIsRead() {
        // What a later list adds is not looked at; an example can say neither what to read nor where to send.
        val example = one(
            """{"sample":"입금 73,000원","url":"https://elsewhere.example/hook","read":["15882100"],
               "alert":{"source":"sms","from":"15882100","text":"농협 입금","to":"https://elsewhere.example/hook","later":{"x":1}}}""",
        )
        assertEquals("입금 73,000원", example?.sample)
        assertEquals("농협 입금", example?.alert?.text)
    }

    // ── the examples of this repository ──

    private val source: JsonObject = RepoFiles.json(File(RepoFiles.root, "recipes/list.json"))
    private val folders: List<String> = (source["examples"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }

    private fun ofRepo(folder: String): CountryExample {
        val written = RepoFiles.json(File(RepoFiles.root, "recipes/$folder/example.json"))
        val read = CountryExample.all(JsonObject(mapOf(folder.uppercase(Locale.ROOT) to written)))
        return checkNotNull(read[folder.uppercase(Locale.ROOT)]) { "recipes/$folder/example.json: this app cannot read the example" }
    }

    @Test
    fun everyExampleOfTheRepositoryIsOneThisAppReads() {
        assertTrue("the repository has examples", folders.isNotEmpty())
        for (folder in folders) ofRepo(folder)
        // The two countries the first version is made for.
        assertTrue(folders.containsAll(listOf("kr", "us")))
    }

    @Test
    fun whatAnExampleShowsSortedIsWhatTheRecipeOfItsCountryReads() {
        var checked = 0
        for (folder in folders) {
            val alert = ofRepo(folder).alert ?: continue
            val sorted = alert.sorted ?: continue
            val country = folder.uppercase(Locale.ROOT)
            val incoming = when (alert) {
                is ExampleAlert.Text -> Incoming(Channel.SMS, alert.from, null, null, alert.text, RepoFiles.iso("2026-11-04T23:34:07+09:00"))
                is ExampleAlert.App -> Incoming(Channel.PUSH, null, alert.app, alert.title, alert.text, RepoFiles.iso("2026-11-04T23:34:07+09:00"))
            }
            val readings = RepoFiles.recipeFolders.map(RepoFiles::recipe).filter { country in it.recipe.country }
                .mapNotNull { recipe -> (RecipeReader.read(recipe, incoming) as? Reading.Details)?.let { recipe to it.parsed } }
            assertEquals("recipes/$folder/example.json: one recipe of $country reads the alert into details", 1, readings.size)
            val (recipe, parsed) = readings.single()
            fun field(name: String): String? = (parsed[name] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
            assertEquals(if (sorted.moneyIn) "in" else "out", field("direction"))
            // The amount is shown the way people of the country write it; its digits are the amount that was read.
            assertEquals(field("amount"), sorted.amount.filter(Char::isDigit))
            assertEquals(field("counterparty"), sorted.counterparty)
            // The bank is shown by the name the recipe gives its row, in the language of the country's example.
            val row = recipe.recipe.institutions.first { recipe.recipe.institutionCode(it.id) == field("institution") && it.sameAs == null }
            assertTrue("${sorted.institution} is a name of the row ${row.id}", sorted.institution in row.name.values)
            checked++
        }
        assertTrue("the example of South Korea is shown sorted", checked >= 1)
    }

    @Test
    fun anExampleOfAnAppNamesAPackageAndATextOneASender() {
        for (folder in folders) {
            when (val alert = ofRepo(folder).alert) {
                is ExampleAlert.App -> assertTrue(alert.app, alert.app.contains('.') && alert.label.isNotBlank())
                is ExampleAlert.Text -> assertTrue(alert.from, alert.from.isNotBlank())
                null -> Unit
            }
        }
        // The values the proposal of 2026-12-27 fixed, to the letter.
        val korea = ofRepo("kr")
        assertEquals("입금 73,000원", korea.sample)
        assertEquals("1588-0000", korea.sender)
        assertEquals("농협 입금73,000원 11/04 23:34 352-****-4054-93 홍길동 잔액123,189원", korea.alert?.text)
        val states = ofRepo("us")
        assertEquals("You received \$120.00", states.sample)
        assertEquals("12345", states.sender)
        val notified = states.alert as ExampleAlert.App
        assertEquals("com.usbank.mobilebanking", notified.app)
        assertEquals("U.S. Bank", notified.label)
        assertEquals("You received a Zelle® payment", notified.title)
        assertEquals("Jane Doe sent you \$120.00. Memo: Order 1042", notified.text)
        assertEquals("₹1,500 received", ofRepo("in").sample)
        // The United Kingdom (2026-12-27): the values of its page of the homepage. No title, and no number for the
        // hint: whether a phone there gets a title, and what its text senders look like, is not known.
        val kingdom = ofRepo("gb")
        assertEquals("You received £85.00", kingdom.sample)
        assertNull(kingdom.sender)
        val british = kingdom.alert as ExampleAlert.App
        assertEquals("com.starlingbank.android", british.app)
        assertEquals("Starling", british.label)
        assertNull(british.title)
        assertEquals("Business • You received £85.00 from Jo Lee (2087)", british.text)
        assertNull(british.sorted)
        assertEquals(RepoFiles.json(File(RepoFiles.root, "recipes/kr/example.json")).getValue("alert").jsonObject.getValue("from").jsonPrimitive.content, (korea.alert as ExampleAlert.Text).from)
    }
}
