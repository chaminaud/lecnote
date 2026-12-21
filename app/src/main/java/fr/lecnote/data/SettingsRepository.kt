package fr.lecnote.data

import android.content.Context
import fr.lecnote.music.ClefMode
import fr.lecnote.music.KeySignature
import fr.lecnote.music.NoteNaming
import fr.lecnote.notes.KeyChoice
import fr.lecnote.notes.NoteKind
import fr.lecnote.notes.SessionMode
import fr.lecnote.rhythm.RhythmKind
import fr.lecnote.rhythm.RhythmLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val naming: NoteNaming = NoteNaming.LATIN,
    val showKeyNames: Boolean = false,
    val volume: Float = 0.8f,
    val haptics: Boolean = true,
    /** Compensation de la latence écran tactile + audio, en ms (ajoutée aux attaques attendues). */
    val latencyMs: Int = 0,
    val dailyGoalMin: Int = 10,
    /** Écoute d'un piano acoustique par le micro. */
    val micEnabled: Boolean = false,
    /** Micro : accepte la bonne note à l'octave près (la détection d'octave est parfois incertaine). */
    val micOctaveTolerant: Boolean = true,
    /** Joue aussi le son de l'appli pour les notes reçues d'un clavier MIDI. */
    val midiEcho: Boolean = false,
)

/** Derniers choix de l'écran de configuration « notes ». */
data class NoteSetup(
    val mode: ClefMode = ClefMode.TREBLE,
    val ledger: Int = 1,            // -1 = tessiture personnalisée
    val customLow: Int = 0,
    val customHigh: Int = 0,
    val accidentals: Boolean = false,
    val sound: Boolean = true,
    val count: Int = 20,
    val kind: NoteKind = NoteKind.SINGLE,
    val session: SessionMode = SessionMode.COUNT,
    /** Armure : [KEY_NONE], [KEY_RANDOM] ou nombre de quintes (-4..4). */
    val key: Int = KEY_NONE,
    val timeLimitSec: Int = 60,
) {
    val keyChoice: KeyChoice get() = when (key) {
        KEY_NONE -> KeyChoice.NONE
        KEY_RANDOM -> KeyChoice(null, true)
        else -> KeyChoice(KeySignature(key), false)
    }

    companion object {
        const val KEY_NONE = 99
        const val KEY_RANDOM = 100
    }
}

data class RhythmSetup(
    val level: RhythmLevel = RhythmLevel.L1,
    val beats: Int = 4,
    val tempo: Int = 70,
    val measures: Int = 2,
    val metronome: Boolean = true,
    val kind: RhythmKind = RhythmKind.TAP,
    /** Clé pour le rythme avec notes : false = Sol, true = Fa. */
    val bass: Boolean = false,
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun loadSettings() = Settings(
        naming = enumOr(prefs.getString("naming", null), NoteNaming.LATIN),
        showKeyNames = prefs.getBoolean("showKeyNames", false),
        volume = prefs.getFloat("volume", 0.8f),
        haptics = prefs.getBoolean("haptics", true),
        latencyMs = prefs.getInt("latencyMs", 0),
        dailyGoalMin = prefs.getInt("dailyGoalMin", 10),
        micEnabled = prefs.getBoolean("micEnabled", false),
        micOctaveTolerant = prefs.getBoolean("micOctave", true),
        midiEcho = prefs.getBoolean("midiEcho", false),
    )

    fun update(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit()
            .putString("naming", s.naming.name)
            .putBoolean("showKeyNames", s.showKeyNames)
            .putFloat("volume", s.volume)
            .putBoolean("haptics", s.haptics)
            .putInt("latencyMs", s.latencyMs)
            .putInt("dailyGoalMin", s.dailyGoalMin)
            .putBoolean("micEnabled", s.micEnabled)
            .putBoolean("micOctave", s.micOctaveTolerant)
            .putBoolean("midiEcho", s.midiEcho)
            .apply()
    }

    fun noteSetup() = NoteSetup(
        mode = enumOr(prefs.getString("n.mode", null), ClefMode.TREBLE),
        ledger = prefs.getInt("n.ledger", 1),
        customLow = prefs.getInt("n.low", 0),
        customHigh = prefs.getInt("n.high", 0),
        accidentals = prefs.getBoolean("n.acc", false),
        sound = prefs.getBoolean("n.sound", true),
        count = prefs.getInt("n.count", 20),
        kind = enumOr(prefs.getString("n.kind", null), NoteKind.SINGLE),
        session = enumOr(prefs.getString("n.session", null), SessionMode.COUNT),
        key = prefs.getInt("n.key", NoteSetup.KEY_NONE),
        timeLimitSec = prefs.getInt("n.time", 60),
    )

    fun saveNoteSetup(s: NoteSetup) {
        prefs.edit()
            .putString("n.mode", s.mode.name)
            .putInt("n.ledger", s.ledger)
            .putInt("n.low", s.customLow)
            .putInt("n.high", s.customHigh)
            .putBoolean("n.acc", s.accidentals)
            .putBoolean("n.sound", s.sound)
            .putInt("n.count", s.count)
            .putString("n.kind", s.kind.name)
            .putString("n.session", s.session.name)
            .putInt("n.key", s.key)
            .putInt("n.time", s.timeLimitSec)
            .apply()
    }

    fun rhythmSetup() = RhythmSetup(
        level = enumOr(prefs.getString("r.level", null), RhythmLevel.L1),
        beats = prefs.getInt("r.beats", 4),
        tempo = prefs.getInt("r.tempo", 70),
        measures = prefs.getInt("r.measures", 2),
        metronome = prefs.getBoolean("r.metro", true),
        kind = enumOr(prefs.getString("r.kind", null), RhythmKind.TAP),
        bass = prefs.getBoolean("r.bass", false),
    )

    fun saveRhythmSetup(s: RhythmSetup) {
        prefs.edit()
            .putString("r.level", s.level.name)
            .putInt("r.beats", s.beats)
            .putInt("r.tempo", s.tempo)
            .putInt("r.measures", s.measures)
            .putBoolean("r.metro", s.metronome)
            .putString("r.kind", s.kind.name)
            .putBoolean("r.bass", s.bass)
            .apply()
    }

    fun chordLevel() = prefs.getInt("chord.level", 1)
    fun setChordLevel(level: Int) = prefs.edit().putInt("chord.level", level).apply()

    fun progressionLevel(mode: ClefMode) = prefs.getInt("prog.${mode.name}", 0)
    fun setProgressionLevel(mode: ClefMode, level: Int) = prefs.edit().putInt("prog.${mode.name}", level).apply()

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
