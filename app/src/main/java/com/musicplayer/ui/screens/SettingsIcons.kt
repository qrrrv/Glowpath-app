package com.musicplayer.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Original 24-unit symbols. Keep the same colour and silhouette in search and in the full list.
private enum class Tile(val top: Color, val bottom: Color) {
    Mint(Color(0xFF08A78D), Color(0xFF007967)),
    Sky(Color(0xFF258FF0), Color(0xFF215BE2)),
    Lilac(Color(0xFF9974F5), Color(0xFF6841D6)),
    Tangerine(Color(0xFFEF8427), Color(0xFFCB491F)),
    Pink(Color(0xFFED608E), Color(0xFFCB296E)),
    Aqua(Color(0xFF129ECC), Color(0xFF096AA7)),
    Iris(Color(0xFF787EF6), Color(0xFF4F48CF)),
    Red(Color(0xFFEB5E59), Color(0xFFC52B40)),
}

private class Symbol(val tile: Tile, val line: String, val solid: String = "")

private fun symbol(key: SettingKey): Symbol = when (key) {
    SettingsPage.Appearance -> Symbol(Tile.Mint,
        "M12 2.5 C6.6 2.5 2.5 6.7 2.5 12 C2.5 17.4 6.9 21.5 12 21.5 " +
            "C14.3 21.5 15.1 19.8 13.8 18 C12.3 15.9 13.8 14.3 16 14.3 H17.7 " +
            "C20.3 14.3 21.6 12.8 21.5 10.4 C21.2 5.9 17 2.5 12 2.5 Z",
        "M5.2 12 a1.45 1.45 0 1 0 2.9 0 a1.45 1.45 0 1 0 -2.9 0 " +
            "M8.2 7.6 a1.45 1.45 0 1 0 2.9 0 a1.45 1.45 0 1 0 -2.9 0 " +
            "M14.4 7.9 a1.45 1.45 0 1 0 2.9 0 a1.45 1.45 0 1 0 -2.9 0")
    SettingsPage.Typography -> Symbol(Tile.Lilac,
        "M2 19 L7.8 5 H9 L14.7 19 M4 14.2 H12.6 M19 5 V19 M16.7 7.4 L19 5 L21.3 7.4 M16.7 16.6 L19 19 L21.3 16.6")
    SettingsPage.Font -> Symbol(Tile.Sky,
        "M3 21 L5.3 9.6 L14.2 6.3 L17.7 9.8 L14.4 18.7 Z M3 21 L9.5 14.5 " +
            "M13.5 5.6 L16.4 2.7 Q17.1 2 17.9 2.8 L21.2 6.1 Q22 6.9 21.3 7.6 L18.4 10.5 Z",
        "M8.8 13.3 a1.9 1.9 0 1 0 3.8 0 a1.9 1.9 0 1 0 -3.8 0")
    SettingsPage.Header -> Symbol(Tile.Tangerine,
        "M6 4 H18 Q21.3 4 21.3 7.3 V16.7 Q21.3 20 18 20 H6 Q2.7 20 2.7 16.7 V7.3 Q2.7 4 6 4 Z " +
            "M3 10.8 H21 M6.2 7.4 H9 M17.6 7.4 H17.7")
    SettingsPage.Animations -> Symbol(Tile.Pink,
        "M15.5 2.8 Q16.4 9.4 22 10.4 Q16.4 11.6 15.5 18.2 Q14.4 11.6 8.8 10.4 Q14.4 9.4 15.5 2.8 Z " +
            "M3 13.8 L5.9 10.9 M3.1 20.7 L10 13.8 M10.3 20.3 L12.2 18.4")
    SettingsPage.Transitions -> Symbol(Tile.Aqua,
        "M2.5 5.5 H5.4 C12.8 5.5 11.2 18.5 18.6 18.5 H21.5 M2.5 18.5 H5.4 " +
            "C8.1 18.5 9.4 16.6 10.2 15 M13.8 9 C15.1 6.5 16.4 5.5 18.6 5.5 H21.5")
    SettingsPage.Equalizer -> Symbol(Tile.Mint,
        "M5 3 V9 M5 13.4 V21 M12 3 V13 M12 17.4 V21 M19 3 V6 M19 10.4 V21 " +
            "M2.8 11.2 a2.2 2.2 0 1 0 4.4 0 a2.2 2.2 0 1 0 -4.4 0 " +
            "M9.8 15.2 a2.2 2.2 0 1 0 4.4 0 a2.2 2.2 0 1 0 -4.4 0 " +
            "M16.8 8.2 a2.2 2.2 0 1 0 4.4 0 a2.2 2.2 0 1 0 -4.4 0")
    SettingsPage.Sleep -> Symbol(Tile.Iris,
        "M10 3 Q7.6 8.7 12.1 12.9 Q16 16.6 21 14.2 C19.8 19.5 14.4 22.8 9 20.9 " +
            "C0.7 18 0.7 6.3 10 3 Z M17.3 3.4 V9 M14.5 6.2 H20.1")
    SettingSwitch.Shuffle -> Symbol(Tile.Sky,
        "M2.6 6.2 H5.3 Q7.7 6.2 9.4 9 M2.6 17.8 H5.3 C11.5 17.8 11.9 6.2 18 6.2 H21 " +
            "M13.9 15.2 Q15.5 17.8 18.1 17.8 H21 M18.1 3.2 L21.1 6.2 L18.1 9.2 M18.1 14.8 L21.1 17.8 L18.1 20.8")
    SettingSwitch.Wave -> Symbol(Tile.Lilac,
        "M2.5 10 V14 M6.3 6 V18 M10.1 3 V21 M13.9 8 V16 M17.7 5.5 V18.5 M21.5 10 V14")
    SettingSwitch.Buttons -> Symbol(Tile.Pink,
        "M2.8 12 a9.2 9.2 0 1 0 18.4 0 a9.2 9.2 0 1 0 -18.4 0",
        "M10 7.8 Q9.3 7.4 9.3 8.5 V15.5 Q9.3 16.6 10.3 16 L16 12.7 Q17 12 16 11.3 Z")
    SettingSwitch.Queue -> Symbol(Tile.Tangerine,
        "M3 5.5 H12 M3 10.7 H12 M3 16 H8 M16.7 17.6 V4.2 L21.3 5.5",
        "M10.3 18.3 C10.3 14.6 17.6 13.9 17.6 16.3 V17.6 C17.6 21.5 10.3 22 10.3 18.3 Z")
    SettingsPage.Sort -> Symbol(Tile.Aqua,
        "M2.8 5 H12.2 M2.8 11 H10 M2.8 17 H7.3 M17.5 4 V20 M13.6 16.1 L17.5 20 L21.4 16.1")
    SettingsPage.Stats -> Symbol(Tile.Mint,
        "M3 20.3 H21 M5 16.4 V11 M12 16.4 V3.7 M19 16.4 V7")
    SettingsPage.About -> Symbol(Tile.Sky,
        "M2.7 12 a9.3 9.3 0 1 0 18.6 0 a9.3 9.3 0 1 0 -18.6 0 M10.7 11 H12 V16.7 M10.6 16.7 H13.6",
        "M10.6 7.5 a1.35 1.35 0 1 0 2.7 0 a1.35 1.35 0 1 0 -2.7 0")
    ResetFont -> Symbol(Tile.Red,
        "M3 4 V10 H9 M3 10 C5.5 2 15 1 19.4 7 C24.4 13.8 17.8 23.3 10 20.5 Q6.9 19.8 4.7 16.9")
}

@Composable
internal fun SettingIcon(key: SettingKey) {
    Spacer(Modifier.size(38.dp).drawWithCache {
        val symbol = symbol(key)
        val lines = PathParser().parsePathString(symbol.line).toPath()
        val fill = symbol.solid.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() }
        val tile = Brush.verticalGradient(listOf(symbol.tile.top, symbol.tile.bottom))
        val rim = Brush.verticalGradient(listOf(Color.White.copy(.28f), Color.White.copy(.03f)))
        val radius = CornerRadius(12.dp.toPx())
        val outline = Stroke(.75.dp.toPx())
        val pen = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val inset = (size.width - 24.dp.toPx()) * .5f
        val unit = 1.dp.toPx()
        onDrawBehind {
            drawRoundRect(tile, cornerRadius = radius)
            drawRoundRect(rim, cornerRadius = radius, style = outline)
            translate(inset, inset) {
                scale(unit, pivot = Offset.Zero) {
                    drawPath(lines, Color.White, style = pen)
                    fill?.let { drawPath(it, Color.White) }
                }
            }
        }
    })
}
