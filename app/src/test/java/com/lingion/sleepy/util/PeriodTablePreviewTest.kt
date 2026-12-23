package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils.CourseTimeChange
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** 换绑或编辑作息表前的影响预览，以及确认时实际采用的行。 */
class PeriodTablePreviewTest {
    private val old = TimeTableUtils.DEFAULT_TIME_JSON
    private val new = old.replace("08:45", "09:20")

    private fun course(name: String, node: Int, step: Int) = CourseEntity(
        id = node.toLong(), groupId = name, tableId = 1, courseName = name, day = 1, startNode = node, step = step,
        startWeek = 1, endWeek = 16, color = ""
    )

    @Test fun reportsOnlyBoundCoursesWhoseNodeTimesChange() {
        val single = course("高数", 1, 1)
        val preview = TimeTableUtils.previewPeriodTableChange(old, new, listOf(
            single, course("英语", 1, 2), course("体育", 3, 2),
            single.copy(ownTime = true, startTime = "07:30", endTime = "09:00"), single.copy(isIrregularTime = true)
        ))
        assertEquals("首末时间没变但中间节次变了也要报", listOf(
            CourseTimeChange(1, "高数", 1, 1, "08:00-08:45", "08:00-09:20", listOf(1)),
            CourseTimeChange(1, "英语", 1, 2, "08:00-09:40", "08:00-09:40", listOf(1))
        ), preview.changedCourses)
        assertEquals("自定义时间课不计入", 1, preview.unchangedCount)
    }

    @Test fun nodeMissingFromTheOldTableHasNoOldTime() {
        val preview = TimeTableUtils.previewPeriodTableChange(
            """[{"node":1,"start":"08:00","end":"08:45"}]""", old, listOf(course("选修", 3, 1))
        )
        assertEquals(listOf(CourseTimeChange(3, "选修", 3, 1, null, "10:00-10:45", listOf(3))), preview.changedCourses)
    }

    @Test fun confirmUsesTheBoundTableAndOtherwiseTheManualRows() {
        val manual = listOf(TimeSlotRow(1, "07:00", "07:40"))
        val bound = listOf(TimeSlotRow(1, "09:00", "09:40"))
        val tables = listOf(42L to TimeTableUtils.buildTimeJsonFromRows(bound))
        assertEquals(bound, TimeTableUtils.effectiveRowsForConfirm(manual, 42, tables))
        for (id in listOf(null, -1L, 999L)) assertSame("$id", manual, TimeTableUtils.effectiveRowsForConfirm(manual, id, tables))
    }
}
