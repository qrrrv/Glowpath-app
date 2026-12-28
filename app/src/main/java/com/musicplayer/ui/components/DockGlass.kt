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
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.liquiddroid.portable.GlassSample
import dev.liquiddroid.portable.RuneBackdrop
import kotlin.math.roundToInt

internal val DockInset = 4.dp

/**
 * Render one two-plane texture. The top half contains the blurred live page, the
 * bottom half the full-resolution tab artwork. Only the top half is presented.
 * The lens can bend both planes independently without sampling its own output.
 */
@Composable
internal fun Modifier.dockGlass(
    backdrop: RuneBackdrop,
    surface: Color,
    accent: Color,
    count: Int,
    position: () -> Float,
    lift: () -> Float,
    segments: Boolean = false,
): Modifier {
    var origin by remember { mutableStateOf<Offset?>(null) }
    val shader = remember(segments) {
        try {
            RuntimeShader(if (segments) SegmentShader else DockShader)
        } catch (error: IllegalArgumentException) {
            Log.w("Glowpath", "Dock shader unavailable", error)
            null
        }
    }
    val currentPosition by rememberUpdatedState(position)
    val currentLift by rememberUpdatedState(lift)
    return onGloballyPositioned { origin = it.positionInWindow() }.drawWithCache {
        val dark = surface.luminance() < .5f
        val inset = if (segments) 0f else DockInset.toPx()
        val slot = (size.width - 2f * inset) / count
        val guard = 16.dp.roundToPx()
        val padding = Offset(guard.toFloat(), guard.toFloat())
        val width = size.width.roundToInt() + 2 * guard
        val height = size.height.roundToInt() + 2 * guard
        val textureSize = IntSize(width, height * 2)
        val grid = GlassSample(width.toFloat(), height.toFloat(), if (segments) 1.8.dp.toPx() else 4.5.dp.toPx())
        val page = obtainGraphicsLayer().apply {
            clip = true
            renderEffect = BlurEffect(grid.blur, grid.blur, TileMode.Clamp)
        }
        val artwork = obtainGraphicsLayer()
        val texture = obtainGraphicsLayer()
        var lastX = Float.NaN
        var lastLift = Float.NaN
        onDrawWithContent {
            val x = inset + slot * (currentPosition() + .5f)
            val press = currentLift().coerceIn(0f, 1.1f)
            val source = backdrop.layer
            val start = backdrop.origin
            val target = origin
            if (source == null || start == null || target == null || shader == null ||
                backdrop.recording || !drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                if (segments) {
                    // Same resting shape on software canvases and during the first layout pass.
                    val track = 40.dp.toPx()
                    val gap = 2.dp.toPx()
                    val h = track - 2 * gap
                    drawRoundRect(surface, Offset(0f, (size.height - track) / 2f),
                        Size(size.width, track), CornerRadius(track / 2f))
                    drawRoundRect(Color.White, Offset(x - slot / 2f + gap, (size.height - h) / 2f),
                        Size(slot - 2 * gap, h), CornerRadius(h / 2f))
                    drawContent()
                    return@onDrawWithContent
                }
                drawRoundRect(surface, cornerRadius = CornerRadius(size.height / 2f))
                drawRoundRect(
                    (if (dark) Color.White else Color.Black).copy(alpha = .12f),
                    topLeft = Offset(x - slot / 2f, inset),
                    size = Size(slot, size.height - 2f * inset),
                    cornerRadius = CornerRadius(size.height / 2f - inset),
                )
                drawContent()
                return@onDrawWithContent
            }
            // A stationary dock keeps a reference to the live layer during list scrolling.
            val offset = start - target + padding
            grid.recordAt(offset) {
                val point = grid.sourcePosition(offset)
                page.record(this, layoutDirection, grid.size) {
                    drawRect(surface)
                    translate(point.x, point.y) {
                        scale(1f / grid.step, 1f / grid.step, Offset.Zero) { drawLayer(source) }
                    }
                }
            }
            // Use DrawScope.record for drawContent, so Compose redirects its canvas
            // to the tab layer and preserves the original, unpadded layout size.
            artwork.record { this@onDrawWithContent.drawContent() }
            texture.record(this, layoutDirection, textureSize) {
                clipRect(bottom = height.toFloat()) {
                    scale(grid.step, grid.step, Offset.Zero) {
                        translate(-grid.pad.toFloat(), -grid.pad.toFloat()) { drawLayer(page) }
                    }
                }
                translate(padding.x, height + padding.y) { drawLayer(artwork) }
            }
            // RenderEffect snapshots uniforms. Keep it until the lens actually moves.
            if (lastX != x || lastLift != press) {
                shader.setFloatUniform("plane", width.toFloat(), height.toFloat())
                shader.setFloatUniform("unitPx", density)
                shader.setFloatUniform("guardPx", padding.x)
                shader.setFloatUniform("cell", slot)
                shader.setFloatUniform("centerX", x + padding.x)
                shader.setFloatUniform("lift", press)
                shader.setFloatUniform("night", if (dark) 1f else 0f)
                shader.setFloatUniform("accent", accent.red, accent.green, accent.blue)
                texture.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene")
                    .asComposeRenderEffect()
                lastX = x
                lastLift = press
            }
            translate(-padding.x, -padding.y) {
                clipRect(right = width.toFloat(), bottom = height.toFloat()) { drawLayer(texture) }
            }
        }
    }
}

