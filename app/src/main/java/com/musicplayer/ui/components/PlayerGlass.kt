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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.liquiddroid.portable.RuneBackdrop
import kotlin.math.roundToInt

// The glass surface is adapted from Rahkeen/MaterialGlass (MIT, see
// assets/third_party/materialglass/LICENSE.txt). Keep all hit testing in the
// existing Compose Row. Only its three button backgrounds are drawn here.
internal data class GlassButton(val weight: Float, val corner: Dp, val tint: Color)

private data class PlayerLens(
    val x: Float, val width: Float, val height: Float, val corner: Float, val color: Color
)

private data class PlayerLenses(val left: PlayerLens, val play: PlayerLens, val right: PlayerLens)

@Composable
internal fun Modifier.playerGlass(
    backdrop: RuneBackdrop?, gap: Dp, previous: GlassButton, play: GlassButton, next: GlassButton,
): Modifier {
    var origin by remember { mutableStateOf<Offset?>(null) }
    // Read the animated weights during draw so that changing them doesn't
    // recreate the sampled graphics layer, even while the buttons are moving.
    val frameFor by rememberUpdatedState { width: Float, height: Float, rtl: Boolean ->
        val unit = (width - 2f * gap.value) / (previous.weight + play.weight + next.weight)
        fun lens(button: GlassButton, x: Float): PlayerLens {
            val w = unit * button.weight
            return PlayerLens(x, w, height, minOf(button.corner.value, w / 2f, height / 2f), button.tint)
        }
        val left = if (rtl) next else previous
        val right = if (rtl) previous else next
        PlayerLenses(
            lens(left, (left.weight * unit - width) / 2f),
            lens(play, (left.weight - right.weight) * unit / 2f),
            lens(right, (width - right.weight * unit) / 2f)
        )
    }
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
            val frame = frameFor(size.width / density, size.height / density, layoutDirection == LayoutDirection.Rtl)
            val source = backdrop?.layer
            val start = backdrop?.origin
            val target = origin
            if (backdrop == null || source == null || start == null || target == null || shader == null ||
                backdrop.recording || !drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                fun paint(lens: PlayerLens) {
                    val color = lens.color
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
                paint(frame.left)
                paint(frame.right)
                paint(frame.play)
                return@onDrawBehind
            }
            // This layer references only the original player gradient. Control glyphs are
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
                fun setTint(name: String, color: Color) {
                    shader.setFloatUniform(name, color.red, color.green, color.blue)
                }
                setLens("mainLens", frame.play)
                setLens("leftLens", frame.left)
                setLens("rightLens", frame.right)
                setTint("tint", frame.play.color)
                setTint("leftTint", frame.left.color)
                setTint("rightTint", frame.right.color)
                shader.setFloatUniform("mid", bounds.width * .5f, bounds.height * .5f)
                shader.setFloatUniform("unitPx", density)
                layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
                lastFrame = frame
            }
            translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(layer) }
        }
    }
}

// Evaluate one side at a time. Keep the 6 dp gap clear and bend light
// along the contour as each button expands and its corner radius changes.
private const val PlayerShader = """
uniform shader scene;
uniform float2 mid;
uniform float unitPx;
uniform float4 mainLens;
uniform float4 leftLens;
uniform float4 rightLens;
uniform float3 tint;
uniform float3 leftTint;
uniform float3 rightTint;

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
    bool left = uv.x < mainLens.x;
    float4 neighbor = left ? leftLens : rightLens;
    float3 a = rounded(uv, mainLens);
    float3 b = rounded(uv, neighbor);
    bool middle = a.x <= b.x;
    float3 contour = middle ? a : b;
    float d = contour.x;
    float alpha = clamp(0.5 - d * unitPx, 0.0, 1.0);
    float shadow = 0.22 * exp(-max(d, 0.0) * 0.52);
    if (alpha <= 0.0) return half4(0.0, 0.0, 0.0, shadow);
    float2 grad = contour.yz;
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
    float3 other = left ? leftTint : rightTint;
    float3 ink = middle ? tint : other;
    float3 reflection = middle ? other : tint;
    float4 lens = middle ? mainLens : neighbor;
    float2 local = (uv - float2(lens.x, 0.0)) / max(lens.yz, float2(1.0));
    // The neighboring key casts a colored reflection onto the inner bevel.
    float inside = (left == middle ? -1.0 : 1.0) * n.x;
    float edgeLight = bevel * max(0.0, inside);
    rgb = mix(rgb, ink, 0.80 - 0.38 * bevel);
    rgb = mix(rgb, reflection, edgeLight * 0.23);
    float gleam = dot(n, float2(-0.57, -0.82));
    float rim = pow(abs(gleam), 4.0);
    float specular = (0.22 + 0.76 * rim) * exp(-abs(d + 0.55) * 1.55);
    float highlight = exp(-10.0 * pow(abs(local.y + 0.80 - 0.12 * local.x), 2.0));
    rgb += bevel * (0.105 * gleam + 0.145 * rim) - 0.044 * local.y;
    rgb += highlight * (0.055 - local.x * 0.025);
    rgb = mix(rgb, float3(1.0), specular * 0.86);
    return half4(clamp(rgb, 0.0, 1.0) * alpha, alpha + shadow * (1.0 - alpha));
}
"""
