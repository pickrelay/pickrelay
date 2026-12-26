package io.github.pickyrelay.recipe

import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.util.Base64

/** Which downloaded files the app takes: only a list signed with a key the app was built with (contracts/list.md §3). */
class ListSignatureTest {
    private val ours = ListKeys()
    private val other = ListKeys()
    private val list = ListKeys.list(version = 2, recipes = listOf(RepoFiles.bankJson))

    /** The files of the contract: the app takes and refuses exactly those the contract says. */
    @Test
    fun theVectorsOfTheContract() {
        val root = RepoFiles.json(File(RepoFiles.root, "contracts/list/signature-vectors.json"))
        assertEquals(ListKeys.PREFIX, root.getValue("prefix").jsonPrimitive.content)
        val keys = root.getValue("publicKeys").jsonObject
        var taken = 0
        var refused = 0
        for (vector in root.getValue("vectors").jsonArray.map { it.jsonObject }) {
            val name = vector.getValue("name").jsonPrimitive.content
            val has = vector.getValue("keys").jsonArray.map { keys.getValue(it.jsonPrimitive.content).jsonPrimitive.content }
            val opened = ListSignature.open(vector.getValue("file").jsonPrimitive.content.toByteArray(Charsets.UTF_8), has)
            if (vector.getValue("accept").jsonPrimitive.boolean) {
                assertNotNull("$name: must be taken", opened)
                assertEquals(name, vector.getValue("list").jsonPrimitive.content, opened!!.toString(Charsets.UTF_8))
                assertNotNull("$name: what is inside is a list", RecipeList.parse(opened))
                taken++
            } else {
                assertNull("$name: must be refused", opened)
                refused++
            }
        }
        assertTrue("$taken taken, $refused refused", taken >= 4 && refused >= 9)
    }

    @Test
    fun takesAListSignedWithAKeyOfTheApp() {
        assertArrayEquals(list, ListSignature.open(ours.file(list), listOf(ours.publicKey)))
        assertArrayEquals("the key may be anywhere among the keys", list, ListSignature.open(ours.file(list), listOf(other.publicKey, ours.publicKey)))
        assertArrayEquals("a line that is no key does not stop the others", list, ListSignature.open(ours.file(list), listOf("%%%", "", ours.publicKey)))
        // While a key is being changed the file carries a signature of each: an app with either key takes it.
        val both = ListKeys.wrap(list, listOf(other.sign(list), ours.sign(list)))
        assertArrayEquals(list, ListSignature.open(both, listOf(ours.publicKey)))
        assertArrayEquals(list, ListSignature.open(both, listOf(other.publicKey)))
    }

    @Test
    fun refusesEverythingElse() {
        val file = ours.file(list)
        fun no(why: String, bytes: ByteArray = file, keys: List<String> = listOf(ours.publicKey)) = assertNull(why, ListSignature.open(bytes, keys))
        no("signed with a key the app does not have", keys = listOf(other.publicKey))
        no("an app without keys takes nothing", keys = emptyList())
        no("no signature", ListKeys.wrap(list, emptyList()))
        no("another list under the same signature", ListKeys.wrap(ListKeys.list(3, emptyList()), listOf(ours.sign(list))))
        no("signed without the words in front", ListKeys.wrap(list, listOf(ours.sign(list, prefix = ""))))
        no("signed as another kind of file", ListKeys.wrap(list, listOf(ours.sign(list, prefix = "pickyrelay-rules/1\n"))))
        no("another wrapping", ListKeys.wrap(list, listOf(ours.sign(list)), schema = 2))
        no("the bare list", list)
        no("not JSON", "<html>Not Found</html>".toByteArray())
        no("empty", ByteArray(0))
        // One bit of the list changed, anywhere: the signature no longer fits.
        for (i in list.indices step 97) {
            val changed = list.clone().also { it[i] = (it[i].toInt() xor 1).toByte() }
            no("byte $i of the list changed", ListKeys.wrap(changed, listOf(ours.sign(list))))
        }
        val raw = Base64.getDecoder().decode(ours.sign(list))
        for (i in raw.indices) {
            val changed = Base64.getEncoder().encodeToString(raw.clone().also { it[i] = (it[i].toInt() xor 1).toByte() })
            no("byte $i of the signature changed", ListKeys.wrap(list, listOf(changed)))
        }
        for (junk in listOf("", " ", "!!!", "AAAA", "A".repeat(10_000), Base64.getEncoder().encodeToString(ByteArray(72)))) {
            no("not a signature: ${junk.take(12)}", ListKeys.wrap(list, listOf(junk)))
        }
        val eight = (1..8).map { Base64.getEncoder().encodeToString("not a signature $it".toByteArray()) }
        no("the real signature is the ninth", ListKeys.wrap(list, eight + ours.sign(list)))
        assertNotNull("the eighth is still looked at", ListSignature.open(ListKeys.wrap(list, eight.drop(1) + ours.sign(list)), listOf(ours.publicKey)))
        // Keys of another kind are no keys of the app.
        val rsa = Base64.getEncoder().encodeToString(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().public.encoded)
        val p384 = ListKeys("secp384r1")
        for (key in listOf("", "abc", "%%%", Base64.getEncoder().encodeToString(ByteArray(91)), rsa)) no("not a key: ${key.take(12)}", keys = listOf(key))
        no("a key of another curve, even with its own signature", p384.file(list), keys = listOf(p384.publicKey))
        no("bigger than a list ever is", ours.file(ByteArray(ListSignature.MAX_BYTES) { ' '.code.toByte() }))
    }

