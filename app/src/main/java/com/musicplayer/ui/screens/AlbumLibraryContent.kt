@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)

package com.musicplayer.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.ui.components.BottomChromeExtraSpace
import com.musicplayer.ui.components.LocalBottomChromeHeight
import com.musicplayer.ui.components.dockGlass
import com.musicplayer.ui.components.libraryGlass
import com.musicplayer.ui.theme.LocalAppFontFamily
import dev.liquiddroid.portable.RuneBackdrop
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource
import kotlin.math.roundToInt

/** The overview remains the return destination, with its original scroll position and filters. */
@Composable
internal fun AlbumLibraryContent(
    state: AlbumLibraryState,
    openAlbumKey: String?,
    actions: AlbumLibraryActions,
    isActive: Boolean = true,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(AlbumSort.Title) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val albumsGrid = rememberLazyGridState()
    val playlistsGrid = rememberLazyGridState()
    val openAlbum = (state.albums + state.playlists).firstOrNull { it.key == openAlbumKey }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun releaseInput() { focusManager.clearFocus(); keyboard?.hide() }
    val navigationActions = actions.copy(
        onOpen = { releaseInput(); actions.onOpen(it) },
        onPlay = { queue, song -> releaseInput(); actions.onPlay(queue, song) },
        onShuffle = { releaseInput(); actions.onShuffle(it) },
    )

    LaunchedEffect(openAlbumKey, openAlbum) {
        if (openAlbumKey != null && openAlbum == null) actions.onOpen(null)
        if (openAlbum?.playlist != null) tab = 1
    }
    // This tab is precomposed by the pager; it must not intercept Back in another tab.
    BackHandler(enabled = isActive && openAlbum != null) { navigationActions.onOpen(null) }

    SharedTransitionLayout(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).testTag("album_library")) {
        AnimatedContent(
            targetState = openAlbum,
            contentKey = { it?.key ?: "overview" },
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val direction = if (targetState == null) -1 else 1
                (fadeIn(tween(220, 90)) + slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { direction * it / 12 })
                    .togetherWith(fadeOut(tween(120)) +
                        slideOutHorizontally(tween(380, easing = FastOutSlowInEasing)) { -direction * it / 12 })
                    .using(SizeTransform(clip = false))
            },
            label = "albumNavigation",
        ) { album ->
            if (album == null) {
                AlbumOverview(
                    state, navigationActions, tab, listMode, sort, query, searching, isActive && openAlbum == null,
                    gridState = if (tab == 0) albumsGrid else playlistsGrid,
                    onTab = {
                        if (tab != it) query = ""
                        tab = it
                        if (it == 1 && sort == AlbumSort.Artist) sort = AlbumSort.Title
                        focusManager.clearFocus(); keyboard?.hide()
                    },
                    onListMode = { listMode = !listMode }, onSort = { sort = it },
                    onQuery = { query = it },
                    onSearching = {
                        searching = it
                        if (!it) { query = ""; focusManager.clearFocus(); keyboard?.hide() }
                    },
                    animatedScope = this@AnimatedContent,
                )
            } else {
                AlbumDetailPage(album, state, navigationActions, isActive && openAlbum?.key == album.key, this@AnimatedContent)
            }
        }
    }
}

