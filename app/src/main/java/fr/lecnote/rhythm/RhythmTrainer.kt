package fr.lecnote.rhythm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.lecnote.audio.SoundEngine
import fr.lecnote.data.RhythmSetup
import fr.lecnote.data.StatsRepository
import fr.lecnote.music.Clef
import fr.lecnote.music.RhythmExercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class RhythmPhase { IDLE, COUNT_IN, PLAYING, LISTEN_COUNT_IN, LISTENING, RESULT }

/**
 * Lecture d'un rythme programmée sur l'horloge audio : décompte, métronome, et éventuellement les notes.
 * Partagé par l'exercice de frappe et la dictée.
 */
class RhythmPlayer(private val sound: SoundEngine, private val tempo: Int) {
    var startFrame = 0L
        private set
    var countStart = 0L
        private set
    val nanosPerBeat get() = 60_000_000_000.0 / tempo
    val nanosPerTick get() = nanosPerBeat / RhythmExercise.TICKS_PER_BEAT
    private val beatFrames get() = sound.sampleRate * 60.0 / tempo

    /** Programme la lecture ; retourne la trame de fin. */
    fun schedule(ex: RhythmExercise, metronome: Boolean, playNotes: Boolean): Long {
        sound.cancelScheduled()
        val bf = beatFrames
        val tf = bf / RhythmExercise.TICKS_PER_BEAT
        val beats = ex.beatsPerMeasure
        countStart = sound.nowFrame(150)
        for (b in 0 until beats) sound.playClick(b == 0, countStart + (b * bf).toLong(), 0.7f)
        startFrame = countStart + (beats * bf).toLong()
        if (metronome) {
            for (b in 0 until ex.measures.size * beats) sound.playClick(b % beats == 0, startFrame + (b * bf).toLong(), 0.35f)
        }
        if (playNotes) {
            ex.onsets().zip(ex.onsetMidis()).forEach { (t, m) ->
                sound.playPiano(m ?: 72, startFrame + (t * tf).toLong(), 0.55f)
            }
        }
        return startFrame + (ex.totalTicks * tf).toLong()
    }

    fun beatFrame(b: Int) = countStart + (b * beatFrames).toLong()

    /** Position de lecture en ticks. */
    fun tickNow(): Double = (System.nanoTime() - sound.frameToNanos(startFrame)) / nanosPerTick

    fun stop() = sound.cancelScheduled()
}

