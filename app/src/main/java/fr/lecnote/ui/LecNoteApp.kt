package fr.lecnote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import fr.lecnote.LecNoteApplication
import fr.lecnote.data.RhythmSetup
import fr.lecnote.notes.NoteConfig
import fr.lecnote.ui.screens.HomeScreen
import fr.lecnote.ui.screens.NoteSetupScreen
import fr.lecnote.ui.screens.NoteTrainingScreen
import fr.lecnote.ui.screens.RhythmSetupScreen
import fr.lecnote.ui.screens.RhythmTrainingScreen
import fr.lecnote.ui.screens.SettingsScreen
import fr.lecnote.ui.screens.StatsScreen

sealed interface Screen {
    data object Home : Screen
    data object NoteSetup : Screen
    data class NoteTraining(val config: NoteConfig, val sound: Boolean) : Screen
    data object RhythmSetup : Screen
    data class RhythmTraining(val setup: fr.lecnote.data.RhythmSetup) : Screen
    data object ChordHome : Screen
    data class ChordLesson(val id: String) : Screen
    data class ChordTraining(val config: fr.lecnote.chords.ChordConfig) : Screen
    data object Stats : Screen
    data object Settings : Screen
}

@Composable
fun LecNoteApp(app: LecNoteApplication) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    fun go(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.size > 1) { back() }

    when (val screen = stack.last()) {
        Screen.Home -> HomeScreen(
            app = app,
            onNotes = { go(Screen.NoteSetup) },
            onRhythm = { go(Screen.RhythmSetup) },
            onChords = { go(Screen.ChordHome) },
            onStats = { go(Screen.Stats) },
            onSettings = { go(Screen.Settings) },
        )
        Screen.NoteSetup -> NoteSetupScreen(app, onBack = ::back) { config, sound ->
            go(Screen.NoteTraining(config, sound))
        }
        is Screen.NoteTraining -> NoteTrainingScreen(app, screen.config, screen.sound, onBack = ::back)
        Screen.RhythmSetup -> RhythmSetupScreen(app, onBack = ::back) { setup: RhythmSetup ->
            go(Screen.RhythmTraining(setup))
        }
        is Screen.RhythmTraining -> RhythmTrainingScreen(app, screen.setup, onBack = ::back)
        Screen.ChordHome -> fr.lecnote.ui.screens.ChordHomeScreen(
            app, onBack = ::back,
            onLesson = { go(Screen.ChordLesson(it)) },
            onExercise = { go(Screen.ChordTraining(it)) },
        )
        is Screen.ChordLesson -> fr.lecnote.ui.screens.ChordLessonScreen(app, screen.id, onBack = ::back) { go(Screen.ChordTraining(it)) }
        is Screen.ChordTraining -> fr.lecnote.ui.screens.ChordTrainingScreen(app, screen.config, onBack = ::back)
        Screen.Stats -> StatsScreen(app, onBack = ::back)
        Screen.Settings -> SettingsScreen(app, onBack = ::back)
    }
}
