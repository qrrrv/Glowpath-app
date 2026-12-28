package com.musicplayer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.*
import dev.liquiddroid.portable.RuneBackdrop
import com.musicplayer.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PlaybackButtonType { PREVIOUS, PLAY_PAUSE, NEXT }

/** Минимум во сколько раз центральная кнопка шире боковой (на очень узких экранах). */
private const val MIN_CENTER_RATIO = 1.2f

/**
 * Анимированные кнопки управления плеером.
 *
 * При нажатии на кнопку она расширяется, а остальные — сжимаются.
 * Кнопка Play/Pause меняет форму: более скруглённая на паузе, мягкий squircle при воспроизведении.
 * Иконка Play/Pause меняется плавным Crossfade.
 *
 * Раскладка: в покое боковые кнопки (⏮ ⏭) — идеальные круги (ширина = высоте), всё
 * оставшееся место занимает центральная кнопка, поэтому она визуально доминирует.
 * Анимация нажатия не менялась: нажатая кнопка растёт ×[expansionWeight], остальные
 * сжимаются ×[compressionWeight] — но теперь эти коэффициенты применяются к базовому
 * весу каждой кнопки, а не к общему «1.0», так что пропорции движения те же.
 *
 * @param isPlayingProvider лямбда, возвращающая текущий статус воспроизведения
 * @param baseWeight общий масштаб базовых весов (на пропорции не влияет)
 * @param expansionWeight множитель веса нажатой кнопки
 * @param compressionWeight множитель веса остальных кнопок, пока одна нажата
 * @param pressAnimationSpec анимация изменения веса (weight) при нажатии
 * @param releaseDelay задержка до "отпускания" кнопки (мс)
 * @param playPauseCornerPlaying радиус углов кнопки Play/Pause во время воспроизведения (показана пауза)
 * @param playPauseCornerPaused радиус углов кнопки Play/Pause на паузе (показан значок play)
 */
