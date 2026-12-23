package com.lingion.sleepy.ui.component

import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.data.entity.DurationOption
import com.lingion.sleepy.util.TimeTableUtils.EdgeClass
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** 手动节次行与自动节次配置之间的同步: 进入自动模式、保存、改节数。 */
class MatchingSmartPeriodPersistenceTest {
    private fun row(node: Int, start: String, end: String, edge: EdgeClass? = null) = TimeSlotRow(node, start, end, edge)

    private val rows = listOf(row(1, "08:00", "08:45"), row(2, "08:55", "09:40"), row(3, "10:10", "10:40"))

    @Test
    fun `entering automatic mode infers a config that derives the manual rows`() {
        val resolved = resolveAutoPeriodConfig(rows, null)!!
        assertEquals(45, resolved.periodMinutes)
        assertEquals(listOf(DurationOption(30, isLong = false)), resolved.durations)
        assertEquals(listOf<Int?>(null, null, 0), resolved.periodAssignments)
        assertEquals(rows, resolved.derive())

        // 对不上当前行的旧配置要重推断
        val moved = rows.dropLast(1) + row(3, "10:00", "10:30")
        assertEquals(moved, resolveAutoPeriodConfig(moved, resolved)!!.derive())
    }

    @Test
    fun `stored config that still derives the rows is kept with its labels and ignores edge rows`() {
        val stored = resolveAutoPeriodConfig(rows, null)!!
            .copy(durations = listOf(DurationOption(30, isLong = true, label = "短课")))
        val withEdges = listOf(row(0, "07:00", "07:59", EdgeClass.Before)) + rows + row(4, "22:00", "23:00", EdgeClass.After)
        assertSame(stored, resolveAutoPeriodConfig(rows, stored))
        assertSame(stored, resolveAutoPeriodConfig(withEdges, stored))
        assertEquals(rows, resolveAutoPeriodConfig(withEdges, null)!!.derive())
    }

    @Test
    fun `rows that cannot be inferred resolve to nothing`() {
        mapOf(
            "空" to emptyList(),
            "时刻畸形" to listOf(row(1, "bad", "08:45")),
            "起止颠倒" to listOf(row(1, "09:00", "08:45")),
            "节次断档" to listOf(row(1, "08:00", "08:45"), row(3, "08:55", "09:40")),
            "节次重复" to listOf(row(1, "08:00", "08:45"), row(1, "08:55", "09:40")),
        ).forEach { (name, bad) -> assertNull(name, resolveAutoPeriodConfig(bad, SmartPeriodConfig(totalPeriods = 2))) }
    }

    @Test
    fun `saving persists a config that matches the rows and never a stale one`() {
        val manual = listOf(row(1, "08:00", "08:45"), row(2, "10:00", "10:30"))
        mapOf(
            "旧配置越界" to SmartPeriodConfig(totalPeriods = 40, periodMinutes = 45),
            "旧配置与行不符" to SmartPeriodConfig(startTime = "08:00", periodMinutes = 45, totalPeriods = 2),
        ).forEach { (name, stored) ->
            val persisted = decodeSmartPeriodConfig(encodeMatchingSmartPeriodConfig(manual, stored))!!
            assertNull(name, persisted.validationError())
            assertEquals(name, manual, persisted.derive())
        }
        assertEquals("", encodeMatchingSmartPeriodConfig(listOf(row(1, "26:00", "26:45")), SmartPeriodConfig()))
    }

    @Test
    fun `automatic count only shifts colliding after group and preserves before identities and edge gaps`() {
        val before = listOf(row(-1, "06:00", "06:30", EdgeClass.Before), row(0, "07:00", "07:30", EdgeClass.Before))
        val after = listOf(row(3, "22:00", "22:30", EdgeClass.After), row(5, "23:00", "23:30", EdgeClass.After))
        val existing = before + row(1, "08:00", "08:45") + row(2, "09:00", "09:45") + after
        assertEquals(existing, mergeAutoRows(existing, existing.filter { it.edgeClass == null }))

        val shifted = after.map { it.copy(node = it.node + 1) }
        val grown = mergeAutoRows(existing, SmartPeriodConfig(totalPeriods = 3).derive())
        val shrunk = mergeAutoRows(grown, SmartPeriodConfig(totalPeriods = 1).derive())
        assertEquals(listOf(-1, 0, 1, 2, 4, 6, 3), grown.map { it.node })
        for (merged in listOf(grown, shrunk)) {
            assertEquals(before, merged.take(2))
            assertEquals(shifted, merged.filter { it.edgeClass == EdgeClass.After })
            assertEquals(TimeTableUtils.PeriodValidationResult.Valid, TimeTableUtils.validatePeriodRows(merged))
        }
    }
}
