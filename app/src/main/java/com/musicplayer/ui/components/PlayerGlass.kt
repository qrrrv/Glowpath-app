package com.musicplayer.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.liquiddroid.portable.RuneBackdrop
import kotlin.math.roundToInt

// Motion and the shared glass surface are adapted from Rahkeen/MaterialGlass
// (MIT, see assets/third_party/materialglass/LICENSE.txt). Keep geometry in dp
// so Compose content and the single API 33 shader use the same coordinates.
internal data class PlayerLens(val x: Float, val width: Float, val height: Float, val corner: Float)

internal data class PlayerLenses(
    val play: PlayerLens,
    val replay: PlayerLens,
    val forward: PlayerLens,
    val merge: Float,
    val color: Color,
    val sideColor: Color,
)

@Composable
internal fun Modifier.playerGlass(backdrop: RuneBackdrop, lenses: () -> PlayerLenses): Modifier {
    var origin by remember { mutableStateOf<Offset?>(null) }
    val current by rememberUpdatedState(lenses)
    val shader = remember {
        try {
            RuntimeShader(PlayerShader)
        } catch (e: IllegalArgumentException) {
            Log.w("Glowpath", "Player shader unavailable", e)
            null
        }
    }
    return onGloballyPositioned { origin = it.positionInWindow() }.drawWithCache {
        val pad = 12.dp.roundToPx()
        val bounds = IntSize(size.width.roundToInt() + pad * 2, size.height.roundToInt() + pad * 2)
        val layer = obtainGraphicsLayer().apply { clip = true }
        val sheen = Brush.linearGradient(listOf(Color.White.copy(.66f), Color.White.copy(.06f),
            Color.White.copy(.40f)))
        val edge = Stroke(1.dp.toPx())
        var lastOffset = Offset.Unspecified
        var lastFrame: PlayerLenses? = null
        onDrawBehind {
            val frame = current()
            val source = backdrop.layer
            val start = backdrop.origin
            val target = origin
            if (source == null || start == null || target == null || shader == null ||
                backdrop.recording || !drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                fun paint(lens: PlayerLens, color: Color) {
                    if (lens.width < .1f) return
                    val extent = Size(lens.width * density, lens.height * density)
                    val at = center + Offset(lens.x * density - extent.width / 2f, -extent.height / 2f)
                    val radius = CornerRadius(lens.corner * density)
                    drawRoundRect(Brush.verticalGradient(listOf(
                        lerp(color, Color.White, .23f).copy(.92f), color.copy(.80f),
                        lerp(color, Color.Black, .09f).copy(.90f)), at.y, at.y + extent.height),
                        at, extent, radius)
                    drawRoundRect(sheen, at, extent, radius, style = edge)
                }
                paint(frame.replay, frame.sideColor)
                paint(frame.forward, frame.sideColor)
                paint(frame.play, frame.color)
                return@onDrawBehind
            }
            // This layer references only the album backdrop. Control glyphs are
            // drawn separately and never get included in the refraction.
            val offset = start - target
            if (lastOffset != offset) {
                layer.record(this, layoutDirection, bounds) {
                    translate(offset.x + pad, offset.y + pad) { drawLayer(source) }
                }
                lastOffset = offset
            }
            if (frame != lastFrame) {
                fun setLens(name: String, lens: PlayerLens) {
                    shader.setFloatUniform(name, lens.x, lens.width * .5f, lens.height * .5f, lens.corner)
                }
                setLens("mainLens", frame.play)
                setLens("leftLens", frame.replay)
                setLens("rightLens", frame.forward)
                shader.setFloatUniform("mid", bounds.width * .5f, bounds.height * .5f)
                shader.setFloatUniform("unitPx", density)
                shader.setFloatUniform("merge", frame.merge)
                shader.setFloatUniform("tint", frame.color.red, frame.color.green, frame.color.blue)
                shader.setFloatUniform("side", frame.sideColor.red, frame.sideColor.green, frame.sideColor.blue)
                layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
                lastFrame = frame
            }
            translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(layer) }
        }
    }
}

// Evaluate one side at a time. Return the signed distance and analytic normal
// together so the bevel follows the liquid bridge without extra scene passes.
private const val PlayerShader = """
uniform shader scene;
uniform float2 mid;
uniform float unitPx;
uniform float4 mainLens;
uniform float4 leftLens;
uniform float4 rightLens;
uniform float merge;
uniform float3 tint;
uniform float3 side;

float3 rounded(float2 p, float4 lens) {
    p.x -= lens.x;
    float2 q = abs(p) - lens.yz + lens.w;
    float2 v = max(q, float2(0.0));
    float l = length(v);
    float2 n = l > 0.0001 ? v / max(l, 0.0001) :
        (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    return float3(l + min(max(q.x, q.y), 0.0) - lens.w, n * sign(p));
}

half4 main(float2 p) {
    float2 uv = (p - mid) / unitPx;
    float4 wing = uv.x < 0.0 ? leftLens : rightLens;
    float3 a = rounded(uv, mainLens);
    float3 b = rounded(uv, wing);
    float k = max(merge, 0.001);
    float h = wing.y < 0.01 ? 0.0 : clamp(0.5 + 0.5 * (a.x - b.x) / k, 0.0, 1.0);
    float d = mix(a.x, b.x, h) - k * h * (1.0 - h);
    float alpha = clamp(0.5 - d * unitPx, 0.0, 1.0);
    float shadow = 0.22 * exp(-max(d, 0.0) * 0.52);
    if (alpha <= 0.0) return half4(0.0, 0.0, 0.0, shadow);
    float2 grad = mix(a.yz, b.yz, h);
    float2 n = grad / max(length(grad), 0.25);
    float bevel = 1.0 - smoothstep(0.0, 15.0, -d);
    float2 ray = n * unitPx * bevel;
    float2 q = p - 13.0 * ray;
    float3 rgb = float3(scene.eval(q).rgb);
    if (bevel > 0.015) {
        rgb.r = scene.eval(q + 2.8 * ray).r;
        rgb.b = scene.eval(q - 2.8 * ray).b;
        rgb = mix(rgb, float3(scene.eval(p + 8.0 * ray).rgb), bevel * 0.42);
    }
    float lum = dot(rgb, float3(0.213, 0.715, 0.072));
    rgb = clamp(lum + (rgb - lum) * 1.6, 0.0, 1.0);
    float3 ink = mix(tint, side, h);
    rgb = mix(rgb, ink, 0.76 - bevel * 0.32);
    float gleam = dot(n, float2(-0.57, -0.82));
    float rim = pow(abs(gleam), 4.0);
    float specular = (0.18 + 0.78 * rim) * exp(-abs(d + 0.55) * 1.65);
    rgb += bevel * (0.11 * gleam + 0.15 * rim) - 0.00125 * uv.y;
    rgb = mix(rgb, float3(1.0), specular * 0.88);
    return half4(clamp(rgb, 0.0, 1.0) * alpha, alpha + shadow * (1.0 - alpha));
}
"""
