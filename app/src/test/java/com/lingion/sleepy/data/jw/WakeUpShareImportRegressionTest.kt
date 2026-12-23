package com.lingion.sleepy.data.jw

import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test

/** Server response captured on 2026-11-16; identifiers and personal text are anonymized. */
class WakeUpShareImportRegressionTest {
    private val source = WakeUpShareProtocol.parseRawScheduleData(checkNotNull(javaClass.getResource("/wakeup/share-five-segments-sanitized.txt")).readText())
    private fun parse(parts: WakeUpShareProtocol.ShareParts) = ScheduleParser.parse(WakeUpShareClient.buildScheduleJson(parts), 42).getOrThrow()
    private fun JsonElement.text(key: String) = jsonObject.getValue(key).jsonPrimitive.content

    @Test fun allArrangementsKeepTheirOriginalFieldsAndLongLab() {
        val courses = parse(source).courses
        val keys = listOf("day", "startNode", "step", "startWeek", "endWeek", "type")
        assertEquals(35, courses.size)
        assertEquals(source.courseDetailRaw.map { raw -> listOf("Course", "Teacher", "Room").map { "$it ${raw.text("id")}" } + keys.map { raw.text(it).toInt() } },
            courses.map { listOf(it.courseName, it.teacher, it.room, it.day, it.startNode, it.step, it.startWeek, it.endWeek, it.type) })
        assertEquals("跨到第 13 节的实验课", listOf(10, 4, 13, 16), courses.single { it.startNode + it.step - 1 == 13 }.run { listOf(startNode, step, startWeek, endWeek) })
    }

    @Test fun allSourceClocksArePreservedAndOverlapIsReportedForReview() {
        val parsed = parse(source)
        val rows = TimeTableUtils.parseTimeSlotRows(parsed.timeJson)
        assertEquals(20, parsed.nodesPerDay)
        assertEquals(source.timeSlotsRaw.mapIndexed { i, raw -> Triple(i + 1, raw.text("startTime"), raw.text("endTime")) }.take(20), rows.map { Triple(it.node, it.start, it.end) })
        assertEquals("与默认作息合并后仍是原钟点", rows, TimeTableUtils.parseTimeSlotRows(TimeTableUtils.mergeMostComplete("", parsed.timeJson, parsed.nodesPerDay)))
        assertEquals("21:35" to "22:20", rows[12].start to rows[12].end)
        assertEquals(TimeTableUtils.PeriodValidationResult.Overlap(13, "22:20", 14, "21:45"), TimeTableUtils.validatePeriodRows(rows))
    }

    @Test fun ownClockIsUsedOnlyWhenEnabledAndNoteSurvives() {
        for ((enabled, clock) in listOf(true to listOf("18:40", "20:15"), false to listOf("", ""))) {
            val changed = JsonObject(source.courseDetailRaw.first().jsonObject + mapOf("ownTime" to JsonPrimitive(enabled), "startTime" to JsonPrimitive("18:40"),
                "endTime" to JsonPrimitive("20:15"), "courseNote" to JsonPrimitive("bring equipment")))
            val course = parse(source.copy(courseDetailRaw = JsonArray(listOf(changed)))).courses.single()
            assertEquals(listOf(enabled) + clock + "bring equipment", course.run { listOf(ownTime, startTime, endTime, note) })
        }
    }

    @Test fun declaredNameAndSemesterLengthSurviveOnlineJsonAndEncodedShareText() {
        val online = parse(source.copy(uiConfig = JsonObject(source.uiConfig + ("maxWeek" to JsonPrimitive(19)))))
        assertEquals("WakeUp source term" to 19, online.tableName to online.maxWeek)
        val body = """{"name":"term","tableInfo":{"maxWeek":19},"courses":[{"name":"lab","day":2,"startNode":10,"step":4,"startWeek":13,"endWeek":16,"type":0}]}"""
        val encoded = java.net.URLEncoder.encode(Json.parseToJsonElement(body).jsonObject.getValue("courses").toString(), "UTF-8")
        val shared = buildJsonObject { put("name", "term"); put("tableInfo", buildJsonObject { put("maxWeek", 19) }); put("courseDetailJson", encoded) }
        for (text in listOf(body, shared.toString())) assertEquals(text, 19, ScheduleParser.parse(text, 42).getOrThrow().maxWeek)
    }
}
