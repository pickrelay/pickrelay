package io.github.pickrelay.relay

/**
 * Changing what the person chose, one sender or one app at a time, for the screens with a "send" switch on every
 * line. What a switch shows is always what [Chooser] decides, so the two cannot disagree.
 *
 * With "only chosen" a switch puts the sender or app on the chosen list or takes it off; with "all" it takes it off
 * the list of the ones left out, or puts it there.
 */
object Choices {
    /**
     * Texts from [sender] are sent, or not. Turning one on while texts are off turns them on as "only chosen": the
     * person just chose one. A sender is stored once, however it is written ([Senders.same]).
     */
    fun sender(settings: Settings, sender: String, send: Boolean): Settings {
        val t = settings.texts
        val name = sender.trim()
        if (name.isEmpty()) return settings
        val without = { list: Set<String> -> list.filterNotTo(LinkedHashSet()) { Senders.same(it, name) } }
        val with = { list: Set<String> -> if (Senders.inList(name, list)) list else list + name }
        val texts = when (t.mode) {
            Mode.ALL -> t.copy(skipped = if (send) without(t.skipped) else with(t.skipped))
            Mode.PICKED -> t.copy(picked = if (send) with(t.picked) else without(t.picked))
            Mode.OFF -> if (send) t.copy(mode = Mode.PICKED, picked = with(t.picked)) else t.copy(picked = without(t.picked))
        }
        return if (texts == t) settings else settings.copy(texts = texts)
    }

    /** Notifications of the app [pkg] are sent, or not; as [sender] for texts. */
    fun app(settings: Settings, pkg: String, send: Boolean): Settings {
        val a = settings.apps
        val apps = when (a.mode) {
            Mode.ALL -> a.copy(skipped = if (send) a.skipped - pkg else a.skipped + pkg)
            Mode.PICKED -> a.copy(picked = if (send) a.picked + pkg else a.picked - pkg)
            Mode.OFF -> if (send) a.copy(mode = Mode.PICKED, picked = a.picked + pkg) else a.copy(picked = a.picked - pkg)
        }
        return if (apps == a) settings else settings.copy(apps = apps)
    }
}

/**
 * A sender that texts came from lately, for the list to choose senders from. No words of any text.
 *
 * @param sender how the newest of its texts writes it
 * @param texts how many texts came from it
 * @param lastAt when the newest came
 */
data class RecentSender(val sender: String, val texts: Int, val lastAt: Long)

object RecentSenders {
    /**
     * Counts texts by sender. [texts]: the sender of each text and when it came, in any order. One sender written in
     * several ways ([Senders.same]) is counted as one. The senders with the most texts come first, then the newest.
     */
    fun group(texts: List<Pair<String, Long>>): List<RecentSender> {
        class Group(var sender: String, var count: Int, var lastAt: Long)

        val groups = ArrayList<Group>()
        val byKey = HashMap<String, Group>()
        for ((raw, at) in texts) {
            val sender = raw.trim()
            if (sender.isEmpty()) continue
            val key = Senders.key(sender)
            // Equal keys are always the same sender; a number written with and without its country code has two.
            val group = byKey[key] ?: groups.firstOrNull { Senders.same(it.sender, sender) }?.also { byKey[key] = it }
            if (group == null) {
                Group(sender, 1, at).also { groups += it; byKey[key] = it }
            } else {
                group.count++
                if (at > group.lastAt) {
                    group.lastAt = at
                    group.sender = sender
                }
            }
        }
        return groups
            .sortedWith(compareByDescending<Group> { it.count }.thenByDescending { it.lastAt }.thenBy { it.sender })
            .map { RecentSender(it.sender, it.count, it.lastAt) }
    }
}
