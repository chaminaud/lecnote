package fr.lecnote.data

import android.content.Context
import fr.lecnote.music.ClefMode
import fr.lecnote.notes.NoteKind
import fr.lecnote.notes.SessionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Compteurs pour une note donnée (clé = « TREBLE:TREBLE:diatonique:altération »). */
data class NoteCounter(val attempts: Int = 0, val errors: Int = 0, val totalMs: Long = 0) {
    val errorRate: Double get() = if (attempts == 0) 0.0 else errors.toDouble() / attempts
}

data class ClefStats(val attempts: Int = 0, val correct: Int = 0, val totalMs: Long = 0, val sessions: Int = 0) {
    val successRate get() = if (attempts == 0) 0.0 else correct.toDouble() / attempts
    val meanMs get() = if (correct == 0) 0L else totalMs / correct
}

data class RhythmStats(val sessions: Int = 0, val totalPercent: Long = 0, val best: Int = 0) {
    val mean get() = if (sessions == 0) 0 else (totalPercent / sessions).toInt()
}

/** Une journée d'entraînement. */
data class DayStats(val practiceMs: Long = 0, val attempts: Int = 0, val correct: Int = 0) {
    val successRate get() = if (attempts == 0) null else correct.toDouble() / attempts
}

data class SessionRecord(val time: Long, val kind: String, val detail: String, val score: Int)

data class Stats(
    val clefs: Map<ClefMode, ClefStats> = emptyMap(),
    val notes: Map<String, NoteCounter> = emptyMap(),
    /** Clé : « TAP:L1 », « PITCHED:L2 », « DICTATION:L1 »… */
    val rhythm: Map<String, RhythmStats> = emptyMap(),
    val timedBest: Map<String, Int> = emptyMap(),
    /** Accords : séances par « EXERCICE:Lniveau ». */
    val chords: Map<String, RhythmStats> = emptyMap(),
    /** Accords : réussite par « EXERCICE:TYPE ». */
    val chordQualities: Map<String, NoteCounter> = emptyMap(),
    val days: Map<String, DayStats> = emptyMap(),
    val history: List<SessionRecord> = emptyList(),
) {
    fun day(date: LocalDate) = days[date.toString()] ?: DayStats()

    /** Jours consécutifs où l'objectif a été atteint (aujourd'hui compte s'il est déjà atteint). */
    fun streak(goalMs: Long, today: LocalDate = LocalDate.now()): Int {
        var d = if (day(today).practiceMs >= goalMs) today else today.minusDays(1)
        var n = 0
        while (day(d).practiceMs >= goalMs) { n++; d = d.minusDays(1) }
        return n
    }
}

class StatsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    private val _stats = MutableStateFlow(load())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    fun noteKey(mode: ClefMode, clefName: String, diatonic: Int, accidental: Int) =
        "${mode.name}:$clefName:$diatonic:$accidental"

    private fun today() = LocalDate.now().toString()

    /** Enregistre une réponse. [key] = note seule (null pour intervalles, accords, mélodies). */
    fun recordNote(mode: ClefMode, key: String?, correctFirstTry: Boolean, ms: Long) {
        val s = _stats.value
        val c = s.clefs[mode] ?: ClefStats()
        val newC = c.copy(
            attempts = c.attempts + 1,
            correct = c.correct + if (correctFirstTry) 1 else 0,
            totalMs = c.totalMs + if (correctFirstTry) ms else 0,
        )
        val notes = if (key == null) s.notes else {
            val n = s.notes[key] ?: NoteCounter()
            s.notes + (key to n.copy(
                attempts = n.attempts + 1,
                errors = n.errors + if (correctFirstTry) 0 else 1,
                totalMs = n.totalMs + ms,
            ))
        }
        val d = s.days[today()] ?: DayStats()
        val newD = d.copy(attempts = d.attempts + 1, correct = d.correct + if (correctFirstTry) 1 else 0)
        save(s.copy(clefs = s.clefs + (mode to newC), notes = notes, days = s.days + (today() to newD)), persist = false)
    }

    /** Temps d'entraînement actif. */
    fun addPractice(ms: Long) {
        if (ms <= 0) return
        val s = _stats.value
        val d = s.days[today()] ?: DayStats()
        save(s.copy(days = s.days + (today() to d.copy(practiceMs = d.practiceMs + ms))), persist = false)
    }

    fun recordNoteSession(mode: ClefMode, kind: NoteKind, session: SessionMode, percent: Int, questions: Int) {
        val s = _stats.value
        val c = s.clefs[mode] ?: ClefStats()
        val detail = buildString {
            append(mode.label)
            if (kind != NoteKind.SINGLE) append(" · ").append(kind.label)
            if (session != SessionMode.COUNT) append(" · ").append(session.label)
            append(" · $questions ${kind.unit}")
        }
        save(
            s.copy(
                clefs = s.clefs + (mode to c.copy(sessions = c.sessions + 1)),
                history = (listOf(SessionRecord(System.currentTimeMillis(), "notes", detail, percent)) + s.history).take(40),
            )
        )
    }

    /** Retourne true si c'est un nouveau record. */
    fun recordTimed(key: String, score: Int): Boolean {
        val s = _stats.value
        val prev = s.timedBest[key] ?: 0
        if (score <= prev) return false
        save(s.copy(timedBest = s.timedBest + (key to score)))
        return true
    }

    fun recordRhythmSession(key: String, label: String, detail: String, percent: Int) {
        val s = _stats.value
        val r = s.rhythm[key] ?: RhythmStats()
        save(
            s.copy(
                rhythm = s.rhythm + (key to RhythmStats(r.sessions + 1, r.totalPercent + percent, maxOf(r.best, percent))),
                history = (listOf(SessionRecord(System.currentTimeMillis(), "rythme", "$label · $detail", percent)) + s.history).take(40),
            )
        )
    }

    fun recordChord(exercise: String, quality: String, correctFirstTry: Boolean) {
        val s = _stats.value
        val key = "$exercise:$quality"
        val n = s.chordQualities[key] ?: NoteCounter()
        val d = s.days[today()] ?: DayStats()
        save(
            s.copy(
                chordQualities = s.chordQualities + (key to n.copy(attempts = n.attempts + 1, errors = n.errors + if (correctFirstTry) 0 else 1)),
                days = s.days + (today() to d.copy(attempts = d.attempts + 1, correct = d.correct + if (correctFirstTry) 1 else 0)),
            ),
            persist = false,
        )
    }

    fun recordChordSession(key: String, label: String, questions: Int, percent: Int) {
        val s = _stats.value
        val r = s.chords[key] ?: RhythmStats()
        save(
            s.copy(
                chords = s.chords + (key to RhythmStats(r.sessions + 1, r.totalPercent + percent, maxOf(r.best, percent))),
                history = (listOf(SessionRecord(System.currentTimeMillis(), "accords", "Accords · $label · $questions accords", percent)) + s.history).take(40),
            )
        )
    }

    fun reset() = save(Stats())

    /** Écrit sur disque (les réponses individuelles sont groupées : écriture au plus toutes les 5 s). */
    private var lastWrite = 0L

    fun flush() = write(_stats.value)

    private fun save(s: Stats, persist: Boolean = true) {
        _stats.value = s
        val now = System.currentTimeMillis()
        if (persist || now - lastWrite > 5000) write(s)
    }

    private fun write(s: Stats) {
        lastWrite = System.currentTimeMillis()
        val o = JSONObject()
        o.put("v", 2)
        o.put("clefs", JSONObject().apply {
            s.clefs.forEach { (k, v) -> put(k.name, JSONArray(listOf(v.attempts, v.correct, v.totalMs, v.sessions))) }
        })
        o.put("notes", JSONObject().apply {
            s.notes.forEach { (k, v) -> put(k, JSONArray(listOf(v.attempts, v.errors, v.totalMs))) }
        })
        o.put("rhythm", JSONObject().apply {
            s.rhythm.forEach { (k, v) -> put(k, JSONArray(listOf(v.sessions, v.totalPercent, v.best))) }
        })
        o.put("timed", JSONObject().apply { s.timedBest.forEach { (k, v) -> put(k, v) } })
        o.put("chords", JSONObject().apply {
            s.chords.forEach { (k, v) -> put(k, JSONArray(listOf(v.sessions, v.totalPercent, v.best))) }
        })
        o.put("chordQ", JSONObject().apply {
            s.chordQualities.forEach { (k, v) -> put(k, JSONArray(listOf(v.attempts, v.errors, v.totalMs))) }
        })
        o.put("days", JSONObject().apply {
            s.days.forEach { (k, v) -> put(k, JSONArray(listOf(v.practiceMs, v.attempts, v.correct))) }
        })
        o.put("history", JSONArray().apply {
            s.history.forEach { put(JSONObject().put("t", it.time).put("k", it.kind).put("d", it.detail).put("s", it.score)) }
        })
        prefs.edit().putString("data", o.toString()).apply()
    }

    private fun load(): Stats {
        val raw = prefs.getString("data", null) ?: return Stats()
        return try {
            val o = JSONObject(raw)
            fun obj(name: String) = o.optJSONObject(name)?.let { j -> j.keys().asSequence().map { it to j } } ?: emptySequence()
            val clefs = obj("clefs").mapNotNull { (k, j) ->
                val mode = ClefMode.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val a = j.getJSONArray(k)
                mode to ClefStats(a.getInt(0), a.getInt(1), a.getLong(2), a.getInt(3))
            }.toMap()
            val notes = obj("notes").map { (k, j) ->
                val a = j.getJSONArray(k)
                k to NoteCounter(a.getInt(0), a.getInt(1), a.getLong(2))
            }.toMap()
            val rhythm = obj("rhythm").map { (k, j) ->
                val a = j.getJSONArray(k)
                // Ancien format : clé = niveau seul.
                (if (k.contains(':')) k else "TAP:$k") to RhythmStats(a.getInt(0), a.getLong(1), a.getInt(2))
            }.toMap()
            val timed = obj("timed").map { (k, j) -> k to j.getInt(k) }.toMap()
            val chords = obj("chords").map { (k, j) ->
                val a = j.getJSONArray(k)
                k to RhythmStats(a.getInt(0), a.getLong(1), a.getInt(2))
            }.toMap()
            val chordQ = obj("chordQ").map { (k, j) ->
                val a = j.getJSONArray(k)
                k to NoteCounter(a.getInt(0), a.getInt(1), a.getLong(2))
            }.toMap()
            val days = obj("days").map { (k, j) ->
                val a = j.getJSONArray(k)
                k to DayStats(a.getLong(0), a.getInt(1), a.getInt(2))
            }.toMap()
            val history = o.optJSONArray("history")?.let { a ->
                (0 until a.length()).map { i ->
                    val h = a.getJSONObject(i)
                    SessionRecord(h.getLong("t"), h.getString("k"), h.getString("d"), h.getInt("s"))
                }
            } ?: emptyList()
            Stats(clefs, notes, rhythm, timed, chords, chordQ, days, history)
        } catch (e: Exception) {
            Stats()
        }
    }
}
