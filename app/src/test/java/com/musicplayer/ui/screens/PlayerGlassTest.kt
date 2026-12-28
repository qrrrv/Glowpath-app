package com.musicplayer.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.musicplayer.data.AppTheme
import com.musicplayer.data.PlayerSettings
import com.musicplayer.data.Song
import com.musicplayer.ui.components.*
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
@Config(sdk = [33], application = Application::class, qualifiers = "w376dp-h835dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerGlassTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var playing by mutableStateOf(false)
    private var duration by mutableLongStateOf(189_000L)
    private var position by mutableLongStateOf(72_000L)
    private var favourite by mutableStateOf(false)
    private var skips = 0
    private var options = false
    private var closed = false
    private val song = Song(1L, "После полуночи", "Северный берег", "Тёплый свет",
        duration, Uri.EMPTY, null)

    private fun show(light: Boolean = false, tinted: Boolean = false, wavy: Boolean = false) {
        val settings = PlayerSettings(useWavySeekBar = wavy)
        val colors = if (tinted) listOf(Color(0xFF9953A6), Color(0xFF361646)) else emptyList()
        val palette = deriveSongButtonColors(colors)
        compose.setContent {
            MusicPlayerTheme(appTheme = if (light) AppTheme.LIGHT else AppTheme.NEON) {
                MaterialTheme(typography = Typography()) {
                    CompositionLocalProvider(LocalAppFontFamily provides FontFamily.SansSerif) {
                        val backdrop = rememberRuneBackdrop()
                        Box(Modifier.fillMaxSize()) {
                            PlayerArtworkBackdrop(backdrop, null, song.album, colors)
                            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                PlayerHeader(backdrop, onBack = { closed = true },
                                    onSettingsClick = { options = true }, songButtons = palette)
                                Spacer(Modifier.height(8.dp))
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center) {
                                    CoverSwipeCarousel(CoverItem(song.id, null, song.album), null, null,
                                        {}, {}, coverSize = minOf(maxWidth, maxHeight - 8.dp),
                                        shape = RoundedCornerShape(28.dp))
                                }
                                Spacer(Modifier.height(12.dp))
                                PlayerMetadata(song, settings, song.title, song.artist) {}
                                Spacer(Modifier.height(8.dp))
                                PlayerProgress(duration, playing, position, settings, palette) { position = it }
                                Spacer(Modifier.height(10.dp))
                                PlayerTransport(backdrop, playing, duration, palette, { skips-- }, { skips++ },
                                    { playing = !playing }, { position }, { position = it })
                                Spacer(Modifier.height(8.dp))
                                PlayerModes(backdrop, settings, favourite, palette, {}, {},
                                    { favourite = !favourite }, {})
                            }
                        }
                    }
                }
            }
        }
    }

    private fun key(title: String) = compose.onNodeWithContentDescription(title)

    @Test fun pauseRetractsJumpsButTrackNavigationAndOtherActionsStayAvailable() {
        show()
        key("Назад на 10 секунд").assertDoesNotExist()
        key("Предыдущий трек").performClick()
        compose.runOnIdle { assertEquals(-1, skips) }
        key("Воспроизведение").performClick()
        key("Пауза").assertIsDisplayed()
        key("Вперёд на 10 секунд").performClick()
        compose.runOnIdle { assertEquals(82_000L, position) }
        key("Пауза").performClick()
        key("Вперёд на 10 секунд").assertDoesNotExist()
        key("Следующий трек").performClick()
        key("Избранное").performClick()
        key("Избранное").assertIsSelected()
        key("Настройки трека").performClick()
        key("Свернуть плеер").performClick()
        compose.runOnIdle { assertTrue(options && closed && favourite && skips == 0) }
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun compactPlayerClampsBothJumpsToTrackAndStopsSeekingForUnknownDuration() {
        playing = true
        show(light = true, tinted = true)
        val keys = listOf("Предыдущий трек", "Назад на 10 секунд", "Пауза",
            "Вперёд на 10 секунд", "Следующий трек")
        keys.forEach { key(it).assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp) }
        capture("player-compact")
        compose.runOnIdle { position = 1_000L }
        key("Назад на 10 секунд").performClick()
        compose.runOnIdle { assertEquals(0L, position); position = duration - 500L }
        key("Вперёд на 10 секунд").performClick()
        compose.runOnIdle { assertEquals(duration, position); duration = 0L }
        key("Назад на 10 секунд").assertDoesNotExist()
        key("Вперёд на 10 секунд").assertDoesNotExist()
        key("Пауза").assertIsDisplayed()
    }

    @Test @Config(sdk = [34])
    fun playerWithArtworkAndWavyProgressInBothStates() {
        favourite = true
        show(wavy = true)
        capture("player-paused")
        compose.mainClock.autoAdvance = false
        key("Воспроизведение").performClick()
        compose.mainClock.advanceTimeBy(130)
        capture("player-opening")
        compose.mainClock.advanceTimeBy(950)
        key("Вперёд на 10 секунд").assertIsDisplayed()
        capture("player-playing")
        key("Пауза").performClick()
        compose.mainClock.advanceTimeBy(1300)
        key("Назад на 10 секунд").assertDoesNotExist()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val folder = File("build/reports/player-preview").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
