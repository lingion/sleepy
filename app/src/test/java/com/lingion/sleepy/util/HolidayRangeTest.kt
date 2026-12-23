package com.lingion.sleepy.util

import com.lingion.sleepy.util.HolidayManager.TYPE_PUBLIC_HOLIDAY
import com.lingion.sleepy.util.HolidayManager.TYPE_TRANSFER_WORKDAY
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** 假期区间：联网条目聚合成段，与用户修改合并，再展开成日期集合。 */
class HolidayRangeTest {
    private fun d(m: Int, day: Int) = LocalDate.of(2025, m, day)
    private fun entry(m: Int, day: Int, name: String, type: String = TYPE_PUBLIC_HOLIDAY) = HolidayEntry(d(m, day), name, type)
    private fun range(id: String, start: LocalDate, end: LocalDate, type: String, key: String?) =
        HolidayRange(id, "名$id", start, end, type, key)

    @Test
    fun aggregate_joinsOnlyConsecutiveSameNameAndType() {
        val segments = HolidayRangeOps.aggregateSegments(listOf(
            entry(5, 1, "劳动节"), entry(5, 2, "劳动节"),
            entry(5, 4, "劳动节"),
            entry(5, 5, "青年节"),
            entry(5, 6, "青年节", TYPE_TRANSFER_WORKDAY),
            entry(4, 27, "班", TYPE_TRANSFER_WORKDAY),
        ))
        assertEquals(
            listOf(d(4, 27) to d(4, 27), d(5, 1) to d(5, 2), d(5, 4) to d(5, 4), d(5, 5) to d(5, 5), d(5, 6) to d(5, 6)),
            segments.map { it.startDate to it.endDate },
        )
    }

    @Test
    fun merge_appliesUserOverridesBySourceKey() {
        val network = (10..14).map { entry(2, it, "春节") } + entry(1, 26, "班", TYPE_TRANSFER_WORKDAY)
        val spring = "holiday:2025-02-10"
        val shortened = range("a", d(2, 10), d(2, 12), TYPE_PUBLIC_HOLIDAY, spring)
        val again = range("b", d(2, 10), d(2, 13), TYPE_PUBLIC_HOLIDAY, spring)
        val added = range("c", d(3, 8), d(3, 9), TYPE_PUBLIC_HOLIDAY, null)
        val removedMakeup = range("d", d(1, 26), d(1, 26), HolidayRangeOps.REMOVED, "workday:2025-01-26")
        val staleRemoval = range("e", d(4, 1), d(4, 1), HolidayRangeOps.REMOVED, "holiday:2025-04-01")

        val result = HolidayRangeOps.mergeSegments(network, listOf(shortened, again, added, removedMakeup, staleRemoval))
        assertEquals("同一来源后写的生效，新增段保留", listOf(again, added), result.active)
        assertEquals("联网已无此段的删除记录不再列出", listOf(removedMakeup), result.removed)

        // 假日的键不会误伤同一天的补班段
        val wrongKind = range("f", d(1, 26), d(1, 26), HolidayRangeOps.REMOVED, "holiday:2025-01-26")
        assertEquals(2, HolidayRangeOps.mergeSegments(network, listOf(wrongKind)).active.size)
    }

    @Test
    fun toSets_expandsRangesByKind() {
        val sets = HolidayRangeOps.toSets(listOf(
            range("a", d(1, 31), d(2, 1), TYPE_PUBLIC_HOLIDAY, null),
            range("b", d(1, 26), d(1, 26), TYPE_TRANSFER_WORKDAY, null),
        ))
        assertEquals(setOf(d(1, 31), d(2, 1)) to setOf(d(1, 26)), sets)
    }

    @Test
    fun overrides_roundTripAndSkipBadRows() {
        assertEquals("自建区间的编号不能重复", 100, List(100) { HolidayRangeOps.newId() }.distinct().size)
        val overrides = listOf(
            range("a", d(3, 8), d(3, 9), TYPE_PUBLIC_HOLIDAY, null),
            range("b", d(9, 28), d(9, 28), TYPE_TRANSFER_WORKDAY, "workday:2025-09-28"),
            range("c", d(1, 1), d(1, 1), HolidayRangeOps.REMOVED, "holiday:2025-01-01"),
        )
        assertEquals(overrides, HolidayRangeOps.decodeOverrides(HolidayRangeOps.encodeOverrides(overrides)))

        fun row(id: String = "x", start: String = "2025-03-08", end: String = "2025-03-08", type: String = TYPE_PUBLIC_HOLIDAY) =
            """[{"id":"$id","name":"n","start":"$start","end":"$end","type":"$type"}]"""
        assertEquals("对照行有效", 1, HolidayRangeOps.decodeOverrides(row()).size)
        for (bad in listOf("{not json", "[1]", row(id = ""), row(start = "bad"), row(end = "bad"), row(end = "2025-03-07"), row(type = "weird"))) {
            assertEquals(bad, emptyList<HolidayRange>(), HolidayRangeOps.decodeOverrides(bad))
        }
    }
}
