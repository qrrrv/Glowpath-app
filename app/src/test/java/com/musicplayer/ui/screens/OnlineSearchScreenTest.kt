package com.musicplayer.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.musicplayer.data.AppTheme
import com.musicplayer.data.DownloadState
import com.musicplayer.data.OnlineSearchState
import com.musicplayer.data.OnlineAlbumSummary
import com.musicplayer.data.OnlineSong
import com.musicplayer.data.Song
import com.musicplayer.ui.theme.LocalAppFontFamily
import com.musicplayer.ui.theme.MusicPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnlineSearchScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var ui by mutableStateOf(OnlineSearchUiState())
    private var searchActive by mutableStateOf(true)
    private val searches = mutableListOf<String>()
    private val openedAlbums = mutableListOf<String>()
    private val plays = mutableListOf<String>()
    private val downloads = mutableListOf<String>()
    private val cancelled = mutableListOf<String>()
    private val first = OnlineSong("Тёплый свет", "Линия горизонта", "3:42", "https://example.com/one.mp3")
    private val second = OnlineSong("Тише города", "Северный берег", "4:08", "https://example.com/two.mp3")
    private val third = OnlineSong("После полуночи", "Спутник", "3:17", "https://example.com/three.mp3")

    private fun results() = OnlineSearchUiState(
        query = "Линия горизонта", submittedQuery = "Линия горизонта",
        result = OnlineSearchState.Success(listOf(first, second, third), emptyList()),
        downloads = mapOf(first.downloadUrl to DownloadState.Done("/music/one.mp3")),
        savedUrls = setOf(first.downloadUrl),
    )

    private fun show(
        initial: OnlineSearchUiState, light: Boolean = false, fontScale: Float = 1f,
        darkTheme: AppTheme = AppTheme.BLOOMEE,
    ) {
        ui = initial
        compose.setContent {
            MusicPlayerTheme(appTheme = if (light) AppTheme.LIGHT else darkTheme) {
                // System font avoids network font-provider requests in deterministic tests.
                MaterialTheme(typography = Typography()) {
                    CompositionLocalProvider(
                        LocalAppFontFamily provides FontFamily.SansSerif,
                        LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    ) {
                        OnlineSearchContent(ui, OnlineSearchActions(
                            onQueryChange = { ui = ui.copy(query = it) },
                            onSearch = {
                                searches += it
                                ui = ui.copy(query = it, submittedQuery = it, result = OnlineSearchState.Loading)
                            },
                            onClearQuery = { ui = ui.copy(query = "", submittedQuery = "", result = OnlineSearchState.Idle) },
                            onOpenAlbum = { openedAlbums += it.albumUrl },
                            onPlay = { plays += it.downloadUrl },
                            onDownload = { downloads += it.downloadUrl },
                            onCancelDownload = { cancelled += it },
                            onRemoveHistory = { query -> ui = ui.copy(history = ui.history - query) },
                            onClearHistory = { ui = ui.copy(history = emptyList()) },
                        ), isActive = searchActive)
                    }
                }
            }
        }
    }

    private fun card(song: OnlineSong) = compose.onNodeWithTag("online_track_${song.downloadUrl}")

    @Test fun leavingSearchReleasesInputFocus() {
        show(OnlineSearchUiState())
        compose.onNodeWithTag("online_query").performClick().assertIsFocused()
        compose.runOnIdle { searchActive = false }
        compose.onNodeWithTag("online_query").assertIsNotFocused()
        compose.runOnIdle { searchActive = true }
        compose.onNodeWithTag("online_query").assertIsNotFocused()
        compose.onNodeWithTag("online_query").performClick().assertIsFocused()
    }

    @Test fun keyboardSearchTrimsQueryAndIgnoresWhitespace() {
        show(OnlineSearchUiState())
        compose.onNodeWithTag("online_query").performTextInput("   ")
        compose.onNodeWithTag("online_query").performImeAction()
        compose.runOnIdle { assertTrue(searches.isEmpty()) }
        compose.onNodeWithTag("online_query").performTextReplacement("  Спутник  ")
        compose.onNodeWithTag("online_query").performImeAction()
        compose.runOnIdle { assertEquals(listOf("Спутник"), searches) }
    }

    @Test fun clearQueryReturnsToHistoryAndKeepsDownloads() {
        show(results().copy(history = listOf("Спутник")))
        compose.onNodeWithContentDescription("Очистить запрос").performClick()
        compose.onNodeWithText("Недавние запросы").assertExists()
        card(second).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals("", ui.query)
            assertTrue(ui.downloads[first.downloadUrl] is DownloadState.Done)
            assertTrue(searches.isEmpty())
        }
    }

    @Test fun selectedTrackCanBeDeselectedWithoutStartingPlayback() {
        show(results())
        card(second).performTouchInput { longClick() }
        compose.onNodeWithText("Выбрано: 1").assertExists()
        card(second).performClick()
        compose.onNodeWithContentDescription("Отменить выбор").assertDoesNotExist()
        compose.runOnIdle { assertTrue(plays.isEmpty()) }
        card(second).performClick()
        compose.runOnIdle { assertEquals(listOf(second.downloadUrl), plays) }
    }

    @Test fun bulkDownloadSkipsCompletedAndActiveDownloads() {
        show(results().copy(downloads = mapOf(first.downloadUrl to DownloadState.Done("/music/one.mp3"),
            third.downloadUrl to DownloadState.Progress(42))))
        card(second).performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Выбрать все").performClick()
        compose.onNodeWithText("Выбрано: 3").assertExists()
        compose.onNodeWithContentDescription("Скачать выбранные").performClick()
        compose.runOnIdle { assertEquals(listOf(second.downloadUrl), downloads) }
    }

    @Test fun downloadedFilterUsesActualDownloadState() {
        show(results())
        compose.onNodeWithText("Скачано").performClick()
        card(first).assertExists()
        card(second).assertDoesNotExist()
        compose.onNodeWithText("Не скачано").performClick()
        card(first).assertDoesNotExist()
        card(second).assertExists()
    }

    @Test fun removingHistoryDoesNotRunSearch() {
        show(OnlineSearchUiState(history = listOf("Спутник", "Северный берег")))
        compose.onNodeWithContentDescription("Удалить запрос: Спутник").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("Северный берег"), ui.history)
            assertTrue(searches.isEmpty())
        }
    }

    @Test fun downloadsCanBeRetriedOrCancelledAfterResultsAreCleared() {
        show(OnlineSearchUiState(
            downloadSongs = mapOf(first.downloadUrl to first, second.downloadUrl to second),
            downloads = mapOf(first.downloadUrl to DownloadState.Progress(42),
                second.downloadUrl to DownloadState.Err("Не удалось загрузить трек")),
        ))
        compose.onNodeWithContentDescription("Загрузки").performClick()
        compose.onNodeWithContentDescription("Повторить загрузку: ${second.title}").performClick()
        compose.onNodeWithContentDescription("Отменить загрузку: ${first.title}").performClick()
        compose.runOnIdle {
            assertEquals(listOf(second.downloadUrl), downloads)
            assertEquals(listOf(first.downloadUrl), cancelled)
        }
    }

    @Test fun localArtistSuggestionsRespectEditsAndExcludeHiddenTracks() {
        fun song(id: Long, artist: String) = Song(id, "Трек", artist, "Альбом", 180000L,
            Uri.parse("file:///music/$id.mp3"), null)
        val cover = Uri.parse("content://media/album/2")
        val artists = searchArtists(
            listOf(song(1, "Спутник"), song(2, "Другое имя"), song(3, "  северный берег "),
                song(4, "Скрытый").copy(isHidden = true), song(5, "<unknown>"), song(6, "  ")),
            mapOf(2L to "Северный берег"), mapOf(2L to cover),
        )
        assertEquals(listOf(SearchArtist("Северный берег", cover), SearchArtist("Спутник", null)), artists)
    }

    @Test @Config(qualifiers = "w376dp-h835dp")
    fun artistShortcutOnlySearchesAfterTap() {
        show(OnlineSearchUiState(
            artists = listOf("Линия горизонта", "Новая волна", "После полуночи", "По пути домой")
                .map { SearchArtist(it, null) },
            history = listOf("Спутник", "Тише города", "Северный берег", "Тёплый свет"),
        ), darkTheme = AppTheme.NEON)
        compose.onNodeWithText("Поиск").assertIsDisplayed()
        capture("phone-artists")
        compose.runOnIdle { assertTrue(searches.isEmpty()) }
        compose.onNodeWithText("Новая волна").performClick()
        compose.runOnIdle { assertEquals(listOf("Новая волна"), searches) }
    }

    @Test fun editingResultsOffersMatchingLocalSuggestionsBeforeSubmit() {
        show(results().copy(artists = listOf(SearchArtist("Спутник", null)),
            history = listOf("Северный берег", "Мой спутник")))
        compose.onNodeWithTag("online_query").performTextReplacement("спут")
        card(first).assertDoesNotExist()
        compose.onNodeWithText("Северный берег").assertDoesNotExist()
        compose.onNodeWithText("Спутник").assertExists()
        compose.onNodeWithText("Мой спутник").assertExists()
        compose.runOnIdle { assertTrue(searches.isEmpty()) }
        compose.onNodeWithText("Искать «спут»").performClick()
        compose.runOnIdle { assertEquals(listOf("спут"), searches) }
    }

    @Test @Config(sdk = [33], qualifiers = "w376dp-h835dp")
    fun resultsAllowDirectCancelAndOpeningAlbum() {
        val albums = listOf(
            OnlineAlbumSummary("Новая волна", "Ветер", "https://example.com/album1"),
            OnlineAlbumSummary("По пути домой", "Спутник", "https://example.com/album2"),
            OnlineAlbumSummary("Ночной город", "Облака", "https://example.com/album3"),
        )
        show(results().copy(
            result = OnlineSearchState.Success(listOf(first, second, third), albums),
            currentUrl = second.downloadUrl, isPlaying = true,
            downloads = mapOf(first.downloadUrl to DownloadState.Done("/music/one.mp3"),
                third.downloadUrl to DownloadState.Progress(42)),
        ), darkTheme = AppTheme.NEON)
        compose.onNodeWithText("Все").assertIsSelected()
        capture("phone-results")
        compose.onNodeWithContentDescription("Отменить загрузку: ${third.title}").performClick()
        compose.onNodeWithTag("online_album_${albums.first().albumUrl}").performClick()
        compose.runOnIdle {
            assertEquals(listOf(third.downloadUrl), cancelled)
            assertEquals(listOf(albums.first().albumUrl), openedAlbums)
            assertTrue(plays.isEmpty())
        }
    }

    @Test fun albumOnlyResultsHideTrackFilters() {
        val album = OnlineAlbumSummary("Облака", "Ветер", "https://example.com/album")
        show(results().copy(result = OnlineSearchState.Success(emptyList(), listOf(album))))
        compose.onNodeWithTag("online_album_${album.albumUrl}").assertIsDisplayed()
        compose.onNodeWithText("Скачано").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun largeFontFiltersRemainReachableOnSmallScreen() {
        show(results(), fontScale = 1.65f)
        compose.onNodeWithText("Скачано").performScrollTo().performClick()
        compose.onNodeWithText("Скачано").assertIsSelected()
        card(first).assertIsDisplayed()
        card(second).assertDoesNotExist()
        capture("compact-downloaded")
    }

    @Test fun firstSearchButtonFocusesField() {
        show(OnlineSearchUiState(), darkTheme = AppTheme.NEON)
        capture("first-search")
        compose.onNodeWithText("Начать поиск").performClick()
        compose.onNodeWithTag("online_query").assertIsFocused()
    }

    @Test fun emptyDownloadFilterCanReturnToAllResults() {
        show(results().copy(downloads = emptyMap(), savedUrls = emptySet()))
        compose.onNodeWithText("Скачано").performClick()
        compose.onNodeWithText("Показать все").performClick()
        compose.onNodeWithText("Все").assertIsSelected()
        card(first).assertIsDisplayed()
    }

    @Test fun renderDarkLanding() {
        show(OnlineSearchUiState(history = listOf("Линия горизонта", "Спутник", "Северный берег")))
        capture("dark-landing")
    }

    @Test fun renderDarkResults() {
        show(results().copy(currentUrl = second.downloadUrl, isPlaying = true,
            downloads = mapOf(first.downloadUrl to DownloadState.Done("/music/one.mp3"),
                third.downloadUrl to DownloadState.Progress(42))))
        capture("dark-results")
    }

    @Test fun renderLightResultsWithLargeText() {
        show(results(), light = true, fontScale = 1.3f)
        card(first).assertIsDisplayed()
        compose.onNodeWithContentDescription("Загрузки").assertIsDisplayed()
        capture("light-results-large-text")
    }

    @Test fun renderEmptyResults() {
        show(OnlineSearchUiState(query = "Новый трек", submittedQuery = "Новый трек",
            result = OnlineSearchState.Empty("Новый трек")))
        compose.onNodeWithText("Изменить запрос").assertExists()
        capture("empty-results")
    }

    /** Real Compose rendering for human review in the CI artifact, not a mockup. */
    private fun capture(name: String) {
        compose.waitForIdle()
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val directory = File("build/reports/search-preview").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
