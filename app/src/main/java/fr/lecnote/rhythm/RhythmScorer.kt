package fr.lecnote.rhythm

import kotlin.math.abs

enum class HitGrade(val label: String) { PERFECT("Parfait"), GOOD("Bien"), OFF("Imprécis"), WRONG_NOTE("Fausse note"), MISSED("Manqué") }

data class HitResult(val expectedMs: Double, val tapMs: Double?, val grade: HitGrade) {
    val deltaMs: Double? get() = tapMs?.let { it - expectedMs }
}

data class RhythmScore(
    val hits: List<HitResult>,
    val extraTaps: Int,
) {
    val perfect get() = hits.count { it.grade == HitGrade.PERFECT }
    val good get() = hits.count { it.grade == HitGrade.GOOD }
    val missed get() = hits.count { it.grade == HitGrade.MISSED || it.grade == HitGrade.OFF }
    val wrongNotes get() = hits.count { it.grade == HitGrade.WRONG_NOTE }

    /** Pourcentage 0..100 : parfait = 1, bien = 0.7, frappe en trop = -0.5. */
    val percent: Int get() {
        if (hits.isEmpty()) return 0
        val raw = perfect + 0.7 * good - 0.5 * extraTaps
        return (100.0 * raw / hits.size).coerceIn(0.0, 100.0).toInt()
    }

    /** Écart moyen (ms) des frappes reconnues : négatif = en avance. */
    val meanDeltaMs: Double? get() {
        val d = hits.mapNotNull { it.deltaMs }
        return if (d.isEmpty()) null else d.average()
    }
}

object RhythmScorer {
    const val PERFECT_MS = 50.0
    const val GOOD_MS = 100.0
    const val MAX_WINDOW_MS = 250.0

    /**
     * Associe chaque attaque attendue à la frappe la plus proche dans sa fenêtre
     * (au plus la moitié de l'écart avec les attaques voisines, plafonnée à [MAX_WINDOW_MS]).
     * Temps en millisecondes, sur la même horloge.
     */
    fun score(
        expected: List<Double>,
        taps: List<Double>,
        expectedMidi: List<Int?>? = null,
        tapMidi: List<Int>? = null,
    ): RhythmScore {
        val used = BooleanArray(taps.size)
        val hits = expected.mapIndexed { i, e ->
            val prevGap = if (i > 0) e - expected[i - 1] else Double.MAX_VALUE
            val nextGap = if (i < expected.lastIndex) expected[i + 1] - e else Double.MAX_VALUE
            val before = minOf(MAX_WINDOW_MS, prevGap / 2)
            val after = minOf(MAX_WINDOW_MS, nextGap / 2)
            var best = -1
            for (j in taps.indices) {
                if (used[j]) continue
                val d = taps[j] - e
                if (d < -before || d >= after) continue
                if (best < 0 || abs(d) < abs(taps[best] - e)) best = j
            }
            if (best < 0) HitResult(e, null, HitGrade.MISSED)
            else {
                used[best] = true
                val d = abs(taps[best] - e)
                val wrongNote = expectedMidi != null && tapMidi != null &&
                    expectedMidi[i] != null && expectedMidi[i] != tapMidi[best]
                val g = when {
                    wrongNote -> HitGrade.WRONG_NOTE
                    d <= PERFECT_MS -> HitGrade.PERFECT
                    d <= GOOD_MS -> HitGrade.GOOD
                    else -> HitGrade.OFF
                }
                HitResult(e, taps[best], g)
            }
        }
        return RhythmScore(hits, used.count { !it })
    }
}
