package com.lingion.sleepy.ui.screen.edit

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 新建课程时找当前课表里的同名课程。
 * 同名的口径与归组一致 (importNameKey): 忽略大小写, 忽略首尾空格和连续空格的数量; 中间有没有空格算不同名。
 */
class FindSameNameCourseTest {

    private fun row(id: Long, name: String) = CourseEntity(
        id = id, tableId = 1, groupId = "g$id", courseName = name, day = 1,
        startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF3399DD")

    private val existing = listOf(
        row(1, "线性代数"),
        row(2, "Math 101"),
        row(3, "Physics"),
        row(9, "math 101"), // 另一组的同名课, id 更大
    )

    @Test
    fun returnsTheCourseWithTheSameName() {
        assertEquals(2L, findSameNameCourse(existing, "Math 101")?.id)
        assertEquals(1L, findSameNameCourse(existing, "线性代数")?.id)
    }

    @Test
    fun ignoresCaseSurroundingSpacesAndRepeatedSpaces() {
        assertEquals(2L, findSameNameCourse(existing, "MATH 101")?.id)
        assertEquals(2L, findSameNameCourse(existing, "  Math   101 ")?.id)
        assertEquals(1L, findSameNameCourse(existing, " 线性代数 ")?.id)
    }

    @Test
    fun anInnerSpaceStillMakesADifferentName() {
        assertNull(findSameNameCourse(existing, "线性 代数"))
        assertNull(findSameNameCourse(existing, "Math101"))
    }

    @Test
    fun withTwoSameNameCoursesTheOneCreatedFirstIsReturned() {
        assertEquals(2L, findSameNameCourse(existing.reversed(), "math 101")?.id)
    }

    @Test
    fun blankUnknownOrNothingToCompareAgainstReturnsNull() {
        assertNull(findSameNameCourse(existing, "   "))
        assertNull(findSameNameCourse(existing, "Chemistry"))
        assertNull(findSameNameCourse(emptyList(), "Math 101"))
    }
}
