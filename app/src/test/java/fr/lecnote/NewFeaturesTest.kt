package fr.lecnote

import fr.lecnote.music.Clef
import fr.lecnote.music.ClefMode
import fr.lecnote.music.KeySignature
import fr.lecnote.music.NoteNaming
import fr.lecnote.music.Pitch
import fr.lecnote.notes.KeyChoice
import fr.lecnote.notes.NoteConfig
import fr.lecnote.notes.NoteGenerator
import fr.lecnote.notes.NoteKind
import fr.lecnote.rhythm.HitGrade
import fr.lecnote.rhythm.RhythmGenerator
import fr.lecnote.rhythm.RhythmLevel
import fr.lecnote.rhythm.RhythmScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NewFeaturesTest {
    @Test fun keySignatures() {
        val g = KeySignature(1)
        assertEquals(1, g.alter(3))   // Fa#
        assertEquals(0, g.alter(0))
        assertEquals("Sol majeur", g.majorName(NoteNaming.LATIN))
        assertEquals("Si♭ majeur", KeySignature(-2).majorName(NoteNaming.LATIN))
        assertEquals("E major", KeySignature(4).majorName(NoteNaming.ENGLISH))
        assertEquals(listOf(8, 5), KeySignature(2).positions(Clef.TREBLE))   // Fa5, Do5
        assertEquals(listOf(6, 3), KeySignature(2).positions(Clef.BASS))     // Fa3, Do3
        // Note écrite sans altération dans une armure : rien à écrire ; Fa naturel en Sol majeur : bécarre.
        assertEquals(null, g.writtenAccidental(Pitch.of(3, 4, 1)))
        assertEquals(0, g.writtenAccidental(Pitch.of(3, 4, 0)))
    }

    @Test fun keyAppliedToGeneratedNotes() {
        val cfg = NoteConfig(ClefMode.TREBLE, ClefMode.TREBLE.rangeForLedger(1), false, 0, keys = KeyChoice(KeySignature(-3), false))
        val g = NoteGenerator(cfg, Random(5))
        repeat(300) {
            val q = g.next(null, { 0.0 })
            assertEquals(null, q.keySig.writtenAccidental(q.pitch))
        }
    }

    @Test fun chordsAndIntervalsFitOneStaff() {
        for (kind in listOf(NoteKind.INTERVAL, NoteKind.CHORD)) {
            val cfg = NoteConfig(ClefMode.GRAND, ClefMode.GRAND.rangeForLedger(1), true, 0, kind = kind)
            val g = NoteGenerator(cfg, Random(9))
            repeat(300) {
                val q = g.next(null, { 0.0 })
                assertEquals(if (kind == NoteKind.CHORD) 3 else 2, q.pitches.size)
                assertTrue(q.pitches.all { q.clef in ClefMode.GRAND.stavesFor(it.diatonic) })
                assertEquals(q.midis.size, q.midis.toSet().size)
            }
        }
    }

    @Test fun melodiesStayNearStaff() {
        val cfg = NoteConfig(ClefMode.BASS, ClefMode.BASS.rangeForLedger(2), false, 0, kind = NoteKind.MELODY, melodyLength = 8)
        val g = NoteGenerator(cfg, Random(2))
        repeat(200) {
            val q = g.next(null, { 0.0 })
            assertEquals(8, q.pitches.size)
            assertTrue(q.pitches.all { it.diatonic in cfg.range })
            assertTrue(q.pitches.zipWithNext().all { (a, b) -> kotlin.math.abs(a.diatonic - b.diatonic) <= 4 })
        }
    }

    @Test fun progressionStartsWithLandmarks() {
        val order = NoteGenerator.progressionOrder(ClefMode.TREBLE)
        assertEquals(listOf(32, 28, 35), order.take(3))
        assertEquals(order.size, order.toSet().size)
    }

    @Test fun dictationOptionsAreDistinct() {
        val g = RhythmGenerator(Random(11))
        for (level in RhythmLevel.entries) repeat(50) {
            val (opts, idx) = g.dictation(level, 4, 2)
            assertEquals(4, opts.size)
            assertTrue(idx in 0..3)
            for (i in opts.indices) for (j in i + 1 until opts.size) assertTrue(!opts[i].sameRhythm(opts[j]))
        }
    }

    @Test fun pitchedRhythmAndWrongNotes() {
        val ex = RhythmGenerator(Random(4)).generate(RhythmLevel.L2, 4, 2, Clef.TREBLE)
        assertTrue(ex.onsetMidis().all { it != null })
        assertTrue(ex.timeline().filter { !it.second.rest }.all { Clef.TREBLE.position(it.second.pitch!!) in 0..8 })
        val s = RhythmScorer.score(listOf(0.0, 500.0), listOf(0.0, 500.0), listOf(60, 62), listOf(60, 64))
        assertEquals(HitGrade.PERFECT, s.hits[0].grade)
        assertEquals(HitGrade.WRONG_NOTE, s.hits[1].grade)
    }
}
