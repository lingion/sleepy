package com.lingion.sleepy.widget

import org.junit.Assert.assertEquals
import org.junit.Test

/** 桌面上报多份尺寸时选哪一份渲染：不同厂商会上报横竖两份、镜像份或多档。 */
class WidgetSizeSelectionTest {

    @Test
    fun `picks the reported size that fits the current placement`() {
        val pair = listOf(120f to 300f, 320f to 140f)
        val four = listOf(120f to 300f, 100f to 220f, 320f to 140f, 240f to 110f)
        val mirror = listOf(201f to 100f, 199f to 200f)
        val portrait = 80f to 250f
        val landscape = 300f to 100f
        data class Case(val name: String, val sizes: List<Pair<Float, Float>>, val hint: Pair<Float, Float>?, val want: Pair<Float, Float>?)
        listOf(
            Case("单份直接用", listOf(80f to 60f), null, 80f to 60f),
            Case("横竖两份无提示默认竖放", pair, null, 120f to 300f),
            Case("横竖两份按竖放提示", pair, portrait, 120f to 300f),
            Case("横竖两份按横放提示", pair, landscape, 320f to 140f),
            Case("宽度相近的镜像份取矮者", mirror, null, 201f to 100f),
            Case("镜像份不受提示影响", mirror, 199f to 200f, 201f to 100f),
            Case("多档取最贴合竖放的一档", four, portrait, 100f to 220f),
            Case("多档取最贴合横放的一档", four, landscape, 320f to 140f),
            Case("忽略非正尺寸", listOf(0f to 0f, 80f to 60f, -5f to 10f), null, 80f to 60f),
            Case("没有有效尺寸", listOf(0f to 0f), null, null),
            Case("空列表", emptyList(), null, null)
        ).forEach { assertEquals(it.name, it.want, WidgetSizeCore.pickSizeDp(it.sizes, hint = it.hint)) }

        val (w, h) = WidgetSizeCore.pickSizeDp(four.dropLast(1))!!
        assertEquals("多档无提示仍取竖放", true, h >= w)
    }

    @Test
    fun `legacy option values fall back from min to max to default`() {
        assertEquals(80 to 60, WidgetSizeCore.fallbackSizeDp(80, 60, 320, 580))
        assertEquals(320 to 580, WidgetSizeCore.fallbackSizeDp(0, 0, 320, 580))
        assertEquals(250 to 100, WidgetSizeCore.fallbackSizeDp(0, 0, 0, 0))
    }
}
