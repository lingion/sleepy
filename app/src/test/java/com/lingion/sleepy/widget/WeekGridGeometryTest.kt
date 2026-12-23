package com.lingion.sleepy.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekGridGeometryTest {
    @Test
    fun `room label shrinks into a short reserve band and otherwise keeps its size`() {
        val (short, shortBaseline) = WeekGridWidgetProvider.weekGridRoomLabelLayout(
            cardBottom = 30f, unifiedPad = 4f, roomReserveH = 2f, requestedSize = 5f)
        assertTrue("size=$short", short <= 2f / 1.1f)
        assertTrue("baseline=$shortBaseline", shortBaseline >= 30f - 4f - short)
        val (size, baseline) = WeekGridWidgetProvider.weekGridRoomLabelLayout(
            cardBottom = 100f, unifiedPad = 4f, roomReserveH = 12f, requestedSize = 6f)
        assertEquals(6f, size, 0f)
        assertEquals(100f - 4f - 6f * 0.3f, baseline, 0.001f)
    }

    @Test
    fun `short widgets fall to the color band tier and tall ones keep time labels`() {
        for (density in listOf(2f, 3f)) for ((heightDp, band) in listOf(40 to true, 80 to true, 600 to false)) {
            val (bodyH, slotH) = WeekGridWidgetProvider.weekGridBodyGeomPx((heightDp * density).toInt(), density, 12)
            val name = "$heightDp dp at $density"
            assertEquals(name, band, WeekGridWidgetProvider.weekGridColorBand(slotH, density))
            assertTrue("$name keeps the floor", bodyH >= 20 * density && slotH >= 3 * density)
            if (!band) assertTrue("$name shows times", slotH > 18f * density)
        }
    }

    @Test
    fun `weekgrid meal break keeps rigid equal-height rows and adds a fixed band`() {
        // 用户 2026-10 令: 长课间留白不掏掉行高 — 所有课程行等高 (slotH 恒定),
        // 留白 = 行边界之间的固定薄带 (24dp×density×fontScale), body 边界恒不变。
        val (normalBody, normalSlot) = WeekGridWidgetProvider.weekGridBodyGeomPx(1200, 2f, 12)
        val (breakBody, breakSlot) = WeekGridWidgetProvider.weekGridBodyGeomPx(
            1200, 2f, 12, mealBreakCount = 1, fontScale = 1f)
        assertEquals("body 边界不受开关影响", normalBody, breakBody)
        // widget 位图不可滚动 — 带厚只能由全体行均摊 (每行 ~2% 细缩), 但**每行仍等高**:
        // 用户禁的是"拉长其中一节课的网格"(旧行权重模型只有餐段邻行被拉长), 不是禁均摊。
        assertTrue("带厚由全体行均摊", breakSlot < normalSlot)
        assertTrue("均摊幅度有限 (≠旧行拉伸)", normalSlot - breakSlot < 0.05f * normalSlot)
        // 带厚口径: density=2, fontScale=1 → 24×2×1 = 48px
        assertEquals(48f, WeekGridWidgetProvider.mealBreakBandPx(2f, 1f), 0.001f)
        // 带按越过的带数累计 — 行 0..3 无带, 行 4+ (锚行 3 之后) +bandPx
        val gap = (1.5f * 2f).toInt().toFloat()
        val band = WeekGridWidgetProvider.mealBreakBandPx(2f, 1f)
        val bodyTop = 100f
        fun top(i: Int) = WeekGridWidgetProvider.weekGridRowTopPx(
            bodyTop, gap, breakSlot.toFloat(), i, breakAfterRows = setOf(3), bandPx = band)
        // 行内容高 = top(i+1)−top(i)−gap−(i..i+1 之间的带厚); 每行恒 slotH = 内容刚
        val h0 = top(1) - top(0) - gap
        val h3 = top(4) - top(3) - gap - band
        assertEquals("所有行等高 (含跨带行)", h0.toFloat(), h3, 0.001f)
        assertEquals("带厚只落在行间空隙", breakSlot + band + gap, top(4) - top(3), 0.001f)
        assertEquals("无带行距逐字节旧语义", bodyTop + gap + 2f * (breakSlot + gap), top(2), 0.001f)
    }
}
