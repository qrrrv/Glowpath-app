package com.musicplayer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.liquiddroid.portable.RuneBackdrop

@Stable
class LiquidGlassMenuState {
    /** Открыто ли меню. Можно читать и менять напрямую. */
    var expanded by mutableStateOf(false)

    /** Границы кнопки-источника в координатах корня композиции (px). */
    internal var anchor by mutableStateOf(Rect.Zero)

    fun show() { expanded = true }
    fun dismiss() { expanded = false }
    fun toggle() { expanded = !expanded }
}

@Composable
fun rememberLiquidGlassMenuState() = remember { LiquidGlassMenuState() }

/** Повесь на кнопку «…», из которой должно расти меню. */
fun Modifier.liquidGlassAnchor(state: LiquidGlassMenuState): Modifier =
    onGloballyPositioned { state.anchor = it.boundsInRoot() }

data class GlassMenuItem(
    val title: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
    /** Тонкая линия-разделитель над этим пунктом. */
    val dividerAbove: Boolean = false,
    val onClick: () -> Unit,
)

/** Sample the library layer only. Recording the whole Android root here would include the dock. */
@Composable
fun LiquidGlassMenu(
    state: LiquidGlassMenuState,
    backdrop: RuneBackdrop,
    items: List<GlassMenuItem>,
    modifier: Modifier = Modifier,
    menuWidth: Dp = 250.dp,
    cornerRadius: Dp = 28.dp,
    fontFamily: FontFamily? = null,
) {
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val anchor = state.anchor
    val shown = state.expanded && !anchor.isEmpty
    BackHandler(enabled = shown, onBack = state::dismiss)
    val pivot = TransformOrigin(if (rtl) .1f else .9f, .14f)
    AnimatedVisibility(
        visible = shown,
        enter = EnterTransition.None, exit = ExitTransition.None,
        label = "Library menu",
        modifier = modifier.fillMaxSize(),
    ) {
        // Keep the outside tap layer stationary. The menu alone grows out of its anchor.
        val reveal = Modifier.animateEnterExit(
            enter = scaleIn(spring(.73f, 410f), initialScale = .2f, transformOrigin = pivot) + fadeIn(tween(100)),
            exit = scaleOut(tween(175), targetScale = .22f, transformOrigin = pivot) + fadeOut(tween(140)),
        )
        Box(Modifier.fillMaxSize().pointerInput(state) {
            detectTapGestures { state.dismiss() }
        })
        var origin by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .onGloballyPositioned { origin = it.positionInRoot() }) {
            val density = LocalDensity.current
            val width = minOf(maxWidth, menuWidth + 64.dp * (density.fontScale - 1f).coerceIn(0f, 1f))
            val top = with(density) { (anchor.top - origin.y).toDp() }
                .coerceIn(0.dp, (maxHeight - 170.dp).coerceAtLeast(0.dp))
            val left = with(density) { ((if (rtl) anchor.left else anchor.right) - origin.x).toDp() } -
                if (rtl) 0.dp else width
            Column(
                Modifier.align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset(left.coerceIn(0.dp, maxWidth - width).roundToPx(), top.roundToPx()) }
                    .width(width).heightIn(max = maxHeight - top).then(reveal)
                    .testTag("library_menu").semantics {
                        paneTitle = "Меню медиатеки"
                        dismiss { state.dismiss(); true }
                    }
                    .libraryGlass(backdrop, colors.primary, corner = cornerRadius)
                    .clip(RoundedCornerShape(cornerRadius))
                    .verticalScroll(rememberScrollState()).padding(8.dp)
            ) {
                items.forEach { item ->
                    if (item.dividerAbove) Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        .height(1.dp).background(colors.onSurface.copy(.14f)))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .clickable(enabled = shown, role = Role.Button) {
                                state.dismiss()
                                item.onClick()
                            }
                            .heightIn(min = if (item.subtitle != null) 60.dp else 48.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item.icon?.let { Icon(it, null, Modifier.size(21.dp), tint = colors.onSurface) }
                        Column {
                            Text(item.title, color = colors.onSurface, fontSize = 16.sp, lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium, fontFamily = fontFamily)
                            item.subtitle?.let { Text(it, color = colors.onSurfaceVariant,
                                fontSize = 13.sp, fontFamily = fontFamily) }
                        }
                    }
                }
            }
        }
    }
}
