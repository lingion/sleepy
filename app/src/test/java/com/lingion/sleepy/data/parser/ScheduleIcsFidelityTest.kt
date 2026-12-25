package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ICS 导出再导入的周次、字段与时间保真。 */
class ScheduleIcsFidelityTest {
    private val table = TimeTableEntity(
        id = 1, name = "大三,上;A", startDate = "2026-09-07", maxWeek = 20, nodesPerDay = 2, createdAt = 0L,
        timeJson = """[{"node":0,"start":"07:00","end":"07:45"},{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"08:55","end":"09:40"}]""",
    )

    private fun course(name: String = "高数", day: Int = 2) = CourseEntity(
        id = 3, groupId = "", tableId = 1, courseName = name, teacher = "张三", room = "A101",
        day = day, startNode = 1, step = 2, startWeek = 1, endWeek = 15, color = "#FF6750A4",
    )

    private fun parse(text: String) = ScheduleParser.parse(text, defaultTableId = 9L).getOrThrow()

    private fun roundTrip(vararg courses: CourseEntity) = parse(ScheduleExporter.exportIcs(table, courses.toList()))

    private fun unfold(text: String) = text.replace("\r\n ", "")

    @Test
    fun selectedWeeksProduceEventsOnlyInThoseWeeksAndComeBack() {
        val scattered = course().copy(type = 3, startWeek = 1, endWeek = 9, selectedWeeks = "1,3,4,9")
        val text = unfold(ScheduleExporter.exportIcs(table, listOf(scattered)))
        assertFalse(text.contains("RRULE:"))
        assertEquals(
            listOf("20260908", "20260922", "20260929", "20261103"),
            Regex("DTSTART:(\\d{8})").findAll(text).map { it.groupValues[1] }.toList(),
        )
        val back = parse(text).courses.single()
        assertEquals(3, back.type)
        assertEquals("1,3,4,9", back.selectedWeeks)
        assertEquals(1 to 9, back.startWeek to back.endWeek)
    }

    @Test
    fun oddAndEvenWeekCoursesKeepTheirParity() {
        val back = roundTrip(
            course("单周").copy(type = 1, startWeek = 1, endWeek = 15),
            course("双周", day = 3).copy(type = 2, startWeek = 2, endWeek = 16),
        ).courses.associateBy { it.courseName }
        assertEquals(Triple(1, 1, 15), back.getValue("单周").let { Triple(it.type, it.startWeek, it.endWeek) })
        assertEquals(Triple(2, 2, 16), back.getValue("双周").let { Triple(it.type, it.startWeek, it.endWeek) })
    }

    @Test
    fun separatedOddWeekRangesAreNotBridged() {
        val back = roundTrip(
            course().copy(type = 1, startWeek = 1, endWeek = 5),
            course().copy(type = 1, startWeek = 11, endWeek = 15),
        ).courses
        assertEquals(listOf(1 to 5, 11 to 15), back.map { it.startWeek to it.endWeek })
    }

    @Test
    fun emptyRoomKeepsTeacherAndCustomTime() {
        val own = course().copy(room = "", ownTime = true, startTime = "08:10", endTime = "09:40")
        val back = roundTrip(own).courses.single()
        assertEquals("", back.room)
        assertEquals("张三", back.teacher)
        assertEquals("08:10" to "09:40", back.startTime to back.endTime)
    }

    @Test
    fun olderSleepyFilesWithOmittedLinesAreReadByContent() {
        val old = "BEGIN:VCALENDAR\nVERSION:2.0\nPRODID:-//Sleepy//课程表//ZH\nBEGIN:VEVENT\n" +
            "DTSTART:20260908T081000\nDTEND:20260908T094000\nRRULE:FREQ=WEEKLY;BYDAY=TU;UNTIL=20261215T235959Z\n" +
            "SUMMARY:高数\nDESCRIPTION:第1 - 2节\\n张三\\n08:10-09:40\nEND:VEVENT\nEND:VCALENDAR\n"
        val back = parse(old).courses.single()
        assertEquals("", back.room)
        assertEquals("张三", back.teacher)
        assertEquals("08:10" to "09:40", back.startTime to back.endTime)
    }

    @Test
    fun specialCharactersNoteAndCalendarNameSurviveFoldedCrlfFile() {
        val source = course("线性代数,A 班;\\甲").copy(
            room = "第一教学楼东区三层多媒体阶梯教室,靠近北侧楼梯的那一间;备用教室B座401",
            note = "带计算器\n第二行",
        )
        val text = ScheduleExporter.exportIcs(table, listOf(source))
        assertTrue(text.endsWith("END:VCALENDAR\r\n"))
        assertTrue(text.split("\r\n").all { it.toByteArray(Charsets.UTF_8).size <= 75 })
        val parsed = parse(text)
        assertEquals("大三,上;A", parsed.tableName)
        assertEquals(20, parsed.maxWeek)
        val back = parsed.courses.single()
        assertEquals(source.courseName, back.courseName)
        assertEquals(source.room, back.room)
        assertEquals(source.note, back.note)
    }

    @Test
    fun fixedDateAndSemesterStartSurvive() {
        val fixed = course().copy(fixedDate = "2026-09-22", startWeek = 3, endWeek = 3)
        val parsed = roundTrip(fixed)
        assertEquals("2026-09-07", parsed.startDate)
        val back = parsed.courses.single()
        assertEquals("2026-09-22", back.fixedDate)
        assertEquals(3, back.startWeek)
    }

    @Test
    fun periodTimesAreLookedUpByNodeNumber() {
        val text = ScheduleExporter.exportIcs(table, listOf(course()))
        assertTrue(text.contains("DTSTART:20260908T080000\r\n"))
        assertTrue(text.contains("DTEND:20260908T094000\r\n"))
    }
}
