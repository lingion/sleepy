package com.lingion.sleepy.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WeekGridWideWindowCoreTest {
    // 12 节，每节 45 分钟，8:00 起每小时一节。
    private val periods = (1..12).map { WidePeriod(it, 420 + it * 60, 465 + it * 60) }

    private fun window(now: Int, rows: List<WidePeriod> = periods, capacity: Int = 4) =
        WeekGridWideWindowCore.visiblePeriods(rows, now, capacity)

    @Test fun verticalShowsCalendarWeekAndHorizontalShowsThreeDaysFromToday() {
        val sunday = LocalDate.of(2026, 11, 1)
        assertEquals((-6L..0L).map(sunday::plusDays), WeekGridWideWindowCore.visibleDates(sunday, WeekGridWideMode.VERTICAL))
        assertEquals((0L..2L).map(sunday::plusDays), WeekGridWideWindowCore.visibleDates(sunday, WeekGridWideMode.HORIZONTAL))
    }

    @Test fun windowRollsWhenEachPeriodEndsAndKeepsRealRows() {
        val untimed = periods.toMutableList().apply { this[1] = WidePeriod(2, null, null) }
        val sparse = periods.map { it.copy(node = it.node * 2 + 1) }
        listOf(
            "第一节结束前" to (window(524) to PeriodWindow(0, 4)),
            "第一节结束" to (window(525) to PeriodWindow(1, 4)),
            "课间" to (window(539) to PeriodWindow(1, 4)),
            "第三节结束" to (window(645) to PeriodWindow(3, 4)),
            "深夜停在最后四节" to (window(1380) to PeriodWindow(8, 4)),
            "较高的组件显示更多行" to (window(1380, capacity = 6) to PeriodWindow(6, 6)),
            "最少四行" to (window(0, capacity = 1) to PeriodWindow(0, 4)),
            "没有节次" to (window(900, emptyList()) to PeriodWindow(0, 0)),
            "节次不足四行" to (window(900, periods.take(2)) to PeriodWindow(0, 2)),
            "缺时间的节次不跳过" to (window(900, untimed) to PeriodWindow(1, 4)),
            "节次号不连续时按行序" to (window(525, sparse) to PeriodWindow(1, 4)),
        ).forEach { (name, result) -> assertEquals(name, result.second, result.first) }
    }

    @Test fun longCourseIsClippedToTheVisibleRows() {
        fun span(now: Int) = WeekGridWideWindowCore.intersectPeriodSpan(0, 4, window(now))
        assertEquals(0..3, span(0))
        assertEquals(0..2, span(525))
        assertEquals(0..0, span(645))
        assertNull(span(705))
    }
}
