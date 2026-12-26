package io.github.pickyrelay

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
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
        setContent { PickApp(start = start, world = world) }
    }
}
