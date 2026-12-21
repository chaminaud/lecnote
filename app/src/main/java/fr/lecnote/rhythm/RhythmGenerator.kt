package fr.lecnote.rhythm

import fr.lecnote.music.Clef
import fr.lecnote.music.Measure
import fr.lecnote.music.Pitch
import fr.lecnote.music.NoteValue.EIGHTH
import fr.lecnote.music.NoteValue.HALF
import fr.lecnote.music.NoteValue.QUARTER
import fr.lecnote.music.NoteValue.SIXTEENTH
import fr.lecnote.music.NoteValue.WHOLE
import fr.lecnote.music.RhythmCell
import fr.lecnote.music.RhythmEvent
import fr.lecnote.music.RhythmExercise
import kotlin.random.Random

/** Type d'exercice rythmique. */
enum class RhythmKind(val label: String, val description: String) {
    TAP("Taper le rythme", "Sur un gros pavé, après le décompte"),
    PITCHED("Rythme et notes", "Jouer les bonnes notes au bon moment sur le clavier"),
    DICTATION("Dictée rythmique", "Écouter et retrouver la bonne partition"),
}

/** Niveaux de difficulté de la lecture rythmique. */
enum class RhythmLevel(val label: String, val description: String) {
    L1("Niveau 1", "Ronde, blanche, noire"),
    L2("Niveau 2", "+ croches et silences"),
    L3("Niveau 3", "+ notes pointées"),
    L4("Niveau 4", "+ doubles croches et triolets"),
}

/**
 * Génère des mesures en combinant des « cellules » d'un ou plusieurs temps, autorisées selon le niveau.
 * Les cellules de plusieurs temps ne commencent que sur des temps forts pour garder une écriture lisible.
 */
class RhythmGenerator(private val random: Random = Random.Default) {

    private class Template(
        val minLevel: RhythmLevel,
        val beats: Int,
        val weight: Int,
        val events: List<RhythmEvent>,
    )

    private fun n(v: fr.lecnote.music.NoteValue, dotted: Boolean = false, triplet: Boolean = false) =
        RhythmEvent(v, rest = false, dotted = dotted, triplet = triplet)

    private fun r(v: fr.lecnote.music.NoteValue, dotted: Boolean = false) = RhythmEvent(v, rest = true, dotted = dotted)

    private val templates = listOf(
        // Niveau 1
        Template(RhythmLevel.L1, 1, 10, listOf(n(QUARTER))),
        Template(RhythmLevel.L1, 2, 5, listOf(n(HALF))),
        Template(RhythmLevel.L1, 4, 2, listOf(n(WHOLE))),
        // Niveau 2
        Template(RhythmLevel.L2, 1, 8, listOf(n(EIGHTH), n(EIGHTH))),
        Template(RhythmLevel.L2, 1, 3, listOf(r(QUARTER))),
        Template(RhythmLevel.L2, 2, 1, listOf(r(HALF))),
        Template(RhythmLevel.L2, 1, 2, listOf(r(EIGHTH), n(EIGHTH))),
        // Niveau 3
        Template(RhythmLevel.L3, 2, 5, listOf(n(QUARTER, dotted = true), n(EIGHTH))),
        Template(RhythmLevel.L3, 3, 3, listOf(n(HALF, dotted = true))),
        Template(RhythmLevel.L3, 2, 2, listOf(n(EIGHTH), n(QUARTER), n(EIGHTH))),
        // Niveau 4
        Template(RhythmLevel.L4, 1, 5, listOf(n(SIXTEENTH), n(SIXTEENTH), n(SIXTEENTH), n(SIXTEENTH))),
        Template(RhythmLevel.L4, 1, 4, listOf(n(EIGHTH), n(SIXTEENTH), n(SIXTEENTH))),
        Template(RhythmLevel.L4, 1, 4, listOf(n(SIXTEENTH), n(SIXTEENTH), n(EIGHTH))),
        Template(RhythmLevel.L4, 1, 5, listOf(n(EIGHTH, triplet = true), n(EIGHTH, triplet = true), n(EIGHTH, triplet = true))),
        Template(RhythmLevel.L4, 1, 3, listOf(n(EIGHTH, dotted = true), n(SIXTEENTH))),
    )

