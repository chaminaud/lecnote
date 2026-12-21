package fr.lecnote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import fr.lecnote.ui.LecNoteApp
import fr.lecnote.ui.theme.LecNoteTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as LecNoteApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LecNoteTheme { LecNoteApp(app) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.sound.volume = app.settings.settings.value.volume
        app.sound.start()
        app.midi.start()
    }

    override fun onStop() {
        app.sound.stop()
        app.midi.stop()
        app.stats.flush()
        super.onStop()
    }
}
