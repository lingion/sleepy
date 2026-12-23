package com.lingion.sleepy.widget.notification

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 上课自动勿扰的边界计算: 区间 [start, end) 半开; 只排未来边界; 破损或倒置的时间跳过。 */
class ClassDndSchedulerTest {
    private val today: LocalDate = LocalDate.of(2026, 10, 7)

    private fun at(time: String, date: LocalDate = today): LocalDateTime = date.atTime(LocalTime.parse(time))

    @Test
    fun `区间含起点不含终点`() {
        val intervals = listOf(at("08:00") to at("09:40"))
        for ((now, expected) in listOf("07:59" to false, "08:00" to true, "09:39" to true, "09:40" to false)) {
            assertEquals(now, expected, ClassDndScheduler.isCurrentlyInClass(intervals, at(now)))
        }
        assertEquals("无课", false, ClassDndScheduler.isCurrentlyInClass(emptyList(), at("08:00")))
    }

    @Test
    fun `起止边界各取最早的未来时刻`() {
        val intervals = listOf(
            at("10:00") to at("11:40"),
            at("09:00") to at("09:40"),
            at("14:00", today.plusDays(1)) to at("15:40", today.plusDays(1)),
        )
        val cases = listOf(
            at("08:00") to (at("09:00") to at("09:40")),
            at("12:00") to (at("14:00", today.plusDays(1)) to at("15:40", today.plusDays(1))),
            at("16:00", today.plusDays(1)) to (null to null),
        )
        for ((now, expected) in cases) {
            val next = ClassDndScheduler.nextBoundaries(intervals, now)
            assertEquals("$now", expected, next.nextStart to next.nextEnd)
        }
    }

    @Test
    fun `课程区间取自定时间或节次表 无效则跳过`() {
        val nodes = listOf(
            TimeTableUtils.NodeTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
            TimeTableUtils.NodeTime(2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
        )
        val period = CourseEntity(
            id = 1, groupId = "g", tableId = 1, courseName = "c",
            day = 3, startNode = 1, step = 2, startWeek = 1, endWeek = 20, color = "#FF6750A4",
        )
        fun own(start: String, end: String) = period.copy(ownTime = true, startTime = start, endTime = end)
        val cases = listOf(
            period to (at("08:00") to at("09:40")),
            own("09:30", "11:00") to (at("09:30") to at("11:00")),
            period.copy(startNode = 9) to null,
            own("25:00", "11:00") to null,
            own("09:00", "99:99") to null,
            own("10:00", "10:00") to null,
            own("10:00", "09:00") to null,
        )
        for ((course, expected) in cases) {
            assertEquals("$course", expected, ClassDndScheduler.courseInterval(today, course, nodes))
        }
    }
}
