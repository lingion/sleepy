package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** JwEams5Parser 的 studentTableVm(s) 形态，nwpu、jmu、shuwei_new 共用。 */
class JwEams5StudentTableTest {
    private fun activity(name: String, day: Int, nodes: IntRange, weeks: Any, room: String, teacher: String) = JSONObject(mapOf(
        "courseName" to name, "weekday" to day, "startUnit" to nodes.first, "endUnit" to nodes.last, "weekIndexes" to weeks, "room" to room,
        "teachers" to JSONArray(listOf(teacher)), "credits" to 2.5, "lessonCode" to "CODE", "lessonRemark" to "备注"))
    private fun table(item: JSONObject) = JSONObject().put("activities", JSONArray().put(item))
    private fun parse(item: JSONObject) = JwEams5Parser(JSONObject().put("studentTableVm", table(item)).toString()).generateCourseList()
    private fun physics(weeks: Any) = activity("物理", 1, 3..4, weeks, "A", "王老师")
    private fun course(start: Int, end: Int, parity: Int = 0) = JwCourse("物理", "A", "王老师", 1, 3, 4, start, end, parity, credit = 2.5f, note = "CODE备注")

    @Test fun pluralAndSingularTablesReachEveryAliasWithCompleteFields() {
        val source = JSONObject()
            .put("studentTableVms", JSONArray().put(table(activity("物理", 1, 31..32, JSONArray(listOf(9, 1, 9, 5)), "A", "王老师"))))
            .put("studentTableVm", table(activity("英语", 7, 3..4, JSONArray(listOf(2, 6)), "B", "李老师"))).toString()
        val expected = listOf(1, 5, 9).map { JwCourse("物理", "A", "王老师", 1, 31, 32, it, it, credit = 2.5f, note = "CODE备注") } +
            listOf(2, 6).map { JwCourse("英语", "B", "李老师", 7, 3, 4, it, it, credit = 2.5f, note = "CODE备注") }
        for (type in listOf("nwpu", "jmu", "shuwei_new")) assertEquals(type, expected, assertUndergradAJsonImportRoutes(type, source))
    }

    @Test fun textWeeksAreReadAndAnyInvalidMemberRejectsTheCourse() {
        assertEquals(listOf(course(2, 8, 2), course(11, 15, 1)), parse(physics("1-8周(双),11-15 odd")))
        for (weeks in listOf<Any>("1-bad", "8-1", "1,garbage5", "6-6单", "0-8", "1-8(单双)", "1-8单(双)", "1-8,",
            JSONArray(listOf(1, "bad", 5)), JSONArray(listOf(0, 2)), JSONArray(listOf(1.5, 5))))
            assertEquals("$weeks", emptyList<JwCourse>(), parse(physics(weeks)))
    }

    @Test fun invalidBoundsRejectAndInvalidCreditBecomesZero() {
        for ((key, value) in listOf("weekday" to 8, "startUnit" to 0, "endUnit" to 2, "courseName" to ""))
            assertEquals("$key=$value", emptyList<JwCourse>(), parse(physics(JSONArray(listOf(2))).put(key, value)))
        for (credit in listOf("NaN", "Infinity", "-2"))
            assertEquals(credit, listOf(course(2, 2).copy(credit = 0f)), parse(physics(JSONArray(listOf(2))).put("credits", credit)))
    }
}
