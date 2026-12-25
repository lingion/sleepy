package com.lingion.sleepy.widget

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.DateUtils
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** 有课表但整周无课不能提示去创建课表。 */
class WeekGridEmptyStateTest {
    private val course = CourseEntity(
        id = 1, groupId = "g", tableId = 1, courseName = "课", day = 1, startNode = 1,
        step = 2, startWeek = 1, endWeek = 16, color = "blue"
    )

    private fun data(
        hasTable: Boolean,
        courses: List<CourseEntity> = emptyList(),
        status: DateUtils.SemesterStatus = DateUtils.SemesterStatus.IN_RANGE
    ) = WeekData(
        days = if (hasTable) listOf(DayData(LocalDate.of(2026, 11, 2), 1, courses, "")) else emptyList(),
        hasTable = hasTable,
        semesterStatus = status
    )

    @Test
    fun `empty grid message depends on why it is empty`() {
        fun state(data: WeekData) = WeekGridWidgetProvider.weekGridEmptyState(data)
        assertEquals(WeekGridEmptyState.NO_TABLE, state(data(hasTable = false)))
        assertEquals(WeekGridEmptyState.NO_COURSE, state(data(hasTable = true)))
        assertEquals(
            WeekGridEmptyState.OUT_OF_SEMESTER,
            state(data(hasTable = true, status = DateUtils.SemesterStatus.AFTER_END))
        )
        assertEquals(null, state(data(hasTable = true, courses = listOf(course))))
    }
}
