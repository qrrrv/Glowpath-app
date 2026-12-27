package com.musicplayer.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.ui.components.libraryGlass
import com.musicplayer.ui.theme.LocalAppFontFamily
import dev.liquiddroid.portable.RuneBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsHeader(
    backdrop: RuneBackdrop, query: String, onQuery: (String) -> Unit, focused: Boolean, onFocus: (Boolean) -> Unit,
    onBack: () -> Unit, onTheme: () -> Unit, compact: Boolean, wide: Boolean, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val inline = compact || wide
    Box(Modifier.fillMaxWidth().albumBarShade(colors.surface)
        .windowInsetsPadding(TopAppBarDefaults.windowInsets), contentAlignment = Alignment.TopCenter) {
        Column(modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // A custom font can be considerably wider than the built-in typeface.
                val title = "Настройки"
                val large = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold, fontFamily = LocalAppFontFamily.current, letterSpacing = (-.5).sp)
                val small = large.copy(fontSize = 21.sp, lineHeight = 26.sp)
                val measure = rememberTextMeasurer()
                val density = LocalDensity.current
                fun fits(style: TextStyle, room: Dp) =
                    measure.measure(title, style, maxLines = 1).size.width <= with(density) { room.roundToPx() }
                val withShortcut = maxWidth - 48.dp - 74.dp - 24.dp
                val shortcut = wide || (!compact && fits(small, withShortcut))
                val titleRoom = when {
                    wide -> (withShortcut - 12.dp) / 2.45f
                    shortcut -> withShortcut
                    else -> maxWidth - 60.dp
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)
                        .libraryGlass(backdrop, colors.primary)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = colors.onSurface)
                    }
                    if (!compact || wide) {
                        Text(title, modifier = Modifier.weight(1f).semantics { heading() },
                            style = if (fits(large, titleRoom)) large else small, color = colors.onSurface)
                    }
                    if (inline) SettingsQuery(backdrop, query, onQuery, focused, onFocus,
                        Modifier.weight(if (wide) 1.45f else 1f))
                    if (shortcut) ThemeShortcut(backdrop, onTheme)
                }
            }
            if (!inline) SettingsQuery(backdrop, query, onQuery, focused, onFocus, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ThemeShortcut(backdrop: RuneBackdrop, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.width(74.dp).height(48.dp).libraryGlass(backdrop, colors.primary)
            .semantics { contentDescription = "Открыть темы"; role = Role.Button },
        onClick = onClick, color = androidx.compose.ui.graphics.Color.Transparent,
        shape = androidx.compose.foundation.shape.CircleShape,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(46.dp, 24.dp)) {
                val r = size.height * .42f
                listOf(colors.tertiary, colors.secondary, colors.primary).forEachIndexed { index, color ->
                    val center = Offset(size.width / 2 + (index - 1) * 12.dp.toPx(), size.height / 2)
                    drawCircle(colors.surface, r + 1.25.dp.toPx(), center)
                    drawCircle(color, r, center)
                }
            }
        }
    }
}

@Composable
private fun SettingsQuery(
    backdrop: RuneBackdrop, query: String, onQuery: (String) -> Unit, focused: Boolean,
    onFocus: (Boolean) -> Unit, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.SansSerif,
        color = colors.onSurface, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    BasicTextField(
        value = query, onValueChange = onQuery, textStyle = style, singleLine = true,
        cursorBrush = SolidColor(colors.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
        modifier = modifier.libraryGlass(backdrop, colors.primary, focused = focused)
            .onFocusChanged { onFocus(it.isFocused) }.testTag("settings_query")
            .semantics { contentDescription = "Поиск настроек" },
        decorationBox = { input ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Search, null, Modifier.size(23.dp),
                    tint = if (focused) colors.primary else colors.onSurfaceVariant)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Поиск настроек", style = style, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, "Очистить поиск")
                    }
                }
            }
        },
    )
}
