package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** cumtb、ahnu、hfu 共用的 lessonList 加 scheduleList：来源只给实际时间，节次由时间推算。 */
class JwCumtbParserTest {
    private fun row(id: Int, day: Int, week: Int, first: Int, last: Int, teacher: String, room: String) = JSONObject(mapOf(
        "lessonId" to id, "weekday" to day, "weekIndex" to week, "startTime" to first, "endTime" to last, "personName" to teacher,
        "room" to JSONObject(mapOf("nameZh" to room))))
    private fun wrap(vararg rows: JSONObject) = JSONObject(mapOf("result" to JSONObject(mapOf(
        "lessonList" to JSONArray(listOf(JSONObject(mapOf("id" to 1, "courseName" to "物理")), JSONObject(mapOf("id" to 2, "courseName" to "英语")))),
        "scheduleList" to JSONArray(rows.toList()))))).toString()
    private fun course(name: String, room: String, teacher: String, day: Int, nodes: IntRange, week: Int, start: String, end: String) =
        JwCourse(name, room, teacher, day, nodes.first, nodes.last, week, week, startTime = start, endTime = end)

    @Test fun allAliasesKeepTeachersClocksAndMissingFields() {
        val source = wrap(
            row(1, 1, 1, 800, 940, "王老师", "A"), row(2, 7, 8, 1400, 1650, "李老师", "B"), row(1, 2, 5, 1900, 1950, "赵老师", "C"),
            row(1, 3, 1, 800, 840, "王老师", "短课"),
            // 推算出的节次相同，但实际时间或教师不同，不能合并。
            row(1, 4, 1, 800, 850, "甲", "A"), row(1, 4, 3, 805, 855, "甲", "A"), row(1, 4, 5, 800, 850, "乙", "B"),
            row(99, 5, 5, 1000, 1050, "", "").put("personName", JSONObject.NULL).put("room", JSONObject.NULL))
        val expected = listOf(
            course("物理", "A", "王老师", 1, 1..2, 1, "08:00", "09:40"),
            course("英语", "B", "李老师", 7, 5..7, 8, "14:00", "16:50"),
            course("物理", "C", "赵老师", 2, 9..9, 5, "19:00", "19:50"),
            course("物理", "短课", "王老师", 3, 1..2, 1, "08:00", "08:40"),
            course("物理", "A", "甲", 4, 1..1, 1, "08:00", "08:50"),
            course("物理", "A", "甲", 4, 1..1, 3, "08:05", "08:55"),
            course("物理", "B", "乙", 4, 1..1, 5, "08:00", "08:50"),
            course("未知", "", "", 5, 3..3, 5, "10:00", "10:50"))
        for (type in listOf("cumtb", "ahnu", "hfu")) assertEquals(type, expected, assertUndergradAJsonImportRoutes(type, source))
    }

    @Test fun invalidOrNonIntegralFieldsNeverManufactureOccurrences() {
        for ((key, value) in listOf("weekday" to 8, "weekIndex" to 0, "startTime" to 860, "endTime" to 2400, "endTime" to 800, "weekday" to 1.5,
            "weekIndex" to 2.5, "startTime" to 800.5, "endTime" to 940.5, "lessonId" to 1.5, "weekIndex" to "bad", "startTime" to JSONObject.NULL))
            assertEquals("$key=$value", emptyList<JwCourse>(), JwCumtbParser(wrap(row(1, 1, 1, 800, 940, "王老师", "A").put(key, value))).generateCourseList())
    }
}
