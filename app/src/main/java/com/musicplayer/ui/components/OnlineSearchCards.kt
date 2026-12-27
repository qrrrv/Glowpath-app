@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.musicplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.musicplayer.data.*
import com.musicplayer.ui.screens.AlbumSleeve
import com.musicplayer.ui.screens.OnlineSearchActions
import com.musicplayer.ui.screens.OnlineSearchUiState
import com.musicplayer.ui.theme.LocalAppFontFamily

internal fun onlineTrackCount(count: Int): String {
    val word = when {
        count % 100 in 11..14 -> "треков"
        count % 10 == 1 -> "трек"
        count % 10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$count $word"
}

@Composable
private fun OnlineArtwork(url: String, title: String, modifier: Modifier) {
    val sleeve = remember(title) { AlbumSleeve(title) }
    val shape = RoundedCornerShape(16)
    val cover = modifier.clip(shape).border(.7.dp, Color.White.copy(.12f), shape)
    if (url.isBlank()) {
        Image(sleeve, contentDescription = null, modifier = cover, contentScale = ContentScale.Crop)
    } else {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = cover, placeholder = sleeve, error = sleeve)
    }
}

@Composable
internal fun OnlineTrackCard(
    song: OnlineSong,
    download: DownloadState,
    isSaved: Boolean,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onDownload: () -> Unit,
    onAdd: () -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    inDownloads: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    val title = song.title.ifBlank { "Без названия" }
    val background by animateColorAsState(
        when {
            selected -> colors.primary.copy(.17f)
            isCurrent -> colors.primary.copy(.10f)
            else -> Color.Transparent
        }, tween(180), label = "onlineTrackColor")
    val status = when (download) {
        is DownloadState.Err -> download.message
        DownloadState.Pending -> "В очереди"
        is DownloadState.Progress -> if (download.percent > 0) "Загрузка ${download.percent}%" else "Загрузка…"
        is DownloadState.Done -> if (isSaved) null else "Файл скачан"
        DownloadState.Idle -> if (inDownloads && !isSaved) "Не скачано" else null
    }
    Row(
        modifier.fillMaxWidth().testTag("online_track_${song.downloadUrl}")
            .animateContentSize(tween(190)).clip(RoundedCornerShape(18.dp))
            .background(background)
            .combinedClickable(
                role = if (selectionMode) Role.Checkbox else Role.Button,
                onClickLabel = if (selectionMode) "Изменить выбор" else if (isCurrent && isPlaying) "Приостановить" else "Воспроизвести",
                onClick = onClick, onLongClickLabel = if (onLongClick != null) "Выбрать для загрузки" else null,
                onLongClick = onLongClick,
            )
            .semantics {
                if (selectionMode) this.selected = selected
                if (isCurrent) stateDescription = if (isPlaying) "Сейчас играет" else "На паузе"
            }
            .padding(start = 6.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box {
            OnlineArtwork(song.coverUrl, title, Modifier.size(54.dp))
            if (isCurrent) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(.48f), RoundedCornerShape(16)),
                    contentAlignment = Alignment.Center) {
                    Icon(if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                        null, Modifier.size(26.dp), tint = Color.White)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) colors.primary else colors.onSurface)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(song.artist.ifBlank { "Неизвестный исполнитель" }, modifier = Modifier.weight(1f, fill = false),
                    fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 18.sp,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (song.duration.isNotBlank()) {
                    Text("  ·  ${song.duration}", fontFamily = FontFamily.SansSerif, fontSize = 13.sp,
                        lineHeight = 18.sp, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            if (status != null) {
                Text(status, fontSize = 12.sp, lineHeight = 16.sp, fontFamily = FontFamily.SansSerif,
                    color = if (download is DownloadState.Err) colors.error else colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        } else {
            TrackDownloadButton(title, download, isSaved, onDownload, onAdd, onCancel)
        }
    }
}

@Composable
private fun TrackDownloadButton(
    title: String, download: DownloadState, isSaved: Boolean,
    onDownload: () -> Unit, onAdd: () -> Unit, onCancel: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    when {
        download is DownloadState.Pending || download is DownloadState.Progress -> {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (download is DownloadState.Progress && download.percent > 0) {
                    val progress = animateFloatAsState((download.percent / 100f).coerceIn(0f, 1f),
                        tween(260), label = "Download progress")
                    CircularProgressIndicator(progress = { progress.value }, modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp, trackColor = colors.primary.copy(.18f))
                } else CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                if (onCancel != null) IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, "Отменить загрузку: $title", Modifier.size(18.dp))
                }
            }
        }
        isSaved -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.CheckCircle, "В медиатеке: $title", Modifier.size(24.dp), tint = colors.primary)
        }
        download is DownloadState.Done -> IconButton(onClick = onAdd, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.LibraryAdd, "Добавить в медиатеку: $title")
        }
        else -> IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
            val retry = download is DownloadState.Err
            Icon(if (retry) Icons.Rounded.Refresh else Icons.Rounded.Download,
                if (retry) "Повторить загрузку: $title" else "Скачать: $title",
                modifier = Modifier.size(36.dp).background(colors.onSurface.copy(.08f), CircleShape).padding(7.dp),
                tint = colors.onSurface)
        }
    }
}

