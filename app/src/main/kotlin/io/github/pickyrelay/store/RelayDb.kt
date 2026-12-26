package io.github.pickyrelay.store

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.security.SecretBox
import io.github.pickyrelay.security.digestString
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.security.wrapString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * One thing waiting to be sent. [body] is the event's JSON, wrapped (security/SecretBox).
 *
 * @param heldAt when it was last held alone; 0 when it does not wait alone. It got no answer, or a busy one, when the
 *   others could still be tried, so the server may fail on it only; or the server answered it with an error right
 *   before a request that got no answer or a busy one, so it may be what took the server down ([RelayDb.holdAlone];
 *   send/SendEngine). It goes after the others in every round, and after the ones held alone before it ([RelayDb.due]).
 *   A time on the phone's clock, or just after the one held last when the clock was set back since ([RelayDb.failed]).
 */
data class OutboxRow(
    val id: Long,
    val eventId: String,
    val body: String,
    val receivedAt: Long,
    val attempts: Int,
    val nextAt: Long,
    val firstFailAt: Long?,
    val logId: Long?,
    val heldAt: Long = 0,
)

/** What a line of the log says about an alert. */
enum class LogResult { SENT, WAITING, NOT_SENT }

/**
 * One line of the log ("history"): who it came from, when, and what happened. No words of the text or notification.
 *
 * @param label the sender of a text or the package name of an app. It is stored wrapped, and comes back as "" when it
 *   can no longer be read on this phone
 * @param reason why it was not sent (relay/Skip), when [result] is [LogResult.NOT_SENT]
 * @param recipe the id of the recipe that read it; null when the person chose the sender or app by hand. It is stored
 *   as a keyed digest, only to count what a recipe sent ([RelayDb.sentByRecipe]), and does not come back: a line that
 *   is read has null here, but in [RelayDb.wholeLog], which is told the ids to look for.
 * @param details what a rule took out of the text was sent
 * @param original the text as it arrived was sent
 */
data class LogRow(
    val id: Long = 0,
    val at: Long,
    val via: String,
    val label: String,
    val result: LogResult,
    val reason: String? = null,
    val redacted: Boolean = false,
    val eventId: String? = null,
    val attempts: Int = 0,
    val nextAt: Long? = null,
    val sentAt: Long? = null,
    val tookMs: Long? = null,
    val error: String? = null,
    val recipe: String? = null,
    val details: Boolean = false,
    val original: Boolean = true,
)

/**
 * The last look at a notification: a digest of what it showed, so the same thing shown again is not taken twice, and
 * when it was last sent (for a last look that waits for its turn: when that one goes).
 */
data class Seen(val digest: String, val sentAt: Long?)

/** One kept app notification. [box] holds its title and words, wrapped. */
data class KeptRow(
    val id: Long,
    val app: String,
    val at: Long,
    val box: String,
    val redacted: Boolean,
    val ongoing: Boolean,
)

/**
 * An app that has kept notifications, for the list of them.
 *
 * @param app its package name
 * @param lastAt when its newest kept notification came
 * @param hidden how many of them Android hid the words of
 */
data class KeptApp(val app: String, val count: Int, val lastAt: Long, val hidden: Int)

/** One line of the log without who it came from: enough to count the lines and to draw the day's chart. */
data class LogMark(val at: Long, val via: String, val result: LogResult)

/**
 * A notification to keep, for [RelayDb.look].
 *
 * @param words its title and words, wrapped by the caller
 * @param ongoing it keeps changing (music, a download): it is kept as its last look only
 */
data class KeepLook(val at: Long, val words: String, val redacted: Boolean, val ongoing: Boolean)

/**
 * An alert to put on the list to send, for [RelayDb.look] and [RelayDb.handText].
 *
 * @param body the event's JSON, wrapped by the caller
 * @param dueAt when its turn comes; 0 is at once
 * @param lastLook the last look of a notification that keeps changing, which waits for its minute (docs/구상.md
 *   §13-6). It takes the place of the one of the same notification that waits for its turn and was not tried yet; that
 *   one's due time and log line stay. [dueAt] is used when there is none. One that is not a last look (the app's final
 *   notice under the key of its progress) takes that one's place too, with its log line, but keeps its own [dueAt]:
 *   the stale look never goes after it.
 */
data class ToSend(
    val eventId: String,
    val body: String,
    val receivedAt: Long,
    val dueAt: Long = 0,
    val lastLook: Boolean = false,
)

/**
 * The mark of one transaction, to send it once when it comes as a text and as an app notification
 * (contracts/recipe/reading.md §8), for [RelayDb.look] and [RelayDb.handText].
 *
 * The database counts, for a day, how often the transaction came as a text and how often as an app notification. One
 * that comes while its own way has come less often than the other is the twin of one that came the other way before:
 * it is listed as not sent ([Skip.DUPLICATE]) and nothing goes. The same way twice is two alerts, and both go.
 *
 * @param key a keyed digest of the recipe and its key of the transaction, made by the caller
 * @param text it came as a text; false: as an app notification
 * @param since a mark noted before this counts no more: the count starts again
 */
class Once(val key: String, val text: Boolean, val since: Long)

/**
 * The app's database on the phone: what waits to be sent, the log, the kept notifications, and what was taken already
 * (the looks at notifications, the texts handed in, the transactions sent once). These grow, so they live here rather than in the small JSON files.
 *
 * Everything in it that tells about the person is stored wrapped or as a keyed digest ([SecretBox]; docs/화면-설계.md
 * §6): the words, the senders and apps of the log and of the kept notifications, and the keys of notifications. Times,
 * results and counts stay plain, so they can be sorted and counted. Callers pass and get plain values, except the words
 * to keep and the bodies to send, which they wrap themselves. Wrapping and digests are done before a transaction starts:
 * a transaction stays short, and a key store that cannot be used just now leaves nothing half written.
 *
 * @param name null keeps the database in memory (tests)
 */
