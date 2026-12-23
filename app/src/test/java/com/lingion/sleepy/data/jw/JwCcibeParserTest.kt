package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

/** 重庆对外经贸学院：整学期响应，或按请求周次逐周采集的响应。 */
class JwCcibeParserTest {
    private fun row(name: String, day: String, nodes: String, from: Any?, to: Any?) = JSONObject()
        .put("kcmc", name).put("xqj", day).put("jc", nodes).put("qsz", from ?: JSONObject.NULL)
        .put("jsz", to ?: JSONObject.NULL).put("jxdd", "A楼").put("jsxm", "张老师")
    private fun term(vararg rows: JSONObject) = JSONObject().put("calendar",
        JSONObject().put("startTime", "2026-9-2").put("allWeek", 20)).put("wdkb", JSONArray(rows.toList())).toString()

    private fun weekly(change: JSONArray.() -> Unit = {}): String {
        val calendar = JSONObject().put("id", "term-a").put("allWeek", 3).put("startTime", "2026-09-02")
        val weeks = JSONArray((1..3).map { week -> JSONObject().put("week", week).put("data", JSONObject().put("calendar", calendar)
            .put("wdkb", JSONArray(if (week == 2) emptyList() else listOf(row("逐周课程", "三", "1,3", 1, 20))))) })
        return JSONObject().put("calendar", calendar).put("weeks", weeks.apply(change)).toString()
    }

    @Test fun `term response keeps row weeks and weekly response uses the requested week`() {
        assertDeclaredOnly("ccibe", term(row("课程甲", "一", "1-2", 1, 3), row("课程乙", "日", "11", 9, 9)),
            meetings("课程甲", "A楼", "张老师", 1..3, 1, 1..2), meetings("课程乙", "A楼", "张老师", 9..9, 7, 11..11))
        assertDeclaredOnly("ccibe", weekly(), meetings("逐周课程", "A楼", "张老师", listOf(1, 3), 3, listOf(1, 3)))
    }

    @Test fun `missing or fractional weeks and unknown weekday never become week one`() {
        assertDeclaredOnly("ccibe", term(row("缺周", "一", "1-2", null, null), row("半周", "一", "1-2", 1, null),
            row("坏日", "九", "1-2", 1, 2), row("小数周", "一", "1-2", 1.5, 2)))
    }

    @Test fun `incomplete repeated or mixed term weekly responses fail as a whole`() {
        for ((name, source) in mapOf(
            "缺一周" to weekly { remove(1) },
            "周次重复" to weekly { getJSONObject(2).put("week", 1) },
            "缺课表字段" to weekly { getJSONObject(2).getJSONObject("data").remove("wdkb") },
            "学期不同" to weekly { getJSONObject(2).getJSONObject("data").put("calendar", JSONObject().put("id", "term-b")) },
        )) {
            assertTrue(name, runCatching { JwCcibeParser(source).generateCourseList() }.isFailure)
            assertTrue(name, JwParserRegistry.selectBest(source, "ccibe").first.isEmpty())
        }
    }
}
