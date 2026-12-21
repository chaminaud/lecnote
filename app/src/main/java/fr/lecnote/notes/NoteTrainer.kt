package fr.lecnote.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.lecnote.audio.SoundEngine
import fr.lecnote.data.SettingsRepository
import fr.lecnote.data.StatsRepository
import fr.lecnote.music.NoteNaming
import fr.lecnote.music.Pitch
import fr.lecnote.ui.keyboard.keyboardWhiteRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class KeyFeedback { CORRECT, WRONG }

data class NoteTrainerState(
    val question: NoteQuestion,
    val number: Int = 1,
    val answered: Int = 0,
    val correctFirstTry: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val totalMs: Long = 0,
    val wrongThisQuestion: Boolean = false,
    val pressed: Pair<Int, KeyFeedback>? = null,
    /** Indices (dans question.pitches) des notes déjà trouvées. */
    val found: Set<Int> = emptySet(),
    /** Indices des notes sur lesquelles une erreur a été faite (mélodie). */
    val missedIdx: Set<Int> = emptySet(),
    /** Touches à montrer après une erreur (clignotent). */
    val reveal: Set<Int> = emptySet(),
    val noteSolved: Boolean = false,
    val finished: Boolean = false,
    val remainingSec: Int? = null,
    val message: String? = null,
    val timedRecord: Boolean = false,
    val timedBest: Int = 0,
    val progressionSize: Int = 0,
) {
    val percent get() = if (answered == 0) 0 else 100 * correctFirstTry / answered
    val meanMs get() = if (correctFirstTry == 0) 0L else totalMs / correctFirstTry
    /** Prochaine note attendue d'une mélodie. */
    val melodyIndex get() = found.size
}

