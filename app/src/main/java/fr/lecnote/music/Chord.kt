package fr.lecnote.music

/** Types d'accords, construits en tierces. [semis] : demi-tons depuis la fondamentale. */
enum class ChordQuality(
    val semis: List<Int>,
    val level: Int,
    private val latin: String,
    private val english: String,
    val label: String,
) {
    MAJOR(listOf(0, 4, 7), 1, " majeur", "", "Majeur"),
    MINOR(listOf(0, 3, 7), 1, " mineur", "m", "Mineur"),
    DIM(listOf(0, 3, 6), 2, " diminué", "dim", "Diminué"),
    AUG(listOf(0, 4, 8), 2, " augmenté", "aug", "Augmenté"),
    DOM7(listOf(0, 4, 7, 10), 3, "7", "7", "Septième"),
    MAJ7(listOf(0, 4, 7, 11), 3, " maj7", "maj7", "Septième majeure"),
    MIN7(listOf(0, 3, 7, 10), 3, " m7", "m7", "Mineur 7"),
    ;

    val size get() = semis.size
    fun suffix(naming: NoteNaming) = if (naming == NoteNaming.LATIN) latin else english

    companion object {
        fun forLevel(level: Int) = entries.filter { it.level <= minOf(level, 3) }
    }
}

/** Un accord : fondamentale (avec octave), type, renversement (0 = état fondamental). */
data class Chord(val root: Pitch, val quality: ChordQuality, val inversion: Int = 0) {
    /** Notes à l'état fondamental, orthographiées en tierces (une note sur deux). */
    val rootPosition: List<Pitch> = quality.semis.mapIndexed { i, semi ->
        val d = root.diatonic + 2 * i
        Pitch(d, root.midi + semi - Pitch(d).midi)
    }

    /** Notes dans l'ordre de bas en haut, renversement appliqué. */
    val pitches: List<Pitch> = rootPosition.drop(inversion) + rootPosition.take(inversion).map { Pitch(it.diatonic + 7, it.accidental) }

    /** Orthographe raisonnable (pas de double dièse / double bémol). */
    val valid get() = rootPosition.all { it.accidental in -1..1 }

    val pitchClasses: Set<Int> get() = pitches.map { Math.floorMod(it.midi, 12) }.toSet()
    val bass: Pitch get() = pitches.first()

    fun name(naming: NoteNaming) = naming.name(root, withOctave = false) + quality.suffix(naming)

    fun inversionName() = INVERSION_NAMES[inversion]

    /** Le même accord posé à partir d'une autre fondamentale (même octave, même renversement). */
    fun withRoot(step: Int, accidental: Int) = copy(root = Pitch(root.octave * 7 + step, accidental))

    companion object {
        val INVERSION_NAMES = listOf("état fondamental", "1er renversement", "2e renversement", "3e renversement")

        /** Fondamentales proposées : les 7 notes naturelles et les 5 altérées les plus courantes. */
        val ROOTS: List<Pair<Int, Int>> = listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0, 5 to 0, 6 to 0, 6 to -1, 2 to -1, 5 to -1, 3 to 1, 1 to -1)
    }
}
