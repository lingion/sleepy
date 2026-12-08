package com.lingion.sleepy.ui.screen.mine

import android.content.Context
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lingion.sleepy.MainTabs
import com.lingion.sleepy.R
import com.lingion.sleepy.Tab
import com.lingion.sleepy.ui.nav.SleepyNavigator
import com.lingion.sleepy.ui.nav.SleepyRoute
import com.lingion.sleepy.ui.nav.rememberSleepyNavigator
import com.lingion.sleepy.ui.screen.schedule.ViewMode
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MineSettingsNavigationContractTest {
    @get:Rule val compose = createComposeRule()

    @Test fun classicEntriesShowIconAndDisclosure() = checkEntries(UiStyle.Classic)
    @Test fun glassEntriesShowIconAndDisclosure() = checkEntries(UiStyle.LiquidGlass)

    private fun checkEntries(style: UiStyle) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppPrefs.setUiStyle(context, style)
        lateinit var navigator: SleepyNavigator
        compose.setContent {
            SleepyThemeProvider {
                navigator = rememberSleepyNavigator()
                MainTabs(
                    currentTab = Tab.Mine,
                    setCurrentTab = {},
                    navigator = navigator,
                    mainVm = viewModel(),
                    mainScope = rememberCoroutineScope(),
                    viewMode = ViewMode.Full,
                    onViewModeChange = {},
                    onCreateNewTable = {},
                    holder = rememberSaveableStateHolder(),
                )
            }
        }
        val list = compose.onNode(hasScrollToNodeAction())
        val titles = listOf(
            R.string.mine_appearance, R.string.mine_schedule_settings, R.string.reminder_title,
            R.string.settings_holidays, R.string.mine_widget, R.string.mine_general,
            R.string.settings_backup, R.string.about_title,
        )
        for (title in titles) {
            val text = hasText(context.getString(title))
            list.performScrollToNode(text)
            val row = hasClickAction() and hasAnyDescendant(text)
            val withinRow = hasAnyAncestor(row)
            compose.onNode(hasTestTag("mine-entry-icon") and withinRow, useUnmergedTree = true).assertIsDisplayed()
            compose.onNode(hasTestTag("settings-disclosure") and withinRow, useUnmergedTree = true).assertIsDisplayed()
        }
        val scheduleSettings = hasText(context.getString(R.string.mine_schedule_settings))
        list.performScrollToNode(scheduleSettings)
        compose.onNode(hasClickAction() and scheduleSettings).performClick()
        compose.runOnIdle { assertEquals(SleepyRoute.ScheduleDisplay, navigator.backStack.last()) }
    }
}
