package com.musicplayer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import dev.liquiddroid.portable.RuneBackdrop
import kotlinx.coroutines.delay

internal fun jumpPosition(position: Long, duration: Long, delta: Long): Long =
    (position + delta).coerceIn(0L, duration.coerceAtLeast(0L))

/**
 * Inspired by GlassMediaControls in Rahkeen/MaterialGlass. The outer track
 * buttons have permanent targets, even when the two ten-second jumps retract.
 */
@Composable
internal fun AnimatedPlaybackControls(
    backdrop: RuneBackdrop,
    isPlaying: Boolean,
    canSeek: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onJump: (Long) -> Unit,
    playingCorner: Float,
    primary: Color,
    onPrimary: Color,
    secondary: Color,
    onSecondary: Color,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    // Do not collapse and re-expand during the short buffering gap between tracks.
    var changingTrack by remember { mutableIntStateOf(0) }
    LaunchedEffect(changingTrack) {
        if (changingTrack != 0) {
            delay(220L)
            changingTrack = 0
        }
    }
    var keepOpen by remember { mutableStateOf(false) }
    val playing = isPlaying || (changingTrack != 0 && keepOpen)
    fun track(action: () -> Unit) {
        keepOpen = playing
        changingTrack++
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        action()
    }
    // Keep playback direction fixed independently of the UI language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
            val width = maxWidth.coerceAtMost(364.dp)
            val group = width - 96.dp
            val showJumps = canSeek && group >= 164.dp
            val wing = if (showJumps) ((group - 12.dp) / 4f).coerceAtLeast(48.dp) else 0.dp
            val centerWidth = if (showJumps) group - (wing + 6.dp) * 2f else group
            val travel = animateFloatAsState(
                if (playing && showJumps) 1f else 0f,
                spring(if (playing) .72f else 1f, 104f), label = "playerExpansion"
            )
            val active = animateFloatAsState(if (playing) 1f else 0f,
                spring(.86f, 430f), label = "playerMorph")
            val play = remember { MutableInteractionSource() }
            val replay = remember { MutableInteractionSource() }
            val forward = remember { MutableInteractionSource() }
            val centerPress = pressAmount(play)
            val leftPress = pressAmount(replay)
            val rightPress = pressAmount(forward)
            val frame = remember(wing, centerWidth, playingCorner, primary, secondary, showJumps) {
                derivedStateOf {
                    val t = if (showJumps) travel.value.coerceIn(0f, 1.05f) else 0f
                    val morph = active.value.coerceIn(0f, 1f)
                    val pressed = centerPress.value
                    val left = leftPress.value
                    val right = rightPress.value
                    val cx = (left - right) * 4f
                    val w = centerWidth.value + pressed * 9f - (left + right) * 8f
                    val r = 37f + (playingCorner - 37f) * morph
                    val center = PlayerLens(cx, w, 74f + 6f * pressed,
                        (r - pressed * (r - 14f)).coerceAtMost(w * .5f))
                    val distance = (centerWidth.value + wing.value) / 2f + 6f
                    fun side(sign: Float, down: Float): PlayerLens {
                        val scale = (t / .66f).coerceAtMost(1f)
                        val span = (wing.value + down * 8f - pressed * 5f) * scale
                        return PlayerLens(sign * (distance + pressed * 2.5f - down * 4f) * t,
                            span, (74f + 6f * down) * scale, span * (.5f - .26f * down))
                    }
                    PlayerLenses(center, side(-1f, left), side(1f, right),
                        48f * (4f * t * (1f - t)).coerceIn(0f, 1f),
                        lerp(secondary, primary, morph), secondary)
                }
            }

            Box(Modifier.width(width).fillMaxHeight().playerGlass(backdrop) { frame.value },
                contentAlignment = Alignment.Center) {
                TrackKey(Icons.Rounded.SkipPrevious, "Предыдущий трек", Modifier.align(Alignment.CenterStart)) {
                    track(onPrevious)
                }
                TrackKey(Icons.Rounded.SkipNext, "Следующий трек", Modifier.align(Alignment.CenterEnd)) {
                    track(onNext)
                }
                if (showJumps) {
                    val visible by remember { derivedStateOf { travel.value > .80f } }
                    if (visible) {
                        val gap = (centerWidth + wing) / 2f + 6.dp
                        fun Modifier.jump(sign: Float) = offset(x = gap * sign).width(wing)
                            .graphicsLayer {
                                alpha = ((travel.value - .80f) * 5f).coerceIn(0f, 1f)
                                val lens = if (sign < 0f) frame.value.replay else frame.value.forward
                                translationX = (lens.x - gap.value * sign) * density
                            }
                        LensKey(Modifier.jump(-1f), replay, "Назад на 10 секунд", { onJump(-10_000L) }) {
                            Icon(Icons.Rounded.Replay10, null, Modifier.size(28.dp), tint = onSecondary)
                        }
                        LensKey(Modifier.jump(1f), forward, "Вперёд на 10 секунд", { onJump(10_000L) }) {
                            Icon(Icons.Rounded.Forward10, null, Modifier.size(28.dp), tint = onSecondary)
                        }
                    }
                }
                LensKey(Modifier.width(centerWidth).graphicsLayer {
                    translationX = frame.value.play.x * density
                }, play, if (playing) "Пауза" else "Воспроизведение", {
                    changingTrack = 0
                    onPlayPause()
                }) {
                    Crossfade(playing, animationSpec = tween(175), label = "playGlyph") { pause ->
                        Icon(if (pause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null,
                            Modifier.size(40.dp).graphicsLayer {
                                scaleX = 1f - centerPress.value * .12f
                                scaleY = scaleX
                            }, tint = if (pause) onPrimary else onSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun pressAmount(source: MutableInteractionSource): State<Float> {
    val down by source.collectIsPressedAsState()
    return animateFloatAsState(if (down) 1f else 0f, spring(.74f, 650f), label = "press")
}

@Composable
private fun LensKey(
    modifier: Modifier,
    source: MutableInteractionSource,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Box(modifier.height(74.dp).semantics { contentDescription = description }
        .clickable(interactionSource = source, indication = null, role = Role.Button) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }, contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun TrackKey(icon: ImageVector, label: String, modifier: Modifier, action: () -> Unit) {
    IconButton(onClick = action, modifier = modifier.size(48.dp).clip(CircleShape)) {
        Icon(icon, label, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}
