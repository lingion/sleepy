package com.lingion.sleepy.data.jw

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拾光适配器桥接数据：saveImportedCourses 的课程数组，以及带学期配置的外包对象。字段合同见拾光仓 shiguang-bridge.d.ts（MIT）。 */
class JwSgAssetParserTest {
    private val type = JwProtocol.TYPE_SG_ASSET
    private val courseJson = """[{"name":"离散数学","teacher":"王老师","position":"教学楼301","day":3,"startSection":5,"endSection":6,"weeks":[1,3,7],"credit":3.5}]"""
    private val courses = listOf(1, 3, 7).map { JwCourse("离散数学", "教学楼301", "王老师", 3, 5, 6, it, it, credit = 3.5f) }
    private fun payload(config: String) = JSONObject().put("sleepySgAsset", true).put("coursesJson", courseJson).put("config", JSONObject(config)).toString()

    @Test fun `周次列表压缩为连续段与单双周，自定义钟点保留`() {
        fun runs(vararg weeks: Int) = JwSgAssetParser("""[{"name":"课","day":2,"startSection":1,"endSection":1,"weeks":${weeks.toList()}}]""")
            .generateCourseList().map { Triple(it.startWeek, it.endWeek, it.type) }.sortedBy { it.first }
        assertEquals(listOf(Triple(1, 8, 0)), runs(1, 2, 3, 4, 5, 6, 7, 8))
        assertEquals(listOf(Triple(1, 9, 1)), runs(1, 3, 5, 7, 9))
        assertEquals(listOf(Triple(2, 8, 2)), runs(2, 4, 6, 8))
        assertEquals(listOf(Triple(1, 4, 0), Triple(7, 8, 0), Triple(11, 14, 0)), runs(1, 2, 3, 4, 7, 8, 11, 12, 13, 14))
        val custom = JwSgAssetParser("""[{"name":"讲座","day":6,"isCustomTime":true,"customStartTime":"19:00","customEndTime":"20:30","weeks":[1,2]}]""").generateCourseList().single()
        assertEquals(listOf("讲座", 6, 1, 2, "19:00", "20:30"), custom.run { listOf(name, day, startWeek, endWeek, startTime, endTime) })
    }

    @Test fun `坏条目跳过而好条目保留，非课程数组返回空`() {
        assertEquals(listOf(JwCourse("好课", "", "", 4, 1, 2, 1, 2)), JwSgAssetParser("""[
          {"name":"缺节次","day":1,"weeks":[1,2]}, {"name":"非法星期","day":8,"startSection":1,"endSection":2,"weeks":[1]},
          {"name":"空周次","day":2,"startSection":1,"endSection":2,"weeks":[]}, {"name":"颠倒区间","day":3,"startSection":6,"endSection":2,"weeks":[1]},
          {"name":"好课","day":4,"startSection":1,"endSection":2,"weeks":[1,2],"teacher":"","position":""}]""").generateCourseList())
        for (bad in listOf("not json", "", """{"name":"object not array"}""")) assertTrue(bad, JwSgAssetParser(bad).generateCourseList().isEmpty())
        assertTrue(JwSgAssetParser(courseJson).confidence() >= 80)
        assertEquals(0, JwSgAssetParser("<html></html>").confidence())
    }

    @Test fun `带配置的外包对象与旧数组给出同样课程，学期周数与开学日经草稿保留`() {
        val source = payload("""{"semesterTotalWeeks":24,"semesterStartDate":"2026-09-07"}""")
        for (text in listOf(source, courseJson)) assertJwRoutes(type, text, courses)
        assertEquals(24, JwSourceCalendar.resolveWeekCount(source, type))
        assertEquals("2026-09-07", JwSourceCalendar.resolveStartDate(source, type, ""))
        assertEquals(0, JwSourceCalendar.resolveWeekCount(courseJson, type))
        assertEquals("", JwSourceCalendar.resolveStartDate(courseJson, type, ""))
        val draft = JwImportDraftSnapshot(JwSchoolInfo("T", "桥接回归"), courses, emptyList(), termStartDate = "2026-09-07", termWeekCount = 24)
        assertEquals(draft, JwImportDraftCodec.fromJson(JwImportDraftCodec.toJson(draft)))
    }

    @Test fun `无效周数不猜默认，未标记对象不读取，显式空开学日清除旧建议`() {
        for (count in listOf("0", "-1", "367", "24.5", "null", "\"bad\"")) assertEquals(count, 0, JwSourceCalendar.resolveWeekCount(payload("""{"semesterTotalWeeks":$count}"""), type))
        assertEquals("缺少周数", 0, JwSourceCalendar.resolveWeekCount(payload("{}"), type))
        val source = payload("""{"semesterTotalWeeks":24,"semesterStartDate":"2026-09-07"}""")
        assertEquals("其他协议", 0, JwSourceCalendar.resolveWeekCount(source, "unknown"))
        val unmarked = JSONObject(source).put("sleepySgAsset", false).toString()
        assertTrue(JwSgAssetParser(unmarked).generateCourseList().isEmpty())
        assertEquals(0, JwSourceCalendar.resolveWeekCount(unmarked, type))
        assertEquals("", JwSourceCalendar.resolveStartDate(unmarked, type, ""))
        for ((config, date) in listOf("""{"semesterStartDate":null}""" to "", "{}" to "2026-09-07"))
            assertEquals(config, date, JwSourceCalendar.resolveStartDate(payload(config), type, "2026-09-07"))
    }
}
