package io.github.pickyrelay.move

import io.github.pickyrelay.app.Relay
import io.github.pickyrelay.core.L
import io.github.pickyrelay.give.Given
import io.github.pickyrelay.give.GivenList
import io.github.pickyrelay.recipe.Book
import io.github.pickyrelay.recipe.RecipeChoices
import io.github.pickyrelay.relay.Chooser
import io.github.pickyrelay.relay.Destination
import io.github.pickyrelay.relay.Header
import io.github.pickyrelay.relay.Intake
import io.github.pickyrelay.relay.Keeping
import io.github.pickyrelay.relay.KeptWords
import io.github.pickyrelay.relay.Mode
import io.github.pickyrelay.relay.Reading
import io.github.pickyrelay.relay.RecipeUse
import io.github.pickyrelay.relay.Senders
import io.github.pickyrelay.relay.Settings
import io.github.pickyrelay.relay.Skip
import io.github.pickyrelay.relay.Way
import io.github.pickyrelay.security.BoxUnavailable
import io.github.pickyrelay.security.unwrapString
import io.github.pickyrelay.security.wrapString
import io.github.pickyrelay.send.SendStatus
import io.github.pickyrelay.store.KeepLook
import io.github.pickyrelay.store.LogResult
import io.github.pickyrelay.store.LogRow
import io.github.pickyrelay.store.StoreJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What of this phone can go into a settings file, in the order of the rows of "export settings" (screen 20). */
enum class Part { CHOICES, RECIPES, DESTINATION, KEY, CONTRIBUTIONS, SAVED }

/**
 * Moving to another phone: puts what the person ticked into a [SettingsFile], and makes this phone go by a file the
 * person chose. Nothing here connects anywhere: the file is written and read where the person says.
 *
 * @param relay the app's parts, asked for each time (tests make their own)
 * @param readsTexts false in the edition that never reads texts: senders are neither written nor taken
 * @param wake a round of sending, after the server changed
 */
