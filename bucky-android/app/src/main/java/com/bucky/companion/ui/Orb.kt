package com.bucky.companion.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bucky.companion.voice.Phase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Amber = Color(0xFFF2B84B)

/**
 * The friend, as it is right now: asleep and breathing (waiting for its name), listening (rings spreading out), thinking (an arc circling the core), looking something up (the same arc, amber),
 * or speaking (a halo of bars that move). It is the one thing on the home screen that is always moving, so a glance says whether the phone is paying attention.
 * `at` fixes the moment of the animation (0..1) for screenshots; otherwise it runs.
 */
@Composable
fun Orb(phase: Phase, searching: Boolean = false, size: Dp = 200.dp, modifier: Modifier = Modifier, at: Float? = null) {
    val running by rememberInfiniteTransition(label = "orb").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val t = at ?: running
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension / 2
        val tau = (2 * PI).toFloat()
        drawCircle(Brush.radialGradient(listOf(Ink.Glow.copy(alpha = if (phase == Phase.Idle) 0.10f else 0.26f), Color.Transparent), center = c, radius = r), r, c)
        var core = r * 0.5f
        when (phase) {
            Phase.Idle -> core = r * (0.47f + 0.025f * sin(tau * t))
            Phase.Listening -> {
                core = r * (0.5f + 0.02f * sin(tau * t * 2))
                for (i in 0 until 3) {
                    val p = (t + i / 3f) % 1f
                    drawCircle(Ink.Glow.copy(alpha = (1 - p) * 0.55f), r * (0.56f + 0.44f * p), c, style = Stroke(width = 3.5f))
                }
            }
            Phase.Thinking -> {
                val col = if (searching) Amber else Ink.Glow
                val sweep = Brush.sweepGradient(listOf(Color.Transparent, col, Color.Transparent), c)
                val rr = r * 0.74f
                drawArc(sweep, 360f * t, 120f, false, Offset(c.x - rr, c.y - rr), androidx.compose.ui.geometry.Size(rr * 2, rr * 2), style = Stroke(width = 8f, cap = StrokeCap.Round))
                val r2 = r * 0.62f
                drawArc(col.copy(alpha = 0.55f), 360f * (1 - t) + 180f, 70f, false, Offset(c.x - r2, c.y - r2), androidx.compose.ui.geometry.Size(r2 * 2, r2 * 2), style = Stroke(width = 5f, cap = StrokeCap.Round))
            }
            Phase.Speaking -> {
                core = r * 0.46f
                val n = 40
                for (k in 0 until n) {
                    val a = tau * k / n
                    val level = abs(sin(tau * (t * 2 + k * 0.173f))) * (0.55f + 0.45f * abs(sin(k * 0.9f + 1f + tau * t)))
                    val inner = r * 0.58f
                    val outer = inner + r * (0.07f + 0.3f * level)
                    drawLine(Ink.Glow.copy(alpha = 0.55f + 0.45f * level), Offset(c.x + inner * cos(a), c.y + inner * sin(a)), Offset(c.x + outer * cos(a), c.y + outer * sin(a)), 7f, StrokeCap.Round)
                }
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFF38C6D2), Ink.Ink, Ink.InkDeep), center = Offset(c.x - core * 0.25f, c.y - core * 0.3f), radius = core * 1.35f), core, c)
        drawCircle(Color.White.copy(alpha = 0.16f), core * 0.5f, Offset(c.x - core * 0.3f, c.y - core * 0.38f))
    }
}