// Foreground displacement follows the circular profile of Glasmio's TabBarIndicator
// (Apache-2.0, NativeControlLensOptics.kt). All radii and distances below are in dp.
internal const val DockShader = """
uniform shader scene;
uniform float2 plane;
uniform float unitPx;
uniform float guardPx;
uniform float cell;
uniform float centerX;
uniform float lift;
uniform float night;
uniform float3 accent;

float3 capsule(float2 local, float2 halfSize) {
    float span = max(0.0, halfSize.x - halfSize.y);
    local.x -= clamp(local.x, -span, span);
    float d = length(local);
    return float3(halfSize.y - d, local / max(d, 0.001));
}
float bend(float depth, float band) {
    float u = clamp(depth / band, 0.0, 1.0);
    return 1.0 - sqrt(u * (2.0 - u));
}
float3 backdrop(float2 p) {
    return float3(scene.eval(clamp(p, float2(0.5), plane - 0.5)).rgb);
}
float glyph(float2 p) {
    return float(scene.eval(clamp(p, float2(0.5), plane - 0.5) + float2(0.0, plane.y)).a);
}
float3 glaze(float3 rgb, float height) {
    float y = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    float3 chroma = rgb - y;
    float3 light = 0.50 + 0.46 * y + 0.99 * chroma;
    float3 dark = 0.055 + 0.54 * y + 1.02 * chroma;
    float3 base = mix(light, dark, night);
    return clamp(base + 0.06 * (1.0 - height), 0.0, 1.0);
}
float specular(float3 field, float hot) {
    float l = dot(field.yz, float2(-0.54, -0.84));
    float line = 1.0 - smoothstep(0.0, 1.15, field.x);
    float rim = pow(abs(l), 6.0);
    return line * (0.045 + 0.42 * rim + hot * 0.23) +
        exp(-max(field.x, 0.0) * 0.62) * rim * 0.13;
}
half4 main(float2 uv) {
    if (uv.y >= plane.y) return half4(0.0);
    float2 mid = plane * 0.5;
    float2 center = float2(centerX, mid.y);
    float2 barSize = (mid - guardPx) / unitPx;
    float2 v = (uv - center) / unitPx;
    float2 lensSize = float2(cell / (2.0 * unitPx), barSize.y - 4.0);
    lensSize *= 1.0 + lift * float2(0.23, 0.25);
    float3 bar = capsule((uv - mid) / unitPx, barSize);
    float3 lens = capsule(v, lensSize);
    float aa = 0.65 / unitPx;
    float barMask = smoothstep(-aa, aa, bar.x);
    float mask = smoothstep(-aa, aa, lens.x);
    float coverage = max(barMask, mask);
    float shadow = 0.16 * exp(min(0.0, bar.x + 1.8 * bar.z) * 0.24);
    if (coverage <= 0.0) return half4(0.0, 0.0, 0.0, shadow);

    // Refract the scrolling artwork around the outside of the entire dock.
    float2 q = uv - bar.yz * unitPx * (20.0 * bend(bar.x, 14.0));
    float edge = 1.0 - smoothstep(0.0, 5.0, bar.x);
    float3 raw = backdrop(q);
    if (edge > 0.0) raw = mix(raw, backdrop(uv + bar.yz * unitPx * edge * 8.0), edge * 0.31);
    float h = clamp((uv.y - guardPx) / (plane.y - 2.0 * guardPx), 0.0, 1.0);
    float3 base = glaze(raw, h);
    float3 body = base + specular(bar, 0.0);
    float3 ink = mix(float3(0.035), float3(0.99), night);
    // A soft keyline separates small glyphs from bright album artwork.
    float2 halo = unitPx * float2(0.75, 0.90);
    float shade = glyph(uv - halo) + glyph(uv + float2(halo.x, -halo.y));
    body *= 1.0 - 0.16 * shade * night;
    float3 color = mix(body, ink, glyph(uv));
    if (mask > 0.0) {
        // The moving lens displaces the background and the tab artwork in opposite
        // directions. At rest the text returns to its exact, unfiltered position.
        float2 n = lens.yz;
        float2 below = uv + n * unitPx * (9.0 * lift * bend(lens.x, 36.0)
            - 12.0 * (1.0 - lift) * bend(lens.x, 9.0));
        float3 clear = glaze(backdrop(below), h);
        float3 resting = clear + mix(-0.103, 0.096, night);
        float3 face = mix(resting, clear + 0.033, lift);
        face += specular(lens, lift) * (0.35 + 0.65 * lift);
        face -= 0.105 * lift * exp(-abs(lens.x - 1.35) * 0.8);
        // Limit the vertical ray near the baseline so a held tab never doubles its label.
        float2 origin = uv - n * float2(17.5, 8.0) * unitPx * lift * bend(lens.x, 11.2);
        origin = mix(origin, center, lift * 0.127);
        float2 shift = n * (2.35 * unitPx * lift * bend(lens.x, lensSize.y * 1.12));
        float3 alpha = float3(glyph(origin));
        if (dot(shift, shift) > 0.01) {
            alpha.r = glyph(origin - shift);
            alpha.b = glyph(origin + shift);
        }
        float shadowAlpha = glyph(origin - halo) + glyph(origin + float2(halo.x, -halo.y));
        face *= 1.0 - 0.25 * shadowAlpha * night;
        float3 tinted = mix(face, accent, alpha);
        color = mix(color, tinted, mask);
    } else {
        color *= 1.0 - 0.105 * lift * exp(lens.x * 0.55);
    }
    float opacity = coverage + (1.0 - coverage) * shadow;
    return half4(clamp(color, 0.0, 1.0) * coverage, opacity);
}
"""

