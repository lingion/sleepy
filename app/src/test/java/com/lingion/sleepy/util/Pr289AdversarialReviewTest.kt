package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.widget.TodayRowGeometry
import com.lingion.sleepy.widget.TodayWidgetReceiver
import com.lingion.sleepy.widget.WidgetData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 作息表重叠或损坏时，今日小组件仍要显示全部课程且不超出窗口。 */
class Pr289AdversarialReviewTest {
    private fun course(id: Long, node: Int) = CourseEntity(id = id, groupId = "g$id", tableId = 1, courseName = "Course$id",
        day = 1, startNode = node, step = 1, startWeek = 1, endWeek = 20, color = "blue")

    @Test fun overlappingPeriodsFitTheWindowWithoutLosingCourses() {
        val timeJson = """[{"node":1,"start":"08:00","end":"09:40"},{"node":2,"start":"09:30","end":"10:15"}]"""
        val ownTime = course(2, 2).copy(ownTime = true, isIrregularTime = true, startTime = "09:30", endTime = "09:35")
        val data = WidgetData(date = LocalDate.of(2026, 11, 2), courses = listOf(course(1, 2), ownTime), timeJson = timeJson, hasTable = true)
        for (height in listOf(88f, 122f)) {
            val window = TodayWidgetReceiver.computeTodayWindow(data, height, null)
            val selected = window.visible.flatMap { it.row.courses }
            val spans = TodayRowGeometry.rowSpans(selected, headerSpace = false, timeJson = timeJson)
            assertEquals(setOf(1L, 2L), selected.map { it.id }.toSet())
            assertEquals(0, window.hiddenAheadCourses)
            assertTrue("$height: $spans", spans.last().bottomDp <= height - TodayRowGeometry.NAV_BAR_H_DP)
        }
    }

    @Test fun badStoredClocksCannotDropCourses() {
        val courses = listOf(course(1, 1), course(2, 2), course(3, 3))
        for (bad in listOf("not-json", """[{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"invalid","end":"10:00"}]"""))
            assertEquals(bad, setOf(1L, 2L, 3L), TodayRowGeometry.rowSpans(courses, false, bad).flatMap { it.row.courses }.map { it.id }.toSet())
    }
}
