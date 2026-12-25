package com.lingion.sleepy.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 节次表头: 行内排布、整列对齐、字号自适应、老式居中列。全部是纯几何。 */
class PeriodHeaderLayoutModelTest {
    private val wide = PeriodHeaderMetrics(startWidth = 34f, endWidth = 34f, labelWidth = 60f, showX = false)
    private val narrow = PeriodHeaderMetrics(startWidth = 30f, endWidth = 30f, labelWidth = 16f, showX = false)

    @Test
    fun `label slides from the left edge to the right edge of the time block`() {
        val m = PeriodHeaderMetrics(40f, 36f, 28f, false)
        // 滑杆位置 → (时间块左缘, 标签左缘, 内容宽)
        mapOf(
            -1f to Triple(28f, 0f, 68f),
            0f to Triple(0f, 6f, 40f),
            1f to Triple(0f, 40f, 68f),
        ).forEach { (u, expected) ->
            val p = m.solvePlacement(u)
            assertEquals("u=$u", expected, Triple(p.timeBaseLeft + 0f, p.labelLeft, p.contentWidth))
            assertEquals("u=$u 预先测量的墨迹宽与排布一致", expected.third, m.inkWidth(u), EPS)
        }
    }

    @Test
    fun `rows of one column share the axis of the widest row`() {
        assertTrue(solveColumnPlacement(emptyList(), 0f).isEmpty())
        assertEquals(listOf(withoutNegativeZero(wide.solvePlacement(0.3f))), solveColumnPlacement(listOf(wide), 0.3f).map(::withoutNegativeZero))
        for (u in listOf(-1f, 0f, 1f)) {
            val (w, n) = solveColumnPlacement(listOf(wide, narrow), u)
            assertEquals("u=$u 最宽行就是自身单行解", withoutNegativeZero(wide.solvePlacement(u)), withoutNegativeZero(w))
            assertEquals("u=$u 列宽统一", w.contentWidth, n.contentWidth, EPS)
            assertEquals("u=$u 时间中线", w.timeBaseLeft + wide.timeMax / 2, n.timeBaseLeft + narrow.timeMax / 2, EPS)
            assertEquals("u=$u 标签中线", w.labelLeft + wide.labelWidth / 2, n.labelLeft + narrow.labelWidth / 2, EPS)
        }
    }

    @Test
    fun `rows stay inside the column when another row has the wider time or label`() {
        val longTime = PeriodHeaderMetrics(startWidth = 60f, endWidth = 60f, labelWidth = 10f, showX = false)
        val longLabel = PeriodHeaderMetrics(startWidth = 20f, endWidth = 20f, labelWidth = 70f, showX = false)
        val rows = listOf(longTime, longLabel)
        for (u in listOf(-1f, -0.4f, 0f, 0.4f, 1f)) {
            solveColumnPlacement(rows, u).forEachIndexed { i, p ->
                assertTrue("u=$u row=$i $p", p.timeBaseLeft >= -EPS && p.labelLeft >= -EPS)
                assertTrue("u=$u row=$i $p", p.timeBaseLeft + rows[i].timeMax <= p.contentWidth + EPS)
                assertTrue("u=$u row=$i $p", p.labelLeft + rows[i].labelWidth <= p.contentWidth + EPS)
            }
        }
    }

    @Test
    fun `font follows card height inside the readable range and never overlaps`() {
        fun at(height: Float) = PeriodHeaderAdaptiveFont.forPreview(200f, height)
        assertEquals("高卡触顶", PeriodHeaderAdaptiveFont(timeSize = 14f, labelSize = 16f), at(200f))
        for (h in listOf(14f, 18f, 30f, 39f, 44f, 52f)) {
            val f = at(h)
            assertEquals("h=$h label", (h + 2.5f) / 3.75f, f.labelSize, EPS)
            assertEquals("h=$h time", f.labelSize - 1f, f.timeSize, EPS)
            assertTrue("h=$h 三行放得下", f.timeSize * 2.5f + f.labelSize * 1.25f <= h + EPS)
        }
    }

    @Test
    fun `ink wider than the card shrinks the whole column by its widest row`() {
        fun row(ink: Float) = PeriodHeaderAdaptiveFont.RowConstraint(ink, ink / 2, ink / 2)
        fun column(vararg inks: Float) = PeriodHeaderAdaptiveFont.forColumn(20f, 52f, inks.map(::row))
        val free = PeriodHeaderAdaptiveFont.forPreview(20f, 52f)
        assertEquals("放得下就与预览一致", free, column(10f))
        assertEquals("空列", free, column())
        val tight = column(10f, 80f)
        assertEquals("最宽行决定字号", column(80f), tight)
        // 墨迹按基准 12sp 实测, 换算到实际字号后刚好等于卡宽
        assertEquals(20f, 80f * tight.labelSize / PeriodHeaderAdaptiveFont.BASE_LABEL_SP, EPS)
        assertTrue(tight.timeSize < free.timeSize)
    }