// A segmented control has a white thumb at rest. During a press the thumb turns
// transparent and magnifies both the album artwork and the separate text plane.
internal const val SegmentShader = """
uniform shader scene;
uniform float2 plane;
uniform float unitPx;
uniform float guardPx;
uniform float cell;
uniform float centerX;
uniform float lift;
uniform float night;
uniform float3 accent;

float3 capsule(float2 point, float2 halfExtent) {
    float span = max(0.0, halfExtent.x - halfExtent.y);
    point.x -= clamp(point.x, -span, span);
    float d = length(point);
    return float3(halfExtent.y - d, point / max(d, 0.001));
}
float curve(float depth, float band) {
    float t = clamp(depth / band, 0.0, 1.0);
    return 1.0 - sqrt(t * (2.0 - t));
}
float glyph(float2 p) {
    return float(scene.eval(clamp(p, float2(0.5), plane - 0.5) + float2(0.0, plane.y)).a);
}
float3 page(float2 p) {
    return float3(scene.eval(clamp(p, float2(0.5), plane - 0.5)).rgb);
}
half4 main(float2 p) {
    if (p.y >= plane.y) return half4(0.0);
    float2 mid = plane * 0.5;
    float2 center = float2(centerX, mid.y);
    float rise = clamp(lift, 0.0, 1.0);
    float3 rail = capsule((p - mid) / unitPx, float2((mid.x - guardPx) / unitPx, 20.0));
    float2 local = (p - center) / unitPx;
    float2 extent = float2(0.5 * cell / unitPx - 2.0, 18.0);
    extent += float2(min(extent.x * 0.19, 12.0), 6.0) * lift;
    float3 lens = capsule(local, extent);
    float aa = 0.7 / unitPx;
    float inside = smoothstep(-aa, aa, lens.x);
    float cover = max(inside, smoothstep(-aa, aa, rail.x));
    float shadow = (0.17 + 0.08 * rise) * exp(min(0.0, lens.x + 1.4 * lens.z) * 0.55);
    if (cover <= 0.0) return half4(0.0, 0.0, 0.0, shadow);
    float3 base = mix(float3(0.87), float3(0.17, 0.185, 0.20), night);
    float3 track = mix(base, page(p), 0.27);
    float3 color = mix(track * (1.0 - shadow), accent, glyph(p));
    if (inside > 0.0) {
        float2 n = lens.yz;
        float bevel = curve(lens.x, 11.0);
        float2 offset = n * (unitPx * bevel * rise);
        float2 q = p - 15.0 * offset;
        float3 rgb = page(q);
        rgb.r = page(q + 2.6 * offset).r;
        rgb.b = page(q - 2.6 * offset).b;
        float edge = pow(abs(dot(n, float2(-0.54, -0.84))), 5.0);
        float glint = (0.22 + 0.57 * edge) * (1.0 - smoothstep(0.0, 1.3, lens.x));
        float3 glass = mix(rgb, base, 0.25) + 0.047 + glint
            - 0.14 * exp(-abs(lens.x - 1.55) * 0.9);
        float3 face = mix(float3(1.0), glass, rise);
        float2 textAt = mix(p, center, rise * 0.112) - offset * float2(14.0, 7.0);
        float3 letters = float3(glyph(textAt + offset), glyph(textAt), glyph(textAt - offset));
        float lum = dot(face, float3(0.2126, 0.7152, 0.0722));
        float3 ink = mix(float3(0.06), float3(1.0), 1.0 - smoothstep(0.43, 0.50, lum));
        color = mix(color, mix(face, ink, letters), inside);
    }
    return half4(clamp(color, 0.0, 1.0) * cover, cover + shadow * (1.0 - cover));
}
"""
