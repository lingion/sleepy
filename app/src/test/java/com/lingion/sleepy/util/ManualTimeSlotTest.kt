package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.repository.remapRenumberedEdgeCourses
import com.lingion.sleepy.util.TimeTableUtils.EdgeClass.After
import com.lingion.sleepy.util.TimeTableUtils.EdgeClass.Before
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 手动增删改节次: 填完整才按时间归位, 边缘节次与未填完的卡片各守其位。 */
class ManualTimeSlotTest {
    private val two = listOf(TimeSlotRow(1, "08:00", "08:45"), TimeSlotRow(2, "10:00", "10:45"))

    private fun edit(rows: List<TimeSlotRow>, node: Int, start: String? = null, end: String? = null) =
        TimeTableUtils.updateManualRowTime(rows, node, start, end)

    /** 按显示顺序输出「节号@开始时间」。 */
    private fun List<TimeSlotRow>.order() = joinToString(" ") { "${it.node}@${it.start}" }

    private fun assertRoundTrips(rows: List<TimeSlotRow>) =
        assertEquals(rows, TimeTableUtils.parseTimeSlotRows(TimeTableUtils.buildTimeJsonFromRows(rows)))

    @Test
    fun `blank card joins its chronological place only when both clocks are valid`() {
        val draft = TimeTableUtils.appendEmptyRow(TimeTableUtils.appendEmptyRow(two))
        assertEquals("1@08:00 2@10:00 3@ 4@", draft.order())

        val startOnly = edit(draft, 3, start = "09:00")
        assertEquals("只填开始不动", "1@08:00 2@10:00 3@09:00 4@", startOnly.order())
        assertEquals("补上结束后归位", "1@08:00 2@09:00 3@10:00 4@", edit(startOnly, 3, end = "09:45").order())
        assertEquals("先填结束也行, 可排到最前", "1@07:00 2@08:00 3@10:00 4@",
            edit(edit(draft, 3, end = "07:45"), 3, start = "07:00").order())
        assertEquals("最晚的接在已有节次后", "1@08:00 2@10:00 3@12:00 4@", edit(draft, 4, "12:00", "12:45").order())

        for ((start, end) in listOf("09:45" to "09:00", "09:00" to "09:00", "26:00" to "26:45")) {
            val invalid = edit(draft, 3, start, end)
            assertEquals("$start-$end 原位等待修正", "1@08:00 2@10:00 3@$start 4@", invalid.order())
            assertEquals(end, invalid[2].end)
        }
        assertEquals("节号不存在", draft, edit(draft, 9, "09:00", "09:45"))
    }

    @Test
    fun `established card keeps its node while its clocks are edited`() {
        val rows = two + TimeSlotRow(3, "12:00", "12:45")
        val broken = edit(rows, 1, start = "11:00")
        assertEquals("1@11:00 2@10:00 3@12:00", broken.order())
        assertEquals("修好后仍不重排", "1@11:00 2@10:00 3@12:00", edit(broken, 1, end = "11:45").order())
        assertEquals("追加空卡也不重排", "1@11:00 2@10:00 3@12:00 4@", TimeTableUtils.appendEmptyRow(broken).order())
    }

    @Test
    fun `insertion shifts after edges and course mapping but never before edges`() {
        var json = TimeTableUtils.buildTimeJsonFromRows(two)
        json = TimeTableUtils.insertEdgeNode(json, Before, "06:30", "07:00")
        json = TimeTableUtils.insertEdgeNode(json, After, "22:00", "22:30")
        json = TimeTableUtils.insertEdgeNode(json, After, "22:30", "23:00")
        val draft = TimeTableUtils.appendEmptyRow(TimeTableUtils.appendEmptyRow(TimeTableUtils.parseTimeSlotRows(json)))
        assertEquals("空卡排在边缘节次之后", "0@06:30 1@08:00 2@10:00 5@22:00 6@22:30 3@ 4@", draft.order())

        for (blank in listOf(3, 4)) {
            val filled = edit(draft, blank, "09:00", "09:45")
            assertEquals("填第 $blank 张", "0@06:30 1@08:00 2@09:00 3@10:00 5@22:00 6@22:30 4@", filled.order())
        }
        val done = TimeTableUtils.removeAndRenumber(edit(draft, 3, "09:00", "09:45"), 4)
        assertEquals("0@06:30 1@08:00 2@09:00 3@10:00 4@22:00 5@22:30", done.order())
        assertEquals(listOf(Before, null, null, null, After, After), done.map { it.edgeClass })
        assertTrue(TimeTableUtils.validatePeriodRows(done) is TimeTableUtils.PeriodValidationResult.Valid)
        assertRoundTrips(done)
        assertEquals("课程跟随原钟点", 4 to 1, TimeTableUtils.remapCourseNodes(3, 1, json, TimeTableUtils.buildTimeJsonFromRows(done)))
        val hours = TimeTableUtils.buildTimeJsonFromRows((8..10).map { TimeSlotRow(it - 7, "%02d:00".format(it), "%02d:00".format(it + 1)) })
        val nine = TimeTableUtils.buildTimeJsonFromRows(listOf(TimeSlotRow(1, "09:00", "10:00")))
        assertEquals("首尾相接的邻节不算重叠", 2 to 1, TimeTableUtils.remapCourseNodes(1, 1, nine, hours))
    }

    @Test
    fun `deleting a standard period renumbers rows and moves after edge courses together`() {
        val original = listOf(
            TimeSlotRow(-1, "06:00", "06:30", Before), TimeSlotRow(0, "07:00", "07:30", Before),
            TimeSlotRow(1, "08:00", "08:45"), TimeSlotRow(2, "10:00", "10:45"), TimeSlotRow(3, "12:00", "12:45"),
            TimeSlotRow(4, "20:00", "20:30", After), TimeSlotRow(5, "21:00", "21:30", After)
        )
        val deleted = TimeTableUtils.removeAndRenumber(original, 2)
        assertEquals("-1@06:00 0@07:00 1@08:00 2@12:00 3@20:00 4@21:00", deleted.order())
        assertRoundTrips(deleted)

        fun course(id: Long, node: Int, irregular: Boolean = true) = CourseEntity(
            id = id, tableId = 1, groupId = "g$id", courseName = "课$id", day = 1, startNode = node, step = 1,
            startWeek = 1, endWeek = 16, color = "", isIrregularNode = irregular
        )
        val courses = listOf(course(1, -1), course(2, 0), course(3, 4), course(4, 5), course(5, 2, irregular = false))
        val remapped = remapRenumberedEdgeCourses(
            courses, TimeTableUtils.buildTimeJsonFromRows(original), TimeTableUtils.buildTimeJsonFromRows(deleted)
        )
        assertEquals(courses.zip(listOf(-1, 0, 3, 4, 2)) { c, node -> c.copy(startNode = node) }, remapped)
    }

    @Test
    fun `deleting keeps unfinished cards at the tail and invalid established cards in place`() {
        val rows = listOf(
            TimeSlotRow(0, "06:00", "06:30", Before), TimeSlotRow(1, "11:00", "08:45"), TimeSlotRow(2, "10:00", "10:45"),
            TimeSlotRow(5, "22:00", "22:30", After), TimeSlotRow(3, "", ""), TimeSlotRow(4, "", "")
        )
        val deleted = TimeTableUtils.removeAndRenumber(rows, 2)
        assertEquals("0@06:00 1@11:00 4@22:00 2@ 3@", deleted.order())
        assertEquals(listOf(false, false, false, true, true), deleted.map { it.pendingManualInsertion })
    }
}
