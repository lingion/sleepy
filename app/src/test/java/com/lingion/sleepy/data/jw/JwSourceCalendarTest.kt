package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 来源给出的开学日期和总周数。 */
class JwSourceCalendarTest {
    private val ccibe = """{"calendar":{"startTime":"2026-9-2","allWeek":20},"wdkb":[]}"""

    @Test fun `term start is the Monday of the source date without a hardcoded default`() {
        assertEquals("2026-08-31", JwSourceCalendar.resolveStartDate(ccibe, "ccibe", ""))
        assertEquals("来源日期优先", "2026-08-31", JwSourceCalendar.resolveStartDate("""{"startDate":"2026-09-02","rows":[]}""", "cppu", "2026-09-07"))
        assertEquals("", JwSourceCalendar.resolveStartDate("{}", "ccibe", ""))
        assertEquals("不存在的日期", "", JwSourceCalendar.resolveStartDate("""{"calendar":{"startTime":"2026-02-30"}}""", "ccibe", ""))
        assertEquals("2026-09-07", JwSourceCalendar.resolveStartDate("{}", "unknown", "2026-09-07"))
    }

    @Test fun `declared week count survives draft while old and invalid drafts are handled`() {
        assertEquals(20, JwSourceCalendar.resolveWeekCount(ccibe, "ccibe"))
        for (invalid in listOf("0", "-1", "2.5", "999999999999", "null")) {
            assertEquals(invalid, 0, JwSourceCalendar.resolveWeekCount("""{"calendar":{"allWeek":$invalid}}""", "ccibe"))
        }
        assertEquals(0, JwSourceCalendar.resolveWeekCount(ccibe, "unknown"))
        val draft = JwImportDraftSnapshot(JwSchoolInfo("T", "日历测试"), emptyList(), emptyList(), termWeekCount = 20)
        val json = JwImportDraftCodec.toJson(draft)
        assertEquals(draft, JwImportDraftCodec.fromJson(json))
        assertEquals("旧草稿没有该字段", 0, JwImportDraftCodec.fromJson(JSONObject(json).apply { remove("termWeekCount") }.toString())!!.termWeekCount)
        assertNull(JwImportDraftCodec.fromJson(JSONObject(json).put("termWeekCount", 1.5).toString()))
    }
}
