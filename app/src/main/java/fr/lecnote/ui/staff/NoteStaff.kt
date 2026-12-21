package fr.lecnote.ui.staff

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import fr.lecnote.music.Clef
import fr.lecnote.music.ClefMode
import fr.lecnote.music.KeySignature
import fr.lecnote.music.Pitch

/**
 * Un groupe de notes à dessiner à une même abscisse : une note seule, un intervalle, un accord,
 * ou une note de mélodie ([filled] = noire avec hampe ; sinon ronde).
 * [xFrac] : position horizontale (0..1) dans la zone des notes.
 */
data class StaffChord(
    val clef: Clef,
    val pitches: List<Pitch>,
    val colors: List<Color>,
    val xFrac: Float = 0.45f,
    val filled: Boolean = false,
)

/**
 * Portée (simple ou grande portée) avec clé, armure et notes.
 * [range] (indices diatoniques) sert à réserver la place des lignes supplémentaires.
 */
@Composable
fun NoteStaff(
    mode: ClefMode,
    range: IntRange,
    keySig: KeySignature,
    chords: List<StaffChord>,
    staffColor: Color,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    val font = rememberMusicFont()
    Canvas(modifier) {
        val staves = mode.staves
        // Étendue verticale nécessaire, en demi-interlignes, pour chaque portée.
        val above = staves.first().let { maxOf(10, range.last - it.bottomLine + 2) } - 8  // au-dessus de la 5e ligne
        val below = staves.last().let { maxOf(2, it.bottomLine - range.first + 2) }        // sous la 1re ligne
        val gapHalf = if (staves.size == 2) {
            // (sur la grande portée, une note n'a jamais plus de 2 lignes supp. entre les portées)
            val ledgerTreble = (Clef.TREBLE.bottomLine - range.first).coerceIn(0, 4)
            val ledgerBass = (range.last - Clef.BASS.topLine).coerceIn(0, 4)
            maxOf(8, ledgerTreble + ledgerBass + 3)
        } else 0
        val totalHalf = above + 8 * staves.size + gapHalf + below
        val maxSpaces = if (wide) 32f else 22f
        val space = minOf(size.height / (totalHalf / 2f + 1f), size.width / maxSpaces, 22.dp.toPx())
        val half = space / 2
        val contentH = totalHalf * half
        val top = (size.height - contentH) / 2

        // y de la 1re ligne (bas) de chaque portée
        val bottomY = ArrayList<Float>()
        var y = top + above * half + 8 * half
        bottomY += y
        if (staves.size == 2) {
            y += gapHalf * half + 8 * half
            bottomY += y
        }

        val staffWidth = minOf(size.width - 2 * space, space * (if (wide) 30 else 18))
        val left = (size.width - staffWidth) / 2
        val right = left + staffWidth
        val lineW = space * 0.13f

        var keyEnd = left
        staves.forEachIndexed { i, clef ->
            for (l in 0..4) {
                val ly = bottomY[i] - l * space
                drawLine(staffColor, Offset(left, ly), Offset(right, ly), lineW)
            }
            val clefX = left + space * 0.6f
            val (glyph, pos) = when (clef) {
                Clef.TREBLE -> Glyph.G_CLEF to 2
                Clef.BASS -> Glyph.F_CLEF to 6
                Clef.ALTO -> Glyph.C_CLEF to 4
            }
            font.draw(this, glyph, clefX, bottomY[i] - pos * half, space, staffColor)
            // Armure
            var kx = clefX + space * 3.3f
            val accGlyph = if (keySig.fifths >= 0) Glyph.SHARP else Glyph.FLAT
            for (p in keySig.positions(clef)) {
                font.draw(this, accGlyph, kx, bottomY[i] - p * half, space, staffColor)
                kx += space * 1.0f
            }
            keyEnd = maxOf(keyEnd, kx)
        }
        // Barres verticales
        val topY = bottomY.first() - 4 * space
        drawLine(staffColor, Offset(left, topY), Offset(left, bottomY.last()), lineW * 1.5f)
        drawLine(staffColor, Offset(right, topY), Offset(right, bottomY.last()), lineW * 1.5f)
        if (staves.size == 2) {
            font.draw(this, Glyph.BRACE, left - space * 0.3f, bottomY.last(), (bottomY.last() - topY) / 4, staffColor, android.graphics.Paint.Align.RIGHT)
        }

        // Zone des notes : après l'armure.
        val areaStart = keyEnd + space * 2.5f
        val areaEnd = right - space * 2f
        for (chord in chords) {
            val si = staves.indexOf(chord.clef).coerceAtLeast(0)
            val cx = areaStart + chord.xFrac * (areaEnd - areaStart)
            drawChord(font, chord, keySig, cx, bottomY[si], space, staffColor)
        }
    }
}

