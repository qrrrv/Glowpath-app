package com.musicplayer.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.musicplayer.data.*
import com.musicplayer.ui.theme.DefaultAppFontId
import com.musicplayer.ui.theme.LocalAppFontFamily
import com.musicplayer.ui.theme.MusicPlayerTheme
import com.musicplayer.viewmodel.SleepTimerState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w376dp-h835dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsHomeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var settings by mutableStateOf(PlayerSettings(theme = AppTheme.NEON, selectedFontId = "montserrat"))
    private var timer by mutableStateOf(SleepTimerState())
    private var transitions by mutableStateOf(TransitionSettings())
    private var updates = 0
    private var exits = 0
    private val opened = mutableListOf<SettingsPage>()
    private val search get() = compose.onNodeWithTag("settings_query")
    private val list get() = compose.onNodeWithTag("settings_list")

    @Composable
    private fun Content(scale: Float) {
        MusicPlayerTheme(appTheme = settings.theme) {
            MaterialTheme(typography = Typography()) {
                CompositionLocalProvider(
                    LocalAppFontFamily provides FontFamily.SansSerif,
                    LocalDensity provides Density(LocalDensity.current.density, scale),
                ) {
                    SettingsHome(settings, timer, transitions, "1.0-http",
                        onBack = { exits++ }, onUpdate = { updates++; settings = it }, onOpen = { opened += it })
                }
            }
        }
    }

    private fun show(scale: Float = 1f) = compose.setContent { Content(scale) }

    @Test @Config(sdk = [33], qualifiers = "w376dp-h835dp")
    fun phoneKeepsThemeShortcutAndDistinctPersonalizationActions() {
        show(1.06f)
        compose.onNodeWithText("Мятно-неоновый").assertIsDisplayed()
        compose.onNodeWithText("Montserrat").assertIsDisplayed()
        search.assertHeightIsAtLeast(48.dp)
        capture("home-mint")
        compose.onNodeWithContentDescription("Открыть темы").assertHeightIsAtLeast(48.dp).performClick()
        listOf("Внешний вид", "Типографика", "Шрифт", "Верхняя панель", "Анимации").forEach {
            compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp).performClick()
        }
        compose.runOnIdle {
            assertEquals(listOf(SettingsPage.Appearance, SettingsPage.Appearance, SettingsPage.Typography,
                SettingsPage.Font, SettingsPage.Header, SettingsPage.Animations), opened)
        }
    }

    @Test fun liveSleepAndCrossfadeSummariesOpenTheRightPages() {
        timer = SleepTimerState(isRunning = true, remainingSeconds = 1550)
        transitions = TransitionSettings(mode = TransitionMode.OVERLAP, durationMs = 4000)
        show()
        list.performScrollToIndex(1)
        capture("home-playback")
        compose.onNodeWithText("Кроссфейд · 4 с").performClick()
        compose.onNodeWithText("Осталось 0:25:50").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsPage.Transitions, SettingsPage.Sleep), opened)
            timer = SleepTimerState(isRunning = true, stopAfterTrack = true)
        }
        compose.onNodeWithText("После текущего трека").assertIsDisplayed()
    }

    @Test fun changesFromSearchAreVisibleInTheNormalList() {
        show()
        search.performTextReplacement("  цВет   обЛожки ")
        compose.onNodeWithText("Кнопки плеера").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("Панель очереди").assertIsOn()
        search.performTextReplacement("цвет обложки")
        capture("home-search")
        compose.onNodeWithContentDescription("Очистить поиск").performClick()
        list.performScrollToIndex(2)
        compose.onNodeWithText("Кнопки плеера").assertIsOff()
        compose.onNodeWithText("Панель очереди").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("Волнистый ползунок").assertIsOn().performClick().assertIsOff()
        compose.runOnIdle {
            assertEquals(3, updates)
            assertFalse(settings.coloredPlayerButtons || settings.coloredQueuePanel || settings.useWavySeekBar)
            assertTrue(opened.isEmpty())
        }
    }

    @Test fun clearingSearchRestoresScrollPositionAndBackDoesNotExitEarly() {
        show()
        list.performScrollToIndex(3)
        compose.onNodeWithText("О приложении").assertIsDisplayed()
        search.performTextReplacement("несуществующий пункт")
        compose.onNodeWithText("Ничего не найдено").assertIsDisplayed()
        compose.onNodeWithText("Показать все настройки").performClick()
        compose.onNodeWithText("О приложении").assertIsDisplayed()
        search.performTextReplacement("шаффл")
        compose.onNodeWithText("Перемешивание").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("О приложении").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, exits); assertTrue(settings.shuffleEnabled) }
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test fun resetOnlyAppliesAfterConfirmationAndKeepsOtherPreferences() {
        val before = settings.copy(customFontUri = "/local/fonts/Example.ttf", shuffleEnabled = true)
        settings = before
        show()
        compose.onNodeWithText("Example").assertIsDisplayed()
        search.performTextReplacement("сбросить")
        compose.onNodeWithText("Сбросить шрифт").performClick()
        compose.onNodeWithText("Отмена").performClick()
        compose.runOnIdle { assertEquals(before, settings); assertEquals(0, updates) }
        compose.onNodeWithText("Сбросить шрифт").performClick()
        compose.onNodeWithText("Сбросить").performClick()
        compose.onNodeWithText("Сбросить шрифт").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(before.copy(customFontUri = "", selectedFontId = DefaultAppFontId), settings)
            assertEquals(1, updates)
        }
    }

    @Test fun searchSurvivesRecreationAndKeepsExistingKeywords() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Content(1f) }
        search.performTextReplacement("дата добавления")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Сортировка").assertIsDisplayed().performClick()
        search.performTextReplacement("звучание")
        compose.onNodeWithText("Эквалайзер").performClick()
        search.performTextReplacement("история")
        compose.onNodeWithText("Статистика").performClick()
        search.performTextReplacement("версия")
        compose.onNodeWithText("О приложении").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingsPage.Sort, SettingsPage.Equalizer, SettingsPage.Stats, SettingsPage.About), opened)
        }
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun narrowTitleFitsBesideThemeShortcut() {
        show()
        val title = compose.onNodeWithText("Настройки").getUnclippedBoundsInRoot()
        val shortcut = compose.onNodeWithContentDescription("Открыть темы").getUnclippedBoundsInRoot()
        assertTrue(title.bottom - title.top <= 40.dp)
        assertTrue(title.right < shortcut.left)
        capture("home-narrow")
    }

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun largeTextCanReachLastSettingOnCompactPhones() {
        show(1.8f)
        capture("home-compact")
        list.performScrollToIndex(3)
        compose.onNodeWithText("О приложении").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(SettingsPage.About), opened) }
    }

    @Test @Config(qualifiers = "w840dp-h900dp")
    fun lightWideWindowUsesTwoColumns() {
        settings = settings.copy(theme = AppTheme.LIGHT)
        show()
        val left = compose.onNodeWithText("Внешний вид").getUnclippedBoundsInRoot()
        val right = compose.onNodeWithText("Переходы").getUnclippedBoundsInRoot()
        assertTrue(left.right < right.left)
        capture("home-wide-light")
    }

    @Test @Config(qualifiers = "w640dp-h320dp-land")
    fun shortLandscapeKeepsKeyboardSearchAndBackAvailable() {
        show()
        search.performTextReplacement("затухание")
        compose.onNodeWithText("Таймер сна").assertIsDisplayed()
        compose.onNodeWithContentDescription("Назад").assertIsDisplayed()
        capture("home-landscape")
    }

    @Test fun lightThemeUsesTheSameCatalog() {
        settings = settings.copy(theme = AppTheme.LIGHT)
        show()
        compose.onNodeWithText("Молочный").assertIsDisplayed()
        capture("home-light")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val directory = File("build/reports/settings-preview").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