class RelayDb(context: Context, private val box: SecretBox, name: String? = NAME) : SQLiteOpenHelper(context, name, null, VERSION) {

    /** The last notification key turned into its digest: a look asks for it twice in a row (see [keyDigest]). */
    @Volatile
    private var lastKey: Triple<String, String, String>? = null

    private val written = MutableStateFlow(0L)

    /**
     * Counts up after every change of what a screen shows: the log, the kept notifications, and what waits. A screen
     * that shows them reads them again when this changes. It says only that something changed, never what.
     */
    val changes: StateFlow<Long> get() = written

    private fun changed() = written.update { it + 1 }

    override fun onCreate(db: SQLiteDatabase) {
        // What waits to be sent. nkey: the digest of the notification key of an ongoing notification's last look that
        // waits for its minute ([ToSend.lastLook]); null for everything else. held: when it was last held alone, to
        // wait after the others; 0 when it does not ([OutboxRow.heldAt]).
        db.execSQL(
            """CREATE TABLE outbox(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_id TEXT NOT NULL UNIQUE,
                body TEXT NOT NULL,
                received_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0,
                next_at INTEGER NOT NULL DEFAULT 0,
                first_fail_at INTEGER,
                last_error TEXT,
                log_id INTEGER,
                nkey TEXT,
                held INTEGER NOT NULL DEFAULT 0)""",
        )
        db.execSQL("CREATE INDEX outbox_next ON outbox(next_at)")
        db.execSQL("CREATE INDEX outbox_nkey ON outbox(nkey)")
        // The log. label: the sender or the app, wrapped. cleared: the person deleted the log; the line is no longer
        // listed and tells nothing but its time, kind and result, which the counts still need ([clearLog]). recipe: a
        // keyed digest of the id of the recipe that read it, to count what a recipe sent. parts: what was sent of it
        // ([parts]).
        db.execSQL(
            """CREATE TABLE log(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                at INTEGER NOT NULL,
                via TEXT NOT NULL,
                label TEXT NOT NULL,
                result TEXT NOT NULL,
                reason TEXT,
                redacted INTEGER NOT NULL DEFAULT 0,
                event_id TEXT,
                attempts INTEGER NOT NULL DEFAULT 0,
                next_at INTEGER,
                sent_at INTEGER,
                took_ms INTEGER,
                error TEXT,
                cleared INTEGER NOT NULL DEFAULT 0,
                recipe TEXT,
                parts INTEGER NOT NULL DEFAULT 0)""",
        )
        db.execSQL("CREATE INDEX log_at ON log(at)")
        db.execSQL("CREATE INDEX log_recipe ON log(recipe, at)")
        // Kept notifications. The app twice: app_digest to find its notifications, app (wrapped) to show it. nkey: the
        // digest of the notification key. box: the title and words, wrapped.
        db.execSQL(
            """CREATE TABLE kept(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                app_digest TEXT NOT NULL,
                app TEXT NOT NULL,
                nkey TEXT,
                at INTEGER NOT NULL,
                box TEXT NOT NULL,
                redacted INTEGER NOT NULL DEFAULT 0,
                ongoing INTEGER NOT NULL DEFAULT 0)""",
        )
        db.execSQL("CREATE INDEX kept_app ON kept(app_digest, at)")
        db.execSQL("CREATE INDEX kept_nkey ON kept(nkey)")
        db.execSQL("CREATE INDEX kept_at ON kept(at)")
        // The last look at each notification, by the digest of its app and key. digest: what it showed (keyed).
        db.execSQL(
            """CREATE TABLE seen(
                nkey TEXT PRIMARY KEY,
                digest TEXT NOT NULL,
                at INTEGER NOT NULL,
                sent_at INTEGER)""",
        )
        db.execSQL("CREATE INDEX seen_at ON seen(at)")
        // The texts handed in, by a digest of where they are in the phone's message store; at: when handed in.
        db.execSQL("CREATE TABLE handed(h TEXT PRIMARY KEY, at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX handed_at ON handed(at)")
        createOnce(db)
    }

