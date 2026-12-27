package com.musicplayer.ui.screens

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicplayer.data.Song
import com.musicplayer.ui.components.OptimizedAlbumArt
import com.musicplayer.ui.components.SearchHistoryRow
import com.musicplayer.ui.theme.LocalAppFontFamily
import coil.size.Size as CoilSize

internal data class SearchArtist(val name: String, val cover: Uri?)

/** Only index local metadata. A network query requires an explicit tap or IME action. */
internal fun searchArtists(
    library: List<Song>, names: Map<Long, String>, artwork: Map<Long, Uri>,
): List<SearchArtist> {
    data class Artist(val name: String, var cover: Uri?, var count: Int = 0)
    val index = mutableMapOf<String, Artist>()
    for (song in library) {
        if (song.isHidden) continue
        val name = (names[song.id] ?: song.displayArtist()).trim()
        val key = name.lowercase()
        when (key) {
            "", "unknown", "<unknown>", "неизвестный", "неизвестный исполнитель" -> continue
        }
        val record = index.getOrPut(key) { Artist(name, null) }
        record.count++
        if (record.cover == null) record.cover = artwork[song.id] ?: song.displayAlbumArt()
    }
    return index.values.sortedByDescending { it.count }.map { SearchArtist(it.name, it.cover) }
}

@Composable
internal fun SearchLanding(
    query: String, history: List<String>, artists: List<SearchArtist>, contentPadding: PaddingValues,
    onSearch: (String) -> Unit, onFocusSearch: () -> Unit,
    onRemove: (String) -> Unit, onClearHistory: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    val term = query.trim()
    val matchingHistory = remember(history, term) { history.filter { it.contains(term, ignoreCase = true) } }
    val matchingArtists = remember(artists, term) {
        artists.asSequence().filter { it.name.contains(term, ignoreCase = true) }.take(12).toList()
    }
    val list = rememberLazyListState()
    LaunchedEffect(term) { list.scrollToItem(0) }

    LazyColumn(state = list, contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize().testTag("search_landing")) {
        if (term.isNotEmpty()) {
            item(key = "submit") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large)
                    .clickable(role = Role.Button) { onSearch(term) }
                    .heightIn(min = 60.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Искать «$term»", Modifier.weight(1f), fontFamily = font,
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null,
                        Modifier.size(36.dp).background(colors.primary, CircleShape).padding(7.dp),
                        tint = colors.onPrimary)
                }
            }
        }
        if (matchingArtists.isNotEmpty()) {
            item(key = "artists") {
                Text("Ваши исполнители", modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    fontFamily = font, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                key(term) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                        items(matchingArtists, key = { it.name }) { artist ->
                            Column(Modifier.width(90.dp).clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.Button, onClickLabel = "Найти треки") { onSearch(artist.name) }
                                .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                OptimizedAlbumArt(
                                    artist.cover, artist.name,
                                    Modifier.size(84.dp).border(1.3.dp,
                                        Brush.linearGradient(listOf(colors.primary, colors.primary.copy(.12f),
                                            colors.onSurface.copy(.45f))), CircleShape)
                                        .padding(4.dp).clip(CircleShape),
                                    CoilSize(280, 280), remember(artist.name) { AlbumSleeve(artist.name) }
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(artist.name, textAlign = TextAlign.Center, fontFamily = FontFamily.SansSerif,
                                    fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        if (matchingHistory.isNotEmpty()) {
            item(key = "history") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Недавние запросы", fontFamily = font, fontSize = 19.sp, lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClearHistory) {
                        Text("Очистить", fontSize = 14.sp, fontFamily = FontFamily.SansSerif)
                    }
                }
            }
            items(matchingHistory, key = { "query:$it" }) { item ->
                SearchHistoryRow(item, onClick = { onSearch(item) }, onRemove = { onRemove(item) })
            }
        } else if (term.isBlank() && matchingArtists.isEmpty()) {
            item(key = "first_search") {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    SearchRecord()
                    Text("Найдите свою музыку", Modifier.padding(top = 16.dp), fontFamily = font,
                        fontWeight = FontWeight.Bold, fontSize = 22.sp, textAlign = TextAlign.Center)
                    Text("Введите название трека или имя исполнителя.",
                        Modifier.widthIn(max = 300.dp).padding(vertical = 10.dp), textAlign = TextAlign.Center,
                        fontSize = 15.sp, lineHeight = 21.sp, color = colors.onSurfaceVariant)
                    Button(onClick = onFocusSearch, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                        Text("Начать поиск", fontFamily = font)
                    }
                }
            }
        }
    }
}

/** Grooves and reflected light on the record in the first-use illustration. */
@Composable
private fun SearchRecord() {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.widthIn(max = 244.dp).fillMaxWidth().aspectRatio(1.22f)) {
        scale(size.width / 244f, pivot = Offset.Zero) {
            val disc = Offset(108f, 93f)
            val black = Color(0xFF0C101A)
            val highlight = lerp(accent, Color.White, .42f)
            val reflection = lerp(black, accent, .47f)
            drawCircle(Brush.radialGradient(listOf(accent.copy(.34f), accent.copy(0f)), disc, 112f), 112f, disc)
            drawCircle(Brush.sweepGradient(listOf(black, reflection, black, black,
                reflection, black, black), disc), 83f, disc)
            drawCircle(highlight.copy(.62f), 83f, disc, style = Stroke(.8f))
            repeat(17) { drawCircle(Color.White.copy(.13f), 32f + it * 2.8f, disc, style = Stroke(.65f)) }
            drawCircle(Brush.linearGradient(listOf(highlight, accent),
                Offset(82f, 67f), Offset(134f, 119f)), 30f, disc)
            drawCircle(black.copy(.3f), 23f, disc, style = Stroke(1f))
            drawCircle(black, 5f, disc)
            val lens = Offset(163f, 126f)
            drawLine(Brush.linearGradient(listOf(highlight, accent), lens, Offset(218f, 181f)),
                Offset(193f, 156f), Offset(218f, 181f), 16f, StrokeCap.Round)
            drawCircle(Brush.linearGradient(listOf(highlight.copy(.78f), accent.copy(.17f),
                black.copy(.42f)), Offset(126f, 92f), Offset(186f, 160f)), 43f, lens)
            drawCircle(Brush.linearGradient(listOf(Color.White, accent, highlight),
                Offset(125f, 87f), Offset(198f, 168f)), 43f, lens, style = Stroke(5f))
            drawCircle(Color.White.copy(.42f), 37f, lens, style = Stroke(1f))
        }
    }
}