class Mover(
    private val relay: () -> Relay,
    private val readsTexts: Boolean,
    private val wake: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /**
     * What this phone has that a file could hold: a row of "export settings" is there only for what there is.
     *
     * @param url the server's address; null when there is none, or it is not an address a file can carry
     * @param secrets a key or the value of a header is there, and can be read
     * @param given how many contributions
     * @param saved there are kept notifications or lines of the history
     */
    class Has(val settings: Settings, val book: Book, val url: String?, val secrets: Boolean, val given: Int, val saved: Boolean) {
        fun has(part: Part): Boolean = when (part) {
            Part.CHOICES -> settings.texts.mode != Mode.OFF || settings.apps.mode != Mode.OFF
            Part.RECIPES -> settings.recipes.isNotEmpty()
            Part.DESTINATION -> url != null
            Part.KEY -> url != null && secrets
            Part.CONTRIBUTIONS -> given > 0
            Part.SAVED -> saved
        }
    }

    /** Null when it cannot be read just now (the phone's key store). */
    suspend fun has(): Has? = withContext(Dispatchers.IO) {
        try {
            val relay = relay()
            val settings = relay.settings.read()
            val server = server(relay, settings)
            Has(
                settings = settings,
                book = relay.recipes.read(),
                url = server?.first?.url,
                secrets = server?.second?.let { it.key != null || it.headers.isNotEmpty() } == true,
                given = relay.given.read().items.size,
                saved = relay.db.keptCount() > 0 || relay.db.recentLog(1).isNotEmpty(),
            )
        } catch (e: BoxUnavailable) {
            null
        }
    }

    /**
     * The file with [parts] in it. The key goes only with its address, so [Part.KEY] without [Part.DESTINATION] adds
     * nothing. Throws [BoxUnavailable] when the phone's key store cannot be used just now.
     *
     * @param maker the app that writes the file
     */
    suspend fun make(parts: Set<Part>, maker: SettingsFile.Maker): SettingsFile = withContext(Dispatchers.IO) {
        val relay = relay()
        val settings = relay.settings.read()
        val server = if (Part.DESTINATION in parts) server(relay, settings) else null
        SettingsFile(
            made = Instant.ofEpochMilli(clock()).truncatedTo(ChronoUnit.SECONDS).toString(),
            app = maker,
            options = SettingsFile.Options(settings.keep.on, settings.keep.days, settings.listAuto),
            choices = if (Part.CHOICES in parts) {
                SettingsFile.Chosen(texts = if (readsTexts) written(settings.texts) else SettingsFile.Reading(), apps = written(settings.apps))
            } else {
                null
            },
            recipes = if (Part.RECIPES in parts) settings.recipes.map(::written) else null,
            onlyTitles = titles(settings, Part.CHOICES in parts, Part.RECIPES in parts).takeIf { it.isNotEmpty() },
            onlyKinds = if (readsTexts) kinds(settings, Part.CHOICES in parts, Part.RECIPES in parts).takeIf { it.isNotEmpty() } else null,
            destination = server?.first,
            secrets = server?.second?.takeIf { Part.KEY in parts && (it.key != null || it.headers.isNotEmpty()) },
            contributions = if (Part.CONTRIBUTIONS in parts) relay.given.read().items.map(::written) else null,
            saved = if (Part.SAVED in parts) saved(relay, settings) else null,
        )
    }

    /**
     * Makes this phone go by [file]: what the file holds replaces what is here, and what it does not hold stays.
     * Contributions, kept notifications and the history are added to the ones here, each once. A server from the
     * file gets everything that waits, as a server the person entered would.
     *
     * It is finished also when the caller is cancelled.
     *
     * @return false when it could not be done just now (the phone's key store cannot be used): nothing was changed
     *   yet, or the same file can be used again
     */
    suspend fun use(file: SettingsFile): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        try {
            val relay = relay()
            val box = relay.box
            val book = relay.recipes.read()
            val secrets = file.secrets
            val destination = file.destination?.let { place ->
                val key = when {
                    secrets?.key != null -> box.wrapString(secrets.key)
                    place.signed -> Destination.MISSING
                    else -> null
                }
                Destination(place.url, key, place.headers.map { name -> Header(name, secrets?.headers?.get(name)?.let { box.wrapString(it) } ?: Destination.MISSING) })
            }
            relay.settings.update { now ->
                val merged = merged(now, file, book, readsTexts)
                if (destination == null) merged else merged.copy(destination = destination)
            }
            file.contributions?.let { given ->
                relay.given.update { now ->
                    val have = now.items.mapTo(HashSet()) { it.issue }
                    GivenList((now.items + given.filter { have.add(it.issue) }.map(::read)).sortedByDescending { it.at })
                }
            }
            file.saved?.let { save(relay, it) }
            if (destination != null) {
                // The key and the headers are here again, if they had been lost.
                if (!secretsMissing(file)) box.forgetLoss()
                // Another server, as far as the phone can tell: what waits goes to it, counted from the start.
                relay.sender.newServer()
                relay.status.update { SendStatus() }
                wake()
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(TAG) { "the settings file was not used: ${e.javaClass.simpleName}" }
            false
        }
    }

    /** The server as a file carries it, and what is secret of it; null when there is none a file can carry. */
    private fun server(relay: Relay, settings: Settings): Pair<SettingsFile.Place, SettingsFile.Secrets>? {
        val d = settings.destination ?: return null
        // An address that cannot be one would make the whole file unreadable: it never worked here either.
        val place = SettingsFile.Place(d.url, signed = d.key != null, headers = d.headers.map { it.name }.distinct())
        if (SettingsFiles.problem(SettingsFile(made = EPOCH, destination = place)) != null) return null
        val box = relay.box
        // What can no longer be read on this phone is left out: it must be entered again on the other one too.
        val key = d.key?.let { box.unwrapString(it) }?.takeIf { it.isNotEmpty() }
        val values = LinkedHashMap<String, String>()
        for (h in d.headers) if (h.name !in values) box.unwrapString(h.value)?.takeIf { it.isNotEmpty() }?.let { values[h.name] = it }
        return place to SettingsFile.Secrets(key, values)
    }

    private fun saved(relay: Relay, settings: Settings): SettingsFile.Saved {
        val db = relay.db
        val box = relay.box
        val kept = ArrayList<SettingsFile.Kept>()
        for (app in db.keptApps()) {
            for (row in db.keptOf(app.app, Int.MAX_VALUE)) {
                val words = box.unwrapString(row.box)?.let(::words) ?: continue
                kept += SettingsFile.Kept(row.app, row.at, words.title, words.text, words.chat, hidden = row.redacted, ongoing = row.ongoing)
            }
        }
        kept.sortBy { it.at }
        val lines = db.wholeLog(settings.recipes.map { it.id }).mapNotNull { row ->
            // What still waits is not history yet: it goes from this phone, or not at all.
            if (row.result == LogResult.WAITING) return@mapNotNull null
            val text = row.via == Intake.VIA_TEXT
            if (text && !readsTexts) return@mapNotNull null
            SettingsFile.Line(
                at = row.at,
                via = if (text) SettingsFile.Via.TEXT else SettingsFile.Via.APP,
                from = row.label,
                result = if (row.result == LogResult.SENT) SettingsFile.Result.SENT else SettingsFile.Result.NOT_SENT,
                reason = row.reason?.lowercase(Locale.ROOT),
                hidden = row.redacted,
                attempts = row.attempts,
                sentAt = row.sentAt,
                tookMs = row.tookMs,
                recipe = row.recipe,
                details = row.details,
                original = row.original,
            )
        }
        return SettingsFile.Saved(kept, lines)
    }

    private fun save(relay: Relay, saved: SettingsFile.Saved) {
        val db = relay.db
        val box = relay.box
        // Each once: the same file used twice adds nothing the second time.
        val have = HashSet<List<Any?>>()
        for (app in saved.notifications.mapTo(LinkedHashSet()) { it.app }) {
            for (row in db.keptOf(app, Int.MAX_VALUE)) {
                val words = box.unwrapString(row.box)?.let(::words) ?: continue
                have += listOf(app, row.at, words.title, words.text)
            }
        }
        db.addKept(
            saved.notifications.filter { have.add(listOf(it.app, it.at, it.title, it.text)) }.map { k ->
                val words = StoreJson.encodeToString(KeptWords.serializer(), KeptWords(k.title, k.text, k.chat))
                k.app to KeepLook(k.at, box.wrapString(words), redacted = k.hidden, ongoing = k.ongoing)
            },
        )
        val lines = saved.history.filter { readsTexts || it.via == SettingsFile.Via.APP }
        val listed = db.wholeLog(emptyList()).mapTo(HashSet()) { listOf(it.at, it.via, it.label, it.result) }
        db.addLogs(
            lines.map { l ->
                LogRow(
                    at = l.at,
                    via = if (l.via == SettingsFile.Via.TEXT) Intake.VIA_TEXT else Intake.VIA_APP,
                    label = l.from,
                    result = if (l.result == SettingsFile.Result.SENT) LogResult.SENT else LogResult.NOT_SENT,
                    // Only a reason this app knows: the history shows nothing for any other.
                    reason = l.reason?.uppercase(Locale.ROOT)?.takeIf { name -> Skip.entries.any { it.name == name } },
                    redacted = l.hidden,
                    attempts = l.attempts,
                    sentAt = l.sentAt,
                    tookMs = l.tookMs,
                    recipe = l.recipe,
                    details = l.details,
                    original = l.original,
                )
            }.filter { listed.add(listOf(it.at, it.via, it.label, it.result)) },
        )
    }

    private fun words(json: String): KeptWords? = try {
        StoreJson.decodeFromString(KeptWords.serializer(), json)
    } catch (e: SerializationException) {
        null
    }

    companion object {
        private const val TAG = "Mover"
        private const val EPOCH = "1970-01-01T00:00:00Z"

        /**
         * The titles chosen for apps ([Settings.onlyTitles]) that go into a file: with the recipes, the ones of the
         * apps a recipe reads; with the choices by hand, all others, and the ones of an app that is also chosen by
         * hand. So "nothing until its chats are chosen" of a messenger goes with its recipe, and never without it:
         * left alone on another phone, it would keep everything of the app back once the app is chosen there by hand.
         */
        fun titles(settings: Settings, choices: Boolean, recipes: Boolean): Map<String, List<String>> =
            settings.onlyTitles.filterKeys { app ->
                val byRecipe = settings.recipes.any { app in it.apps }
                (recipes && byRecipe) || (choices && (!byRecipe || Chooser.appByHand(settings, app)))
            }.mapValues { it.value.toList() }

        /**
         * The kinds chosen for senders ([Settings.onlyKinds]) that go into a file, as [titles] for apps: with the
         * recipes, the ones of the senders a recipe reads; with the choices by hand, all others, and the ones of a
         * sender that is also chosen by hand. Only senders with at least one kind: a file holds no other.
         */
        fun kinds(settings: Settings, choices: Boolean, recipes: Boolean): Map<String, List<String>> =
            settings.onlyKinds.filter { (sender, kinds) ->
                val byRecipe = settings.recipes.any { Senders.inList(sender, it.senders) }
                kinds.isNotEmpty() && ((recipes && byRecipe) || (choices && (!byRecipe || Chooser.textByHand(settings, sender))))
            }.mapValues { it.value.toList() }

        /**
         * What the settings become when [file] is used. The server is not part of it: its secrets are wrapped where
         * the file is used ([use]).
         *
         * The rule of the recipes holds here too: **nothing is read that the person did not choose.** A recipe of the
         * file is taken only as far as this phone's list has it ([RecipeChoices.settle]): a sender or an app the
         * recipe does not name is not read, whatever the file says. In the edition that reads no texts senders are
         * left out, and a recipe is read by its apps alone; which of them, the person is asked as for any recipe that
         * would read something new.
         */
        fun merged(now: Settings, file: SettingsFile, book: Book, readsTexts: Boolean): Settings {
            var s = now
            file.options?.let { s = s.copy(keep = Keeping(it.keep, it.keepDays), listAuto = it.listAuto) }
            // The recipes of the file take the place of the ones here; what those brought goes with them.
            if (file.recipes != null) for (use in s.recipes) s = RecipeChoices.remove(s, use.id)
            file.choices?.let { c ->
                s = s.copy(
                    texts = if (readsTexts) read(c.texts) else Reading(),
                    apps = read(c.apps),
                    // Titles belong to the choice of their app, and go with it; the ones of a recipe that stays, stay.
                    onlyTitles = s.onlyTitles.filterKeys { app -> s.recipes.any { app in it.apps } },
                    // So the kinds chosen for a sender.
                    onlyKinds = s.onlyKinds.filterKeys { sender -> s.recipes.any { Senders.inList(sender, it.senders) } },
                )
            }
            file.onlyTitles?.let { only -> s = s.copy(onlyTitles = s.onlyTitles + only.mapValues { it.value.toCollection(LinkedHashSet()) }) }
            // A sender is named once, however the file writes it.
            file.onlyKinds?.let { only -> for ((sender, kinds) in only) s = s.withKinds(sender, kinds.toCollection(LinkedHashSet())) }
            file.recipes?.let { recipes -> s = s.copy(recipes = recipes.distinctBy { it.id }.map(::read)) }
            if (!readsTexts) {
                s = s.copy(
                    texts = Reading(),
                    onlyKinds = emptyMap(),
                    recipes = s.recipes.map { use ->
                        use.copy(way = Way.APPS, senders = emptySet(), declined = use.declined.filterTo(LinkedHashSet()) { RecipeUse.appOf(it) != null })
                    },
                )
                // A recipe that is read by texts alone is not offered in this edition.
                for (use in s.recipes) if (book[use.id]?.recipe?.sources?.push?.isEmpty() == true) s = RecipeChoices.remove(s, use.id)
            }
            s = RecipeChoices.settle(s, book, readsTexts)
            // As where a recipe is put in use on the screens: what it reads is no longer among the ones left out.
            // Only now, when each recipe reads no more than this phone's list lets it.
            if (file.recipes != null) for (use in s.recipes) s = RecipeChoices.put(s, use)
            // Kinds for a sender that nothing reads on this phone are not kept: they would wait for a recipe to read it.
            return RecipeChoices.tidyKinds(s)
        }

        /** How many senders [file] names: what the edition that reads no texts leaves out, and says so. */
        fun senders(file: SettingsFile): Int {
            val all = ArrayList<String>()
            val named = file.choices?.texts?.picked.orEmpty() + file.recipes.orEmpty().flatMap { it.senders }
            for (sender in named) if (!Senders.inList(sender, all)) all += sender
            return all.size
        }

        /** How many kept notifications and lines of the history [file] brings; the edition that reads no texts takes no line of a text. */
        fun saved(file: SettingsFile, readsTexts: Boolean): Int {
            val saved = file.saved ?: return 0
            return saved.notifications.size + saved.history.count { readsTexts || it.via == SettingsFile.Via.APP }
        }

        /** Whether [file] brings an address whose key, or the value of one of its headers, it does not hold. */
        fun secretsMissing(file: SettingsFile): Boolean {
            val place = file.destination ?: return false
            return (place.signed && file.secrets?.key == null) || place.headers.any { file.secrets?.headers?.containsKey(it) != true }
        }

        /** The host of the address in [file], as the phone would connect to it; null when the file has no address. */
        fun hostOf(file: SettingsFile): String? = file.destination?.url?.toHttpUrlOrNull()?.host

        private fun written(r: Reading) = SettingsFile.Reading(
            mode = when (r.mode) {
                Mode.OFF -> SettingsFile.Mode.OFF
                Mode.PICKED -> SettingsFile.Mode.PICKED
                Mode.ALL -> SettingsFile.Mode.ALL
            },
            picked = r.picked.toList(),
            skipped = r.skipped.toList(),
        )

        private fun read(r: SettingsFile.Reading) = Reading(
            mode = when (r.mode) {
                SettingsFile.Mode.OFF -> Mode.OFF
                SettingsFile.Mode.PICKED -> Mode.PICKED
                SettingsFile.Mode.ALL -> Mode.ALL
            },
            picked = r.picked.toCollection(LinkedHashSet()),
            skipped = r.skipped.toCollection(LinkedHashSet()),
        )

        private fun written(use: RecipeUse) = SettingsFile.Recipe(
            id = use.id,
            rows = use.rows?.toList(),
            way = when (use.way) {
                Way.BOTH -> SettingsFile.Way.BOTH
                Way.TEXTS -> SettingsFile.Way.TEXTS
                Way.APPS -> SettingsFile.Way.APPS
            },
            senders = use.senders.toList(),
            apps = use.apps.toList(),
            declined = SettingsFile.Declined(use.declined.mapNotNull(RecipeUse::senderOf), use.declined.mapNotNull(RecipeUse::appOf)),
            details = use.details,
            original = use.original,
            once = use.once,
        )

        private fun read(r: SettingsFile.Recipe) = RecipeUse(
            id = r.id,
            rows = r.rows?.toCollection(LinkedHashSet()),
            way = when (r.way) {
                SettingsFile.Way.BOTH -> Way.BOTH
                SettingsFile.Way.TEXTS -> Way.TEXTS
                SettingsFile.Way.APPS -> Way.APPS
            },
            senders = r.senders.toCollection(LinkedHashSet()),
            apps = r.apps.toCollection(LinkedHashSet()),
            declined = (r.declined.senders.map(RecipeUse::sender) + r.declined.apps.map(RecipeUse::app)).toCollection(LinkedHashSet()),
            details = r.details,
            original = r.original,
            once = r.once,
        )

        private fun written(g: Given) =
            SettingsFile.Given(g.issue, g.at, g.app, g.name, g.title, g.text, g.named, g.secret, g.removalAsked, g.gone, g.source, g.from)

        private fun read(g: SettingsFile.Given) = Given(g.issue, g.at, g.app, g.name, g.title, g.text, g.named, g.secret, g.removalAsked, g.gone, g.source, g.from)
    }
}