    /**
     * The transactions a recipe sends once ([Once]), by a keyed digest. texts, apps: how often it came each way. at:
     * when it came first; a day later it counts no more.
     */
    private fun createOnce(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE once(k TEXT PRIMARY KEY, texts INTEGER NOT NULL, apps INTEGER NOT NULL, at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX once_at ON once(at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // Recipes: which recipe read a line and what was sent of it, and the transactions sent once.
            db.execSQL("ALTER TABLE log ADD COLUMN recipe TEXT")
            db.execSQL("ALTER TABLE log ADD COLUMN parts INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX log_recipe ON log(recipe, at)")
            createOnce(db)
        }
    }

    // ── waiting to be sent ──

    /**
     * Writes the log line of an alert and puts it on the list to send, both or neither. The log line says
     * "waiting" until the server got it.
     */
    fun addWaiting(log: LogRow, eventId: String, body: String, receivedAt: Long): Long {
        val label = box.wrapString(log.label)
        val recipe = log.recipe?.let { recipeDigest(it) }
        return inOneStep { db ->
            val logId = insertLog(db, log.copy(result = LogResult.WAITING, eventId = eventId), label, recipe)
            insertOutbox(db, ToSend(eventId, body, receivedAt), logId, null)
            logId
        }
    }

    /**
     * The ones whose turn has come, the oldest first; the ones held alone ([OutboxRow.heldAt]) after the others, in the
     * order they were held. So a server that fails on the one held last has taken all the others first, and the ones
     * held alone take turns: one held alone again goes last.
     */
    @Synchronized
    fun due(now: Long, limit: Int): List<OutboxRow> =
        readableDatabase.rawQuery(
            "SELECT id, event_id, body, received_at, attempts, next_at, first_fail_at, log_id, held FROM outbox WHERE next_at <= ? ORDER BY held, id LIMIT ?",
            arrayOf(now.toString(), limit.toString()),
        ).use { c -> c.all { outboxRow(it) } }

    @Synchronized
    fun removeFromOutbox(id: Long) {
        writableDatabase.delete("outbox", "id = ?", arrayOf(id.toString()))
        changed()
    }

    /**
     * A try of [id] failed: how many tries it has had, when its next turn is, and why it failed.
     *
     * @param heldAt when it was held alone, to wait after the others from now on ([OutboxRow.heldAt]); 0 when it no
     *   longer waits alone; null leaves that as it was. It is noted after every one held before it: just after the one
     *   held last when the phone's clock was set back since, or when that one was held in the same millisecond.
     */
    @Synchronized
    fun failed(id: Long, attempts: Int, nextAt: Long, firstFailAt: Long, error: String, heldAt: Long? = null) {
        val db = writableDatabase
        db.update(
            "outbox",
            ContentValues().apply {
                put("attempts", attempts)
                put("next_at", nextAt)
                put("first_fail_at", firstFailAt)
                put("last_error", error)
                if (heldAt != null) put("held", if (heldAt == 0L) 0L else afterTheOnesHeld(db, heldAt))
            },
            "id = ?", arrayOf(id.toString()),
        )
        changed()
    }

    /**
     * [id] waits alone from now on ([OutboxRow.heldAt]): after the others, and after every one held before it, as
     * [failed] notes it. Its tries, its turn and its last error stay as they are. The server answered it with an
     * error, and the request right after it got no answer or a busy one: it may be what took the server down
     * (send/SendEngine).
     *
     * @param at when it was held, on the phone's clock. It is noted just after the one held last when the clock was set
     *   back since, or when that one was held in the same millisecond.
     */
    @Synchronized
    fun holdAlone(id: Long, at: Long) {
        val db = writableDatabase
        db.update(
            "outbox",
            ContentValues().apply { put("held", afterTheOnesHeld(db, at)) },
            "id = ?", arrayOf(id.toString()),
        )
    }

    /**
     * Every turn before [until] comes at [until]: the server cannot be reached, or is busy, so the ones whose turn has
     * come would fail too, and so would the ones whose turn comes before then, ones held alone ([OutboxRow.heldAt])
     * included. They all come in one round then. No turn comes sooner.
     */
    @Synchronized
    fun noTurnBefore(until: Long) {
        writableDatabase.execSQL("UPDATE outbox SET next_at = ? WHERE next_at < ?", arrayOf<Any>(until, until))
    }

    /**
     * One was held alone with its next turn at [turn]: the ones whose turn comes after [now], and less than [within]
     * before [turn], wait until [turn] too, so they come in the same round as that one (send/SendEngine). The ones
     * whose turn has come by [now] are not moved: the round that is sending may still try them. No turn comes sooner.
     */
    @Synchronized
    fun joinTurn(turn: Long, now: Long, within: Long) {
        writableDatabase.execSQL(
            "UPDATE outbox SET next_at = ? WHERE next_at > ? AND next_at < ?",
            arrayOf<Any>(turn, maxOf(now, turn - within), turn),
        )
    }

    /**
     * "Send again now", or the internet came back: every one waiting gets its turn at once, the ones held alone still
     * after the others, in the order they were held. A new server: [newServer].
     */
    @Synchronized
    fun allDueNow() {
        writableDatabase.execSQL("UPDATE outbox SET next_at = 0")
    }

    /**
     * Every turn later than [latest] comes at [now]. The turns are times on the phone's clock and no wait is that long,
     * so only a clock that was set back after the turn was set leaves one so far ahead.
     */
    @Synchronized
    fun noTurnAfter(latest: Long, now: Long) {
        writableDatabase.execSQL("UPDATE outbox SET next_at = ? WHERE next_at > ?", arrayOf<Any>(now, latest))
    }

    /**
     * A new server was saved: every waiting one gets its turn at once and starts counting its tries again (attempts 0,
     * no first failure, no last error), and none is held alone any more. Their log lines forget the old server's
     * failures too.
     */
    fun newServer() {
        inOneStep<Unit> { db ->
            db.execSQL("UPDATE outbox SET attempts = 0, next_at = 0, first_fail_at = NULL, last_error = NULL, held = 0")
            db.execSQL(
                "UPDATE log SET attempts = 0, next_at = NULL, error = NULL " +
                    "WHERE id IN (SELECT log_id FROM outbox WHERE log_id IS NOT NULL)",
            )
        }
    }

    /**
     * One that can never be unwrapped on this phone (the key it was wrapped with is gone): it leaves the list, and its
     * log line says [LogResult.NOT_SENT] with the reason [Skip.UNREADABLE].
     */
    fun dropUnreadable(id: Long) {
        inOneStep<Unit> { db ->
            val logId = db.rawQuery("SELECT log_id FROM outbox WHERE id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) c.longOrNull(0) else null
            }
            db.delete("outbox", "id = ?", arrayOf(id.toString()))
            if (logId != null) {
                db.update(
                    "log",
                    ContentValues().apply {
                        put("result", LogResult.NOT_SENT.name)
                        put("reason", Skip.UNREADABLE.name)
                        putNull("next_at")
                        putNull("error")
                    },
                    "id = ?", arrayOf(logId.toString()),
                )
            }
        }
    }

    @Synchronized
    fun nextTurn(): Long? = readableDatabase.rawQuery("SELECT MIN(next_at) FROM outbox", null).use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
    }

