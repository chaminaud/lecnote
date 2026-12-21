package fr.lecnote

import fr.lecnote.rhythm.HitGrade
import fr.lecnote.rhythm.RhythmGenerator
import fr.lecnote.rhythm.RhythmLevel
import fr.lecnote.rhythm.RhythmScorer
import fr.lecnote.ui.staff.RhythmLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RhythmTest {
    @Test fun measuresAreFull() {
        val g = RhythmGenerator(Random(42))
        for (level in RhythmLevel.entries) for (beats in 2..4) repeat(200) {
            val ex = g.generate(level, beats, 3)
            for (m in ex.measures) assertEquals(beats * 12, m.ticks)
            assertTrue(ex.onsets().isNotEmpty())
        }
    }

    @Test fun level1HasNoRestsOrEighths() {
        val g = RhythmGenerator(Random(7))
        repeat(200) {
            val ex = g.generate(RhythmLevel.L1, 4, 2)
            assertTrue(ex.timeline().all { !it.second.rest && it.second.ticks >= 12 })
        }
    }

    @Test fun scorerGrades() {
        val expected = listOf(0.0, 500.0, 1000.0, 1500.0)
        val taps = listOf(20.0, 580.0, 1300.0, 1350.0) // parfait, bien, (rien pour 1000), 1350 = imprécis pour 1500… et 1300 en trop
        val s = RhythmScorer.score(expected, taps)
        assertEquals(HitGrade.PERFECT, s.hits[0].grade)
        assertEquals(HitGrade.GOOD, s.hits[1].grade)
        assertEquals(HitGrade.MISSED, s.hits[2].grade)
        assertEquals(HitGrade.OFF, s.hits[3].grade)
        assertEquals(1, s.extraTaps)
    }

    @Test fun perfectRunScores100() {
        val expected = listOf(0.0, 250.0, 500.0, 1000.0)
        val s = RhythmScorer.score(expected, expected.map { it + 10 })
        assertEquals(100, s.percent)
        assertEquals(10.0, s.meanDeltaMs!!, 0.001)
    }

    @Test fun layoutKeepsEventsOrdered() {
        val ex = RhythmGenerator(Random(3)).generate(RhythmLevel.L4, 4, 4)
        val lines = RhythmLayout.layout(ex, 30f)
        assertEquals(ex.timeline().size, lines.sumOf { it.events.size })
        for (l in lines) {
            assertTrue(l.width <= 30.01f)
            assertTrue(l.events.zipWithNext().all { (a, b) -> b.x > a.x && b.tick > a.tick })
        }
    }
}
