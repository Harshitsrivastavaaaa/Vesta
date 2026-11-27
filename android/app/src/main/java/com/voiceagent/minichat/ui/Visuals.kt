package com.voiceagent.minichat.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voiceagent.minichat.BotState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One glowing color blob that drifts around inside the orb. */
private class Blob(
    val color: Color,
    val orbitX: Float, val orbitY: Float,   // how far it wanders (fraction of the orb radius)
    val speed: Float, val phase: Float,
    val size: Float,                        // radius as a fraction of the orb radius
)

private val Blobs = listOf(
    Blob(Color(0xFF22E1FF), 0.55f, 0.45f, 0.9f, 0.0f, 0.86f),   // cyan
    Blob(Color(0xFF6A5CFF), 0.50f, 0.60f, 0.7f, 2.1f, 0.96f),   // indigo
    Blob(Color(0xFFFF2D95), 0.60f, 0.50f, 1.1f, 4.0f, 0.82f),   // magenta
    Blob(Color(0xFFBF5AF2), 0.35f, 0.65f, 1.3f, 1.2f, 0.70f),   // violet
    Blob(Color(0xFFFF9F0A), 0.45f, 0.35f, 0.8f, 5.3f, 0.46f),   // warm amber accent
)

/**
 * Vesta's living orb: a glass sphere full of colored light that swirls and mixes.
 *  - idle: slow, calm drift and a gentle breath
 *  - listening: blobs and aura swell with your voice
 *  - thinking: fast swirl, orbiting sparks and arcs
 *  - speaking: rhythmic pulse, as if it were talking
 */
@Composable
fun Orb(state: BotState, size: Dp, modifier: Modifier = Modifier, level: Float = 0f) {
    val speed by animateFloatAsState(
        when (state) {
            BotState.Thinking -> 2.6f
            BotState.Speaking -> 1.7f
            BotState.Listening -> 1.2f
            BotState.Loading, BotState.Error -> 0.25f
            BotState.Idle -> 0.55f
        },
        tween(700), label = "speed",
    )
    val energy by animateFloatAsState(
        when (state) {
            BotState.Thinking -> 1f
            BotState.Speaking -> 0.8f
            BotState.Listening -> 0.5f
            BotState.Error -> 0f
            else -> 0.2f
        },
        tween(600), label = "energy",
    )
    val thinking by animateFloatAsState(if (state == BotState.Thinking) 1f else 0f, tween(450), label = "thinking")
    val speaking by animateFloatAsState(if (state == BotState.Speaking) 1f else 0f, tween(450), label = "speaking")
    val voice by animateFloatAsState(if (state == BotState.Listening) level else 0f, tween(90), label = "voice")

    // A clock that runs faster or slower with the orb's mood, without ever jumping.
    var time by remember { mutableFloatStateOf(0f) }
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) time += (now - last) / 1e9f * currentSpeed
                last = now
            }
        }
    }

    Canvas(modifier.size(size)) {
        val t = time
        val c = center
        val r = this.size.minDimension / 2
        // speaking: a syllable-like double pulse; idle: slow breathing
        val talk = speaking * (0.5f + 0.5f * sin(t * 9f)) * (0.6f + 0.4f * sin(t * 3.3f))
        val pulse = 1f + 0.03f * sin(t * 1.6f) + 0.07f * talk + 0.16f * voice
        val core = r * 0.58f * pulse

        // ---- aura: two colored glows that slide around the sphere ----
        val auraA = Offset(c.x + cos(t * 0.8f) * core * 0.18f, c.y + sin(t * 0.8f) * core * 0.18f)
        val auraB = Offset(c.x - cos(t * 0.6f) * core * 0.2f, c.y - sin(t * 0.7f) * core * 0.2f)
        val auraR = r * (0.9f + 0.1f * energy + 0.1f * voice)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF6A5CFF).copy(alpha = 0.32f + 0.3f * energy), Color.Transparent), auraA, auraR),
            auraR, auraA,
        )
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFF2D95).copy(alpha = 0.14f + 0.22f * energy), Color.Transparent), auraB, auraR * 0.85f),
            auraR * 0.85f, auraB,
        )

        // ---- the sphere: deep base, then light blobs mixed additively inside it ----
        val sphere = Path().apply { addOval(Rect(c, core)) }
        clipPath(sphere) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF2B1B66), Color(0xFF130C38), Color(0xFF070418)), c, core),
                core, c,
            )
            for (b in Blobs) {
                val a = t * b.speed + b.phase
                val p = Offset(
                    c.x + cos(a) * core * b.orbitX,
                    c.y + sin(a * 1.27f + b.phase) * core * b.orbitY,
                )
                val br = core * (b.size + 0.12f * sin(t * 2.2f + b.phase) + 0.3f * voice + 0.12f * talk)
                drawCircle(
                    Brush.radialGradient(listOf(b.color.copy(alpha = 0.95f), b.color.copy(alpha = 0f)), p, br),
                    br, p, blendMode = BlendMode.Plus,
                )
            }
            // a soft band of light that sweeps across, like liquid catching the light
            rotate(t * 25f, c) {
                drawOval(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.16f + 0.1f * energy), Color.Transparent),
                        startY = c.y - core * 0.25f, endY = c.y + core * 0.25f,
                    ),
                    topLeft = Offset(c.x - core * 1.2f, c.y - core * 0.25f),
                    size = Size(core * 2.4f, core * 0.5f),
                    blendMode = BlendMode.Plus,
                )
            }
            // darken the edge so it reads as a ball
            drawCircle(
                Brush.radialGradient(listOf(Color.Transparent, Color(0xFF05030F).copy(alpha = 0.45f)), c, core),
                core, c,
            )
        }

        // ---- glass: soft specular highlight (a round glow stretched sideways, no hard edge) ----
        val hl = Offset(c.x - core * 0.3f, c.y - core * 0.42f)
        withTransform({ scale(1.75f, 1f, pivot = hl) }) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.16f), Color.Transparent),
                    hl, core * 0.3f,
                ),
                core * 0.3f, hl,
            )
        }
        rotate(t * 40f, c) {
            drawCircle(
                Brush.sweepGradient(
                    listOf(
                        Color.White.copy(alpha = 0.75f), Color.Transparent, Color(0xFF22E1FF).copy(alpha = 0.6f),
                        Color.Transparent, Color(0xFFFF2D95).copy(alpha = 0.55f), Color.Transparent, Color.White.copy(alpha = 0.75f),
                    ),
                    c,
                ),
                core, c, style = Stroke(width = (1.2f + 1.2f * energy) * density),
            )
        }

        // ---- thinking: sparks orbiting on tilted paths, plus arcs ----
        if (thinking > 0.01f) {
            for (i in 0 until 6) {
                val a = t * (1.6f + i * 0.15f) + i * (PI.toFloat() / 3f)
                val tilt = 0.45f + 0.1f * i
                val orbitR = core * (1.28f + 0.06f * i)
                val p = Offset(c.x + cos(a) * orbitR, c.y + sin(a) * orbitR * tilt)
                val front = (sin(a) + 1f) / 2f      // brighter when "in front" of the orb
                val sparkR = (1.6f + 1.6f * front) * density
                drawCircle(Color.White.copy(alpha = thinking * (0.35f + 0.6f * front)), sparkR, p)
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFF22E1FF).copy(alpha = 0.5f * thinking * front), Color.Transparent), p, sparkR * 4),
                    sparkR * 4, p,
                )
            }
            val ringR = core * 1.42f
            for (i in 0 until 2) {
                rotate(t * (if (i == 0) 120f else -90f) + i * 180f, c) {
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, Color(0xFFBF5AF2), Color(0xFF22E1FF)), c),
                        startAngle = 0f, sweepAngle = 110f, useCenter = false,
                        topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2),
                        alpha = thinking * 0.85f,
                        style = Stroke(width = 2.2f * density, cap = StrokeCap.Round),
                    )
                }
            }
        }

        // ---- listening: ripples that spread out with your voice ----
        if (voice > 0.01f) {
            for (i in 0 until 3) {
                val phase = ((t * 0.9f + i / 3f) % 1f)
                val rr = core * (1.05f + 0.6f * phase)
                drawCircle(
                    Color(0xFF22E1FF).copy(alpha = (1f - phase) * 0.5f * (0.4f + voice)),
                    rr, c, style = Stroke(width = 2f * density),
                )
            }
        }
    }
}

