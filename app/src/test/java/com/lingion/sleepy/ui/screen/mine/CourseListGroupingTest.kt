package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseListGroupingTest {
    private val monday = CourseEntity(
        groupId = "math", tableId = 1, courseName = "高等数学", teacher = "王老师", room = "A101",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#6750A4"
    )

    @Test
    fun matchingTeacherAndRoomAreSharedAcrossTimes() {
        val friday = monday.copy(day = 5, teacher = " 王老师", room = "A101 ")
        val group = groupCoursesForList(listOf(monday, friday)).single()
        assertTrue(group.hasSharedTeacherAndRoom)
    }

    @Test
    fun sameNameKeepsAllArrangementsTogetherWhenEitherDetailVaries() {
        val friday = monday.copy(day = 5, groupId = "math-friday")
        for (variant in listOf(friday.copy(room = "B202"), friday.copy(teacher = "李老师"), friday.copy(room = ""))) {
            val rows = listOf(monday, variant)
            val group = groupCoursesForList(rows).single()
            assertEquals(rows, group.rows)
            assertFalse(group.hasSharedTeacherAndRoom)
        }
    }
}
