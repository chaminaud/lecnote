package fr.lecnote.notes

import fr.lecnote.music.Clef
import fr.lecnote.music.ClefMode
import fr.lecnote.music.KeySignature
import fr.lecnote.music.Pitch
import kotlin.random.Random

/** Type d'exercice de lecture. */
enum class NoteKind(val label: String, val unit: String) {
    SINGLE("Notes seules", "notes"),
    INTERVAL("Intervalles", "intervalles"),
    CHORD("Accords", "accords"),
    MELODY("Mélodies", "mélodies"),
}

/** Déroulement de la session. */
enum class SessionMode(val label: String) {
    COUNT("Nombre fixe"),
    TIMED("Contre la montre"),
    PROGRESSION("Progression guidée"),
    REVIEW("Mes erreurs"),
}

/**
 * Une question : une ou plusieurs notes, sur une portée donnée, avec son armure.
 * Pour une mélodie, les notes se jouent dans l'ordre ; sinon ensemble.
 */
data class NoteQuestion(
    val pitches: List<Pitch>,
    val clef: Clef,
    val keySig: KeySignature = KeySignature.NONE,
) {
    val pitch: Pitch get() = pitches.first()
    val midis: List<Int> get() = pitches.map { it.midi }
}

/** Armure choisie : aucune, une armure fixe, ou une au hasard à chaque question. */
data class KeyChoice(val fixed: KeySignature?, val random: Boolean) {
    fun pick(random: Random): KeySignature = when {
        this.random -> KeySignature.CHOICES.random(random)
        else -> fixed ?: KeySignature.NONE
    }

    companion object {
        val NONE = KeyChoice(null, false)
    }
}

data class NoteConfig(
    val mode: ClefMode,
    val range: IntRange,             // indices diatoniques
    val accidentals: Boolean,
    val count: Int,                  // nombre de questions (0 = illimité) en mode COUNT
    val kind: NoteKind = NoteKind.SINGLE,
    val session: SessionMode = SessionMode.COUNT,
    val keys: KeyChoice = KeyChoice.NONE,
    val timeLimitSec: Int = 60,
    val melodyLength: Int = 6,
    /** Pool imposé (révision des erreurs, progression) : couples (clé, note). */
    val pool: List<Pair<Clef, Pitch>>? = null,
)

/** Une note simple candidate (pour les notes seules). */
data class Candidate(val clef: Clef, val pitch: Pitch)

