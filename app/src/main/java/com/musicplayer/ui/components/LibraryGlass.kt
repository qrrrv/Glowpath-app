package com.musicplayer.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.liquiddroid.portable.GlassSample
import dev.liquiddroid.portable.RuneBackdrop

/** Only the page is refracted. Text, the cursor and control glyphs stay on the front surface. */
@Composable
internal fun Modifier.libraryGlass(
    backdrop: RuneBackdrop,
    tint: Color,
    prominent: Boolean = false,
    focused: Boolean = false,
    corner: Dp? = null,
): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    var origin by remember { mutableStateOf<Offset?>(null) }
    val lens = remember {
        try {
            RuntimeShader(LibraryLens)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    return onGloballyPositioned { origin = it.positionInWindow() }.drawWithCache {
        val dark = surface.luminance() < .5f
        val half = size.minDimension * .5f
        val radius = CornerRadius(corner?.toPx()?.coerceIn(0f, half) ?: half)
        val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), radius)) }
        val grid = GlassSample(size.width, size.height, 5.dp.toPx())
        val page = obtainGraphicsLayer().apply {
            clip = true
            if (lens != null) {
                lens.setFloatUniform("extent", size.width / grid.step, size.height / grid.step)
                lens.setFloatUniform("pad", grid.pad.toFloat())
                lens.setFloatUniform("corner", radius.x / grid.step)
                lens.setFloatUniform("unitPx", density / grid.step)
                renderEffect = RenderEffect.createChainEffect(
                    RenderEffect.createRuntimeShaderEffect(lens, "scene"),
                    RenderEffect.createBlurEffect(grid.blur, grid.blur, Shader.TileMode.CLAMP)
                ).asComposeRenderEffect()
            }
        }
        // Keep a consistent contrast floor even as white album covers pass behind the field.
        val base = if (prominent) accent else surface
        val coating = when {
            prominent -> .88f
            focused -> .86f
            corner != null -> .80f
            dark -> .66f
            else -> .73f
        }
        val gleam = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) .13f else .52f),
            .50f to Color.White.copy(alpha = if (dark) .03f else .18f),
            1f to Color.Black.copy(alpha = if (dark) .04f else .06f)
        )
        val light = Brush.radialGradient(
            listOf(tint.copy(alpha = if (prominent) .04f else .16f), Color.Transparent),
            center = Offset(size.height * .45f, 0f), radius = size.height * 2.45f,
        )
        val edge = Brush.linearGradient(
            0f to Color.White.copy(alpha = .80f),
            .22f to Color.White.copy(alpha = .22f),
            .58f to (if (dark) Color.White else Color.Black).copy(alpha = .10f),
            1f to Color.White.copy(alpha = .58f),
        )
        val stroke = Stroke(.85.dp.toPx())
        val focusStroke = Stroke(1.7.dp.toPx())
        onDrawBehind {
            val source = backdrop.layer
            val start = backdrop.origin
            val target = origin
            val hardware = drawContext.canvas.nativeCanvas.isHardwareAccelerated
            clipPath(shape) {
                if (source != null && start != null && target != null && lens != null &&
                    !backdrop.recording && hardware
                ) {
                    val offset = start - target
                    grid.recordAt(offset) {
                        val point = grid.sourcePosition(offset)
                        page.record(this, layoutDirection, grid.size) {
                            drawRect(surface)
                            translate(point.x, point.y) {
                                scale(1f / grid.step, pivot = Offset.Zero) { drawLayer(source) }
                            }
                        }
                    }
                    scale(grid.step, pivot = Offset.Zero) {
                        translate(-grid.pad.toFloat(), -grid.pad.toFloat()) { drawLayer(page) }
                    }
                    drawRect(base.copy(alpha = coating))
                } else {
                    grid.invalidate()
                    drawRect(lerp(surface, base, coating))
                }
                drawRect(gleam)
                drawRect(light)
            }
            if (focused) drawRoundRect(accent, cornerRadius = radius, style = focusStroke)
            else drawRoundRect(edge, cornerRadius = radius, style = stroke)
        }
    }
}

// Compress the page into the rim of a capsule. Split the rays only near the bevel.
private const val LibraryLens = """
uniform shader scene;
uniform float2 extent;
uniform float pad;
uniform float unitPx;
uniform float corner;

half4 main(float2 p) {
    float2 s = extent * 0.5;
    float2 v = p - pad - s;
    float r = min(corner, min(s.x, s.y));
    v -= clamp(v, r - s, s - r);
    float len = length(v);
    float2 normal = v / max(len, 0.001);
    float t = clamp((r - len) / (unitPx * 13.0), 0.0, 1.0);
    float power = 1.0 - sqrt(t * (2.0 - t));
    float2 delta = unitPx * normal * power;
    float2 q = p - delta * 17.0;
    half3 rgb = scene.eval(q).rgb;
    if (power > 0.01) {
        rgb.r = scene.eval(q + delta * 2.8).r;
        rgb.b = scene.eval(q - delta * 2.8).b;
        rgb = mix(rgb, scene.eval(p + delta * 5.0).rgb, half(0.26 * power));
    }
    float lum = dot(float3(rgb), float3(0.2126, 0.7152, 0.0722));
    return half4(clamp(lum + (float3(rgb) - lum) * 1.55, 0.0, 1.0), 1.0);
}
"""
