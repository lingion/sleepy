package com.lingion.sleepy.data.parser

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.TimeTableUtils
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** ICS 导入:WakeUp 导出、东北大学真实文件,以及 Sleepy 再导出后的闭环。 */
class ScheduleParserIcsTest {
    private fun parse(text: String) = ScheduleParser.parse(text, defaultTableId = 7L).getOrThrow()

    private fun event(
        name: String, date: String, until: String, nodes: String, room: String, teacher: String,
        start: String = "0820", end: String = "1000", interval: Int = 1,
    ) = """
        BEGIN:VEVENT
        SUMMARY:$name
        DTSTART;TZID=Asia/Shanghai:${date}T${start}00
        DTEND;TZID=Asia/Shanghai:${date}T${end}00
        RRULE:FREQ=WEEKLY;UNTIL=${until}T160000Z;INTERVAL=$interval
        LOCATION:$room $teacher
        DESCRIPTION:第${nodes}节\n$room\n$teacher
        END:VEVENT
    """.trimIndent()

    private fun calendar(vararg events: String) =
        "BEGIN:VCALENDAR\nVERSION:2.0\nPRODID:-//YZune//WakeUpSchedule//EN\n${events.joinToString("\n")}\nEND:VCALENDAR"

    private fun CourseEntity.brief() =
        listOf(courseName, teacher, room, day, startNode, step, startWeek, endWeek, type)

    @Test
    fun wakeUpExportRestoresWeeksPeriodsTeacherAnchorAndTimes() {
        val biweekly = listOf("20260910" to "20260916", "20260924" to "20260930", "20261008" to "20261014", "20261022" to "20261028")
        val parsed = parse(
            calendar(
                event("算法", "20260831", "20261122", "1 - 2", "三教337", "王锐"),
                *biweekly.map { (from, to) -> event("毛概", from, to, "5 - 6", "二教B121", "赵丽娜", "1320", "1500") }.toTypedArray(),
                event("创业基础", "20260908", "20260914", "9 - 10", "二教B203", "李力", "1800", "1930"),
                event("创业基础", "20261013", "20261019", "9 - 10", "二教B203", "李力", "1800", "1930"),
                event("线性代数", "20260911", "20260917", "1 - 2", "二教B203", "张艳妮", interval = 2),
                event("Linux实训", "20261221", "20261227", "1 - 4", "三教337", "辛钢", "0820", "1200"),
            ),
        )
        assertEquals("学期锚点是最早事件所在周", "2026-08-31", parsed.startDate)
        assertEquals(
            setOf(
                listOf("算法", "王锐", "三教337", 1, 1, 2, 1, 12, 0),
                listOf("毛概", "赵丽娜", "二教B121", 4, 5, 2, 2, 8, 2),
                // 第 2、7 周不构成双周序列,必须保持两行。
                listOf("创业基础", "李力", "二教B203", 2, 9, 2, 2, 2, 0),
                listOf("创业基础", "李力", "二教B203", 2, 9, 2, 7, 7, 0),
                listOf("Linux实训", "辛钢", "三教337", 1, 1, 4, 17, 17, 0),
            ),
            parsed.courses.filter { it.courseName != "线性代数" }.map { it.brief() }.toSet(),
        )
        assertEquals("单条 INTERVAL=2 事件至少保住起始周", 2, parsed.courses.single { it.courseName == "线性代数" }.startWeek)
        assertTrue("WakeUp 事件不带 Sleepy 时间行", parsed.courses.none { it.ownTime || it.startTime.isNotEmpty() })
        val rows = TimeTableUtils.parseNodes(parsed.timeJson).associateBy { it.node }
        assertEquals(
            listOf("08:20", "12:00", "13:20", "15:00", "18:00", "19:30"),
            listOf(rows[1]!!.start, rows[4]!!.end, rows[5]!!.start, rows[6]!!.end, rows[9]!!.start, rows[10]!!.end).map { it.toString() },
        )
        assertEquals(10, parsed.nodesPerDay)
    }

