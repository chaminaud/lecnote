package fr.lecnote

import android.app.Application
import fr.lecnote.audio.SoundEngine
import fr.lecnote.data.SettingsRepository
import fr.lecnote.data.StatsRepository
import fr.lecnote.input.MidiInput
import fr.lecnote.input.NoteInput
import fr.lecnote.input.PitchDetector
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

class LecNoteApplication : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var stats: StatsRepository
        private set
    lateinit var sound: SoundEngine
        private set
    lateinit var midi: MidiInput
        private set
    lateinit var mic: PitchDetector
        private set

    private val _noteInputs = MutableSharedFlow<NoteInput>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** Notes jouées sur un clavier MIDI ou entendues au micro. */
    val noteInputs: SharedFlow<NoteInput> get() = _noteInputs

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        stats = StatsRepository(this)
        sound = SoundEngine(this)
        sound.preload(36..96)
        midi = MidiInput(this, _noteInputs)
        mic = PitchDetector(_noteInputs)
    }
}
