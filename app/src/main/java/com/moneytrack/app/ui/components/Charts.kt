package com.moneytrack.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class Slice(val color: Color, val value: Double)

@Composable
fun DonutChart(
    slices: List<Slice>,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    thickness: Dp = 26.dp,
    center: @Composable () -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val total = slices.sumOf { it.value }.takeIf { it > 0 } ?: 1.0
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = thickness.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            var start = -90f
            val gap = if (slices.size > 1) 1.5f else 0f
            slices.forEach { s ->
                val sweep = (s.value / total * 360f).toFloat()
                if (sweep > gap) {
                    drawArc(s.color, start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                }
                start += sweep
            }
        }
        center()
    }
}

data class BarGroup(val label: String, val a: Double, val b: Double)

/** Grouped bar chart: a = income (colorA), b = expense (colorB). */
@Composable
fun GroupedBarChart(
    groups: List<BarGroup>,
    colorA: Color,
    colorB: Color,
    modifier: Modifier = Modifier,
    highlightLast: Boolean = true,
) {
    val max = groups.maxOfOrNull { maxOf(it.a, it.b) }?.takeIf { it > 0 } ?: 1.0
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = groups.size.coerceAtLeast(1)
            val slot = size.width / n
            val barW = (slot * 0.28f).coerceAtMost(18.dp.toPx())
            val r = CornerRadius(barW / 3, barW / 3)
            groups.forEachIndexed { i, g ->
                val cx = slot * i + slot / 2
                val ha = (g.a / max * size.height).toFloat()
                val hb = (g.b / max * size.height).toFloat()
                val alpha = if (!highlightLast || i == groups.lastIndex) 1f else 0.55f
                drawRoundRect(colorA.copy(alpha = alpha), Offset(cx - barW - 2f, size.height - ha), Size(barW, ha), r)
                drawRoundRect(colorB.copy(alpha = alpha), Offset(cx + 2f, size.height - hb), Size(barW, hb), r)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceAround) {
            groups.forEachIndexed { i, g ->
                Text(
                    g.label,
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    fontWeight = if (i == groups.lastIndex) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
