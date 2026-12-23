package com.lingion.sleepy.util

import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.DuplicateNode
import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.Empty
import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.EndBeforeStart
import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.InvalidData
import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.InvalidFormat
import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.Overlap
import com.lingion.sleepy.util.TimeTableUtils.PeriodValidationResult.Valid
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.Executors

/** 作息表校验、显示规范化与解析缓存。 */
class PeriodTableValidationTest {
    private fun row(node: Int, start: String, end: String) = TimeSlotRow(node, start, end)
    private fun one(start: String, end: String = "10:00") = """[{"node":1,"start":"$start","end":"$end"}]"""

    @Test fun wholeTableValidationNamesTheFirstProblem() {
        for ((name, rows, expected) in listOf(
            Triple("默认表", TimeTableUtils.parseTimeSlotRows(TimeTableUtils.DEFAULT_TIME_JSON), Valid),
            Triple("凌晨和早边缘节次", listOf(row(-1, "00:00", "00:45"), row(0, "05:30", "05:45"), row(1, "08:00", "08:45")), Valid),
            Triple("首尾相接", listOf(row(2, "08:45", "09:30"), row(1, "08:00", "08:45")), Valid),
            Triple("空表", emptyList(), Empty()),
            Triple("相邻重叠", listOf(row(1, "08:00", "09:40"), row(2, "09:30", "10:15")), Overlap(1, "09:40", 2, "09:30")),
            Triple("下午误写成凌晨", listOf(row(4, "10:55", "11:40"), row(5, "01:00", "01:45")), Overlap(4, "11:40", 5, "01:00")),
            Triple("结束早于开始", listOf(row(1, "09:40", "08:50")), EndBeforeStart(1, "09:40", "08:50")),
            Triple("重复节次", listOf(row(1, "08:00", "08:45"), row(1, "09:00", "09:45")), DuplicateNode(1))
        )) assertEquals(name, expected, TimeTableUtils.validatePeriodRows(rows))
        for (bad in listOf("08:00:01", "8:00", "24:00", "08:60", ""))
            assertEquals(InvalidFormat(1, bad, "09:00"), TimeTableUtils.validatePeriodRows(listOf(row(1, bad, "09:00"))))
        for ((result, text) in listOf(
            Overlap(1, "09:40", 2, "09:30") to listOf("第 1 节", "第 2 节", "09:40", "09:30"),
            EndBeforeStart(1, "09:40", "08:50") to listOf("第 1 节", "需晚于开始时间")
        )) text.forEach { assertTrue("$result 缺少 $it", result.errorMessage(null).contains(it)) }
        for (result in listOf(Valid, Empty(), InvalidFormat(1, "x", "y"), InvalidData, DuplicateNode(3)))
            assertEquals("只有合法结果没有提示: $result", result == Valid, result.errorMessage(null).isEmpty())
    }

    @Test fun storedJsonIsRejectedInsteadOfFilledWithEditorDefaults() {
        for (bad in listOf("not-json", "[{}]", "[null]", "[1]", """[{"start":480,"end":"08:45"}]""", """[{"start":"08:00"}]""",
            """[{"node":"x","start":"08:00","end":"08:45"}]""")) {
            assertEquals(bad, InvalidData, TimeTableUtils.validateTimeJson(bad))
            assertEquals(bad, TimeTableUtils.sanitizeTimeJsonForDisplay(bad))
        }
        assertEquals(Empty(), TimeTableUtils.validateTimeJson(" "))
        assertTrue("旧数据可省略节次", TimeTableUtils.isPeriodTableValid("""[{"start":"08:00","end":"08:45"},{"start":"09:00","end":"09:45"}]"""))
        assertFalse("省略的节次与显式节次撞号", TimeTableUtils.isPeriodTableValid("""[{"node":2,"start":"08:00","end":"08:45"},{"start":"09:00","end":"09:45"}]"""))
    }

