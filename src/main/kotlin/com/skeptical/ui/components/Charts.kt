package com.skeptical.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.ui.theme.SkColors

/** Smooth line chart with gradient fill for live metrics. */
@Composable
fun LineChart(
    data: List<Float>,
    modifier: Modifier = Modifier,
    color: Color,
    fixedMax: Float? = null,
    showGrid: Boolean = true,
    strokeWidth: Dp = 2.dp,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val maxValue = fixedMax ?: (data.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val safeMax = if (maxValue <= 0f) 1f else maxValue
        if (showGrid) {
            val gridColor = SkColors.Border.copy(alpha = 0.55f)
            for (i in 0..3) {
                val y = h * i / 3f
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
        }
        if (data.size < 2) {
            drawLine(color.copy(alpha = 0.25f), Offset(0f, h - 1f), Offset(w, h - 1f), strokeWidth = 2f)
            return@Canvas
        }
        val stepX = w / (data.size - 1).toFloat()
        fun py(v: Float): Float = h - ((v.coerceIn(0f, safeMax) / safeMax) * (h - 4f)) - 2f
        val line = Path()
        val fill = Path()
        line.moveTo(0f, py(data[0]))
        fill.moveTo(0f, h)
        fill.lineTo(0f, py(data[0]))
        for (i in 1 until data.size) {
            val x = i * stepX
            val prevX = (i - 1) * stepX
            val prevY = py(data[i - 1])
            val y = py(data[i])
            val cx = (prevX + x) / 2f
            line.cubicTo(cx, prevY, cx, y, x, y)
            fill.cubicTo(cx, prevY, cx, y, x, y)
        }
        fill.lineTo(w, h)
        fill.close()
        drawPath(fill, brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.0f)), startY = 0f, endY = h))
        drawPath(line, color = color, style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lastX = w
        val lastY = py(data.last())
        drawCircle(color.copy(alpha = 0.25f), radius = 6f * density, center = Offset(lastX, lastY))
        drawCircle(color, radius = 3f * density, center = Offset(lastX, lastY))
    }
}

/** Two-series chart for network download/upload. */
@Composable
fun DualLineChart(
    first: List<Float>,
    second: List<Float>,
    firstColor: Color,
    secondColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        for (i in 0..3) {
            val y = h * i / 3f
            drawLine(SkColors.Border.copy(alpha = 0.55f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        val count = maxOf(first.size, second.size)
        if (count < 2) return@Canvas
        val maxValue = maxOf(first.maxOrNull() ?: 0f, second.maxOrNull() ?: 0f, 1f)
        val stepX = w / (count - 1).toFloat()
        fun drawSeries(data: List<Float>, color: Color) {
            if (data.size < 2) return
            val pad = (count - data.size).toFloat()
            val path = Path()
            data.forEachIndexed { i, v ->
                val x = (i + pad) * stepX
                val y = h - ((v.coerceIn(0f, maxValue) / maxValue) * (h - 4f)) - 2f
                if (i == 0) path.moveTo(x, y) else {
                    val prevX = (i - 1 + pad) * stepX
                    val prevY = h - ((data[i - 1].coerceIn(0f, maxValue) / maxValue) * (h - 4f)) - 2f
                    val cx = (prevX + x) / 2f
                    path.cubicTo(cx, prevY, cx, y, x, y)
                }
            }
            drawPath(path, color = color, style = Stroke(width = 2f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawSeries(first, firstColor)
        drawSeries(second, secondColor)
    }
}

/** Circular health score gauge. */
@Composable
fun HealthRing(score: Int, modifier: Modifier = Modifier, size: Dp = 132.dp, color: Color, track: Color = SkColors.SurfaceHover) {
    val clamped = score.coerceIn(0, 100)
    val animated by animateFloatAsState(clamped / 100f, animationSpec = tween(700), label = "healthRing")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(track, startAngle = 135f, sweepAngle = 270f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round))
            drawArc(
                brush = Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.85f))),
                startAngle = 135f,
                sweepAngle = 270f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clamped.toString(), color = SkColors.TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            Text("/ 100", color = SkColors.TextMuted, fontSize = 10.5.sp)
        }
    }
}

/** Small rounded progress ring for compact stat usage. */
@Composable
fun MiniRing(progress: Float, modifier: Modifier = Modifier, color: Color, size: Dp = 54.dp, label: String = "") {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), animationSpec = tween(420), label = "miniRing")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(SkColors.SurfaceHover, startAngle = -90f, sweepAngle = 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round))
            drawArc(color, startAngle = -90f, sweepAngle = 360f * animated, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        if (label.isNotBlank()) Text(label, color = SkColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Vertical bar mini chart. */
@Composable
fun BarMiniChart(values: List<Float>, modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier.clip(RoundedCornerShape(6.dp)).background(SkColors.SurfaceHigh)) {
        if (values.isEmpty()) return@Canvas
        val maxValue = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val gap = 3.dp.toPx()
        val barWidth = (size.width - gap * (values.size - 1)) / values.size
        values.takeLast(24).forEachIndexed { i, v ->
            val barH = (v.coerceIn(0f, maxValue) / maxValue) * (size.height - 4f)
            drawRoundRect(
                color = color.copy(alpha = 0.35f + 0.65f * (i + 1) / values.size),
                topLeft = Offset(i * (barWidth + gap), size.height - barH),
                size = Size(barWidth, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
        }
    }
}
