package fr.lecnote.ui.staff

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import fr.lecnote.music.Clef
import fr.lecnote.music.NoteValue
import fr.lecnote.music.RhythmExercise

private const val FLAG_8_DOWN = "\uE241"
private const val FLAG_16_DOWN = "\uE243"

/**
 * Partition rythmique : portée à une ligne (rythme seul) ou à cinq lignes avec clé (rythme et notes).
 * [noteColors] colore les notes par indice d'attaque ; [cursorTick] affiche un curseur de lecture.
 */
@Composable
fun RhythmStaff(
    exercise: RhythmExercise,
    color: Color,
    noteColors: Map<Int, Color>,
    cursorTick: () -> Double?,
    cursorColor: Color,
    modifier: Modifier = Modifier,
    maxSpaceDp: Float = 14f,
) {
    val font = rememberMusicFont()
    val density = LocalDensity.current
    val fiveLines = exercise.clef != null
    val lineHeight = if (fiveLines) 12f else 9f      // hauteur d'une ligne de partition, en interlignes
    val midY = if (fiveLines) 6f else 5.5f           // ligne du milieu dans la bande
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthPx = constraints.maxWidth.toFloat()
        val space = with(density) { (widthPx / 38f).coerceIn(7.dp.toPx(), maxSpaceDp.dp.toPx()) }
        val margin = space * 1.2f
        val lineWidth = (widthPx - 2 * margin) / space
        val lines = remember(exercise, lineWidth) { RhythmLayout.layout(exercise, lineWidth) }
        val heightDp = with(density) { (lines.size * lineHeight * space + space).toDp() }

        Canvas(Modifier.fillMaxWidth().height(heightDp)) {
            lines.forEachIndexed { li, line ->
                val top = space * 0.5f + li * lineHeight * space
                drawRhythmLine(font, exercise, line, margin, top + midY * space, space, color, noteColors)
            }
            val t = cursorTick()
            if (t != null) {
                val li = lines.indexOfFirst { t < it.endTick }.let { if (it < 0) lines.lastIndex else it }
                val line = lines[li]
                val x = margin + RhythmLayout.cursorX(line, t) * space
                val top = space * 0.5f + li * lineHeight * space
                drawRect(cursorColor, Offset(x - space * 0.15f, top + space), Size(space * 0.3f, (lineHeight - 2) * space))
            }
        }
    }
}

