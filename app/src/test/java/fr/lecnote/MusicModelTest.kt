package fr.lecnote

import fr.lecnote.music.Clef
import fr.lecnote.music.ClefMode
import fr.lecnote.music.NoteNaming
import fr.lecnote.music.Pitch
import fr.lecnote.notes.NoteConfig
import fr.lecnote.notes.NoteGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MusicModelTest {
    private val latin = NoteNaming.LATIN

    @Test fun midiNumbers() {
        assertEquals(60, Pitch.of(0, 4).midi)          // Do central
        assertEquals(69, Pitch.of(5, 4).midi)          // La 440
        assertEquals(61, Pitch.of(0, 4, 1).midi)       // Do#
        assertEquals(70, Pitch.of(6, 4, -1).midi)      // Sib
        for (m in 21..108) assertEquals(m, Pitch.fromMidi(m).midi)
    }

    @Test fun trebleClef() {
        assertEquals("Mi3", latin.name(Clef.TREBLE.pitchAt(0)))   // 1re ligne
        assertEquals("Sol3", latin.name(Clef.TREBLE.pitchAt(2)))  // 2e ligne = Sol
        assertEquals("Fa4", latin.name(Clef.TREBLE.pitchAt(8)))   // 5e ligne
        assertEquals(-2, Clef.TREBLE.position(Pitch(Pitch.C4)))   // Do central : 1 ligne supp. en bas
    }

    @Test fun bassClef() {
        assertEquals("G2", NoteNaming.ENGLISH.name(Clef.BASS.pitchAt(0)))
        assertEquals("F3", NoteNaming.ENGLISH.name(Clef.BASS.pitchAt(6)))  // 4e ligne = Fa
        assertEquals(10, Clef.BASS.position(Pitch(Pitch.C4)))              // Do central : 1 ligne supp. en haut
    }

    @Test fun altoClef() {
        assertEquals(4, Clef.ALTO.position(Pitch(Pitch.C4)))  // 3e ligne = Do central
        assertEquals("F3", NoteNaming.ENGLISH.name(Clef.ALTO.pitchAt(0)))
    }

    @Test fun grandStaffAssignment() {
        assertEquals(listOf(Clef.TREBLE), ClefMode.GRAND.stavesFor(Pitch.C4 + 4))
        assertEquals(listOf(Clef.BASS), ClefMode.GRAND.stavesFor(Pitch.C4 - 4))
        assertEquals(2, ClefMode.GRAND.stavesFor(Pitch.C4).size)
    }

    @Test fun generatorStaysInRangeAndAvoidsOddAccidentals() {
        val config = NoteConfig(ClefMode.TREBLE, ClefMode.TREBLE.rangeForLedger(1), accidentals = true, count = 0)
        val g = NoteGenerator(config, Random(1))
        var prev: fr.lecnote.notes.NoteQuestion? = null
        repeat(500) {
            val q = g.next(prev, { 0.0 })
            assertTrue(q.pitch.diatonic in config.range)
            val step = q.pitch.step
            assertTrue(!(q.pitch.accidental == 1 && (step == 2 || step == 6)))
            assertTrue(!(q.pitch.accidental == -1 && (step == 0 || step == 3)))
            assertTrue(q != prev)
            prev = q
        }
    }
}
