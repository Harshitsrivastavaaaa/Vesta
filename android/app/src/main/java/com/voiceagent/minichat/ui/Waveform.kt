package com.voiceagent.minichat.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Live voice bars: they ripple constantly and jump with the microphone level. */
@Composable
fun Waveform(level: Float, modifier: Modifier = Modifier, bars: Int = 24) {
    val t by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "t",
    )
    val lv by animateFloatAsState(level, tween(110), label = "lv")
    Canvas(modifier) {
        val gap = size.width / bars
        val brush = Brush.horizontalGradient(listOf(Palette.Cyan, Palette.Violet, Palette.Pink))
        for (i in 0 until bars) {
            val wave = (sin(t * 2 + i * 0.55f) + 1f) / 2f
            val envelope = sin(PI * (i + 0.5) / bars).toFloat()   // taller in the middle
            val h = size.height * (0.12f + envelope * (0.18f * wave + 0.7f * lv * (0.6f + 0.4f * wave)))
            val x = gap * (i + 0.5f)
            drawLine(brush, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2),
                strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** Microphone icon. */
fun DrawScope.micIcon(color: androidx.compose.ui.graphics.Color) {
    val w = size.width
    val h = size.height
    val stroke = 2.2.dp.toPx()
    drawRoundRect(
        color, topLeft = Offset(w * 0.34f, h * 0.06f),
        size = androidx.compose.ui.geometry.Size(w * 0.32f, h * 0.56f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.16f),
    )
    drawArc(color, 0f, 180f, false, topLeft = Offset(w * 0.2f, h * 0.22f),
        size = androidx.compose.ui.geometry.Size(w * 0.6f, h * 0.52f), style = Stroke(stroke, cap = StrokeCap.Round))
    drawLine(color, Offset(w / 2, h * 0.74f), Offset(w / 2, h * 0.94f), stroke, StrokeCap.Round)
}

/** Speaker icon, with sound waves when [on], or a cross when muted. */
fun DrawScope.speakerIcon(color: androidx.compose.ui.graphics.Color, on: Boolean) {
    val w = size.width
    val h = size.height
    val stroke = 2.dp.toPx()
    val body = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.08f, h * 0.38f); lineTo(w * 0.28f, h * 0.38f); lineTo(w * 0.52f, h * 0.16f)
        lineTo(w * 0.52f, h * 0.84f); lineTo(w * 0.28f, h * 0.62f); lineTo(w * 0.08f, h * 0.62f); close()
    }
    drawPath(body, color)
    if (on) {
        drawArc(color, -45f, 90f, false, topLeft = Offset(w * 0.42f, h * 0.3f),
            size = androidx.compose.ui.geometry.Size(w * 0.3f, h * 0.4f), style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, -50f, 100f, false, topLeft = Offset(w * 0.4f, h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w * 0.55f, h * 0.72f), style = Stroke(stroke, cap = StrokeCap.Round))
    } else {
        drawLine(color, Offset(w * 0.66f, h * 0.36f), Offset(w * 0.92f, h * 0.64f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.92f, h * 0.36f), Offset(w * 0.66f, h * 0.64f), stroke, StrokeCap.Round)
    }
}
