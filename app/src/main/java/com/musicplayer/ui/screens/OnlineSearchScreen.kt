@file:OptIn(ExperimentalMaterial3Api::class)

package com.musicplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.musicplayer.data.*
import com.musicplayer.ui.components.*
import com.musicplayer.ui.theme.LocalAppFontFamily
import com.musicplayer.viewmodel.MusicViewModel
import com.musicplayer.viewmodel.OnlineSearchViewModel
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class OnlineSearchUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val result: OnlineSearchState = OnlineSearchState.Idle,
    val history: List<String> = emptyList(),
    val downloads: Map<String, DownloadState> = emptyMap(),
    val downloadSongs: Map<String, OnlineSong> = emptyMap(),
    val savedUrls: Set<String> = emptySet(),
    val currentUrl: String? = null,
    val isPlaying: Boolean = false,
    val artists: List<SearchArtist> = emptyList(),
) {
    fun isDownloaded(url: String) = url in savedUrls || downloads[url] is DownloadState.Done
    fun isDownloading(url: String) = downloads[url] is DownloadState.Pending || downloads[url] is DownloadState.Progress
}

internal data class OnlineSearchActions(
    val onQueryChange: (String) -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onClearQuery: () -> Unit = {},
    val onPlay: (OnlineSong) -> Unit = {},
    val onDownload: (OnlineSong) -> Unit = {},
    val onAdd: (OnlineSong) -> Unit = {},
    val onCancelDownload: (String) -> Unit = {},
    val onRemoveHistory: (String) -> Unit = {},
    val onClearHistory: () -> Unit = {},
    val onOpenAlbum: (OnlineAlbumSummary) -> Unit = {},
)

@Composable
fun OnlineSearchScreen(
    musicViewModel: MusicViewModel,
    searchViewModel: OnlineSearchViewModel = viewModel(),
    isActive: Boolean = true,
) {
    val bridgeQuery by searchViewModel.bridgeQuery.collectAsState()
    val submittedQuery by searchViewModel.submittedQuery.collectAsState()
    var query by rememberSaveable { mutableStateOf(searchViewModel.submittedQuery.value) }
    val result by searchViewModel.searchState.collectAsState()
    val albumSheet by searchViewModel.albumSheetState.collectAsState()
    val downloads by searchViewModel.downloadStates.collectAsState()
    val downloadSongs by searchViewModel.downloadSongs.collectAsState()
    val readySongs by searchViewModel.readySongs.collectAsState()
    val history by searchViewModel.searchHistory.collectAsState()
    val library by musicViewModel.songs.collectAsState()
    val customArtists by musicViewModel.customArtistMap.collectAsState()
    val customArt by musicViewModel.customArtMap.collectAsState()
    val artists by produceState(emptyList<SearchArtist>(), library, customArtists, customArt) {
        value = withContext(Dispatchers.Default) { searchArtists(library, customArtists, customArt) }
    }
    val currentSong by musicViewModel.currentSong.collectAsState()
    val isPlaying by musicViewModel.isPlaying.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val processedDownloads = remember { mutableSetOf<String>() }
    val libraryUris = remember(library) { library.mapTo(hashSetOf()) { it.uri } }

    LaunchedEffect(bridgeQuery) {
        if (bridgeQuery.isNotBlank()) {
            query = bridgeQuery
            keyboard?.hide()
        }
    }
    LaunchedEffect(readySongs) {
        readySongs.forEach { (url, song) ->
            if (processedDownloads.add(url) && song.uri !in libraryUris) {
                musicViewModel.addDownloadedSong(song)
            }
        }
    }
    val savedUrls = remember(readySongs, libraryUris) {
        readySongs.filterValues { it.uri in libraryUris }.keys
    }
    val currentUrl = readySongs.entries.firstOrNull { it.value.uri == currentSong?.uri }?.key
        ?: currentSong?.uri?.toString()
    val uiState = OnlineSearchUiState(query, submittedQuery, result, history, downloads,
        downloadSongs, savedUrls, currentUrl, isPlaying, artists)
    val actions = OnlineSearchActions(
        onQueryChange = { query = it },
        onSearch = { value ->
            query = value.trim()
            searchViewModel.search(query)
        },
        onClearQuery = { query = ""; searchViewModel.search("") },
        onPlay = { online ->
            if (currentUrl == online.downloadUrl) {
                musicViewModel.togglePlayPause()
            } else {
                // A completed download should play from the device, even without a network.
                val song = readySongs[online.downloadUrl] ?: Song(
                    id = online.downloadUrl.hashCode().toLong() and 0xFFFFFFFFL,
                    title = online.title.ifBlank { "Без названия" },
                    artist = online.artist,
                    album = "Онлайн",
                    duration = 0L,
                    uri = Uri.parse(online.downloadUrl),
                    albumArtUri = online.coverUrl.takeIf { it.isNotBlank() }?.let(Uri::parse),
                )
                musicViewModel.playSong(song)
            }
        },
        onDownload = searchViewModel::startDownload,
        onAdd = { online -> readySongs[online.downloadUrl]?.let(musicViewModel::addDownloadedSong) },
        onCancelDownload = searchViewModel::cancelDownload,
        onRemoveHistory = searchViewModel::removeHistoryQuery,
        onClearHistory = searchViewModel::clearSearchHistory,
        onOpenAlbum = searchViewModel::openAlbum,
    )
    OnlineSearchContent(uiState, actions, isActive)

    if (albumSheet !is OnlineAlbumSheetState.Hidden) {
        OnlineAlbumSheet(albumSheet, uiState, actions,
            onDismiss = searchViewModel::closeAlbum, onRetry = searchViewModel::retryAlbum)
    }
}