@Composable
internal fun SearchHistoryRow(query: String, onClick: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(MaterialTheme.shapes.medium)
        .clickable(role = Role.Button, onClickLabel = "Повторить поиск", onClick = onClick)
        .heightIn(min = 60.dp).padding(start = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.History, null, tint = colors.onSurfaceVariant,
            modifier = Modifier.size(38.dp).background(colors.onSurface.copy(.075f), CircleShape).padding(9.dp))
        Text(query, modifier = Modifier.weight(1f), fontFamily = FontFamily.SansSerif, fontSize = 16.sp,
            fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Close, "Удалить запрос: $query", Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SearchPlaceholderCard() {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHigh))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.fillMaxWidth(0.75f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(colors.surfaceContainerHigh))
            Spacer(Modifier.fillMaxWidth(0.5f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(colors.surfaceContainerHigh))
        }
    }
}

@Composable
internal fun SearchMessage(
    icon: ImageVector, title: String, message: String, contentPadding: PaddingValues,
    actionLabel: String? = null, onAction: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(96.dp).background(Brush.radialGradient(
                    listOf(colors.primary.copy(.24f), colors.primary.copy(.03f))), CircleShape)
                    .border(1.dp, colors.primary.copy(.32f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = colors.primary, modifier = Modifier.size(44.dp))
                }
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    fontFamily = font, textAlign = TextAlign.Center)
                Text(message, modifier = Modifier.widthIn(max = 350.dp), fontSize = 15.sp, lineHeight = 21.sp,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                if (actionLabel != null) Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(actionLabel, fontFamily = font)
                }
            }
        }
    }
}

@Composable
internal fun OnlineDownloadsSheet(state: OnlineSearchUiState, actions: OnlineSearchActions, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    val songs = state.downloadSongs.values.toList().asReversed()
    val active = songs.count { state.isDownloading(it.downloadUrl) }
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Загрузки", fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = font)
                        if (songs.isNotEmpty()) Text(if (active > 0) "Загружается: $active" else onlineTrackCount(songs.size),
                            fontSize = 14.sp, color = colors.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, "Закрыть загрузки")
                    }
                }
            }
            if (songs.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(Icons.Rounded.DownloadForOffline, null, tint = colors.primary, modifier = Modifier.size(56.dp))
                        Text("Загрузок пока нет", fontSize = 20.sp, fontFamily = font, fontWeight = FontWeight.SemiBold)
                        Text("Нажмите на стрелку рядом с треком, чтобы слушать его без интернета.",
                            textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
                        Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("К поиску") }
                    }
                }
            }
            items(songs, key = { it.downloadUrl }) { song ->
                OnlineTrackCard(song, state.downloads[song.downloadUrl] ?: DownloadState.Idle,
                    isSaved = song.downloadUrl in state.savedUrls, inDownloads = true,
                    isCurrent = song.downloadUrl == state.currentUrl, isPlaying = state.isPlaying,
                    onClick = { actions.onPlay(song) }, onDownload = { actions.onDownload(song) },
                    onAdd = { actions.onAdd(song) }, onCancel = { actions.onCancelDownload(song.downloadUrl) })
            }
        }
    }
}