    @Test fun editorConflictLooksAtNearestFilledNeighbours() {
        val rows = listOf(row(1, "08:00", "08:45"), row(2, "08:40", "09:25"), row(3, "", ""), row(4, "10:00", "10:45"),
            row(5, "x", "12:00"), row(6, "13:00", "12:00"))
        for ((node, expected) in mapOf(1 to Overlap(1, "08:45", 2, "08:40"), 2 to Overlap(1, "08:45", 2, "08:40"), 3 to null, 4 to null,
            5 to InvalidFormat(5, "x", "12:00"), 6 to EndBeforeStart(6, "13:00", "12:00"), 99 to null))
            assertEquals("第 $node 节", expected, TimeTableUtils.findConflictForSlot(rows, node))
        assertNull("与下一节留有间隔", TimeTableUtils.findConflictForSlot(listOf(rows[0], rows[3]), 1))
        assertEquals(DuplicateNode(1), TimeTableUtils.findConflictForSlot(listOf(rows[0], rows[0]), 1))
        for ((name, valid, order) in listOf(
            Triple("空白行跳过", true, listOf(rows[0], rows[2], rows[3])),
            Triple("重叠", false, listOf(rows[0], rows[1])),
            Triple("时间倒退", false, listOf(rows[0], row(2, "01:00", "01:45"))),
            Triple("重复节次", false, listOf(rows[0], rows[0])),
            Triple("开始无效", false, listOf(rows[4])),
            Triple("结束无效", false, listOf(row(1, "08:00", "x")))
        )) assertEquals(name, valid, TimeTableUtils.isTimeSlotOrderValid(order))
    }

    @Test fun displayNormalizationOnlyTrimsClocksAndKeepsMetadata() {
        val overlapping = """[{"node":1,"start":"23:30","end":"23:55"},{"node":2,"start":"23:40","end":"23:50"}]"""
        assertEquals("重叠的真实时间不得挪动", overlapping, TimeTableUtils.sanitizeTimeJsonForDisplay(overlapping))
        val unreadable = one(" bad ")
        assertEquals("读不懂的时间原样保留", unreadable, TimeTableUtils.sanitizeTimeJsonForDisplay(unreadable))
        val once = TimeTableUtils.sanitizeTimeJsonForDisplay(
            """[{"node":0,"edge":"before","start":"05:30 ","end":" 05:45","custom":{"a":1}},{"start":"08:00","end":"08:45"}]"""
        )
        val first = JSONArray(once).getJSONObject(0)
        assertEquals(listOf<Any>("05:30", "05:45", 0, "before", 1), listOf(
            first["start"], first["end"], first["node"], first["edge"], first.getJSONObject("custom")["a"]))
        assertFalse("旧数据省略的节次仍省略", JSONArray(once).getJSONObject(1).has("node"))
        assertEquals(once, TimeTableUtils.sanitizeTimeJsonForDisplay(once))
    }

    @Test fun clockTextIsZeroPaddedAsciiInEveryLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar"))
            assertEquals("00:05" to "12:00", TimeTableUtils.courseTimeParts(1, 1, one("00:05", "12:00")))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun parsedTablesAreCachedBoundedAndImmutable() {
        val json = one(" 08:00 ")
        for ((name, read) in mapOf<String, (String) -> Any>(
            "节点" to { TimeTableUtils.parseNodes(it) }, "行" to { TimeTableUtils.parseTimeSlotRows(it) },
            "显示节次" to { TimeTableUtils.timeSlotsFor(it) }, "规范化" to { TimeTableUtils.sanitizeTimeJsonForDisplay(it) }
        )) {
            val first = read(json)
            assertSame(name, first, read(json))
            if (first is MutableList<*>) assertThrows(name, UnsupportedOperationException::class.java) { first.clear() }
        }
        val cached = TimeTableUtils.parseNodes(json)
        repeat(20) { TimeTableUtils.parseNodes(json + " ".repeat(it + 1)) }
        assertNotSame("容量必须受限", cached, TimeTableUtils.parseNodes(json))
        assertEquals(cached, TimeTableUtils.parseNodes(json))
        val huge = json + " ".repeat(32_768)
        assertNotSame("超大文本不进缓存", TimeTableUtils.parseNodes(huge), TimeTableUtils.parseNodes(huge))
    }

    @Test fun concurrentReadersNeverSeeAnotherTablesTimes() {
        val pool = Executors.newFixedThreadPool(4)
        try {
            val jobs = (0..7).map { index ->
                pool.submit<Boolean> {
                    (0..200).all { i ->
                        val start = "%02d:00".format(Locale.ROOT, (index + i) % 10)
                        TimeTableUtils.courseTimeParts(1, 1, one(start, "11:00"))?.first == start
                    }
                }
            }
            assertTrue(jobs.all { it.get() })
        } finally {
            pool.shutdownNow()
        }
        assertNull(TimeTableUtils.courseTimeParts(1, 1, "malformed"))
    }
}
