package com.lingion.sleepy.data.calendar

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/** 只设了 ownTime 的文件导入课程, 写日历时用自己的起止时间。 */
class CalendarCourseIntervalTest {

    @Test
    fun own_time_course_keeps_its_own_clock() {
        val course = CourseEntity(
            groupId = "g", tableId = 1, courseName = "课", day = 1, startNode = 1, step = 2,
            startWeek = 1, endWeek = 16, color = "",
            ownTime = true, isIrregularTime = false, startTime = "08:10", endTime = "09:40",
        )
        assertEquals("08:10" to "09:40",
            SystemCalendarManager.courseInterval(course, TimeTableUtils.DEFAULT_TIME_JSON))
    }
}
