package com.lingion.sleepy.ui.screen.schedule

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.HolidayTransferEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleWeekCountRegressionTest {
    private fun state(maxWeek: Int, transfers: List<HolidayTransferEntry> = emptyList()) = ScheduleState(
        tables = listOf(TimeTableEntity(id = 1, name = "Existing timetable", startDate = "2026-09-07", maxWeek = maxWeek)),
        selectedTableId = 1,
        courses = listOf(CourseEntity(id = 1, tableId = 1, groupId = "course", courseName = "Course",
            day = 1, startNode = 1, step = 1, startWeek = 1, endWeek = 1, color = "#6750A4")),
        transfers = transfers,
    )

    private val makeup = listOf(HolidayTransferEntry(LocalDate.of(2026, 9, 7), LocalDate.of(2027, 1, 25), "makeup"))

    /** 历史数据里周数可能是 0 或负数, 曾导致翻页器崩溃; 学期外的补课周要多给一页。 */
    @Test fun displayedWeekCountIsNeverBelowOneAndIncludesMakeupWeeks() {
        assertEquals(listOf(1, 1, 20, 21), listOf(state(-3), state(0), state(20), state(20, makeup)).map { it.displayMaxWeek })
        assertEquals(1, state(0).selectedWeek)
        assertEquals("Course", state(0).currentWeekCourses.single().courseName)
    }

    @Test fun shorteningSemesterClampsManualSelectionUnlessAMakeupWeekStillShowsIt() {
        val selected = state(20, makeup).copy(selectedWeek = 21, weekSelectionManual = true)
        val shortened = selected.withWeekRange(tables = state(18).tables)
        assertEquals(21, shortened.selectedWeek)
        val clamped = shortened.withWeekRange(transfers = emptyList())
        assertEquals(18, clamped.selectedWeek)
        assertTrue(clamped.weekSelectionManual)
        assertEquals("学期改长后不跳周", 18, clamped.withWeekRange(tables = selected.tables).selectedWeek)
    }
}
