package com.musicplayer.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.musicplayer.data.AppTheme
import com.musicplayer.data.Song
import com.musicplayer.data.UserAlbum
import com.musicplayer.ui.theme.LocalAppFontFamily
import com.musicplayer.ui.theme.MusicPlayerTheme
import dev.liquiddroid.portable.rememberRuneBackdrop
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlbumLibraryScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var opened by mutableStateOf<String?>(null)
    private var active by mutableStateOf(true)
    private var state by mutableStateOf(AlbumLibraryState())
    private var playedQueue = emptyList<Song>()
    private var playedSong: Song? = null
    private var shuffledQueue = emptyList<Song>()
    private var creates = 0
    private var edited: UserAlbum? = null
    private val titles = listOf("Линия горизонта", "После полуночи", "Тёплый свет", "Тише города", "По пути домой", "Новая волна")
    private val artists = listOf("Северный берег", "Спутник", "Линия", "Океан", "Северный берег", "Ветер")

    private fun album(index: Int) = LibraryAlbum(
        key = "test:$index", title = titles[index % titles.size], artist = artists[index % artists.size],
        songs = (1..6).map { number -> Song(id = index * 10L + number,
            title = if (number == 1) "Первый свет" else "Композиция $number", artist = artists[index % artists.size],
            album = titles[index % titles.size], duration = 180_000L + number * 7000L,
            uri = Uri.parse("file:///music/$index-$number.mp3"), albumArtUri = null, trackNumber = number) },
        artwork = emptyList(),
    )
    private val first get() = state.albums.first()

    private fun show(initial: AlbumLibraryState = AlbumLibraryState(albums = (0..5).map(::album)),
                     light: Boolean = false, fontScale: Float = 1f, darkTheme: AppTheme = AppTheme.BLOOMEE) {
        state = initial
        compose.setContent {
            MusicPlayerTheme(appTheme = if (light) AppTheme.LIGHT else darkTheme) {
                MaterialTheme(typography = Typography()) {
                    CompositionLocalProvider(LocalAppFontFamily provides FontFamily.SansSerif,
                        LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                        AlbumLibraryContent(state, opened, AlbumLibraryActions(
                            onOpen = { opened = it },
                            onPlay = { queue, start -> playedQueue = queue; playedSong = start },
                            onShuffle = { shuffledQueue = it },
                            onCreate = { creates++ },
                            onEdit = { edited = it },
                        ), isActive = active)
                    }
                }
            }
        }
    }

    private fun openFirst() = compose.onNodeWithTag("album_tile_${first.key}").performClick()

    @Test @Config(sdk = [33])
    fun dragCommitsOnlyOnReleaseAndPreservesSearchOnCancel() {
        show()
        compose.onNodeWithContentDescription("Найти альбом или плейлист").performClick()
        compose.onNodeWithTag("album_query").performTextInput("свет")
        val albums = compose.onNodeWithTag("album_tab_0")
        val playlists = compose.onNodeWithTag("album_tab_1")
        albums.performTouchInput {
            down(center)
            moveTo(center + Offset(width.toFloat(), 0f))
        }
        compose.mainClock.advanceTimeBy(300)
        albums.assertIsSelected()
        albums.performTouchInput { cancel() }
        albums.assertIsSelected()
        compose.onNodeWithTag("album_query").assertTextContains("свет")
        albums.performTouchInput { swipe(center, center + Offset(width.toFloat(), 0f)) }
        playlists.assertIsSelected()
        compose.onNodeWithText("Название плейлиста").assertIsDisplayed()
    }

    private fun checkPagerDrag(rtl: Boolean) {
        val changes = mutableListOf<Int>()
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                val pager = rememberPagerState(initialPage = 1) { 3 }
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    if (page == 1) {
                        var tab by remember { mutableIntStateOf(0) }
                        AlbumTabs(tab, { changes += it; tab = it }, rememberRuneBackdrop(), Modifier.fillMaxWidth())
                    } else Text("Page $page")
                }
            }
        }
        val direction = if (rtl) -1f else 1f
        compose.onNodeWithTag("album_tab_0").performTouchInput {
            swipe(center, center + Offset(width * direction, 0f))
        }
        compose.onNodeWithTag("album_tab_1").assertIsDisplayed().assertIsSelected().performTouchInput {
            swipe(center, center - Offset(width * direction, 0f))
        }
        compose.onNodeWithTag("album_tab_0").assertIsDisplayed().assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(1, 0), changes) }
    }

    @Test fun dragStaysInsideSegmentsInsteadOfPaging() = checkPagerDrag(false)
    @Test fun segmentGestureFollowsRtlLayout() = checkPagerDrag(true)

    @Test fun openAndBackKeepTheScrolledGridPosition() {
        show(AlbumLibraryState(albums = (0..23).map(::album)))
        val key = "album_tile_test:20"
        compose.onNodeWithTag("album_grid").performScrollToNode(hasTestTag(key))
        val position = compose.onNodeWithTag(key).fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag(key).performClick()
        compose.onNodeWithTag("album_detail_test:20").assertIsDisplayed()
        compose.onNodeWithContentDescription("К альбомам").performClick()
        compose.onNodeWithTag(key).assertIsDisplayed()
        assertEquals(position, compose.onNodeWithTag(key).fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test fun backDuringOpeningSettlesOnTheGrid() {
        show()
        compose.mainClock.autoAdvance = false
        openFirst()
        compose.mainClock.advanceTimeBy(128)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(600)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("album_grid").assertIsDisplayed()
        compose.onNodeWithTag("album_detail_test:0").assertDoesNotExist()
        openFirst()
        compose.onNodeWithTag("album_detail_test:0").assertIsDisplayed()
    }

    @Test fun searchAndListModeOpenTheSameAlbum() {
        show()
        compose.onNodeWithContentDescription("Показать списком").performClick()
        compose.onNodeWithContentDescription("Найти альбом или плейлист").performClick()
        compose.onNodeWithTag("album_query").performTextInput("Спутник")
        compose.onNodeWithTag("album_tile_test:0").assertDoesNotExist()
        compose.onNodeWithTag("album_tile_test:1").performClick()
        compose.onNodeWithTag("album_detail_test:1").assertIsDisplayed()
        compose.onNodeWithContentDescription("К альбомам").performClick()
        compose.onNodeWithTag("album_query").assertTextContains("Спутник")
        compose.onNodeWithContentDescription("Показать сеткой").assertExists()
    }

    @Test fun trackSearchPlaysTheSelectedSongInTheFullAlbumQueue() {
        show()
        openFirst()
        compose.onNodeWithContentDescription("Найти трек в альбоме").performClick()
        compose.onNodeWithTag("album_track_query").performTextInput("Композиция 4")
        compose.onNodeWithTag("album_song_1").assertDoesNotExist()
        compose.onNodeWithTag("album_song_4").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(first.songs, playedQueue)
            assertEquals(first.songs[3], playedSong)
        }
    }

    @Test fun albumShuffleDoesNotIncludeOtherAlbums() {
        show()
        openFirst()
        compose.onNodeWithContentDescription("Перемешать альбом").performClick()
        compose.runOnIdle { assertEquals(first.songs, shuffledQueue) }
    }

    @Test fun emptyPlaylistOffersEditingAndDisablesPlayback() {
        val playlist = UserAlbum("empty", "Для дороги", emptyList())
        val entry = LibraryAlbum("user:empty", playlist.name, "", emptyList(), emptyList(), playlist)
        show(AlbumLibraryState(playlists = listOf(entry)))
        compose.onNodeWithTag("album_tab_1").performClick()
        compose.onNodeWithTag("album_tile_user:empty").performClick()
        compose.onNodeWithContentDescription("Воспроизвести альбом").assertIsNotEnabled()
        compose.onNodeWithText("Добавить треки").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(playlist, edited) }
    }

    @Test fun emptyPlaylistsCanBeCreated() {
        show(AlbumLibraryState())
        compose.onNodeWithTag("album_tab_1").performClick()
        compose.onNodeWithText("Создать плейлист").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, creates) }
    }

    @Test fun removedPlaylistReturnsToOverviewWithoutAStaleDetailPage() {
        val playlist = UserAlbum("one", "Для дороги", emptyList())
        show(AlbumLibraryState(playlists = listOf(LibraryAlbum("user:one", playlist.name, "", emptyList(), emptyList(), playlist))))
        compose.onNodeWithTag("album_tab_1").performClick()
        compose.onNodeWithTag("album_tile_user:one").performClick()
        compose.runOnIdle { state = state.copy(playlists = emptyList()) }
        compose.onNodeWithTag("album_grid").assertIsDisplayed()
        compose.runOnIdle { assertNull(opened) }
    }

    @Test fun hiddenTabDoesNotConsumeBack() {
        var handled = false
        val callback = object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { handled = true }
        }
        // Register before composition, beneath the screen's own handlers.
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.addCallback(callback) }
        show()
        openFirst()
        compose.runOnIdle { active = false }
        compose.runOnIdle {
            compose.activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(handled)
            assertEquals(first.key, opened)
            handled = false
            active = true
        }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("album_grid").assertIsDisplayed()
        compose.runOnIdle { assertFalse(handled); callback.remove() }
    }

    @Test @Config(sdk = [33])
    fun quickPlayAndFilteredShuffleUseOnlyRequestedTracks() {
        show()
        compose.onNodeWithContentDescription("Воспроизвести: Линия горизонта").performClick()
        compose.runOnIdle {
            assertEquals(first.songs, playedQueue)
            assertNull(opened)
        }
        compose.onNodeWithContentDescription("Найти альбом или плейлист").performClick()
        compose.onNodeWithTag("album_query").performTextInput("Спутник")
        compose.onNodeWithContentDescription("Перемешать все").performClick()
        compose.runOnIdle { assertEquals(album(1).songs, shuffledQueue) }
        compose.onNodeWithContentDescription("Закрыть поиск альбомов").performClick()
        compose.onNodeWithTag("album_tile_test:0").assertIsDisplayed()
    }

    @Test fun playlistSwitchKeepsPinnedItemsAndResetsArtistOrder() {
        val pinned = UserAlbum("pin", "Для дороги", listOf(1L), isPinned = true)
        val playlist = LibraryAlbum("user:pin", pinned.name, "", album(0).songs, emptyList(), pinned)
        show(AlbumLibraryState(albums = listOf(album(0), album(1)), playlists = listOf(playlist)))
        compose.onNodeWithContentDescription("Сортировка альбомов").performClick()
        compose.onNodeWithText("По исполнителю").performClick()
        compose.onNodeWithTag("album_tab_1").performClick().assertIsSelected()
        compose.onNodeWithText("По названию").assertIsDisplayed()
        compose.onNodeWithContentDescription("Закреплён").assertIsDisplayed()
        compose.onNodeWithContentDescription("Создать плейлист").performClick()
        compose.runOnIdle { assertEquals(1, creates) }
    }

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun narrowLayoutKeepsBothDestinationsAndLibraryControlsReachable() {
        show(fontScale = 1.55f)
        listOf("album_tab_0", "album_tab_1").forEach {
            compose.onNodeWithTag(it).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription("Показать списком").performClick()
        compose.onNodeWithContentDescription("Показать сеткой").assertIsDisplayed()
        capture("albums-compact-list")
        compose.onNodeWithTag("album_tab_1").performClick().assertIsSelected()
        compose.onNodeWithText("Создать плейлист").performScrollTo().assertIsDisplayed()
    }

    @Test fun currentAlbumAndTrackExposePlaybackState() {
        show(AlbumLibraryState(albums = (0..5).map(::album), currentSongId = 1L, isPlaying = true))
        compose.onNodeWithTag("album_tile_test:0").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Сейчас играет"))
        compose.onNodeWithContentDescription("Показать списком").performClick()
        capture("albums-playing-list")
        openFirst()
        compose.onNodeWithTag("album_song_1").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Сейчас играет"))
        capture("album-playing-detail")
    }

    @Test @Config(qualifiers = "w376dp-h835dp")
    fun renderPhoneGridAndDetail() {
        show(darkTheme = AppTheme.NEON)
        capture("albums-phone")
        openFirst()
        capture("album-phone-detail")
    }

    @Test fun renderGridDark() { show(); capture("albums-dark-grid") }

    @Test fun renderDetailDark() { show(); openFirst(); capture("album-dark-detail") }

    @Test fun renderGridWithLargeText() { show(light = true, fontScale = 1.3f); capture("albums-light-large-text") }

    @Test fun renderEmptyPlaylists() {
        show(AlbumLibraryState(), light = true)
        compose.onNodeWithTag("album_tab_1").performClick()
        capture("playlists-empty")
    }

    @Test fun renderOpeningAndReturnMidpoints() {
        show()
        compose.mainClock.autoAdvance = false
        openFirst()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(192)
        capture("album-opening-midpoint")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("К альбомам").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(192)
        capture("album-return-midpoint")
        compose.mainClock.advanceTimeBy(500)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("album_grid").assertIsDisplayed()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            if (name.contains("midpoint")) {
                // Sliding pages must never expose an empty strip at either screen edge.
                assertEquals(255, android.graphics.Color.alpha(bitmap.getPixel(0, view.height / 2)))
                assertEquals(255, android.graphics.Color.alpha(bitmap.getPixel(view.width - 1, view.height / 2)))
            }
            val directory = File("build/reports/album-preview").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
