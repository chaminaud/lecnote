package fr.lecnote.music

/** Valeurs de base. [ticks] : durée en ticks, une noire = 12 ticks. */
enum class NoteValue(val ticks: Int) {
    WHOLE(48), HALF(24), QUARTER(12), EIGHTH(6), SIXTEENTH(3)
}

/** Un événement rythmique : note ou silence, éventuellement pointé, éventuellement en triolet. */
data class RhythmEvent(
    val value: NoteValue,
    val rest: Boolean = false,
    val dotted: Boolean = false,
    val triplet: Boolean = false,
    /** Hauteur (exercice « rythme et notes »), null = portée rythmique à une ligne. */
    val pitch: Pitch? = null,
) {
    val ticks: Int get() {
        var t = value.ticks
        if (dotted) t = t * 3 / 2
        if (triplet) t = t * 2 / 3
        return t
    }
}

/** Groupe d'événements consécutifs (une ligature, ou une note seule). */
data class RhythmCell(val events: List<RhythmEvent>) {
    val ticks get() = events.sumOf { it.ticks }
    val beamed get() = events.size > 1 && events.all { !it.rest && it.value.ticks <= 6 }
    val triplet get() = events.any { it.triplet }
}

data class Measure(val cells: List<RhythmCell>) {
    val ticks get() = cells.sumOf { it.ticks }
}

data class RhythmExercise(
    val beatsPerMeasure: Int,
    val measures: List<Measure>,
    /** Clé de la portée (rythme avec notes) ; null = portée à une ligne. */
    val clef: Clef? = null,
) {
    val ticksPerMeasure get() = beatsPerMeasure * TICKS_PER_BEAT
    val totalTicks get() = measures.size * ticksPerMeasure

    /** Positions (en ticks depuis le début) de chaque événement, dans l'ordre. */
    fun timeline(): List<Pair<Int, RhythmEvent>> {
        val out = ArrayList<Pair<Int, RhythmEvent>>()
        var t = 0
        for (m in measures) for (c in m.cells) for (e in c.events) {
            out += t to e
            t += e.ticks
        }
        return out
    }

    /** Attaques attendues (notes, pas les silences), en ticks. */
    fun onsets(): List<Int> = timeline().filter { !it.second.rest }.map { it.first }

    /** Hauteurs attendues des attaques (rythme avec notes). */
    fun onsetMidis(): List<Int?> = timeline().filter { !it.second.rest }.map { it.second.pitch?.midi }

    /** Même suite de durées (pour comparer les propositions d'une dictée). */
    fun sameRhythm(other: RhythmExercise) =
        timeline().map { it.first to it.second.rest } == other.timeline().map { it.first to it.second.rest }

    companion object { const val TICKS_PER_BEAT = 12 }
}
