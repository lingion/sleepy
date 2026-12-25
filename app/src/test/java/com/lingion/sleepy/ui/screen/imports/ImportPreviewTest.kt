package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ImportPreviewTest {
    private fun course(name: String, node: Int = 1, week: Int = 1) = CourseEntity(
        groupId = "", tableId = 42, courseName = name,
        day = 1, startNode = node, step = 2,
        startWeek = week, endWeek = week + 3, color = "#FF6750A4"
    )

    private fun parsed(vararg courses: CourseEntity) = ScheduleParser.ParseResult(
        tableName = "Imported", startDate = "2026-09-07", courses = courses.toList(),
        nodesPerDay = 14, maxWeek = 22
    )

    @Test
    fun `existing table remains the append target and imported metadata is preserved`() {
        val incoming = parsed(course("New", node = 13))
        val existing = listOf(course("Existing"))
        val preview = createImportPreview(incoming, 42, "Current semester", existing)

        assertEquals(42L, preview.targetTableId)
        assertEquals("Current semester", preview.targetTableName)
        assertSame(incoming, preview.parseResult)
        assertEquals(existing, preview.existingCourses)
        assertEquals(1, preview.cleanCount)
        assertEquals(0, preview.conflictCount)
    }

    @Test
    fun `one incoming course overlapping several existing courses counts only once`() {
        val overlap = course("Overlap", node = 2)
        val free = course("Free", node = 5)
        val preview = createImportPreview(
            parsed(overlap, free), 42, "Current semester",
            listOf(course("Existing A"), course("Existing B", node = 3))
        )

        assertEquals(2, preview.incomingCount)
        assertEquals(1, preview.conflictCount)
        assertEquals(1, preview.cleanCount)
        assertEquals(overlap, preview.conflicts.single().incoming)
        // Keeping conflicting courses must still have access to the entire source.
        assertEquals(listOf(overlap, free), preview.parseResult.courses)
    }

    @Test
    fun `preview metrics count courses rather than meeting rows`() {
        val incoming = parsed(
            course("Twice", node = 1), course("Twice", node = 5),
            course("Busy", node = 1), course("Busy", node = 2),
        )
        val preview = createImportPreview(incoming, 42, "Current semester", listOf(course("Existing")))

        assertEquals(2, preview.incomingCount)
        assertEquals(2, preview.conflictCount)
        // Only "Twice" still has a free meeting that can be appended.
        assertEquals(1, preview.cleanCount)
    }


    private val slots = TimeTableUtils.buildTimeJsonFromRows((1..14).map {
        TimeTableUtils.TimeSlotRow(it, "%02d:00".format(it + 7), "%02d:45".format(it + 7))
    })
    private val otherSlots = TimeTableUtils.buildTimeJsonFromRows((1..14).map {
        TimeTableUtils.TimeSlotRow(it, "%02d:05".format(it + 7), "%02d:50".format(it + 7))
    })
    private val current = TimeTableEntity(id = 42, name = "Mine", startDate = "2026-09-07", timeJson = slots)

    @Test
    fun `replacing keeps whatever the import does not declare`() {
        val prefill = replacePrefill(parsed(course("New")), current, bound = null)

        assertEquals(TimeTableUtils.parseTimeSlotRows(slots), TimeTableUtils.parseTimeSlotRows(prefill.timeJson))
        assertEquals(null, prefill.bindPeriodTableId)
    }

    /** 解析端会给没写的名称和日期填占位值, 所以必须用真实解析结果来测 */
    @Test
    fun `placeholders filled in by the parser never replace the timetable's own values`() {
        fun parse(text: String) = ScheduleParser.parse(text, 0L).getOrThrow()
        val target = current.copy(startDate = "2020-02-17")
        val row = """{"name":"高数","day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":8}"""
        mapOf(
            "文本" to "高数\t张三\tA101\t1\t1-2\t1-8\t0",
            "CSV" to "课程,教师,教室,星期,节次,周次\n高数,张三,A101,1,1-2,1-8",
            "HTML" to "<table><tr><td>课程</td><td>教师</td><td>教室</td><td>星期</td><td>节次</td><td>周次</td></tr>" +
                "<tr><td>高数</td><td>张三</td><td>A101</td><td>1</td><td>1-2</td><td>1-8</td></tr></table>",
            "JSON" to """{"courses":[$row]}""",
            "sleepy-v1" to "#sleepy-v1\nC高数|1|0|1-8",
        ).forEach { (format, text) ->
            val incoming = parse(text)
            assertEquals(format, 8, incoming.courses.single().endWeek)
            val prefill = replacePrefill(incoming, target, bound = null)
            assertEquals(format, "Mine" to "2020-02-17", prefill.tableName to prefill.startDate)
            assertEquals(format, 25, replacedMaxWeek(incoming, 25))
            assertEquals("$format: 课程更长时仍要延长", 8, replacedMaxWeek(incoming, 5))
        }

        val declared = parse("""{"name":"新学期","startDate":"2027-03-01","tableInfo":{"maxWeek":18},"courses":[$row]}""")
        val prefill = replacePrefill(declared, target, bound = null)
        assertEquals("新学期" to "2027-03-01", prefill.tableName to prefill.startDate)
        assertEquals(18, replacedMaxWeek(declared, 25))
    }

    @Test
    fun `a calendar file keeps the start date its week numbers are counted from`() {
        val ics = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:高数\nDTSTART;TZID=Asia/Shanghai:20260907T080000\n" +
            "DTEND;TZID=Asia/Shanghai:20260907T094500\nRRULE:FREQ=WEEKLY;UNTIL=20261026T160000Z;INTERVAL=1\n" +
            "LOCATION:A101 张三\nDESCRIPTION:第1-2节\\nA101\\n张三\nEND:VEVENT\nEND:VCALENDAR"
        val incoming = ScheduleParser.parse(ics, 0L).getOrThrow()
        val prefill = replacePrefill(incoming, current.copy(startDate = "2020-02-17"), bound = null)

        assertEquals("Mine" to "2026-09-07", prefill.tableName to prefill.startDate)
    }

    @Test
    fun `replacing unbinds the shared schedule only for different class times`() {
        val shared = PeriodTableEntity(id = 7, name = "Shared", timeJson = slots, nodesPerDay = 14)
        val incoming = parsed(course("New"))

        assertEquals(7L, replacePrefill(incoming, current, shared).bindPeriodTableId)
        assertEquals(7L, replacePrefill(incoming.copy(timeJson = slots), current, shared).bindPeriodTableId)
        val changed = replacePrefill(incoming.copy(timeJson = otherSlots), current, shared)
        assertEquals(null, changed.bindPeriodTableId)
        assertEquals("08:05", TimeTableUtils.parseTimeSlotRows(changed.timeJson).first().start)
        assertEquals("Imported", changed.tableName)
    }

    @Test
    fun `replacing keeps a seasonal schedule bound when the import carries today's times`() {
        val seasonal = PeriodTableEntity(
            id = 7, name = "Seasonal", timeJson = slots, nodesPerDay = 14,
            comboScheduleJson = """{"name":"s","publicSchedules":[{"name":"all","startDate":"2000-01-01","endDate":"2099-12-31",""" +
                """"timeSlots":[{"number":1,"startTime":"08:10","endTime":"08:50"}]}]}"""
        )
        val today = seasonal.effectiveTimeJson()
        assertEquals("08:10", TimeTableUtils.parseTimeSlotRows(today).first().start)
        val incoming = parsed(course("New"))

        val kept = replacePrefill(incoming.copy(timeJson = today), current, seasonal)
        assertEquals(7L, kept.bindPeriodTableId)
        assertEquals("基础作息不能被当季时间顶掉", slots, kept.timeJson)
        assertEquals(null, replacePrefill(incoming.copy(timeJson = otherSlots), current, seasonal).bindPeriodTableId)
    }

    @Test
    fun `overlap notice lists only the days this import pushes past two layers`() {
        fun on(day: Int, name: String) = course(name).copy(day = day)
        val existing = listOf(on(1, "A"), on(1, "B"), on(1, "C"), on(3, "D"), on(3, "E"))
        val incoming = parsed(on(1, "F"), on(3, "G"), on(5, "H"), on(5, "I"), on(5, "J"))
        val preview = createImportPreview(incoming, 42, "Current semester", existing, effectiveTimeJson = slots)

        assertEquals(listOf(3, 5), newlyOverlappedDays(preview, appendConflicts = true, comparesExisting = true))
        // 冲突课程不追加时, 周三仍是两层
        assertEquals(listOf(5), newlyOverlappedDays(preview, appendConflicts = false, comparesExisting = true))
        // 覆盖或新建时只看导入的课程
        assertEquals(listOf(5), newlyOverlappedDays(preview, appendConflicts = true, comparesExisting = false))
    }
}
