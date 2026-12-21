package fr.lecnote.ui.keyboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import fr.lecnote.music.Pitch

/** Touches blanches entre [low] et [high] (inclus), élargies aux touches blanches voisines. */
fun keyboardWhiteRange(low: Int, high: Int): IntRange {
    var lo = low
    var hi = high
    while (Pitch.isBlackKey(lo)) lo--
    while (Pitch.isBlackKey(hi)) hi++
    return lo..hi
}

private data class KeyRect(val midi: Int, val x: Float, val w: Float, val black: Boolean)

/**
 * Morceau de clavier de piano. [highlights] colore certaines touches ;
 * [label] donne le texte à écrire sur une touche blanche (ou null).
 */
@Composable
fun PianoKeyboard(
    low: Int,
    high: Int,
    highlights: Map<Int, Color>,
    label: (Int) -> String?,
    onKey: (midi: Int, nanos: Long) -> Unit,
    modifier: Modifier = Modifier,
    minWhiteWidthDp: Float = 34f,
) {
    val range = keyboardWhiteRange(low, high)
    val whites = range.filter { !Pitch.isBlackKey(it) }
    val onKeyState = rememberUpdatedState(onKey)
    val density = LocalDensity.current

    BoxWithConstraints(modifier) {
        val availPx = constraints.maxWidth.toFloat()
        val minW = with(density) { minWhiteWidthDp.dp.toPx() }
        val whiteW = maxOf(minW, availPx / whites.size)
        val totalW = whiteW * whites.size
        val scrollable = totalW > availPx + 1
        val scroll = rememberScrollState()

        // Centre la vue sur le milieu de la tessiture au départ.
        LaunchedEffect(range, scrollable) {
            if (scrollable) scroll.scrollTo(((totalW - availPx) / 2).toInt())
        }

        val keys = buildList {
            whites.forEachIndexed { i, m -> add(KeyRect(m, i * whiteW, whiteW, false)) }
            whites.forEachIndexed { i, m ->
                val b = m + 1
                if (b <= range.last && Pitch.isBlackKey(b)) {
                    val bw = whiteW * 0.6f
                    add(KeyRect(b, (i + 1) * whiteW - bw / 2, bw, true))
                }
            }
        }

        val widthDp = with(density) { totalW.toDp() }
        val base = Modifier.fillMaxHeight().let { if (scrollable) it.horizontalScroll(scroll) else it }

        Canvas(
            base
                .width(widthDp)
                .pointerInput(keys, scrollable) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pos = down.position
                        val blackH = size.height * 0.62f
                        // Les touches noires sont en fin de liste : elles sont prioritaires.
                        val hit = keys.lastOrNull { k ->
                            pos.x >= k.x && pos.x < k.x + k.w && (!k.black || pos.y < blackH)
                        }
                        if (hit == null) return@awaitEachGesture
                        // Instant du contact, ramené sur l'horloge System.nanoTime.
                        val age = (android.os.SystemClock.uptimeMillis() - down.uptimeMillis).coerceAtLeast(0)
                        val nanos = System.nanoTime() - age * 1_000_000L
                        if (!scrollable) {
                            onKeyState.value(hit.midi, nanos)
                        } else {
                            // Sur un clavier défilant, on attend le relâchement pour distinguer tap et défilement.
                            val up = waitForUpOrCancellation()
                            if (up != null) onKeyState.value(hit.midi, nanos)
                        }
                    }
                }
        ) {
            val h = size.height
            val blackH = h * 0.62f
            val radius = CornerRadius(6.dp.toPx())
            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = minOf(whiteW * 0.36f, 14.dp.toPx())
                color = Color(0xFF555555).toArgb()
            }
            for (k in keys) {
                if (k.black) continue
                val c = highlights[k.midi] ?: Color.White
                drawRoundRect(c, Offset(k.x + 1, -radius.x), Size(k.w - 2, h + radius.x), radius)
                drawRoundRect(Color(0xFF9E9E9E), Offset(k.x + 1, -radius.x), Size(k.w - 2, h + radius.x), radius, style = Stroke(1.dp.toPx()))
                val text = label(k.midi)
                if (text != null) {
                    drawContext.canvas.nativeCanvas.drawText(text, k.x + k.w / 2, h - 10.dp.toPx(), textPaint)
                }
            }
            for (k in keys) {
                if (!k.black) continue
                val c = highlights[k.midi] ?: Color(0xFF1E1E1E)
                drawRoundRect(c, Offset(k.x, -radius.x), Size(k.w, blackH + radius.x), CornerRadius(4.dp.toPx()))
                if (highlights[k.midi] == null) {
                    drawRect(Color(0xFF424242), Offset(k.x + k.w * 0.15f, blackH - 8.dp.toPx()), Size(k.w * 0.7f, 5.dp.toPx()))
                }
            }
            drawRect(Color(0xFFB71C1C), Offset(0f, 0f), Size(size.width, 3.dp.toPx()))
        }
    }
}
