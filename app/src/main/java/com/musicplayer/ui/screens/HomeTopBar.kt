package com.musicplayer.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.data.SortOrder
import com.musicplayer.data.TopBarSettings
import com.musicplayer.ui.components.LiquidGlassMenuState
import com.musicplayer.ui.components.libraryGlass
import com.musicplayer.ui.components.liquidGlassAnchor
import com.musicplayer.ui.theme.LocalAppFontFamily
import dev.liquiddroid.portable.RuneBackdrop
import kotlin.math.roundToInt

private fun pluralTracks(count: Int): String = when {
    count % 100 in 11..19 -> "треков"
    count % 10 == 1       -> "трек"
    count % 10 in 2..4    -> "трека"
    else                  -> "треков"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeTopBar(
    topBar: TopBarSettings,
    backdrop: RuneBackdrop,
    coverColor: Color?,
    sortOrder: SortOrder,
    onSort: () -> Unit,
    onShuffle: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    isSearching: Boolean,
    isSelectionMode: Boolean,
    selectedCount: Int,
    sortedSongsCount: Int,
    searchResultsCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onSearchClose: () -> Unit,
    onClearSearch: () -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    menuState: LiquidGlassMenuState,
) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        coverColor?.let { lerp(colors.primary, it, .56f) } ?: colors.primary,
        tween(380), label = "Library cover tint"
    )
    val sort = librarySortOptions.first { it.order == sortOrder }.title
    val showResults = isSearching && searchQuery.isNotBlank()
    val scroll = scrollBehavior.state
    LaunchedEffect(isSearching, isSelectionMode) {
        if (isSearching || isSelectionMode) scroll.heightOffset = 0f
    }

    // Fade the actual list out under the status bar. The lenses read the unshaded page.
    Box(
        Modifier.fillMaxWidth().drawWithCache {
            val bottom = size.height
            val veil = Brush.verticalGradient(
                listOf(colors.surface, colors.surface.copy(alpha = 0f)),
                startY = (bottom - (if (showResults) 10.dp else 52.dp).toPx()).coerceAtLeast(0f),
                endY = bottom,
            )
            val glow = Brush.radialGradient(
                listOf(tint.copy(alpha = .14f), tint.copy(alpha = 0f)),
                center = Offset(size.width * .86f, 0f),
                radius = minOf(size.width * .74f, bottom).coerceAtLeast(1f)
            )
            onDrawBehind {
                drawRect(veil)
                drawRect(glow)
            }
        },
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .widthIn(max = 720.dp).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            AnimatedContent(
                targetState = isSelectionMode,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) },
                label = "Library selection"
            ) { selecting ->
                if (selecting) {
                    Row(
                        Modifier.fillMaxWidth().libraryGlass(backdrop, tint)
                            .padding(horizontal = 3.dp).heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClearSelection, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, "Отменить выбор")
                        }
                        Text(
                            "Выбрано: $selectedCount", Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
                        )
                        IconButton(onClick = onSelectAll, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.SelectAll, "Выбрать все")
                        }
                        IconButton(onClick = onDeleteSelected, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "Удалить выбранные треки", tint = colors.error)
                        }
                    }
                } else {
                    Column {
                        AnimatedVisibility(
                            visible = !isSearching,
                            enter = expandVertically(tween(240)) + fadeIn(tween(170)),
                            exit = shrinkVertically(tween(210)) + fadeOut(tween(110))
                        ) {
                            Row(
                                Modifier.fillMaxWidth().clipToBounds()
                                    .layout { measurable, constraints ->
                                        val row = measurable.measure(constraints)
                                        val y = scroll.heightOffset.roundToInt().coerceIn(-row.height, 0)
                                        layout(row.width, row.height + y) {
                                            if (y > -row.height) row.placeRelative(0, y)
                                        }
                                    }
                                    // Set the limit on the first measure, before any scroll gesture.
                                    .onSizeChanged { scroll.heightOffsetLimit = -it.height.toFloat() }
                                    .graphicsLayer {
                                        alpha = (1f - 1.65f * scroll.collapsedFraction).coerceIn(0f, 1f)
                                    }
                                    .padding(bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LibraryHeading(
                                    topBar, sortedSongsCount, sort,
                                    Modifier.weight(1f).padding(end = 10.dp)
                                )
                                GlassAction(
                                    backdrop, tint, Icons.Rounded.MoreHoriz, "Меню медиатеки",
                                    modifier = Modifier.liquidGlassAnchor(menuState),
                                    onClick = menuState::toggle
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LibrarySearch(
                                backdrop, tint, sort, searchQuery, isSearching, onSearchQueryChange,
                                onSearchFocusChange, onSearchClose, onClearSearch, onSort,
                                Modifier.weight(1f)
                            )
                            AnimatedVisibility(
                                visible = !isSearching && sortedSongsCount > 0,
                                enter = expandHorizontally(tween(210)) + fadeIn(tween(150)),
                                exit = shrinkHorizontally(tween(190)) + fadeOut(tween(100)),
                            ) {
                                GlassAction(
                                    backdrop, tint, Icons.Rounded.Shuffle, "Перемешать",
                                    modifier = Modifier.padding(start = 10.dp),
                                    prominent = true, onClick = onShuffle
                                )
                            }
                        }
                        AnimatedVisibility(visible = showResults) {
                            Text(
                                "Найдено: $searchResultsCount ${pluralTracks(searchResultsCount)}",
                                modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeading(settings: TopBarSettings, count: Int, sort: String, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = settings.titleText.ifBlank { "Медиатека" },
            modifier = Modifier.semantics { heading() },
            fontFamily = LocalAppFontFamily.current,
            fontWeight = when (settings.titleWeight) {
                1 -> FontWeight.ExtraBold
                2 -> FontWeight.Medium
                else -> FontWeight.Bold
            },
            fontSize = settings.titleSize.sp,
            fontStyle = if (settings.titleItalic) FontStyle.Italic else FontStyle.Normal,
            letterSpacing = settings.titleLetterSpacing.sp, lineHeight = (settings.titleSize * 1.18f).sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurface
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (settings.showSongCount) {
                Canvas(Modifier.size(16.dp)) {
                    val unit = size.width / 16f
                    listOf(4f, 9f, 14f, 7f, 4f).forEachIndexed { i, h ->
                        val x = (1.4f + 3.3f * i) * unit
                        drawLine(
                            colors.primary, Offset(x, center.y - h * unit / 2),
                            Offset(x, center.y + h * unit / 2), 1.9f * unit, StrokeCap.Round
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }
            val countLabel = if (settings.showSongCount) {
                "${settings.songCountPrefix}$count ${pluralTracks(count)}"
            } else ""
            Text(
                text = if (countLabel.isEmpty()) sort else "$countLabel  ·  $sort",
                color = colors.onSurfaceVariant, fontSize = settings.subtitleSize.coerceAtLeast(13f).sp,
                style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.SansSerif,
                lineHeight = (settings.subtitleSize.coerceAtLeast(13f) * 1.25f).sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GlassAction(
    backdrop: RuneBackdrop, tint: Color, icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String, modifier: Modifier, prominent: Boolean = false, onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .90f else 1f, spring(.62f, 520f), label = "Glass action"
    )
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick, interactionSource = source,
        modifier = modifier.size(if (prominent) 52.dp else 48.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .libraryGlass(backdrop, tint, prominent)
    ) {
        Icon(
            icon, label, tint = if (prominent) colors.onPrimary else colors.onSurface,
            modifier = Modifier.size(if (prominent) 24.dp else 26.dp)
        )
    }
}

@Composable
private fun LibrarySearch(
    backdrop: RuneBackdrop, tint: Color, sort: String, query: String, searching: Boolean,
    onQuery: (String) -> Unit, onFocus: (Boolean) -> Unit, onClose: () -> Unit,
    onClear: () -> Unit, onSort: () -> Unit, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.libraryGlass(backdrop, tint, focused = focused)
            .heightIn(min = 52.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (searching) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Закрыть поиск", tint = colors.onSurface)
            }
        }
        val textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = colors.onSurface, fontFamily = FontFamily.SansSerif, letterSpacing = 0.sp,
        )
        BasicTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            textStyle = textStyle, cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focus.clearFocus()
            }),
            modifier = Modifier.weight(1f)
                .semantics { contentDescription = "Поиск в медиатеке" }
                .onFocusChanged {
                    focused = it.isFocused
                    onFocus(it.isFocused)
                },
            decorationBox = { input ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!searching) {
                        Icon(
                            Icons.Rounded.Search, null, tint = colors.onSurface,
                            modifier = Modifier.padding(start = 14.dp, end = 10.dp).size(22.dp)
                        )
                    }
                    BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                if (maxWidth >= 148.dp * LocalDensity.current.fontScale) "Поиск в медиатеке" else "Поиск",
                                style = textStyle, color = colors.onSurface.copy(alpha = .86f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        input()
                    }
                }
            }
        )
        if (!searching) {
            VerticalDivider(Modifier.height(20.dp), color = colors.onSurface.copy(alpha = .19f))
            IconButton(onClick = onSort, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Sort, "Сортировка", Modifier.semantics { stateDescription = sort },
                    tint = colors.onSurface)
            }
        } else if (query.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Cancel, "Очистить запрос", tint = colors.onSurface)
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
    }
}
