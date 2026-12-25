package com.lingion.sleepy.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 左侧节次栏列宽与字号的取舍。 */
class PeriodHeaderColumnSizingTest {
    private val pad = 6f
    private val textWidth = 50f
    private val total = 360f

    private fun solve(font: Float = 1f, width: Float = 1f, maxText: Float = 2f, text: Float = textWidth) =
        PeriodHeaderColumnSizing.solve(font, width, maxText, minWidthDp = 46f, horizontalPadDp = pad, totalWidthDp = total) {
            pad + text * it
        }

    private val scales = (14..30).map { it / 20f }

    @Test
    fun defaults_keep_the_content_width_with_the_minimum() {
        assertEquals(PeriodHeaderColumnSizing.Result(56f, 1f), solve())
        assertEquals(PeriodHeaderColumnSizing.Result(46f, 1f), solve(text = 30f))
        // 行高已经装不下默认字号时, 由单元格自己缩字, 这里不改变默认结果
        assertEquals(PeriodHeaderColumnSizing.Result(56f, 1f), solve(maxText = 0.8f))
    }

    @Test
    fun text_always_fits_the_column_and_stays_readable() {
        for (font in scales) for (width in scales) for (text in listOf(30f, 50f, 90f, 200f)) {
            val r = solve(font, width, text = text)
            val at = "font=$font width=$width text=$text $r"
            assertTrue(at, pad + text * r.textScale <= r.widthDp + 0.01f)
            assertTrue(at, r.textScale >= PeriodHeaderColumnSizing.MIN_TEXT_SCALE - 0.001f)
            assertTrue(at, r.textScale <= font + 0.001f)
        }
    }

    @Test
    fun width_follows_the_slider_and_stops_at_the_share_of_the_grid() {
        val widths = scales.map { solve(width = it).widthDp }
        assertEquals(widths.sorted(), widths)
        assertTrue(widths.first() < 56f && widths.last() > 56f)
        assertEquals(total * PeriodHeaderColumnSizing.MAX_WIDTH_FRACTION, solve(width = 1.5f, text = 100f).widthDp, 0.01f)
        // 默认宽度本身就超过上限时保持默认, 不被动收窄
        assertEquals(206f, solve(text = 200f).widthDp, 0.01f)
    }

    @Test
    fun narrowing_uses_up_the_reserved_width_before_shrinking_text() {
        // 列宽按 50dp 文字预留, 实际只画 35dp
        fun drawn(width: Float) = PeriodHeaderColumnSizing.solve(
            1f, width, 1f, minWidthDp = 46f, horizontalPadDp = pad, totalWidthDp = total, drawnTextFraction = 0.7f,
        ) { pad + textWidth * it }
        assertEquals(PeriodHeaderColumnSizing.Result(56f, 1f), drawn(1f))
        assertEquals(1f, drawn(0.8f).textScale, 0f)
        for (width in scales) {
            val r = drawn(width)
            assertTrue("$width $r", pad + 35f * r.textScale <= r.widthDp + 0.01f)
        }
        assertTrue(drawn(0.7f).textScale < 1f)
    }

    @Test
    fun enlarged_text_is_capped_by_row_height() {
        assertEquals(1.5f, solve(font = 1.5f).textScale, 0.001f)
        assertEquals(1.2f, solve(font = 1.5f, maxText = 1.2f).textScale, 0.001f)
        assertEquals(1f, solve(font = 1.5f, maxText = 0.8f).textScale, 0.001f)
    }

    @Test
    fun three_line_text_that_fills_the_row_has_no_room_to_grow() {
        val font = PeriodHeaderAdaptiveFont.forPreview(cardWidthSp = 80f, cardHeightSp = 50f)
        fun max(height: Float) = PeriodHeaderColumnSizing.maxTextScale(height, 1f, 1f, font.labelSize, hideTime = false)
        assertEquals(1f, max(50f), 0.001f)
        assertTrue(max(80f) > 1.4f)
    }

    @Test
    fun legacy_text_grows_until_its_rows_fill_the_height() {
        fun max(hideTime: Boolean) = PeriodHeaderColumnSizing.maxTextScale(59.5f, 1f, 1f, null, hideTime)
        // 标签 12sp 与时间 11sp, 行高 1.25 倍, 中间留 2dp
        assertEquals(2f, max(hideTime = false), 0.001f)
        assertTrue(max(hideTime = true) > max(hideTime = false))
    }
}
