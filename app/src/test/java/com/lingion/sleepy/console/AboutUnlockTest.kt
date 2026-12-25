package com.lingion.sleepy.console

import android.app.Application
import android.content.ClipboardManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.console.handlers.UnlockTapCounter
import com.lingion.sleepy.ui.screen.mine.AboutScreen
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w360dp-h800dp")
class AboutUnlockTest {
    @get:Rule val compose = createComposeRule()

    @Before fun reset() {
        ConsoleBootstrap.stop()
        DebugGate.reset()
        UnlockTapCounter.reset()
    }

    @After fun cleanUp() {
        ConsoleBootstrap.stop()
        DebugGate.reset()
        UnlockTapCounter.reset()
    }

    /** 版本号与版本信息卡都是入口；取消后重新计满七次才能再次打开。 */
    @Test fun sevenTapsOpenThePasswordDialogFromEitherVersionEntry() {
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") { AboutScreen(onBack = {}) }
        }
        repeat(6) { compose.onNodeWithTag("about_version").performClick() }
        compose.onNodeWithTag("debug_unlock_dialog").assertDoesNotExist()
        compose.onNodeWithTag("about_version").performClick()
        compose.onNodeWithTag("debug_unlock_dialog").assertIsDisplayed()
        compose.onNodeWithTag("debug_unlock_key").assertExists()
        compose.onNodeWithTag("debug_unlock_cancel").performClick()
        compose.onNodeWithTag("debug_unlock_dialog").assertDoesNotExist()
        repeat(7) { compose.onNodeWithTag("about_version_card").performClick() }
        compose.onNodeWithTag("debug_unlock_dialog").assertIsDisplayed()
    }

    /** 本机解锁后令牌必须能从界面取得, 否则电脑端所有鉴权接口都是 401。 */
    @Test fun unlockedSessionExposesTheTokenForCopying() {
        DebugGate.activate(debugBuild = false, releaseUnlocked = true)
        TokenStore.grantNewToken()
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") { AboutScreen(onBack = {}) }
        }
        compose.onNodeWithTag("debug_token_copy").performScrollTo().performClick()
        val clipboard = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(ClipboardManager::class.java)
        assertEquals(TokenStore.issue(), clipboard.primaryClip!!.getItemAt(0).text.toString())
    }
}

