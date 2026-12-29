package io.github.pickyrelay

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.pickyrelay.app.Live
import io.github.pickyrelay.app.PickApp
import io.github.pickyrelay.app.Prefs
import io.github.pickyrelay.app.Route
import io.github.pickyrelay.app.World

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        // Before Android 13 the app keeps the chosen language itself.
        super.attachBaseContext(Prefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val live = Live.get(this)
        val world = World(prefs = Prefs(this), onLanguageChanged = { if (Prefs.restartsItself.not()) recreate() }, live = live)
        // What reads and sends comes up with the app, and follows the settings from then on. The quiet notification
        // is written in the app's language, so a change of the language gets here too (the screen is built anew).
        live.start()
        // The first screens are shown until home was reached once.
        val start = if (world.started) Route.Home() else Route.Main()
        setContent { PickApp(start = start, world = world, onDark = ::drawBars) }
    }

    /**
     * The clock and the signs of the phone's bars are dark on a light app and light on a dark one. Without this they
     * follow the phone's own setting, and cannot be seen when the person chose the other look for the app.
     */
    private fun drawBars(dark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { dark },
        )
    }

    private companion object {
        /** Behind the three buttons of older phones: the same two colours enableEdgeToEdge uses by itself. */
        val LightScrim = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val DarkScrim = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
