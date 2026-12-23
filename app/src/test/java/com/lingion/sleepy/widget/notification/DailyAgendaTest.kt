package com.lingion.sleepy.widget.notification

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyAgendaTest {
    private val date = LocalDate.of(2026, 10, 14)

    private fun course(id: Long, table: Long, name: String = "Math") = CourseEntity(
        id = id, tableId = table, groupId = "g$id", courseName = name, day = 1,
        startNode = 1, step = 1, startWeek = 1, endWeek = 20, color = "#FF6750A4", teacher = "A", room = "101",
    )

    private fun entry(
        id: Long, table: Long = id, start: String = "08:00", end: String = "09:00",
        teacher: String = "A", room: String = "101", tableName: String = "Table $table",
    ) = DailyTableCourses(
        TimeTableEntity(id = table, name = tableName, startDate = "2026-09-01"),
        listOf(course(id, table).copy(teacher = teacher, room = room, ownTime = true, startTime = start, endTime = end)),
    )

    private fun agenda(vararg tables: DailyTableCourses) =
        buildDailyAgenda(date, buildDailyScheduleSummary(tables.toList()), tables.map { it.table })

    private fun labels(vararg names: String) = notificationSourceLabels(
        names.mapIndexed { i, name -> entry(i + 1L, tableName = name).table }, "Unnamed",
    )

    @Test
    fun `summary sorts by actual start and keeps courses without a usable time last`() {
        fun table(id: Long, first: String) = TimeTableEntity(
            id = id, name = "Table $id", startDate = "2026-09-01",
            timeJson = """[{"node":1,"start":"$first","end":"10:00"},{"node":2,"start":"14:00","end":"15:00"}]""",
        )
        fun own(id: Long, table: Long, start: String) = course(id, table).copy(ownTime = true, startTime = start)
        val first = table(1, "08:00")
        val second = table(2, "09:00")
        val broken = table(3, "08:00").copy(timeJson = "invalid")
        val entries = buildDailyScheduleSummary(listOf(
            DailyTableCourses(first, listOf(course(3, 1).copy(startNode = 2), course(1, 1),
                course(6, 1).copy(startNode = 99), own(7, 1, "bad-time"))),
            DailyTableCourses(second, listOf(course(2, 2), own(4, 2, "07:30"))),
            DailyTableCourses(broken, listOf(course(8, 3), own(5, 3, "09:15"))),
            DailyTableCourses(table(4, "08:00"), emptyList()),
        )).entries
        assertEquals(listOf(4L, 1L, 2L, 5L, 3L, 6L, 7L, 8L), entries.map { it.course.id })
        assertEquals(
            listOf("07:30", "08:00", "09:00", "09:15", "14:00").map(LocalTime::parse) + List(3) { null },
            entries.map { it.startTime },
        )
        assertEquals(listOf(second, first, second, broken), entries.take(4).map { it.table })
    }

    @Test
    fun `same occurrence across tables merges once and keeps every source`() {
        val merged = agenda(entry(1), entry(2), entry(3))
        assertEquals(listOf(1L, 2L, 3L), merged.items.single().sources.map { it.table.id })
        assertEquals(3, merged.tableCount)
        assertEquals(date, merged.date)

        val byPeriod = DailyTableCourses(
            entry(1).table.copy(timeJson = """[{"node":1,"start":"08:00","end":"09:00"}]"""), listOf(course(1, 1)),
        )
        assertEquals("period and custom time", 1, agenda(byPeriod, entry(2)).items.size)
    }

    @Test
    fun `different incomplete or same table occurrences never merge`() {
        assertEquals(10, agenda(
            entry(1), entry(2, end = "09:10"), entry(3, teacher = "B"), entry(4, room = "102"),
            entry(5, end = ""), entry(6, end = ""), entry(7, start = "bad"), entry(8, start = "bad"),
            entry(9, room = ""), entry(10, room = ""),
        ).items.size)
        assertEquals("same table", 2, agenda(entry(1, table = 1), entry(2, table = 1)).items.size)
        assertEquals("reversed interval", 2, agenda(entry(1, end = "07:00"), entry(2, end = "07:00")).items.size)
    }

    @Test
    fun `preview shows six rows and the exact hidden count`() {
        val nine = agenda(entry(1).copy(courses = (1L..9).map { entry(it, table = 1).courses.single() }))
        assertEquals(6 to 3, nine.preview().let { it.first.size to it.second })
        assertEquals(0 to 0, agenda().preview().let { it.first.size to it.second })
    }

    @Test
    fun `notification line names sources only with several tables and falls back for missing fields`() {
        fun line(vararg tables: DailyTableCourses) = agenda(*tables).let {
            it.items.single().notificationLine("时间待定", "地点待定", it.notificationSources("Unnamed"))
        }
        val idle = entry(2).copy(courses = emptyList())
        assertEquals("08:00 · Math · 101", line(entry(1)))
        assertEquals("08:00 · Math · 101〔Table 1〕", line(entry(1), idle))
        assertEquals("idle table does not contribute", 1, agenda(entry(1), idle).tableCount)
        assertEquals("08:00 · Math · 101〔Table 1／Table 2〕", line(entry(1), entry(2)))
        assertEquals("时间待定 · Math · 地点待定", line(entry(1, start = "bad", room = "")))
        assertEquals("08:00–09:00", agenda(entry(1)).items.single().timeText("时间待定"))
    }

    @Test
    fun `source labels stay distinguishable for blank duplicate and long names`() {
        assertEquals(mapOf(1L to "Unnamed #1", 2L to "Unnamed #2"), labels("  ", ""))
        assertEquals(mapOf(1L to "主修 #1", 2L to "主修 #2"), labels("主修", "主修"))
        assertEquals("用户名撞上自动后缀", 3, labels("主修", "主修", "主修 #1").values.toSet().size)
        assertEquals(mapOf(1L to "2026秋季学期主修", 2L to "2026秋季学期辅修"), labels("2026秋季学期主修", "2026秋季学期辅修"))

        val long = labels("2026秋季学期甲乙丙丁戊己庚辛壬癸主修", "2026秋季学期不同中间内容庚辛壬癸主修")
        assertEquals(2, long.values.toSet().size)
        assertTrue(long.getValue(1), Regex("2026秋季学期.*….*主修.*").matches(long.getValue(1)))
        val emoji = labels("😀".repeat(20), "主修").getValue(1)
        assertEquals("不拆代理对", 16, emoji.codePointCount(0, emoji.length))
    }

    @Test
    fun `notification expires at the next local midnight across daylight saving`() {
        val zone = ZoneId.of("America/New_York")
        val hour = 3_600_000L
        for ((day, expected) in listOf("2026-03-08" to 23 * hour, "2026-11-01" to 25 * hour, "2026-01-31" to 24 * hour)) {
            assertEquals(day, expected, dailyNotificationLifetime(LocalDate.parse(day).atStartOfDay(zone)))
        }
        assertEquals(1000L, dailyNotificationLifetime(ZonedDateTime.of(2026, 12, 31, 23, 59, 59, 0, zone)))
    }

    @Test
    fun `upgrade removes only retired per-table notifications on the daily channel`() {
        val legacy = DailySummaryNotificationIdentity("sleepy_daily", 5002, "table-1")
        val overflowed = DailySummaryNotificationIdentity("sleepy_daily", -5000, null)
        assertEquals(listOf(legacy, overflowed), legacyDailySummaryNotifications(listOf(
            legacy, overflowed,
            DailySummaryNotificationIdentity("sleepy_before_class", 5002, "course-3002"),
            DailySummaryNotificationIdentity("sleepy_daily", 1001, null),
            DailySummaryNotificationIdentity("sleepy_daily", 1002, null),
            DailySummaryNotificationIdentity("sleepy_fluid_v2", 2000, null),
            DailySummaryNotificationIdentity(null, 9000, null),
        )))
    }
}