@Composable
private fun SharedTransitionScope.AlbumOverview(
    state: AlbumLibraryState,
    actions: AlbumLibraryActions,
    tab: Int,
    listMode: Boolean,
    sort: AlbumSort,
    query: String,
    searching: Boolean,
    isActive: Boolean,
    gridState: LazyGridState,
    onTab: (Int) -> Unit,
    onListMode: () -> Unit,
    onSort: (AlbumSort) -> Unit,
    onQuery: (String) -> Unit,
    onSearching: (Boolean) -> Unit,
    animatedScope: AnimatedVisibilityScope,
) {
    val colors = MaterialTheme.colorScheme
    val backdrop = rememberRuneBackdrop()
    val entries = if (tab == 0) state.albums else state.playlists
    val visible = remember(entries, query, sort) { entries.filteredAndSorted(query, sort) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val bottomSpace = LocalBottomChromeHeight.current + BottomChromeExtraSpace
    val cellWidth = if (LocalDensity.current.fontScale > 1.4f) 174.dp else 136.dp
    BackHandler(enabled = isActive && searching) {
        onSearching(false); focus.clearFocus(); keyboard?.hide()
    }

    Scaffold(
        containerColor = colors.surface,
        topBar = {
            Column(
                Modifier.fillMaxWidth().albumBarShade(colors.surface)
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlbumTabs(tab, onTab, backdrop, Modifier.weight(1f))
                    IconButton(onClick = { onSearching(!searching) },
                        modifier = Modifier.size(52.dp).libraryGlass(backdrop, colors.primary)) {
                        Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search,
                            if (searching) "Закрыть поиск альбомов" else "Найти альбом или плейлист")
                    }
                }
                AnimatedVisibility(searching, enter = expandVertically(tween(220)) + fadeIn(),
                    exit = shrinkVertically(tween(180)) + fadeOut()) {
                    AlbumQueryField(query, onQuery,
                        if (tab == 0) "Название или исполнитель" else "Название плейлиста", isActive,
                        backdrop, Modifier.widthIn(max = 620.dp).padding(top = 10.dp), "album_query")
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().runeSource(backdrop).background(colors.surface)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .consumeWindowInsets(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            LazyVerticalGrid(
                columns = if (listMode) GridCells.Fixed(1) else GridCells.Adaptive(cellWidth),
                state = gridState,
                modifier = Modifier.widthIn(max = if (listMode) 720.dp else 1000.dp)
                    .fillMaxSize().testTag("album_grid"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding() + 4.dp, bottom = bottomSpace + 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(if (listMode) 4.dp else 14.dp),
            ) {
                if (entries.isNotEmpty()) {
                    item(key = "controls", span = { GridItemSpan(maxLineSpan) }) {
                        AlbumControls(tab, visible, query, sort, onSort, listMode, onListMode, actions)
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        AlbumEmptyState(
                            title = when {
                                query.isNotBlank() -> "Ничего не найдено"
                                tab == 1 -> "Соберите первый плейлист"
                                else -> "Здесь будут ваши альбомы"
                            },
                            message = when {
                                query.isNotBlank() -> "Попробуйте другое название или имя исполнителя."
                                tab == 1 -> "Выберите треки из медиатеки и добавьте свою обложку."
                                else -> "Добавьте музыку в медиатеку. Треки с названием альбома появятся здесь автоматически."
                            },
                            icon = if (tab == 1) Icons.AutoMirrored.Rounded.QueueMusic else Icons.Rounded.Album,
                            actionLabel = if (query.isNotBlank()) "Сбросить поиск" else "Создать плейлист",
                            onAction = { if (query.isNotBlank()) onQuery("") else actions.onCreate() },
                        )
                    }
                }
                items(visible, key = { it.key }) { album ->
                    val current = state.currentSongId != null && album.songs.any { it.id == state.currentSongId }
                    AlbumTile(album, listMode, actions, animatedScope, current, state.isPlaying, Modifier.animateItem())
                }
            }
        }
    }
}

internal fun Modifier.albumBarShade(surface: Color) = drawWithCache {
    val fade = Brush.verticalGradient(listOf(surface, surface.copy(alpha = 0f)),
        startY = (size.height - 54.dp.toPx()).coerceAtLeast(0f), endY = size.height)
    onDrawBehind { drawRect(fade) }
}

/** Two stationary touch targets. Only the optical thumb follows the drag. */
@Composable
internal fun AlbumTabs(tab: Int, onTab: (Int) -> Unit, backdrop: RuneBackdrop, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    val inputs = remember { List(2) { MutableInteractionSource() } }
    val held = inputs.map { it.collectIsPressedAsState().value }.any { it }
    var drag by remember { mutableStateOf<Float?>(null) }
    var travelling by remember { mutableStateOf(false) }
    val finger = drag
    val position = animateFloatAsState(finger ?: tab.toFloat(),
        if (finger == null) spring(.74f, 495f) else snap(),
        visibilityThreshold = .001f, label = "Segment position")
    val raised = held || finger != null || travelling
    val lift = animateFloatAsState(if (raised) 1f else 0f,
        if (raised) spring(.75f, 600f) else spring(.72f, 370f), label = "Segment lift")
    LaunchedEffect(tab) {
        if (position.value != tab.toFloat()) {
            travelling = true
            kotlinx.coroutines.delay(168)
        }
        travelling = false
    }
    val select by rememberUpdatedState<(Int) -> Unit> { index ->
        if (index != tab) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        onTab(index)
    }
    BoxWithConstraints(modifier) {
        val iconsOnly = maxWidth < 202.dp * LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth().testTag("album_segments").dockGlass(
            backdrop, colors.surfaceContainerHigh, colors.onSurface, 2,
            { if (rtl) 1f - position.value else position.value }, { lift.value }, segments = true
        ).selectableGroup().pointerInput(rtl) {
            fun indexAt(x: Float): Float {
                val relative = x / size.width.coerceAtLeast(1)
                return ((if (rtl) 1f - relative else relative) * 2f - .5f).coerceIn(0f, 1f)
            }
            // Consume horizontal movement here, before the enclosing library pager.
            // Commit only on release so cancelling never clears search or swaps lists.
            try {
                detectHorizontalDragGestures(
                    onDragStart = { drag = indexAt(it.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        drag = indexAt(change.position.x)
                    },
                    onDragCancel = { drag = null },
                    onDragEnd = {
                        val destination = drag?.roundToInt()
                        drag = null
                        if (destination != null) select(destination)
                    },
                )
            } finally {
                drag = null
            }
        }) {
            listOf("Альбомы", "Плейлисты").forEachIndexed { index, label ->
                val selected = index == tab
                val ink = if (index == (finger?.roundToInt() ?: tab)) Color(0xFF101012) else colors.onSurface
                val focused by inputs[index].collectIsFocusedAsState()
                Box(
                    Modifier.weight(1f).heightIn(min = 52.dp).testTag("album_tab_$index")
                        .then(if (focused) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
                        .selectable(selected, role = Role.Tab, interactionSource = inputs[index],
                            indication = null, onClick = { select(index) }),
                    contentAlignment = Alignment.Center
                ) {
                    if (iconsOnly) {
                        Icon(if (index == 0) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic, label, tint = ink)
                    } else {
                        Text(label, color = ink, fontSize = 14.sp, fontFamily = FontFamily.SansSerif,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumControls(
    tab: Int, visible: List<LibraryAlbum>, query: String, sort: AlbumSort, onSort: (AlbumSort) -> Unit,
    listMode: Boolean, onListMode: () -> Unit, actions: AlbumLibraryActions
) {
    val colors = MaterialTheme.colorScheme
    var showSort by remember { mutableStateOf(false) }
    val largeText = LocalDensity.current.fontScale > 1.3f
    val title = if (query.isNotBlank()) "Найдено: ${visible.size}" else collectionCount(visible.size, tab == 1)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button) { showSort = true }
                .semantics {
                    contentDescription = if (tab == 0) "Сортировка альбомов" else "Сортировка плейлистов"
                    stateDescription = sort.label
                },
                verticalArrangement = Arrangement.Center) {
                Text(title, fontFamily = LocalAppFontFamily.current, fontSize = 21.sp, lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp, color = colors.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val sortLabel = if (!largeText) sort.label else when (sort) {
                        AlbumSort.Title -> "Название"
                        AlbumSort.Artist -> "Артист"
                        AlbumSort.Tracks -> "Треки"
                    }
                    Text(sortLabel, fontSize = 13.sp, fontFamily = FontFamily.SansSerif, lineHeight = 18.sp,
                        modifier = Modifier.weight(1f, fill = false), color = colors.onSurfaceVariant)
                    Icon(Icons.Rounded.ExpandMore, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                AlbumSort.entries.filter { tab == 0 || it != AlbumSort.Artist }.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) },
                        leadingIcon = { if (sort == option) Icon(Icons.Rounded.Check, null) },
                        onClick = { onSort(option); showSort = false })
                }
            }
        }
        IconButton(onClick = onListMode, modifier = Modifier.size(48.dp)) {
            Icon(if (listMode) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                if (listMode) "Показать сеткой" else "Показать списком")
        }
        IconButton(onClick = { actions.onShuffle(visible.flatMap { it.songs }.distinctBy { it.uri }) },
            enabled = visible.any { it.songs.isNotEmpty() }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Shuffle, "Перемешать все")
        }
        FilledIconButton(onClick = actions.onCreate, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Add, "Создать плейлист")
        }
    }
}

@Composable
internal fun AlbumQueryField(
    query: String, onQuery: (String) -> Unit, placeholder: String, isActive: Boolean,
    backdrop: RuneBackdrop, modifier: Modifier, tag: String,
) {
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (isActive) requester.requestFocus() }
    LaunchedEffect(isActive, focused) {
        if (!isActive && focused) { focus.clearFocus(); keyboard?.hide() }
    }
    Row(modifier.fillMaxWidth().libraryGlass(backdrop, colors.primary, focused = focused)
        .padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
            modifier = Modifier.weight(1f).focusRequester(requester)
                .onFocusChanged { focused = it.hasFocus }.testTag(tag)
                .semantics { contentDescription = placeholder },
            decorationBox = { input ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(placeholder, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
            }
        )
        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Close, "Очистить фильтр")
        }
    }
}
