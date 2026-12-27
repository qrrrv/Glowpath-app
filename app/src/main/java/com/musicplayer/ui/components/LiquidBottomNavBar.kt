package com.musicplayer.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.ui.theme.LocalAppFontFamily
import dev.liquiddroid.portable.RuneBackdrop
import dev.liquiddroid.portable.runeGlass
import kotlin.math.abs
import kotlin.math.roundToInt

private data class DockTab(val label: String, val icon: ImageVector, val activeIcon: ImageVector = icon)

private val tabs = listOf(
    DockTab("Главная", Icons.Outlined.Home, Icons.Filled.Home),
    DockTab("Альбомы", Icons.Outlined.Album, Icons.Filled.Album),
    DockTab("Поиск", Icons.Rounded.Search),
)

private fun tabAt(x: Float, width: Int, rtl: Boolean): Float {
    val progress = (x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
    return ((if (rtl) 1f - progress else progress) * tabs.size - .5f)
        .coerceIn(0f, tabs.lastIndex.toFloat())
}

/** Both lenses sample the pager directly. The icons, labels and mini-player stay sharp. */
@Composable
fun AppBottomNavBar(
    pagerState: PagerState,
    backdrop: RuneBackdrop,
    onNavigate: (Int) -> Unit,
) {
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    val blue = if (dark) Color(0xFF80CEFF) else Color(0xFF005BC8)
    val inputs = remember { tabs.map { MutableInteractionSource() } }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val swiping by pagerState.interactionSource.collectIsDraggedAsState()
    val page = pagerState.targetPage.coerceIn(tabs.indices)
    val finger = dragPosition
    val target = when {
        finger != null -> finger
        swiping -> pagerState.currentPage + pagerState.currentPageOffsetFraction
        else -> page.toFloat()
    }
    val position by animateFloatAsState(
        targetValue = target.coerceIn(0f, tabs.lastIndex.toFloat()),
        animationSpec = if (swiping || finger != null) snap() else spring(.73f, 510f),
        label = "Dock lens position",
    )
    val lift by animateFloatAsState(
        targetValue = if (finger != null || pressedIndex >= 0) 1f else 0f,
        animationSpec = spring(.64f, 540f),
        label = "Dock lens lift",
    )
    val select by rememberUpdatedState<(Int) -> Unit> { index ->
        if (index != pagerState.currentPage) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
        onNavigate(index)
    }

    Box(
        Modifier
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .widthIn(max = 448.dp)
            .fillMaxWidth(.86f)
            .padding(vertical = 3.dp)
    ) {
        // The large, frosted capsule sits under the clearer, moving lens.
        Box(
            Modifier.matchParentSize()
                .shadow(10.dp, CircleShape, clip = false)
                .runeGlass(
                    backdrop, CircleShape,
                    tint = colors.surfaceContainerHigh.copy(alpha = if (dark) .62f else .68f),
                    fallback = colors.surfaceContainerHigh,
                    blur = 13.dp,
                )
                .background(Brush.verticalGradient(listOf(
                    Color.White.copy(alpha = if (dark) .09f else .24f),
                    Color.Transparent,
                    Color.Black.copy(alpha = .035f),
                )))
        )

        BoxWithConstraints(
            Modifier.padding(4.dp).fillMaxWidth()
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
                }
        ) {
            val tabWidth = maxWidth / tabs.size
            val lensFill = if (dark) Color.White else Color.Black
            val lensTint = lerp(colors.surface, lensFill, if (dark) .16f else .10f)
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.width(tabWidth).fillMaxHeight()
                        .offset { IntOffset((position * tabWidth.toPx()).roundToInt(), 0) }
                        .graphicsLayer {
                            val stretch = abs(position - position.roundToInt()).coerceAtMost(.5f) * 2f
                            scaleX = 1f + .12f * stretch + .08f * lift
                            scaleY = 1f - .04f * stretch + .13f * lift
                        }
                        .runeGlass(
                            backdrop, CircleShape, tint = lensTint.copy(alpha = .74f),
                            fallback = lensTint, blur = 8.dp,
                        )
                        .background(Brush.linearGradient(listOf(
                            Color.White.copy(alpha = .13f),
                            Color.Transparent,
                            blue.copy(alpha = .065f),
                        )))
                )
            }

            Row(Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, tab ->
                    val input = inputs[index]
                    val pressed by input.collectIsPressedAsState()
                    val focused by input.collectIsFocusedAsState()
                    LaunchedEffect(pressed) {
                        if (pressed) pressedIndex = index
                        else if (pressedIndex == index) pressedIndex = -1
                    }
                    val selected = index == page
                    val weight = (1f - abs(position - index)).coerceIn(0f, 1f)
                    val ink = lerp(colors.onSurface, blue, weight)
                    Column(
                        Modifier.weight(1f)
                            .heightIn(min = 54.dp)
                            .then(if (focused) Modifier.border(2.dp, blue, CircleShape) else Modifier)
                            .selectable(
                                selected = selected, role = Role.Tab,
                                interactionSource = input, indication = null,
                                onClick = { select(index) },
                            )
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (weight > .5f) tab.activeIcon else tab.icon,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(25.dp).graphicsLayer {
                                val zoom = 1f + weight * (.045f + .09f * lift)
                                scaleX = zoom
                                scaleY = zoom
                            },
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label, color = ink, fontFamily = LocalAppFontFamily.current,
                            fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
