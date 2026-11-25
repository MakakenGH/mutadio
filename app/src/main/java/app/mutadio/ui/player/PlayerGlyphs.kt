package app.mutadio.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Drawn transport glyphs. No Material icon fonts: a triangle/two bars, a
 * five-point star, a clock face and a circular arrow.
 */

@Composable
fun PlayPauseGlyph(
    playing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (playing) {
            val barWidth = size.width * 0.22f
            val barHeight = size.height * 0.68f
            val top = (size.height - barHeight) / 2f
            drawRect(
                color = color,
                topLeft = Offset(size.width * 0.2f, top),
                size = Size(barWidth, barHeight),
            )
            drawRect(
                color = color,
                topLeft = Offset(size.width * 0.58f, top),
                size = Size(barWidth, barHeight),
            )
        } else {
            val path = Path().apply {
                moveTo(size.width * 0.26f, size.height * 0.16f)
                lineTo(size.width * 0.82f, size.height * 0.5f)
                lineTo(size.width * 0.26f, size.height * 0.84f)
                close()
            }
            drawPath(path, color)
        }
    }
}

@Composable
fun StarGlyph(
    filled: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val path = starPath(size)
        if (filled) {
            drawPath(path, color)
        } else {
            drawPath(path, color, style = Stroke(width = 1.5.dp.toPx()))
        }
    }
}

@Composable
fun TimerGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val radius = size.minDimension / 2f - stroke
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color, radius = radius, center = center, style = Stroke(width = stroke))
        drawLine(
            color = color,
            start = center,
            end = Offset(center.x, center.y - radius * 0.55f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = center,
            end = Offset(center.x + radius * 0.38f, center.y + radius * 0.16f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun SpinGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = 1.6.dp.toPx()
        val inset = stroke * 1.8f
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)
        val startAngle = 35f
        val sweep = 285f
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = arcSize.width / 2f
        val endRadians = (startAngle + sweep) * PI / 180.0
        val tip = Offset(
            x = center.x + cos(endRadians).toFloat() * radius,
            y = center.y + sin(endRadians).toFloat() * radius,
        )
        val head = 4.dp.toPx()
        drawLine(
            color = color,
            start = tip,
            end = Offset(tip.x - head, tip.y - head * 0.1f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = tip,
            end = Offset(tip.x - head * 0.25f, tip.y - head * 0.85f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

private fun starPath(size: Size): Path {
    val center = Offset(size.width / 2f, size.height / 2f)
    val outer = size.minDimension / 2f
    val inner = outer * 0.45f
    return Path().apply {
        for (index in 0 until 10) {
            val angle = -PI / 2.0 + index * PI / 5.0
            val radius = if (index % 2 == 0) outer else inner
            val x = center.x + cos(angle).toFloat() * radius
            val y = center.y + sin(angle).toFloat() * radius
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
