package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 树维 table0 矩阵：数组下标决定星期与节次，周次位图第 0 位保留不用。 */
class JwShuweiMatrixTest {
    private fun course(name: String, teacher: String, room: String, weeks: String) =
        JSONObject(mapOf("courseName" to name, "teacherName" to teacher, "roomName" to room, "vaildWeeks" to weeks))
    private fun matrix(units: Int?, vararg entries: Pair<Int, JSONObject>): JSONObject {
        val slots = List(entries.maxOf { it.first } + 1) { JSONArray() }
        for ((index, item) in entries) slots[index].put(item)
        return JSONObject().put("activities", JSONArray(slots)).apply { if (units != null) put("unitCount", units) }
    }
    private fun parse(source: JSONObject) = JwShuweiParser(source.toString()).generateCourseList()
    private val physics = course("物理", "王老师", "A", "010")

    @Test fun positionDecidesDayAndNodeAndBitmapKeepsHoles() {
        assertEquals(listOf(
            JwCourse("物理(理论)", "A", "王老师", 1, 32, 32, 1, 1), JwCourse("物理(理论)", "A", "王老师", 1, 32, 32, 5, 5), JwCourse("物理(理论)", "A", "王老师", 1, 32, 32, 8, 8),
            JwCourse("英语", "B", "李老师", 1, 32, 32, 2, 2), JwCourse("英语", "B", "李老师", 1, 32, 32, 6, 6),
            JwCourse("数学", "C", "陈老师", 2, 1, 1, 1, 1), JwCourse("数学", "C", "陈老师", 2, 1, 1, 2, 2), JwCourse("数学", "C", "陈老师", 2, 1, 1, 3, 3),
        ), parse(matrix(32, 31 to course("物理(理论)", "王老师", "A", "010001001"), 31 to course("英语", "李老师", "B", "0010001"), 32 to course("数学", "陈老师", "C", "0111"))))
    }

    @Test fun unitCountFallsBackToCourseUnitsThenTwelve() {
        val source = matrix(null, 12 to physics)
        assertEquals("缺省十二节", listOf(JwCourse("物理", "A", "王老师", 2, 1, 1, 1, 1)), parse(source))
        source.put("courseUnits", JSONArray(List(4) { JSONObject() }))
        assertEquals("按 courseUnits 数量", listOf(JwCourse("物理", "A", "王老师", 4, 1, 1, 1, 1)), JwShuweiParser("index.js');$source").generateCourseList())
    }

    @Test fun reservedWeekZeroAndMalformedInputNeverShiftTheTimetable() {
        assertEquals(listOf(JwCourse("物理", "A", "王老师", 1, 1, 1, 1, 1)), parse(matrix(12, 0 to course("物理", "王老师", "A", "110"))))
        for (mask in listOf("100", "", "01x1", "0000")) assertEquals("位图[$mask]", emptyList<JwCourse>(), parse(matrix(12, 0 to course("物理", "王老师", "A", mask))))
        for (count in listOf(0, -1)) assertEquals("节数 $count", emptyList<JwCourse>(), parse(matrix(count, 0 to physics)))
        assertEquals("第八天", emptyList<JwCourse>(), parse(matrix(12, 84 to physics)))
    }

    @Test fun everySourceAliasReachesTheMatrixReader() {
        for (type in listOf("shuwei_m", "shuwei_json", "xatu_shuwei", "sias_shuwei", "snut_shuwei", "uestc_shuwei", "hunnu_shuwei", "xsyu_shuwei"))
            assertEquals(type, listOf(JwCourse("物理", "A", "王老师", 1, 1, 1, 1, 1)), assertUndergradAJsonImportRoutes(type, matrix(12, 0 to physics).toString()))
    }
}