    fun generate(level: RhythmLevel, beatsPerMeasure: Int, measureCount: Int, clef: Clef? = null): RhythmExercise {
        val measures = (0 until measureCount).map { generateMeasure(level, beatsPerMeasure) }
        val ex = RhythmExercise(beatsPerMeasure, measures)
        return if (clef == null) ex else withPitches(ex, clef)
    }

    /** Ajoute une mélodie (surtout par degrés conjoints, dans la portée) aux notes d'un rythme. */
    fun withPitches(ex: RhythmExercise, clef: Clef): RhythmExercise {
        val lo = clef.bottomLine
        val hi = clef.topLine
        var d = random.nextInt(lo + 2, hi - 1)
        val measures = ex.measures.map { m ->
            Measure(m.cells.map { c ->
                RhythmCell(c.events.map { e ->
                    if (e.rest) e else {
                        val p = Pitch(d)
                        val step = when (random.nextInt(10)) { in 0..4 -> 1; in 5..7 -> 2; 8 -> 0; else -> 3 } *
                            (if (random.nextBoolean()) 1 else -1)
                        d = (d + step).let { if (it < lo || it > hi) d - step else it }
                        e.copy(pitch = p)
                    }
                })
            })
        }
        return RhythmExercise(ex.beatsPerMeasure, measures, clef)
    }

    /**
     * Propositions pour une dictée : la bonne réponse et [count]-1 variantes
     * (une mesure régénérée), toutes différentes. Retourne la liste et l'indice de la bonne.
     */
    fun dictation(level: RhythmLevel, beats: Int, measures: Int, count: Int = 4): Pair<List<RhythmExercise>, Int> {
        val answer = generate(level, beats, measures)
        val options = arrayListOf(answer)
        var guard = 0
        while (options.size < count && guard++ < 500) {
            val mi = random.nextInt(measures)
            val ms = answer.measures.toMutableList()
            ms[mi] = generateMeasure(level, beats)
            val candidate = RhythmExercise(beats, ms)
            if (options.none { it.sameRhythm(candidate) }) options += candidate
        }
        while (options.size < count) {
            val c = generate(level, beats, measures)
            if (options.none { it.sameRhythm(c) }) options += c
        }
        options.shuffle(random)
        return options to options.indexOf(answer)
    }

    fun generateMeasure(level: RhythmLevel, beats: Int): Measure {
        while (true) {
            val cells = ArrayList<RhythmCell>()
            var beat = 0
            while (beat < beats) {
                val options = templates.filter { t ->
                    t.minLevel <= level && beat + t.beats <= beats && startsOk(t.beats, beat, beats)
                }
                // Favorise les figures propres au niveau choisi.
                val weights = options.map { if (it.minLevel == level) it.weight * 2 else it.weight }
                val t = pick(options, weights)
                cells += RhythmCell(t.events)
                beat += t.beats
            }
            val m = Measure(cells)
            val notes = cells.sumOf { c -> c.events.count { !it.rest } }
            if (notes >= 1) return m
        }
    }

    private fun startsOk(len: Int, beat: Int, beats: Int) = when (len) {
        1 -> true
        2 -> if (beats == 4) beat % 2 == 0 else beat == 0 || (beats == 3 && beat == 1)
        3 -> beat == 0
        4 -> beat == 0 && beats == 4
        else -> false
    }

    private fun <T> pick(items: List<T>, weights: List<Int>): T {
        var x = random.nextInt(weights.sum())
        for (i in items.indices) {
            x -= weights[i]
            if (x < 0) return items[i]
        }
        return items.last()
    }
}
