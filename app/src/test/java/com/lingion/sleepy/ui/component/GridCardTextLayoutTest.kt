package com.lingion.sleepy.ui.component

import androidx.compose.ui.text.style.TextAlign
import com.lingion.sleepy.util.GridCardTextSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 网格卡片两段文字的几何: 任何位置取值下都不重叠、不出界, 顺序由位置决定。 */
class GridCardTextLayoutTest {
    private val steps = (0..20).map { it / 20f }

    @Test
    fun defaults_reproduce_the_fixed_layout() {
        val spec = GridCardTextSpec()
        // 课程名在副信息以上的空间里居中, 副信息贴底
        val tops = GridCardTextLayout.tops(height = 100, nameHeight = 26, subHeight = 22, nameY = spec.name.y, subY = spec.sub.y)
        assertEquals(GridCardTextLayout.Tops(name = 26, sub = 78), tops)
        assertEquals(100, GridCardTextLayout.subMaxHeight(100, spec.sub.maxLines, nameLineHeight = 13f, subLineHeight = 11f))
        assertEquals(TextAlign.Center, GridCardTextLayout.align(spec.name.x))
        assertEquals(10, GridCardTextLayout.left(width = 60, boxWidth = 40, inkLeft = 3f, inkRight = 30f, x = spec.name.x))
    }

    @Test
    fun lines_never_overlap_or_leave_the_card_and_the_higher_position_is_always_on_top() {
        for (nameY in steps) for (subY in steps) for ((nameH, subH) in listOf(26 to 22, 13 to 11, 60 to 40)) {
            val tops = GridCardTextLayout.tops(100, nameH, subH, nameY, subY)
            val at = "nameY=$nameY subY=$subY"
            if (subY >= nameY) assertTrue(at, tops.name + nameH <= tops.sub) else assertTrue(at, tops.sub + subH <= tops.name)
            assertTrue(at, tops.name >= 0 && tops.name + nameH <= 100)
            assertTrue(at, tops.sub >= 0 && tops.sub + subH <= 100)
        }
    }

    @Test
    fun extra_sub_lines_leave_one_line_for_the_course_name() {
        assertEquals(47, GridCardTextLayout.subMaxHeight(60, maxLines = 6, nameLineHeight = 13f, subLineHeight = 11f))
        // 矮卡片: 两行副信息的原有保证优先, 且不超过卡片高度
        assertEquals(22, GridCardTextLayout.subMaxHeight(30, maxLines = 6, nameLineHeight = 13f, subLineHeight = 11f))
        assertEquals(15, GridCardTextLayout.subMaxHeight(15, maxLines = 6, nameLineHeight = 13f, subLineHeight = 11f))
    }

    @Test
    fun horizontal_position_moves_the_ink_from_edge_to_edge() {
        // 换行后的文本框占满 60px, 笔画只占其中 10..50
        fun inkLeft(x: Float) = GridCardTextLayout.left(60, 60, 10f, 50f, x) + 10
        assertEquals(0, inkLeft(0f))
        assertEquals(20, inkLeft(1f))
        val positions = steps.map(::inkLeft)
        assertEquals(positions.sorted(), positions)
        assertEquals(TextAlign.Left, GridCardTextLayout.align(0f))
        assertEquals(TextAlign.Right, GridCardTextLayout.align(1f))
    }
}
