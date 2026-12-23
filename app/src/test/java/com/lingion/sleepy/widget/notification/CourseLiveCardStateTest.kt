package com.lingion.sleepy.widget.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseLiveCardStateTest {
    private val state = CourseLiveCardState(
        courseName = "高等数学", room = "A301", teacher = "张老师", startTime = "08:00",
        notifyEpoch = 0L, classEpoch = 600_000L, nowEpoch = 0L,
    )

    @Test
    fun `progress and remaining minutes follow the notification window and stop at class start`() {
        data class Row(val now: Long, val progress: Int, val minutes: Int, val active: Boolean)
        for (row in listOf(
            Row(0L, 0, 10, true),
            Row(300_000L, 50, 5, true),
            Row(510_000L, 85, 2, true), // 剩 90 秒向上取整
            Row(600_000L, 100, 1, false),
        )) {
            val card = state.copy(nowEpoch = row.now)
            assertEquals(row, Row(row.now, card.progress, card.minutesLeft, card.isActive))
        }
        assertEquals("before window", 0, progressPercent(1_000L, 11_000L, 0L))
        assertEquals("after window", 100, progressPercent(1_000L, 11_000L, 20_000L))
    }

    @Test
    fun `progress style carries progress within the public percent range`() {
        for ((input, expected) in listOf(-1 to 0, 42 to 42, 101 to 100)) {
            val style = progressStyleFor(input)
            assertEquals("$input", expected to 100, style.progress to style.progressMax)
            assertTrue(style.isStyledByProgress)
        }
    }

    @Test
    fun `detail texts omit missing parts and an end time equal to the start`() {
        val anonymous = state.copy(teacher = "")
        assertEquals("高等数学", state.primaryText)
        assertEquals("08:00  ·  A301  ·  张老师", state.detailText)
        assertEquals("08:00  ·  A301", anonymous.detailText)
        assertEquals("08:00 - 09:50 · A301 · 张老师", state.copy(endTime = "09:50").colorOsDetailText)
        assertEquals("08:00 · A301", anonymous.colorOsDetailText)
        assertEquals("08:00", state.copy(endTime = "08:00").timeRangeText)
    }
}
