package com.lingion.sleepy.console

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w360dp-h800dp")
class DebugSessionPanelTest {
    @get:Rule val compose = createComposeRule()
    private var now = 1_000_000L

    @After fun reset() { DebugGate.reset(); TokenStore.reset() }

    private fun showPanelWithToken(): String {
        DebugGate.reset()
        TokenStore.reset(forTestNow = { now })
        TokenStore.grantNewToken()
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        val token = TokenStore.issue()!!
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") { DebugSessionPanel() }
        }
        assertShown(token)
        return token
    }

    private fun assertShown(token: String) {
        compose.onNodeWithText("调试令牌 ••••••••" + token.takeLast(4)).assertIsDisplayed()
    }

    @Test fun reissuedTokenReplacesTheOneOnAnOpenPanel() {
        showPanelWithToken()
        // 与调试包探活重签同一入口: status 不变, 只换令牌。
        compose.runOnIdle { TokenStore.grantNewToken() }
        compose.waitForIdle()
        assertShown(TokenStore.issue()!!)
    }

    @Test fun stoppingFromThePanelAsksForConfirmationFirst() {
        showPanelWithToken()
        compose.onNodeWithText("关闭调试模式").performClick()
        compose.onNodeWithText("关闭后本次调试会话立即结束", substring = true).assertIsDisplayed()
        compose.runOnIdle { org.junit.Assert.assertNotNull(TokenStore.issue()) }
    }

    @Test fun panelReportsListenAddressAndWhetherTimeIsShifted() {
        showPanelWithToken()
        compose.onNodeWithText("监听地址 127.0.0.1:3737").assertIsDisplayed()
        compose.onNodeWithText("使用真实时间").assertIsDisplayed()
        compose.runOnIdle { com.lingion.sleepy.util.AppClock.offsetBy(86_400_000L) }
        compose.mainClock.advanceTimeBy(5_000L)
        compose.onNodeWithText("虚拟时间", substring = true).assertIsDisplayed()
        compose.runOnIdle { com.lingion.sleepy.util.AppClock.reset() }
    }

    @Test fun connectCommandCarriesTheTokenHeader() {
        val command = connectCommand("abc")
        org.junit.Assert.assertTrue(command.startsWith("adb forward tcp:3737 tcp:3737\n"))
        org.junit.Assert.assertTrue("X-Sleepy-Token: abc" in command)
    }

    @Test fun openPanelShowsExpiryAndThenTheReissuedToken() {
        showPanelWithToken()
        now += TokenStore.TOKEN_TTL_MS
        compose.mainClock.advanceTimeBy(20_000L)
        compose.onNodeWithText("调试令牌已到期").assertIsDisplayed()
        compose.onNodeWithText("复制令牌").assertDoesNotExist()
        compose.runOnIdle { TokenStore.grantNewToken() }
        compose.waitForIdle()
        assertShown(TokenStore.issue()!!)
    }
}
