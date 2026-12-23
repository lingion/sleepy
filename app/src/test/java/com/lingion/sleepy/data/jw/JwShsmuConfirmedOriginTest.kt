package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 上海交大医学院按日期排课，周次只能由用户确认过的开学日期换算。 */
class JwShsmuConfirmedOriginTest {
    private val capture = """{"sleepyShsmuCapture":true,"rangeStart":"2026-10-12","rangeEnd":"2026-10-18","list":[{"Curriculum":"解剖学","Start":"2026-10-13T08:00:00","End":"2026-10-13T09:30:00","Teacher":"张老师","ClassroomAcademy":"实验室"}]}"""
    private fun origin(source: String) = JwSourceCalendar.resolveStartDate(source, "shsmu", "")
    private fun parse(source: String) = assertUndergradAJsonImportRoutes(type = "shsmu", source = source)
    private fun bind(date: String, basis: JwShsmuCaptureCalendar.Basis) = JwShsmuCaptureCalendar.bind(capture, date, basis)
    private fun lesson(week: Int) = JwCourse("解剖学", "实验室", "张老师", 2, 1, 2, week, week, startTime = "08:00", endTime = "09:30")

    @Test fun `未经确认的日期来源一律不导入`() {
        for ((label, source) in listOf("没有开学日期" to JSONObject(capture), "旧版推断的周一" to JSONObject(capture).put("semesterStartDate", "2026-10-12"),
            "所选日期范围" to JSONObject(capture).put("semesterStartDate", "2026-10-12").put("semesterStartBasis", "selected-date-range"))) {
            assertEquals(label, "", origin(source.toString()))
            assertTrue(label, parse(source.toString()).isEmpty())
        }
        assertThrows("开学日晚于已采集的课", IllegalArgumentException::class.java) { bind("2026-10-19", JwShsmuCaptureCalendar.Basis.USER_CONFIRMED) }
    }

    @Test fun `确认开学日期后换算周次，改期时上课日期不变`() {
        for ((date, basis, week) in listOf(Triple("2026-09-07", JwShsmuCaptureCalendar.Basis.USER_CONFIRMED, 6), Triple("2026-09-14", JwShsmuCaptureCalendar.Basis.EXISTING_TABLE, 5))) {
            val source = bind(date, basis)
            assertEquals(date, origin(source))
            assertEquals(date, listOf(lesson(week)), parse(source))
            assertEquals(LocalDate.of(2026, 10, 13), LocalDate.parse(date).plusWeeks(week - 1L).plusDays(1))
        }
        assertEquals(listOf(lesson(5)), JwShsmuCaptureCalendar.rebase(listOf(lesson(6)), "2026-09-07", "2026-09-14"))
    }

    @Test fun `没有采集标记的历史数据沿用固定基准`() {
        val old = capture.replace("\"sleepyShsmuCapture\":true,", "").replace("2026-10-13", "2025-09-16")
        assertEquals("2025-09-15", origin(old))
        assertEquals(listOf(lesson(1)), parse(old))
    }

    @Test fun `草稿保留原始开学日期，无效日期拒绝恢复，旧草稿仍可读`() {
        val snapshot = JwImportDraftSnapshot(JwSchoolInfo("S", "上海交通大学医学院", type = "shsmu"), listOf(lesson(6)), emptyList(), termStartDate = "2026-09-14")
        fun draft(origin: String?) = JSONObject(JwImportDraftCodec.toJson(snapshot)).apply { if (origin == null) remove("datedCourseOrigin") else put("datedCourseOrigin", origin) }.toString()
        val restored = JwImportDraftCodec.fromJson(draft("2026-09-07"))!!
        assertEquals("2026-09-07", JSONObject(JwImportDraftCodec.toJson(restored)).optString("datedCourseOrigin"))
        assertEquals("2026-09-14", restored.termStartDate)
        assertEquals(listOf(lesson(6)), restored.courses)
        for (bad in listOf("2026-02-30", "2026-09-08", "bad")) assertNull(bad, JwImportDraftCodec.fromJson(draft(bad)))
        assertNotNull(JwImportDraftCodec.fromJson(draft(null)))
    }
}
