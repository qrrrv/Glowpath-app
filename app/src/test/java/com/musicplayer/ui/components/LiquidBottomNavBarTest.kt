package com.musicplayer.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeSource
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h780dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiquidBottomNavBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val requests = mutableListOf<Int>()

    private fun show(light: Boolean = false, rtl: Boolean = false, scale: Float = 1f) {
        compose.setContent {
            MaterialTheme(colorScheme = if (light) lightColorScheme() else darkColorScheme()) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalDensity provides Density(LocalDensity.current.density, scale),
                ) {
                    val pager = rememberPagerState { 3 }
                    val scope = rememberCoroutineScope()
                    val backdrop = rememberRuneBackdrop()
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        HorizontalPager(pager, Modifier.fillMaxSize().testTag("pages").runeSource(backdrop)) {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
                        }
                        Box(Modifier.padding(bottom = 24.dp)) {
                            AppBottomNavBar(pager, backdrop) { page ->
                                requests.add(page)
                                scope.launch { pager.animateScrollToPage(page) }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun tapSwipeAndTapSameDestinationAgain() {
        show()
        compose.onNodeWithText("Главная").assertIsSelected()
        compose.onNodeWithText("Альбомы").performTouchInput { click() }
        compose.onNodeWithText("Альбомы").assertIsSelected()
        compose.onNodeWithTag("pages").performTouchInput { swipeRight() }
        compose.onNodeWithText("Главная").assertIsSelected()
        compose.onNodeWithText("Альбомы").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(1, 1), requests) }
        capture("dark")
    }

    @Test @Config(sdk = [33])
    fun longPressPreviewsTheLensWithoutChangingPageUntilRelease() {
        show()
        val search = compose.onNodeWithText("Поиск")
        search.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Главная").assertIsSelected()
        compose.runOnIdle { assertEquals(emptyList<Int>(), requests) }
        search.performTouchInput { up() }
        search.assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(2), requests) }
    }

    @Test fun draggingAcrossAllTabsCommitsOnceAndCancelDoesNotNavigate() {
        show(light = true)
        compose.onNodeWithText("Главная").performTouchInput {
            down(center)
            moveTo(center + Offset(width * 2f, 0f))
            cancel()
        }
        compose.onNodeWithText("Главная").assertIsSelected()
        compose.onNodeWithText("Главная").performTouchInput {
            swipe(center, center + Offset(width * 2f, 0f))
        }
        compose.onNodeWithText("Поиск").assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(2), requests) }
        capture("light")
    }

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun narrowRtlDockKeepsThreeAccessibleTargets() {
        show(rtl = true, scale = 1.6f)
        listOf("Главная", "Альбомы", "Поиск").forEach { label ->
            compose.onNodeWithText(label).assertIsDisplayed().assertHasClickAction()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithText("Главная").performTouchInput {
            swipe(center, center - Offset(width * 2f, 0f))
        }
        compose.onNodeWithText("Поиск").assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(2), requests) }
        capture("compact-rtl")
    }

    // A software canvas exercises the opaque fallback, layout and focus targets, not GPU refraction.
    private fun capture(name: String) {
        compose.runOnIdle {
            val view = compose.activity.findViewById<View>(android.R.id.content)
            val height = minOf(view.height, (view.resources.displayMetrics.density * 136).toInt())
            val bitmap = Bitmap.createBitmap(view.width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(0f, (height - view.height).toFloat())
            view.draw(canvas)
            val directory = File("build/reports/dock-preview").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
