package com.musicplayer.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.liquiddroid.portable.RuneBackdrop
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val tabs = listOf("Главная", "Альбомы", "Поиск")

private fun tabAt(x: Float, width: Int, rtl: Boolean): Float {
    val progress = (x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
    return ((if (rtl) 1f - progress else progress) * tabs.size - .5f)
        .coerceIn(0f, tabs.lastIndex.toFloat())
}

@Composable
fun AppBottomNavBar(
    pagerState: PagerState,
    backdrop: RuneBackdrop,
    onNavigate: (Int) -> Unit,
) {
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = MaterialTheme.colorScheme
    val accent = if (colors.surface.luminance() < .5f) Color(0xFF55BDFF) else Color(0xFF0062DA)
    val inputs = remember { tabs.map { MutableInteractionSource() } }
    val pressed = inputs.map { it.collectIsPressedAsState().value }.indexOf(true)
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val swiping by pagerState.interactionSource.collectIsDraggedAsState()
    val page = pagerState.targetPage.coerceIn(tabs.indices)
    val finger = dragPosition
    val target = when {
        finger != null -> finger
        pressed >= 0 -> pressed.toFloat()
        swiping -> pagerState.currentPage + pagerState.currentPageOffsetFraction
        else -> page.toFloat()
    }
    val position = animateFloatAsState(
        targetValue = target.coerceIn(0f, tabs.lastIndex.toFloat()),
        animationSpec = if (swiping || finger != null) snap() else spring(.74f, 475f),
        visibilityThreshold = .001f,
        label = "Dock lens position",
    )

    // A quick tap can start and finish between two frames. Keep the optical lift
    // through the first part of the travel, without delaying the actual navigation.
    var pulse by remember { mutableIntStateOf(0) }
    var travelling by remember { mutableStateOf(false) }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        travelling = true
        delay(172)
        travelling = false
    }
    val engaged = travelling || pressed >= 0 || finger != null || swiping
    val lift = animateFloatAsState(
        targetValue = if (engaged) 1f else 0f,
        animationSpec = if (engaged) spring(.68f, 630f) else spring(.67f, 335f),
        label = "Dock lens lift",
    )
    val select by rememberUpdatedState<(Int) -> Unit> { index ->
        pulse++
        if (index != pagerState.currentPage) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        onNavigate(index)
    }

    Row(
        Modifier
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .widthIn(max = 460.dp)
            .fillMaxWidth(.83f)
            .padding(vertical = 4.dp)
            .graphicsLayer {
                scaleX = 1f + .038f * lift.value
                scaleY = 1f + .038f * lift.value
            }
            .dockGlass(
                backdrop = backdrop, surface = colors.surfaceContainerHigh, accent = accent,
                count = tabs.size,
                position = { if (rtl) tabs.lastIndex - position.value else position.value },
                lift = { lift.value },
            )
            .padding(DockInset)
            .selectableGroup()
            .pointerInput(rtl) {
                try {
                    detectHorizontalDragGestures(
                        onDragStart = { dragPosition = tabAt(it.x, size.width, rtl) },
                        onHorizontalDrag = { change, _ ->
                            dragPosition = tabAt(change.position.x, size.width, rtl)
                        },
                        onDragEnd = {
                            val destination = dragPosition?.roundToInt()
                            dragPosition = null
                            if (destination != null) select(destination)
                        },
                        onDragCancel = { dragPosition = null },
                    )
                } finally {
                    dragPosition = null
                }
            },
    ) {
        tabs.forEachIndexed { index, label ->
            val input = inputs[index]
            val focused by input.collectIsFocusedAsState()
            val selected = index == page
            val ink = if (selected) accent else colors.onSurface
            Column(
                Modifier.weight(1f)
                    .heightIn(min = 50.dp)
                    .then(if (focused) Modifier.border(2.dp, accent, CircleShape) else Modifier)
                    .selectable(
                        selected = selected, role = Role.Tab,
                        interactionSource = input, indication = null,
                        onClick = { select(index) },
                    )
                    .padding(vertical = 3.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                TabSymbol(index, ink, selected)
                Spacer(Modifier.height(1.dp))
                Text(
                    text = label, color = ink, fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium, fontSize = 10.5.sp, lineHeight = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TabSymbol(index: Int, ink: Color, selected: Boolean) {
    val stroke = remember { Stroke(1.95f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val home = remember {
        Path().apply {
            moveTo(1f, 12f)
            lineTo(11f, 3f)
            quadraticTo(12f, 2.1f, 13f, 3f)
            lineTo(23f, 12f)
            lineTo(20f, 9.5f)
            lineTo(20f, 19.5f)
            quadraticTo(20f, 21.5f, 18f, 21.5f)
            lineTo(14.4f, 21.5f)
            lineTo(14.4f, 14.5f)
            lineTo(9.6f, 14.5f)
            lineTo(9.6f, 21.5f)
            lineTo(6f, 21.5f)
            quadraticTo(4f, 21.5f, 4f, 19.5f)
            lineTo(4f, 9.5f)
            close()
        }
    }
    Canvas(Modifier.size(24.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            when (index) {
                0 -> {
                    if (selected) drawPath(home, ink)
                    drawPath(home, ink, style = stroke)
                }
                1 -> {
                    drawCircle(ink, 9.5f, Offset(12f, 12f), style = stroke)
                    drawCircle(ink, 3.2f, Offset(12f, 12f), style = stroke)
                    if (selected) drawCircle(ink, 6.3f, Offset(12f, 12f), style = Stroke(5f))
                }
                else -> {
                    drawCircle(ink, 7.5f, Offset(10f, 10f), style = stroke)
                    drawLine(ink, Offset(15.6f, 15.6f), Offset(22f, 22f), 2.25f, StrokeCap.Round)
                }
            }
        }
    }
}
