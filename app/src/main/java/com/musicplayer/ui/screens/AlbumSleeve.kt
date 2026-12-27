package com.musicplayer.ui.screens

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.Painter

/** A local, deterministic sleeve for albums without readable artwork. No bitmap or file is created. */
private data class Ink(val sky: Color, val horizon: Color, val light: Color, val shadow: Color)

private val inks = listOf(
    Ink(Color(0xFF153834), Color(0xFF44C7AF), Color(0xFFD8FAB9), Color(0xFF081E25)),
    Ink(Color(0xFFAE382E), Color(0xFFFFA356), Color(0xFFFFE6A7), Color(0xFF481931)),
    Ink(Color(0xFF201D49), Color(0xFF9068E8), Color(0xFFF9A8DD), Color(0xFF130F2C)),
    Ink(Color(0xFF123982), Color(0xFF74CBF1), Color(0xFFDEFFF6), Color(0xFF101D49)),
    Ink(Color(0xFF4F244D), Color(0xFFF26F99), Color(0xFFFFDC9B), Color(0xFF25172F)),
    Ink(Color(0xFF4D356E), Color(0xFFF08065), Color(0xFFFFE19C), Color(0xFF241937)),
)

private fun inkFor(title: String) = inks[(title.hashCode() ushr 8) % inks.size]

internal fun LibraryAlbum.sleeveTint() = inkFor(title).horizon

internal class AlbumSleeve(title: String) : Painter() {
    private val seed = title.hashCode()
    private val ink = inkFor(title)
    private val motif = (seed ushr 17) % 4
    private val shift = (seed and 63) - 31f
    override val intrinsicSize = Size(256f, 256f)

    override fun DrawScope.onDraw() {
        scale(size.width / 256f, size.height / 256f, Offset.Zero) {
            drawRect(Brush.verticalGradient(0f to ink.sky, .66f to ink.horizon, 1f to ink.shadow,
                endY = 256f), size = intrinsicSize)
            when (motif) {
                0 -> record()
                1 -> horizon()
                2 -> arches()
                else -> waves()
            }
        }
    }

    private fun DrawScope.record() {
        val center = Offset(124f + shift, 156f)
        drawCircle(Brush.sweepGradient(listOf(ink.shadow, ink.sky, ink.horizon, ink.shadow,
            ink.shadow, ink.sky, ink.horizon, ink.shadow), center), 128f, center)
        for (i in 0..23) drawCircle(ink.shadow.copy(alpha = .46f), 55f + i * 3f, center, style = Stroke(1f))
        drawCircle(ink.light, 49f, center)
        drawCircle(ink.shadow.copy(alpha = .38f), 40f, center, style = Stroke(1f))
        drawCircle(ink.shadow, 6f, center)
    }

    private fun DrawScope.horizon() {
        val sun = Offset(128f + shift * 1.7f, 105f)
        drawCircle(Brush.radialGradient(listOf(ink.light.copy(.72f), ink.light.copy(0f)), sun, 123f), 123f, sun)
        drawCircle(ink.light, 53f, sun)
        repeat(5) { i ->
            val y = 124f + i * 22f
            val h = if (i % 2 == 0) 38f else -44f
            val ridge = Path().apply {
                moveTo(0f, y - h)
                cubicTo(90f, y + h, 165f + shift, y - h, 256f, y + h * .6f)
                lineTo(256f, 256f); lineTo(0f, 256f); close()
            }
            drawPath(ridge, lerp(ink.horizon, ink.shadow, .35f + .16f * i))
        }
    }

    private fun DrawScope.arches() {
        repeat(10) { i ->
            val x = -56f + i * 32f
            val y = 24f + (i - 4.5f) * (i - 4.5f) * 5 + shift * .42f
            drawRoundRect(Brush.verticalGradient(listOf(ink.light, ink.horizon, ink.shadow),
                startY = y, endY = y + 212f), Offset(x, y), Size(108f, 320f), CornerRadius(54f))
        }
    }

    private fun DrawScope.waves() {
        val focus = Offset(62f + shift, 98f)
        drawCircle(ink.light.copy(.92f), 31f, focus)
        repeat(28) { i ->
            val y = 126f + i * 5f
            val wave = Path().apply {
                moveTo(0f, y - 16f)
                cubicTo(86f, y + 146f - i * 3f, 174f, y - 178f + i * 6f, 256f, y - 33f)
            }
            drawPath(wave, lerp(ink.light, ink.shadow, i / 27f), style = Stroke(2.6f))
        }
    }
}
