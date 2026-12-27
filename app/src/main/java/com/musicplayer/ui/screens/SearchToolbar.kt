package com.musicplayer.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.ui.components.*
import com.musicplayer.ui.theme.LocalAppFontFamily
import dev.liquiddroid.portable.RuneBackdrop
import kotlinx.coroutines.delay

internal enum class SearchFilter(val label: String) {
    All("Все"), NotDownloaded("Не скачано"), Downloaded("Скачано")
}

@Composable
internal fun SearchHeading() {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Поиск", fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Bold,
            fontSize = 26.sp, lineHeight = 34.sp, letterSpacing = (-.6).sp,
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.width(16.dp))
        // A quiet ribbon in the theme colour. Cache the curves even as downloads update.
        Spacer(Modifier.weight(1f).height(42.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val ink = Brush.horizontalGradient(
                0f to colors.primary.copy(0f), .38f to colors.primary.copy(.55f),
                .72f to colors.primary.copy(.96f), 1f to colors.primary.copy(0f)
            )
            val curves = List(13) { index ->
                val t = index / 12f
                Path().apply {
                    moveTo(0f, h * .62f)
                    cubicTo(w * .25f, h * (.22f + t * .9f), w * .3f, h * (1.35f - t * 1.6f),
                        w * .52f, h * (.43f + t * .26f))
                    cubicTo(w * .74f, h * (-.60f + t * 2.26f), w * .74f, h * (1.48f - 1.35f * t),
                        w, h * .46f)
                }
            }
            val stroke = Stroke(.85.dp.toPx(), cap = StrokeCap.Round)
            onDrawBehind {
                curves.forEachIndexed { index, path -> drawPath(path, ink, alpha = .34f + index * .05f, style = stroke) }
            }
        })
    }
}

@Composable
internal fun SearchInput(
    query: String, onChange: (String) -> Unit, onSubmit: () -> Unit, onClear: () -> Unit,
    requester: FocusRequester, focused: Boolean, onFocus: (Boolean) -> Unit,
    activeDownloads: Int, onDownloads: () -> Unit, backdrop: RuneBackdrop,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).libraryGlass(backdrop, colors.primary, focused = focused)
                .heightIn(min = 52.dp).padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val style = MaterialTheme.typography.bodyLarge.copy(
                color = colors.onSurface, letterSpacing = 0.sp, fontFamily = FontFamily.SansSerif
            )
            IconButton(onClick = {
                if (query.isBlank()) requester.requestFocus() else onSubmit()
            }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Search, "Найти музыку",
                    tint = if (query.isNotBlank()) colors.primary else colors.onSurface)
            }
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true,
                textStyle = style, cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.weight(1f).focusRequester(requester)
                    .onFocusChanged { onFocus(it.isFocused) }.testTag("online_query")
                    .semantics { contentDescription = "Трек или исполнитель" },
                decorationBox = { input ->
                    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(
                            if (maxWidth >= 172.dp * LocalDensity.current.fontScale) "Трек или исполнитель" else "Поиск музыки",
                            style = style, color = colors.onSurface.copy(alpha = .84f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        input()
                    }
                }
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Cancel, "Очистить запрос", tint = colors.onSurfaceVariant)
                }
            } else Spacer(Modifier.width(14.dp))
        }
        Box {
            IconButton(
                onClick = onDownloads, modifier = Modifier.size(52.dp)
                    .libraryGlass(backdrop, colors.primary, prominent = activeDownloads > 0)
                    .semantics { if (activeDownloads > 0) stateDescription = "Загружается: $activeDownloads" }
            ) {
                Icon(Icons.Rounded.FileDownload, "Загрузки",
                    tint = if (activeDownloads > 0) colors.onPrimary else colors.onSurface)
            }
            if (activeDownloads > 0) Badge(
                modifier = Modifier.align(Alignment.TopEnd), containerColor = colors.onSurface,
                contentColor = colors.surface
            ) { Text(activeDownloads.toString()) }
        }
    }
}

@Composable
internal fun SearchFilterBar(
    filter: SearchFilter, backdrop: RuneBackdrop, onFilter: (SearchFilter) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val filters = SearchFilter.entries
    val target = (if (rtl) filters.lastIndex - filter.ordinal else filter.ordinal).toFloat()
    val position = animateFloatAsState(target, spring(.76f, 495f), label = "Search filter")
    var travelling by remember { mutableStateOf(false) }
    val lift = animateFloatAsState(if (travelling) 1f else 0f, spring(.74f, 520f), label = "Filter lift")
    LaunchedEffect(target) {
        if (position.value != target) {
            travelling = true
            delay(168)
        }
        travelling = false
    }
    val dark = colors.surface.luminance() < .5f
    val accent = if (dark == (colors.primary.luminance() >= .38f)) colors.primary
        else lerp(colors.primary, colors.onSurface, .44f)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        // At large font scales keep labels readable and the last destination reachable.
        val scroll = maxWidth < 254.dp * LocalDensity.current.fontScale
        val track = if (scroll) Modifier.libraryGlass(backdrop, accent).horizontalScroll(rememberScrollState())
            else Modifier.dockGlass(backdrop, colors.surfaceContainerHigh, accent, filters.size,
                { position.value }, { lift.value })
        Row(Modifier.fillMaxWidth().then(track).padding(horizontal = DockInset).selectableGroup()) {
            filters.forEach { item ->
                val selected = filter == item
                val width = if (scroll) Modifier.widthIn(min = 76.dp) else Modifier.weight(1f)
                Box(
                    width.heightIn(min = 48.dp).clip(CircleShape)
                        .then(if (scroll && selected) Modifier.background(accent.copy(.16f)) else Modifier)
                        .selectable(selected, role = Role.Tab, onClick = { onFilter(item) })
                        .then(if (scroll) Modifier.padding(horizontal = 14.dp) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.label, color = if (selected) accent else colors.onSurface, fontSize = 13.sp,
                        fontFamily = FontFamily.SansSerif, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center, maxLines = 2)
                }
            }
        }
    }
}

@Composable
internal fun SearchSelection(
    size: Int, canDownload: Boolean, onCancel: () -> Unit, onAll: () -> Unit,
    onDownload: () -> Unit, backdrop: RuneBackdrop
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().libraryGlass(backdrop, colors.primary)
        .padding(horizontal = 3.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Close, "Отменить выбор")
        }
        Text("Выбрано: $size", modifier = Modifier.weight(1f), fontFamily = LocalAppFontFamily.current,
            fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        IconButton(onClick = onAll, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.SelectAll, "Выбрать все")
        }
        FilledIconButton(onClick = onDownload, enabled = canDownload) {
            Icon(Icons.Rounded.Download, "Скачать выбранные")
        }
    }
}
