package com.musicplayer.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.musicplayer.data.AppTheme
import com.musicplayer.ui.components.AnimatedPlaybackControls
import com.musicplayer.ui.theme.MusicPlayerTheme
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class, qualifiers = "w376dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerGlassTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var playing by mutableStateOf(false)
    private val clicks = mutableListOf<String>()

    private fun show(theme: AppTheme = AppTheme.NEON) {
        compose.setContent {
            MusicPlayerTheme(appTheme = theme) {
                val backdrop = rememberRuneBackdrop()
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(Modifier.matchParentSize().runeSource(backdrop)
                        .background(MaterialTheme.colorScheme.surfaceColorAtElevation(NavigationBarDefaults.Elevation)))
                    AnimatedPlaybackControls(
                        isPlayingProvider = { playing },
                        onPrevious = { clicks.add("previous") },
                        onPlayPause = { clicks.add("playPause"); playing = !playing },
                        onNext = { clicks.add("next") },
                        modifier = Modifier.padding(horizontal = 28.dp),
                        backdrop = backdrop,
                    )
                }
            }
        }
    }

    private fun key(title: String) = compose.onNodeWithContentDescription(title)

    private fun checkControls(center: String) {
        compose.onAllNodes(hasClickAction()).assertCountEquals(3)
        listOf("Предыдущий трек", center, "Следующий трек").forEach {
            key(it).assertIsDisplayed().assertHasClickAction().assertHeightIsEqualTo(80.dp)
                .assertWidthIsAtLeast(48.dp)
        }
    }

    @Test fun sameThreeActionsAndOriginalWidthsWhilePlayingAndPaused() {
        show()
        checkControls("Воспроизведение")
        key("Предыдущий трек").assertWidthIsEqualTo(80.dp)
        key("Воспроизведение").assertWidthIsEqualTo(148.dp)
        key("Следующий трек").assertWidthIsEqualTo(80.dp)
        capture("paused")
        key("Предыдущий трек").performClick()
        key("Воспроизведение").performClick()
        checkControls("Пауза")
        key("Пауза").assertWidthIsEqualTo(148.dp)
        capture("playing")
        key("Следующий трек").performClick()
        key("Пауза").performClick()
        checkControls("Воспроизведение")
        compose.runOnIdle { assertEquals(listOf("previous", "playPause", "next", "playPause"), clicks) }
    }

    @Test fun touchExpandsOriginalButtonAndCancellationDoesNotSkip() {
        show()
        compose.mainClock.autoAdvance = false
        val prev = key("Предыдущий трек")
        prev.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)
        prev.assertWidthIsAtLeast(90.dp)
        capture("press")
        prev.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1000)
        prev.assertWidthIsEqualTo(80.dp)
        compose.runOnIdle { assertTrue(clicks.isEmpty()) }
    }

    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp")
    fun compactPlayerKeepsTheSameControls() {
        playing = true
        show(AppTheme.LIGHT)
        checkControls("Пауза")
        capture("compact")
        key("Пауза").performClick()
        checkControls("Воспроизведение")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val folder = File("build/reports/player-preview").apply { mkdirs() }
            val row = Bitmap.createBitmap(bitmap, 0, view.height / 2 - 60, view.width, 120)
            File(folder, "$name.png").outputStream().use { row.compress(Bitmap.CompressFormat.PNG, 100, it) }
            row.recycle()
            bitmap.recycle()
        }
    }
}
