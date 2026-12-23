package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/** 分享文本、WakeUp JSON、ICS 三种导出再导入必须无损。 */
class ScheduleExportRoundTripTest {
    private val table = TimeTableEntity(
        id = 1, name = "13节表", startDate = "2026-02-23", maxWeek = 18, nodesPerDay = 13,
        timeJson = """[{"node":1,"start":"08:00","end":"08:45"},{"node":12,"start":"21:00","end":"21:45"},{"node":13,"start":"21:50","end":"22:35"}]""",
        color = "#FF6750A4", isDefault = true,
        jwSchoolSourceJson = """{"schemaVersion":1,"sourceType":"jw","school":{"name":"示例大学","url":"https://jw.example.edu.cn/"}}""",
    )

    private fun course(name: String, day: Int, node: Int, step: Int, start: Int, end: Int, type: Int) = CourseEntity(
        id = 0, groupId = "", tableId = 1, courseName = name, teacher = "王立刚", room = "21B2086中(西)",
        day = day, startNode = node, step = step, startWeek = start, endWeek = end, type = type, color = "#FF6750A4",
    )

    private val courses = listOf(
        course("工科数学分析（二）", 2, 3, 3, 2, 8, 0),
        course("补实验", 4, 11, 3, 6, 6, 0),
        // issue #55:20:50-22:00 不得退化成按节次定位。
        course("晚课", 5, 11, 2, 1, 16, 0).copy(ownTime = true, startTime = "20:50", endTime = "22:00"),
    )

    private fun CourseEntity.brief() = listOf(
        courseName, teacher, room, day, startNode, step, startWeek, endWeek, type, ownTime, startTime, endTime,
    )

    @Test
    fun everyFormatKeepsCoursesPrivateTimesAndThirteenPeriods() {
        mapOf(
            "分享文本" to ScheduleExporter.exportWakeUpShareText(table, courses),
            "JSON" to ScheduleExporter.exportWakeUpJson(table, courses),
            "ICS" to ScheduleExporter.exportIcs(table, courses),
        ).forEach { (format, exported) ->
            val parsed = ScheduleParser.parse(exported, defaultTableId = 9L).getOrThrow()
            assertEquals(format, courses.map { it.brief() }.toSet(), parsed.courses.map { it.brief() }.toSet())
            assertEquals(format, 13, parsed.nodesPerDay)
            assertEquals(format, "2026-02-23", parsed.startDate)
        }
    }

    @Test
    fun jsonAlsoKeepsPeriodTimesSchoolSourceAndSelectedWeeks() {
        val scattered = course("高数", 2, 1, 2, 3, 9, 3).copy(selectedWeeks = "3,5,7,8,9")
        val parsed = ScheduleParser.parse(ScheduleExporter.exportWakeUpJson(table, listOf(scattered)), 1L).getOrThrow()
        assertEquals("3,5,7,8,9", parsed.courses.single().selectedWeeks)
        assertEquals(table.jwSchoolSourceJson, parsed.jwSchoolSourceJson)
        assertEquals(
            TimeTableUtils.parseNodes(table.timeJson).map { Triple(it.node, it.start, it.end) },
            TimeTableUtils.parseNodes(parsed.timeJson).map { Triple(it.node, it.start, it.end) },
        )
        val declared = ScheduleExporter.exportWakeUpJson(table.copy(nodesPerDay = 15), listOf(scattered))
        assertEquals("声明的节数多于作息行时以声明为准", 15, ScheduleParser.parse(declared, 1L).getOrThrow().nodesPerDay)
        val bare = """{"name":"表","courses":[{"name":"高数","day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":16,"type":0}]}"""
        assertEquals("没有 tableInfo 也能识别", "表", ScheduleParser.parse(bare, 1L).getOrThrow().tableName)
    }

    /** WakeUp 原生 JSON 用 timeList 与 startTime/endTime 字段名;空的 time 字段不得挡住它。 */
    @Test
    fun nativeWakeUpJsonHarvestsTimeList() {
        for (time in listOf("", " ", "[]")) {
            val json = """{"name":"WakeUp表","startDate":"2026-09-07",
                "tableInfo":{"time":"$time","timeList":[{"node":1,"startTime":"08:00","endTime":"09:35"},{"node":2,"startTime":"09:55","endTime":"11:30"}]},
                "courses":[{"name":"高数","teacher":"张三","position":"A101","day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":16,"type":0}]}"""
            val parsed = ScheduleParser.parse(json, 0L).getOrThrow()
            assertEquals("WakeUp表", parsed.tableName)
            assertEquals("高数", parsed.courses.single().courseName)
            assertEquals(2, parsed.nodesPerDay)
            assertEquals(listOf("08:00-09:35", "09:55-11:30"), TimeTableUtils.parseNodes(parsed.timeJson).map { "${it.start}-${it.end}" })
        }
    }
}
