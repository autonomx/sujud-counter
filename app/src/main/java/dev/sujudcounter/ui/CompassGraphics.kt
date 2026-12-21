package dev.sujudcounter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Arrow pointing to the Qibla relative to the top of the phone; grey and still when unknown. */
@Composable
fun QiblaArrow(rotation: Float?, modifier: Modifier, color: Color = Palette.Text) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = min(size.width, size.height) / 2
        rotate(rotation ?: 0f, c) {
            val p = Path().apply {
                moveTo(c.x, c.y - r)
                lineTo(c.x + r * 0.62f, c.y + r * 0.75f)
                lineTo(c.x, c.y + r * 0.35f)
                lineTo(c.x - r * 0.62f, c.y + r * 0.75f)
                close()
            }
            drawPath(p, if (rotation == null) Palette.TextDim.copy(alpha = 0.4f) else color)
        }
    }
}

/**
 * Compass rose that rotates so north matches the real world, with the Kaaba marker at
 * [qiblaBearing] on the ring and a fixed pointer at the top (the phone's heading).
 */
@Composable
fun CompassDial(heading: Float, qiblaBearing: Float, aligned: Boolean, modifier: Modifier, labels: List<String>) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = min(size.width, size.height) / 2 * 0.86f
        drawCircle(Palette.Card, r * 1.1f, c)
        rotate(-heading, c) {
            drawCircle(Palette.TextDim.copy(alpha = 0.5f), r, c, style = Stroke(3f))
            for (deg in 0 until 360 step 10) {
                val a = Math.toRadians(deg.toDouble() - 90)
                val inner = if (deg % 90 == 0) r * 0.86f else r * 0.93f
                drawLine(
                    if (deg == 0) Palette.BackFg else Palette.TextDim,
                    Offset(c.x + (inner * cos(a)).toFloat(), c.y + (inner * sin(a)).toFloat()),
                    Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()),
                    strokeWidth = if (deg % 90 == 0) 5f else 2f,
                )
            }
            labels.forEachIndexed { i, label ->
                val a = Math.toRadians(i * 90.0 - 90)
                val layout = measurer.measure(label, TextStyle(color = if (i == 0) Palette.BackFg else Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                val pos = Offset(c.x + (r * 0.72f * cos(a)).toFloat(), c.y + (r * 0.72f * sin(a)).toFloat())
                drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2, pos.y - layout.size.height / 2))
            }
            // Qibla line and Kaaba marker.
            val qa = Math.toRadians(qiblaBearing.toDouble() - 90)
            val qEnd = Offset(c.x + (r * 0.8f * cos(qa)).toFloat(), c.y + (r * 0.8f * sin(qa)).toFloat())
            val qColor = if (aligned) Palette.Good else Palette.Teal
            drawLine(qColor, c, qEnd, strokeWidth = 10f, cap = StrokeCap.Round)
            val k = Offset(c.x + (r * 1.0f * cos(qa)).toFloat(), c.y + (r * 1.0f * sin(qa)).toFloat())
            drawRect(Color(0xFF111111), Offset(k.x - 16, k.y - 16), androidx.compose.ui.geometry.Size(32f, 32f))
            drawRect(Color(0xFFD4AF37), Offset(k.x - 16, k.y - 8), androidx.compose.ui.geometry.Size(32f, 5f))
        }
        drawCircle(qColorCenter(aligned), 12f, c)
        // Fixed heading pointer at the top.
        val p = Path().apply {
            moveTo(c.x, c.y - r * 1.12f)
            lineTo(c.x - 18, c.y - r * 1.12f - 30)
            lineTo(c.x + 18, c.y - r * 1.12f - 30)
            close()
        }
        drawPath(p, if (aligned) Palette.Good else Palette.Text)
    }
}

private fun qColorCenter(aligned: Boolean) = if (aligned) Palette.Good else Palette.Teal

/** Figure-8 motion guide for compass calibration (own drawing). */
@Composable
fun FigureEightGuide(modifier: Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val a = min(size.width / 2.4f, size.height * 1.2f)
        val path = Path()
        for (i in 0..200) {
            val t = i / 200.0 * 2 * Math.PI
            // Lemniscate of Gerono: x = a cos t, y = a sin t cos t
            val x = c.x + (a * cos(t)).toFloat()
            val y = c.y + (a * sin(t) * cos(t)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Palette.Mint, style = Stroke(6f, cap = StrokeCap.Round))
        drawRoundRect(
            Palette.Text, Offset(c.x + a - 14, c.y - 24), androidx.compose.ui.geometry.Size(28f, 48f),
            androidx.compose.ui.geometry.CornerRadius(6f, 6f),
        )
    }
}
