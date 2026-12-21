package fr.lecnote

import fr.lecnote.chords.ChordGenerator
import fr.lecnote.music.Chord
import fr.lecnote.music.ChordQuality
import fr.lecnote.music.Clef
import fr.lecnote.music.NoteNaming
import fr.lecnote.music.Pitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChordTest {
    private val fr = NoteNaming.LATIN
    private val en = NoteNaming.ENGLISH
    private fun names(c: Chord) = c.pitches.map { fr.name(it, false) }

    @Test fun spelling() {
        assertEquals(listOf("Do", "Mi", "Sol"), names(Chord(Pitch.of(0, 4), ChordQuality.MAJOR)))
        assertEquals(listOf("Do", "Mi♭", "Sol"), names(Chord(Pitch.of(0, 4), ChordQuality.MINOR)))
        assertEquals(listOf("Si", "Ré", "Fa"), names(Chord(Pitch.of(6, 3), ChordQuality.DIM)))
        assertEquals(listOf("Do", "Mi", "Sol♯"), names(Chord(Pitch.of(0, 4), ChordQuality.AUG)))
        assertEquals(listOf("Sol", "Si", "Ré", "Fa"), names(Chord(Pitch.of(4, 4), ChordQuality.DOM7)))
        assertEquals(listOf("Si♭", "Ré", "Fa", "La"), names(Chord(Pitch.of(6, 3, -1), ChordQuality.MAJ7)))
        assertEquals(listOf("Fa♯", "La", "Do♯"), names(Chord(Pitch.of(3, 4, 1), ChordQuality.MINOR)))
    }

    @Test fun names() {
        assertEquals("Do majeur", Chord(Pitch.of(0, 4), ChordQuality.MAJOR).name(fr))
        assertEquals("Ré mineur", Chord(Pitch.of(1, 4), ChordQuality.MINOR).name(fr))
        assertEquals("Sol7", Chord(Pitch.of(4, 4), ChordQuality.DOM7).name(fr))
        assertEquals("Dm7", Chord(Pitch.of(1, 4), ChordQuality.MIN7).name(en))
        assertEquals("B♭dim", Chord(Pitch.of(6, 3, -1), ChordQuality.DIM).name(en))
    }

    @Test fun inversions() {
        val c = Chord(Pitch.of(0, 4), ChordQuality.MAJOR, 1)
        assertEquals(listOf("Mi", "Sol", "Do"), names(c))
        assertEquals(64, c.bass.midi)
        assertTrue(c.pitches.zipWithNext().all { (a, b) -> b.midi > a.midi })
        val c2 = Chord(Pitch.of(4, 3), ChordQuality.DOM7, 3)
        assertEquals("Fa", fr.name(c2.bass, false))
    }

    @Test fun invalidSpellingsAreRejected() {
        // Si augmenté demanderait un Fa double dièse.
        assertTrue(!Chord(Pitch.of(6, 4), ChordQuality.AUG).valid)
    }

    @Test fun generatorRespectsLevel() {
        val g = ChordGenerator(1, random = Random(3))
        repeat(300) {
            val c = g.next(null, Clef.TREBLE)
            assertTrue(c.quality == ChordQuality.MAJOR || c.quality == ChordQuality.MINOR)
            assertEquals(0, c.inversion)
            assertTrue(c.valid)
        }
        val g4 = ChordGenerator(4, random = Random(3))
        var inverted = 0
        repeat(300) {
            val c = g4.next(null, Clef.TREBLE)
            if (c.inversion > 0) inverted++
            assertTrue(c.pitches.all { Clef.TREBLE.position(it) in -6..16 })
        }
        assertTrue(inverted > 50)
    }

    @Test fun nameOptionsAreDistinct() {
        val g = ChordGenerator(3, random = Random(8))
        repeat(200) {
            val c = g.next(null)
            val opts = g.nameOptions(c)
            assertEquals(4, opts.size)
            assertTrue(c in opts)
            assertEquals(4, opts.map { it.pitchClasses }.toSet().size)
        }
    }

    @Test fun keyboardVoicingStartsInFourthOctave() {
        val g = ChordGenerator(4, random = Random(1))
        repeat(200) {
            val c = g.next(null)
            val v = ChordGenerator.keyboardVoicing(c)
            assertTrue(v.first() in 60..71)
            assertTrue(v.last() <= 83)
            assertEquals(c.pitchClasses, v.map { it % 12 }.toSet())
        }
    }
}
