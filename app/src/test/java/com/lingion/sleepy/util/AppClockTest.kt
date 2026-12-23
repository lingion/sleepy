package com.lingion.sleepy.util

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 虚拟时钟：时区固定上海，可设绝对时刻、可累加平移、可复位。 */
class AppClockTest {
    @After
    fun tearDown() = AppClock.reset()

    @Test
    fun setAbsolute_movesShanghaiDateAndTimeToTarget() {
        val target = LocalDate.of(2027, 1, 1).atTime(8, 30)
            .atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        val before = System.currentTimeMillis()
        AppClock.setAbsolute(target)
        assertEquals(LocalDate.of(2027, 1, 1), LocalDate.now(AppClock))
        assertEquals(LocalTime.of(8, 30), LocalTime.now(AppClock).truncatedTo(ChronoUnit.MINUTES))
        // 设定后时钟继续走, 走过的不会超过真实流逝的时间
        val elapsed = AppClock.millis() - target
        assertTrue(elapsed in 0..System.currentTimeMillis() - before)
    }

    @Test
    fun offsetBy_accumulatesUntilReset() {
        AppClock.offsetBy(3_600_000L)
        AppClock.offsetBy(2_000L)
        assertEquals(3_602_000L, AppClock.offsetMs)
        assertRunsAheadBy(3_602_000L)
        AppClock.reset()
        assertRunsAheadBy(0L)
    }

    /** 夹在前后两次系统时间之间比较, 机器再忙也不会误报。 */
    private fun assertRunsAheadBy(offset: Long) {
        val before = System.currentTimeMillis()
        val actual = AppClock.millis() - offset
        assertTrue(actual in before..System.currentTimeMillis())
    }
}
