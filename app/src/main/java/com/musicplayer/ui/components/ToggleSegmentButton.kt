package com.musicplayer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Which icon animation a [ToggleSegmentButton] plays when tapped. */
enum class ToggleIconAnim {
    /** Old behaviour: tiny tilt while pressed. */
    Generic,

    /** 3D flip of the crossing arrows (they "swap places"). */
    Shuffle,

    /** Half-turn of the loop arrows; 1-repeat icon swaps in with a springy scale. */
    Repeat,

    /** Squash -> overshoot "pop" of the heart + expanding ring and sparkles. */
    Favorite,

    /**
     * Animated lyrics icon (speech bubble + typing lines + music note) drawn by
     * [LyricsAnimatedIcon]; the bubble fills while [active]. Replaces the Material
     * [Icon] entirely, the rest of the segment behaves like any other.
     */
    Lyrics
}

/**
 * A single toggle segment button — used inside BottomToggleRow.
 * Adapted from PixelPlay's ToggleSegmentButton.
 *
 * Inactive state has no background (plain icon); the coloured pill only shows while [active].
 *
 * Material 3 Expressive motion:
 *  - pressed: the pill morphs to a squarer shape and squashes a little (spring);
 *  - released: it springs back to the full pill;
 *  - the icon plays its own animation ([iconAnim]).
 */
