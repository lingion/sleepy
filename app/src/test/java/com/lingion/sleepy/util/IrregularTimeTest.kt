package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 自定义时间课：节次反算、占位行、分钟级行坐标与实际上课时间。 */
class IrregularTimeTest {
    private val base = TimeTableUtils.DEFAULT_TIME_JSON

    private fun own(start: String, end: String, startNode: Int = 1) = CourseEntity(
        groupId = "g", tableId = 1, courseName = "课", day = 1, startNode = startNode, step = 1,
        startWeek = 1, endWeek = 16, color = "", ownTime = true, startTime = start, endTime = end,
        isIrregularTime = true
    )

    private fun rows(actual: Pair<Float, Float>?, start: Float, end: Float, name: String) {
        assertEquals(name, start, actual!!.first, 0.0001f)
        assertEquals(name, end, actual.second, 0.0001f)
    }

    @Test fun ownTimeIsMappedToNodesWithoutLeakingAcrossTheLunchGap() {
        fun mapped(course: CourseEntity) = course.normalizeNode(base).let { it.startNode to it.step }
        assertEquals("旧节次 0 按真实时间反算", 3 to 2, mapped(own("10:00", "11:40", startNode = 0)))
        assertEquals("溢出到午休不吞下午第 5 节", 3 to 2, mapped(own("10:30", "12:30")))
        assertEquals("早于首节落到第 1 节", 1 to 1, mapped(own("07:00", "07:30")))
        for (untouched in listOf(
            own("10:00", "11:40").copy(ownTime = false), own("10:00", "11:40").copy(isIrregularNode = true),
            own("", ""), own("bad", "11:40"), own("10:00", "bad")
        )) assertEquals(untouched, untouched.normalizeNode(base))
        assertEquals("空作息表不改节次", own("10:00", "11:40"), own("10:00", "11:40").normalizeNode("[]"))
    }

    @Test fun overflowingCoursesCreateOnePlaceholderPerGap() {
        fun placeholders(vararg courses: CourseEntity) = TimeTableUtils.buildRenderSlotPlan(courses.toList(), base)
            .slots.withIndex().filter { it.value.isPlaceholder }
            .map { Triple(it.index, it.value.displayStart, it.value.displayEnd) }
        val lunch = own("10:30", "12:30")
        assertEquals(listOf(Triple(4, "11:40", "12:30")), placeholders(lunch))
        assertEquals("同一空隙取最长", listOf(Triple(4, "11:40", "13:30")), placeholders(lunch, own("12:00", "13:30")))
        assertEquals(
            listOf(Triple(4, "11:40", "12:30"), Triple(9, "17:40", "18:30")),
            placeholders(lunch, own("17:00", "18:30"))
        )
        val none = TimeTableUtils.buildRenderSlotPlan(
            listOf(own("10:00", "11:40"), lunch.copy(ownTime = false), own("bad", "12:30"), own("10:00", "bad"), own("12:30", "12:00")),
            base
        )
        assertEquals(TimeTableUtils.timeSlotsFor(base), none.slots)
        assertNull(none.slotWeights)
        assertTrue(TimeTableUtils.buildRenderSlotPlan(listOf(lunch), "[]").slots.isEmpty())
    }

    @Test fun shortPlaceholderKeepsAVisibleHeightAndContinuousCoordinates() {
        val json = base.replace("16:55", "17:05").replace("17:40", "17:50")
        val short = TimeTableUtils.buildRenderSlotPlan(listOf(own("16:40", "16:50")), json)
        assertEquals(List(7) { 1f } + 0.36f + List(5) { 1f }, short.slotWeights)
        rows(TimeTableUtils.timeToFractionalRows("16:40", "16:50", short.slots), 6 + 40f / 45, 8f, "五分钟占位")
        val lunch = TimeTableUtils.buildRenderSlotPlan(listOf(own("10:30", "12:30")), base)
        assertEquals("占位权重按分钟折算", 50f / 45, lunch.slotWeights!![4], 0.0001f)
        rows(TimeTableUtils.timeToFractionalRows("10:30", "12:30", lunch.slots), 2 + 30f / 45, 5f, "午休占位")
    }

