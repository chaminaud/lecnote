package fr.lecnote.chords

import fr.lecnote.music.ChordQuality

/** Une fiche de théorie. [quality] : type illustré ; [inversions] : fiche sur les renversements. */
data class ChordLesson(
    val id: String,
    val title: String,
    val level: Int,
    val quality: ChordQuality,
    val formula: String?,
    val paragraphs: List<String>,
    val inversions: Boolean = false,
    /** Fondamentale de l'exemple : (degré, altération). */
    val exampleRoot: Pair<Int, Int> = 0 to 0,
)

object ChordLessons {
    val all = listOf(
        ChordLesson(
            "build", "Construire un accord", 1, ChordQuality.MAJOR, null,
            listOf(
                "Un accord, ce sont au moins trois notes jouées ensemble, empilées de tierce en tierce : on prend une note sur deux.",
                "La note de départ s'appelle la fondamentale : c'est elle qui donne son nom à l'accord. Viennent ensuite la tierce, puis la quinte (et la septième pour les accords de 4 notes).",
                "Sur la portée, un accord à l'état fondamental se reconnaît facilement : ses notes sont toutes sur des lignes, ou toutes dans des interlignes, comme un bonhomme de neige.",
                "Il existe deux sortes de tierces : la tierce majeure (4 demi-tons, par exemple Do–Mi) et la tierce mineure (3 demi-tons, par exemple Ré–Fa). C'est leur ordre qui donne la couleur de l'accord.",
                "Pour compter les demi-tons sur le clavier, on avance d'une touche à la fois, blanches et noires comprises.",
            ),
        ),
        ChordLesson(
            "major", "L'accord majeur", 1, ChordQuality.MAJOR, "tierce majeure + tierce mineure (4 + 3 demi-tons)",
            listOf(
                "C'est l'accord le plus courant. Son caractère est clair, stable, lumineux.",
                "Exemple : Do majeur = Do – Mi – Sol.",
                "Astuce : Do, Fa et Sol majeurs se jouent uniquement sur des touches blanches. Ré, Mi et La majeurs ont une touche noire au milieu.",
            ),
        ),
        ChordLesson(
            "minor", "L'accord mineur", 1, ChordQuality.MINOR, "tierce mineure + tierce majeure (3 + 4 demi-tons)",
            listOf(
                "Son caractère est plus sombre, plus doux, souvent jugé mélancolique.",
                "Exemple : La mineur = La – Do – Mi.",
                "Astuce : pour passer d'un accord majeur à l'accord mineur de même nom, il suffit de baisser la note du milieu (la tierce) d'un demi-ton. Do majeur (Do Mi Sol) devient Do mineur (Do Mi♭ Sol).",
                "Ré, Mi et La mineurs se jouent uniquement sur des touches blanches.",
            ),
            exampleRoot = 5 to 0,
        ),
        ChordLesson(
            "dim", "L'accord diminué", 2, ChordQuality.DIM, "deux tierces mineures (3 + 3 demi-tons)",
            listOf(
                "Il sonne tendu, instable : il a besoin d'aller vers un autre accord.",
                "Exemple : Si diminué = Si – Ré – Fa, le seul accord diminué sur les touches blanches.",
                "Astuce : c'est un accord mineur dont on baisse aussi la quinte d'un demi-ton.",
            ),
            exampleRoot = 6 to 0,
        ),
        ChordLesson(
            "aug", "L'accord augmenté", 2, ChordQuality.AUG, "deux tierces majeures (4 + 4 demi-tons)",
            listOf(
                "Il sonne étrange, en suspens, comme une question.",
                "Exemple : Do augmenté = Do – Mi – Sol♯.",
                "Astuce : c'est un accord majeur dont on monte la quinte d'un demi-ton. Ses notes sont toutes séparées par le même écart : Do augmenté, Mi augmenté et Sol♯ augmenté utilisent les mêmes touches !",
            ),
        ),
        ChordLesson(
            "dom7", "L'accord de septième (7)", 3, ChordQuality.DOM7, "accord majeur + tierce mineure (4 + 3 + 3 demi-tons)",
            listOf(
                "On l'appelle aussi « septième de dominante ». Il a une tension caractéristique qui appelle une résolution : Sol7 veut aller vers Do majeur.",
                "Exemple : Sol7 = Sol – Si – Ré – Fa, le seul accord de septième de ce type sur les touches blanches.",
                "On l'écrit avec un simple 7 après le nom : Sol7, Ré7, La7…",
            ),
            exampleRoot = 4 to 0,
        ),
        ChordLesson(
            "maj7", "L'accord de septième majeure (maj7)", 3, ChordQuality.MAJ7, "accord majeur + tierce majeure (4 + 3 + 4 demi-tons)",
            listOf(
                "Il sonne doux, rêveur, très utilisé en jazz et en pop.",
                "Exemple : Do maj7 = Do – Mi – Sol – Si.",
                "La septième est juste un demi-ton sous l'octave de la fondamentale. On l'écrit maj7, 7M ou Δ.",
            ),
        ),
        ChordLesson(
            "min7", "L'accord mineur septième (m7)", 3, ChordQuality.MIN7, "accord mineur + tierce mineure (3 + 4 + 3 demi-tons)",
            listOf(
                "Il sonne doux et un peu mélancolique, moins tendu que l'accord 7.",
                "Exemple : Ré m7 = Ré – Fa – La – Do.",
                "Astuce : Ré m7, Mi m7 et La m7 se jouent uniquement sur des touches blanches.",
            ),
            exampleRoot = 1 to 0,
        ),
        ChordLesson(
            "inv", "Les renversements", 4, ChordQuality.MAJOR, null,
            listOf(
                "Renverser un accord, c'est garder les mêmes notes mais changer celle qui est jouée en bas (la basse). L'accord garde son nom.",
                "État fondamental : la fondamentale est à la basse (Do – Mi – Sol).",
                "1er renversement : la tierce est à la basse (Mi – Sol – Do).",
                "2e renversement : la quinte est à la basse (Sol – Do – Mi).",
                "3e renversement (accords de 4 notes) : la septième est à la basse.",
                "Pour reconnaître un accord renversé, on remet ses notes en tierces dans sa tête : la note qui se retrouve en bas est la fondamentale. Sur la portée, un renversement se repère à son intervalle de quarte (deux notes avec un « trou » d'une seule note entre elles).",
            ),
            inversions = true,
        ),
    )

    fun byId(id: String) = all.first { it.id == id }
}
