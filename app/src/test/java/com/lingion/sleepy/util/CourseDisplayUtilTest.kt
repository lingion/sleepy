package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseDisplayUtilTest {
    /** issue 26：开关关闭用原名，打开用别名，别名为空白时回退原名。 */
    @Test
    fun displayName_usesNonBlankAliasOnlyWhenEnabled() {
        for ((case, expected) in listOf(
            ("高数" to false) to "高等数学",
            (" 高数 " to true) to "高数",
            ("   " to true) to "高等数学",
        )) {
            val course = CourseEntity(
                groupId = "g1", tableId = 1L, courseName = "高等数学", alias = case.first,
                day = 1, startNode = 3, step = 2, startWeek = 1, endWeek = 16, color = "",
            )
            assertEquals("$case", expected, CourseDisplayUtil.displayName(course, case.second))
            assertEquals("$case", expected, CourseDisplayUtil.displayName(course) { case.second })
        }
    }
}
