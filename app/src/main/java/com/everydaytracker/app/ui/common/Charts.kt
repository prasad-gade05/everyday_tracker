package com.everydaytracker.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ChartPoint(val label: String, val value: Double?)

@Composable
fun LineChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    secondSeries: List<Double?>? = null,
    secondColor: Color = Color(0xFFF59E0B),
    yMin: Double? = null,
    yMax: Double? = null,
    yFormat: (Double) -> String = { "%.0f".format(it) },
    heightDp: Int = 180
) {
    val primary = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val allValues = points.mapNotNull { it.value } + (secondSeries?.filterNotNull().orEmpty())
    if (allValues.isEmpty()) {
        Text("No data yet", color = labelColor, modifier = modifier.padding(16.dp))
        return
    }
    val minV = yMin ?: allValues.min()
    val maxV = yMax ?: allValues.max()
    val range = (maxV - minV).takeIf { it != 0.0 } ?: 1.0
    val lo = yMin ?: (minV - range * 0.08)
    val hi = yMax ?: (maxV + range * 0.08)
    val span = (hi - lo).takeIf { it != 0.0 } ?: 1.0

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(heightDp.dp)) {
            Canvas(modifier = Modifier.fillMaxWidth().height(heightDp.dp)) {
                val leftPad = 44f; val rightPad = 12f; val topPad = 10f; val bottomPad = size.height - 26f
                val plotW = size.width - leftPad - rightPad
                val plotH = bottomPad - topPad
                fun x(i: Int): Float = if (points.size <= 1) leftPad + plotW / 2 else leftPad + plotW * i / (points.size - 1)
                fun y(v: Double): Float = topPad + plotH * (1f - ((v - lo) / span).toFloat())

                // Gridlines + y labels (4)
                val labelStyle = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, color = labelColor)
                for (g in 0..3) {
                    val frac = g / 3f
                    val gy = topPad + plotH * frac
                    drawLine(gridColor, Offset(leftPad, gy), Offset(leftPad + plotW, gy), strokeWidth = 1f)
                    val gv = hi - (hi - lo) * frac
                    val layout = textMeasurer.measure(yFormat(gv), labelStyle)
                    drawText(textMeasurer, yFormat(gv), topLeft = Offset(leftPad - layout.size.width - 6f, gy - layout.size.height / 2), style = labelStyle)
                }
                // Zero line emphasis when in range
                if (lo < 0 && hi > 0) {
                    val zy = y(0.0)
                    drawLine(labelColor.copy(alpha = 0.6f), Offset(leftPad, zy), Offset(leftPad + plotW, zy), strokeWidth = 1.5f)
                }

                fun drawSeries(values: List<Double?>, color: Color, fill: Boolean) {
                    val path = Path()
                    var started = false
                    values.forEachIndexed { i, v ->
                        if (v == null) { started = false; return@forEachIndexed }
                        val px = x(i); val py = y(v)
                        if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
                        drawCircle(color, radius = 3f, center = Offset(px, py))
                    }
                    if (fill) {
                        // Fill under the first series to the zero line (or bottom).
                        val fillBase = y(if (lo < 0 && hi > 0) 0.0 else lo)
                        var started2 = false
                        val fp = Path()
                        values.forEachIndexed { i, v ->
                            if (v == null) { started2 = false; return@forEachIndexed }
                            val px = x(i); val py = y(v)
                            if (!started2) { fp.moveTo(px, py); started2 = true } else fp.lineTo(px, py)
                        }
                        // crude close: line to bottom corners using first/last indices present
                        val firstIdx = values.indexOfFirst { it != null }
                        val lastIdx = values.indexOfLast { it != null }
                        if (firstIdx >= 0 && lastIdx >= 0) {
                            fp.lineTo(x(lastIdx), fillBase)
                            fp.lineTo(x(firstIdx), fillBase)
                            fp.close()
                            drawPath(fp, color.copy(alpha = 0.18f))
                        }
                    }
                    drawPath(path, color, style = Stroke(width = 2.5f))
                }
                drawSeries(points.map { it.value }, primary, fill = true)
                if (secondSeries != null) drawSeries(secondSeries, secondColor, fill = false)
            }
        }
        // X labels: first / middle / last
        Row(modifier = Modifier.fillMaxWidth().padding(start = 44.dp, end = 12.dp)) {
            val mid = points.size / 2
            Text(points.firstOrNull()?.label ?: "", fontSize = 10.sp, color = labelColor, modifier = Modifier.weight(1f))
            if (points.size > 2) Text(points[mid].label, fontSize = 10.sp, color = labelColor, modifier = Modifier.weight(1f))
            Text(points.lastOrNull()?.label ?: "", fontSize = 10.sp, color = labelColor)
        }
    }
}

/** Vertical bars for 0-100 percent series (habit completion trend). */
@Composable
fun PercentBars(
    bars: List<Pair<String, Int?>>, // label -> percent (null = no data)
    modifier: Modifier = Modifier,
    maxBarsShown: Int = 90
) {
    val shown = remember(bars) { if (bars.size <= maxBarsShown) bars else bars.takeLast(maxBarsShown) }
    val good = Color(0xFF10B981)
    val warn = Color(0xFFF59E0B)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().height(110.dp)) {
            shown.forEach { (_, pct) ->
                val frac = ((pct ?: 0).coerceIn(0, 100)) / 100f
                val color = when {
                    pct == null -> Color.Gray.copy(alpha = 0.15f)
                    pct >= 100 -> good
                    pct > 0 -> good.copy(alpha = 0.55f)
                    else -> Color.Gray.copy(alpha = 0.4f)
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth().height(110.dp), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                    Box(
                        modifier = Modifier.fillMaxWidth(0.75f)
                            .height((4 + frac * 100).dp)
                            .padding(0.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height((4 + frac * 100).dp)) {
                            drawRoundRect(color = color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f, 2f))
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(shown.firstOrNull()?.first ?: "", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(shown.lastOrNull()?.first ?: "", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        @Suppress("UNUSED_EXPRESSION") warn
    }
}
