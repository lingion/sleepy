package com.lingion.sleepy.ui.nav

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.AppRoot
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import org.junit.After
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

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        previousUiStyle = AppPrefs.getUiStyle(context)
        AppPrefs.setUiStyle(context, UiStyle.LiquidGlass)
    }

    @After
    fun cleanup() {
        if (::context.isInitialized && ::previousUiStyle.isInitialized) {
            AppPrefs.setUiStyle(context, previousUiStyle)
        }
    }

    @Test
    fun liquidGlassSubpagesShareTheCollapsingTopBarScrollHost() {
        val root = System.getProperty("sleepy.test.root") ?: error("sleepy.test.root is required")
        val topBarSource = java.io.File(root, "app/src/main/java/com/lingion/sleepy/ui/component/liquidglass/GlassTopAppBar.kt").readText()
        val pageHostSource = java.io.File(root, "app/src/main/java/com/lingion/sleepy/ui/component/liquidglass/GlasmioChromeBridge.kt").readText()
        val agendaSource = java.io.File(root, "app/src/main/java/com/lingion/sleepy/ui/screen/today/DailyAgendaActivity.kt").readText()
        assertTrue(topBarSource.contains("scrollBehavior ?: LocalGlasmioPageScrollBehavior.current"))
        assertTrue(pageHostSource.contains("TopAppBarDefaults.pinnedScrollBehavior()"))
        assertTrue(pageHostSource.contains("nestedScroll(scrollBehavior.nestedScrollConnection)"))
        assertTrue(pageHostSource.contains("LocalGlasmioPageScrollBehavior provides scrollBehavior"))
        assertTrue(agendaSource.contains("SleepyGlasmioPageHost"))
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
}
