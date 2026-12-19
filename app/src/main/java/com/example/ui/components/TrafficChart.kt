package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.model.TrafficPoint
import com.example.ui.theme.LocalRahaColors
import kotlin.math.max

@Composable
fun TrafficSparklineChart(
    history: List<TrafficPoint>,
    modifier: Modifier = Modifier
) {
    val rahaColors = LocalRahaColors.current
    val downColor = rahaColors.connected
    val upColor = rahaColors.upload
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Subtle horizontal guide lines
        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val points = if (history.size >= 2) history else listOf(TrafficPoint(0, 0), TrafficPoint(0, 0))
        val maxVal = max(
            10_000L,
            points.maxOf { max(it.downloadBps, it.uploadBps) }
        ).toFloat()

        val stepX = w / (points.size - 1).coerceAtLeast(1)

        fun buildLinePath(selector: (TrafficPoint) -> Long): Path {
            val path = Path()
            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val ratio = (selector(pt).toFloat() / maxVal).coerceIn(0f, 1f)
                val y = h - (ratio * (h - 12.dp.toPx())) - 4.dp.toPx()
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
        }

        val downPath = buildLinePath { it.downloadBps }
        val downFill = Path().apply {
            addPath(downPath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }

        drawPath(
            path = downFill,
            brush = Brush.verticalGradient(
                colors = listOf(downColor.copy(alpha = 0.28f), downColor.copy(alpha = 0.0f))
            )
        )
        drawPath(
            path = downPath,
            color = downColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        val upPath = buildLinePath { it.uploadBps }
        drawPath(
            path = upPath,
            color = upColor,
            style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
