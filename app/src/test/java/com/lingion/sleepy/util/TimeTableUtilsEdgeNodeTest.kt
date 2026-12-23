package com.lingion.sleepy.util

import com.lingion.sleepy.util.TimeTableUtils.EdgeClass.After
import com.lingion.sleepy.util.TimeTableUtils.EdgeClass.Before
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Test

/** 边缘节次: 前置用 0、-1, 后置接在最大标准节次之后; 无课引用时回收。 */
class TimeTableUtilsEdgeNodeTest {
    private val standard = TimeTableUtils.DEFAULT_TIME_JSON
    private val edged = listOf(
        Before to ("07:30" to "08:00"), Before to ("07:00" to "07:30"),
        After to ("22:30" to "23:00"), After to ("23:00" to "23:45")
    ).fold(standard) { json, (cls, t) -> TimeTableUtils.insertEdgeNode(json, cls, t.first, t.second) }

    private fun edges(json: String) =
        TimeTableUtils.edgeNodesOf(json, Before) to TimeTableUtils.edgeNodesOf(json, After)

    @Test
    fun `inserted edges are numbered outward and leave standard periods untouched`() {
        assertEquals(emptyList<Int>() to emptyList<Int>(), edges(standard))
        assertEquals(listOf(0, -1) to listOf(13, 14), edges(edged))
        val rows = TimeTableUtils.parseTimeSlotRows(edged)
        assertEquals(TimeTableUtils.parseTimeSlotRows(standard), rows.take(12))
        assertEquals(
            listOf(
                TimeSlotRow(0, "07:30", "08:00", Before), TimeSlotRow(-1, "07:00", "07:30", Before),
                TimeSlotRow(13, "22:30", "23:00", After), TimeSlotRow(14, "23:00", "23:45", After)
            ),
            rows.drop(12)
        )
        assertEquals("边缘节次不计入标准节次", 12, TimeTableUtils.maxStandardNode(edged))
    }

    @Test
    fun `reclaim removes only unreferenced edges`() {
        assertEquals(emptyList<Int>() to emptyList<Int>(), edges(TimeTableUtils.reclaimUnusedEdgeNodes(edged, emptySet())))
        assertEquals(listOf(0) to listOf(14), edges(TimeTableUtils.reclaimUnusedEdgeNodes(edged, setOf(0, 14))))
        assertEquals(standard, TimeTableUtils.reclaimUnusedEdgeNodes(standard, emptySet()))
        assertEquals("标准节次不回收", edged, TimeTableUtils.removeEdgeNodeIfUnused(edged, 5, emptySet()))
        assertEquals("节号不存在", edged, TimeTableUtils.removeEdgeNodeIfUnused(edged, 99, emptySet()))
    }

    @Test
    fun `candidates offer existing edges plus one new slot on each side`() {
        fun shown(json: String) = TimeTableUtils.edgeCandidates(json).joinToString(" ") {
            "${it.node}:${it.edgeClass}:" + (if (it.exists) "${it.start}-${it.end}" else "new${it.start}${it.end}")
        }
        assertEquals("0:Before:new 13:After:new", shown(standard))
        assertEquals(
            "-1:Before:new 0:Before:07:30-08:00 13:After:new",
            shown(TimeTableUtils.insertEdgeNode(standard, Before, "07:30", "08:00"))
        )
        assertEquals(
            "-2:Before:new -1:Before:07:00-07:30 0:Before:07:30-08:00 " +
                "13:After:22:30-23:00 14:After:23:00-23:45 15:After:new",
            shown(edged)
        )
    }

    @Test
    fun `edge clocks can be edited while standard rows and broken json stay as is`() {
        val before = TimeTableUtils.parseTimeSlotRows(edged)
        val after = TimeTableUtils.parseTimeSlotRows(TimeTableUtils.updateEdgeNodeTimes(edged, 0, "07:50", "08:00"))
        assertEquals(before.map { if (it.node == 0) it.copy(start = "07:50") else it }, after)
        assertEquals(edged, TimeTableUtils.updateEdgeNodeTimes(edged, 5, "00:00", "01:00"))
        assertEquals("读不出的作息按十二节铺底", (1..12).toList(), TimeTableUtils.parseTimeSlotRows("not json").map { it.node })
        assertEquals("not json", TimeTableUtils.updateEdgeNodeTimes("not json", 0, "07:50", "08:20"))
    }
}
