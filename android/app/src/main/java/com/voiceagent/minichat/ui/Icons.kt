package com.voiceagent.minichat.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

// Small line icons drawn in code, so the app needs no icon library.
// (micIcon and speakerIcon live in Waveform.kt.)

fun DrawScope.ellipsisIcon(color: Color) {
    val r = size.minDimension * 0.11f
    for (i in -1..1) drawCircle(color, r, Offset(center.x + i * size.width * 0.34f, center.y))
}

fun DrawScope.chevronUpIcon(color: Color) {
    val w = size.width
    val h = size.height
    val p = Path().apply { moveTo(w * 0.1f, h * 0.8f); lineTo(w * 0.5f, h * 0.2f); lineTo(w * 0.9f, h * 0.8f) }
    drawPath(p, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.checkIcon(color: Color) {
    val w = size.width
    val h = size.height
    val p = Path().apply { moveTo(w * 0.08f, h * 0.55f); lineTo(w * 0.38f, h * 0.85f); lineTo(w * 0.92f, h * 0.15f) }
    drawPath(p, color, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.chevronRightIcon(color: Color) {
    val w = size.width
    val h = size.height
    val p = Path().apply { moveTo(w * 0.2f, h * 0.1f); lineTo(w * 0.8f, h * 0.5f); lineTo(w * 0.2f, h * 0.9f) }
    drawPath(p, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** iOS "compose" (new message) icon: a square with a pencil. */
fun DrawScope.composeIcon(color: Color) {
    val w = size.width
    val h = size.height
    val s = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val box = Path().apply {
        moveTo(w * 0.5f, h * 0.14f); lineTo(w * 0.24f, h * 0.14f)
        quadraticTo(w * 0.1f, h * 0.14f, w * 0.1f, h * 0.28f); lineTo(w * 0.1f, h * 0.76f)
        quadraticTo(w * 0.1f, h * 0.9f, w * 0.24f, h * 0.9f); lineTo(w * 0.72f, h * 0.9f)
        quadraticTo(w * 0.86f, h * 0.9f, w * 0.86f, h * 0.76f); lineTo(w * 0.86f, h * 0.5f)
    }
    drawPath(box, color, style = s)
    val pencil = Path().apply {
        moveTo(w * 0.78f, h * 0.08f); lineTo(w * 0.92f, h * 0.22f)
        lineTo(w * 0.52f, h * 0.62f); lineTo(w * 0.36f, h * 0.66f); lineTo(w * 0.4f, h * 0.5f); close()
    }
    drawPath(pencil, color, style = s)
}

fun DrawScope.chatBubbleIcon(color: Color) {
    val w = size.width
    val h = size.height
    drawRoundRect(color, topLeft = Offset(0f, h * 0.08f), size = Size(w, h * 0.68f), cornerRadius = CornerRadius(h * 0.3f))
    val tail = Path().apply { moveTo(w * 0.22f, h * 0.7f); lineTo(w * 0.14f, h * 0.95f); lineTo(w * 0.45f, h * 0.72f); close() }
    drawPath(tail, color)
}

fun DrawScope.keyboardIcon(color: Color) {
    val w = size.width
    val h = size.height
    val s = 1.6.dp.toPx()
    drawRoundRect(color, topLeft = Offset(s / 2, h * 0.2f), size = Size(w - s, h * 0.6f),
        cornerRadius = CornerRadius(h * 0.1f), style = Stroke(s))
    for (row in 0..1) for (col in 0..4) {
        drawCircle(color, s * 0.55f, Offset(w * (0.18f + col * 0.16f), h * (0.38f + row * 0.13f)))
    }
    drawLine(color, Offset(w * 0.3f, h * 0.66f), Offset(w * 0.7f, h * 0.66f), s, StrokeCap.Round)
}

fun DrawScope.sparkleIcon(color: Color) {
    val w = size.width
    val h = size.height
    val p = Path().apply {
        moveTo(w * 0.5f, 0f)
        quadraticTo(w * 0.56f, h * 0.44f, w, h * 0.5f)
        quadraticTo(w * 0.56f, h * 0.56f, w * 0.5f, h)
        quadraticTo(w * 0.44f, h * 0.56f, 0f, h * 0.5f)
        quadraticTo(w * 0.44f, h * 0.44f, w * 0.5f, 0f)
        close()
    }
    drawPath(p, color)
}

fun DrawScope.phoneIcon(color: Color) {
    val w = size.width
    val h = size.height
    val s = 1.6.dp.toPx()
    drawRoundRect(color, topLeft = Offset(w * 0.25f, s / 2), size = Size(w * 0.5f, h - s),
        cornerRadius = CornerRadius(w * 0.1f), style = Stroke(s))
    drawLine(color, Offset(w * 0.42f, h * 0.84f), Offset(w * 0.58f, h * 0.84f), s, StrokeCap.Round)
}
