package io.github.pickyrelay.recipe

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Downloading the list, against a local server: what is asked, and which answers are a file. */
class ListFetchTest {
    private lateinit var server: MockWebServer
    private var calls = 0
    private val client = ListFetch.client().newBuilder().readTimeout(1, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build()
    private val fetch get() = ListFetch(client, onCall = { calls++ }, allowed = { it.host == server.hostName })

    private fun url(path: String = "/v1/list.json") = server.url(path)

    private fun reply(code: Int, body: String = "", vararg headers: Pair<String, String>) {
        val b = MockResponse.Builder().code(code).body(body)
        for ((k, v) in headers) b.addHeader(k, v)
        server.enqueue(b.build())
    }

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stop() {
        server.close()
    }

    @Test
    fun asksOnceAndSaysNothingAboutThePhone() {
        reply(200, """{"schema":1}""")
        assertArrayEquals("""{"schema":1}""".toByteArray(), fetch.get(url()))
        assertEquals(1, calls)
        val asked = server.takeRequest()
        assertEquals("GET", asked.method)
        assertEquals("/v1/list.json", asked.url.encodedPath)
        assertNull("nothing is added to the address", asked.url.query)
        assertEquals(0L, asked.bodySize)
        val names = asked.headers.names().map { it.lowercase() }.toSet()
        assertEquals("only what HTTP itself needs", setOf("host", "connection", "accept-encoding", "user-agent"), names)
        assertEquals("the name of the app, without a version", "PickyRelay", asked.headers["User-Agent"])
    }

    @Test
    fun onlyAPlainAnswerIsAFile() {
        for (code in listOf(204, 301, 302, 304, 307, 403, 404, 429, 500, 503)) {
            reply(code, "not the list", "Location" to url("/elsewhere").toString())
            assertNull("answer $code", fetch.get(url()))
            assertEquals("/v1/list.json", server.takeRequest().url.encodedPath)
        }
        assertEquals("an answer that points elsewhere is not followed", 10, server.requestCount)
        assertEquals(10, calls)
    }

    @Test
    fun aFileLongerThanAListIsNotRead() {
        reply(200, "x".repeat(ListSignature.MAX_BYTES))
        assertEquals(ListSignature.MAX_BYTES, fetch.get(url())!!.size)
        reply(200, "x".repeat(ListSignature.MAX_BYTES + 1))
        assertNull(fetch.get(url()))
        // A small answer that unpacks into a huge one is not read to its end either.
        val packed = Buffer()
        GzipSink(packed).buffer().use { it.writeUtf8("x".repeat(50 * 1024 * 1024)) }
        assertTrue("the packed answer is small: ${packed.size}", packed.size < 200_000)
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Encoding", "gzip").body(packed).build())
        assertNull(fetch.get(url()))
    }

    @Test
    fun noAnswerIsNoFile() {
        val gone = url()
        server.close()
        assertNull(fetch.get(gone))
        assertEquals("asking was counted, answered or not", 1, calls)
    }

    @Test
    fun onlySecureAddressesAreAsked() {
        val fetch = ListFetch(client, onCall = { calls++ })
        assertNull("the local server speaks plain http", fetch.get(url()))
        assertNull(fetch.get("http://example.com/v1/list.json".toHttpUrl()))
        assertEquals("nothing was asked", 0, calls)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun whatABrandSaysAboutItsList() {
        fun source(recipes: String) = ListSource.parse("""{"schema":1,"id":"default","recipes":$recipes}""".toByteArray())
        val full = source("""{"listUrl":"https://example.com/v1/list.json","publicKeys":["AAAA","BBBB"]}""")
        assertEquals("https://example.com/v1/list.json", full.url.toString())
        assertEquals(listOf("AAAA", "BBBB"), full.publicKeys)
        assertTrue(full.downloads)
        assertTrue("no address yet", !source("""{"listUrl":null,"publicKeys":["AAAA"]}""").downloads)
        assertTrue("no key yet", !source("""{"listUrl":"https://example.com/v1/list.json","publicKeys":[]}""").downloads)
        assertNull("not a secure address", source("""{"listUrl":"http://example.com/v1/list.json","publicKeys":["AAAA"]}""").url)
        assertNull("not an address", source("""{"listUrl":"example","publicKeys":["AAAA"]}""").url)
        assertTrue(!ListSource.parse("""{"schema":1,"id":"default"}""".toByteArray()).downloads)
        assertTrue(!ListSource.parse("not json".toByteArray()).downloads)
        assertTrue(!ListSource.NONE.downloads)
    }
}
