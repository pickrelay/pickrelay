package io.github.pickyrelay.notify

import android.app.Application
import android.app.Notification
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import io.github.pickyrelay.security.PlainSecretBox
import io.github.pickyrelay.store.JsonFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/** The names of other apps, learned from their notifications: the phone is never asked to list its apps. */
@RunWith(RobolectricTestRunner::class)
class AppNamesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app: Application = RuntimeEnvironment.getApplication()

    private fun info(pkg: String, label: String?) = ApplicationInfo().apply {
        packageName = pkg
        nonLocalizedLabel = label
    }

    /** A notification as Android hands it to a reader: it carries what its app is. */
    private fun notification(info: ApplicationInfo?): Notification = Notification().apply {
        if (info != null) extras.putParcelable("android.appInfo", info)
    }

    private fun file() = JsonFile(File(tmp.root, "app-names.json"), AppNameList.serializer(), PlainSecretBox()) { AppNameList() }

    @Test
    fun theNameComesFromTheNotification() {
        assertEquals("Example Bank", AppNames.from(app, "com.example.bank", notification(info("com.example.bank", "Example Bank"))))
        assertEquals("spaces around it do not count", "Example Bank", AppNames.from(app, "com.example.bank", notification(info("com.example.bank", "  Example Bank "))))
    }

    @Test
    fun aNotificationThatTellsNoNameGivesNone() {
        assertNull(AppNames.from(app, "com.example.bank", null))
        assertNull(AppNames.from(app, "com.example.bank", notification(null)))
        assertNull("an empty name is none", AppNames.from(app, "com.example.bank", notification(info("com.example.bank", " "))))
        assertNull("the package name again is none", AppNames.from(app, "com.example.bank", notification(info("com.example.bank", "com.example.bank"))))
        // Shown by another app (a download manager): that app's name is not this one's.
        assertNull(AppNames.from(app, "com.example.bank", notification(info("com.example.downloads", "Downloads"))))
    }

    @Test
    fun somethingElseUnderTheSameKeyIsNoName() {
        val odd = Notification().apply { extras.putString("android.appInfo", "Example Bank") }
        assertNull(AppNames.from(app, "com.example.bank", odd))
    }

    @Test
    fun aNameIsLearnedOnceAndStaysAsFirstSeen() = runBlocking {
        val file = file()
        AppNames.learn(app, file, "com.example.bank", notification(info("com.example.bank", "Example Bank")))
        AppNames.learn(app, file, "com.example.bank", notification(info("com.example.bank", "Example Bank Pro")))
        AppNames.learn(app, file, "com.example.chat", notification(null))
        AppNames.learn(app, file, "com.example.shop", notification(info("com.example.shop", "Example Shop")))
        assertEquals(mapOf("com.example.bank" to "Example Bank", "com.example.shop" to "Example Shop"), file.read().names)
    }

    @Test
    fun theNamesAreNotStoredReadable() = runBlocking {
        val file = file()
        AppNames.learn(app, file, "com.example.bank", notification(info("com.example.bank", "Example Bank")))
        val stored = File(tmp.root, "app-names.json").readText()
        assertTrue("wrapped by the box", !stored.contains("Example Bank") && !stored.contains("com.example.bank"))
    }

    @Test
    fun whatIsShownIsThePhonesNameThenTheLearnedOneThenThePackage() {
        val learned = mapOf("com.example.bank" to "Example Bank", "com.example.seen" to "Old Name")
        assertEquals("Example Bank", AppNames.show(app, "com.example.bank", learned))
        assertEquals("com.example.unknown", AppNames.show(app, "com.example.unknown", learned))

        // An app the phone does show to this app: its name now, in the phone's language.
        shadowOf(app.packageManager).installPackage(
            PackageInfo().apply {
                packageName = "com.example.seen"
                applicationInfo = info("com.example.seen", "New Name")
            },
        )
        assertEquals("New Name", AppNames.show(app, "com.example.seen", learned))
    }
}