    @Test
    fun `dash column centres every dash glyph and label on one axis`() {
        // 名称, 各行(标签, 起, 横线, 止), 期望轴, 期望宽
        val cases = listOf(
            Triple("时间撑宽", listOf(ink(16f, 30f, 6f, 30f), ink(60f, 32f, 6f, 45f)), 38f to 89f),
            Triple("标签撑左", listOf(ink(16f, 30f, 0f, 30f), ink(80f, 20f, 0f, 45f)), 43f to 91f),
        )
        for ((name, rows, expected) in cases) {
            val column = legacyDashColumnPx(rows, padPx = 3f)
            assertEquals(name, expected, column.dashCenterX to column.columnWidthPx)
            rows.zip(column.placements).forEach { (row, p) ->
                assertEquals("$name 横线", column.dashCenterX, p.timeLeft + row.timeLeftPx + row.dashPx / 2, EPS)
                assertEquals("$name 标签", column.dashCenterX, p.labelLeft + row.labelPx / 2, EPS)
            }
        }
        assertEquals(LegacyDashColumn(0f, 0f, emptyList()), legacyDashColumnPx(emptyList(), 3f))
    }

    @Test
    fun `centred column centres the whole time string instead of the dash`() {
        val rows = listOf(ink(20f, 30f, 6f, 36f), ink(54f, 32f, 6f, 30f))
        val column = legacyCenteredColumnPx(rows, padPx = 4f)
        assertEquals(80f, column.columnWidthPx, EPS)
        rows.zip(column.placements).forEach { (row, p) ->
            assertEquals(40f, p.timeLeft + (row.timeLeftPx + row.dashPx + row.timeRightPx) / 2, EPS)
            assertEquals(40f, p.labelLeft + row.labelPx / 2, EPS)
        }
    }

    @Test
    fun `vertical fit gives up the gap before it shrinks the font`() {
        val row = listOf(ink(20f, 30f, 6f, 30f, labelHeight = 14f, timeHeight = 13f))
        // (卡高, 行距) → (字号比例, 标签顶, 时间顶)
        listOf(
            (54f to 4f) to LegacyDashColumnVertical(1f, 11.5f, 29.5f),
            (54f to 0f) to LegacyDashColumnVertical(1f, 13.5f, 27.5f),
            (30f to 4f) to LegacyDashColumnVertical(1f, 0f, 17f),
            (27f to 0f) to LegacyDashColumnVertical(1f, 0f, 14f),
            (20f to 4f) to LegacyDashColumnVertical(20f / 27f, 0f, 14f * 20f / 27f),
            (0f to 4f) to LegacyDashColumnVertical(1f, 0f, 0f),
        ).forEach { (input, expected) ->
            val fit = legacyColumnVerticalFit(row, input.first, rowGapPx = input.second)
            assertEquals("$input 比例", expected.fontScale, fit.fontScale, EPS)
            assertEquals("$input 标签顶", expected.labelTopPx, fit.labelTopPx, EPS)
            assertEquals("$input 时间顶", expected.timeTopPx, fit.timeTopPx, EPS)
        }
        val mixed = listOf(
            ink(20f, 30f, 6f, 30f, labelHeight = 14f, timeHeight = 9f),
            ink(20f, 30f, 6f, 30f, labelHeight = 10f, timeHeight = 13f),
        )
        for (rows in listOf(mixed, mixed.reversed())) {
            assertEquals("整列按最高标签加最高时间", 20f / 27f, legacyColumnVerticalFit(rows, 20f).fontScale, EPS)
        }
        assertEquals(
            "未测行高时按宽度估值", LegacyDashColumnVertical(1f, 4f, 24f),
            legacyColumnVerticalFit(listOf(ink(20f, 30f, 6f, 36f)), 100f),
        )
    }

    private fun withoutNegativeZero(p: PeriodHeaderPlacement) = p.copy(timeBaseLeft = p.timeBaseLeft + 0f)

    private fun ink(
        label: Float, start: Float, dash: Float, end: Float, labelHeight: Float = 0f, timeHeight: Float = 0f,
    ) = LegacyDashRowInk(label, start, dash, end, labelHeight, timeHeight)

    private companion object {
        const val EPS = 0.01f
    }
}
