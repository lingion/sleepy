package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.TimetableViewportPolicy as Policy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalTime

/** 课表视口：空晚间隐藏、行高、长休息加权与双指缩放锚点。 */
class TimetableViewportPolicyTest {
    private val json = TimeTableUtils.DEFAULT_TIME_JSON
    private val slots = TimeTableUtils.timeSlotsFor(json)

    private fun course(node: Int, day: Int = 1) = CourseEntity(
        groupId = "g", tableId = 1, courseName = "课", day = day, startNode = node, step = 1,
        startWeek = 1, endWeek = 16, color = ""
    )

    @Test fun previewCardMatchesTheFixedRowGrid() {
        assertEquals(48f, Policy.previewCardHeightDp(1, rowScale = 1f, contentScale = 1f), 0.01f)
        assertEquals(100f, Policy.previewCardHeightDp(2, rowScale = 1f, contentScale = 1f), 0.01f)
        assertEquals(62.4f, Policy.previewCardHeightDp(1, rowScale = 1f, contentScale = 1.3f), 0.01f)
        assertEquals("行高收在上限内", 92f, Policy.previewCardHeightDp(1, rowScale = 9f, contentScale = 1f), 0.01f)
    }

    @Test fun eveningIsHiddenOnlyWhenEveryVisibleCourseIsKnownToEndBefore() {
        fun visible(vararg courses: CourseEntity, auto: Boolean = true, evening: LocalTime = Policy.EVENING_START, time: String? = json) =
            Policy.selectVisibleSlots(courses.toList(), slots, (1..5).toSet(), time, auto, evening)
                .let { it.slots.size to it.hiddenEveningCount }
        val hidden = 8 to 4
        val all = 12 to 0
        assertEquals(hidden, visible(course(1)))
        assertEquals("白天可见列之外的晚课不影响", hidden, visible(course(9, day = 6)))
        assertEquals(all, visible(course(9)))
        assertEquals("自定义时间延伸到晚间", all, visible(course(1).copy(ownTime = true, startTime = "17:30", endTime = "18:20")))
        assertEquals("未知节次保守显示", all, visible(course(99)))
        assertEquals("开关关闭", all, visible(course(1), auto = false))
        assertEquals("没有晚于起点的节次", all, visible(course(1), evening = LocalTime.of(23, 0)))
        assertEquals("自定义晚间起点", 10 to 2, visible(course(9), evening = LocalTime.of(20, 45)))
        assertEquals("无作息 JSON 时按显示节次判断", hidden, visible(course(1), time = null))
        assertEquals(all, visible(course(99), time = null))
        assertEquals(LocalTime.of(19, 30), Policy.parseEveningStart("19:30"))
        for (bad in listOf(null, "", "晚上")) assertEquals(Policy.EVENING_START, Policy.parseEveningStart(bad))
    }

    @Test fun rowHeightsStayWithinReadableLimits() {
        assertEquals("放不下取下限", 36f, Policy.fitRowHeightDp(50f, listOf(1f, 1f, .5f), 3, 1f), 0f)
        assertEquals("有余量取默认", 56f, Policy.fitRowHeightDp(300f, listOf(1f, 1f), 2, 1f), 0f)
        assertEquals("权重决定行高", 40f, Policy.fitRowHeightDp(100f, listOf(1f, 1f, .5f), 3, 1f), 0f)
        assertEquals("无权重按行数，字号倍率封顶", 72.8f, Policy.fitRowHeightDp(1000f, null, 0, 9f), 0.001f)
        assertEquals(52f, Policy.baseRowHeightDp(false, 40f, 1f), 0f)
        assertEquals(40f, Policy.baseRowHeightDp(true, 40f, 1f), 0f)
        for ((scale, expected) in listOf(0.5f to 36f, 1f to 52f, 3f to 96f))
            assertEquals("手动倍率 $scale", expected, Policy.manualRowHeightDp(52f, scale, 36f, 96f), 0f)
        for ((span, expected) in listOf(110f to 61.6f, 300f to 96f, 10f to 36f))
            assertEquals("手指跨度 $span", expected, Policy.rowHeightFromVerticalSpan(56f, 100f, span, 36f, 96f), 0.001f)
        assertEquals("起始跨度为零", 56f, Policy.rowHeightFromVerticalSpan(56f, 0f, 100f, 36f, 96f), 0f)
        assertEquals("长休息卡片只扣一次间隙", 100f, Policy.longBreakCardHeightDp(104f, 4f), 0f)
    }

