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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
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

    val bounds = remember(points, secondSeries, yMin, yMax) {
        var minV = Double.POSITIVE_INFINITY
        var maxV = Double.NEGATIVE_INFINITY
        var hasData = false
        for (p in points) {
            val v = p.value ?: continue
            hasData = true
            if (v < minV) minV = v
            if (v > maxV) maxV = v
        }
        if (secondSeries != null) {
            for (v in secondSeries) {
                if (v == null) continue
                hasData = true
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }
        }
        if (!hasData) null else {
            val lo0 = yMin ?: minV
            val hi0 = yMax ?: maxV
            val range = (hi0 - lo0).takeIf { it != 0.0 } ?: 1.0
            val lo = yMin ?: (minV - range * 0.08)
            val hi = yMax ?: (maxV + range * 0.08)
            val span = (hi - lo).takeIf { it != 0.0 } ?: 1.0
            Triple(lo, hi, span)
        }
    }

    if (bounds == null) {
        Text("No data yet", color = labelColor, modifier = modifier.padding(16.dp))
        return
    }
    val (lo, hi, span) = bounds
    val primaryValues = remember(points) { points.map { it.value } }
    val labelStyle = remember(labelColor) { TextStyle(fontSize = 10.sp, color = labelColor) }
    val yLayouts = remember(lo, hi, labelStyle, yFormat, textMeasurer) {
        List(4) { g ->
            val gv = hi - (hi - lo) * (g / 3f)
            textMeasurer.measure(yFormat(gv), labelStyle)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(heightDp.dp)) {
            Canvas(modifier = Modifier.fillMaxWidth().height(heightDp.dp)) {
                val leftPad = 44f
                val rightPad = 12f
                val topPad = 10f
                val bottomPad = size.height - 26f
                val plotW = size.width - leftPad - rightPad
                val plotH = bottomPad - topPad
                val n = points.size
                fun x(i: Int): Float = if (n <= 1) leftPad + plotW / 2 else leftPad + plotW * i / (n - 1)
                fun y(v: Double): Float = topPad + plotH * (1f - ((v - lo) / span).toFloat())

                for (g in 0..3) {
                    val gy = topPad + plotH * (g / 3f)
                    drawLine(gridColor, Offset(leftPad, gy), Offset(leftPad + plotW, gy), strokeWidth = 1f)
                    val layout = yLayouts[g]
                    drawText(layout, topLeft = Offset(leftPad - layout.size.width - 6f, gy - layout.size.height / 2f))
                }
                if (lo < 0 && hi > 0) {
                    val zy = y(0.0)
                    drawLine(labelColor.copy(alpha = 0.6f), Offset(leftPad, zy), Offset(leftPad + plotW, zy), strokeWidth = 1.5f)
                }

                fun drawSeries(values: List<Double?>, color: Color, fill: Boolean) {
                    val path = Path()
                    var started = false
                    var firstIdx = -1
                    var lastIdx = -1
                    for (i in values.indices) {
                        val v = values[i]
                        if (v == null) {
                            started = false
                            continue
                        }
                        if (firstIdx < 0) firstIdx = i
                        lastIdx = i
                        val px = x(i)
                        val py = y(v)
                        if (!started) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                        drawCircle(color, radius = 3f, center = Offset(px, py))
                    }
                    if (fill && firstIdx >= 0 && lastIdx >= 0) {
                        val fillBase = y(if (lo < 0 && hi > 0) 0.0 else lo)
                        val fp = Path()
                        var started2 = false
                        for (i in firstIdx..lastIdx) {
                            val v = values[i]
                            if (v == null) {
                                started2 = false
                                continue
                            }
                            val px = x(i)
                            val py = y(v)
                            if (!started2) {
                                fp.moveTo(px, py)
                                started2 = true
                            } else {
                                fp.lineTo(px, py)
                            }
                        }
                        fp.lineTo(x(lastIdx), fillBase)
                        fp.lineTo(x(firstIdx), fillBase)
                        fp.close()
                        drawPath(fp, color.copy(alpha = 0.18f))
                    }
                    drawPath(path, color, style = Stroke(width = 2.5f))
                }
                drawSeries(primaryValues, primary, fill = true)
                if (secondSeries != null) drawSeries(secondSeries, secondColor, fill = false)
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(start = 44.dp, end = 12.dp)) {
            val mid = points.size / 2
            Text(points.firstOrNull()?.label ?: "", fontSize = 10.sp, color = labelColor, modifier = Modifier.weight(1f))
            if (points.size > 2) Text(points[mid].label, fontSize = 10.sp, color = labelColor, modifier = Modifier.weight(1f))
            Text(points.lastOrNull()?.label ?: "", fontSize = 10.sp, color = labelColor)
        }
    }
}

/** Single-Canvas vertical bars for 0-100 percent series (avoids 90+ nested Box/Canvas nodes). */
@Composable
fun PercentBars(
    bars: List<Pair<String, Int?>>, // label -> percent (null = no data)
    modifier: Modifier = Modifier,
    maxBarsShown: Int = 90
) {
    val shown = remember(bars, maxBarsShown) { if (bars.size <= maxBarsShown) bars else bars.takeLast(maxBarsShown) }
    val good = Color(0xFF10B981)
    val partial = good.copy(alpha = 0.55f)
    val empty = Color.Gray.copy(alpha = 0.15f)
    val zero = Color.Gray.copy(alpha = 0.4f)
    val corner = CornerRadius(2f, 2f)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
            val n = shown.size
            if (n == 0) return@Canvas
            val slotW = size.width / n
            val barW = slotW * 0.75f
            val xOffset = (slotW - barW) / 2f
            val minBarH = 4.dp.toPx()
            val maxExtraH = (size.height - minBarH).coerceAtLeast(0f)
            for (i in 0 until n) {
                val pct = shown[i].second
                val frac = ((pct ?: 0).coerceIn(0, 100)) / 100f
                val barH = minBarH + frac * maxExtraH
                val color = when {
                    pct == null -> empty
                    pct >= 100 -> good
                    pct > 0 -> partial
                    else -> zero
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(i * slotW + xOffset, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = corner
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(shown.firstOrNull()?.first ?: "", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(shown.lastOrNull()?.first ?: "", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
