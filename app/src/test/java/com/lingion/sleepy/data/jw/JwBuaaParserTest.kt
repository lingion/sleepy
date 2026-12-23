package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 北航 arrangedList：每位教师各自携带周次与地点。 */
class JwBuaaParserTest {
    private fun source(vararg texts: String, overrides: Map<String, Any?> = emptyMap()): String {
        val record = JSONObject(mapOf("courseName" to "数学", "dayOfWeek" to 7, "beginSection" to 3, "endSection" to 4, "placeName" to "A",
            "credit" to "2.5", "beginTime" to "09:50", "endTime" to "11:25"))
            .put("titleDetail", JSONArray(List(8) { "" } + "课程备注"))
            .put("cellDetail", JSONArray(texts.map { JSONObject().put("text", it) }))
        for ((key, value) in overrides) if (value == null) record.remove(key) else record.put(key, value)
        return JSONObject().put("datas", JSONObject().put("arrangedList", JSONArray().put(record))).toString()
    }
    private fun parse(source: String) = assertUndergradAJsonImportRoutes("buaa", source)
    private fun course(room: String, teacher: String, start: Int, end: Int, parity: Int = 0) =
        JwCourse("数学", room, teacher, 7, 3, 4, start, end, parity, "09:50", "11:25", 2.5f, "课程备注")

    @Test fun readsTeacherFirstAndWeekFirstSegmentsWithPlaceOverrides() {
        assertEquals("教师在前", listOf(course("A", "王老师", 1, 5, 1), course("A", "李老师", 2, 8, 2)), parse(source("王老师[1-5周(单)] 李老师[2-8周(双)]")))
        assertEquals("周次在前", listOf(course("B", "王老师", 1, 5, 1), course("B", "王老师", 8, 8), course("C", "李老师", 2, 2), course("C", "李老师", 4, 4), course("C", "李老师", 8, 8)),
            parse(source("1-5周(单),8周 王老师[主讲] B", "2,4,8周 李老师 C 3节")))
    }

    @Test fun rejectsInvalidArrangementInsteadOfDefaultingWholeSemester() {
        for (text in listOf("王老师[8-1周]", "王老师[0-8周]", "王老师[1-367周]", "王老师[未知周]", "1-8周", "A101", "王老师[1-8周] 无法识别尾注"))
            assertEquals(text, emptyList<JwCourse>(), parse(source(text)))
        for ((key, value) in listOf("dayOfWeek" to 8, "beginSection" to 0, "endSection" to 2, "beginTime" to "23:00", "endTime" to "", "cellDetail" to null))
            assertEquals("$key=$value", emptyList<JwCourse>(), parse(source("王老师[1-8周]", overrides = mapOf(key to value))))
    }

    @Test fun keepsPeriodOnlyDataAndNormalizesInvalidCredit() {
        for (credit in listOf("NaN", "Infinity", "-2", JSONObject.NULL)) assertEquals("$credit", listOf(JwCourse("数学", "A", "王老师", 1, 31, 32, 1, 8)),
            parse(source("王老师[1-8周]", overrides = mapOf("credit" to credit, "dayOfWeek" to 1, "beginTime" to "", "endTime" to "", "beginSection" to 31, "endSection" to 32, "titleDetail" to null))))
    }
}