@Composable
fun ToggleSegmentButton(
    active: Boolean,
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    activeColor: Color,
    activeContentColor: Color,
    inactiveContentColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 60.dp,
    iconAnim: ToggleIconAnim = ToggleIconAnim.Generic
) {
    val bgColor by animateColorAsState(
        // Выключено — полностью прозрачный фон (тот же цвет с alpha = 0, чтобы при
        // включении «таблетка» плавно проявлялась без проскока через чёрный).
        targetValue   = if (active) activeColor else activeColor.copy(alpha = 0f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label         = "toggleBg"
    )
    val iconColor by animateColorAsState(
        targetValue   = if (active) activeContentColor else inactiveContentColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label         = "toggleIcon"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // ── Container: squash + shape morph (pill <-> squircle) while pressed ─────
    val scale by animateFloatAsState(
        targetValue   = if (isPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label         = "toggleScale"
    )
    val radius by animateDpAsState(
        targetValue   = if (isPressed) 22.dp else cornerRadius,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label         = "toggleRadius"
    )

    // ── Icon: press / active scale ────────────────────────────────────────────
    val iconScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.82f
            active    -> 1.08f
            else      -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "toggleIconScale"
    )
    val genericRotation by animateFloatAsState(
        targetValue = if (isPressed && iconAnim == ToggleIconAnim.Generic) -8f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "toggleIconRotation"
    )

    // ── Shuffle: every tap flips the icon by 180° around the X axis ───────────
    var flipTarget by remember { mutableFloatStateOf(0f) }
    val flip by animateFloatAsState(
        targetValue   = flipTarget,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 220f),
        label         = "shuffleFlip"
    )

    // ── Repeat: every tap turns the loop by 180° (the icon is point-symmetric) ─
    var spinTarget by remember { mutableFloatStateOf(0f) }
    val spin by animateFloatAsState(
        targetValue   = spinTarget,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 240f),
        label         = "repeatSpin"
    )

    // ── Favourite: heart pop + burst ──────────────────────────────────────────
    val heartScale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) } // 1 = finished / hidden

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(radius))
            .background(bgColor)
            .semantics { selected = active }
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) {
                when (iconAnim) {
                    ToggleIconAnim.Shuffle -> {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        flipTarget += 180f
                    }
                    ToggleIconAnim.Repeat -> {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        spinTarget += 180f
                    }
                    ToggleIconAnim.Favorite -> {
                        val willBeActive = !active
                        haptic.performHapticFeedback(
                            if (willBeActive) HapticFeedbackType.LongPress
                            else HapticFeedbackType.TextHandleMove
                        )
                        // NOTE: burst and heart run in SEPARATE jobs. If they were nested, a quick second tap
                        // cancelled the heart job -> cancelled the burst job mid-way -> sparkles stayed frozen.
                        if (willBeActive) {
                            scope.launch {
                                burst.snapTo(0f)
                                burst.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
                            }
                            scope.launch {
                                heartScale.snapTo(0.5f)
                                heartScale.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 380f))
                            }
                        } else {
                            // Un-like: immediately finish/hide any running burst.
                            scope.launch { burst.snapTo(1f) }
                            scope.launch {
                                heartScale.snapTo(1f)
                                heartScale.animateTo(0.72f, tween(80))
                                heartScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f))
                            }
                        }
                    }
                    ToggleIconAnim.Generic -> {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    ToggleIconAnim.Lyrics -> {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                onClick()
            }
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // Sparkles + ring for the heart.
        if (iconAnim == ToggleIconAnim.Favorite && active && burst.value < 1f) {
            Canvas(Modifier.matchParentSize()) {
                val t = burst.value
                val e = 1f - (1f - t) * (1f - t) // ease-out
                val center = this.center
                val maxR = 24.dp.toPx()
                val minR = 8.dp.toPx()

                drawCircle(
                    color  = activeContentColor.copy(alpha = ((1f - t) * 0.5f).coerceIn(0f, 1f)),
                    radius = minR + (maxR - minR) * e,
                    center = center,
                    style  = Stroke(width = 2.dp.toPx() * (1f - t) + 0.5f)
                )

                for (i in 0 until 8) {
                    val angle = (i * 45f + 22.5f) * (PI.toFloat() / 180f)
                    val big = i % 2 == 0
                    val startDist = (if (big) 12.dp else 10.dp).toPx()
                    val endDist = (if (big) 26.dp else 22.dp).toPx()
                    val dist = startDist + (endDist - startDist) * e
                    val r = (if (big) 3.dp else 2.dp).toPx() * (1f - t)
                    drawCircle(
                        color  = activeContentColor.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                        radius = r,
                        center = Offset(center.x + cos(angle) * dist, center.y + sin(angle) * dist)
                    )
                }
            }
        }

        AnimatedContent(
            targetState = icon,
            modifier = Modifier.graphicsLayer {
                var s = iconScale
                when (iconAnim) {
                    ToggleIconAnim.Shuffle -> {
                        rotationX = flip
                        cameraDistance = 12f * density
                        // little squash in the middle of the flip
                        val frac = (((flip % 180f) + 180f) % 180f) / 180f
                        s *= 1f - 0.18f * sin(frac * PI.toFloat())
                    }
                    ToggleIconAnim.Repeat -> {
                        rotationZ = spin
                    }
                    ToggleIconAnim.Favorite -> {
                        s *= heartScale.value
                    }
                    ToggleIconAnim.Generic -> {
                        rotationZ = genericRotation
                    }
                    // Lyrics рисует собственную анимацию внутри LyricsAnimatedIcon
                    // (заливка пузыря, «печатающиеся» строки, кивок ноты) — здесь не нужно ничего.
                    ToggleIconAnim.Lyrics -> { }
                }
                scaleX = s
                scaleY = s
            },
            transitionSpec = {
                if (iconAnim == ToggleIconAnim.Favorite) {
                    (fadeIn(tween(70)) togetherWith fadeOut(tween(70)))
                        .using(SizeTransform(clip = false))
                } else {
                    (
                        (scaleIn(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                            initialScale = 0.4f
                        ) + fadeIn(tween(90))) togetherWith
                        (scaleOut(animationSpec = tween(90), targetScale = 0.4f) + fadeOut(tween(90)))
                    ).using(SizeTransform(clip = false))
                }
            },
            label = "toggleIconSwap"
        ) { shownIcon ->
            if (iconAnim == ToggleIconAnim.Lyrics) {
                // Сегмент «Текст песни»: живая Canvas-иконка вместо векторной.
                // cutColor = цвет «таблетки», чтобы на любом фоне строки внутри
                // пузыря вырезались правильно (как в LyricsToggleButton).
                val desc = contentDescription
                LyricsAnimatedIcon(
                    selected = active,
                    tint = iconColor,
                    cutColor = bgColor,
                    modifier = Modifier
                        .size(22.dp)
                        .semantics { if (desc != null) this.contentDescription = desc }
                )
            } else {
                Icon(
                    imageVector        = shownIcon,
                    contentDescription = contentDescription,
                    tint               = iconColor,
                    modifier           = Modifier.size(22.dp)
                )
            }
        }
    }
}