class NoteGenerator(
    private val config: NoteConfig,
    private val random: Random = Random.Default,
) {
    private val useAccidentals get() = config.accidentals && !config.keys.random && config.keys.fixed == null

    private fun accidentalsFor(d: Int): List<Int> {
        if (!useAccidentals) return listOf(0)
        val step = Math.floorMod(d, 7)
        // Pas de Mi♯, Si♯, Do♭, Fa♭.
        return listOf(0, 1, -1).filter { acc ->
            !(acc == 1 && (step == 2 || step == 6)) && !(acc == -1 && (step == 0 || step == 3))
        }
    }

    /** Notes seules possibles (sans armure : l'armure est appliquée au tirage). */
    val candidates: List<Candidate> = config.pool?.map { Candidate(it.first, it.second) } ?: buildList {
        for (d in config.range) for (acc in accidentalsFor(d)) for (clef in config.mode.stavesFor(d)) add(Candidate(clef, Pitch(d, acc)))
    }

    /** Étendue midi possible (pour dimensionner le clavier), armures comprises. */
    val midiRange: IntRange get() {
        val ds = candidates.map { it.pitch.diatonic }
        val lo = Pitch(ds.min(), -1).midi
        val hi = Pitch(ds.max(), 1).midi
        return lo..hi
    }

    private fun applyKey(p: Pitch, key: KeySignature) =
        if (key.fifths == 0) p else Pitch(p.diatonic, key.alter(p.step))

    fun next(previous: NoteQuestion?, errorRate: (Candidate) -> Double, boost: (Candidate) -> Double = { 1.0 }): NoteQuestion {
        val key = config.keys.pick(random)
        return when (config.kind) {
            NoteKind.SINGLE -> single(previous, key, errorRate, boost)
            NoteKind.INTERVAL -> stacked(previous, key) { d -> listOf(d, d + random.nextInt(1, 8)) }
            NoteKind.CHORD -> stacked(previous, key) { d ->
                when (random.nextInt(3)) {
                    0, 1 -> listOf(d, d + 2, d + 4)   // état fondamental
                    else -> if (random.nextBoolean()) listOf(d, d + 2, d + 5) else listOf(d, d + 3, d + 5) // renversements
                }
            }
            NoteKind.MELODY -> melody(key)
        }
    }

    private fun single(previous: NoteQuestion?, key: KeySignature, errorRate: (Candidate) -> Double, boost: (Candidate) -> Double): NoteQuestion {
        val pool = candidates.filter { previous == null || it.pitch.diatonic != previous.pitch.diatonic || it.clef != previous.clef }
            .ifEmpty { candidates }
        val weights = pool.map { c ->
            val base = (if (c.pitch.accidental == 0) 1.0 else 0.35) / config.mode.stavesFor(c.pitch.diatonic).size
            base * (1.0 + 3.0 * errorRate(c)) * boost(c)
        }
        var x = random.nextDouble() * weights.sum()
        var chosen = pool.last()
        for (i in pool.indices) {
            x -= weights[i]
            if (x <= 0) { chosen = pool[i]; break }
        }
        val p = if (config.pool != null || chosen.pitch.accidental != 0) chosen.pitch else applyKey(chosen.pitch, key)
        return NoteQuestion(listOf(p), chosen.clef, key)
    }

    /** Intervalle ou accord : notes empilées sur une même portée. */
    private fun stacked(previous: NoteQuestion?, key: KeySignature, shape: (Int) -> List<Int>): NoteQuestion {
        repeat(200) {
            val d = random.nextInt(config.range.first, config.range.last + 1)
            val ds = shape(d)
            if (ds.last() > config.range.last) return@repeat
            val clefs = ds.map { config.mode.stavesFor(it).toSet() }.reduce { a, b -> a intersect b }
            if (clefs.isEmpty()) return@repeat
            val clef = clefs.random(random)
            val pitches = ds.map { di ->
                val accs = accidentalsFor(di)
                val acc = if (accs.size > 1 && random.nextDouble() < 0.25) accs.drop(1).random(random) else 0
                if (acc != 0) Pitch(di, acc) else applyKey(Pitch(di), key)
            }
            val q = NoteQuestion(pitches, clef, key)
            if (q.midis.toSet().size == q.midis.size && q != previous) return q
        }
        val d = config.range.first
        return NoteQuestion(listOf(Pitch(d), Pitch(d + 2)), config.mode.stavesFor(d).first(), key)
    }

    /** Petite mélodie, surtout par degrés conjoints, sur une seule portée. */
    private fun melody(key: KeySignature): NoteQuestion {
        val clef = config.mode.staves.random(random)
        val lo = maxOf(config.range.first, clef.bottomLine - 4)
        val hi = minOf(config.range.last, clef.topLine + 4)
        val (a, b) = if (hi - lo >= 4) lo to hi else (clef.bottomLine to clef.topLine)
        var d = random.nextInt(a, b + 1)
        val ds = ArrayList<Int>()
        repeat(config.melodyLength) {
            ds += d
            val r = random.nextDouble()
            val step = when {
                r < 0.55 -> 1
                r < 0.8 -> 2
                r < 0.93 -> 3
                else -> 4
            } * (if (random.nextBoolean()) 1 else -1)
            d = (d + step).let { if (it < a || it > b) d - step else it }.coerceIn(a, b)
        }
        return NoteQuestion(ds.map { applyKey(Pitch(it), key) }, clef, key)
    }

    companion object {
        /** Notes repères par clé, pour la progression guidée. */
        fun landmarks(mode: ClefMode): List<Int> = when (mode) {
            ClefMode.TREBLE -> listOf(32, 28, 35)      // Sol4, Do4, Do5
            ClefMode.BASS -> listOf(24, 28, 21)        // Fa3, Do4, Do3
            ClefMode.ALTO -> listOf(28, 24, 32)        // Do4, Fa3, Sol4
            ClefMode.GRAND -> listOf(32, 24, 28)       // Sol4, Fa3, Do4
        }

        /** Ordre d'apparition des notes en progression : des repères vers l'extérieur. */
        fun progressionOrder(mode: ClefMode): List<Int> {
            val marks = landmarks(mode)
            val range = mode.rangeForLedger(2)
            return marks + range.filter { it !in marks }.sortedWith(
                compareBy<Int> { d -> marks.minOf { kotlin.math.abs(it - d) } }.thenBy { kotlin.math.abs(it - 30) }
            )
        }
    }
}
