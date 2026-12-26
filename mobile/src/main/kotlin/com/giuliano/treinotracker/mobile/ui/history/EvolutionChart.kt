package com.giuliano.treinotracker.mobile.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.giuliano.treinotracker.mobile.ui.Formatters
import com.giuliano.treinotracker.mobile.ui.theme.Ambar
import kotlin.math.max
import kotlin.math.roundToInt

private const val GRID_STEPS = 4
private const val MAX_DATE_LABELS = 4

/** Faixa do eixo Y, com folga. Nunca é vazia, mesmo com todos os valores iguais, nem negativa. */
fun chartRange(values: List<Double>): ClosedFloatingPointRange<Double> {
    val min = values.minOrNull() ?: 0.0
    val max = values.maxOrNull() ?: 0.0
    val padding = if (max > min) (max - min) * 0.15 else maxOf(max * 0.1, 1.0)
    return maxOf(min - padding, 0.0)..max + padding
}

/** Índices das datas rotuladas no eixo X, sempre com a primeira e a última. */
fun dateLabelIndices(count: Int, maxLabels: Int = MAX_DATE_LABELS): List<Int> = when {
    count <= 0 -> emptyList()
    count <= maxLabels -> (0 until count).toList()
    else -> (0 until maxLabels).map { (it * (count - 1f) / (maxLabels - 1)).roundToInt() }
}

/** Gráfico de linha dos [points], em ordem cronológica, com o recorde em âmbar. */
@Composable
fun EvolutionChart(
    points: List<ChartPoint>,
    recordIndex: Int?,
    description: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val textStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .semantics { contentDescription = description },
    ) {
        if (points.size < 2) return@Canvas
        val range = chartRange(points.map { it.value })
        val span = range.endInclusive - range.start
        val yLabels = (0..GRID_STEPS).map { step ->
            val value = range.start + span * step / GRID_STEPS
            measurer.measure(Formatters.number((value * 10).roundToInt() / 10.0), textStyle)
        }
        val xLabels = dateLabelIndices(points.size).associateWith {
            measurer.measure(Formatters.shortDate(points[it].epochMs), textStyle)
        }

        val gap = 6.dp.toPx()
        val left = yLabels.maxOf { it.size.width } + gap
        val labelHeight = yLabels.first().size.height.toFloat()
        val top = labelHeight / 2 + 6.dp.toPx()
        val bottom = size.height - labelHeight - gap
        val right = size.width - 8.dp.toPx()
        // Recuo para os pontos das pontas não encostarem no eixo.
        val plotLeft = left + 8.dp.toPx()

        fun x(index: Int) = plotLeft + (right - plotLeft) * index / points.lastIndex
        fun y(value: Double) = bottom - ((value - range.start) / span).toFloat() * (bottom - top)

        yLabels.forEachIndexed { step, label ->
            val lineY = bottom - (bottom - top) * step / GRID_STEPS
            drawLine(gridColor, Offset(left, lineY), Offset(size.width, lineY), 1.dp.toPx())
            drawText(label, topLeft = Offset(0f, lineY - label.size.height / 2))
        }

        var nextFree = 0f
        xLabels.forEach { (index, label) ->
            val start = (x(index) - label.size.width / 2)
                .coerceIn(left, max(left, size.width - label.size.width))
            if (start >= nextFree) {
                drawText(label, topLeft = Offset(start, bottom + gap))
                nextFree = start + label.size.width + gap
            }
        }

        val path = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) {
                path.moveTo(x(index), y(point.value))
            } else {
                path.lineTo(x(index), y(point.value))
            }
        }
        drawPath(
            path,
            lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Com muitos treinos, pontos menores para não virarem um borrão.
        val radius = if (points.size > 30) 2.dp.toPx() else 4.dp.toPx()
        points.forEachIndexed { index, point ->
            val center = Offset(x(index), y(point.value))
            if (index == recordIndex) {
                drawCircle(Ambar.copy(alpha = 0.3f), 10.dp.toPx(), center)
                drawCircle(Ambar, 5.dp.toPx(), center)
            } else {
                drawCircle(lineColor, radius, center)
            }
        }
    }
}