    @Test fun clockTimesBecomeMinuteAccurateRows() {
        for ((clock, expected) in mapOf(
            ("08:00" to "08:45") to (0f to 1f),
            ("08:01" to "08:26") to (1f / 45 to 26f / 45),
            ("08:20" to "10:20") to (20f / 45 to 2 + 20f / 45),
            ("13:00" to "14:20") to (4f to 4 + 20f / 45),
            ("10:00" to "11:40") to (2f to 4f),
            ("07:00" to "23:30") to (0f to 12f)
        )) rows(TimeTableUtils.timeToFractionalRows(clock.first, clock.second, base), expected.first, expected.second, "$clock")
        for ((start, end) in listOf("bad" to "09:00", "08:00" to "bad", "09:00" to "08:00", "12:00" to "13:00"))
            assertNull("$start-$end", TimeTableUtils.timeToFractionalRows(start, end, base))
        assertNull(TimeTableUtils.timeToFractionalRows("08:00", "09:00", emptyList()))
        val withEdge = TimeTableUtils.insertEdgeNode(base, TimeTableUtils.EdgeClass.Before, "07:30", "08:00")
        rows(TimeTableUtils.timeToFractionalRows("07:40", "08:45", withEdge), 1f / 3, 2f, "前置节次是第一行，标准节次顺延")
    }

    @Test fun effectiveTimePrefersCustomClockAndNeverInventsNodeTimes() {
        val edge = """[{"node":0,"start":" 07:30 ","end":"08:00","edge":"before"},{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"08:55","end":"09:40"}]"""
        fun time(node: Int, step: Int, json: String = edge) = TimeTableUtils.effectiveCourseTime(false, "", "", node, step, json)
        fun custom(start: String, end: String) = TimeTableUtils.effectiveCourseTime(true, start, end, 0, 1, edge)
        assertEquals("08:01" to "08:26", custom("08:01", "08:26"))
        assertEquals("带秒的旧数据可读", "08:01" to "08:26", custom(" 8:01:00", "08:26:00"))
        for (bad in listOf("", "8", "x:00", "08:x", "24:00", "08:60")) {
            assertNull(bad, custom(bad, "09:00"))
            assertNull(bad, custom("08:00", bad))
        }
        assertEquals("07:30" to "08:00", time(0, 1))
        assertEquals("08:00" to "09:40", time(1, 2))
        assertNull(time(99, 1))
        assertNull(time(2, 2))
        assertNull(time(1, 0))
        assertNull(time(1, -1))
        val extreme = """[{"node":${Int.MAX_VALUE},"start":"08:00","end":"08:45"},{"node":${Int.MIN_VALUE},"start":"09:00","end":"09:45"}]"""
        assertNull("节次溢出不得回绕", time(Int.MAX_VALUE, 2, extreme))
        for (bad in listOf("broken", "[{}]", """[{"node":1,"start":"08:00"}]""",
            """[{"node":1,"start":"08:00","end":"08:45"},{"node":1,"start":"09:00","end":"09:45"}]"""))
            assertNull("坏作息不得套用默认时间: $bad", time(1, 1, bad))
    }

    @Test fun placeholderExpandsOnlyToTheTextHeight() {
        for ((weight, height, fits) in listOf(Triple(0.36f, 52f, false), Triple(0.8f, 52f, true), Triple(0.36f, 96f, true)))
            assertEquals("$weight@$height", fits, TimeTableUtils.placeholderTextFits(weight, height, 4f, 19f))
        assertEquals(23f / 52f, TimeTableUtils.placeholderExpandedWeight(52f, 4f, 19f), 0.0001f)
        assertFalse(TimeTableUtils.placeholderExpandedWeight(10f, 4f, 19f) >= 1f)
    }
}
