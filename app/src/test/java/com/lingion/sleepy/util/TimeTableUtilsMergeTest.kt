package com.lingion.sleepy.util

import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 导入作息与原作息合并: 取两边最全, 导入优先; 补不进去的节次留空, 绝不改动来源时间。 */
class TimeTableUtilsMergeTest {
    private fun json(vararg rows: Pair<Int, String>) = TimeTableUtils.buildTimeJsonFromRows(
        rows.map { (node, clock) -> TimeSlotRow(node, clock.substringBefore('-'), clock.substringAfter('-')) }
    )

    private fun merge(current: String, incoming: String, required: Int = 0): List<String> =
        TimeTableUtils.parseTimeSlotRows(TimeTableUtils.mergeMostComplete(current, incoming, required))
            .also { rows -> assertEquals(rows.indices.map { it + 1 }, rows.map { it.node }) }
            .map { "${it.start}-${it.end}" }

    @Test
    fun `incoming wins per period and the longer side keeps its tail`() {
        val short = json(1 to "08:30-09:10", 2 to "09:20-10:00")
        val long = json(1 to "08:00-08:45", 2 to "08:50-09:35", 3 to "10:10-10:55")
        assertEquals(listOf("08:30-09:10", "09:20-10:00", "10:10-10:55"), merge(long, short))
        assertEquals(listOf("08:00-08:45", "08:50-09:35", "10:10-10:55"), merge(short, long))
        assertEquals(TimeTableUtils.DEFAULT_TIME_JSON, TimeTableUtils.mergeMostComplete("", ""))
    }

    @Test
    fun `missing periods use defaults that fit and otherwise extend after the last one`() {
        val defaults = TimeTableUtils.parseTimeSlotRows(TimeTableUtils.DEFAULT_TIME_JSON).map { "${it.start}-${it.end}" }
        assertEquals(defaults + "22:40-23:25", merge("", "", required = 13))
        assertEquals("内部缺口", defaults.take(4), merge("", json(1 to defaults[0], 4 to defaults[3])))

        // 真实上报: 第 12 节 20:55 才下课, 旧实现补出的第 13 节与它重叠
        val reported = Array(12) { it + 1 to listOf(
            "08:30-09:15", "09:20-10:05", "10:25-11:10", "11:15-12:00", "13:50-14:35", "14:40-15:25",
            "15:30-16:15", "16:30-17:15", "17:20-18:05", "18:30-19:15", "19:20-20:05", "20:10-20:55"
        )[it] }
        assertEquals(reported.map { it.second } + listOf("21:05-21:50", "22:00-22:45"), merge("", json(*reported), required = 14))
    }

    @Test
    fun `periods without room stay blank and source clocks are never changed`() {
        assertEquals("当天已无空间", listOf("23:00-23:50", "-", "-"), merge("", json(1 to "23:00-23:50"), required = 3))
        assertEquals("间隙太短", listOf("08:30-09:15", "-", "09:30-10:15"), merge("", json(1 to "08:30-09:15", 3 to "09:30-10:15")))
        assertEquals("补的开始会晚于结束", listOf("08:30-09:15", "-07:30"), merge("", json(1 to "08:30-09:15", 2 to "-07:30")))
        assertEquals("补的结束会早于开始", listOf("08:30-09:15", "14:00-"), merge("", json(1 to "08:30-09:15", 2 to "14:00-")))

        val overlapping = json(1 to "08:00-09:00", 2 to "08:30-09:15")
        assertEquals("来源自身冲突交给校验", listOf("08:00-09:00", "08:30-09:15"), merge("", overlapping))
        assertFalse(TimeTableUtils.isPeriodTableValid(TimeTableUtils.mergeMostComplete("", overlapping)))
        assertTrue(TimeTableUtils.isPeriodTableValid(TimeTableUtils.mergeMostComplete("", "", 13)))
    }
}
