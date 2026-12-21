package fr.lecnote.chords

import fr.lecnote.music.Chord
import fr.lecnote.music.ChordQuality
import fr.lecnote.music.Clef
import fr.lecnote.music.Pitch
import kotlin.random.Random

enum class ChordExercise(val label: String, val description: String) {
    PLAY("Jouer un accord", "Le nom s'affiche, forme l'accord sur le clavier"),
    NAME("Nommer un accord", "Un accord est écrit sur la portée, trouve son nom"),
    EAR("À l'oreille", "Écoute un accord et reconnais son type"),
}

class ChordGenerator(
    private val level: Int,
    private val qualities: List<ChordQuality> = ChordQuality.forLevel(level),
    private val random: Random = Random.Default,
) {
    val inversions get() = level >= 4

    /** Tire un accord écrit sur [clef] (fondamentale près du milieu de la portée). */
    fun next(previous: Chord?, clef: Clef = Clef.TREBLE, weight: (ChordQuality) -> Double = { 1.0 }): Chord {
        repeat(500) {
            val q = pickWeighted(qualities, qualities.map { weight(it) })
            val (step, acc) = Chord.ROOTS.let { roots ->
                // Fondamentales naturelles deux fois plus fréquentes.
                pickWeighted(roots, roots.map { if (it.second == 0) 2.0 else 1.0 })
            }
            val lowest = if (clef == Clef.TREBLE) 29 else 17   // Ré4 / Fa2
            var d = lowest
            while (Math.floorMod(d, 7) != step) d++
            val inv = if (inversions && random.nextDouble() < 0.65) random.nextInt(1, q.size) else 0
            // Les renversements montent les notes : on redescend d'une octave si besoin.
            if (inv > 0 && d - 7 >= lowest - 4) d -= 7
            val c = Chord(Pitch(d, acc), q, inv)
            if (c.valid && (previous == null || c.name(fr.lecnote.music.NoteNaming.ENGLISH) != previous.name(fr.lecnote.music.NoteNaming.ENGLISH))) return c
        }
        return Chord(Pitch(28), ChordQuality.MAJOR)
    }

    /** 4 propositions de noms (dont la bonne), sans deux accords aux mêmes notes. */
    fun nameOptions(answer: Chord, count: Int = 4): List<Chord> {
        val opts = arrayListOf(answer)
        var guard = 0
        while (opts.size < count && guard++ < 500) {
            val c = when (random.nextInt(3)) {
                // même fondamentale, autre type (le plus instructif)
                0, 1 -> answer.copy(quality = qualities.random(random), inversion = 0)
                // même type, autre fondamentale
                else -> Chord.ROOTS.random(random).let { (s, a) -> answer.withRoot(s, a).copy(inversion = 0) }
            }
            if (!c.valid) continue
            if (opts.none { it.pitchClasses == c.pitchClasses || it.name(fr.lecnote.music.NoteNaming.ENGLISH) == c.name(fr.lecnote.music.NoteNaming.ENGLISH) }) opts += c
        }
        opts.shuffle(random)
        return opts
    }

    private fun <T> pickWeighted(items: List<T>, weights: List<Double>): T {
        var x = random.nextDouble() * weights.sum()
        for (i in items.indices) {
            x -= weights[i]
            if (x <= 0) return items[i]
        }
        return items.last()
    }

    companion object {
        /** Disposition de l'accord sur le clavier à partir du Do4 (pour montrer la réponse). */
        fun keyboardVoicing(chord: Chord): List<Int> {
            val bassMidi = chord.bass.midi
            val shift = 60 + Math.floorMod(bassMidi - 60, 12) - bassMidi
            return chord.pitches.map { it.midi + shift }
        }
    }
}