private fun List<OnlineSong>.matching(filter: SearchFilter, state: OnlineSearchUiState) = when (filter) {
    SearchFilter.All -> this
    SearchFilter.NotDownloaded -> filterNot { state.isDownloaded(it.downloadUrl) }
    SearchFilter.Downloaded -> this.filter { state.isDownloaded(it.downloadUrl) }
}

/** Stateless data boundary keeps the real screen previewable and interaction-testable. */
@Composable
internal fun OnlineSearchContent(
    state: OnlineSearchUiState,
    actions: OnlineSearchActions,
    isActive: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    val backdrop = rememberRuneBackdrop()
    val listState = rememberLazyListState()
    var selectedUrls by remember { mutableStateOf(setOf<String>()) }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.All) }
    var showDownloads by rememberSaveable { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val selectionMode = selectedUrls.isNotEmpty()
    val songs = (state.result as? OnlineSearchState.Success)?.songs.orEmpty()
    val activeDownloads = state.downloads.values.count { it is DownloadState.Pending || it is DownloadState.Progress }
    val bottomSpace = LocalBottomChromeHeight.current + BottomChromeExtraSpace
    val editing = state.query.trim() != state.submittedQuery
    val page = if (editing) OnlineSearchState.Idle else state.result
    val imeVisible = fieldFocused && WindowInsets.ime.getBottom(LocalDensity.current) > 0

    LaunchedEffect(state.submittedQuery, state.result is OnlineSearchState.Loading) {
        selectedUrls = emptySet()
        filter = SearchFilter.All
    }
    LaunchedEffect(state.submittedQuery, filter) { listState.scrollToItem(0) }
    BackHandler(enabled = isActive && selectionMode) { selectedUrls = emptySet() }
    LaunchedEffect(isActive, fieldFocused) {
        if (!isActive && fieldFocused) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    fun submit(value: String) {
        if (value.isBlank()) return
        selectedUrls = emptySet()
        filter = SearchFilter.All
        focusManager.clearFocus()
        keyboard?.hide()
        actions.onSearch(value.trim())
    }
    fun toggleSelection(url: String) {
        if (!selectionMode) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
        selectedUrls = if (url in selectedUrls) selectedUrls - url else selectedUrls + url
    }
    val eligible = if (selectionMode) songs.filter { it.downloadUrl in selectedUrls &&
        !state.isDownloaded(it.downloadUrl) && !state.isDownloading(it.downloadUrl) } else emptyList()

    Scaffold(
        modifier = Modifier.fillMaxSize().testTag("online_search"),
        containerColor = colors.surface,
        topBar = {
            Column(
                Modifier.fillMaxWidth().albumBarShade(colors.surface)
                    .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(Modifier.widthIn(max = 688.dp).fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = page == OnlineSearchState.Idle && state.query.isBlank() && !fieldFocused,
                        enter = expandVertically(tween(190)) + fadeIn(tween(160)),
                        exit = shrinkVertically(tween(170)) + fadeOut(tween(100)),
                    ) { SearchHeading() }
                    AnimatedContent(
                        targetState = selectionMode,
                        transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(100))) },
                        label = "searchToolbar",
                    ) { selecting ->
                        if (selecting) {
                            SearchSelection(
                                selectedUrls.size, eligible.isNotEmpty(),
                                onCancel = { selectedUrls = emptySet() },
                                onAll = {
                                    val visible = songs.matching(filter, state).mapTo(mutableSetOf()) { it.downloadUrl }
                                    selectedUrls = if (selectedUrls.containsAll(visible)) emptySet() else visible
                                },
                                onDownload = {
                                    eligible.forEach(actions.onDownload)
                                    selectedUrls = emptySet()
                                }, backdrop = backdrop
                            )
                        } else {
                            SearchInput(
                                query = state.query,
                                onChange = { value ->
                                    if (value.isEmpty()) actions.onClearQuery() else actions.onQueryChange(value)
                                },
                                onSubmit = { submit(state.query) },
                                onClear = {
                                    actions.onClearQuery()
                                    focusRequester.requestFocus()
                                    keyboard?.show()
                                },
                                requester = focusRequester, focused = fieldFocused, onFocus = { fieldFocused = it },
                                activeDownloads = activeDownloads,
                                onDownloads = {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    showDownloads = true
                                }, backdrop = backdrop
                            )
                        }
                    }
                    if (page is OnlineSearchState.Success && songs.isNotEmpty()) {
                        SearchFilterBar(filter, backdrop) { next ->
                            if (next != filter) {
                                selectedUrls = emptySet()
                                filter = next
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().runeSource(backdrop).background(colors.surface)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .consumeWindowInsets(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            AnimatedContent(
                targetState = page,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
                contentKey = { it::class },
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 70)) + slideInVertically(tween(260)) { it / 40 })
                        .togetherWith(fadeOut(tween(100)))
                },
                label = "searchContent",
            ) { result ->
                // Horizontal carousels scroll to the screen edge. Only their first and last items need a gutter.
                val contentPadding = PaddingValues(top = padding.calculateTopPadding() + 6.dp,
                    bottom = if (imeVisible) 24.dp else bottomSpace + 16.dp)
                when (result) {
                    OnlineSearchState.Idle -> SearchLanding(
                        query = state.query, history = state.history, artists = state.artists,
                        contentPadding = contentPadding, onSearch = ::submit,
                        onFocusSearch = { focusRequester.requestFocus(); keyboard?.show() },
                        onRemove = actions.onRemoveHistory, onClearHistory = { confirmClearHistory = true },
                    )
                    OnlineSearchState.Loading -> SearchLoading(contentPadding)
                    is OnlineSearchState.Empty -> SearchMessage(
                        icon = Icons.Rounded.SearchOff,
                        title = "Ничего не найдено",
                        message = "Проверьте название трека или попробуйте найти его по имени исполнителя.",
                        contentPadding = contentPadding, actionLabel = "Изменить запрос",
                        onAction = { focusRequester.requestFocus(); keyboard?.show() },
                    )
                    is OnlineSearchState.Error -> SearchMessage(
                        icon = Icons.Rounded.CloudOff, title = "Не удалось выполнить поиск",
                        message = result.message, contentPadding = contentPadding,
                        actionLabel = "Попробовать снова", onAction = { submit(state.submittedQuery) },
                    )
                    is OnlineSearchState.Success -> {
                        // Use the target result in AnimatedContent; outgoing content keeps its own data.
                        val visibleSongs = result.songs.matching(filter, state)
                        LazyColumn(state = listState, contentPadding = contentPadding,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxSize().testTag("online_results")) {
                            if (result.albums.isNotEmpty() && filter == SearchFilter.All) {
                                item(key = "albums") { OnlineAlbumResults(result.albums, actions.onOpenAlbum) }
                            }
                            if (visibleSongs.isNotEmpty()) {
                                item(key = "summary") {
                                    Text(onlineTrackCount(visibleSongs.size), fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold, fontFamily = font,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                                }
                            }
                            items(visibleSongs, key = { it.downloadUrl }, contentType = { "track" }) { song ->
                                OnlineTrackCard(
                                    song = song, download = state.downloads[song.downloadUrl] ?: DownloadState.Idle,
                                    isSaved = song.downloadUrl in state.savedUrls,
                                    isCurrent = state.currentUrl == song.downloadUrl, isPlaying = state.isPlaying,
                                    selectionMode = selectionMode, selected = song.downloadUrl in selectedUrls,
                                    onClick = { if (selectionMode) toggleSelection(song.downloadUrl) else actions.onPlay(song) },
                                    onLongClick = { toggleSelection(song.downloadUrl) },
                                    onDownload = { actions.onDownload(song) }, onAdd = { actions.onAdd(song) },
                                    onCancel = { actions.onCancelDownload(song.downloadUrl) },
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            if (visibleSongs.isEmpty() && filter != SearchFilter.All) {
                                item(key = "empty_filter") {
                                    SearchEmptyFilter(downloaded = filter == SearchFilter.Downloaded,
                                        onShowAll = { filter = SearchFilter.All })
                                }
                            }
                            if (visibleSongs.isNotEmpty() && !selectionMode) {
                                item(key = "selection_hint") {
                                    Text("Удерживайте трек, чтобы выбрать несколько.",
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                                        style = MaterialTheme.typography.bodySmall, fontFamily = font,
                                        color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showDownloads) {
        OnlineDownloadsSheet(state, actions, onDismiss = { showDownloads = false })
    }
    if (confirmClearHistory) {
        AlertDialog(onDismissRequest = { confirmClearHistory = false },
            icon = { Icon(Icons.Rounded.History, null) },
            title = { Text("Очистить историю?", fontFamily = font) },
            text = { Text("Недавние запросы исчезнут. Скачанная музыка останется в медиатеке.", fontFamily = font) },
            confirmButton = {
                TextButton(onClick = { actions.onClearHistory(); confirmClearHistory = false }) {
                    Text("Очистить", fontFamily = font)
                }
            }, dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) { Text("Отмена", fontFamily = font) }
            })
    }
}

@Composable
private fun SearchLoading(contentPadding: PaddingValues) {
    val colors = MaterialTheme.colorScheme
    val font = LocalAppFontFamily.current
    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ищем музыку…", fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = font)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.primary)
            }
        }
        items(4) { SearchPlaceholderCard() }
    }
}

@Composable
private fun SearchEmptyFilter(downloaded: Boolean, onShowAll: () -> Unit) {
    val font = LocalAppFontFamily.current
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(if (downloaded) Icons.Rounded.DownloadForOffline else Icons.Rounded.LibraryMusic,
            null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Text(if (downloaded) "Здесь будут скачанные треки" else "Все найденные треки уже скачаны",
            style = MaterialTheme.typography.titleMedium, fontFamily = font)
        Text(if (downloaded) "Сохраните трек кнопкой загрузки рядом с ним."
            else "Их можно слушать без подключения к сети.",
            style = MaterialTheme.typography.bodyMedium, fontFamily = font,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onShowAll) { Text("Показать все", fontFamily = font) }
    }
}