/**
 * Siri-style glow: flowing colored light around the edges of the screen while Vesta is
 * listening, thinking or speaking. [level] (microphone loudness) makes it swell.
 */
@Composable
fun SiriGlow(visible: Boolean, level: Float, modifier: Modifier = Modifier) {
    val show by animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 450 else 650), label = "glow")
    if (show < 0.01f) return
    val t by rememberInfiniteTransition(label = "siri").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "t",
    )
    val lv by animateFloatAsState(level, tween(120), label = "lv")
    val colors = listOf(Palette.Cyan, Palette.Indigo, Palette.Violet, Palette.Pink, Color(0xFFFF9F0A), Palette.Cyan)
    Canvas(modifier) {
        val c = center
        val reach = size.maxDimension
        val brush = Brush.linearGradient(
            colors,
            start = Offset(c.x + reach * cos(t), c.y + reach * sin(t)),
            end = Offset(c.x - reach * cos(t), c.y - reach * sin(t)),
        )
        val corner = CornerRadius(36.dp.toPx())
        val base = 1f + 0.8f * lv
        // wide faint strokes + a thin bright one fake a soft blur
        for ((w, a) in listOf(30f to 0.12f, 16f to 0.25f, 7f to 0.55f, 2.5f to 0.95f)) {
            val sw = w.dp.toPx() * base * 0.5f
            drawRoundRect(
                brush, topLeft = Offset(sw / 2, sw / 2),
                size = Size(size.width - sw, size.height - sw),
                cornerRadius = corner, alpha = a * show, style = Stroke(sw),
            )
        }
    }
}

/** Three dots that bounce one after another. */
@Composable
fun TypingDots(modifier: Modifier = Modifier, color: Color = Palette.Lilac) {
    val t by rememberInfiniteTransition(label = "dots").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "t",
    )
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val phase = ((t - i * 0.18f) % 1f + 1f) % 1f
            val lift = if (phase < 0.4f) sin(phase / 0.4f * PI).toFloat() else 0f
            Box(
                Modifier
                    .size(7.dp)
                    .graphicsLayer {
                        translationY = -lift * 6.dp.toPx()
                        alpha = 0.45f + 0.55f * lift
                    }
                    .background(color, CircleShape),
            )
        }
    }
}
