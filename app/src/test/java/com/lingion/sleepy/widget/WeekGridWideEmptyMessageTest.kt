package com.lingion.sleepy.widget

import com.lingion.sleepy.R
import com.lingion.sleepy.util.DateUtils
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** 中档周网格空网格必须说明原因。 */
class WeekGridWideEmptyMessageTest {
    private val days = listOf(DayData(LocalDate.of(2026, 11, 2), 1, emptyList(), ""))

    private fun message(
        hasTable: Boolean = true,
        status: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE,
        mode: WeekGridWideMode = WeekGridWideMode.VERTICAL
    ) = WeekGridWideRenderer.emptyMessageRes(WeekData(days, hasTable, semesterStatus = status), mode)

    @Test
    fun `empty grid names the reason`() {
        assertEquals(R.string.widget_create_schedule, message(hasTable = false))
        assertEquals(R.string.semester_not_started, message(status = DateUtils.SemesterStatus.BEFORE_START))
        assertEquals(R.string.semester_ended, message(status = DateUtils.SemesterStatus.AFTER_END))
        assertEquals(R.string.widget_week_no_course, message())
        assertEquals(R.string.widget_wide_grid_no_course, message(mode = WeekGridWideMode.HORIZONTAL))
    }
}