    /** 逐周换教室不是单双周;隔周同教室才是。 */
    @Test
    fun alternatingRoomsAreNotMistakenForBiweeklyCourses() {
        fun weekly(room: String, weeks: Long): String {
            val date = LocalDate.of(2026, 9, 1).plusWeeks(weeks).toString().replace("-", "")
            return event("管理心理学", date, date, "9 - 10", room, "段鑫星", "1900", "2035")
        }
        assertEquals(
            listOf("管理心理学", "段鑫星", "博1-A102", 2, 9, 2, 1, 3, 0),
            parse(calendar(weekly("博1-A102", 0), weekly("博5-BC区线上教室", 1), weekly("博1-A102", 2))).courses.single().brief(),
        )
        assertEquals(
            listOf("管理心理学", "段鑫星", "博1-A102", 2, 9, 2, 1, 7, 1),
            parse(calendar(*listOf(0L, 2L, 4L, 6L).map { weekly("博1-A102", it) }.toTypedArray())).courses.single().brief(),
        )
    }

    /** 有节次但没有结束时间的事件仍是课程,只是不能据此编出作息;两者都没有则无法落位。 */
    @Test
    fun eventWithoutEndTimeDoesNotInventATimetable() {
        val bare = "BEGIN:VEVENT\nSUMMARY:%s\nDTSTART;TZID=Asia/Shanghai:20260831T082000\nRRULE:FREQ=WEEKLY;INTERVAL=1\n%sEND:VEVENT"
        val parsed = parse(calendar(bare.format("裸课", "DESCRIPTION:第1 - 2节\n"), bare.format("无节次", "")))
        assertEquals(listOf("裸课" to 1), parsed.courses.map { it.courseName to it.startNode })
        assertEquals("", parsed.timeJson)
        assertEquals("空日历得到空课表而不是失败", 0, parse(calendar()).courses.size)
    }

    /** issue #28:真实东北大学文件。连排事件不得把同一时刻的单块课拉长,也不得让节次时间倒挂。 */
    @Test
    fun realNeuFileKeepsAtomicBlocksAndSurvivesReexport() {
        val ics = javaClass.getResourceAsStream("/neu-schedule-2026-2027-1.ics")!!.bufferedReader().use { it.readText() }
        val first = parse(ics)
        assertEquals(
            setOf(1 to 2, 1 to 4, 3 to 2, 5 to 2, 5 to 4, 7 to 2, 9 to 4),
            first.courses.map { it.startNode to it.step }.toSet(),
        )
        assertEquals(12, first.nodesPerDay)
        val rows = TimeTableUtils.parseTimeSlotRows(first.timeJson)
        assertEquals((1..12).toList(), rows.map { it.node })
        rows.forEach { assertTrue("$it", it.start < it.end) }
        rows.zipWithNext().forEach { (a, b) -> assertTrue("$a 之后是 $b", a.start < b.start) }
        assertEquals(listOf("08:00", "10:00", "14:00", "16:00", "18:30"), listOf(1, 3, 5, 7, 9).map { rows[it - 1].start })
        assertEquals(listOf("09:40", "11:40", "15:40", "17:40", "22:00"), listOf(2, 4, 6, 8, 12).map { rows[it - 1].end })

        val table = TimeTableEntity(
            id = 7L, name = "neu", startDate = first.startDate, maxWeek = first.courses.maxOf { it.endWeek },
            timeJson = first.timeJson, createdAt = 0L,
        )
        val second = parse(ScheduleExporter.exportIcs(table, first.courses))
        assertEquals(first.courses.size, second.courses.size)
        assertEquals(12, second.nodesPerDay)
        fun spans(courses: List<CourseEntity>) = courses.groupBy { Triple(it.day, it.startNode, it.step) }
            .mapValues { (_, rows) -> rows.minOf { it.startWeek } to rows.maxOf { it.endWeek } }
        assertEquals(spans(first.courses), spans(second.courses))
    }
}
