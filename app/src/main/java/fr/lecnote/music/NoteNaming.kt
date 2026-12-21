package fr.lecnote.music

enum class NoteNaming(val label: String) {
    LATIN("Do Ré Mi"),
    ENGLISH("C D E");

    fun stepName(step: Int) = when (this) {
        LATIN -> LATIN_NAMES[step]
        ENGLISH -> ENGLISH_NAMES[step]
    }

    /** Nom complet avec altération et octave (convention française : Do central = Do3 ; anglaise : C4). */
    fun name(p: Pitch, withOctave: Boolean = true): String {
        val acc = when (p.accidental) { 1 -> "♯"; -1 -> "♭"; else -> "" }
        val oct = if (!withOctave) "" else when (this) {
            LATIN -> (p.octave - 1).toString()
            ENGLISH -> p.octave.toString()
        }
        return stepName(p.step) + acc + oct
    }

    companion object {
        val LATIN_NAMES = arrayOf("Do", "Ré", "Mi", "Fa", "Sol", "La", "Si")
        val ENGLISH_NAMES = arrayOf("C", "D", "E", "F", "G", "A", "B")
    }
}
