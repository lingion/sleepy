package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JwStudIpParser] 测试。
 *
 * 夹具 JSON 的 `start`/`end`（HHMM 整数）、`content`（"编号 课名 (教师, ...)"）、
 * `title`（"课型(教室)"）字段格式逐段核实自 Stud.IP 自家 trunk 镜像仓库
 * `tleilax/studip-trunk` 的 `app/routes/Schedule.php` + `app/models/calendar/
 * schedule.php`（`getSeminarEntry()` / `entryToJson()`），不是凭空编造的——但本
 * 仓库自己没有用真实 Stud.IP 账号截取过响应，详见 [JwStudIpParser] 类注释
 * 「已知限制」。
 */
class JwStudIpParserTest {

    @Test fun parsesWrappedZeroBasedScheduleFiltersVirtualAndSplitsContentTitle() {
        val courses = JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, WRAPPED_ZERO_BASED).generateCourseList()
        assertEquals(
            listOf(
                // day key "0" (zero-based) -> 周一 (day=1)
                JwCourse("Einführung in die Informatik", "Raum 101", "Mustermann, Weber et al.", 1, 1, 2,
                    1, JwStudIpParser.FALLBACK_TOTAL_WEEKS, startTime = "10:00", endTime = "11:30"),
                // day key "2" (zero-based) -> 周三 (day=3); 无课程编号前缀、无教室括号
                // 未提供 semesterBegin/End -> 回退占位总周数 (见类注释「已知限制」第 3 条)
                JwCourse("Seminar Datenbanken", "", "Lehmann", 3, 1, 2,
                    1, JwStudIpParser.FALLBACK_TOTAL_WEEKS, startTime = "14:00", endTime = "15:30"),
                // "virtual" (仅收藏, 未实际选课) 条目在同一天 bucket 里, 必须被跳过
            ),
            courses,
        )
    }

    @Test fun parsesRawOneBasedScheduleWithoutWrapperAndMultiRoom() {
        val courses = JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, RAW_ONE_BASED).generateCourseList()
        assertEquals(1, courses.size)
        val course = courses.single()
        assertEquals("Praktikum Softwaretechnik", course.name)
        assertEquals("Hörsaal 1/Labor 2", course.room)
        assertEquals(5, course.day) // 字面键 "5" (无 "0" 键出现) -> 直接当 1~7 用, 周五
        assertEquals("09:15", course.startTime)
        assertEquals("10:45", course.endTime)
        // 占位总周数回退 (未提供 semesterBegin/semesterEnd)
        assertEquals(1, course.startWeek)
        assertEquals(JwStudIpParser.FALLBACK_TOTAL_WEEKS, course.endWeek)
    }

    @Test fun computesRealWeekCountWhenSemesterBoundsProvided() {
        // 14 周整的学期: begin=周一 00:00, end=begin+13周后的周日 23:59 => 14 周
        val begin = 1_694_000_400L // 2023-09-06 (Wed) 00:20 UTC，取整天数无所谓, 只验证周数换算
        val end = begin + 13L * 7 * 86_400L
        val json = """
            {"sleepyStudIp":true,"schedule":{"0":{"e1":{"start":800,"end":930,
              "content":"Mathematik I (Prof. Klein)","title":"(Raum A)","type":"sem"}}},
             "semesterBegin":$begin,"semesterEnd":$end}
        """.trimIndent()
        val course = JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, json).generateCourseList().single()
        assertEquals(1, course.startWeek)
        assertEquals(14, course.endWeek)
    }

    @Test fun rejectsInvalidTimesAndMalformedJsonGracefully() {
        val badTime = """{"sleepyStudIp":true,"schedule":{"0":{"e1":{
            "start":2500,"end":2600,"content":"X (Y)","title":"(Z)","type":"sem"}}}}"""
        assertTrue(JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, badTime).generateCourseList().isEmpty())

        assertTrue(JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, "not json at all").generateCourseList().isEmpty())
        assertTrue(JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, "{}").generateCourseList().isEmpty())
    }

    @Test fun confidenceIsHighForWrapperModerateForRawZeroForUnrelatedJson() {
        assertEquals(90, JwStudIpParser(WRAPPED_ZERO_BASED).confidence())
        assertEquals(60, JwStudIpParser(RAW_ONE_BASED).confidence())
        assertEquals(0, JwStudIpParser("""{"foo":"bar"}""").confidence())
        assertEquals(0, JwStudIpParser("<html></html>").confidence())
    }

    @Test fun splitContentHandlesMissingNumberPrefixAndMissingTeacherParens() {
        assertEquals("Mathe" to "Prof. X", JwStudIpParser.splitContent("Mathe (Prof. X)"))
        assertEquals("Mathe" to "Prof. X", JwStudIpParser.splitContent("01-9 Mathe (Prof. X)"))
        assertEquals("Mathe" to "", JwStudIpParser.splitContent("Mathe"))
    }

    @Test fun extractRoomsJoinsMultipleParenGroupsAndHandlesEmptyTitle() {
        assertEquals("Raum A/Raum B", JwStudIpParser.extractRooms("Vorlesung(Raum A), (Raum B)"))
        assertEquals("", JwStudIpParser.extractRooms("Vorlesung"))
        assertEquals("", JwStudIpParser.extractRooms(""))
    }

    companion object {
        // day "0" = 周一, day "2" = 周三 (与 PHP getDisplayedDays() 回退域 0~6 一致)。
        // 同一天内混了一条 "sem" (已选课) 与一条 "virtual" (仅收藏) 条目验证过滤。
        private val WRAPPED_ZERO_BASED = """
            {
              "sleepyStudIp": true,
              "schedule": {
                "0": {
                  "e1": {"start":1000,"end":1130,
                    "content":"01-123 Einführung in die Informatik (Mustermann, Weber et al.)",
                    "title":"Vorlesung(Raum 101)", "color":"#4e89c1", "type":"sem"}
                },
                "2": {
                  "e2": {"start":1400,"end":1530,
                    "content":"Seminar Datenbanken (Lehmann)",
                    "title":"Seminar", "color":"#4e89c1", "type":"sem"},
                  "e3": {"start":1600,"end":1700,
                    "content":"99-000 Vorgemerkt (Niemand)",
                    "title":"Vorlesung(Raum 999)", "color":"#4e89c1", "type":"virtual"}
                }
              }
            }
        """.trimIndent()

        // 字面键只出现 "5"（没有 "0" 键）-> 当 1~7 直接用；不带 sleepyStudIp 包装。
        private val RAW_ONE_BASED = """
            {
              "5": {
                "e1": {"start":915,"end":1045,
                  "content":"Praktikum Softwaretechnik (Prof. Fischer, Dr. Wagner et al.)",
                  "title":"Praktikum(Hörsaal 1), (Labor 2)", "color":"#ff0000", "type":"sem"}
              }
            }
        """.trimIndent()
    }
}