/** Exercice de frappe : rythme seul (pavé) ou rythme et notes (clavier). */
class RhythmTrainer(
    val setup: RhythmSetup,
    private val stats: StatsRepository,
    private val sound: SoundEngine,
    private val scope: CoroutineScope,
    private val latencyMs: () -> Int,
) {
    private val generator = RhythmGenerator()
    private val player = RhythmPlayer(sound, setup.tempo)
    val pitched = setup.kind == RhythmKind.PITCHED
    private val clef: Clef? = if (pitched) (if (setup.bass) Clef.BASS else Clef.TREBLE) else null

    var exercise by mutableStateOf(generator.generate(setup.level, setup.beats, setup.measures, clef))
        private set
    var phase by mutableStateOf(RhythmPhase.IDLE)
        private set
    var score by mutableStateOf<RhythmScore?>(null)
        private set
    /** Nombre de temps restant dans le décompte (affichage). */
    var countIn by mutableStateOf(0)
        private set

    private val taps = ArrayList<Pair<Long, Int>>()
    private var job: Job? = null

    fun start() = run(listen = false)
    fun listen() = run(listen = true)

    private fun run(listen: Boolean) {
        job?.cancel()
        taps.clear()
        if (!listen) score = null
        val endFrame = player.schedule(exercise, metronome = setup.metronome || listen, playNotes = listen)
        val beats = setup.beats
        phase = if (listen) RhythmPhase.LISTEN_COUNT_IN else RhythmPhase.COUNT_IN
        job = scope.launch {
            for (b in 0 until beats) {
                countIn = beats - b
                waitUntil(sound.frameToNanos(player.beatFrame(b)))
            }
            waitUntil(sound.frameToNanos(player.startFrame))
            countIn = 0
            phase = if (listen) RhythmPhase.LISTENING else RhythmPhase.PLAYING
            // Laisse le temps d'une dernière frappe tardive.
            waitUntil(sound.frameToNanos(endFrame) + 300_000_000L)
            if (listen) {
                phase = if (score != null) RhythmPhase.RESULT else RhythmPhase.IDLE
            } else {
                evaluate()
            }
        }
    }

    private suspend fun waitUntil(nanos: Long) {
        val d = (nanos - System.nanoTime()) / 1_000_000
        if (d > 0) delay(d)
    }

    /**
     * Frappe de l'utilisateur, [nanos] sur l'horloge [System.nanoTime]. [midi] = touche jouée
     * (rythme et notes), [external] = vient d'un clavier MIDI (qui fait son propre son).
     */
    fun tap(nanos: Long, midi: Int = -1, external: Boolean = false) {
        val active = phase == RhythmPhase.COUNT_IN || phase == RhythmPhase.PLAYING
        if (!external) {
            if (pitched && midi >= 0) sound.playPiano(midi) else if (active) sound.playTap()
        }
        if (active) taps += nanos to midi
    }

    private fun evaluate() {
        val ref = sound.frameToNanos(player.startFrame)
        val lat = latencyMs()
        val expected = exercise.onsets().map { it * player.nanosPerTick / 1e6 + lat }
        val kept = taps.map { (it.first - ref) / 1e6 to it.second }.filter { it.first > -RhythmScorer.MAX_WINDOW_MS }
        val sc = RhythmScorer.score(
            expected, kept.map { it.first },
            expectedMidi = if (pitched) exercise.onsetMidis() else null,
            tapMidi = if (pitched) kept.map { it.second } else null,
        )
        score = sc
        phase = RhythmPhase.RESULT
        stats.addPractice((exercise.totalTicks * player.nanosPerTick / 1e6).toLong() + 3000)
        stats.recordRhythmSession("${setup.kind.name}:${setup.level.name}", "${setup.kind.label} · ${setup.level.label}",
            "${setup.beats}/4 · ${setup.tempo} BPM", sc.percent)
    }

    /** Position de lecture courante en ticks (null hors lecture). */
    fun cursorTick(): Double? {
        if (phase != RhythmPhase.PLAYING && phase != RhythmPhase.LISTENING) return null
        return player.tickNow().coerceIn(0.0, exercise.totalTicks.toDouble())
    }

    fun newExercise() {
        stop()
        exercise = generator.generate(setup.level, setup.beats, setup.measures, clef)
        score = null
        phase = RhythmPhase.IDLE
    }

    fun stop() {
        job?.cancel()
        player.stop()
        countIn = 0
        if (phase != RhythmPhase.RESULT) phase = if (score != null) RhythmPhase.RESULT else RhythmPhase.IDLE
    }
}

/** Dictée rythmique : écouter, puis choisir la bonne partition parmi 4. */
class DictationTrainer(
    val setup: RhythmSetup,
    private val stats: StatsRepository,
    private val sound: SoundEngine,
    private val scope: CoroutineScope,
) {
    private val generator = RhythmGenerator()
    private val player = RhythmPlayer(sound, setup.tempo)
    private val measures = setup.measures.coerceAtMost(2)

    var options by mutableStateOf<List<RhythmExercise>>(emptyList())
        private set
    var answerIndex by mutableStateOf(0)
        private set
    var chosen by mutableStateOf<Int?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var asked by mutableStateOf(0)
        private set
    var correct by mutableStateOf(0)
        private set

    private var job: Job? = null
    private var lastActivity = System.currentTimeMillis()

    init { next(autoplay = false) }

    fun next(autoplay: Boolean = true) {
        val (opts, idx) = generator.dictation(setup.level, setup.beats, measures)
        options = opts
        answerIndex = idx
        chosen = null
        if (autoplay) play()
    }

    fun play() {
        job?.cancel()
        val end = player.schedule(options[answerIndex], metronome = setup.metronome, playNotes = true)
        playing = true
        job = scope.launch {
            val d = (sound.frameToNanos(end) - System.nanoTime()) / 1_000_000
            if (d > 0) delay(d)
            playing = false
        }
    }

    fun choose(i: Int) {
        if (chosen != null) return
        chosen = i
        asked++
        val ok = i == answerIndex
        if (ok) correct++
        val now = System.currentTimeMillis()
        stats.addPractice((now - lastActivity).coerceIn(0, 30_000))
        lastActivity = now
    }

    /** Fin de l'écran : enregistre la session (une entrée d'historique pour toutes les dictées). */
    fun stop() {
        job?.cancel()
        player.stop()
        playing = false
        if (asked > 0) {
            stats.recordRhythmSession("DICTATION:${setup.level.name}", "Dictée · ${setup.level.label}",
                "$asked rythmes · ${setup.beats}/4 · ${setup.tempo} BPM", 100 * correct / asked)
            asked = 0
            correct = 0
        }
    }
}
