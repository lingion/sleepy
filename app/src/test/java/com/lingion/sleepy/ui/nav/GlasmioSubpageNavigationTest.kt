package com.lingion.sleepy.ui.nav

import android.content.Context
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.AppRoot
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GlasmioSubpageNavigationTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var context: Context
    private lateinit var previousUiStyle: UiStyle
    private var previousNavDock = false

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        previousUiStyle = AppPrefs.getUiStyle(context)
        previousNavDock = AppPrefs.isNavDock(context)
        AppPrefs.setUiStyle(context, UiStyle.LiquidGlass)
    }

    @After
    fun cleanup() {
        if (::context.isInitialized && ::previousUiStyle.isInitialized) {
            AppPrefs.setUiStyle(context, previousUiStyle)
            AppPrefs.setNavDock(context, previousNavDock)
        }
    }

    @Test
    fun navigatingFromManageAndMineSubpagesInLiquidGlassDoesNotCrash() {
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = AppPrefs.getThemeKey(context)) {
                AppRoot()
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        // Go to Manage tab
        val manageLabel = context.getString(R.string.tab_manage)
        compose.onNodeWithText(manageLabel).performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        // Click All Tables
        val allTablesLabel = context.getString(R.string.manage_view_all_tables)
        compose.onNodeWithText(allTablesLabel).performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        // Verify AllTablesScreen actually opened and its back button works
        val backLabel = context.getString(R.string.back)
        compose.onNodeWithText(context.getString(R.string.all_tables)).assertExists()
        compose.onNodeWithContentDescription(backLabel).performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        // Go to Mine tab and open PeriodTablesScreen via the compact StatsCard
        compose.onNodeWithText(context.getString(R.string.tab_mine)).performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        compose.onNodeWithText(context.getString(R.string.mine_stat_period_tables)).performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        compose.onNodeWithContentDescription(backLabel).assertExists()
    }

    // API 31–33 needs the Android-only PathIterator JNI library (GlasmioSettingsDeviceTest).
    @Config(sdk = [26, 28, 35])
    @Test
    fun mainTabRowsKeepSettingsTypeScaleWithAttachedBar() = assertMineRowTypeScale(navDock = false)

    @Test
    fun mainTabRowsKeepSettingsTypeScaleWithFloatingDock() = assertMineRowTypeScale(navDock = true)

    private fun assertMineRowTypeScale(navDock: Boolean) {
        AppPrefs.setNavDock(context, navDock)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = AppPrefs.getThemeKey(context)) {
                AppRoot()
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        compose.onNodeWithText(context.getString(R.string.tab_mine)).performClick()
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()

        val label = context.getString(R.string.mine_appearance)
        val layouts = compose.onAllNodes(hasText(label), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                mutableListOf<TextLayoutResult>().also {
                    node.config[SemanticsActions.GetTextLayoutResult].action!!(it)
                }
            }
        assertTrue("没有找到设置行 $label", layouts.isNotEmpty())
        layouts.forEach { assertEquals(14.sp, it.layoutInput.style.fontSize) }
    }
}