private fun DrawScope.drawRhythmLine(
    font: MusicFont,
    ex: RhythmExercise,
    line: RhythmLine,
    left: Float,
    mid: Float,       // y de la ligne du milieu (ou de la ligne unique)
    s: Float,
    color: Color,
    noteColors: Map<Int, Color>,
) {
    val clef = ex.clef
    val half = s / 2
    val lw = s * 0.13f
    val x1 = left + line.barlines.last() * s
    val bottom = mid + 2 * s  // 1re ligne (portée à 5 lignes)

    if (clef != null) {
        for (l in 0..4) drawLine(color, Offset(left, bottom - l * s), Offset(x1, bottom - l * s), lw)
        val (g, pos) = when (clef) {
            Clef.TREBLE -> Glyph.G_CLEF to 2
            Clef.BASS -> Glyph.F_CLEF to 6
            Clef.ALTO -> Glyph.C_CLEF to 4
        }
        font.draw(this, g, left + s * 0.5f, bottom - pos * half, s, color)
    } else {
        drawLine(color, Offset(left, mid), Offset(x1, mid), lw)
    }
    val clefW = if (clef != null) RhythmLayout.CLEF_WIDTH else 0f
    val barTop = if (clef != null) mid - 2 * s else mid - 1.5f * s
    val barH = if (clef != null) 4 * s else 3 * s

    if (line.showTimeSig) {
        val tx = left + (clefW + 1.2f) * s
        font.draw(this, Glyph.timeSigDigit(ex.beatsPerMeasure), tx, mid - s, s, color, android.graphics.Paint.Align.CENTER)
        font.draw(this, Glyph.timeSigDigit(4), tx, mid + s, s, color, android.graphics.Paint.Align.CENTER)
    }
    // Barres de mesure
    line.barlines.forEachIndexed { i, b ->
        val bx = left + b * s
        if (line.final && i == line.barlines.lastIndex) {
            drawRect(color, Offset(bx - s * 0.5f, barTop), Size(s * 0.5f, barH))
            drawRect(color, Offset(bx - s * 0.9f, barTop), Size(lw * 1.4f, barH))
        } else {
            drawRect(color, Offset(bx - lw, barTop), Size(lw * 1.4f, barH))
        }
    }

    val headBlackW = font.width(Glyph.HEAD_BLACK, s)
    val stemW = s * 0.12f
    fun posOf(pe: PlacedEvent): Int = pe.event.pitch?.let { clef?.position(it) } ?: 4
    fun yOf(pe: PlacedEvent): Float = if (clef == null) mid else bottom - posOf(pe) * half
    fun colorOf(pe: PlacedEvent) = if (pe.noteIndex >= 0) noteColors[pe.noteIndex] ?: color else color

    val byCell = line.events.groupBy { it.cellId }
    for ((_, cellEvents) in byCell) {
        val beamed = cellEvents.size > 1 && cellEvents.all { !it.event.rest && it.event.value.ticks <= 6 }
        // Sens des hampes : vers le haut sous la ligne du milieu.
        val notes = cellEvents.filter { !it.event.rest }
        val up = clef == null || notes.isEmpty() || notes.map { posOf(it) }.average() < 4
        val beamY = if (!beamed) 0f else if (up) notes.minOf { yOf(it) } - 3.5f * s else notes.maxOf { yOf(it) } + 3.5f * s

        for (pe in cellEvents) {
            val e = pe.event
            val x = left + pe.x * s
            val c = colorOf(pe)
            if (e.rest) {
                val g = when (e.value) {
                    NoteValue.WHOLE -> Glyph.REST_WHOLE
                    NoteValue.HALF -> Glyph.REST_HALF
                    NoteValue.QUARTER -> Glyph.REST_QUARTER
                    NoteValue.EIGHTH -> Glyph.REST_8
                    NoteValue.SIXTEENTH -> Glyph.REST_16
                }
                // Origine SMuFL : la pause pend sous la 4e ligne (ou la ligne unique), les autres sont centrés.
                val ry = if (clef != null && e.value == NoteValue.WHOLE) mid - s else mid
                font.draw(this, g, x, ry, s, c)
                if (e.dotted) font.draw(this, Glyph.DOT, x + font.width(g, s) + s * 0.3f, mid - half, s, c)
                continue
            }
            val ny = yOf(pe)
            val p = posOf(pe)
            val head = when (e.value) {
                NoteValue.WHOLE -> Glyph.HEAD_WHOLE
                NoteValue.HALF -> Glyph.HEAD_HALF
                else -> Glyph.HEAD_BLACK
            }
            font.draw(this, head, x, ny, s, c)
            val hw = font.width(head, s)
            if (e.dotted) {
                val dy = if (clef == null || p % 2 == 0) ny - half else ny
                font.draw(this, Glyph.DOT, x + hw + s * 0.3f, dy, s, c)
            }
            if (e.value == NoteValue.WHOLE) continue
            val stemUp = if (beamed) up else (clef == null || p < 4)
            val sx = if (stemUp) x + headBlackW - stemW else x
            val tip = when {
                beamed -> beamY
                stemUp -> minOf(ny - 3.5f * s, if (p < -2) mid else Float.MAX_VALUE)
                else -> maxOf(ny + 3.5f * s, if (p > 10) mid else -Float.MAX_VALUE)
            }
            if (stemUp) drawRect(c, Offset(sx, tip), Size(stemW, ny - s * 0.17f - tip))
            else drawRect(c, Offset(sx, ny + s * 0.17f), Size(stemW, tip - ny - s * 0.17f))
            if (!beamed) {
                val flag = when (e.value) {
                    NoteValue.EIGHTH -> if (stemUp) Glyph.FLAG_8_UP else FLAG_8_DOWN
                    NoteValue.SIXTEENTH -> if (stemUp) Glyph.FLAG_16_UP else FLAG_16_DOWN
                    else -> null
                }
                if (flag != null) font.draw(this, flag, sx, tip, s, c)
            }
        }
        if (beamed) {
            val beamH = s * 0.5f
            val c = colorOf(cellEvents.first())
            val xs = cellEvents.map { pe -> left + pe.x * s + if (up) headBlackW - stemW else 0f }
            val y1 = if (up) beamY else beamY - beamH
            drawRect(c, Offset(xs.first(), y1), Size(xs.last() - xs.first() + stemW, beamH))
            // Seconde ligature pour les doubles croches
            val y2 = if (up) beamY + s * 0.75f else beamY - s * 0.75f - beamH
            val isSixteenth = cellEvents.map { it.event.value == NoteValue.SIXTEENTH }
            var i = 0
            while (i < cellEvents.size) {
                if (!isSixteenth[i]) { i++; continue }
                var j = i
                while (j + 1 < cellEvents.size && isSixteenth[j + 1]) j++
                if (j > i) {
                    drawRect(c, Offset(xs[i], y2), Size(xs[j] - xs[i] + stemW, beamH))
                } else {
                    val stub = s * 1.1f
                    if (i == cellEvents.lastIndex) drawRect(c, Offset(xs[i] - stub + stemW, y2), Size(stub, beamH))
                    else drawRect(c, Offset(xs[i], y2), Size(stub, beamH))
                }
                i = j + 1
            }
            if (cellEvents.any { it.event.triplet }) {
                val midX = (xs.first() + xs.last()) / 2
                val ty = if (up) beamY - s * 0.6f else beamY + s * 1.6f
                font.draw(this, Glyph.TUPLET_3, midX, ty, s, c, android.graphics.Paint.Align.CENTER)
            }
        }
    }
}
