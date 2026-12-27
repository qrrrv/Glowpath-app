@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class,
    ExperimentalAnimationApi::class, ExperimentalMaterial3Api::class)

package com.musicplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.size.Size as CoilSize
import com.musicplayer.data.Song
import com.musicplayer.ui.components.BottomChromeExtraSpace
import com.musicplayer.ui.components.LocalBottomChromeHeight
import com.musicplayer.ui.components.OptimizedAlbumArt
import com.musicplayer.ui.components.libraryGlass
import com.musicplayer.ui.theme.LocalAppFontFamily
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource
import kotlinx.coroutines.launch

private val AlbumCoverMotion = BoundsTransform { start, end ->
    keyframes {
        durationMillis = 400
        start at 0 using (if (end.top < start.top) ArcMode.ArcAbove else ArcMode.ArcBelow) using FastOutSlowInEasing
        end at 400
    }
}

/** A single shared image travels between its real positions, including the reverse transition. */
@Composable
internal fun SharedTransitionScope.LibraryAlbumCover(
    album: LibraryAlbum, animatedScope: AnimatedVisibilityScope, modifier: Modifier,
) {
    Box(modifier.sharedElement(rememberSharedContentState("cover:${album.key}"),
        animatedVisibilityScope = animatedScope, boundsTransform = AlbumCoverMotion)) {
        Sleeve(album, Modifier.fillMaxSize())
    }
}