/** Logique d'une session de lecture : notes seules, intervalles, accords ou mélodies. */
class NoteTrainer(
    private val baseConfig: NoteConfig,
    private val stats: StatsRepository,
    private val settings: SettingsRepository,
    private val sound: SoundEngine,
    private val scope: CoroutineScope,
    private val playSound: Boolean,
) {
    private var progressionLevel = settings.progressionLevel(baseConfig.mode)
    private val progressionOrder = NoteGenerator.progressionOrder(baseConfig.mode)

    var config: NoteConfig = buildConfig()
        private set
    private var generator = NoteGenerator(config)
    private val sessionErrors = HashMap<Candidate, Int>()
    private var shownAt = System.currentTimeMillis()
    private var lastActivity = System.currentTimeMillis()
    private var job: Job? = null
    private var timerJob: Job? = null
    /** Fenêtre glissante (réussite du 1er coup, temps) pour la progression guidée. */
    private val window = ArrayDeque<Pair<Boolean, Long>>()

    /** Clavier : tessiture + 2 touches blanches de chaque côté pour ne pas trahir les extrêmes. */
    var keyboardRange: IntRange = computeKeyboard()
        private set

    var state by mutableStateOf(NoteTrainerState(nextQuestion(null)))
        private set

    init {
        startTimer()
        if (config.session == SessionMode.PROGRESSION) state = state.copy(progressionSize = config.pool!!.size)
    }

    private fun buildConfig(): NoteConfig {
        if (baseConfig.session != SessionMode.PROGRESSION) return baseConfig
        val n = (NoteGenerator.landmarks(baseConfig.mode).size + progressionLevel).coerceAtMost(progressionOrder.size)
        val pool = progressionOrder.take(n).flatMap { d -> baseConfig.mode.stavesFor(d).map { it to Pitch(d) } }
        // Plage = toute la progression, pour garder un clavier stable d'un niveau à l'autre.
        return baseConfig.copy(pool = pool, range = progressionOrder.min()..progressionOrder.max(), keys = KeyChoice.NONE, accidentals = false)
    }

    private fun computeKeyboard(): IntRange {
        val midis = if (baseConfig.session == SessionMode.PROGRESSION)
            progressionOrder.min().let { Pitch(it).midi }..progressionOrder.max().let { Pitch(it).midi }
        else generator.midiRange
        val r = keyboardWhiteRange(midis.first, midis.last)
        var lo = r.first
        var hi = r.last
        repeat(2) { lo--; while (Pitch.isBlackKey(lo)) lo-- }
        repeat(2) { hi++; while (Pitch.isBlackKey(hi)) hi++ }
        return lo..hi
    }

    private fun noteKey(c: Candidate) = stats.noteKey(config.mode, c.clef.name, c.pitch.diatonic, c.pitch.accidental)
    private fun candidateOf(q: NoteQuestion) = Candidate(q.clef, q.pitch)

    private fun nextQuestion(prev: NoteQuestion?): NoteQuestion {
        val counters = stats.stats.value.notes
        val newest = if (config.session == SessionMode.PROGRESSION && progressionLevel > 0)
            progressionOrder.getOrNull(NoteGenerator.landmarks(config.mode).size + progressionLevel - 1) else null
        return generator.next(
            prev,
            errorRate = { c ->
                val persistent = counters[noteKey(c)]?.errorRate ?: 0.0
                val session = (sessionErrors[c] ?: 0).coerceAtMost(3) / 3.0
                maxOf(persistent, session)
            },
            boost = { c -> if (c.pitch.diatonic == newest) 2.5 else 1.0 },
        ).also { shownAt = System.currentTimeMillis() }
    }

    private fun startTimer() {
        if (config.session != SessionMode.TIMED) return
        timerJob = scope.launch {
            var left = config.timeLimitSec
            while (left > 0) {
                state = state.copy(remainingSec = left)
                delay(1000)
                left--
            }
            state = state.copy(remainingSec = 0)
            finish()
        }
    }

    private fun trackPractice() {
        val now = System.currentTimeMillis()
        stats.addPractice((now - lastActivity).coerceIn(0, 20_000))
        lastActivity = now
    }

    /** Midis encore attendus (pour l'entrée micro à l'octave près). */
    fun expectedMidis(): List<Int> {
        val s = state
        val m = s.question.midis
        return if (config.kind == NoteKind.MELODY) listOfNotNull(m.getOrNull(s.melodyIndex))
        else m.filterIndexed { i, _ -> i !in s.found }
    }

    fun onKey(midi: Int, external: Boolean = false) {
        if (playSound && !external) sound.playPiano(midi)
        val s = state
        if (s.finished || s.noteSolved) return
        trackPractice()
        val midis = s.question.midis
        val hitIdx: Int? = if (config.kind == NoteKind.MELODY) {
            s.melodyIndex.takeIf { midis.getOrNull(it) == midi }
        } else {
            midis.indices.firstOrNull { midis[it] == midi && it !in s.found }
        }
        when {
            hitIdx != null -> {
                val found = s.found + hitIdx
                if (found.size == midis.size) solved(s, midi, found) else {
                    state = s.copy(found = found, pressed = midi to KeyFeedback.CORRECT, reveal = s.reveal - midi)
                    flashReset()
                }
            }
            config.kind != NoteKind.MELODY && midi in midis -> {} // note déjà trouvée : on ignore
            else -> wrong(s, midi)
        }
    }

    private fun solved(s: NoteTrainerState, midi: Int, found: Set<Int>) {
        val ms = System.currentTimeMillis() - shownAt
        val first = !s.wrongThisQuestion
        val single = config.kind == NoteKind.SINGLE
        stats.recordNote(config.mode, if (single) noteKey(candidateOf(s.question)) else null, first, ms)
        val streak = if (first) s.streak + 1 else 0
        state = s.copy(
            answered = s.answered + 1,
            correctFirstTry = s.correctFirstTry + if (first) 1 else 0,
            totalMs = s.totalMs + if (first) ms else 0,
            streak = streak,
            bestStreak = maxOf(s.bestStreak, streak),
            found = found,
            pressed = midi to KeyFeedback.CORRECT,
            reveal = emptySet(),
            noteSolved = true,
            message = null,
        )
        if (config.session == SessionMode.PROGRESSION) checkUnlock(first, ms)
        job?.cancel()
        job = scope.launch {
            delay(if (s.wrongThisQuestion) 800 else if (config.kind == NoteKind.SINGLE) 350 else 600)
            advance()
        }
    }

    private fun wrong(s: NoteTrainerState, midi: Int) {
        val c = candidateOf(s.question)
        if (!s.wrongThisQuestion) sessionErrors[c] = (sessionErrors[c] ?: 0) + 1
        val reveal = if (config.kind == NoteKind.MELODY) setOf(s.question.midis[s.melodyIndex])
        else s.question.midis.filterIndexed { i, _ -> i !in s.found }.toSet()
        state = s.copy(
            wrongThisQuestion = true,
            streak = 0,
            pressed = midi to KeyFeedback.WRONG,
            reveal = reveal,
            missedIdx = if (config.kind == NoteKind.MELODY) s.missedIdx + s.melodyIndex else s.missedIdx,
        )
        flashReset()
    }

    private fun flashReset() {
        job?.cancel()
        job = scope.launch {
            delay(450)
            state = state.copy(pressed = null)
        }
    }

    private fun checkUnlock(first: Boolean, ms: Long) {
        window.addLast(first to ms)
        while (window.size > 12) window.removeFirst()
        val maxLevel = progressionOrder.size - NoteGenerator.landmarks(config.mode).size
        if (window.size < 12 || progressionLevel >= maxLevel) return
        val ok = window.count { it.first } >= 11 && window.filter { it.first }.map { it.second }.average() < 3500
        if (!ok) return
        progressionLevel++
        settings.setProgressionLevel(config.mode, progressionLevel)
        window.clear()
        config = buildConfig()
        generator = NoteGenerator(config)
        val newD = progressionOrder[NoteGenerator.landmarks(config.mode).size + progressionLevel - 1]
        val name = settings.settings.value.naming.name(Pitch(newD))
        state = state.copy(message = "Nouvelle note débloquée : $name", progressionSize = config.pool!!.size)
    }

    private fun advance() {
        val s = state
        if (config.session == SessionMode.COUNT && config.count > 0 && s.answered >= config.count) {
            finish()
            return
        }
        state = s.copy(
            question = nextQuestion(s.question),
            number = s.number + 1,
            wrongThisQuestion = false,
            pressed = null,
            found = emptySet(),
            missedIdx = emptySet(),
            reveal = emptySet(),
            noteSolved = false,
            message = if (s.message != null && s.number % 3 != 0) s.message else null,
        )
    }

    /** Fin de session (ou abandon) : enregistre si au moins une réponse. */
    fun finish() {
        job?.cancel()
        timerJob?.cancel()
        val s = state
        if (s.finished) return
        var record = false
        var best = 0
        if (s.answered > 0) {
            stats.recordNoteSession(config.mode, config.kind, config.session, s.percent, s.answered)
            if (config.session == SessionMode.TIMED && s.remainingSec == 0) {
                val key = "${config.mode.name}:${config.kind.name}:${config.timeLimitSec}"
                val previous = stats.stats.value.timedBest[key] ?: 0
                record = stats.recordTimed(key, s.correctFirstTry)
                best = maxOf(previous, s.correctFirstTry)
            }
        }
        state = s.copy(finished = true, pressed = null, reveal = emptySet(), timedRecord = record, timedBest = best)
    }

    fun restart() {
        job?.cancel()
        timerJob?.cancel()
        sessionErrors.clear()
        window.clear()
        lastActivity = System.currentTimeMillis()
        state = NoteTrainerState(nextQuestion(null), progressionSize = config.pool?.size ?: 0)
        startTimer()
    }

    fun naming(): NoteNaming = settings.settings.value.naming
}
