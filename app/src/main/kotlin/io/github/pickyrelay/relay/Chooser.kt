package io.github.pickyrelay.relay

/** Where an alert came from. */
enum class Via { TEXT, APP }

/** Why an alert was not sent. */
enum class Skip {
    /** A text from a sender that was not chosen. Its words were not opened. */
    NOT_SENDER,

    /** A notification of an app that was not chosen. */
    NOT_APP,

    /** A notification of an app that was not chosen, whose words Android hid (seen because keeping is on). */
    HIDDEN,

    /** Nothing to send it to: the person started without a server. App notifications are kept if keeping is on. */
    NO_DESTINATION,

    /**
     * The sender or the app is chosen, but not this kind of alert: no recipe in use wants it (the recipe's filter), or
     * the app sends only the titles the person chose and this is another one.
     */
    NOT_KIND,

    /**
     * The same transaction came the other way already (as a text and as an app notification), and the recipe sends it
     * once.
     */
    DUPLICATE,

    /**
     * It waited on the list, but can never be read on this phone again (the key it was wrapped with is gone), so it
     * left the list unsent.
     */
    UNREADABLE,
}

/**
 * What happens to one alert.
 *
 * @param send it goes on the list to send
 * @param keep (app notifications) it is kept on this phone
 * @param skip why it was not sent; null when it is sent
 */
data class Decision(val send: Boolean, val keep: Boolean, val skip: Skip?)

/**
 * Decides what happens to a text or a notification, from what the person chose. Only the sender or the app is
 * needed: the words are opened after this, and only when the alert is sent or kept.
 */
object Chooser {
    /**
     * Whether texts from [sender] are opened and sent: with "only chosen", the senders chosen by hand and the ones a
     * recipe in use reads.
     */
    fun textChosen(settings: Settings, sender: String): Boolean = when (settings.texts.mode) {
        Mode.OFF -> false
        Mode.PICKED -> textByHand(settings, sender) || settings.recipes.any { Senders.inList(sender, it.senders) }
        Mode.ALL -> !Senders.inList(sender, settings.texts.skipped)
    }

    /** Whether notifications of the app [pkg] are sent; as [textChosen]. */
    fun appChosen(settings: Settings, pkg: String): Boolean = when (settings.apps.mode) {
        Mode.OFF -> false
        Mode.PICKED -> appByHand(settings, pkg) || settings.recipes.any { pkg in it.apps }
        Mode.ALL -> pkg !in settings.apps.skipped
    }

    /**
     * The senders whose texts are read while "only chosen" is on: the ones chosen by hand, then the ones the recipes
     * in use read, each once. What the screens count and list.
     */
    fun chosenSenders(settings: Settings): List<String> {
        val all = ArrayList<String>(settings.texts.picked)
        for (use in settings.recipes) for (sender in use.senders) if (!Senders.inList(sender, all)) all += sender
        return all
    }

    /** The apps whose notifications are read while "only chosen" is on; as [chosenSenders]. */
    fun chosenApps(settings: Settings): Set<String> = settings.recipes.fold(LinkedHashSet(settings.apps.picked)) { all, use -> all.apply { addAll(use.apps) } }

    /**
     * Whether texts from [sender] go whatever a recipe makes of them: the person chose the sender by hand, or reads all
     * texts. False for a sender that only a recipe brought: then only what the recipe wants is sent (relay/Sorting).
     */
    fun textByHand(settings: Settings, sender: String): Boolean = chosen(settings.texts) { Senders.inList(sender, it) }

    /** As [textByHand], for the notifications of the app [pkg]. */
    fun appByHand(settings: Settings, pkg: String): Boolean = chosen(settings.apps) { pkg in it }

    fun forText(settings: Settings, sender: String): Decision = when {
        !textChosen(settings, sender) -> Decision(send = false, keep = false, skip = Skip.NOT_SENDER)
        // A text stays in the phone's inbox: nothing to keep, it can still be sent once there is a server.
        settings.destination == null -> Decision(send = false, keep = false, skip = Skip.NO_DESTINATION)
        else -> Decision(send = true, keep = false, skip = null)
    }

    fun forApp(settings: Settings, pkg: String): Decision {
        val keep = settings.keep.on
        return when {
            !appChosen(settings, pkg) -> Decision(send = false, keep = keep, skip = Skip.NOT_APP)
            settings.destination == null -> Decision(send = false, keep = keep, skip = Skip.NO_DESTINATION)
            else -> Decision(send = true, keep = keep, skip = null)
        }
    }

    /** Whether any notification needs to be opened at all: one that may be sent, or keeping is on. */
    fun readsApps(settings: Settings): Boolean = settings.apps.mode != Mode.OFF || settings.keep.on

    private inline fun chosen(reading: Reading, inList: (Set<String>) -> Boolean): Boolean = when (reading.mode) {
        Mode.OFF -> false
        Mode.PICKED -> inList(reading.picked)
        Mode.ALL -> !inList(reading.skipped)
    }
}
