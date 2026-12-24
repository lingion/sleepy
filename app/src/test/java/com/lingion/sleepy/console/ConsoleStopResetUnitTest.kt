package com.lingion.sleepy.console

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.lingion.sleepy.console.handlers.JwMockHandler
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.widget.notification.ClassDndReceiver
import com.lingion.sleepy.widget.notification.ClassDndScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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

    @Test fun stopAfterClockShiftResyncsClassDnd() {
        val app = RuntimeEnvironment.getApplication()
        val alarms = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // 模拟按虚拟时间排下的勿扰闹钟; 开关默认关闭, 重排应当把它取消
        val stale = PendingIntent.getBroadcast(
            app, ClassDndScheduler.RC_START, Intent(app, ClassDndReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 3_600_000L, stale)
        fun pending() = shadowOf(alarms).scheduledAlarms.any { it.operation == stale }
        assertTrue(pending())
        ConsoleBootstrap.start(app)
        AppClock.offsetBy(86_400_000L)

        ConsoleBootstrap.stop()

        val deadline = System.currentTimeMillis() + 5_000L
        while (pending() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertFalse("勿扰未按真实时间重排", pending())
    }

    @Test fun rulesDoNotInterceptWhileDebugInactive() {
        putRule()
        assertNotNull(MockRuleStore.intercept(url))

        DebugGate.invalidate()

        assertNull(MockRuleStore.intercept(url))
    }
}
