package com.lingion.sleepy.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.util.ConflictVariant
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 冲突簇内的卡片矩形、命中区、形态与徽标判定。
 * 两条硬规则: 「右下」锚课程自身区间而不是簇格位; 卡片尺寸只跟课走, 换层不变。
 */
class ConflictCardGeometryTest {
    private val colW = 100.dp
    private val rowH = 58.dp
    private val gapH = 4.dp

    private fun card(start: Int, rows: Int, isTop: Boolean, form: ConflictVariant, inset: Dp = 8.dp) =
        conflictCardRect(start, rows, isTop, form, colW, rowH, gapH, minStart = 1, topInset = inset)

    @Test
    fun `card rect depends on the course interval and only its corner depends on the layer`() {
        val (stack, rail, fold) = listOf(ConflictVariant.STACK, ConflictVariant.RAIL, ConflictVariant.FOLD)
        listOf(
            "叠放短课在顶" to card(1, 2, true, stack) to ConflictRect(0.dp, 0.dp, 92.dp, 104.dp),
            "叠放短课在底" to card(1, 2, false, stack) to ConflictRect(8.dp, 8.dp, 92.dp, 104.dp),
            "叠放长课在顶" to card(1, 3, true, stack) to ConflictRect(0.dp, 0.dp, 92.dp, 162.dp),
            "叠放长课在底" to card(1, 3, false, stack) to ConflictRect(8.dp, 8.dp, 92.dp, 162.dp),
            "叠放后段成员在顶" to card(4, 3, true, stack) to ConflictRect(0.dp, 174.dp, 92.dp, 162.dp),
            "叠放第二节在底" to card(2, 1, false, stack) to ConflictRect(8.dp, 66.dp, 92.dp, 46.dp),
            "侧轨在顶收窄" to card(1, 2, true, rail, 16.dp) to ConflictRect(0.dp, 0.dp, 84.dp, 112.dp),
            "侧轨在底全宽" to card(1, 2, false, rail, 16.dp) to ConflictRect(0.dp, 0.dp, 100.dp, 112.dp),
            "折角在顶" to card(1, 3, true, fold) to ConflictRect(0.dp, 0.dp, 100.dp, 170.dp),
            "折角在底" to card(1, 3, false, fold) to ConflictRect(0.dp, 0.dp, 100.dp, 170.dp),
        ).forEach { (case, expected) -> assertEquals(case.first, expected, case.second) }
    }

    @Test
    fun `hidden course hit area is anchored to its own bottom right`() {
        for (form in listOf(ConflictVariant.STACK, ConflictVariant.RAIL)) for ((start, bottom) in listOf(1 to 112.dp, 2 to 170.dp)) {
            val mark = conflictMarkRect(start, 2, form, colW, rowH, gapH, minStart = 1, clusterH = rowH * 3 - gapH)
            assertEquals("$form 第 $start 节起", ConflictRect(64.dp, bottom - 36.dp, 36.dp, 36.dp), mark)
        }
    }

    @Test
    fun `fold hit area follows the fold size setting`() {
        fun side(variant: ConflictVariant, width: Float, fold: Float) = foldSwitchHitArea(variant, width, 170f, fold)
        assertEquals(36f to 36f, foldSwitchHitArea(ConflictVariant.FOLD, 100f, 170f))
        assertEquals(48f to 48f, side(ConflictVariant.FOLD, 100f, 28f))
        assertEquals("窄卡钳制", 30f to 30f, side(ConflictVariant.FOLD, 30f, 28f))
        assertEquals("其余形态不可点", 0f to 0f, side(ConflictVariant.STACK, 100f, 28f))
    }

    @Test
    fun `cluster form survives a swap that leaves nothing hidden`() {
        assertEquals("被盖课的形态优先", ConflictVariant.STACK, clusterForm("fold", ConflictVariant.STACK, foldEligible = true))
        assertEquals(ConflictVariant.RAIL, clusterForm("rail", null))
        assertEquals(ConflictVariant.STACK, clusterForm("stack", null))
        assertEquals("同起点", ConflictVariant.FOLD, clusterForm("fold", null, foldEligible = true))
        assertEquals("错位起点回落", ConflictVariant.STACK, clusterForm("fold", null, foldEligible = false))
    }

    @Test
    fun `badge needs three layers and a hidden one`() {
        assertEquals(listOf(false, true, false), listOf(2 to 1, 3 to 1, 3 to 0).map { (n, hidden) -> conflictShowBadge(n, hidden) })
    }

    /** issue#146: 实测行高的那一支曾把参数写反, 整簇下移两节。两支都必须向上回退。 */
    @Test
    fun `cluster content moves up from the anchor row to the earliest row`() {
        for (span in listOf<((Float, Float) -> Dp)?>(null, { from, to -> rowH * (to - from) })) {
            assertEquals((-58).dp, clusterYOffset(rowH, baseRowFrac = 1f, minStartRow = 0f, spanDpOf = span))
            assertEquals(0.dp, clusterYOffset(rowH, baseRowFrac = 2f, minStartRow = 2f, spanDpOf = span))
        }
    }

    @Test
    fun laneFontShrinksBelow150DpDownToSixtyPercent() {
        for ((width, scale) in listOf(300 to 1f, 150 to 1f, 100 to 2f / 3f, 66 to 0.6f)) {
            assertEquals("$width dp", scale, weekLaneFontScale(width.dp), 1e-4f)
        }
    }
}