    /** How many wait, and since when the oldest failure has been going on (null when none failed yet). */
    @Synchronized
    fun waiting(): Pair<Int, Long?> = readableDatabase.rawQuery("SELECT COUNT(*), MIN(first_fail_at) FROM outbox", null).use { c ->
        c.moveToFirst()
        c.getInt(0) to (if (c.isNull(1)) null else c.getLong(1))
    }

    // ── the log ──

    fun addLog(row: LogRow): Long {
        val label = box.wrapString(row.label)
        val recipe = row.recipe?.let { recipeDigest(it) }
        return synchronized(this) { insertLog(writableDatabase, row, label, recipe) }.also { changed() }
    }

    /**
     * How many alerts the recipe [id] read were sent, of the ones that came at [from] or later. Lines of a deleted log
     * are counted too ([clearLog]).
     */
    fun sentByRecipe(id: String, from: Long): Int {
        val recipe = recipeDigest(id)
        return synchronized(this) {
            readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM log WHERE recipe = ? AND at >= ? AND result = ?",
                arrayOf(recipe, from.toString(), LogResult.SENT.name),
            ).use { c ->
                c.moveToFirst()
                c.getInt(0)
            }
        }
    }

    @Synchronized
    fun logSent(id: Long, sentAt: Long, tookMs: Long, attempts: Int) {
        writableDatabase.update(
            "log",
            ContentValues().apply {
                put("result", LogResult.SENT.name)
                put("sent_at", sentAt)
                put("took_ms", tookMs)
                put("attempts", attempts)
                putNull("next_at")
                putNull("error")
            },
            "id = ?", arrayOf(id.toString()),
        )
        changed()
    }

    @Synchronized
    fun logWaiting(id: Long, attempts: Int, nextAt: Long, error: String) {
        writableDatabase.update(
            "log",
            ContentValues().apply {
                put("result", LogResult.WAITING.name)
                put("attempts", attempts)
                put("next_at", nextAt)
                put("error", error)
            },
            "id = ?", arrayOf(id.toString()),
        )
        changed()
    }

    /**
     * The newest lines first, without the ones the person deleted ([clearLog]). A label that can no longer be read on
     * this phone comes as "". The labels are unwrapped after the lines are read, so this throws what the box throws when
     * its key cannot be used just now.
     */
    fun recentLog(limit: Int): List<LogRow> {
        val rows = synchronized(this) {
            readableDatabase.rawQuery(
                "SELECT id, at, via, label, result, reason, redacted, event_id, attempts, next_at, sent_at, took_ms, error, parts FROM log WHERE cleared = 0 ORDER BY at DESC, id DESC LIMIT ?",
                arrayOf(limit.toString()),
            ).use { c -> c.all { logRow(it) } }
        }
        return rows.map { it.copy(label = box.unwrapString(it.label).orEmpty()) }
    }

    /**
     * Every line that [recentLog] would list, the oldest first, for a settings file (move/Mover). Here a line also
     * tells which recipe read it, when that is one of [recipes]: the log stores only a digest of the id, so the ids
     * to look for must be given.
     */
    fun wholeLog(recipes: Collection<String>): List<LogRow> {
        val byDigest = recipes.associateBy { recipeDigest(it) }
        val rows = synchronized(this) {
            readableDatabase.rawQuery(
                "SELECT id, at, via, label, result, reason, redacted, event_id, attempts, next_at, sent_at, took_ms, error, parts, recipe FROM log WHERE cleared = 0 ORDER BY at, id",
                null,
            ).use { c -> c.all { logRow(it).copy(recipe = it.getStringOrNull(14)?.let(byDigest::get)) } }
        }
        return rows.map { it.copy(label = box.unwrapString(it.label).orEmpty()) }
    }

    /** Lines of another phone's log, brought by a settings file: added as they are, all of them or none. */
    fun addLogs(rows: List<LogRow>) {
        if (rows.isEmpty()) return
        val ready = rows.map { Triple(it, box.wrapString(it.label), it.recipe?.let(::recipeDigest)) }
        inOneStep<Unit> { db -> for ((row, label, recipe) in ready) insertLog(db, row, label, recipe) }
    }

    /**
     * Deletes the log ("delete all" on the history), but the lines of what still waits: those keep trying and stay
     * listed (design §37, §60).
     *
     * The counts of the home screen are counted apart from the list, so they stay (design §60): a line that came at
     * [countedFrom] or later is not deleted but cleared. It loses who it came from and everything else that is only
     * shown in the list, is never listed again, and keeps its time, kind and result for [logSince], and the recipe
     * that read it for [sentByRecipe]. Older lines are deleted. [dropClearedBefore] deletes the cleared ones when they are too old to count.
     */
    fun clearLog(countedFrom: Long) {
        inOneStep<Unit> { db ->
            val waiting = "(SELECT log_id FROM outbox WHERE log_id IS NOT NULL)"
            db.execSQL("DELETE FROM log WHERE at < ? AND id NOT IN $waiting", arrayOf<Any>(countedFrom))
            db.execSQL(
                "UPDATE log SET cleared = 1, label = '', reason = NULL, redacted = 0, event_id = NULL, attempts = 0, next_at = NULL, sent_at = NULL, took_ms = NULL, error = NULL, parts = 0 WHERE cleared = 0 AND id NOT IN $waiting",
            )
        }
    }

    /** Deletes the cleared lines ([clearLog]) that came before [before]: nothing counts them any more. */
    @Synchronized
    fun dropClearedBefore(before: Long): Int =
        writableDatabase.delete("log", "cleared = 1 AND at < ?", arrayOf(before.toString())).also { if (it > 0) changed() }

    /** Whether anything was ever listed and not deleted with everything since: something has come once. */
    @Synchronized
    fun hasLog(): Boolean = readableDatabase.rawQuery("SELECT 1 FROM log LIMIT 1", null).use { it.moveToFirst() }

    /**
     * The lines of the log from [from] on, the oldest first, without who they came from, the cleared ones too
     * ([clearLog]): nothing is unwrapped, so this never waits for the phone's key store.
     */
    @Synchronized
    fun logSince(from: Long): List<LogMark> =
        readableDatabase.rawQuery("SELECT at, via, result FROM log WHERE at >= ? ORDER BY at, id", arrayOf(from.toString()))
            .use { c -> c.all { LogMark(it.getLong(0), it.getString(1), LogResult.valueOf(it.getString(2))) } }

    // ── kept notifications ──

    /** Keeps a notification of [app]; [words] are its title and words, wrapped by the caller. */
    fun keep(app: String, key: String?, at: Long, words: String, redacted: Boolean, ongoing: Boolean): Long {
        val stored = storedApp(app)
        val nkey = key?.let { keyDigest(app, it) }
        return synchronized(this) { insertKept(writableDatabase, stored, nkey, KeepLook(at, words, redacted, ongoing)) }.also { changed() }
    }

    /**
     * Kept notifications of another phone, brought by a settings file (move/Mover): added as they are, all of them or
     * none. They have no notification key: nothing on this phone will ever replace them.
     *
     * @param rows the app of each, and its words wrapped by the caller
     */
    fun addKept(rows: List<Pair<String, KeepLook>>) {
        if (rows.isEmpty()) return
        val apps = HashMap<String, StoredApp>()
        val ready = rows.map { (app, look) -> apps.getOrPut(app) { storedApp(app) } to look }
        inOneStep<Unit> { db -> for ((app, look) in ready) insertKept(db, app, null, look) }
    }

    /**
     * The newest kept look of an ongoing notification of [app] under the notification key [key]: the one its next look
     * replaces. A notification that is not ongoing is never replaced, even under the same key (an app may show its
     * final notice under the key of its progress).
     */
    fun lastKept(app: String, key: String): KeptRow? {
        val nkey = keyDigest(app, key)
        return synchronized(this) {
            readableDatabase.rawQuery(
                "SELECT id, at, box, redacted, ongoing FROM kept WHERE nkey = ? AND ongoing = 1 ORDER BY id DESC LIMIT 1",
                arrayOf(nkey),
            ).use { c -> if (c.moveToFirst()) keptRow(c, app) else null }
        }
    }

    /** An ongoing notification (music, a download) is kept as its last look only. The row is ongoing from now on. */
    @Synchronized
    fun replaceKept(id: Long, at: Long, words: String, redacted: Boolean) {
        updateKept(writableDatabase, id, at, words, redacted)
        changed()
    }

    /** The kept notifications of [app], the newest first. */
    fun keptOf(app: String, limit: Int): List<KeptRow> {
        val digest = appDigest(app)
        return synchronized(this) {
            readableDatabase.rawQuery(
                "SELECT id, at, box, redacted, ongoing FROM kept WHERE app_digest = ? ORDER BY at DESC, id DESC LIMIT ?",
                arrayOf(digest, limit.toString()),
            ).use { c -> c.all { keptRow(it, app) } }
        }
    }

    /** How many notifications are kept, of all apps. */
    @Synchronized
    fun keptCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM kept", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
    }

    /** How many apps have kept notifications. */
    @Synchronized
    fun keptAppCount(): Int = readableDatabase.rawQuery("SELECT COUNT(DISTINCT app_digest) FROM kept", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
    }

    /**
     * The apps that have kept notifications, the one with the most first: how many each has, when its newest came, and
     * how many of them Android hid the words of. An app whose name can no longer be read on this phone is left out.
     * The names are unwrapped after the rows are read, so this throws what the box throws when its key cannot be used
     * just now.
     */
    fun keptApps(): List<KeptApp> {
        val rows = synchronized(this) {
            // One wrapped name of each app will do: every row of an app wraps the same name.
            readableDatabase.rawQuery(
                "SELECT MAX(app), COUNT(*), MAX(at), SUM(redacted) FROM kept GROUP BY app_digest ORDER BY COUNT(*) DESC, MAX(at) DESC, app_digest",
                null,
            ).use { c -> c.all { KeptApp(it.getString(0), it.getInt(1), it.getLong(2), it.getInt(3)) } }
        }
        return rows.mapNotNull { row -> box.unwrapString(row.app)?.let { row.copy(app = it) } }
    }

    /** Deletes the kept notifications that arrived before [before]. */
    @Synchronized
    fun dropKeptBefore(before: Long): Int =
        writableDatabase.delete("kept", "at < ?", arrayOf(before.toString())).also { if (it > 0) changed() }

    /** Deletes every kept notification ("delete all" on the list of them). Returns how many there were. */
    @Synchronized
    fun clearKept(): Int = writableDatabase.delete("kept", "1", null).also { changed() }

    // ── looks at notifications ──

    /** What [app] last showed under the notification key [key], if it was looked at. */
    fun seen(app: String, key: String): Seen? {
        val nkey = keyDigest(app, key)
        return synchronized(this) {
            readableDatabase.rawQuery("SELECT digest, sent_at FROM seen WHERE nkey = ?", arrayOf(nkey)).use { c ->
                if (c.moveToFirst()) Seen(c.getString(0), c.longOrNull(1)) else null
            }
        }
    }

    /** Notes what [app] showed under [key] at [at] ([digest], keyed by the caller), and when it was last sent. */
    fun saw(app: String, key: String, digest: String, at: Long, sentAt: Long?) {
        val nkey = keyDigest(app, key)
        synchronized(this) { putSeen(writableDatabase, nkey, digest, at, sentAt) }
    }

    @Synchronized
    fun forgetSeenBefore(before: Long) {
        writableDatabase.delete("seen", "at < ?", arrayOf(before.toString()))
    }

    /**
     * Writes one look at a notification of [app] that showed something new, all of it or nothing: what it showed under
     * its key, the kept copy, and its line in the log or what goes on the list to send with its line. What is sent takes
     * the place of a last look of the same notification that waits for its turn and was not tried yet
     * ([ToSend.lastLook]).
     *
     * @param key Android's key of the notification; null when it gave none, and then nothing is noted to compare with
     * @param digest what it showed (keyed by the caller), noted under [key]
     * @param at when the look was
     * @param sentAt when the notification was last sent, noted under [key]. When a [ToSend.lastLook] takes the place of
     *   one that waits, that one's due time is noted instead.
     * @param keep the kept copy; null when it is not kept
     * @param log the line in the log; with [send], the line of what is sent. Null when nothing is listed.
     * @param send what goes on the list to send; null when nothing is sent
     * @param once the transaction it is, when a recipe sends the same one once ([Once]); only with [send], and never
     *   for a last look. When it is the twin of one that came as a text, it is listed as not sent and nothing goes.
     * @return true when the sender has a new turn to book: something new went on the list to send, or one that goes at
     *   its own time took the place of a last look that waited. False when a newer last look took that one's place: it
     *   keeps that one's turn; and for a twin.
     */
    fun look(
        app: String, key: String?, digest: String, at: Long, sentAt: Long?, keep: KeepLook?, log: LogRow?, send: ToSend?, once: Once? = null,
    ): Boolean {
        require(send == null || log != null) { "what is sent has its line in the log" }
        require(send == null || !send.lastLook || key != null) { "a last look needs its notification key" }
        require(once == null || (send != null && !send.lastLook)) { "only what is sent at once is sent once" }
        val nkey = key?.let { keyDigest(app, it) }
        val wrappedApp = if (keep != null || log != null) box.wrapString(app) else null
        val stored = if (keep != null) StoredApp(appDigest(app), wrappedApp!!) else null
        val label = log?.let { if (it.label == app) wrappedApp!! else box.wrapString(it.label) }
        val recipe = log?.recipe?.let { recipeDigest(it) }
        return inOneStep { db ->
            if (once != null && twin(db, once, at)) {
                if (nkey != null) putSeen(db, nkey, digest, at, sentAt)
                if (keep != null) putKept(db, stored!!, nkey, keep)
                insertLog(db, log!!.copy(result = LogResult.NOT_SENT, reason = Skip.DUPLICATE.name), label!!, recipe)
                return@inOneStep false
            }
            val waiting = if (send != null && nkey != null) untriedLastLook(db, nkey, at) else null
            if (nkey != null) {
                val noted = when {
                    send != null && send.lastLook -> waiting?.nextAt ?: send.dueAt
                    else -> sentAt
                }
                putSeen(db, nkey, digest, at, noted)
            }
            if (keep != null) putKept(db, stored!!, nkey, keep)
            when {
                waiting != null -> {
                    // A last look that was not tried yet: this one takes its place, with its log line. A newer last
                    // look keeps its due time too. One that is not a last look (the app's final notice under the key
                    // of its progress) keeps its own, so the stale look never goes after it. A new row rather than a
                    // changed one: a round that took the old row a moment ago can only send that one, never lose this.
                    val next = if (send!!.lastLook) send.copy(dueAt = waiting.nextAt) else send
                    db.delete("outbox", "id = ?", arrayOf(waiting.id.toString()))
                    insertOutbox(db, next, waiting.logId, if (next.lastLook) nkey else null)
                    val logId = waiting.logId
                    if (logId != null) {
                        db.update("log", ContentValues().apply { put("event_id", next.eventId) }, "id = ?", arrayOf(logId.toString()))
                    }
                    !next.lastLook
                }
                send != null -> {
                    val logId = insertLog(db, log!!.copy(result = LogResult.WAITING, eventId = send.eventId), label!!, recipe)
                    insertOutbox(db, send, logId, if (send.lastLook) nkey else null)
                    true
                }
                else -> {
                    if (log != null) insertLog(db, log, label!!, recipe)
                    false
                }
            }
        }
    }

    // ── texts handed in ──

    /** Whether the text known by [mark] (a keyed digest the caller made of where it is in the phone) was handed in. */
    @Synchronized
    fun wasHanded(mark: String): Boolean = handed(readableDatabase, mark)

    /**
     * Notes that the text known by [mark] was handed in, and writes its line in the log, or puts it on the list to send
     * with its line: all of it or nothing. Nothing is written when it was handed in before.
     *
     * @param at when it was handed in; [forgetHandedBefore] counts from this
     * @param send what goes on the list to send; null when the text is only listed
     * @param once the transaction it is, when a recipe sends the same one once ([Once]); only with [send]. When it is
     *   the twin of one that came as an app notification, it is listed as not sent and nothing goes.
     * @return what was written: nothing when it was handed in before
     */
    fun handText(mark: String, at: Long, log: LogRow, send: ToSend?, once: Once? = null): Handed {
        require(once == null || send != null) { "only what is sent is sent once" }
        val label = box.wrapString(log.label)
        val recipe = log.recipe?.let { recipeDigest(it) }
        return inOneStep { db ->
            if (handed(db, mark)) return@inOneStep Handed.BEFORE
            db.insertOrThrow("handed", null, ContentValues().apply {
                put("h", mark)
                put("at", at)
            })
            when {
                send == null -> {
                    insertLog(db, log, label, recipe)
                    Handed.LISTED
                }
                once != null && twin(db, once, at) -> {
                    insertLog(db, log.copy(result = LogResult.NOT_SENT, reason = Skip.DUPLICATE.name), label, recipe)
                    Handed.LISTED
                }
                else -> {
                    val logId = insertLog(db, log.copy(result = LogResult.WAITING, eventId = send.eventId), label, recipe)
                    insertOutbox(db, send, logId, null)
                    Handed.QUEUED
                }
            }
        }
    }

    /** What [handText] wrote. */
    enum class Handed {
        /** Nothing: the text was handed in before. */
        BEFORE,

        /** Its line in the log only. */
        LISTED,

        /** Its line, and its place on the list to send. */
        QUEUED,
    }

    /** Forgets the transactions that came first before [before] ([Once]): they count no more. */
    @Synchronized
    fun forgetOnceBefore(before: Long) {
        writableDatabase.delete("once", "at < ?", arrayOf(before.toString()))
    }

    @Synchronized
    fun forgetHandedBefore(before: Long) {
        writableDatabase.delete("handed", "at < ?", arrayOf(before.toString()))
    }

    // ── starting over ──

    /**
     * Deletes everything: what waits, the log, the kept notifications, and what was taken already ("delete everything
     * and start over", design §31). All of it or nothing.
     */
    fun wipe() {
        inOneStep<Unit> { db ->
            for (table in TABLES) db.delete(table, null, null)
        }
        lastKey = null
    }

    // ── parts ──

    /** Runs [block] in one transaction, holding this database: all of it is written, or none of it. */
    private inline fun <T> inOneStep(block: (SQLiteDatabase) -> T): T = synchronized(this) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            block(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }.also { changed() }

    /** An app as the kept notifications store it: a digest to find it by, and wrapped to show it. */
    private class StoredApp(val digest: String, val wrapped: String)

    /** One of the list that waits for its turn and was not tried yet. */
    private class Waiting(val id: Long, val nextAt: Long, val logId: Long?)

    private fun storedApp(app: String) = StoredApp(appDigest(app), box.wrapString(app))

    private fun appDigest(app: String): String = box.digestString("app\u0000$app")

    /**
     * How the notification key [key] of [app] is stored: a keyed digest, so neither is stored readable. A look asks for
     * the same one twice in a row (what it showed before, then what it shows now), so the last one is remembered.
     */
    private fun keyDigest(app: String, key: String): String {
        lastKey?.let { (a, k, digest) -> if (a == app && k == key) return digest }
        return box.digestString("key\u0000$app\u0000$key").also { lastKey = Triple(app, key, it) }
    }

    /**
     * Counts [once] as come once more its way, and tells whether it is the twin of one that came the other way before:
     * its own way has come less often than the other. A mark from before [Once.since] starts again.
     */
    private fun twin(db: SQLiteDatabase, once: Once, at: Long): Boolean {
        val counted = db.rawQuery("SELECT texts, apps, at FROM once WHERE k = ?", arrayOf(once.key)).use { c ->
            if (c.moveToFirst() && c.getLong(2) >= once.since) c.getInt(0) to c.getInt(1) else null
        }
        val (texts, apps) = counted ?: (0 to 0)
        val twin = if (once.text) texts < apps else apps < texts
        val values = ContentValues().apply {
            put("k", once.key)
            put("texts", if (once.text) texts + 1 else texts)
            put("apps", if (once.text) apps else apps + 1)
            if (counted == null) put("at", at)
        }
        if (counted == null) {
            db.insertWithOnConflict("once", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            db.update("once", values, "k = ?", arrayOf(once.key))
        }
        return twin
    }

    private fun recipeDigest(id: String): String = box.digestString("recipe\u0000$id")

    /** What was sent of a line, as the log stores it: 1 the details, 2 not the original text. */
    private fun parts(row: LogRow): Int = (if (row.details) 1 else 0) or (if (row.original) 0 else 2)

    /** @param recipe the digest of [LogRow.recipe] ([recipeDigest]), made before the transaction; null when it has none */
    private fun insertLog(db: SQLiteDatabase, row: LogRow, wrappedLabel: String, recipe: String?): Long = db.insertOrThrow(
        "log", null,
        ContentValues().apply {
            put("recipe", recipe)
            put("parts", parts(row))
            put("at", row.at)
            put("via", row.via)
            put("label", wrappedLabel)
            put("result", row.result.name)
            put("reason", row.reason)
            put("redacted", if (row.redacted) 1 else 0)
            put("event_id", row.eventId)
            put("attempts", row.attempts)
            if (row.nextAt != null) put("next_at", row.nextAt)
            if (row.sentAt != null) put("sent_at", row.sentAt)
            if (row.tookMs != null) put("took_ms", row.tookMs)
            put("error", row.error)
        },
    )

    private fun insertOutbox(db: SQLiteDatabase, send: ToSend, logId: Long?, nkey: String?): Long = db.insertOrThrow(
        "outbox", null,
        ContentValues().apply {
            put("event_id", send.eventId)
            put("body", send.body)
            put("received_at", send.receivedAt)
            put("next_at", send.dueAt)
            if (logId != null) put("log_id", logId)
            if (nkey != null) put("nkey", nkey)
        },
    )

    /** When the one held alone last was held ([OutboxRow.heldAt]); 0 when none waits alone. */
    private fun lastHeld(db: SQLiteDatabase): Long = db.rawQuery("SELECT MAX(held) FROM outbox", null).use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
    }

    /**
     * How one held alone at [at] is noted: never before the one held last. Held after the clock was set back, it would
     * go before the ones held earlier until the clock caught up with them.
     */
    private fun afterTheOnesHeld(db: SQLiteDatabase, at: Long): Long = maxOf(at, lastHeld(db) + 1)

    /** The last look of [nkey] that waits for its turn ([at] is before it) and was not tried yet: it can be replaced. */
    private fun untriedLastLook(db: SQLiteDatabase, nkey: String, at: Long): Waiting? = db.rawQuery(
        "SELECT id, next_at, log_id FROM outbox WHERE nkey = ? AND attempts = 0 AND next_at > ? ORDER BY id DESC LIMIT 1",
        arrayOf(nkey, at.toString()),
    ).use { c -> if (c.moveToFirst()) Waiting(c.getLong(0), c.getLong(1), c.longOrNull(2)) else null }

    private fun insertKept(db: SQLiteDatabase, app: StoredApp, nkey: String?, keep: KeepLook): Long = db.insertOrThrow(
        "kept", null,
        ContentValues().apply {
            put("app_digest", app.digest)
            put("app", app.wrapped)
            if (nkey != null) put("nkey", nkey)
            put("at", keep.at)
            put("box", keep.words)
            put("redacted", if (keep.redacted) 1 else 0)
            put("ongoing", if (keep.ongoing) 1 else 0)
        },
    )

    /** An ongoing notification replaces its own last kept look; any other is kept as a new one. */
    private fun putKept(db: SQLiteDatabase, app: StoredApp, nkey: String?, keep: KeepLook) {
        val last = if (keep.ongoing && nkey != null) {
            db.rawQuery("SELECT id FROM kept WHERE nkey = ? AND ongoing = 1 ORDER BY id DESC LIMIT 1", arrayOf(nkey)).use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            }
        } else {
            null
        }
        if (last != null) updateKept(db, last, keep.at, keep.words, keep.redacted) else insertKept(db, app, nkey, keep)
    }

    private fun updateKept(db: SQLiteDatabase, id: Long, at: Long, words: String, redacted: Boolean) {
        db.update(
            "kept",
            ContentValues().apply {
                put("at", at)
                put("box", words)
                put("redacted", if (redacted) 1 else 0)
                put("ongoing", 1)
            },
            "id = ?", arrayOf(id.toString()),
        )
    }

    private fun putSeen(db: SQLiteDatabase, nkey: String, digest: String, at: Long, sentAt: Long?) {
        db.insertWithOnConflict(
            "seen", null,
            ContentValues().apply {
                put("nkey", nkey)
                put("digest", digest)
                put("at", at)
                if (sentAt != null) put("sent_at", sentAt) else putNull("sent_at")
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun handed(db: SQLiteDatabase, mark: String): Boolean =
        db.rawQuery("SELECT 1 FROM handed WHERE h = ?", arrayOf(mark)).use { c -> c.moveToFirst() }

    private fun outboxRow(c: Cursor) = OutboxRow(
        id = c.getLong(0), eventId = c.getString(1), body = c.getString(2), receivedAt = c.getLong(3),
        attempts = c.getInt(4), nextAt = c.getLong(5), firstFailAt = c.longOrNull(6), logId = c.longOrNull(7),
        heldAt = c.getLong(8),
    )

    /** A line as it is stored: its label still wrapped. */
    private fun logRow(c: Cursor) = LogRow(
        id = c.getLong(0), at = c.getLong(1), via = c.getString(2), label = c.getString(3), result = LogResult.valueOf(c.getString(4)),
        reason = c.getStringOrNull(5), redacted = c.getInt(6) != 0, eventId = c.getStringOrNull(7), attempts = c.getInt(8),
        nextAt = c.longOrNull(9), sentAt = c.longOrNull(10), tookMs = c.longOrNull(11), error = c.getStringOrNull(12),
        details = c.getInt(13) and 1 != 0, original = c.getInt(13) and 2 == 0,
    )

    /** A kept row of [app], read by its digest: the app is the one asked for. */
    private fun keptRow(c: Cursor, app: String) = KeptRow(
        id = c.getLong(0), app = app, at = c.getLong(1), box = c.getString(2), redacted = c.getInt(3) != 0, ongoing = c.getInt(4) != 0,
    )

    private fun Cursor.longOrNull(i: Int): Long? = if (isNull(i)) null else getLong(i)

    private fun Cursor.getStringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)

    private inline fun <T> Cursor.all(row: (Cursor) -> T): List<T> {
        val out = ArrayList<T>(count.coerceAtLeast(0))
        while (moveToNext()) out += row(this)
        return out
    }

    companion object {
        const val NAME = "relay.db"

        /** How many days back the screens count what came and what was sent: the lines of those days outlive [clearLog]. */
        const val COUNTED_DAYS = 7

        private val TABLES = listOf("outbox", "log", "kept", "seen", "handed", "once")

        /** 2: the log tells which recipe read a line and what was sent of it; the transactions sent once ([onUpgrade]). */
        private const val VERSION = 2
    }
}
