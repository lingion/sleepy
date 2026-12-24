package com.lingion.sleepy.console

import com.lingion.sleepy.console.handlers.JwMockHandler
import com.lingion.sleepy.util.AppClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 关闭调试模式后, 虚拟时钟、回放规则、目录覆盖都不得继续生效。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsoleStopResetUnitTest {

    private val url = "https://mock.jw.test/kbcx/list"

    @After fun tearDown() {
        ConsoleBootstrap.stop()
        AppClock.reset()
        MockRuleStore.clear()
        CatalogOverrideStore.clearAll()
        DebugGate.reset()
    }

    private fun putRule() {
        // 回放注入只对 debug 构建开放, Release 单测变体下 start() 激活的是 release 门位
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        JwMockHandler.handlePut(
            RuntimeEnvironment.getApplication(),
            """{"url_pattern":"https://mock\\.jw\\.test/.*","respond_with":"html","body":"x","status":200}""",
        )
    }

    @Test fun stopRestoresClockRulesAndCatalog() {
        ConsoleBootstrap.start(RuntimeEnvironment.getApplication())
        AppClock.offsetBy(86_400_000L)
        putRule()
        CatalogOverrideStore.put("A", status = null, type = null, url = "https://override.example", persist = false)
        assertNotNull(MockRuleStore.intercept(url))

        ConsoleBootstrap.stop()

        assertEquals(0L, AppClock.offsetMs)
        assertNull(CatalogOverrideStore.get("A"))
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        assertNull("规则应已清空", MockRuleStore.intercept(url))
    }

    @Test fun rulesDoNotInterceptWhileDebugInactive() {
        putRule()
        assertNotNull(MockRuleStore.intercept(url))

        DebugGate.invalidate()

        assertNull(MockRuleStore.intercept(url))
    }
}
