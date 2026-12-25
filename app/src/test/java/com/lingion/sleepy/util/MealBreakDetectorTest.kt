package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.GridSeparatorGeometry.Span
import org.junit.Assert.assertEquals
import org.junit.Test

/** 用餐长休息的识别，以及分隔线避开课程卡片的几何。 */
class MealBreakDetectorTest {
    private fun json(times: String) = TimeTableUtils.buildTimeJsonFromRows(times.split(",").mapIndexed { i, time ->
        val (start, end) = time.split("-")
        TimeTableUtils.TimeSlotRow(i + 1, start, end)
    })

    private fun course(node: Int, step: Int) = CourseEntity(
        groupId = "g", tableId = 1, courseName = "课", day = 1, startNode = node, step = step,
        startWeek = 1, endWeek = 16, color = ""
    )

    private fun own(start: String, end: String) =
        course(1, 1).copy(ownTime = true, isIrregularTime = true, startTime = start, endTime = end)

    private fun breaks(times: String, vararg courses: CourseEntity) =
        MealBreakDetector.detect(json(times), courses.toList()).map { it.afterRowIndex to it.minutes }

    @Test fun findsOneMiddayAndOneEveningBreakUnlessACourseCrossesIt() {
        val day = "08:00-08:45,08:55-09:40,10:40-11:25,13:00-13:45,14:00-14:45,18:30-19:15,19:30-20:15"
        assertEquals(listOf(2 to 95L, 4 to 225L), breaks(day))
        assertEquals("连堂跨过午休", listOf(4 to 225L), breaks(day, course(3, 2)))
        val noon = "10:00-10:45,11:00-11:45,13:15-14:00"
        assertEquals("自定义时间占用午休", emptyList<Any>(), breaks(noon, own("11:30", "12:30")))
        assertEquals("只标了 ownTime 的导入课同样按自己的时间", emptyList<Any>(),
            breaks(noon, own("11:30", "12:30").copy(isIrregularTime = false)))
        assertEquals("恰好在午休开始时下课", listOf(1 to 90L), breaks(noon, own("11:00", "11:45")))
        for ((name, times) in mapOf(
            "同时段两个候选" to "10:40-11:10,12:00-12:30,13:30-14:00",
            "45 分钟不算长休息" to "11:00-11:45,12:30-13:15",
            "超过 240 分钟" to "09:00-10:00,14:01-15:00",
            "只有一节" to "10:00-11:00",
            "结束不晚于开始" to "11:00-11:00,13:00-13:45"
        )) assertEquals(name, emptyList<Any>(), breaks(times))
        for (bad in listOf("bad", "[{},{}]", "[1,2]", """[{"node":1,"start":"x","end":"11:00"},{"node":2,"start":"13:00","end":"14:00"}]"""))
            assertEquals(bad, emptyList<Any>(), MealBreakDetector.detect(bad, emptyList()))
    }

    @Test fun breakRowsFollowInsertedAndHiddenDisplayRows() {
        val withEdge = TimeTableUtils.insertEdgeNode(TimeTableUtils.DEFAULT_TIME_JSON, TimeTableUtils.EdgeClass.Before, "07:30", "07:55")
        fun rows(nodeEnds: List<Int>) = MealBreakDetector.detectDisplayRowIndexes(withEdge, emptyList(), nodeEnds)
        assertEquals(setOf(4, 8), rows((0..12).toList()))
        assertEquals("占位行沿用前一节编号，休息排在占位行之后", setOf(5, 9), rows((0..4) + (4..12)))
        assertEquals("晚间隐藏后只留午休", setOf(4), rows((0..7).toList()))
    }

    @Test fun separatorSkipsCourseSpans() {
        fun segments(start: Float, end: Float, vararg spans: Span) = GridSeparatorGeometry.verticalSegments(start, end, spans.toList())
        assertEquals(listOf(Span(0f, 20f), Span(30f, 40f), Span(50f, 60f)), segments(0f, 60f, Span(40f, 50f), Span(20f, 30f)))
        assertEquals("重叠且越界的卡片", listOf(Span(25f, 30f)), segments(10f, 30f, Span(0f, 12f), Span(11f, 17f), Span(17f, 25f)))
        assertEquals("无效卡片忽略", listOf(Span(0f, 10f)), segments(0f, 10f, Span(Float.NaN, 5f), Span(6f, 5f)))
        assertEquals("卡片盖满", emptyList<Span>(), segments(0f, 10f, Span(0f, 10f)))
        assertEquals(emptyList<Span>(), segments(10f, 10f))
        assertEquals(emptyList<Span>(), segments(Float.NaN, 10f))
    }
}
