package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 页面写明的高节次与高周次不得按常见作息截断；超出资源上限则整条拒绝。样例为按协议字段合成。 */
class JwOld19ExplicitBoundsTest {
    private fun expected(first: Int, last: Int, from: Int = 1, to: Int = 2, credit: Float = 0f) =
        listOf(JwCourse("课程甲", "A101", "甲老师", 1, first, last, from, to, credit = credit))
    private fun urp(first: Int = 1, length: Int = 2, bits: String = "11"): String {
        val place = JSONObject().put("classDay", 1).put("classSessions", first).put("continuingSession", length)
            .put("classWeek", bits).put("campusName", "A").put("teachingBuildingName", "1").put("classroomName", "01")
        val course = JSONObject().put("courseName", "课程甲").put("attendClassTeacher", "甲老师").put("timeAndPlaceList", JSONArray().put(place))
        return JSONObject().put("dateList", JSONArray().put(JSONObject().put("selectCourseList", JSONArray().put(course)))).toString()
    }
    private fun urpAjax(first: Int = 1, length: Int = 2, bits: String = "11") = JSONArray().put(JSONArray().put(JSONObject()
        .put("kcm", "课程甲").put("jsm", "甲老师").put("jxlm", "A1").put("jasm", "01").put("cxjc", length)
        .put("id", JSONObject().put("skxq", 1).put("skjc", first).put("skzc", bits)))).toString()
    private fun shcc(first: Int, length: Int) =
        "<script>var ypData=[{\"kcS\":\"课程甲\",\"js\":\"甲老师(1-2)\",\"jsmc\":\"A101\",\"xqj\":1,\"djj\":$first,\"skcd\":$length}];</script>"

    @Test fun `写明的高节次与高周次原样保留`() {
        val blank = "<td></td>".repeat(6)
        val gliet = "<table role='presentation'>" + (0..15).joinToString("") { i ->
            "<tr><td>第${i * 2 + 1}、${i * 2 + 2}节</td><td>${if (i == 15) "<div>课号:101甲老师<br>课程甲<br>(1-2)A101</div>" else ""}</td></tr>"
        } + "</table>"
        for ((type, source, courses) in listOf(
            Triple("dhu", "<table><tr><td>二十节</td><td rowspan='12'>课程甲 1-2周 甲老师 A101</td>$blank</tr></table>", expected(20, 31)),
            Triple("ecjtu", "<table class='table_border'><tr><td>上午</td><td>课程甲<br>甲老师@A101<br>1-2 31<br></td>$blank</tr></table>", expected(31, 31)),
            Triple("gliet", gliet, expected(31, 31)),
            Triple("cppu", """{"startDate":"2026-08-31","rows":[{"KCMC":"课程甲","JS":"甲老师","DDMC":"A101","XF":2.5,"SKRQ":"2026-08-31","JC":"16@上午"}]}""", expected(31, 32, 1, 1, 2.5f)),
            Triple("shcc", shcc(31, 2), expected(31, 32)),
            Triple("shcc", shcc(1, 31), expected(1, 31)),
            Triple("urp_new", urp(first = 31), expected(31, 32)),
            Triple("urp_new", urp(length = 31, bits = "0".repeat(60) + "1"), expected(1, 31, 61, 61)),
            Triple("urp_new_ajax", urpAjax(first = 31), expected(31, 32)),
            Triple("urp_new_ajax", urpAjax(length = 31, bits = "0".repeat(99) + "1"), expected(1, 31, 100, 100)),
        )) {
            assertJwRoutes(type, source, courses)
            if (source.startsWith("<")) assertDeclaredHtmlFrame(type, source, courses)
        }
    }

    @Test fun `新版 URP 超出上限的节次或周次在相加之前就拒绝`() {
        val tooMany = "1".repeat(367)
        for (source in listOf(urp(first = Int.MAX_VALUE), urp(first = 366), urp(length = 0), urp(bits = tooMany),
            urpAjax(first = Int.MAX_VALUE), urpAjax(first = 366), urpAjax(length = 0), urpAjax(bits = tooMany)))
            for (courses in listOf(JwParserRegistry.parserFor("urp_new", source).generateCourseList(), JwParserRegistry.selectBest(source).first))
                assertEquals(source.take(200), emptyList<JwCourse>(), courses)
    }
}
