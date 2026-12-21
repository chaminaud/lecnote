package fr.lecnote.input

/** Note jouée sur un instrument externe. [nanos] : instant sur l'horloge System.nanoTime. */
data class NoteInput(val midi: Int, val nanos: Long, val source: Source) {
    enum class Source { MIDI, MIC }
}
