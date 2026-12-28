package com.musicplayer.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.musicplayer.data.SortOrder
import com.musicplayer.data.TopBarSettings
import com.musicplayer.ui.components.AppBottomNavBar
import com.musicplayer.ui.components.GlassMenuItem
import com.musicplayer.ui.components.LiquidGlassMenu
import com.musicplayer.ui.components.LiquidGlassMenuState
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
@Config(sdk = [34], application = Application::class, qualifiers = "w376dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeTopBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val menu = LiquidGlassMenuState()
    private val actions = mutableListOf<String>()
    private var selected by mutableIntStateOf(0)

    @OptIn(ExperimentalMaterial3Api::class)
    private fun show(light: Boolean = false, scale: Float = 1f, count: Int = 151, withMenu: Boolean = false) {
        compose.setContent {
            val scheme = if (light) lightColorScheme() else darkColorScheme(
                surface = Color(0xFF20282B), primary = Color(0xFF4BF8D4), onPrimary = Color.Black
            )
            MaterialTheme(colorScheme = scheme) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    var searching by remember { mutableStateOf(false) }
                    var query by remember { mutableStateOf("") }
                    val backdrop = rememberRuneBackdrop()
                    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
                        canScroll = { !searching && selected == 0 }
                    )
                    val dock = rememberRuneBackdrop()
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxSize().runeSource(dock)) {
                            Scaffold(
                                modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
                                topBar = {
                                    HomeTopBar(
                                        topBar = TopBarSettings(), backdrop = backdrop, coverColor = null,
                                        sortOrder = SortOrder.TITLE, scrollBehavior = behavior,
                                        onSort = { actions += "sort" }, onShuffle = { actions += "shuffle" },
                                        isSearching = searching, isSelectionMode = selected > 0,
                                        selectedCount = selected, sortedSongsCount = count, searchResultsCount = 2,
                                        searchQuery = query, onSearchQueryChange = { query = it },
                                        onSearchFocusChange = { searching = it || query.isNotBlank() },
                                        onSearchClose = { query = ""; searching = false },
                                        onClearSearch = { query = "" }, onClearSelection = { selected = 0 },
                                        onSelectAll = { selected = count }, onDeleteSelected = { actions += "delete" },
                                        menuState = menu
                                    )
                                }
                            ) { padding ->
                                Box(Modifier.fillMaxSize().runeSource(backdrop).background(scheme.surface)) {
                                    LazyColumn(Modifier.fillMaxSize().testTag("songs"), contentPadding = padding) {
                                        items(count) { Spacer(Modifier.height(68.dp)) }
                                    }
                                }
                            }
                            if (withMenu) LiquidGlassMenu(menu, backdrop, listOf(
                                GlassMenuItem("Добавить файл") { actions += "add" },
                                GlassMenuItem("Найти всю музыку") { actions += "scan" },
                                GlassMenuItem("Настройки", dividerAbove = true) { actions += "settings" },
                            ))
                        }
                        if (withMenu) {
                            Box(Modifier.padding(bottom = 16.dp)) {
                                AppBottomNavBar(rememberPagerState { 3 }, dock) { actions += "page:$it" }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun overflowUsesTheExistingCompositionAndKeepsTheDockInteractive() {
        show(withMenu = true)
        val root = compose.activity.findViewById<ViewGroup>(android.R.id.content)
        val children = compose.runOnIdle { root.childCount }
        val more = compose.onNodeWithContentDescription("Меню медиатеки")
        val home = compose.onNodeWithText("Главная")
        val before = home.getUnclippedBoundsInRoot()
        repeat(2) {
            more.performClick()
            compose.onNodeWithTag("library_menu").assertIsDisplayed()
            compose.runOnIdle { assertEquals(children, root.childCount) }
            capture("overflow")
            assertEquals(before, home.assertIsSelected().getUnclippedBoundsInRoot())
            compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("library_menu").assertDoesNotExist()
        }
        more.performClick()
        compose.onNodeWithText("Настройки").performClick()
        compose.onNodeWithTag("library_menu").assertDoesNotExist()
        compose.onNodeWithText("Альбомы").performClick()
        compose.runOnIdle { assertEquals(listOf("settings", "page:1"), actions) }
    }

    @Test @Config(sdk = [33])
    fun libraryActionsAndAnchorSurviveCollapse() {
        show()
        compose.onNodeWithText("151 трек  ·  По названию").assertIsDisplayed()
        compose.onNodeWithContentDescription("Меню медиатеки").performClick()
        compose.runOnIdle {
            assertTrue(menu.expanded)
            assertFalse(menu.anchor.isEmpty)
            menu.dismiss()
        }
        capture("library")
        val sort = compose.onNodeWithContentDescription("Сортировка")
        val initialTop = sort.getUnclippedBoundsInRoot().top
        compose.onNodeWithTag("songs").performTouchInput { swipeUp() }
        capture("collapsed")
        assertTrue(sort.getUnclippedBoundsInRoot().top < initialTop - 48.dp)
        compose.onNodeWithContentDescription("Меню медиатеки").assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Сортировка").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Перемешать").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("sort", "shuffle"), actions) }
    }

    @Test fun searchKeepsInputAndRestoresActionsOnClose() {
        show()
        compose.onNode(hasSetTextAction()).performClick().performTextInput("лето")
        compose.onNodeWithText("Найдено: 2 трека").assertIsDisplayed()
        compose.onNodeWithContentDescription("Перемешать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Очистить запрос").performClick()
        compose.onNodeWithText("Найдено: 2 трека").assertDoesNotExist()
        compose.onNodeWithContentDescription("Закрыть поиск").performClick()
        compose.onNodeWithContentDescription("Сортировка").assertIsDisplayed()
        compose.onNodeWithContentDescription("Перемешать").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun narrowLibraryAndSelectionKeepAccessibleActions() {
        show(light = true, scale = 1.6f)
        listOf("Сортировка", "Меню медиатеки", "Перемешать").forEach {
            compose.onNodeWithContentDescription(it).assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        capture("compact")
        compose.runOnIdle { selected = 1 }
        compose.onNodeWithContentDescription("Выбрать все").performClick()
        compose.onNodeWithText("Выбрано: 151").assertIsDisplayed()
        compose.onNodeWithContentDescription("Удалить выбранные треки").performClick()
        compose.onNodeWithContentDescription("Отменить выбор").performClick()
        compose.onNodeWithContentDescription("Сортировка").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("delete"), actions) }
    }

    @Test fun emptyLibraryStillOffersImportMenu() {
        show(light = true, count = 0)
        compose.onNodeWithContentDescription("Перемешать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Меню медиатеки").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(menu.expanded) }
        capture("empty")
    }

    // Layout and software fallback. RuntimeShader needs a hardware canvas.
    private fun capture(name: String) {
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val h = when (name) { "overflow" -> 800; "compact" -> 280; else -> 182 }
            val bitmap = Bitmap.createBitmap(view.width, (h * view.resources.displayMetrics.density).toInt(),
                Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val dir = File("build/reports/header-preview").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
