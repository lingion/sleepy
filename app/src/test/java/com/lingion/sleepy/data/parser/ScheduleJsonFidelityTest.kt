package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** WakeUp JSON 与分享文本:备注、别名、颜色模式往返,以及脏数据过滤。 */
class ScheduleJsonFidelityTest {
    private val table = TimeTableEntity(id = 1, name = "表", startDate = "2026-09-07", createdAt = 0L)

    private fun parse(text: String) = ScheduleParser.parse(text, defaultTableId = 9L).getOrThrow()

    @Test
    fun noteAliasAndColorModeSurviveBothJsonFormats() {
        val course = CourseEntity(
            id = 0, groupId = "", tableId = 1, courseName = "高数", note = "带计算器", alias = "数分",
            day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16,
            color = "#FF112233", colorMode = CourseColorMode.CUSTOM,
        )
        listOf(
            ScheduleExporter.exportWakeUpJson(table, listOf(course)),
            ScheduleExporter.exportWakeUpShareText(table, listOf(course)),
        ).forEach { exported ->
            val back = parse(exported).courses.single()
            assertEquals("带计算器", back.note)
            assertEquals("数分", back.alias)
            assertEquals(CourseColorMode.CUSTOM, back.colorMode)
        }
    }

    @Test
    fun jsonNullsAreBlankAndOutOfRangeRowsAreReported() {
        val parsed = parse(
            """{"name":"表","courses":[
              {"name":"正常","teacher":null,"position":null,"note":null,"color":null,"day":1,"startNode":1,"step":2},
              {"name":"星期越界","day":0,"startNode":1,"step":2},
              {"name":"步长为零","day":1,"startNode":1,"step":0},
              {"name":"节次为零","day":1,"startNode":0,"step":1}
            ]}""",
        )
        val course = parsed.courses.single()
        assertEquals("正常", course.courseName)
        assertEquals(listOf("", "", ""), listOf(course.teacher, course.room, course.note))
        assertEquals(3, parsed.droppedLines.size)
    }

    @Test
    fun edgePeriodCoursesAreStillImported() {
        val edge = CourseEntity(
            id = 0, groupId = "", tableId = 1, courseName = "早读", day = 1, startNode = 0, step = 1,
            startWeek = 1, endWeek = 16, color = "#FF112233", isIrregularNode = true,
        )
        val back = parse(ScheduleExporter.exportWakeUpShareText(table, listOf(edge)))
        assertEquals(0, back.courses.single().startNode)
        assertEquals(true, back.courses.single().isIrregularNode)
    }
}
