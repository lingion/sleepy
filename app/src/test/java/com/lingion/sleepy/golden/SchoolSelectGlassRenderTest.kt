package com.lingion.sleepy.golden

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioPageHost
import com.lingion.sleepy.ui.screen.imports.SchoolSelectScreen
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Native-glass smoke capture for the school picker structure. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-xhdpi")
class SchoolSelectGlassRenderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun glassSchoolPickerKeepsSearchBackplateAndRows() {
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize()) {
                        SleepyGlasmioPageHost {
                            SchoolSelectScreen(onSchoolSelected = {}, onBack = {})
                        }
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("school_item").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(compose.onAllNodesWithTag("school_possible_backplate").fetchSemanticsNodes().isNotEmpty())
        val backplate = compose.onNodeWithTag("school_possible_backplate").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithTag("school_possible_title").fetchSemanticsNode().boundsInRoot
        val summary = compose.onNodeWithTag("school_possible_summary").fetchSemanticsNode().boundsInRoot
        assertTrue("可能的学校标题必须在同一块玻璃背板内", backplate.contains(title.center))
        assertTrue("定位状态说明必须在同一块玻璃背板内", backplate.contains(summary.center))
        assertTrue("定位状态说明必须位于标题下方形成第二行", summary.top >= title.bottom)
        compose.onAllNodesWithTag("school_locate").fetchSemanticsNodes().firstOrNull()?.let { locate ->
            assertTrue("定位按钮必须位于可能学校玻璃背板内", backplate.contains(locate.boundsInRoot.center))
            assertTrue("定位按钮应靠背板右侧", locate.boundsInRoot.center.x >= backplate.center.x)
            assertTrue("定位按钮必须与标题处于同一首行", locate.boundsInRoot.center.y <= title.center.y + title.height)
        }
        if (System.getProperty("sleepy.test.settingsScreenshots", "false").toBoolean()) {
            val directory = File("build/reports/import-layout").apply { mkdirs() }
            File(directory, "glass-school-select.png").outputStream().use {
                assertTrue(compose.onRoot().captureToImage().asAndroidBitmap()
                    .compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        compose.onNodeWithTag("school_search").performTextInput("北京")
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("school_item").fetchSemanticsNodes().isNotEmpty())
    }
}