@Composable
internal fun OnlineAlbumResults(albums: List<OnlineAlbumSummary>, onOpen: (OnlineAlbumSummary) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        Text("Альбомы", modifier = Modifier.padding(horizontal = 16.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = font)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(albums, key = { it.albumUrl }) { album ->
                Column(Modifier.width(128.dp).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .clickable(role = Role.Button, onClickLabel = "Открыть альбом") { onOpen(album) }
                    .testTag("online_album_${album.albumUrl}")) {
                    OnlineArtwork(album.coverUrl, album.title, Modifier.fillMaxWidth().aspectRatio(1f))
                    Text(album.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = font,
                        modifier = Modifier.padding(top = 8.dp), lineHeight = 19.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (album.artist.isNotBlank()) Text(album.artist, fontSize = 13.sp, lineHeight = 17.sp,
                        fontFamily = FontFamily.SansSerif, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun OnlineAlbumSheet(
    albumState: OnlineAlbumSheetState, state: OnlineSearchUiState, actions: OnlineSearchActions,
    onDismiss: () -> Unit, onRetry: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colors.surface) {
        Box(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp)) {
            when (albumState) {
                OnlineAlbumSheetState.Hidden -> Unit
                is OnlineAlbumSheetState.Loading -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(albumState.album.title, style = MaterialTheme.typography.headlineSmall, fontFamily = font)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Загружаем треки альбома…", fontFamily = font)
                }
                is OnlineAlbumSheetState.Error -> SearchMessage(Icons.Rounded.CloudOff, "Не удалось открыть альбом",
                    albumState.message, PaddingValues(16.dp), "Повторить", onRetry)
                is OnlineAlbumSheetState.Success -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val detail = albumState.detail
                    item {
                        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OnlineArtwork(detail.coverUrl.ifBlank { albumState.album.coverUrl },
                                detail.title.ifBlank { albumState.album.title }, Modifier.size(180.dp))
                            Text(detail.title.ifBlank { albumState.album.title }, fontSize = 22.sp,
                                fontFamily = font, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text(detail.artist.ifBlank { albumState.album.artist }, style = MaterialTheme.typography.bodyLarge,
                                fontFamily = font, color = colors.onSurfaceVariant)
                            Text(onlineTrackCount(detail.sections.sumOf { it.tracks.size }),
                                style = MaterialTheme.typography.labelLarge, fontFamily = font, color = colors.primary)
                        }
                    }
                    if (detail.description.isNotBlank()) item {
                        Text(detail.description, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium,
                            fontFamily = font, color = colors.onSurfaceVariant)
                    }
                    detail.sections.forEachIndexed { sectionIndex, section ->
                        item(key = "section_$sectionIndex") {
                            Text(section.title.ifBlank { "Треки" }, modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                style = MaterialTheme.typography.titleMedium, fontFamily = font)
                        }
                        itemsIndexed(section.tracks, key = { index, song -> "$sectionIndex-$index-${song.downloadUrl}" }) { _, song ->
                            OnlineTrackCard(song, state.downloads[song.downloadUrl] ?: DownloadState.Idle,
                                isSaved = song.downloadUrl in state.savedUrls, isCurrent = song.downloadUrl == state.currentUrl,
                                isPlaying = state.isPlaying, onClick = { actions.onPlay(song) },
                                onDownload = { actions.onDownload(song) }, onAdd = { actions.onAdd(song) },
                                onCancel = { actions.onCancelDownload(song.downloadUrl) })
                        }
                    }
                }
            }
        }
    }
}