private fun DrawScope.drawChord(font: MusicFont, chord: StaffChord, keySig: KeySignature, cx: Float, bottom: Float, space: Float, staffColor: Color) {
    val half = space / 2
    val head = if (chord.filled) Glyph.HEAD_BLACK else Glyph.HEAD_WHOLE
    val headW = font.width(head, space)
    val order = chord.pitches.indices.sortedBy { chord.pitches[it].diatonic }
    val pos = chord.pitches.map { chord.clef.position(it) }
    val x0 = cx - headW / 2

    // Secondes : la note du haut est décalée à droite.
    val shifted = BooleanArray(chord.pitches.size)
    for (k in 1 until order.size) {
        val i = order[k]; val prev = order[k - 1]
        if (pos[i] - pos[prev] == 1 && !shifted[prev]) shifted[i] = true
    }
    val anyShift = shifted.any { it }

    // Lignes supplémentaires
    val minP = pos.min(); val maxP = pos.max()
    val lx0 = x0 - space * 0.4f
    val lx1 = x0 + headW * (if (anyShift) 2 else 1) + space * 0.4f
    drawLedgers(minP, maxP, bottom, half, lx0, lx1, staffColor, space * 0.16f)

    // Têtes de notes
    for (i in chord.pitches.indices) {
        val x = if (shifted[i]) x0 + headW - space * 0.05f else x0
        font.draw(this, head, x, bottom - pos[i] * half, space, chord.colors.getOrElse(i) { staffColor })
    }

    // Hampe (mélodie)
    if (chord.filled && chord.pitches.size == 1) {
        val p = pos[0]
        val ny = bottom - p * half
        val stemW = space * 0.12f
        val c = chord.colors.firstOrNull() ?: staffColor
        val len = maxOf(3.5f * space, kotlin.math.abs(p - 4) * half) // atteint au moins la ligne du milieu
        if (p < 4) {
            val sx = x0 + headW - stemW
            drawRect(c, Offset(sx, ny - len), Size(stemW, len - space * 0.17f))
        } else {
            drawRect(c, Offset(x0, ny + space * 0.17f), Size(stemW, len - space * 0.17f))
        }
    }

    // Altérations, en colonnes de haut en bas.
    val columns = ArrayList<MutableList<Int>>()
    for (i in order.reversed()) {
        val acc = keySig.writtenAccidental(chord.pitches[i]) ?: continue
        var col = columns.indexOfFirst { c -> c.all { kotlin.math.abs(it - pos[i]) >= 6 } }
        if (col < 0) { columns += mutableListOf<Int>(); col = columns.lastIndex }
        columns[col] += pos[i]
        val g = when (acc) { 1 -> Glyph.SHARP; -1 -> Glyph.FLAT; else -> Glyph.NATURAL }
        val aw = font.width(g, space)
        val ax = x0 - space * 0.3f - (col + 1) * (aw + space * 0.25f)
        font.draw(this, g, ax, bottom - pos[i] * half, space, chord.colors.getOrElse(i) { staffColor })
    }
}

private fun DrawScope.drawLedgers(minP: Int, maxP: Int, bottom: Float, half: Float, x0: Float, x1: Float, color: Color, w: Float) {
    var q = -2
    while (q >= minP) { val y = bottom - q * half; drawLine(color, Offset(x0, y), Offset(x1, y), w); q -= 2 }
    q = 10
    while (q <= maxP) { val y = bottom - q * half; drawLine(color, Offset(x0, y), Offset(x1, y), w); q += 2 }
}