@Composable
fun AnimatedPlaybackControls(
    isPlayingProvider: () -> Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 80.dp,
    baseWeight: Float = 1f,
    expansionWeight: Float = 1.1f,
    compressionWeight: Float = 0.65f,
    pressAnimationSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    ),
    releaseDelay: Long = 220L,
    playPauseCornerPlaying: Dp = 24.dp,
    playPauseCornerPaused: Dp = 36.dp,
    colorOtherButtons: Color = MaterialTheme.colorScheme.secondaryContainer,
    colorPlayPause: Color = MaterialTheme.colorScheme.primary,
    tintPlayPauseIcon: Color = MaterialTheme.colorScheme.onPrimary,
    tintOtherIcons: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    colorPreviousButton: Color = colorOtherButtons,
    colorNextButton: Color = colorOtherButtons,
    tintPreviousIcon: Color = tintOtherIcons,
    tintNextIcon: Color = tintOtherIcons,
    playPauseIconSize: Dp = 36.dp,
    iconSize: Dp = 32.dp,
    backdrop: RuneBackdrop? = null,
) {
    val isPlaying = isPlayingProvider()
    var lastClicked by remember { mutableStateOf<PlaybackButtonType?>(null) }
    val latestIsPlayingProvider by rememberUpdatedState(newValue = isPlayingProvider)
    val latestLastClicked by rememberUpdatedState(newValue = lastClicked)
    val isPlayPauseLocked =
        lastClicked == PlaybackButtonType.NEXT || lastClicked == PlaybackButtonType.PREVIOUS
    var playPauseVisualState by remember { mutableStateOf(isPlaying) }
    var pendingPlayPauseState by remember { mutableStateOf<Boolean?>(null) }
    val hapticFeedback = LocalHapticFeedback.current

    LaunchedEffect(lastClicked) {
        if (lastClicked != null) {
            delay(releaseDelay)
            lastClicked = null
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            pendingPlayPauseState = true
            return@LaunchedEffect
        }
        val shouldDelay = latestLastClicked != PlaybackButtonType.PLAY_PAUSE
        if (shouldDelay) delay(releaseDelay)
        if (!latestIsPlayingProvider()) {
            pendingPlayPauseState = false
        }
    }

    LaunchedEffect(isPlayPauseLocked, pendingPlayPauseState) {
        if (!isPlayPauseLocked) {
            pendingPlayPauseState?.let {
                playPauseVisualState = it
                pendingPlayPauseState = null
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        // Базовые веса: боковая кнопка = 1 «единица» = высота ряда (идеальный круг),
        // центральная забирает всё оставшееся место. Считаем от реальной ширины,
        // поэтому круги остаются кругами и на телефоне, и на планшете.
        val rowSpacing = 6.dp
        val innerWidth = if (constraints.hasBoundedWidth) maxWidth - rowSpacing * 2 else height * 4
        val centerRatio = ((innerWidth - height * 2) / height).coerceAtLeast(MIN_CENTER_RATIO)
        val sideBase = baseWeight
        val centerBase = baseWeight * centerRatio

        val previous = remember { MutableInteractionSource() }
        val play = remember { MutableInteractionSource() }
        val next = remember { MutableInteractionSource() }
        val pressed = when {
            previous.collectIsPressedAsState().value -> PlaybackButtonType.PREVIOUS
            play.collectIsPressedAsState().value -> PlaybackButtonType.PLAY_PAUSE
            next.collectIsPressedAsState().value -> PlaybackButtonType.NEXT
            else -> lastClicked
        }

        // Start the original expansion on touch. Only a completed click runs the action.
        @Composable
        fun weightFor(button: PlaybackButtonType, base: Float): Float {
            val factor = when (pressed) {
                button -> expansionWeight
                null -> 1f
                else -> compressionWeight
            }
            return animateFloatAsState(base * factor, pressAnimationSpec, label = "buttonWeight").value
        }
        val prevWeight = weightFor(PlaybackButtonType.PREVIOUS, sideBase)
        val playWeight = weightFor(PlaybackButtonType.PLAY_PAUSE, centerBase)
        val nextWeight = weightFor(PlaybackButtonType.NEXT, sideBase)
        val playCorner by animateDpAsState(
            if (playPauseVisualState) playPauseCornerPlaying else playPauseCornerPaused,
            spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium), label = "playCorner"
        )
        @Composable
        fun cornerFor(button: PlaybackButtonType, resting: Dp): Dp {
            val amount by animateFloatAsState(if (pressed == button) 1f else 0f,
                spring(.72f, 530f), label = "pressedCorner")
            return resting + (minOf(resting, height * .25f) - resting) * amount
        }
        val prevRadius = cornerFor(PlaybackButtonType.PREVIOUS, height / 2)
        val playRadius = cornerFor(PlaybackButtonType.PLAY_PAUSE, playCorner)
        val nextRadius = cornerFor(PlaybackButtonType.NEXT, height / 2)

        Row(
            modifier = Modifier.matchParentSize().playerGlass(
                backdrop, rowSpacing,
                GlassButton(prevWeight, prevRadius, colorPreviousButton),
                GlassButton(playWeight, playRadius, colorPlayPause),
                GlassButton(nextWeight, nextRadius, colorNextButton),
            ),
            horizontalArrangement = Arrangement.spacedBy(rowSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // --- Кнопка ПРЕДЫДУЩИЙ ТРЕК ---
            val prevComposition by rememberLottieComposition(
                LottieCompositionSpec.RawRes(R.raw.ic_skip_prev_anim)
            )
            var prevIsPlaying by remember { mutableStateOf(false) }
            val prevProgress by animateLottieCompositionAsState(
                composition = prevComposition,
                isPlaying = prevIsPlaying,
                iterations = 1,
                speed = 1.2f,
                restartOnPlay = true
            )
            LaunchedEffect(prevProgress) {
                if (prevIsPlaying && prevProgress == 1f) prevIsPlaying = false
            }
            val prevCoroutine = rememberCoroutineScope()
            Box(
                modifier = Modifier
                    .weight(prevWeight)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(prevRadius))
                    .semantics { contentDescription = "Предыдущий трек" }
                    .clickable(interactionSource = previous, indication = LocalIndication.current, role = Role.Button) {
                        lastClicked = PlaybackButtonType.PREVIOUS
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        prevCoroutine.launch { prevIsPlaying = true }
                        onPrevious()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (prevComposition != null) {
                    LottieAnimation(
                        composition = prevComposition,
                        progress = { prevProgress },
                        modifier = Modifier.size(iconSize),
                        dynamicProperties = skipIconTint(tintPreviousIcon)
                    )
                } else {
                    Icon(Icons.Default.SkipPrevious, null, Modifier.size(iconSize), tint = tintPreviousIcon)
                }
            }

            // --- Кнопка PLAY/PAUSE ---
            val playIconBounce = remember { Animatable(1f) }
            val playCoroutine = rememberCoroutineScope()
            Box(
                modifier = Modifier
                    .weight(playWeight)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(playRadius))
                    .clickable(interactionSource = play, indication = LocalIndication.current, role = Role.Button) {
                        lastClicked = PlaybackButtonType.PLAY_PAUSE
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        playCoroutine.launch {
                            playIconBounce.snapTo(0.6f)
                            playIconBounce.animateTo(1.2f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                            playIconBounce.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
                        }
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                Crossfade(
                    targetState = playPauseVisualState,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    label = "playPauseCrossfade"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playing) "Пауза" else "Воспроизведение",
                        tint = tintPlayPauseIcon,
                        modifier = Modifier
                            .size(playPauseIconSize)
                            .graphicsLayer {
                                scaleX = playIconBounce.value
                                scaleY = playIconBounce.value
                            }
                    )
                }
            }

            // --- Кнопка СЛЕДУЮЩИЙ ТРЕК ---
            val nextComposition by rememberLottieComposition(
                LottieCompositionSpec.RawRes(R.raw.ic_skip_next_anim)
            )
            var nextIsPlaying by remember { mutableStateOf(false) }
            val nextProgress by animateLottieCompositionAsState(
                composition = nextComposition,
                isPlaying = nextIsPlaying,
                iterations = 1,
                speed = 1.2f,
                restartOnPlay = true
            )
            LaunchedEffect(nextProgress) {
                if (nextIsPlaying && nextProgress == 1f) nextIsPlaying = false
            }
            val nextCoroutine = rememberCoroutineScope()
            Box(
                modifier = Modifier
                    .weight(nextWeight)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(nextRadius))
                    .semantics { contentDescription = "Следующий трек" }
                    .clickable(interactionSource = next, indication = LocalIndication.current, role = Role.Button) {
                        lastClicked = PlaybackButtonType.NEXT
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        nextCoroutine.launch { nextIsPlaying = true }
                        onNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (nextComposition != null) {
                    LottieAnimation(
                        composition = nextComposition,
                        progress = { nextProgress },
                        modifier = Modifier.size(iconSize),
                        dynamicProperties = skipIconTint(tintNextIcon)
                    )
                } else {
                    Icon(Icons.Default.SkipNext, null, Modifier.size(iconSize), tint = tintNextIcon)
                }
            }
        }
    }
}

@Composable
private fun skipIconTint(color: Color) = rememberLottieDynamicProperties(
    rememberLottieDynamicProperty(
        property = LottieProperty.COLOR_FILTER,
        value = remember(color) {
            android.graphics.PorterDuffColorFilter(color.toArgb(), android.graphics.PorterDuff.Mode.SRC_ATOP)
        },
        keyPath = arrayOf("**")
    )
)
