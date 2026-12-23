package com.lingion.sleepy.data.jw

import com.lingion.sleepy.util.DateUtils
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 中国人民警察大学：按上课日期而不是周次返回。 */
class JwCppuParserTest {
    private fun source(start: String?, vararg rows: JSONObject) = JSONObject().put("startDate", start ?: JSONObject.NULL)
        .put("rows", JSONArray(rows.toList())).toString()
    private fun row(name: String, date: String?, node: String?) = JSONObject().put("KCMC", name).put("JS", "李老师")
        .put("DDMC", "实验楼").put("XF", 2.5).put("SKRQ", date ?: JSONObject.NULL).put("JC", node ?: JSONObject.NULL)

    @Test fun `absolute dates map back to themselves across Monday after a Wednesday term start`() {
        val source = source("2026-09-02", row("第一周", "2026-09-02", "2@上午"), row("周日", "2026-09-06", "3@下午"),
            row("第二周", "2026-09-07", "4@晚上"))
        val rows = assertDeclaredOnly("cppu", source, meetings("第一周", "实验楼", "李老师", 1..1, 3, 3..4, credit = 2.5f),
            meetings("周日", "实验楼", "李老师", 1..1, 7, 5..6, credit = 2.5f), meetings("第二周", "实验楼", "李老师", 2..2, 1, 7..8, credit = 2.5f))
        val start = JwSourceCalendar.resolveStartDate(source, "cppu", "")
        assertEquals(listOf("2026-09-02", "2026-09-06", "2026-09-07"), rows.map { DateUtils.dateOfWeek(start, it.startWeek, it.day).toString() })
    }

    @Test fun `missing dates and unknown periods cannot default to the first week or pair`() {
        for (source in listOf(source(null, row("课程", "2026-09-02", "1")), source("2026-09-02", row("课程", null, "1")))) {
            assertTrue(source, JwParserRegistry.selectBest(source, "cppu").first.isEmpty())
        }
        assertDeclaredOnly("cppu", source("2026-09-02", row("缺节", "2026-09-02", null), row("学期前", "2026-08-23", "1"),
            row("坏节", "2026-09-02", "-1@上午")))
    }
}
