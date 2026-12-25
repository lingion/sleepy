package com.lingion.sleepy.widget

import android.content.Context
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.AppClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.time.LocalDate
import java.util.TimeZone

/** 课程结束时刷新小组件的闹钟时刻。 */
class WidgetBoundarySchedulerTest {
    private val date = LocalDate.of(2026, 11, 2)

    @Test
    fun `list widgets refresh one minute after the next row ends`() {
        listOf(
            Triple(emptyList<Int>(), 540, null),
            Triple(listOf(700, 600), 550, 601),
            Triple(listOf(600, 700), 600, 601),
            Triple(listOf(599, 700), 600, 701),
            Triple(listOf(480, 600), 1300, null)
        ).forEach { (ends, now, want) ->
            assertEquals("$ends @ $now", want, WidgetBoundaryScheduler.nextBoundaryMin(ends, now))
        }
    }

    @Test
    fun `row ends merge conflicting courses and skip courses without a time`() {
        fun ends(vararg times: Triple<Int, String, String>) = WidgetBoundaryScheduler.rowEndMins(
            times.mapIndexed { i, (node, start, end) ->
                CourseEntity(
                    id = i + 1L, groupId = "g$i", tableId = 1L, courseName = "课$i",
                    day = 1, startNode = node, step = 2, startWeek = 1, endWeek = 20, color = "blue",
                    ownTime = true, isIrregularTime = true, startTime = start, endTime = end
                )
            },
            null
        ).sorted()
        assertEquals(listOf(580, 700), ends(Triple(1, "08:00", "09:40"), Triple(3, "10:00", "11:40")))
        assertEquals("冲突行取最晚下课", listOf(625), ends(Triple(1, "08:00", "09:40"), Triple(2, "08:45", "10:25")))
        assertEquals(listOf(650), ends(Triple(1, "", ""), Triple(3, "10:00", "10:50")))
    }

    @Test
    fun `wide grid refreshes at each period end until its window can no longer move`() {
        val periods = (1..12).map { WidePeriod(it, 480 + (it - 1) * 60, 525 + (it - 1) * 60) }
        fun next(from: List<WidePeriod>, hour: Int, minute: Int) =
            WidgetBoundaryScheduler.nextWidePeriodBoundary(from, date.atTime(hour, minute), 4)
        assertEquals(date.atTime(8, 45), next(periods, 8, 0))
        assertEquals("恰好下课时排下一节", date.atTime(9, 45), next(periods, 8, 45))
        assertNull(next(periods, 23, 0))
        assertNull("全部节次已在窗口内", next(periods.take(4), 8, 0))
        assertNull("节次没有时间", next(List(12) { WidePeriod(it + 1, null, null) }, 8, 0))
    }

    @Test
    fun `wide grid alarm uses the schedule time zone instead of the device zone`() {
        val time = date.atTime(8, 45)
        val expected = time.atZone(AppClock.zone).toInstant().toEpochMilli()
        val old = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            assertEquals(expected, WidgetBoundaryScheduler.wideBoundaryEpoch(time))
        } finally {
            TimeZone.setDefault(old)
        }
    }

    @Test
    fun `list widget alarm uses the schedule time zone instead of the device zone`() {
        val expected = date.atTime(8, 45).atZone(AppClock.zone).toInstant().toEpochMilli()
        val old = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            assertEquals(expected, WidgetBoundaryScheduler.minuteEpoch(date, 8 * 60 + 45))
        } finally {
            TimeZone.setDefault(old)
        }
    }

    @Test
    fun `every today and two day variant is scheduled`() {
        val families = WidgetBoundaryScheduler.BOUNDARY_FAMILIES
        assertTrue(TodayWideWidgetReceiver::class.java in families)
        assertTrue(TwoDayWideWidgetReceiver::class.java in families)
        assertTrue(TodaySmallWidgetReceiver::class.java in families)
        assertTrue(WeekGridSmallWidgetProvider::class.java in families)
    }

    /** 读取、计算、取消与设置必须在同一把锁内，否则较早的计算会覆盖较新的闹钟。 */
    @Test
    fun `arming the alarm is serialized`() {
        val method = WidgetBoundaryScheduler::class.java.getDeclaredMethod("armNext", Context::class.java)
        assertTrue(Modifier.isSynchronized(method.modifiers))
    }
}
