package io.github.pickrelay

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.pickrelay.app.PickApp
import io.github.pickrelay.app.Prefs
import io.github.pickrelay.app.World

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        // Before Android 13 the app keeps the chosen language itself.
        super.attachBaseContext(Prefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val world = World(prefs = Prefs(this), onLanguageChanged = { if (Prefs.restartsItself.not()) recreate() })
        setContent { PickApp(world = world) }
    }
}
