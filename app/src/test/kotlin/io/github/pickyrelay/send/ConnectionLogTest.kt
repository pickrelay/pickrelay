package io.github.pickyrelay.send

import android.app.Application
import android.content.Context
import io.github.pickyrelay.send.ConnectionLog.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The counts of the screen that tells where the app connects: by place, for the last 7 days. */
@RunWith(RobolectricTestRunner::class)
class ConnectionLogTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val day = 24L * 60 * 60 * 1000
    private val now = 20_000 * day + 5 * 60 * 60 * 1000

    @Before
    fun nothingCounted() {
        app.getSharedPreferences("connections", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun nothingCountedIsZero() {
        for (place in Place.entries) assertEquals(0, ConnectionLog.lately(app, place, now = now))
    }

    @Test
    fun eachPlaceIsCountedApart() {
        repeat(3) { ConnectionLog.count(app, Place.SERVER, now) }
        ConnectionLog.count(app, Place.RECIPES, now)
        assertEquals(3, ConnectionLog.lately(app, Place.SERVER, now = now))
        assertEquals(1, ConnectionLog.lately(app, Place.RECIPES, now = now))
        assertEquals(0, ConnectionLog.lately(app, Place.GIVE, now = now))
    }

    @Test
    fun onlyTheLastSevenDaysCount() {
        ConnectionLog.count(app, Place.SERVER, now - 7 * day)
        ConnectionLog.count(app, Place.SERVER, now - 6 * day)
        ConnectionLog.count(app, Place.SERVER, now - 6 * day)
        ConnectionLog.count(app, Place.SERVER, now - day)
        ConnectionLog.count(app, Place.SERVER, now)
        assertEquals("today and the six days before it", 4, ConnectionLog.lately(app, Place.SERVER, now = now))
        assertEquals(1, ConnectionLog.lately(app, Place.SERVER, days = 1, now = now))
        // A day later the oldest of them no longer counts.
        assertEquals(2, ConnectionLog.lately(app, Place.SERVER, now = now + day))
    }

    @Test
    fun oldDaysAreForgotten() {
        ConnectionLog.count(app, Place.SERVER, now - 30 * day)
        ConnectionLog.count(app, Place.GIVE, now - 20 * day)
        ConnectionLog.count(app, Place.SERVER, now)
        val kept = app.getSharedPreferences("connections", Context.MODE_PRIVATE).all
        assertEquals("only today is left: $kept", 1, kept.size)
        // Nothing but a number for a place and a day is ever stored.
        assertTrue(kept.keys.all { it.matches(Regex("[A-Z]+\\.\\d+")) } && kept.values.all { it is Int })
    }
}
