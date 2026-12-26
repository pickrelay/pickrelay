package io.github.pickyrelay.update

import android.app.Application
import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.recipe.ListFetch
import io.github.pickyrelay.recipe.ListKeys
import io.github.pickyrelay.recipe.ListSource
import io.github.pickyrelay.recipe.ListWorker
import io.github.pickyrelay.recipe.RecipeBook
import io.github.pickyrelay.recipe.RepoFiles
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.send.ConnectionLog
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * What the direct edition knows about newer versions of itself: only what a recipe list signed by the maintainer
 * says about this very app, and where to get a version only from what is written in the app.
 */
@RunWith(RobolectricTestRunner::class)
class DirectUpdatesTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private lateinit var server: MockWebServer
    private val keys = ListKeys()
    private val own = 7
    private var now = 1_800_000_000_000L
    private val links = AboutLinks("https://github.com/example-org/code".toHttpUrl(), null, "https://github.com/example-org/code/releases".toHttpUrl())

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
        Relay.forgetForTests()
    }

    private fun fetch() = ListFetch(
        ListFetch.client().newBuilder().readTimeout(1, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build(),
        onCall = { ConnectionLog.count(app, ConnectionLog.Place.RECIPES) },
        allowed = { it.host == server.hostName },
    )

    /** The parts of a build that downloads its list from this test's server. */
    private fun relay(downloads: Boolean = true, about: AboutLinks = links): Relay = Relay.forTests(
        app, PlainSecretBox(),
        listSource = if (downloads) ListSource(server.url("/v1/list.json"), listOf(keys.publicKey)) else ListSource(null, listOf(keys.publicKey)),
        listFetch = fetch(),
        aboutLinks = about,
    )

    private fun updates(installer: String? = null) = DirectUpdates(app, { Relay.get(app) }, { installer }, own = own, clock = { now })

    /** A list of this repository's recipes that says [releases] about new versions. */
    private fun list(version: Int, releases: String?): ByteArray {
        val recipes = RepoFiles.recipeFolders.joinToString(",") { File(it, "recipe.json").readText(Charsets.UTF_8) }
        val more = if (releases == null) "" else ""","releases":$releases"""
        return """{"schema":1,"version":$version,"published":"2026-12-23","recipes":[$recipes]$more}""".toByteArray(Charsets.UTF_8)
    }

    private fun release(code: Int, version: String = "9.9.9", id: String = app.packageName, more: String = "") =
        """{"$id":{"version":"$version","code":$code$more}}"""

    private fun serve(file: ByteArray) = server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(file)).build())

    private fun asked(): Int = ConnectionLog.lately(app, ConnectionLog.Place.RECIPES)

    private fun book() = runBlocking { Relay.get(app).recipes.read() }

    @Test
    fun nothingIsKnownBeforeAListCame() {
        relay()
        val updates = updates()
        assertTrue(updates.checks)
        val news = updates.news(book())
        assertNull(news.newer)
        assertNull(news.checkedAt)
        assertEquals("looking at what is known asks nobody", 0, server.requestCount)
    }

    @Test
    fun aLookTellsOfAVersionWithAHigherCodeThanThisApps() {
        val relay = relay()
        val updates = updates()
        serve(keys.file(list(2, release(own + 1, more = ""","notes":{"ko":"더 빨라요","en":"Faster"}"""))))
        val before = asked()
        val ticks = updates.changes.value
        assertTrue(runBlocking { updates.checkNow() })
        val news = updates.news(book())
        assertEquals("9.9.9", news.newer?.version)
        assertEquals(own + 1, news.newer?.code)
        assertEquals(mapOf("ko" to "더 빨라요", "en" to "Faster"), news.newer?.notes)
        assertEquals(now, news.checkedAt)
        assertTrue("the screens are told to read again", updates.changes.value > ticks)
        // One plain download, counted like the daily one, that says nothing of the phone or of the app.
        assertEquals(1, asked() - before)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v1/list.json", request.url.encodedPath)
        assertNull(request.url.query)
        assertNull(request.headers["Cookie"])
        assertFalse(request.headers.toString(), own.toString() in request.headers["User-Agent"].orEmpty())
        // While recipes are updated by themselves, the list is taken into use as the daily download would have.
        assertEquals(2, runBlocking { relay.recipes.read() }.version)
    }

    @Test
    fun theSameVersionOrAnOlderOneIsNoNews() {
        relay()
        val updates = updates()
        serve(keys.file(list(2, release(own))))
        assertTrue(runBlocking { updates.checkNow() })
        assertNull(updates.news(book()).newer)
        assertEquals(now, updates.news(book()).checkedAt)
        serve(keys.file(list(3, release(own - 1))))
        assertTrue(runBlocking { updates.checkNow() })
        assertNull(updates.news(book()).newer)
    }

    @Test
    fun onlyTheLineOfThisVeryAppCounts() {
        relay()
        val updates = updates()
        // Another app that shares the list, and the Play edition of this one: neither is this app.
        serve(keys.file(list(2, """{"org.example.other":{"version":"9.9.9","code":999},"${app.packageName}.play":{"version":"9.9.9","code":999}}""")))
        assertTrue(runBlocking { updates.checkNow() })
        assertNull(updates.news(book()).newer)
    }

    @Test
    fun whatIsNotSignedByTheMaintainerTellsNothing() {
        relay()
        val updates = updates()
        val list = list(2, release(own + 1))
        // Not wrapped at all, signed by someone else, and no answer.
        serve(list)
        assertFalse(runBlocking { updates.checkNow() })
        serve(ListKeys().file(list))
        assertFalse(runBlocking { updates.checkNow() })
        server.enqueue(MockResponse.Builder().code(500).build())
        assertFalse(runBlocking { updates.checkNow() })
        val news = updates.news(book())
        assertNull(news.newer)
        assertNull("nothing came, so nothing was checked", news.checkedAt)
        assertEquals(1, book().version)
    }

    @Test
    fun anAddressInTheListIsNeverTheAddressToOpen() {
        relay()
        val updates = updates()
        serve(keys.file(list(2, release(own + 1, more = ""","url":"https://evil.example/app.apk","store":"Evil","notes":{"en":"Get it at https://evil.example"}"""))))
        assertTrue(runBlocking { updates.checkNow() })
        val place = updates.place!!
        assertEquals("GitHub", place.store)
        assertEquals("https://github.com/example-org/code/releases", place.url)
    }

    @Test
    fun withAutomaticUpdatesOffTheListInUseStaysButTheVersionIsTold() {
        val relay = relay()
        runBlocking { relay.settings.update { it.copy(listAuto = false) } }
        val updates = updates()
        serve(keys.file(list(2, release(own + 1))))
        assertTrue(runBlocking { updates.checkNow() })
        assertEquals("the person keeps the list they have", 1, book().version)
        assertEquals("9.9.9", updates.news(book()).newer?.version)
        // It is still known after the app was closed and opened again.
        assertEquals("9.9.9", updates(null).news(book()).newer?.version)
        // A later list that takes the version back is believed, an older one that is served again is not.
        serve(keys.file(list(3, null)))
        assertTrue(runBlocking { updates.checkNow() })
        assertNull(updates.news(book()).newer)
        serve(keys.file(list(2, release(own + 1))))
        assertTrue(runBlocking { updates.checkNow() })
        assertNull("an old list cannot bring the version back", updates.news(book()).newer)
    }

    @Test
    fun theListInUseSpeaksWhenItIsTheNewerOne() {
        val relay = relay()
        runBlocking { relay.settings.update { it.copy(listAuto = false) } }
        val updates = updates()
        serve(keys.file(list(2, release(own + 1, version = "2.0.0"))))
        assertTrue(runBlocking { updates.checkNow() })
        assertEquals("2.0.0", updates.news(book()).newer?.version)
        // A newer list comes into use another way (the person turned automatic updates back on): it decides.
        assertEquals(RecipeBook.Taken.NEW, runBlocking { relay.recipes.take(keys.file(list(5, release(own + 2, version = "3.0.0")))) })
        assertEquals("3.0.0", updates.news(book()).newer?.version)
        assertEquals(RecipeBook.Taken.NEW, runBlocking { relay.recipes.take(keys.file(list(6, null))) })
        assertNull(updates.news(book()).newer)
    }

    @Test
    fun theDailyDownloadCountsAsALook() {
        val relay = relay()
        ListWorker.match(app, relay.listSource, auto = true)
        serve(keys.file(list(2, release(own + 1))))
        val before = System.currentTimeMillis()
        runBlocking { TestListenableWorkerBuilder.from(app, ListWorker::class.java).build().doWork() }
        val news = updates().news(book())
        assertEquals("9.9.9", news.newer?.version)
        assertTrue(news.checkedAt != null && news.checkedAt!! >= before)
        // A day on which no list comes is no look.
        server.enqueue(MockResponse.Builder().code(404).build())
        val checked = news.checkedAt
        runBlocking { TestListenableWorkerBuilder.from(app, ListWorker::class.java).build().doWork() }
        assertEquals(checked, updates().news(book()).checkedAt)
    }

    @Test
    fun aBuildThatDownloadsNoListCannotLook() {
        relay(downloads = false)
        val updates = updates()
        assertFalse(updates.checks)
        assertFalse(runBlocking { updates.checkNow() })
        assertEquals(0, server.requestCount)
    }

    @Test
    fun whereAVersionIsFetchedFromIsDecidedByHowThisCopyWasInstalled() {
        val id = "io.example.app"
        // From F-Droid: the page of this very app there, also when the brand names no place.
        for (installer in listOf("org.fdroid.fdroid", "org.fdroid.basic", "org.fdroid.fdroid.privileged")) {
            val place = DirectUpdates.placeOf(installer, id, links)!!
            assertEquals("F-Droid", place.store)
            assertEquals("https://f-droid.org/packages/io.example.app/", place.url)
            assertEquals("F-Droid", DirectUpdates.placeOf(installer, id, AboutLinks.NONE)?.store)
        }
        // Anything else (a file, a browser, another store, nothing told): the place the brand names.
        for (installer in listOf(null, "com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.vending", "org.fdroid.fdroid.evil")) {
            val place = DirectUpdates.placeOf(installer, id, links)!!
            assertEquals("GitHub", place.store)
            assertEquals("https://github.com/example-org/code/releases", place.url)
        }
        assertEquals("example.com", DirectUpdates.placeOf(null, id, AboutLinks(null, null, "https://www.example.com/get".toHttpUrl()))?.store)
        // No place named: nothing is told about versions at all.
        assertNull(DirectUpdates.placeOf(null, id, AboutLinks.NONE))
        relay(about = AboutLinks.NONE)
        assertNull(updates().place)
        assertEquals("F-Droid", updates("org.fdroid.fdroid").place?.store)
    }
}
