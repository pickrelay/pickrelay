package io.github.pickyrelay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The fixed rules of the app, checked on its files: what it may ask for, what each edition adds, that what it keeps
 * stays on the phone, which parts the system alone may call, which libraries it may use, and that it logs only
 * through core/L. Tests run in the module folder (app/), so both editions read the same files. The merged manifest of
 * each edition is checked again by the build (verify…Manifest), including what libraries add.
 */
class ManifestContractTest {
    private val android = "http://schemas.android.com/apk/res/android"

    private fun builder() = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()

    private fun parse(path: String): Document = builder().parse(File(path))

    private fun parseText(xml: String): Document = builder().parse(InputSource(StringReader(xml)))

    private fun Document.all(tag: String): List<Element> = getElementsByTagName(tag).let { nl -> (0 until nl.length).map { nl.item(it) as Element } }

    private fun Element.all(tag: String): List<Element> = getElementsByTagName(tag).let { nl -> (0 until nl.length).map { nl.item(it) as Element } }

    private fun Element.a(name: String): String = getAttributeNS(android, name)

    private fun permissions(doc: Document) = doc.all("uses-permission").map { it.a("name").removePrefix("android.permission.") }.toSet()

    private val main = parse("src/main/AndroidManifest.xml")

    private fun kotlin(dir: String): List<File> = File(dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** Every Kotlin and Java file of the app's code: the shared code and that of each edition. */
    private fun appSources(): List<File> = listOf("src/main", "src/direct", "src/play").flatMap { dir ->
        File(dir).walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.toList()
    }

    /** Every place Android can copy an app's files from, by the names data_extraction_rules.xml uses. */
    private val backupDomains = listOf(
        "root", "file", "database", "sharedpref", "external",
        "device_root", "device_file", "device_database", "device_sharedpref",
    )

    /**
     * What would let a backup to the cloud or a move to a new phone carry something away: a section that is not there
     * once, a domain it does not leave out as a whole (path "."), or anything it takes in.
     */
    private fun backupGaps(rules: Document): List<String> = buildList {
        for (name in listOf("cloud-backup", "device-transfer")) {
            val section = rules.all(name).singleOrNull()
            if (section == null) {
                add("$name: not there once")
                continue
            }
            val leftOut = section.all("exclude").filter { it.getAttribute("path") == "." }.map { it.getAttribute("domain") }.toSet()
            for (domain in backupDomains) if (domain !in leftOut) add("$name: $domain is not left out as a whole")
            if (section.all("include").isNotEmpty()) add("$name: an include takes something in")
        }
    }

    /** The names code uses for a folder of the app's own on the phone, or for a file in one. */
    private val appFolder = Regex(
        """\b(?:noBackupFilesDir|filesDir|cacheDir|codeCacheDir|dataDir|externalCacheDirs?|externalMediaDirs|obbDirs?|""" +
            """get(?:NoBackupFilesDir|FilesDir|CacheDir|CodeCacheDir|DataDir|ExternalCacheDirs?|ExternalMediaDirs|ObbDirs?|""" +
            """ExternalFilesDirs?|Dir|DatabasePath|SharedPreferences)|openFileOutput|openOrCreateDatabase)\b""",
    )

    /** The folders [code] names, each by its property name (getFilesDir() counts as filesDir). */
    private fun folders(code: String): Set<String> =
        appFolder.findAll(code).map { it.value.removePrefix("get").replaceFirstChar(Char::lowercaseChar) }.toSet()

    /**
     * Libraries the app never uses: Google Play services and Firebase (they talk to Google), ML Kit (it comes with
     * Play services), crash and usage reports, and OkHttp's logging interceptor (it would log what is sent).
     *
     * The build is the first net: every runtime classpath, of every variant (release included) and every test, fails to
     * resolve when it would hold Play services, Firebase, ML Kit or the logging interceptor, even one that another
     * library brings in (BannedLibraries in build-logic). The checks here are the second: the names in the build files,
     * and the libraries of the debug build that this test runs with.
     */
    private val bannedLibraries = listOf(
        "com.google.android.gms", "com.google.gms", "play-services", "firebase", "com.google.mlkit", "crashlytics",
        "analytics", "logging-interceptor",
    )

    /** The names of [bannedLibraries] that [text], a build script or the version catalog, holds. */
    private fun bannedIn(text: String): List<String> = text.lowercase().let { t -> bannedLibraries.filter { it in t } }

    /**
     * The classpath entries that are one of the libraries the app never uses. Only the part of a path below one of
     * [places] (the repository, the home folder) counts, so that the name of a folder someone keeps them in is never
     * taken for a library.
     */
    private fun bannedOnClasspath(entries: List<String>, places: List<String>): List<String> = entries.filter { entry ->
        val path = entry.replace('\\', '/')
        val part = places.map { it.replace('\\', '/').trimEnd('/') + "/" }.firstOrNull { path.startsWith(it) }
            ?.let { path.removePrefix(it) } ?: path
        listOf("play-services", "firebase", "mlkit", "logging-interceptor").any { it in part.lowercase() }
    }

    /**
     * Ways to write to Android's log without core/L: its log class by any name (import, alias or full name), a star
     * import that would bring it in unnamed, and printing to the console, which Android also puts in its log.
     */
    private val logWays = listOf(
        Regex("""\bandroid\.util\.Log\b"""),
        Regex("""\bimport\s+android\.util\.\*"""),
        Regex("""(?<![\w.])print(?:ln)?\s*\("""),
        Regex("""\bkotlin\.io\.print(?:ln)?\b"""),
        Regex("""::print(?:ln)?\b"""),
        Regex("""(?:\.|::)printStackTrace\b"""),
        Regex("""\bSystem\.(?:out|err)\b"""),
    )

    /** Where [text] gets around core/L, as "line N: what". */
    private fun logBreaks(text: String): List<String> = logWays.flatMap { way ->
        way.findAll(text).map { "line ${text.take(it.range.first).count { c -> c == '\n' } + 1}: ${it.value}" }.toList()
    }

    @Test
    fun bothEditionsAskForOnlyThis() {
        // Both editions read texts (docs/구상.md §7-1). Neither sends, changes or deletes one.
        assertEquals(
            setOf(
                "READ_SMS", "RECEIVE_SMS", "RECEIVE_MMS",
                "INTERNET", "ACCESS_NETWORK_STATE", "RECEIVE_BOOT_COMPLETED", "WAKE_LOCK",
                "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE", "POST_NOTIFICATIONS",
            ),
            permissions(main),
        )
        // No exact alarms: the wake-up while items wait is an inexact alarm.
        assertFalse(main.all("uses-permission").any { "EXACT_ALARM" in it.a("name") })
    }

    @Test
    fun bothEditionsAreToldOfNewTexts() {
        val receiver = main.all("receiver").single { it.a("name") == ".sms.SmsReceiver" }
        assertEquals("only Android may send it new texts", "android.permission.BROADCAST_SMS", receiver.a("permission"))
        val actions = receiver.all("action").map { it.a("name") }.toSet()
        assertEquals(setOf("android.provider.Telephony.SMS_RECEIVED", "android.provider.Telephony.WAP_PUSH_RECEIVED"), actions)
        // Told early among the apps that listen, so the look starts before the phone may doze off again.
        for (filter in receiver.all("intent-filter")) assertEquals("999", filter.a("priority"))
        // A tablet that takes no texts can still have the app, for app notifications.
        val phone = main.all("uses-feature").single { it.a("name") == "android.hardware.telephony" }
        assertEquals("false", phone.a("required"))
    }

    @Test
    fun whatEachEditionAdds() {
        val direct = parse("src/direct/AndroidManifest.xml")
        assertEquals(setOf("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"), permissions(direct))
        for (tag in listOf("activity", "service", "receiver", "provider")) assertTrue("direct adds no $tag", direct.all(tag).isEmpty())

        val play = parse("src/play/AndroidManifest.xml")
        assertTrue("the Play edition adds no permission", play.all("uses-permission").isEmpty())
        for (tag in listOf("application", "activity", "service", "receiver", "provider")) assertTrue("play adds no $tag", play.all(tag).isEmpty())
        // It may see the apps that can send texts, to leave out the default texting app's notifications: nothing more.
        val intent = play.all("queries").single().all("intent").single()
        assertEquals("android.intent.action.SENDTO", intent.all("action").single().a("name"))
        assertEquals("smsto", intent.all("data").single().a("scheme"))
        assertTrue("play asks to see no app by name", play.all("package").isEmpty())
    }

    @Test
    fun whatIsKeptStaysOnThePhone() {
        val app = main.all("application").single()
        assertEquals("false", app.a("allowBackup"))
        assertEquals("false", app.a("fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", app.a("dataExtractionRules"))
        assertEquals(".PickyRelayApp", app.a("name"))
        assertEquals("@xml/network_security_config", app.a("networkSecurityConfig"))

        // Since Android 12, allowBackup="false" no longer stops a move to a new phone for an app that targets 31 or
        // newer. What stays behind is what the rules leave out, and what is kept in noBackupFilesDir.
        assertEquals(emptyList<String>(), backupGaps(parse("src/main/res/xml/data_extraction_rules.xml")))

        // The alerts, the settings, the send status and the reading positions are kept in noBackupFilesDir, which no
        // backup and no move ever copies, whatever the rules say.
        for (path in listOf(
            "src/main/kotlin/io/github/pickyrelay/app/Relay.kt",
            "src/main/kotlin/io/github/pickyrelay/notify/NotificationReader.kt",
            "src/main/kotlin/io/github/pickyrelay/sms/TextSyncWorker.kt",
        )) {
            assertEquals("$path keeps its files in noBackupFilesDir", setOf("noBackupFilesDir"), folders(File(path).readText()))
        }
        // The box keeps its key files in the folder it is given, and the app gives it noBackupFilesDir.
        assertEquals(
            "SecretBox names no folder of its own",
            emptySet<String>(),
            folders(File("src/main/kotlin/io/github/pickyrelay/security/SecretBox.kt").readText()),
        )
        val boxes = appSources().flatMap { f ->
            Regex("""\bKeystoreSecretBox\(([^)]*)\)""").findAll(f.readText()).map { it.groupValues[1] }.toList()
        }
        assertTrue("the app makes its box", boxes.isNotEmpty())
        for (given in boxes) assertTrue("the box is given noBackupFilesDir: KeystoreSecretBox($given)", "noBackupFilesDir" in given)
    }

    @Test
    fun theBackupRulesFindAGap() {
        val whole = backupDomains.joinToString("") { "<exclude domain=\"$it\" path=\".\"/>" }
        val leaky = "<data-extraction-rules><cloud-backup>$whole</cloud-backup><device-transfer>" +
            whole.replace("domain=\"database\" path=\".\"", "domain=\"database\" path=\"relay.db\"") +
            "<include domain=\"file\" path=\"settings.json\"/></device-transfer></data-extraction-rules>"
        assertEquals(
            listOf("device-transfer: database is not left out as a whole", "device-transfer: an include takes something in"),
            backupGaps(parseText(leaky)),
        )
        assertEquals(
            listOf("cloud-backup: not there once", "device-transfer: not there once"),
            backupGaps(parseText("<data-extraction-rules/>")),
        )
        // A file kept anywhere else is found, by either name of its folder.
        assertEquals(setOf("filesDir", "cacheDir"), folders("JsonFile(File(context.filesDir, NAME)); File(getCacheDir(), NAME)"))
        assertEquals(setOf("noBackupFilesDir"), folders("File(context.noBackupFilesDir, NAME); getNoBackupFilesDir()"))
    }

    @Test
    fun homeServersAndTheirOwnCertificatesWork() {
        val config = parse("src/main/res/xml/network_security_config.xml")
        val base = config.all("base-config").single()
        assertEquals("http:// addresses are allowed (design §7)", "true", base.getAttribute("cleartextTrafficPermitted"))
        assertEquals(setOf("system", "user"), base.all("certificates").map { it.getAttribute("src") }.toSet())
    }

    @Test
    fun onlyTheSystemCallsTheBackgroundParts() {
        val receivers = main.all("receiver").associateBy { it.a("name") }
        val services = main.all("service").associateBy { it.a("name") }
        assertEquals("false", receivers.getValue(".alive.BeatReceiver").a("exported"))
        val boot = receivers.getValue(".boot.BootReceiver").all("action").map { it.a("name") }.toSet()
        assertEquals(setOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED"), boot)

        val alive = services.getValue(".alive.AliveService")
        assertEquals("false", alive.a("exported"))
        assertEquals("specialUse", alive.a("foregroundServiceType"))
        assertEquals("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE", alive.all("property").single().a("name"))
        // What the service does is said in app/build.gradle.kts.
        assertEquals("\${fgsSubtype}", alive.all("property").single().a("value"))

        assertEquals(
            "only the system binds the notification reader",
            "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
            services.getValue(".notify.NotificationReader").a("permission"),
        )
        assertEquals(setOf(".notify.NotificationReader", ".alive.AliveService"), services.keys)
    }

    @Test
    fun theCodeKeepsTheRules() {
        val everything = kotlin("src/main/kotlin") + kotlin("src/play/kotlin") + kotlin("src/direct/kotlin")
        assertTrue(everything.size > 40)
        for (f in everything) {
            val text = f.readText()
            val path = f.invariantSeparatorsPath
            assertFalse("$path: no HTTP logging", text.contains("HttpLoggingInterceptor"))
            assertFalse("$path: the app never sends texts", text.contains("SmsManager"))
            assertFalse("$path: the receiver never reads the body of a new text", text.contains(".messageBody") || text.contains("displayMessageBody"))
            assertFalse("$path: no accessibility service", text.contains("AccessibilityService"))
            assertFalse(
                "$path: no Google services, Firebase or ML Kit",
                listOf("com.google.firebase", "com.google.android.gms", "com.google.mlkit").any { it in text },
            )
        }
        // The phone's texts are touched in one place: the rest of the app asks sms/.
        val textWords = listOf("Telephony.Sms.Inbox", "Telephony.Mms", "content://sms", "content://mms", "SmsMessage", "READ_SMS")
        for (f in everything) {
            val path = f.invariantSeparatorsPath
            if ("/io/github/pickyrelay/sms/" in path) continue
            val text = f.readText()
            for (w in textWords) assertFalse("$path: '$w' belongs in sms/ only", text.contains(w))
        }
    }

    @Test
    fun noGoogleServicesFirebaseOrHttpLogging() {
        // The build script names its libraries by catalog alias (libs.okhttp), so their real names are in the catalog.
        for (path in listOf("build.gradle.kts", "../gradle/libs.versions.toml", "../build.gradle.kts", "../settings.gradle.kts")) {
            assertEquals("$path names none of them", emptyList<String>(), bannedIn(File(path).readText()))
        }
        // A library can bring another with it, so look at what this test runs with: the debug build's libraries and the
        // test's. Unit tests run for debug only, so release is left to the build's own rule (see bannedLibraries).
        val classpath = System.getProperty("java.class.path").split(File.pathSeparator).filter { it.isNotBlank() }
            .map { File(it).canonicalPath }
        assertTrue("this test sees the app's libraries", classpath.any { "okhttp" in it })
        val places = listOf(File("..").canonicalPath, File(System.getProperty("user.home")).canonicalPath)
        assertEquals(emptyList<String>(), bannedOnClasspath(classpath, places))
    }

    @Test
    fun theLibraryRulesCatchWhatTheyAreFor() {
        val catalog = """
            play-services-auth = { group = "com.google.android.gms", name = "play-services-auth", version = "21.3.0" }
            firebase-bom = { module = "com.google.firebase:firebase-bom", version = "34.0.0" }
            barcode = { module = "com.google.mlkit:barcode-scanning", version = "17.3.0" }
            okhttp-logging = { module = "com.squareup.okhttp3:logging-interceptor", version.ref = "okhttp" }
            google-services = { id = "com.google.gms.google-services", version = "4.4.2" }
        """.trimIndent()
        assertEquals(
            listOf("com.google.android.gms", "com.google.gms", "play-services", "firebase", "com.google.mlkit", "logging-interceptor"),
            bannedIn(catalog),
        )
        assertEquals(emptyList<String>(), bannedIn("""okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }"""))

        // Someone keeps the repository in a folder whose name holds one of the words: only the libraries count.
        val home = "/home/someone"
        val repo = "$home/firebase-tries/pickyrelay"
        val cache = "$home/.gradle/caches"
        val fine = listOf(
            "$repo/app/build/tmp/kotlin-classes/directDefaultDebugUnitTest",
            "$cache/8.14.9/transforms/0a1b/transformed/okhttp/jars/classes.jar",
            "$cache/modules-2/files-2.1/com.google.re2j/re2j/1.9/ab8e/re2j-1.9.jar",
        )
        val pulledIn = listOf(
            "$cache/8.14.9/transforms/2c3d/transformed/play-services-basement-18.4.0/jars/classes.jar",
            "$cache/8.14.9/transforms/4e5f/transformed/firebase-common-21.0.0/jars/classes.jar",
            "$cache/modules-2/files-2.1/com.squareup.okhttp3/logging-interceptor/5.4.0/8c9d/logging-interceptor-5.4.0.jar",
        )
        assertEquals(pulledIn, bannedOnClasspath(fine + pulledIn, listOf(repo, home)))
    }

    @Test
    fun logsGoThroughL() {
        val sources = appSources()
        assertTrue(sources.size > 40)
        for (f in sources) {
            val path = f.invariantSeparatorsPath
            if (path == "src/main/kotlin/io/github/pickyrelay/core/L.kt") continue
            assertEquals("$path: logs go through core/L", emptyList<String>(), logBreaks(f.readText()))
        }
    }

    @Test
    fun theLogRuleCatchesEveryWayAround() {
        val around = listOf(
            "import android.util.Log\r\nclass A",
            "import android.util.Log as AndroidLog",
            "android.util.Log.w(\"T\", \"x\")",
            "import android.util.*\r\n",
            "println(text)",
            "print (text)",
            "kotlin.io.println(text)",
            "lines.forEach(::println)",
            "e.printStackTrace()",
            "runCatching { }.onFailure(Throwable::printStackTrace)",
            "System.out.write(1)",
            "java.lang.System.err.println(text)",
        )
        for (code in around) assertTrue(code, logBreaks(code).isNotEmpty())
        val fine = listOf(
            "L.w(TAG) { \"cannot send yet: \${e.javaClass.simpleName}\" }",
            "import android.util.Base64\r\n",
            "val print = fingerprint(key)",
            "writer.print(line)",
            "SystemClock.elapsedRealtime()",
        )
        for (code in fine) assertEquals(code, emptyList<String>(), logBreaks(code))
        assertEquals(listOf("line 3: android.util.Log"), logBreaks("package a\r\n\r\nimport android.util.Log\r\n"))
    }

    @Test
    fun secretsAreNotInTheRepository() {
        val ignored = File("../.gitignore").readLines().map { it.trim() }.toSet()
        for (name in listOf("keystore.properties", "*.jks", "*.keystore", "google-services.json", "local.properties")) {
            assertTrue("$name is ignored", name in ignored)
        }
    }
}
