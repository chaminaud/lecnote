package fr.lecnote.music

/**
 * Hauteur de note écrite.
 *
 * [diatonic] = octave * 7 + degré (0 = Do … 6 = Si), octave scientifique (Do4 = Do central, midi 60).
 * [accidental] : -1 bémol, 0 naturel, +1 dièse.
 */
data class Pitch(val diatonic: Int, val accidental: Int = 0) {
    val step: Int get() = Math.floorMod(diatonic, 7)
    val octave: Int get() = Math.floorDiv(diatonic, 7)
    val midi: Int get() = 12 * (octave + 1) + STEP_SEMITONES[step] + accidental

    companion object {
        val STEP_SEMITONES = intArrayOf(0, 2, 4, 5, 7, 9, 11)

        fun of(step: Int, octave: Int, accidental: Int = 0) = Pitch(octave * 7 + step, accidental)

        /** Nom canonique (touche blanche, ou dièse pour les touches noires) d'un numéro midi. */
        fun fromMidi(midi: Int): Pitch {
            val octave = midi / 12 - 1
            val pc = midi % 12
            val white = STEP_SEMITONES.indexOf(pc)
            return if (white >= 0) of(white, octave) else of(STEP_SEMITONES.indexOf(pc - 1), octave, 1)
        }

        fun isBlackKey(midi: Int) = Math.floorMod(midi, 12) in intArrayOf(1, 3, 6, 8, 10)

        const val C4 = 28 // diatonique du Do central
    }
}
