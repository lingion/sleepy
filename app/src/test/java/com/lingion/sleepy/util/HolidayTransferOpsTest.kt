package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 调休映射：来源日的课搬到目标日去上，来源日当天没有课。学期从 2026-09-07 开始，10-07 是第 5 周周三。 */
class HolidayTransferOpsTest {
    private val ops = HolidayRangeOps.HolidayTransferOps
    private fun d(value: String) = LocalDate.parse("2026-$value")
    private fun move(source: String, target: String, segment: String = "s") = HolidayTransferEntry(d(source), d(target), segment)

    private fun course(id: Long, day: Int = 3, first: Int = 1, last: Int = 20, type: Int = 0) = CourseEntity(
        id = id, groupId = "g$id", tableId = 1, courseName = "c$id", day = day,
        startNode = 1, step = 1, startWeek = first, endWeek = last, type = type, color = "",
    )

    private fun ids(date: String, courses: List<CourseEntity>, max: Int = 20, vararg moves: HolidayTransferEntry) =
        ops.coursesForDate(d(date), "2026-09-07", max, courses, moves.toList()).map { it.id }

    @Test
    fun codec_roundTripsSkipsBadRowsAndKeepsLastPerSource() {
        val entries = listOf(move("01-01", "01-04", "a"), move("02-15", "02-14", "b"))
        assertEquals(entries, ops.decodeTransfers(ops.encodeTransfers(entries)))
        val json = """[
            {"sourceDate":"2026-01-03","targetDate":"2026-01-04","segmentId":"first"},
            {"sourceDate":"bad","targetDate":"2026-01-04","segmentId":"skip"},
            {"sourceDate":"2026-01-02","targetDate":"bad","segmentId":"skip"},
            7,
            {"sourceDate":"2026-01-03","targetDate":"2026-01-05","segmentId":"second"}]"""
        assertEquals(listOf(move("01-03", "01-05", "second")), ops.decodeTransfers(json))
        assertEquals(emptyList<HolidayTransferEntry>(), ops.decodeTransfers("not json"))
    }

    @Test
    fun newEntry_replacesAnySharingSourceOrTarget() {
        val existing = listOf(move("01-01", "01-04"), move("01-02", "01-05"), move("01-03", "01-06"))
        assertEquals(
            listOf(move("01-02", "01-05"), move("01-03", "01-04")),
            ops.withTargetExclusivity(existing, move("01-03", "01-04")),
        )
    }

    @Test
    fun lookups_distinguishSourceTargetAndUnmappedDays() {
        val moves = listOf(move("10-07", "10-11")) // 周三的课挪到周日
        assertEquals(moves.single(), ops.transferFor(d("10-07"), moves))
        assertNull(ops.transferFor(d("10-11"), moves))
        assertEquals("界面显示目标日星期", 7, ops.effectiveDayOfWeek(d("10-07"), moves))
        assertEquals(1, ops.effectiveDayOfWeek(d("10-12"), moves))
        assertEquals("补班日上周三的课", 3, ops.courseDayForDate(d("10-11"), moves))
        assertNull("放假日没有课", ops.courseDayForDate(d("10-07"), moves))
        assertEquals(1, ops.courseDayForDate(d("10-12"), moves))
        assertEquals(false, ops.isOrphanFor(moves.single(), setOf(d("10-07"))))
        assertEquals("假日数据里已没有来源日", true, ops.isOrphanFor(moves.single(), setOf(d("10-08"))))
    }

    /** 映射同时生效，不会连环传递；同一目标以最后一条为准。 */
    @Test
    fun mappings_areSimultaneousAndLastTargetWins() {
        val (a, b, c) = listOf("10-07", "10-14", "10-18")
        for ((name, moves, query, expected) in listOf(
            listOf("链式前段", listOf(move(a, b), move(b, c)), b, a),
            listOf("链式后段", listOf(move(a, b), move(b, c)), c, b),
            listOf("互换", listOf(move(a, b), move(b, a)), a, b),
            listOf("映射到自己", listOf(move(a, a)), a, a),
            listOf("同一目标", listOf(move(a, c), move(b, c)), c, b),
        )) {
            @Suppress("UNCHECKED_CAST")
            assertEquals(name as String, d(expected as String), ops.courseDateForDate(d(query as String), moves as List<HolidayTransferEntry>))
        }
    }

    /** 单双周、周次范围、学期范围都按来源日判断，不看目标日。 */
    @Test
    fun courses_areSelectedBySourceWeek() {
        val parity = listOf(course(1, type = 1), course(2, type = 2))
        assertEquals("第 6 周本应是双周课", listOf(2L), ids("10-14", parity))
        assertEquals("搬来第 5 周的单周课", listOf(1L), ids("10-14", parity, 20, move("10-07", "10-14")))
        assertEquals("来源日当天清空", emptyList<Long>(), ids("10-07", parity, 20, move("10-07", "10-14")))
        val ranges = listOf(course(5, first = 5, last = 5), course(6, first = 6, last = 6), course(7, day = 7))
        assertEquals("目标日原有的周日课被替换", listOf(5L), ids("10-18", ranges, 20, move("10-07", "10-18")))
        assertEquals("目标在学期外仍然上课", listOf(5L), ids("10-18", ranges, 5, move("10-07", "10-18")))
        assertEquals("来源在学期后", emptyList<Long>(), ids("10-11", ranges, 5, move("10-14", "10-11")))
        val firstWeek = listOf(course(3, first = 1, last = 1))
        assertEquals("来源在学期前，不能被当成第 1 周", emptyList<Long>(), ids("09-13", firstWeek, 20, move("09-02", "09-13")))
    }

    /** 固定日期的课只在那一天出现，不参与调休搬移。 */
    @Test
    fun fixedDateCourse_ignoresTransfersAndSemesterBounds() {
        val fixed = listOf(course(9).copy(fixedDate = "2026-10-07"))
        assertEquals(listOf(9L), ids("10-07", fixed, 20, move("10-07", "10-14")))
        assertEquals(emptyList<Long>(), ids("10-14", fixed, 20, move("10-07", "10-14")))
        assertEquals("学期已结束", listOf(9L), ids("10-07", fixed, 1))
    }
}
