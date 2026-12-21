package fr.lecnote.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Un point de série quotidienne : étiquette d'axe, libellé complet (au toucher), valeur (null = pas de donnée). */
data class DayPoint(val axis: String, val label: String, val value: Float?)

/**
 * Barres verticales d'une seule série, avec une ligne de référence (objectif) et la valeur
 * du jour touché affichée au-dessus. Une seule échelle (0..max).
 */
@Composable
fun DailyBarChart(points: List<DayPoint>, goal: Float?, unit: String, modifier: Modifier = Modifier) {
    var selected by remember(points) { mutableStateOf(points.lastIndex) }
    val bar = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    Column(modifier) {
        val p = points.getOrNull(selected)
        Text(
            if (p == null) "" else "${p.label} : ${p.value?.let { "%.0f $unit".format(it) } ?: "–"}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Canvas(
            Modifier.fillMaxWidth().height(150.dp).pointerInput(points) {
                detectTapGestures { o ->
                    val slot = size.width / points.size
                    selected = (o.x / slot).toInt().coerceIn(0, points.lastIndex)
                }
            }
        ) {
            val labelH = 16.dp.toPx()
            val plotH = size.height - labelH
            val maxV = maxOf(points.maxOf { it.value ?: 0f }, goal ?: 0f, 1f) * 1.15f
            val slot = size.width / points.size
            val bw = minOf(slot - 2.dp.toPx(), 18.dp.toPx())
            // Ligne de base
            drawLine(grid, Offset(0f, plotH), Offset(size.width, plotH), 1.dp.toPx())
            points.forEachIndexed { i, pt ->
                val v = pt.value ?: 0f
                val x = i * slot + (slot - bw) / 2
                if (v > 0f) {
                    val h = plotH * v / maxV
                    val c = if (i == selected) bar else bar.copy(alpha = 0.55f)
                    // Bout arrondi en haut, ancré à la ligne de base.
                    drawRoundRect(c, Offset(x, plotH - h), Size(bw, h + 4.dp.toPx()), CornerRadius(4.dp.toPx()))
                    drawRect(surface, Offset(x, plotH), Size(bw, 4.dp.toPx() + 1))
                }
                drawContext.canvas.nativeCanvas.drawText(
                    pt.axis, i * slot + slot / 2, size.height - 3.dp.toPx(),
                    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = 11.sp.toPx()
                        color = ink.toArgb()
                        isFakeBoldText = i == selected
                    },
                )
            }
            if (goal != null && goal > 0) {
                val gy = plotH - plotH * goal / maxV
                drawLine(ink, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                drawContext.canvas.nativeCanvas.drawText(
                    "objectif", size.width - 2.dp.toPx(), gy - 4.dp.toPx(),
                    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = android.graphics.Paint.Align.RIGHT
                        textSize = 10.sp.toPx()
                        color = ink.toArgb()
                    },
                )
            }
        }
    }
}

/** Courbe d'une seule série (0..100 %), points aux jours avec données, valeur du point touché. */
@Composable
fun DailyLineChart(points: List<DayPoint>, unit: String, modifier: Modifier = Modifier) {
    var selected by remember(points) { mutableStateOf(points.indexOfLast { it.value != null }) }
    val line = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    Column(modifier) {
        val p = points.getOrNull(selected)
        Text(
            if (p == null) "" else "${p.label} : ${p.value?.let { "%.0f $unit".format(it) } ?: "–"}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Canvas(
            Modifier.fillMaxWidth().height(130.dp).pointerInput(points) {
                detectTapGestures { o ->
                    val slot = size.width / points.size
                    val i = (o.x / slot).toInt().coerceIn(0, points.lastIndex)
                    if (points[i].value != null) selected = i
                }
            }
        ) {
            val labelH = 16.dp.toPx()
            val plotH = size.height - labelH - 6.dp.toPx()
            val top = 6.dp.toPx()
            val slot = size.width / points.size
            fun y(v: Float) = top + plotH * (1 - v / 100f)
            for (g in listOf(0f, 50f, 100f)) {
                drawLine(grid, Offset(0f, y(g)), Offset(size.width, y(g)), 1.dp.toPx())
            }
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 10.sp.toPx(); color = ink.toArgb()
            }
            drawContext.canvas.nativeCanvas.drawText("100 %", 2.dp.toPx(), y(100f) + 11.sp.toPx(), paint)
            val path = Path()
            var started = false
            val pts = ArrayList<Pair<Int, Offset>>()
            points.forEachIndexed { i, pt ->
                val v = pt.value ?: return@forEachIndexed
                val o = Offset(i * slot + slot / 2, y(v))
                if (!started) { path.moveTo(o.x, o.y); started = true } else path.lineTo(o.x, o.y)
                pts += i to o
            }
            drawPath(path, line, style = Stroke(2.dp.toPx()))
            for ((i, o) in pts) {
                val r = if (i == selected) 5.dp.toPx() else 4.dp.toPx()
                drawCircle(surface, r + 2.dp.toPx(), o)
                drawCircle(line, r, o)
            }
            points.forEachIndexed { i, pt ->
                drawContext.canvas.nativeCanvas.drawText(
                    pt.axis, i * slot + slot / 2, size.height - 3.dp.toPx(),
                    android.graphics.Paint(paint).apply {
                        textAlign = android.graphics.Paint.Align.CENTER; textSize = 11.sp.toPx(); isFakeBoldText = i == selected
                    },
                )
            }
        }
    }
}

