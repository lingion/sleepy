package com.lingion.sleepy.util

import com.lingion.sleepy.data.diff.RowKeyDiffer
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.migration.MigrationDatabaseCodec
import com.lingion.sleepy.data.migration.MigrationDatabaseCodec.toEntity
import com.lingion.sleepy.data.migration.MigrationDatabaseCodec.toRow
import com.lingion.sleepy.data.parser.ScheduleExporter
import com.lingion.sleepy.data.parser.ScheduleParser
import com.lingion.sleepy.data.parser.SleepyNativeExporter
import com.lingion.sleepy.data.parser.SleepyNativeParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CourseOccurrencesTest {
    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07", maxWeek = 16)
    private val course = CourseEntity(id = 7, tableId = 1, groupId = "math", courseName = "Math",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4")
    private val source = LocalDate.parse("2026-10-05")
    private val destination = LocalDate.parse("2026-10-11")
    private val transfers = listOf(HolidayTransferEntry(source, destination, "holiday"))
    private fun on(date: LocalDate, rows: List<CourseEntity>) = HolidayRangeOps.HolidayTransferOps
        .coursesForDate(date, table.startDate, table.maxWeek, rows, transfers)

    @Test fun fixedDateCoexistsWithTransferredCoursesAndNeverMovesAgain() {
        val fixed = CourseOccurrences.atDate(course.copy(id = 8), destination, table, true)
        assertEquals(2, on(destination, listOf(course, fixed)).size)
        assertTrue(on(source, listOf(course, fixed)).isEmpty())
        val chained = transfers + HolidayTransferEntry(destination, destination.plusDays(1), "next")
        assertEquals(listOf(fixed), HolidayRangeOps.HolidayTransferOps
            .coursesForDate(destination, table.startDate, 16, listOf(fixed), chained))
    }

    @Test fun nativeAndBackupRoundTripsRetainFixedDate() {
        val fixed = CourseOccurrences.atDate(course, destination, table, true)
        val text = SleepyNativeExporter.exportFile(table.name, table.startDate, table.maxWeek, table.nodesPerDay, table.timeJson, listOf(fixed))
        assertEquals(fixed.fixedDate, SleepyNativeParser.parse(text, 1, course.color).courses.single().fixedDate)
        val backup = MigrationDatabaseCodec.DatabaseSnapshot(courses = listOf(fixed.toRow()))
        assertEquals(fixed, MigrationDatabaseCodec.decode(MigrationDatabaseCodec.encode(backup)).courses.single().toEntity())
        val json = ScheduleExporter.exportWakeUpJson(table, listOf(fixed))
        assertEquals(fixed.fixedDate, ScheduleParser.parse(json, 1).getOrThrow().courses.single().fixedDate)
        val share = ScheduleExporter.exportWakeUpShareText(table, listOf(fixed))
        assertEquals(fixed.fixedDate, ScheduleParser.parse(share, 1).getOrThrow().courses.single().fixedDate)
    }

    @Test fun calendarExportUsesFinalDateWithoutDuplicateIds() {
        val one = course.copy(startWeek = 5, endWeek = 5)
        val fixed = CourseOccurrences.atDate(course.copy(id = 8), destination, table, true).copy(id = 8)
        val text = ScheduleExporter.exportIcs(table, listOf(one, fixed), transfers)
        assertEquals(2, text.lineSequence().count { it.startsWith("DTSTART:20261011T") })
        assertFalse(text.contains("DTSTART:20261005T"))
        assertFalse(text.contains("RRULE:"))
        assertEquals(2, text.lineSequence().filter { it.startsWith("UID:") }.distinct().count())
    }

    @Test fun removingThenRestoringAnyWeekKeepsEveryOtherOccurrence() {
        for (type in 0..3) {
            val original = course.copy(type = type)
            val weeks = (1..16).filter(original::inWeek)
            for (week in weeks) {
                val date = DateUtils.dateOfWeek(table.startDate, week, 1)
                val split = CourseOccurrences.without(original, date, table.startDate)
                assertEquals("type=$type 删除第 $week 周", weeks - week, (1..16).filter { w -> split.any { it.inWeek(w) } })
                assertEquals("原行只保留一份，其余待新插入", listOf(7L, 0L).take(split.size), split.map { it.id })
                assertTrue(split.all { it == original.copy(id = it.id, startWeek = it.startWeek, endWeek = it.endWeek) })
                val restored = CourseOccurrences.atDate(original, date, table, false).copy(id = 9)
                val merged = CourseOccurrences.mergeMatchingRows(split.map { if (it.id == 0L) it.copy(id = 8) else it } + restored).single()
                assertEquals("type=$type 恢复第 $week 周", weeks, (1..16).filter(merged::inWeek))
                assertEquals(original.id, merged.id)
            }
        }
        assertTrue("唯一一周", CourseOccurrences.without(course.copy(startWeek = 5, endWeek = 5), source, table.startDate).isEmpty())
        val fixed = CourseOccurrences.atDate(course, destination, table, true)
        assertTrue("固定日期", CourseOccurrences.without(fixed, destination, table.startDate).isEmpty())
        for ((row, date) in listOf(fixed to source, course to destination, course.copy(startWeek = 6) to source))
            assertThrows("不属于该课程的日期", IllegalArgumentException::class.java) { CourseOccurrences.without(row, date, table.startDate) }
        assertThrows("学期外日期", IllegalArgumentException::class.java) {
            CourseOccurrences.atDate(course, LocalDate.parse("2026-09-06"), table, true)
        }
    }

    @Test fun onlyAdjacentRowsWithIdenticalContentAreMerged() {
        val before = course.copy(endWeek = 4)
        val after = course.copy(id = 8, startWeek = 5)
        assertEquals(listOf(course), CourseOccurrences.mergeMatchingRows(listOf(before, after)))
        val fixed = before.copy(fixedDate = source.toString())
        for ((name, rows) in mapOf(
            "缺第 5 周" to listOf(before, after.copy(startWeek = 6)),
            "第 4 周重复" to listOf(before, after.copy(startWeek = 4)),
            "教师不同" to listOf(before, after.copy(teacher = "Other")),
            "自定义时间不同" to listOf(before, after.copy(startTime = "08:10")),
            "一行有固定日期" to listOf(before, after.copy(fixedDate = source.toString())),
            "两行同一固定日期" to listOf(fixed, fixed.copy(id = 8)),
            "没有课程组" to listOf(before.copy(groupId = ""), after.copy(groupId = ""))
        )) assertEquals(name, rows, CourseOccurrences.mergeMatchingRows(rows))
        val recurring = CourseOccurrences.atDate(course, destination, table, false)
        assertEquals("同位置的固定行与重复行都要入库", 2,
            RowKeyDiffer.diff(listOf(recurring, recurring.copy(fixedDate = destination.toString())), emptyList()).toInsert.size)
    }

    @Test fun deletingATransferredCourseRemovesOnlyItsSourceOccurrence() {
        val selected = CourseOccurrences.resolve(course, destination, transfers)!!
        assertEquals(CourseOccurrence(course, source, destination), selected)
        assertNull("被调走的日期没有课", CourseOccurrences.resolve(course, source, transfers))
        val remaining = CourseOccurrences.without(course, selected.sourceDate, table.startDate)
        assertTrue(on(source, remaining).isEmpty())
        assertTrue(on(destination, remaining).isEmpty())
        assertEquals(1, on(source.plusWeeks(1), remaining).size)
    }

    @Test fun conflictsUseTheActualDateAndClock() {
        fun conflicts(drafts: List<CourseEntity>, stored: List<CourseEntity>) = CourseOccurrences.conflictDetails(drafts, stored, table, transfers,
            arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), "%s %s %s %s")
        val moved = conflicts(listOf(CourseOccurrences.atDate(course, source, table, false)), listOf(course)).single()
        assertTrue(moved, moved.startsWith("$destination · "))
        val early = CourseOccurrences.atDate(course.copy(ownTime = true, isIrregularTime = true, startTime = "08:00", endTime = "09:00"), destination, table, true)
        val later = early.copy(startTime = "09:00", endTime = "10:00")
        assertTrue("首尾相接", conflicts(listOf(later), listOf(early)).isEmpty())
        assertEquals("重叠一分钟", 1, conflicts(listOf(later.copy(startTime = "08:59")), listOf(early)).size)
        assertEquals("同一次保存的两行互相冲突", 1, conflicts(listOf(early, later.copy(startTime = "08:59")), emptyList()).size)
    }
}