    @Test fun verticalPinchLocksOnlyWhenItClearlyDominates() {
        fun locks(vertical: Float, horizontal: Float) = Policy.locksVerticalResize(100f, 100f + vertical, 100f, 100f + horizontal)
        for ((vertical, horizontal, expected) in listOf(
            Triple(40f, 2f, true), Triple(-40f, 2f, true), Triple(2f, 40f, false), Triple(7f, 0f, false), Triple(40f, 35f, false)
        )) assertEquals("$vertical/$horizontal", expected, locks(vertical, horizontal))
    }

    @Test fun longBreaksAddTheirRealDurationToTheRow() {
        val weights = listOf(1f, 1f, 1f)
        fun expand(minutes: Map<Int, Int>, period: Int, units: Map<Int, Int>? = null, enabled: Boolean = true) =
            Policy.expandWeightsForLongBreaks(weights, minutes.keys, minutes, units, period, enabled)
        assertSame(weights, expand(mapOf(1 to 45), 45, enabled = false))
        assertSame(weights, expand(emptyMap(), 45))
        assertEquals(listOf(1f, 2f, 1f), expand(mapOf(1 to 45), 45))
        assertEquals("越界的休息行忽略", listOf(1f, 1.5f, 1f), expand(mapOf(1 to 20, 7 to 60), 40))
        assertEquals("课时缺失按 45 分钟", listOf(1f, 2f, 1f), expand(mapOf(1 to 45), 0))
        assertEquals("相邻课时优先", listOf(1f, 1.5f, 1f), expand(mapOf(1 to 20), 45, mapOf(1 to 40)))
    }

    @Test fun bodyCoordinateIsTheInverseOfWeightedRowsAndMealGaps() {
        val weights = List(12) { 1f }
        val breaks = listOf(3, 7)
        for (row in listOf(.5f, 3.5f, 4f, 7.5f, 9f, 11.99f)) {
            val y = 40f * Policy.weightedRowsAbove(row, weights) + 48f * Policy.crossedMealBreaks(row, breaks)
            assertEquals("行 $row", row, Policy.rowCoordinateFromBodyY(y, 40f, 48f, breaks, weights), 0.01f)
        }
        assertEquals(1.125f, Policy.weightedRowsAbove(1.5f, listOf(1f, .25f, 1f, 1f)), 0f)
        assertEquals("超出底部停在末行", 12f, Policy.rowCoordinateFromBodyY(9999f, 40f, 48f, breaks, weights), 0f)
        assertEquals("空课表", 0f, Policy.rowCoordinateFromBodyY(100f, 40f, 0f, emptyList(), emptyList()), 0f)
    }

    @Test fun pinchKeepsTheFocusedRowUnderTheFingers() {
        fun target(scroll: Float, center: Float, newRow: Float, gap: Float = 0f, breaks: List<Int> = emptyList()): Float {
            val anchor = Policy.capturePinchAnchor(scroll, center, 100f, 40f, gap, breaks, List(12) { 1f })
            return Policy.pinchTargetScrollPx(anchor, 40f, newRow)
        }
        assertEquals("焦点上方 10 行各长高 20", 500f, target(300f, 200f, 60f), 0.01f)
        assertEquals("用餐间隔不随行高缩放", 80f, target(0f, 308f, 60f, 48f, listOf(3)), 0.01f)
        assertEquals("焦点在表头", 0f, target(0f, 50f, 60f, 24f, listOf(3)), 0f)
        assertEquals("缩小时不滚到负值", 0f, target(100f, 150f, 10f), 0f)
    }
}
