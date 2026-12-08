package com.lingion.sleepy.ui.screen.mine

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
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
        var displayClicks = 0
        compose.setContent { SleepyThemeProvider { MineScreen(onOpenScheduleDisplay = { displayClicks++ }) } }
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
            if (title == R.string.mine_schedule_settings) {
                compose.onNode(row, useUnmergedTree = true).performClick()
                compose.runOnIdle { assertEquals(1, displayClicks) }
            }
        }
    }
}
