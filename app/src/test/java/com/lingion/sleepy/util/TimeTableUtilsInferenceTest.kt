package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.BreakOption
import com.lingion.sleepy.data.entity.DurationOption
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.util.TimeTableUtils.EdgeClass
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 由现有作息反推智能配置: 众数课长为主课长, 少数课长与课间按首次出现分组。 */
class TimeTableUtilsInferenceTest {
    private fun rows(vararg clocks: String) = clocks.mapIndexed { i, s ->
        TimeSlotRow(i + 1, s.substringBefore('-'), s.substringAfter('-'))
    }

    @Test
    fun `infers duration and break groups and derives the same rows back`() {
        val rows = rows("08:00-08:45", "08:55-09:40", "09:50-10:20", "10:30-11:15", "12:15-13:00", "13:10-14:00")
        val edges = listOf(
            TimeSlotRow(0, "07:00", "07:59", EdgeClass.Before), TimeSlotRow(7, "22:00", "23:00", EdgeClass.After)
        )
        val config = TimeTableUtils.inferSmartPeriodConfig((rows + edges).reversed())!!
        assertEquals("08:00", config.startTime)
        assertEquals("边缘节次不参与", 6, config.totalPeriods)
        assertEquals(45, config.periodMinutes)
        assertEquals(listOf(DurationOption(30, isLong = false), DurationOption(50, isLong = true)), config.durations)
        assertEquals(listOf(null, null, 0, null, null, 1), config.periodAssignments)
        assertEquals(listOf(BreakOption(10, isLong = false), BreakOption(60, isLong = true)), config.breaks)
        assertEquals(listOf<Int?>(0, 0, 0, 1, 0), config.transitionAssignments)
        assertEquals(
            rows.map { Triple(it.node, it.start, it.end) },
            config.derive().map { Triple(it.node, it.start, it.end) }
        )
    }

    @Test
    fun `duration tie picks the earliest and previous labels are kept by minutes`() {
        val tied = rows("08:00-08:30", "08:40-09:25", "10:25-11:10", "11:20-11:50")
        val fresh = TimeTableUtils.inferSmartPeriodConfig(tied)!!
        assertEquals(30, fresh.periodMinutes)
        assertEquals(listOf(DurationOption(45, isLong = true)), fresh.durations)

        val durations = listOf(DurationOption(45, isLong = false, label = "标准课"))
        val breaks = listOf(BreakOption(10, isLong = true, label = "课间"), BreakOption(60, isLong = false, label = "午休"))
        val kept = TimeTableUtils.inferSmartPeriodConfig(tied, SmartPeriodConfig(durations = durations, breaks = breaks))!!
        assertEquals(durations, kept.durations)
        assertEquals(breaks, kept.breaks)
    }

    @Test
    fun `rows that cannot be described return null`() {
        mapOf(
            "空" to emptyList(),
            "只有边缘" to listOf(TimeSlotRow(0, "07:00", "07:30", EdgeClass.Before)),
            "节号不从 1 开始" to rows("08:00-08:45", "08:55-09:40").drop(1),
            "节号不连续" to rows("08:00-08:45", "08:55-09:40", "10:00-10:45").filter { it.node != 2 },
            "开始无法解析" to rows("bad-08:45"),
            "结束留空" to rows("08:00-"),
            "倒置" to rows("09:00-08:45"),
            "重叠" to rows("08:00-08:45", "08:40-09:20")
        ).forEach { (name, rows) -> assertNull(name, TimeTableUtils.inferSmartPeriodConfig(rows)) }
    }
}
