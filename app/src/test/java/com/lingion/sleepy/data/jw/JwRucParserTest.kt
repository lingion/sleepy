package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 中国人民大学微人大研究生课表。字段映射来自来源解析器，数据为合成。 */
class JwRucParserTest {
    private fun lesson(name: String = "研讨{甲}", day: Any = 5, start: Any = 3, length: Any = 2, weeks: String = "1-8周") =
        JSONObject().put("title", name).put("place", "地点：明德楼301").put("teacher", "教师：王老师")
            .put("week", "$day").put("start", "$start").put("quittingTime", "$length").put("weekly", weeks)
    private fun source(vararg rows: JSONObject?, hours: List<String?> = listOf("8:00~8:45", "8:55~9:40", "10:00~10:45", "10:55~11:40")) =
        "<script>var unrelated = 'var morning ='; var data = " +
            JSONObject().put("schoolHours", JSONArray(hours)).put("course", JSONArray(rows.toList())) + "; var morning = 4;</script>"
    private fun course(first: Int, last: Int, start: String = "", end: String = "", weeks: IntRange = 1..8) =
        JwCourse("研讨{甲}", "明德楼301", "王老师", 5, first, last, weeks.first, weeks.last, 0, start, end)

    @Test fun `duration sparse weeks and clock stay attached to each meeting`() {
        assertDeclaredOnly("ruc", source(null, lesson(weeks = "1-7,11-15单周"), lesson(day = 7, start = 1, length = 1, weeks = "2,6,10周"),
            lesson("var morning = 和 \"转义\"", start = 1, weeks = "2-4双周")),
            meetings("研讨{甲}", "明德楼301", "王老师", listOf(1, 3, 5, 7, 11, 13, 15), 5, 3..4, start = "10:00", end = "11:40"),
            meetings("研讨{甲}", "明德楼301", "王老师", listOf(2, 6, 10), 7, 1..1, start = "08:00", end = "08:45"),
            meetings("var morning = 和 \"转义\"", "明德楼301", "王老师", listOf(2, 4), 5, 1..2, start = "08:00", end = "09:40"))
    }

    @Test fun `missing clock bucket does not shift following periods or invent a partial clock`() =
        assertEquals(listOf(course(1, 2, weeks = 1..1), course(3, 3, "10:00", "10:45", 2..2)), JwRucParser(source(
            lesson(start = 1, weeks = "1周"), lesson(length = 1, weeks = "2周"),
            hours = listOf("8:00~8:45", null, "10:00~10:45"))).generateCourseList())

    @Test fun `explicit periods above thirty are kept up to the resource boundary`() =
        assertEquals(listOf(course(2, 32), course(366, 366)),
            JwRucParser(source(lesson(start = 2, length = 31), lesson(start = 366, length = 1))).generateCourseList())

    @Test fun `invalid coordinates and malformed weeks have no defaults`() {
        for (bad in listOf(lesson(day = 0), lesson(day = 8), lesson(start = -1), lesson(start = 0), lesson(length = 0),
            lesson(start = 367, length = 1), lesson(start = 366, length = 2), lesson(start = Int.MAX_VALUE), lesson(length = Int.MAX_VALUE),
            lesson(weeks = "待定"), lesson(weeks = "-1-7周"), lesson(weeks = "1-7,待定"), lesson(name = ""))) {
            assertEquals("$bad", emptyList<JwCourse>(), JwRucParser(source(bad)).generateCourseList())
        }
    }
}