    @Test
    fun whatIsInsideMustBeAList() {
        fun parsed(text: String) = RecipeList.parse(text.toByteArray())
        val good = checkNotNull(RecipeList.parse(list))
        assertEquals(2, good.version)
        assertEquals("2026-12-22", good.published.toString())
        assertEquals(listOf("kr.bank.transactions"), good.recipes.map { Recipes.idOf(it) })
        assertNotNull("the first day there is", parsed("""{"schema":1,"version":4,"published":"0001-01-01","recipes":[]}"""))
        assertNotNull("a day of a leap year", parsed("""{"schema":1,"version":4,"published":"2028-02-29","recipes":[]}"""))
        assertNotNull("a field a later app reads is left alone", parsed("""{"schema":1,"version":4,"published":"2026-12-22","recipes":[],"app":{"latest":"1.2.0"}}"""))
        assertEquals("an entry that is no recipe at all is dropped", 0, parsed("""{"schema":1,"version":4,"published":"2026-12-22","recipes":["kr/bank",7,{"id":"kr.bank.x"},{"schema":1}]}""")!!.recipes.size)
        assertEquals("a recipe of a shape this app cannot read stays in the list", 1, parsed("""{"schema":1,"version":4,"published":"2026-12-22","recipes":[{"schema":9,"id":"kr.bank.x"}]}""")!!.recipes.size)
        for (bad in listOf(
            """{"schema":2,"version":4,"published":"2026-12-22","recipes":[]}""",
            """{"schema":1,"version":0,"published":"2026-12-22","recipes":[]}""",
            """{"schema":1,"version":"4","published":"2026-12-22","recipes":[]}""",
            """{"schema":1,"version":4.5,"published":"2026-12-22","recipes":[]}""",
            """{"schema":1,"version":4,"published":"22 December","recipes":[]}""",
            """{"schema":1,"version":4,"published":"2026-02-30","recipes":[]}""",
            """{"schema":1,"version":4,"published":"0000-01-01","recipes":[]}""",
            """{"schema":1,"version":4,"published":"-2026-12-22","recipes":[]}""",
            """{"schema":1,"version":4,"published":"+12026-12-22","recipes":[]}""",
            """{"schema":1,"version":4,"published":"2026-12-22T00:00:00","recipes":[]}""",
            """{"schema":1,"version":4,"published":20261222,"recipes":[]}""",
            """{"schema":1,"version":4,"recipes":[]}""",
            """{"schema":1,"version":4,"published":"2026-12-22"}""",
            """{"schema":1,"version":4,"published":"2026-12-22","recipes":{}}""",
            """[]""",
            """""",
            """{"schema":1,"version":4,""",
        )) {
            assertNull(bad, parsed(bad))
        }
    }
}
