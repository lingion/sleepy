package com.lingion.sleepy.widget

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 今日课程长图的行几何：行不丢失、冲突并栏、状态页不可滚动。 */
class TodayOverflowGeometryTest {
    private fun course(startNode: Int, step: Int, start: String = "", end: String = "") = CourseEntity(
        id = "$startNode$start".hashCode().toLong(), groupId = "$startNode$start", tableId = 1L, courseName = "课$startNode", day = 1,
        startNode = startNode, step = step, startWeek = 1, endWeek = 20, color = "",
        ownTime = start.isNotEmpty(), startTime = start, endTime = end, isIrregularTime = start.isNotEmpty(),
    )

    @Test
    fun `every course row fits inside the content height`() {
        val courses = (1..8).map { course(it * 2, 1) }
        val spans = TodayRowGeometry.rowSpans(courses, headerSpace = true)
        val height = TodayRowGeometry.contentHeightDp(courses, headerSpace = true)
        assertEquals(8, spans.size)
        spans.zipWithNext { above, below -> assertTrue("行不得重叠", above.bottomDp <= below.topDp) }
        assertTrue(spans.first().topDp >= 0f)
        assertEquals("内容高为末行底加留白", spans.last().bottomDp + 14f, height, 0.01f)
    }

    @Test
    fun `two text lines leave padding inside a course row`() {
        val lineHeight = 1.172f // Roboto 的 (descent - ascent) / 字号
        val text = (TodayRowGeometry.NAME_SP + TodayRowGeometry.NAME_SP - 2f) * lineHeight + 2f
        assertTrue("上下至少各留 2dp", TodayRowGeometry.ROW_H_DP - text >= 4f)
    }

    @Test
    fun `chained conflicts share one taller row`() {
        val courses = listOf(course(1, 2), course(2, 3), course(4, 2))
        val span = TodayRowGeometry.rowSpans(courses, headerSpace = false).single()
        assertEquals(63f, span.bottomDp - span.topDp, 0.01f)
        assertEquals(107f, TodayRowGeometry.contentHeightDp(courses, headerSpace = false), 0.01f)
        assertEquals(87f, TodayRowGeometry.contentHeightDp(courses, headerSpace = true), 0.01f)
    }

    // issue 37：自定义时间的课占位节次相同，但真实时间没有交集。
    @Test
    fun `conflicts are judged by clock time when the timetable is known`() {
        val courses = listOf(course(1, 2, "08:20", "09:45"), course(1, 2, "16:40", "16:50"))
        val timeJson = """[{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"08:55","end":"09:40"}]"""
        assertEquals(listOf(1, 1),
            TodayRowGeometry.rowSpans(courses, headerSpace = false, timeJson = timeJson).map { it.row.laneCount })
        assertEquals(listOf(2), TodayRowGeometry.rowSpans(courses, headerSpace = false).map { it.row.laneCount })
    }

    @Test
    fun `status pages never scroll`() {
        val data = WidgetData(LocalDate.of(2026, 9, 1), listOf(course(1, 1)), "", hasTable = true)
        assertFalse(WidgetBitmapRenderers.isTodayStatusContent(data))
        assertTrue(WidgetBitmapRenderers.isTodayStatusContent(data.copy(hasTable = false)))
        assertTrue(WidgetBitmapRenderers.isTodayStatusContent(data.copy(semesterStatus = DateUtils.SemesterStatus.AFTER_END)))
        val empty = data.copy(courses = emptyList())
        assertTrue(WidgetBitmapRenderers.isTodayStatusContent(empty))
        assertEquals(TodayRowGeometry.contentTopDp(false) + 36f, WidgetBitmapRenderers.todayContentHeightDp(empty), 0.01f)
    }
}
