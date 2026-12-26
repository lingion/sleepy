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
                    1, 14, startTime = "10:00", endTime = "11:30"),
                // day key "2" (zero-based) -> 周三 (day=3); 无课程编号前缀、无教室括号
                JwCourse("Seminar Datenbanken", "", "Lehmann", 3, 1, 2,
                    1, 14, startTime = "14:00", endTime = "15:30"),
                // "virtual" (仅收藏, 未实际选课) 条目在同一天 bucket 里, 必须被跳过
            ),
            courses,
        )
    }

    @Test fun sparseDaysAndMondayArrayUseCoreNumbering() {
        val bucket = """{"id":{"start":915,"end":1045,"content":"Mathe","title":"","type":"sem"}}"""
        fun parse(schedule: String) = JwStudIpParser(
            """{"sleepyStudIp":true,"semesterBegin":1694390400,"semesterEnd":1702853999,"schedule":$schedule}"""
        ).generateCourseList()
        assertEquals(3, parse("""{"1":[],"2":$bucket}""").single().day)
        assertEquals(1, parse("[$bucket]").single().day)
        assertEquals(7, parse("""{"6":$bucket}""").single().day)
        assertTrue(parse("""{"7":$bucket}""").isEmpty())
        assertTrue(parse("""{"0":$bucket,"7":[]}""").isEmpty())
    }

    @Test fun missingDatesAndRawSchedulesAreRejected() {
        assertTrue(JwStudIpParser(RAW_SCHEDULE).generateCourseList().isEmpty())
        val missing = """{"sleepyStudIp":true,"schedule":$RAW_SCHEDULE}"""
        assertTrue(JwStudIpParser(missing).generateCourseList().isEmpty())
        assertEquals("", JwSourceCalendar.resolveStartDate(missing, JwProtocol.TYPE_STUDIP, "2026-09-07"))
        assertEquals(0, JwSourceCalendar.resolveWeekCount(missing, JwProtocol.TYPE_STUDIP))
    }

    @Test fun clipsPartialWeeksAcrossBerlinSummerTimeChange() {
        val json = """{"sleepyStudIp":true,"schedule":$RAW_SCHEDULE,
            "semesterBegin":1711753200,"semesterEnd":1712872799}"""
        val course = JwStudIpParser(json).generateCourseList().single()
        assertEquals("2024-03-25", JwSourceCalendar.resolveStartDate(json, JwProtocol.TYPE_STUDIP, "2026-09-07"))
        assertEquals(3, JwSourceCalendar.resolveWeekCount(json, JwProtocol.TYPE_STUDIP))
        assertEquals("Hörsaal 1/Labor 2", course.room)
        assertEquals(5, course.day)
        assertEquals(2, course.startWeek)
        assertEquals(2, course.endWeek)
    }

    @Test fun computesRealWeekCountWhenSemesterBoundsProvided() {
        val begin = 1_694_383_200L
        val end = 1_702_853_999L
        val json = """
            {"sleepyStudIp":true,"schedule":{"0":{"e1":{"start":800,"end":930,
              "content":"Mathematik I (Prof. Klein)","title":"(Raum A)","type":"sem"}}},
             "semesterBegin":$begin,"semesterEnd":$end}
        """.trimIndent()
        val course = JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, json).generateCourseList().single()
        assertEquals("2023-09-11", JwSourceCalendar.resolveStartDate(json, JwProtocol.TYPE_STUDIP, ""))
        assertEquals(1, course.startWeek)
        assertEquals(14, course.endWeek)
    }

    @Test fun rejectsInvalidTimesAndMalformedJsonGracefully() {
        val badTime = """{"sleepyStudIp":true,"semesterBegin":1694390400,"semesterEnd":1702853999,"schedule":{"0":{"e1":{
            "start":2500,"end":2600,"content":"X (Y)","title":"(Z)","type":"sem"}}}}"""
        assertTrue(JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, badTime).generateCourseList().isEmpty())

        assertTrue(JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, "not json at all").generateCourseList().isEmpty())
        assertTrue(JwParserRegistry.parserFor(JwProtocol.TYPE_STUDIP, "{}").generateCourseList().isEmpty())
    }

    @Test fun confidenceIsRequiresDatedWrapper() {
        assertEquals(90, JwStudIpParser(WRAPPED_ZERO_BASED).confidence())
        assertEquals(0, JwStudIpParser(RAW_SCHEDULE).confidence())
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
              "sleepyStudIp": true, "semesterBegin":1694390400, "semesterEnd":1702853999,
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

        private val RAW_SCHEDULE = """
            {
              "4": {
                "e1": {"start":915,"end":1045,
                  "content":"Praktikum Softwaretechnik (Prof. Fischer, Dr. Wagner et al.)",
                  "title":"Praktikum(Hörsaal 1), (Labor 2)", "color":"#ff0000", "type":"sem"}
              }
            }
        """.trimIndent()
    }
}
