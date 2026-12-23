package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Test

/** 导入时课程节次必须被所选作息表覆盖；换作息表时课程按真实时间落到新节次。 */
class ImportCoursePeriodCoverageTest {
    private fun course(node: Int = 31, step: Int = 2) = CourseEntity(
        groupId = "high", tableId = 0, courseName = "实验", day = 1,
        startNode = node, step = step, startWeek = 1, endWeek = 20, color = "#123456",
    )

    private fun rows(nodes: Iterable<Int>) = nodes.map { TimeSlotRow(it, "08:00", "08:45") }

    private fun missing(nodes: Iterable<Int>, vararg courses: CourseEntity) =
        TimeTableUtils.firstMissingCourseNode(courses.toList(), rows(nodes))

    @Test fun firstUncoveredNodeIsReportedWithoutOverflow() {
        for ((name, expected, actual) in listOf(
            Triple("短表缺高位节次", 31L, missing(1..12, course())),
            Triple("缺末节", 32L, missing(listOf(31), course())),
            Triple("首末都在但缺中间", 4L, missing(listOf(3, 5, 32), course(3, 3))),
            Triple("乱序和边缘节次完整", null, missing(listOf(366, 0, 365, 1, -1), course(365, 2), course(0, 2), course(-1, 1))),
            Triple("自定义时间课不要求节次", 31L, missing(listOf(1), course(9).copy(ownTime = true), course(9).copy(isIrregularTime = true), course())),
            Triple("超长跨度", 32L, missing(listOf(31), course(31, Int.MAX_VALUE))),
            Triple("最大节次", Int.MAX_VALUE + 1L, missing(listOf(Int.MAX_VALUE), course(Int.MAX_VALUE, 2))),
            Triple("无课程", null, missing(emptyList()))
        )) assertEquals(name, expected, actual)
    }

    @Test fun appendingExtendsOnlyAPrivateSchedule() {
        val current = TimeTableUtils.buildTimeJsonFromRows(rows(1..12))
        val incoming = TimeTableUtils.buildTimeJsonFromRows(rows(listOf(31, 32)))
        fun append(bound: Boolean) = CourseImportPolicy.timeJsonForAppend(current, incoming, 32, bound)
        assertEquals("共享作息不被导入改写", current, append(bound = true))
        assertEquals((1..32).toList(), TimeTableUtils.parseTimeSlotRows(append(bound = false)).map { it.node })
    }

    @Test fun issue28CoursesMoveToTheNodesTheyReallyOverlap() {
        fun table(spec: String) = TimeTableUtils.buildTimeJsonFromRows(spec.split(' ').mapIndexed { i, time ->
            TimeSlotRow(i + 1, time.substringBefore('-'), time.substringAfter('-'))
        })
        val evening = "18:30-19:22 19:22-20:15 20:15-21:07 21:07-22:00"
        val real = table("08:00-08:50 08:50-09:40 10:00-10:50 10:50-11:40 14:00-14:50 14:50-15:40 16:00-16:50 16:50-17:40 $evening")
        val wrong = table("08:00-08:45 08:45-09:30 09:30-10:15 10:15-11:00 11:00-11:45 12:30-13:15 13:15-14:00 14:00-14:45 " +
            "14:45-15:30 15:30-16:15 16:15-17:00 17:00-17:45 $evening")
        for ((name, from, to) in listOf(
            Triple("晚课 13-16 移到 9-12", 13 to 4, 9 to 4), Triple("早课不动", 1 to 2, 1 to 2),
            Triple("跨界课扩到全部重叠节次", 3 to 2, 2 to 3), Triple("午休课落在两节之间时保持原样", 6 to 1, 6 to 1),
            Triple("旧表没有的节次保持原样", 17 to 2, 17 to 2), Triple("边缘节次保持原样", 0 to 1, 0 to 1)
        )) assertEquals(name, to, TimeTableUtils.remapCourseNodes(from.first, from.second, wrong, real))
        assertEquals("晚于新表末节", 13 to 1, TimeTableUtils.remapCourseNodes(13, 1, wrong, table("08:00-08:50")))
    }
}
