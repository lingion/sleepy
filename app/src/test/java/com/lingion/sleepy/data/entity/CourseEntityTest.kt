package com.lingion.sleepy.data.entity

import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseEntityTest {
    private val course = CourseEntity(
        groupId = "", tableId = 0, courseName = "test", day = 1, startNode = 1, step = 1, startWeek = 1, endWeek = 16, color = "#FF6750A4",
    )

    @Test
    fun courseMeetsOnlyInItsWeeks() {
        val cases = listOf(
            Triple("每周", course.copy(startWeek = 2, endWeek = 5), listOf(2, 3, 4, 5)),
            Triple("单周", course.copy(endWeek = 6, type = 1), listOf(1, 3, 5)),
            Triple("双周", course.copy(endWeek = 6, type = 2), listOf(2, 4, 6)),
            Triple("指定单周", course.copy(startWeek = 6, endWeek = 6, type = 3), listOf(6)),
            Triple("显式周集合", course.copy(startWeek = 3, endWeek = 9, type = 3, selectedWeeks = "3,5,7,8,9"), listOf(3, 5, 7, 8, 9)),
            Triple("周集合全在区间外时退回区间", course.copy(startWeek = 3, endWeek = 5, type = 3, selectedWeeks = "1,2"), listOf(3, 4, 5)),
            Triple("旧库的非法类型不丢课", course.copy(startWeek = 6, endWeek = 7, type = 4), listOf(6, 7)),
        )
        cases.forEach { (name, row, weeks) -> assertEquals(name, weeks, (0..20).filter(row::inWeek)) }
    }

    /** issue #23:非常规节次卡的位置就是槽位编号,即使时间恰好等于标准节次也不得被重新映射。 */
    @Test
    fun irregularNodeKeepsItsSlotEvenWhenItsTimeMatchesAPeriod() {
        val edge = course.copy(
            ownTime = true, isIrregularNode = true, isIrregularTime = true, startNode = 0, startTime = "08:00", endTime = "08:45",
        )
        assertEquals(edge, edge.normalizeNode(TimeTableUtils.DEFAULT_TIME_JSON))
    }
}
