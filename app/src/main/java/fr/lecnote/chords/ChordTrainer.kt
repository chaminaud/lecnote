package fr.lecnote.chords

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.lecnote.audio.SoundEngine
import fr.lecnote.data.StatsRepository
import fr.lecnote.music.Chord
import fr.lecnote.music.ChordQuality
import fr.lecnote.music.Clef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

data class ChordConfig(
    val exercise: ChordExercise,
    val level: Int,
    /** Types imposés (« s'entraîner » depuis une leçon) ; null = ceux du niveau. */
    val only: List<ChordQuality>? = null,
    val count: Int = 10,
) {
    val qualities get() = only ?: ChordQuality.forLevel(level)
}

data class ChordState(
    val chord: Chord,
    val clef: Clef = Clef.TREBLE,
    val number: Int = 1,
    val answered: Int = 0,
    val correctFirstTry: Int = 0,
    val streak: Int = 0,
    val wrong: Boolean = false,
    val solved: Boolean = false,
    /** Jouer : touches retenues (justes). */
    val selected: Set<Int> = emptySet(),
    val pressedWrong: Int? = null,
    val reveal: Boolean = false,
    val message: String? = null,
    /** Nommer : propositions ; À l'oreille : (non utilisé). */
    val options: List<Chord> = emptyList(),
    val chosen: Int? = null,
    val finished: Boolean = false,
) {
    val percent get() = if (answered == 0) 0 else 100 * correctFirstTry / answered
}

class ChordTrainer(
    val config: ChordConfig,
    private val stats: StatsRepository,
    private val sound: SoundEngine,
    private val scope: CoroutineScope,
    private val playSound: Boolean = true,
) {
    private val random = Random.Default
    private val generator = ChordGenerator(config.level, config.qualities, random)
    private var job: Job? = null
    private var lastActivity = System.currentTimeMillis()

    /** Types proposés à l'oreille. */
    val earChoices: List<ChordQuality> = config.qualities

    var state by mutableStateOf(newQuestion(null, 1))
        private set

    init { if (config.exercise == ChordExercise.EAR) scope.launch { delay(400); playBlock() } }

    private fun weight(q: ChordQuality): Double {
        val c = stats.stats.value.chordQualities["${config.exercise.name}:${q.name}"]
        return 1.0 + 2.0 * (c?.errorRate ?: 0.0)
    }

    private fun newQuestion(prev: Chord?, number: Int): ChordState {
        val clef = if (config.exercise == ChordExercise.NAME && random.nextInt(3) == 0) Clef.BASS else Clef.TREBLE
        val chord = generator.next(prev, clef, ::weight)
        val options = if (config.exercise == ChordExercise.NAME) generator.nameOptions(chord) else emptyList()
        return ChordState(chord = chord, clef = clef, number = number, options = options)
    }

    private fun track() {
        val now = System.currentTimeMillis()
        stats.addPractice((now - lastActivity).coerceIn(0, 30_000))
        lastActivity = now
    }

    // ---- Son ----

    fun playBlock(chord: Chord = state.chord) {
        val f = sound.nowFrame(20)
        ChordGenerator.keyboardVoicing(chord).forEach { sound.playPiano(it, f, 0.42f) }
    }

    fun playArpeggio(chord: Chord = state.chord) {
        val f = sound.nowFrame(20)
        val step = sound.framesForMs(320.0)
        val v = ChordGenerator.keyboardVoicing(chord)
        v.forEachIndexed { i, m -> sound.playPiano(m, f + i * step, 0.5f) }
        v.forEach { sound.playPiano(it, f + v.size * step + step, 0.38f) }
    }

    // ---- Jouer ----

    fun onKey(midi: Int, external: Boolean = false) {
        if (playSound && !external) sound.playPiano(midi)
        val s = state
        if (config.exercise != ChordExercise.PLAY || s.solved || s.finished) return
        track()
        val pc = Math.floorMod(midi, 12)
        val chordPcs = s.chord.pitchClasses
        if (pc in chordPcs) {
            if (s.selected.any { Math.floorMod(it, 12) == pc }) return
            val sel = s.selected + midi
            if (sel.map { Math.floorMod(it, 12) }.toSet() == chordPcs) {
                val bassPc = Math.floorMod(s.chord.bass.midi, 12)
                if (s.chord.inversion > 0 && Math.floorMod(sel.min(), 12) != bassPc) {
                    // Bonnes notes mais mauvaise basse : on recommence.
                    state = s.copy(selected = emptySet(), wrong = true, reveal = true,
                        message = "Bonnes notes, mais la basse (la note la plus grave) doit être la ${basseRole(s.chord)}")
                    return
                }
                solve(s.copy(selected = sel))
            } else {
                state = s.copy(selected = sel)
            }
        } else {
            state = s.copy(pressedWrong = midi, wrong = true, reveal = true)
            job?.cancel()
            job = scope.launch { delay(450); state = state.copy(pressedWrong = null) }
        }
    }

    /** Efface la sélection (pour recommencer l'accord). */
    fun clearSelection() { state = state.copy(selected = emptySet()) }

    private fun basseRole(c: Chord) = when (c.inversion) { 1 -> "tierce"; 2 -> "quinte"; else -> "septième" }

    // ---- Nommer / à l'oreille ----

    fun choose(i: Int) {
        val s = state
        if (s.solved || s.finished) return
        track()
        val ok = when (config.exercise) {
            ChordExercise.NAME -> s.options[i] == s.chord
            ChordExercise.EAR -> earChoices[i] == s.chord.quality
            ChordExercise.PLAY -> false
        }
        if (config.exercise == ChordExercise.NAME) playBlock()
        val s2 = s.copy(chosen = i, wrong = !ok)
        solve(s2)
    }

    private fun solve(s: ChordState) {
        val first = !s.wrong
        stats.recordChord(config.exercise.name, s.chord.quality.name, first)
        state = s.copy(
            solved = true,
            answered = s.answered + 1,
            correctFirstTry = s.correctFirstTry + if (first) 1 else 0,
            streak = if (first) s.streak + 1 else 0,
            reveal = !first,
            message = null,
        )
        if (config.exercise == ChordExercise.PLAY) {
            playBlock(s.chord)
            if (first) {
                job?.cancel()
                job = scope.launch { delay(1100); next() }
            }
        }
    }

    fun next() {
        val s = state
        if (!s.solved) return
        if (config.count > 0 && s.answered >= config.count) {
            finish()
            return
        }
        state = newQuestion(s.chord, s.number + 1).copy(
            answered = s.answered, correctFirstTry = s.correctFirstTry, streak = s.streak,
        )
        if (config.exercise == ChordExercise.EAR) playBlock()
    }

    fun finish() {
        job?.cancel()
        val s = state
        if (s.finished) return
        if (s.answered > 0) {
            stats.recordChordSession("${config.exercise.name}:L${config.level}", "${config.exercise.label} · niveau ${config.level}", s.answered, s.percent)
        }
        state = s.copy(finished = true)
    }

    fun restart() {
        job?.cancel()
        state = newQuestion(null, 1)
        if (config.exercise == ChordExercise.EAR) playBlock()
    }
}
