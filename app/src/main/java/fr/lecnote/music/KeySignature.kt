package fr.lecnote.music

/** Armure : [fifths] > 0 = nombre de dièses, < 0 = nombre de bémols. */
data class KeySignature(val fifths: Int) {
    /** Altération (-1, 0, +1) imposée par l'armure au degré [step] (0 = Do). */
    fun alter(step: Int): Int = when {
        fifths > 0 && SHARP_ORDER.take(fifths).contains(step) -> 1
        fifths < 0 && FLAT_ORDER.take(-fifths).contains(step) -> -1
        else -> 0
    }

    /** Degrés altérés, dans l'ordre d'écriture. */
    val steps: List<Int> get() = if (fifths >= 0) SHARP_ORDER.take(fifths) else FLAT_ORDER.take(-fifths)

    /** Altération à écrire devant une note (null = rien à écrire). */
    fun writtenAccidental(p: Pitch): Int? = if (p.accidental == alter(p.step)) null else p.accidental

    fun majorName(naming: NoteNaming): String {
        val tonic = Math.floorMod(fifths * 4, 7) // Do + fifths quintes, en degrés
        val p = Pitch(tonic, KeySignature(fifths).alter(tonic))
        return naming.name(p, withOctave = false) + if (naming == NoteNaming.LATIN) " majeur" else " major"
    }

    /**
     * Positions (en demi-interlignes au-dessus de la 1re ligne) des altérations de l'armure pour une clé.
     * Valeurs pour la clé de Sol, décalées pour les autres clés.
     */
    fun positions(clef: Clef): List<Int> {
        val shift = when (clef) { Clef.TREBLE -> 0; Clef.BASS -> -2; Clef.ALTO -> -1 }
        val base = if (fifths >= 0) TREBLE_SHARP_POS else TREBLE_FLAT_POS
        return base.take(kotlin.math.abs(fifths)).map { it + shift }
    }

    companion object {
        val NONE = KeySignature(0)
        val SHARP_ORDER = listOf(3, 0, 4, 1, 5, 2, 6) // Fa Do Sol Ré La Mi Si
        val FLAT_ORDER = listOf(6, 2, 5, 1, 4, 0, 3)  // Si Mi La Ré Sol Do Fa
        private val TREBLE_SHARP_POS = listOf(8, 5, 9, 6, 3, 7, 4)
        private val TREBLE_FLAT_POS = listOf(4, 7, 3, 6, 2, 5, 1)

        /** Armures proposées à l'entraînement. */
        val CHOICES = (-4..4).map { KeySignature(it) }
    }
}
