package io.github.pickyrelay.send

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Design §37: which news of the phone's network wakes the sender, and which only tells the state at the start. */
class NetworkWatchTest {
    @Test
    fun theFirstNewsOfTheNetworkAtTheStartIsNoChange() {
        val changes = NetworkChanges("wifi")
        assertFalse(changes.changed("wifi", nowUsable = true))
        // The same again, or the same without the internet, is no change either.
        assertFalse(changes.changed("wifi", nowUsable = true))
        assertFalse(changes.changed("wifi", nowUsable = false))
    }

    @Test
    fun theNetworkAtTheStartGettingThroughToTheInternetIsAChange() {
        // Behind a Wi-Fi sign-in page at the start, then signed in.
        val changes = NetworkChanges("wifi")
        assertFalse(changes.changed("wifi", nowUsable = false))
        assertTrue(changes.changed("wifi", nowUsable = true))
        assertFalse(changes.changed("wifi", nowUsable = true))
    }

    @Test
    fun theFirstNetworkAfterAStartWithoutOneIsAChange() {
        // Even one that does not get through to the internet: a Wi-Fi at home without internet still reaches a server
        // inside the home.
        assertTrue(NetworkChanges<String>(null).changed("home-wifi", nowUsable = false))
        assertTrue(NetworkChanges<String>(null).changed("mobile", nowUsable = true))
    }

    @Test
    fun anotherNetworkThanTheOneAtTheStartIsAChange() {
        // The phone moved to another network between the start and the first news.
        assertTrue(NetworkChanges("mobile").changed("wifi", nowUsable = true))
        assertTrue(NetworkChanges("mobile").changed("wifi", nowUsable = false))
    }

    @Test
    fun anotherNetworkLaterIsAChange() {
        val changes = NetworkChanges("mobile")
        assertFalse(changes.changed("mobile", nowUsable = true))
        assertTrue(changes.changed("wifi", nowUsable = false))
        assertTrue(changes.changed("mobile", nowUsable = true))
    }

    @Test
    fun theSameNetworkBackAfterItWasLostIsAChange() {
        val changes = NetworkChanges("wifi")
        assertFalse(changes.changed("wifi", nowUsable = true))
        changes.lost("wifi")
        assertTrue(changes.changed("wifi", nowUsable = true))
    }

    @Test
    fun anotherNetworkLostChangesNothing() {
        val changes = NetworkChanges("wifi")
        assertFalse(changes.changed("wifi", nowUsable = true))
        changes.lost("mobile")
        assertFalse(changes.changed("wifi", nowUsable = true))
    }
}
