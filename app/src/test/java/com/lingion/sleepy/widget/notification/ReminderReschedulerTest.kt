package com.lingion.sleepy.widget.notification

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** 防抖契约: 窗口内多次请求只重排一次, 窗口后的新请求再重排一次。 */
class ReminderReschedulerTest {
    @After fun tearDown() = ReminderRescheduler.resetForTest()

    private suspend fun AtomicInteger.awaitAtLeast(expected: Int) =
        withTimeout(5_000) { while (get() < expected) delay(5) }

    @Test
    fun `连发只重排一次 且动作抛错后仍响应下一次请求`() = runBlocking {
        val runs = AtomicInteger()
        ReminderRescheduler.request() // 应用初始化前的写库请求必须静默丢弃，不能崩溃
        ReminderRescheduler.init(debounceMs = 100) { if (runs.incrementAndGet() == 1) error("boom") }
        repeat(8) { ReminderRescheduler.request() }
        runs.awaitAtLeast(1)
        delay(150)
        assertEquals(1, runs.get())
        ReminderRescheduler.request()
        runs.awaitAtLeast(2)
    }

    @Test
    fun `重新初始化取消尚未执行的旧动作`() = runBlocking {
        val old = AtomicInteger()
        val new = AtomicInteger()
        ReminderRescheduler.init(debounceMs = 200) { old.incrementAndGet() }
        ReminderRescheduler.request()
        delay(20)
        ReminderRescheduler.init(debounceMs = 10) { new.incrementAndGet() }
        ReminderRescheduler.request()
        new.awaitAtLeast(1)
        delay(250)
        assertEquals("旧动作不应执行", 0, old.get())
        assertEquals(1, new.get())
    }
}
