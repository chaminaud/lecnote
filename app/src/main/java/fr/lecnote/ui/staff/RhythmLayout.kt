package fr.lecnote.ui.staff

import fr.lecnote.music.RhythmEvent
import fr.lecnote.music.RhythmExercise
import kotlin.math.sqrt

/** Un événement placé : abscisse en interlignes depuis le début de la ligne. */
data class PlacedEvent(
    val event: RhythmEvent,
    val tick: Int,           // position depuis le début de l'exercice
    val x: Float,
    val cellId: Int,
    val noteIndex: Int,      // indice parmi les attaques (notes), -1 pour un silence
)

data class RhythmLine(
    val startTick: Int,
    val endTick: Int,
    val width: Float,
    val barlines: List<Float>,          // abscisses des barres de mesure (y compris la finale)
    val events: List<PlacedEvent>,
    val showTimeSig: Boolean,
    val final: Boolean,
)

/**
 * Répartit les mesures sur des lignes de [lineWidth] interlignes et place chaque événement.
 * L'espacement est proportionnel à la racine de la durée, puis étiré pour remplir la ligne.
 */
object RhythmLayout {
    const val TIME_SIG_WIDTH = 3f
    const val CLEF_WIDTH = 3.6f
    const val MEASURE_PAD_LEFT = 1.4f
    const val MEASURE_PAD_RIGHT = 0.6f

    fun eventWidth(e: RhythmEvent) = 1.5f + 2.2f * sqrt(e.ticks / 12f)

    fun layout(ex: RhythmExercise, lineWidth: Float): List<RhythmLine> {
        val natural = ex.measures.map { m ->
            MEASURE_PAD_LEFT + MEASURE_PAD_RIGHT + m.cells.sumOf { c -> c.events.sumOf { eventWidth(it).toDouble() } }.toFloat()
        }
        // Regroupement glouton des mesures en lignes.
        val groups = ArrayList<List<Int>>()
        var cur = ArrayList<Int>()
        val clefW = if (ex.clef != null) CLEF_WIDTH else 0f
        var curW = TIME_SIG_WIDTH + clefW
        for (i in natural.indices) {
            if (cur.isNotEmpty() && curW + natural[i] > lineWidth) {
                groups += cur; cur = ArrayList(); curW = clefW + 0.5f
            }
            cur += i; curW += natural[i]
        }
        if (cur.isNotEmpty()) groups += cur

        val lines = ArrayList<RhythmLine>()
        var noteIndex = 0
        var cellId = 0
        groups.forEachIndexed { gi, g ->
            val sig = gi == 0
            val lead = clefW + if (sig) TIME_SIG_WIDTH else 0.5f
            val nat = g.sumOf { natural[it].toDouble() }.toFloat()
            var factor = (lineWidth - lead) / nat
            if (gi == groups.lastIndex && gi > 0) factor = minOf(factor, 1.6f)
            var x = lead
            val bars = ArrayList<Float>()
            val events = ArrayList<PlacedEvent>()
            for (mi in g) {
                var tick = mi * ex.ticksPerMeasure
                x += MEASURE_PAD_LEFT * factor
                for (c in ex.measures[mi].cells) {
                    for (e in c.events) {
                        events += PlacedEvent(e, tick, x, cellId, if (e.rest) -1 else noteIndex++)
                        x += eventWidth(e) * factor
                        tick += e.ticks
                    }
                    cellId++
                }
                x += MEASURE_PAD_RIGHT * factor
                bars += x
            }
            lines += RhythmLine(
                startTick = g.first() * ex.ticksPerMeasure,
                endTick = (g.last() + 1) * ex.ticksPerMeasure,
                width = x,
                barlines = bars,
                events = events,
                showTimeSig = sig,
                final = gi == groups.lastIndex,
            )
        }
        return lines
    }

    /** Abscisse du curseur pour un [tick] donné dans une ligne (interpolation entre les événements). */
    fun cursorX(line: RhythmLine, tick: Double): Float {
        val ev = line.events
        if (ev.isEmpty()) return 0f
        if (tick <= ev.first().tick) return ev.first().x
        for (i in ev.indices) {
            val a = ev[i]
            val bTick = if (i < ev.lastIndex) ev[i + 1].tick else line.endTick
            val bX = if (i < ev.lastIndex) ev[i + 1].x else line.barlines.last()
            if (tick < bTick) {
                val f = ((tick - a.tick) / (bTick - a.tick)).toFloat()
                return a.x + (bX - a.x) * f
            }
        }
        return line.barlines.last()
    }
}