@Composable
private fun Sleeve(album: LibraryAlbum, modifier: Modifier) {
    val sleeve = remember(album.title) { AlbumSleeve(album.title) }
    val shape = RoundedCornerShape(10)
    Box(modifier.clip(shape).border(.7.dp, Color.White.copy(alpha = .14f), shape)) {
        if (album.artwork.size <= 1) {
            OptimizedAlbumArt(album.artwork.firstOrNull(), album.title,
                Modifier.fillMaxSize(), CoilSize(720, 720), sleeve)
        } else {
            Column(Modifier.fillMaxSize()) {
                repeat(2) { row ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        repeat(2) { column ->
                            val art = album.artwork[(row * 2 + column) % album.artwork.size]
                            OptimizedAlbumArt(art, album.title,
                                Modifier.weight(1f).fillMaxHeight(), CoilSize(360, 360), sleeve)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SharedTransitionScope.AlbumTile(
    album: LibraryAlbum, listMode: Boolean, actions: AlbumLibraryActions,
    animatedScope: AnimatedVisibilityScope, current: Boolean, playing: Boolean, modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f,
        spring(dampingRatio = 0.85f, stiffness = 500f), label = "albumPress")
    val tileModifier = modifier.fillMaxWidth().testTag("album_tile_${album.key}")
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .semantics { if (current) stateDescription = if (playing) "Сейчас играет" else "На паузе" }
        .combinedClickable(interactionSource = interaction, indication = ripple(), role = Role.Button,
            onClickLabel = "Открыть ${album.title}", onClick = { actions.onOpen(album.key) },
            onLongClickLabel = "Действия с альбомом", onLongClick = { menu = true })

    val options: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.MoreHoriz, "Действия: ${album.title}",
                    modifier = Modifier.size(21.dp), tint = colors.onSurfaceVariant)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Воспроизвести", fontFamily = font) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) }, enabled = album.songs.isNotEmpty(),
                    onClick = { menu = false; actions.onPlay(album.songs, null) })
                DropdownMenuItem(text = { Text("Перемешать", fontFamily = font) },
                    leadingIcon = { Icon(Icons.Rounded.Shuffle, null) }, enabled = album.songs.isNotEmpty(),
                    onClick = { menu = false; actions.onShuffle(album.songs) })
                album.playlist?.let { playlist ->
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Редактировать", fontFamily = font) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menu = false; actions.onEdit(playlist) })
                    DropdownMenuItem(text = { Text("Удалить плейлист", fontFamily = font) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                        onClick = { menu = false; actions.onDelete(playlist) })
                }
            }
        }
    }
    val largeList = listMode && LocalDensity.current.fontScale > 1.3f
    val labels: @Composable ColumnScope.() -> Unit = {
        Text(album.title, fontFamily = font, fontSize = if (listMode) 16.sp else 15.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 19.sp, letterSpacing = (-.2).sp,
            color = if (current) colors.primary else colors.onSurface,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        val count = collectionTrackCount(album.songs.size)
        val subtitle = when {
            album.playlist != null && listMode && !largeList -> "$count  ·  ${collectionDuration(album.duration)}"
            album.playlist != null -> count
            listMode && !largeList -> "${album.artist}  ·  $count"
            else -> album.artist
        }
        Text(subtitle, fontSize = 13.sp, lineHeight = 17.sp, fontFamily = FontFamily.SansSerif,
            color = colors.onSurfaceVariant, maxLines = if (largeList) 2 else 1,
            overflow = TextOverflow.Ellipsis)
    }
    val badge: @Composable BoxScope.() -> Unit = {
        if (current || album.playlist?.isPinned == true) {
            Row(Modifier.align(Alignment.TopStart).padding(if (listMode) 4.dp else 9.dp)
                .clip(CircleShape).background(Color.Black.copy(.62f)).padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (current) Icon(if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                    null, Modifier.size(16.dp), tint = Color.White)
                if (album.playlist?.isPinned == true) Icon(Icons.Rounded.PushPin, "Закреплён",
                    Modifier.size(16.dp), tint = Color.White)
            }
        }
    }
    if (listMode) {
        Row(tileModifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Box {
                LibraryAlbumCover(album, animatedScope, Modifier.size(68.dp))
                badge()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), content = labels)
            options()
        }
    } else {
        Column(tileModifier) {
            Box {
                LibraryAlbumCover(album, animatedScope, Modifier.fillMaxWidth().aspectRatio(1f))
                badge()
                if (album.songs.isNotEmpty()) {
                    // A translucent transport control over the sleeve, no offscreen pass per cell.
                    IconButton(onClick = { actions.onPlay(album.songs, null) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(48.dp)) {
                        Box(Modifier.size(36.dp).clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(Color(0x80282931), Color(0xBC101118))))
                            .border(.85.dp, Color.White.copy(.46f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, "Воспроизвести: ${album.title}",
                                Modifier.size(24.dp), tint = Color.White)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(start = 2.dp, end = 38.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp), content = labels)
                Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp)) { options() }
            }
        }
    }
}

private enum class AlbumSongSort(val label: String) {
    Original("Порядок альбома"), Title("По названию трека"), Duration("По длительности")
}

@Composable
internal fun SharedTransitionScope.AlbumDetailPage(
    album: LibraryAlbum, state: AlbumLibraryState, actions: AlbumLibraryActions,
    isActive: Boolean, animatedScope: AnimatedVisibilityScope,
) {
    val font = LocalAppFontFamily.current
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var searching by rememberSaveable(album.key) { mutableStateOf(false) }
    var query by rememberSaveable(album.key) { mutableStateOf("") }
    var sort by rememberSaveable(album.key) { mutableStateOf(AlbumSongSort.Original) }
    var sortMenu by remember { mutableStateOf(false) }
    var optionsMenu by remember { mutableStateOf(false) }
    val tracks = remember(album.songs, sort) {
        when (sort) {
            AlbumSongSort.Original -> album.songs
            AlbumSongSort.Title -> album.songs.sortedBy { it.displayTitle().lowercase() }
            AlbumSongSort.Duration -> album.songs.sortedBy { it.duration }
        }
    }
    val visibleTracks = remember(tracks, query) {
        tracks.filter { query.isBlank() || it.displayTitle().contains(query.trim(), true) || it.displayArtist().contains(query.trim(), true) }
    }
    val backdrop = rememberRuneBackdrop()
    val coverId = album.playlist?.coverSongId ?: album.songs.firstOrNull()?.id
    val tint by animateColorAsState(
        targetValue = if (album.artwork.isEmpty()) album.sleeveTint()
            else coverId?.let { state.coverColors[it] } ?: colors.primary,
        animationSpec = tween(260), label = "Album light"
    )
    fun closeSearch() {
        searching = false
        query = ""
        focus.clearFocus()
        keyboard?.hide()
    }
    BackHandler(enabled = isActive && searching) { closeSearch() }
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val sameArtist = if (album.playlist == null && album.artist != "Разные исполнители")
        state.albums.filter { it.key != album.key && it.artist == album.artist }.take(6) else emptyList()

    Scaffold(containerColor = colors.surface,
        modifier = Modifier.fillMaxSize().testTag("album_detail_${album.key}"),
        topBar = {
            Box(Modifier.fillMaxWidth().albumBarShade(colors.surface)
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                if (searching) {
                    Row(Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        AlbumQueryField(query, { query = it }, "Название трека", isActive,
                            backdrop, Modifier.weight(1f), "album_track_query")
                        IconButton(onClick = ::closeSearch,
                            modifier = Modifier.size(48.dp).libraryGlass(backdrop, tint)) {
                            Icon(Icons.Rounded.Close, "Закрыть поиск треков")
                        }
                    }
                } else {
                    Row(Modifier.widthIn(max = 680.dp).fillMaxWidth().libraryGlass(backdrop, tint)
                        .padding(horizontal = 3.dp).heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { actions.onOpen(null) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "К альбомам")
                        }
                        Text(if (scrolled) album.title else if (album.playlist != null) "Плейлист" else "Альбом",
                            Modifier.weight(1f), fontFamily = font, fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (album.playlist == null) Spacer(Modifier.width(48.dp))
                        else Box {
                            val playlist = album.playlist
                            IconButton(onClick = { optionsMenu = true }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.MoreHoriz, "Действия с плейлистом")
                            }
                            DropdownMenu(expanded = optionsMenu, onDismissRequest = { optionsMenu = false }) {
                                DropdownMenuItem(text = { Text("Редактировать", fontFamily = font) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = { optionsMenu = false; actions.onEdit(playlist) })
                                DropdownMenuItem(text = { Text("Удалить плейлист", fontFamily = font) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                    onClick = { optionsMenu = false; actions.onDelete(playlist) })
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        // Draw the light behind both the cover and the glass so it has no seam at the list inset.
        Box(Modifier.fillMaxSize().runeSource(backdrop).background(colors.surface)
            .drawWithCache {
                val radius = minOf(size.width * .77f, 325.dp.toPx())
                val glow = Brush.radialGradient(
                    listOf(tint.copy(.46f), tint.copy(0f)),
                    center = Offset(size.width / 2f, padding.calculateTopPadding().toPx() + radius * .42f),
                    radius = radius
                )
                onDrawBehind {
                    if (listState.firstVisibleItemIndex == 0) {
                        drawRect(glow, alpha = (1f - listState.firstVisibleItemScrollOffset / radius).coerceIn(0f, 1f))
                    }
                }
            }
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .consumeWindowInsets(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(state = listState, modifier = Modifier.widthIn(max = 720.dp).fillMaxSize().testTag("album_tracks"),
                contentPadding = PaddingValues(top = padding.calculateTopPadding(),
                    bottom = LocalBottomChromeHeight.current + BottomChromeExtraSpace + 24.dp)) {
                item(key = "hero") {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LibraryAlbumCover(album, animatedScope,
                            Modifier.widthIn(max = 320.dp).fillMaxWidth(.72f).aspectRatio(1f)
                                .testTag("album_hero_cover").shadow(12.dp, RoundedCornerShape(10), clip = false))
                        Spacer(Modifier.height(18.dp))
                        Text(album.title, fontSize = 23.sp, lineHeight = 28.sp, fontFamily = font,
                            fontWeight = FontWeight.Bold, letterSpacing = (-.45).sp, textAlign = TextAlign.Center)
                        if (album.artist.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(album.artist, fontSize = 16.sp, lineHeight = 21.sp, fontFamily = font,
                                color = colors.onSurface, textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("${collectionTrackCount(album.songs.size)}  ·  ${collectionDuration(album.duration)}",
                            fontSize = 13.sp, fontFamily = FontFamily.SansSerif, color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center)
                        album.playlist?.description?.takeIf { it.isNotBlank() }?.let {
                            Spacer(Modifier.height(10.dp))
                            Text(it, style = MaterialTheme.typography.bodyMedium, fontFamily = font,
                                color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.widthIn(max = 396.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val enabled = tracks.isNotEmpty()
                            val secondary = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = tint.copy(alpha = .16f), contentColor = colors.onSurface
                            )
                            FilledTonalIconButton(onClick = { actions.onShuffle(tracks) }, enabled = enabled,
                                colors = secondary, modifier = Modifier.size(52.dp)) {
                                Icon(Icons.Rounded.Shuffle, "Перемешать альбом")
                            }
                            Button(
                                onClick = { actions.onPlay(tracks, null) }, enabled = enabled,
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, "Воспроизвести альбом", Modifier.size(26.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Слушать", fontFamily = font, fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalIconButton(onClick = {
                                if (searching) closeSearch()
                                else {
                                    searching = true
                                    scope.launch { listState.animateScrollToItem(1) }
                                }
                            }, colors = secondary, enabled = enabled, modifier = Modifier.size(52.dp)) {
                                Icon(Icons.Rounded.Search, "Найти трек в альбоме")
                            }
                        }
                    }
                }
                item(key = "track_header") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (query.isBlank()) "Треки" else "Найдено: ${visibleTracks.size}",
                                fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = font,
                                modifier = Modifier.weight(1f))
                            Box {
                                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Порядок треков") }
                                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                    AlbumSongSort.entries.forEach { option ->
                                        DropdownMenuItem(text = { Text(if (option == AlbumSongSort.Original && album.playlist != null)
                                            "Порядок плейлиста" else option.label, fontFamily = font) },
                                            leadingIcon = { if (sort == option) Icon(Icons.Rounded.Check, null) },
                                            onClick = { sort = option; sortMenu = false })
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(visibleTracks, key = { _, song -> "song:${song.id}" }) { index, song ->
                    AlbumTrackRow(song, if (query.isBlank()) index + 1 else tracks.indexOf(song) + 1,
                        state.currentSongId == song.id, state.isPlaying,
                        onClick = { actions.onPlay(tracks, song) }, modifier = Modifier.animateItem())
                }
                if (visibleTracks.isEmpty()) {
                    item(key = "empty_tracks") {
                        AlbumEmptyState(
                            if (query.isNotBlank()) "Такого трека здесь нет" else "В плейлисте пока тихо",
                            if (query.isNotBlank()) "Измените запрос или вернитесь ко всем трекам."
                            else "Добавьте музыку из медиатеки, чтобы слушать её вместе.",
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            if (query.isNotBlank()) "Все треки" else if (album.playlist != null) "Добавить треки" else null,
                            onAction = { if (query.isNotBlank()) query = "" else album.playlist?.let(actions.onEdit) },
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                if (sameArtist.isNotEmpty() && query.isBlank()) {
                    item(key = "related") {
                        Text("Ещё у исполнителя", fontFamily = font, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 12.dp))
                        // Related covers have no shared key, so they cannot steal the return
                        // match from the overview grid.
                        androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(sameArtist.size) { index ->
                                val related = sameArtist[index]
                                Column(Modifier.width(144.dp).clip(MaterialTheme.shapes.medium)
                                    .clickable { actions.onOpen(related.key) }) {
                                    Sleeve(related, Modifier.fillMaxWidth().aspectRatio(1f))
                                    Text(related.title, fontFamily = font, style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumTrackRow(song: Song, index: Int, current: Boolean, playing: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    val color by animateColorAsState(if (current) colors.primary.copy(.12f) else Color.Transparent, tween(180), label = "albumTrack")
    Surface(onClick = onClick, color = color, contentColor = colors.onSurface, shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("album_song_${song.id}")
            .semantics { if (current) stateDescription = if (playing) "Сейчас играет" else "На паузе" }) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                if (current) Icon(if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.Pause, null,
                    tint = colors.primary, modifier = Modifier.size(22.dp))
                else Text(index.toString(), fontFamily = font, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(song.displayTitle(), style = MaterialTheme.typography.bodyLarge, fontFamily = font,
                    fontWeight = FontWeight.SemiBold, color = if (current) colors.primary else colors.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.displayArtist(), fontSize = 13.sp, lineHeight = 17.sp, fontFamily = FontFamily.SansSerif,
                    color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(song.formattedDuration(), style = MaterialTheme.typography.labelMedium, fontFamily = font,
                color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun AlbumEmptyState(
    title: String, message: String, icon: ImageVector, actionLabel: String?, onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    Column(modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 38.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
            AlbumSleeveStack(icon)
        }
        Spacer(Modifier.height(24.dp))
        Text(title, fontFamily = font, fontSize = 21.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(message, modifier = Modifier.widthIn(max = 330.dp), fontSize = 15.sp,
            lineHeight = 21.sp, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            Spacer(Modifier.height(22.dp))
            Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(actionLabel, fontFamily = font)
            }
        }
    }
}

@Composable
private fun AlbumSleeveStack(icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.size(86.dp).graphicsLayer { rotationZ = -16f; translationX = -13.dp.toPx() }
        .background(colors.primary.copy(.25f), shape))
    Box(Modifier.size(86.dp).graphicsLayer { rotationZ = 14f; translationX = 12.dp.toPx() }
        .background(colors.primary.copy(.48f), shape))
    Box(Modifier.size(88.dp).clip(shape).background(Brush.linearGradient(
        listOf(colors.primary, colors.primaryContainer))).border(1.dp, Color.White.copy(.34f), shape),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(42.dp), tint = colors.onPrimary)
    }
}
