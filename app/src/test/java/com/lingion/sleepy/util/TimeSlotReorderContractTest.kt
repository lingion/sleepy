package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TimeSlotReorderContractTest {
    private val rows = listOf(
        TimeSlotRow(1, "08:00", "08:45"), TimeSlotRow(2, "08:55", "09:40"),
        TimeSlotRow(3, "", ""), TimeSlotRow(4, "10:00", "10:45")
    )

    @Test
    fun `reorder moves one row and renumbers from one`() {
        val moved = TimeTableUtils.reorderTimeSlotRows(rows, 3, 1)
        assertEquals(listOf("08:00", "10:00", "08:55", ""), moved.map { it.start })
        assertEquals(listOf(1, 2, 3, 4), moved.map { it.node })
        for ((from, to) in listOf(1 to 1, -1 to 0, 0 to 4)) {
            assertSame("$from 到 $to 无效", rows, TimeTableUtils.reorderTimeSlotRows(rows, from, to))
        }
    }

    @Test
    fun `reorder is allowed only when time order and multi period courses survive`() {
        fun course(start: Int, step: Int, own: Boolean = false) = CourseEntity(
            groupId = "g", tableId = 1L, courseName = "课", day = 1, startNode = start, step = step,
            startWeek = 1, endWeek = 16, color = "", ownTime = own
        )
        listOf(
            Triple("与空行对调", 3 to 2, true), Triple("空行插到最前", 2 to 0, true), Triple("原地", 1 to 1, true),
            Triple("晚节次提前", 3 to 0, false), Triple("早节次后移", 0 to 1, false), Triple("越界", 0 to 4, false)
        ).forEach { (name, move, allowed) ->
            assertEquals(name, allowed, TimeTableUtils.canReorderTimeSlot(rows, move.first, move.second))
        }
        listOf(
            Triple("空行会拆开 1-2 节的课", course(1, 2), false),
            Triple("单节课不受影响", course(2, 1), true),
            Triple("自定义时间不看节次", course(1, 2, own = true), true)
        ).forEach { (name, course, allowed) ->
            assertEquals(name, allowed, TimeTableUtils.canReorderTimeSlot(rows, 2, 1, listOf(course)))
        }
    }
}
