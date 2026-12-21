package fr.lecnote.ui.staff

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import fr.lecnote.R

/** Glyphes SMuFL de la police Bravura. */
object Glyph {
    const val G_CLEF = "\uE050"
    const val F_CLEF = "\uE062"
    const val C_CLEF = "\uE05C"
    const val BRACE = "\uE000"
    const val HEAD_WHOLE = "\uE0A2"
    const val HEAD_HALF = "\uE0A3"
    const val HEAD_BLACK = "\uE0A4"
    const val FLAT = "\uE260"
    const val NATURAL = "\uE261"
    const val SHARP = "\uE262"
    const val DOT = "\uE1E7"
    const val FLAG_8_UP = "\uE240"
    const val FLAG_16_UP = "\uE242"
    const val REST_WHOLE = "\uE4E3"
    const val REST_HALF = "\uE4E4"
    const val REST_QUARTER = "\uE4E5"
    const val REST_8 = "\uE4E6"
    const val REST_16 = "\uE4E7"
    const val TUPLET_3 = "\uE883"

    fun timeSigDigit(d: Int) = (0xE080 + d).toChar().toString()
}

/** Dessine des glyphes Bravura ; la taille de police vaut 4 interlignes (convention SMuFL). */
class MusicFont(private val typeface: Typeface) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = this@MusicFont.typeface }

    fun width(glyph: String, space: Float): Float {
        paint.textSize = space * 4
        return paint.measureText(glyph)
    }

    /** Dessine [glyph] avec son origine SMuFL (ligne de base) en (x, y). */
    fun draw(scope: DrawScope, glyph: String, x: Float, y: Float, space: Float, color: Color, align: Paint.Align = Paint.Align.LEFT) {
        paint.textSize = space * 4
        paint.color = color.toArgb()
        paint.textAlign = align
        scope.drawContext.canvas.nativeCanvas.drawText(glyph, x, y, paint)
    }
}

@Composable
fun rememberMusicFont(): MusicFont {
    val context = LocalContext.current
    return remember {
        MusicFont(ResourcesCompat.getFont(context, R.font.bravura) ?: Typeface.DEFAULT)
    }
}
