package fr.lecnote.music

/** Une clé sur une portée : [bottomLine] = indice diatonique de la note sur la 1re ligne (du bas). */
enum class Clef(val bottomLine: Int, val label: String) {
    TREBLE(30, "Sol"),   // Mi4 sur la 1re ligne, Sol4 sur la 2e
    BASS(18, "Fa"),      // Sol2 sur la 1re ligne, Fa3 sur la 4e
    ALTO(24, "Ut 3e");   // Fa3 sur la 1re ligne, Do4 sur la 3e

    /** Position sur la portée en demi-interlignes : 0 = 1re ligne, 8 = 5e ligne, impair = interligne. */
    fun position(p: Pitch) = p.diatonic - bottomLine

    fun pitchAt(position: Int) = Pitch(bottomLine + position)

    val topLine get() = bottomLine + 8
}

/** Ce qu'on travaille : une clé seule ou la grande portée. */
enum class ClefMode(val label: String, val staves: List<Clef>) {
    TREBLE("Clé de Sol", listOf(Clef.TREBLE)),
    BASS("Clé de Fa", listOf(Clef.BASS)),
    GRAND("Grande portée", listOf(Clef.TREBLE, Clef.BASS)),
    ALTO("Clé d'Ut 3e", listOf(Clef.ALTO));

    /** Tessiture (indices diatoniques) pour un nombre de lignes supplémentaires. */
    fun rangeForLedger(ledger: Int): IntRange {
        val ext = if (ledger == 0) 1 else 2 * ledger
        val lo = staves.minOf { it.bottomLine } - ext
        val hi = staves.maxOf { it.topLine } + ext
        return lo..hi
    }

    /** Bornes extrêmes possibles pour une tessiture personnalisée. */
    val maxRange: IntRange get() = rangeForLedger(4)

    /**
     * Portées sur lesquelles une note peut être écrite (grande portée : Sol au-dessus du Ré3,
     * Fa en dessous du Fa4, au choix dans la zone de recouvrement).
     */
    fun stavesFor(diatonic: Int): List<Clef> = when (this) {
        GRAND -> when {
            diatonic >= Pitch.C4 + 3 -> listOf(Clef.TREBLE)
            diatonic <= Pitch.C4 - 3 -> listOf(Clef.BASS)
            else -> listOf(Clef.TREBLE, Clef.BASS)
        }
        else -> staves
    }
}
