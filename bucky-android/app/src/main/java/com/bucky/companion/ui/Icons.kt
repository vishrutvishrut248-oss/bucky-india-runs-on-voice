package com.bucky.companion.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The few pictures the app needs, drawn from shapes (the app carries no icon font: it would be larger than the whole of the rest of the interface). */
enum class Glyph { Friend, People, Gear, Pulse, Mic, Stop, Search, Reel, Warning, Check, Keyboard, Bolt }

@Composable
fun Icon(glyph: Glyph, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { draw(glyph, color) }
}

private fun DrawScope.stroke(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

fun DrawScope.draw(glyph: Glyph, color: Color) {
    val s = size.minDimension
    val w = s * 0.09f
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    when (glyph) {
        Glyph.Mic -> {
            drawRoundRect(color, p(0.36f, 0.08f), Size(0.28f * s, 0.46f * s), CornerRadius(0.14f * s))
            drawArc(color, 0f, 180f, false, p(0.22f, 0.26f), Size(0.56f * s, 0.46f * s), style = stroke(w))
            drawLine(color, p(0.5f, 0.72f), p(0.5f, 0.9f), w, StrokeCap.Round)
            drawLine(color, p(0.36f, 0.92f), p(0.64f, 0.92f), w, StrokeCap.Round)
        }
        Glyph.Stop -> drawRoundRect(color, p(0.22f, 0.22f), Size(0.56f * s, 0.56f * s), CornerRadius(0.1f * s))
        Glyph.People -> {
            drawCircle(color, 0.14f * s, p(0.36f, 0.32f), style = stroke(w))
            drawArc(color, 180f, 180f, false, p(0.08f, 0.56f), Size(0.56f * s, 0.5f * s), style = stroke(w))
            drawCircle(color, 0.11f * s, p(0.68f, 0.36f), style = stroke(w))
            drawArc(color, 200f, 150f, false, p(0.56f, 0.58f), Size(0.4f * s, 0.4f * s), style = stroke(w))
        }
        Glyph.Gear -> {
            val c = p(0.5f, 0.5f)
            for (i in 0 until 8) {
                val a = (i * 45.0) * PI / 180
                drawLine(color, Offset(c.x + (0.3f * s * cos(a)).toFloat(), c.y + (0.3f * s * sin(a)).toFloat()), Offset(c.x + (0.43f * s * cos(a)).toFloat(), c.y + (0.43f * s * sin(a)).toFloat()), w * 1.6f, StrokeCap.Round)
            }
            drawCircle(color, 0.28f * s, c, style = stroke(w))
            drawCircle(color, 0.1f * s, c, style = stroke(w))
        }
        Glyph.Pulse -> {
            val path = Path().apply { moveTo(0.06f * s, 0.55f * s); lineTo(0.28f * s, 0.55f * s); lineTo(0.38f * s, 0.25f * s); lineTo(0.52f * s, 0.82f * s); lineTo(0.64f * s, 0.4f * s); lineTo(0.72f * s, 0.55f * s); lineTo(0.94f * s, 0.55f * s) }
            drawPath(path, color, style = stroke(w))
        }
        Glyph.Friend -> {
            drawCircle(color, 0.38f * s, p(0.5f, 0.5f), style = stroke(w))
            drawCircle(color, 0.05f * s, p(0.38f, 0.44f))
            drawCircle(color, 0.05f * s, p(0.62f, 0.44f))
            drawArc(color, 20f, 140f, false, p(0.32f, 0.38f), Size(0.36f * s, 0.34f * s), style = stroke(w))
        }
        Glyph.Search -> {
            drawCircle(color, 0.26f * s, p(0.43f, 0.43f), style = stroke(w))
            drawLine(color, p(0.62f, 0.62f), p(0.88f, 0.88f), w, StrokeCap.Round)
        }
        Glyph.Reel -> {
            drawRoundRect(color, p(0.24f, 0.08f), Size(0.52f * s, 0.84f * s), CornerRadius(0.1f * s), style = stroke(w))
            val tri = Path().apply { moveTo(0.43f * s, 0.38f * s); lineTo(0.43f * s, 0.62f * s); lineTo(0.6f * s, 0.5f * s); close() }
            drawPath(tri, color)
        }
        Glyph.Warning -> {
            val tri = Path().apply { moveTo(0.5f * s, 0.12f * s); lineTo(0.92f * s, 0.84f * s); lineTo(0.08f * s, 0.84f * s); close() }
            drawPath(tri, color, style = stroke(w))
            drawLine(color, p(0.5f, 0.38f), p(0.5f, 0.6f), w, StrokeCap.Round)
            drawCircle(color, w * 0.7f, p(0.5f, 0.72f))
        }
        Glyph.Check -> {
            val path = Path().apply { moveTo(0.18f * s, 0.54f * s); lineTo(0.42f * s, 0.76f * s); lineTo(0.84f * s, 0.26f * s) }
            drawPath(path, color, style = stroke(w * 1.2f))
        }
        Glyph.Keyboard -> {
            drawRoundRect(color, p(0.06f, 0.24f), Size(0.88f * s, 0.52f * s), CornerRadius(0.08f * s), style = stroke(w))
            for (row in 0..1) for (col in 0..4) drawCircle(color, w * 0.5f, p(0.2f + col * 0.15f, 0.4f + row * 0.18f))
        }
        Glyph.Bolt -> {
            val path = Path().apply { moveTo(0.56f * s, 0.06f * s); lineTo(0.24f * s, 0.56f * s); lineTo(0.48f * s, 0.56f * s); lineTo(0.4f * s, 0.94f * s); lineTo(0.76f * s, 0.4f * s); lineTo(0.52f * s, 0.4f * s); close() }
            drawPath(path, color)
        }
    }
}
