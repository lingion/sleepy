package com.lingion.sleepy.widget

import android.graphics.Color
import com.lingion.sleepy.util.CourseColorUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 小组件外观（不透明度、自定义底色）如何改写主题配色。 */
class WidgetAppearanceTest {
    private val base = WidgetBitmapRenderers.Scheme(
        bg = 0xFFFEF7FF.toInt(),
        primary = 0xFF6750A4.toInt(),
        primaryContainer = 0xFFEADDFF.toInt(),
        secondaryContainer = 0xFFE8DEF8.toInt(),
        onPrimaryContainer = 0xFF21005D.toInt(),
        onSurface = 0xFF1D1B20.toInt(),
        onSurfaceVariant = 0xFF49454F.toInt(),
        surfaceContainer = 0xFFF3EDF7.toInt(),
        surfaceContainerLowest = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFE7E0EC.toInt(),
        isDark = false
    )

    private fun resolve(appearance: TodayWidgetAppearance, from: WidgetBitmapRenderers.Scheme = base) =
        WidgetBitmapRenderers.resolveTodayScheme(from, appearance)

    @Test
    fun `opacity fades surfaces but keeps theme hues until fully transparent`() {
        assertEquals("默认外观不得改动主题", base, resolve(TodayWidgetAppearance()))

        val half = resolve(TodayWidgetAppearance(opacity = 50, courseColorMarker = true))
        assertEquals(0x80FEF7FF.toInt(), half.bg)
        assertEquals(0x80E7E0EC.toInt(), half.surfaceVariant)
        assertEquals("周列表和周视图的列背景同步变淡",
            0x80EADDFF.toInt() to 0x80F3EDF7.toInt(), half.primaryContainer to half.surfaceContainer)
        assertEquals(base.primary to base.onSurface, half.primary to half.onSurface)
        assertEquals(0x80, half.courseFillAlpha)
        assertTrue(half.courseColorMarker)
        assertFalse(half.minimal)

        val clear = resolve(TodayWidgetAppearance(opacity = 0, backgroundColorHex = "#141619", courseColorMarker = true))
        assertTrue(clear.minimal)
        assertEquals(0, clear.bg ushr 24)
        assertEquals(Color.TRANSPARENT, clear.surfaceVariant)
        assertEquals("列背景全透明", 0 to 0, (clear.primaryContainer ushr 24) to (clear.surfaceContainer ushr 24))
        assertEquals("今天列标题也用暖白字", 0xFFFFF8EB.toInt(), clear.onPrimaryContainer)
        assertEquals("透明底上用暖白字", 0xFFFFF8EB.toInt() to 0xFFFFF8EB.toInt(), clear.onSurface to clear.primary)
        assertEquals(0, clear.courseFillAlpha)
        assertTrue(clear.courseColorMarker)
    }

    @Test
    fun `custom background picks legible ink regardless of the theme brightness`() {
        val dark = resolve(TodayWidgetAppearance(opacity = 80, backgroundColorHex = "#141619"))
        assertEquals(0xCC141619.toInt(), dark.bg)
        assertTrue(dark.isDark)
        assertFalse(dark.minimal)
        assertTrue(CourseColorUtil.luminance(dark.onSurface) > 0.7f)
        assertTrue(CourseColorUtil.luminance(dark.primary) > 0.7f)
        for (column in listOf(dark.primaryContainer, dark.surfaceContainer)) {
            assertEquals(0xCC, column ushr 24)
            assertTrue("列背景随自定义深色底走，亮字才看得清", CourseColorUtil.luminance(column) < 0.35f)
        }

        val light = resolve(TodayWidgetAppearance(opacity = 100, backgroundColorHex = "#FFF6EC"), base.copy(isDark = true))
        assertEquals(0xFFFFF6EC.toInt(), light.bg)
        assertFalse(light.isDark)
        assertNull(light.courseFillAlpha)
        assertTrue(CourseColorUtil.luminance(light.onSurface) < 0.3f)
        for (column in listOf(light.primaryContainer, light.surfaceContainer)) {
            assertEquals(0xFF, column ushr 24)
            assertTrue(CourseColorUtil.luminance(column) > 0.75f)
        }
    }

    @Test
    fun `custom color list normalizes deduplicates caps and removes`() {
        val core = TodayWidgetAppearanceCore
        assertEquals(
            listOf("#1A2B3C", "#1A2B3C", null, null),
            listOf("#ff1a2b3c", " #1a2b3c ", "not-a-color", "#12345").map(core::normalizeHex)
        )
        assertTrue("预设色不进自定义列表", core.addCustomColor(emptyList(), core.PRESET_BACKGROUND_HEXES.first()).isEmpty())
        val full = (1..15).fold(emptyList<String>()) { list, i -> core.addCustomColor(list, "#%02X1122".format(i)) }
        assertEquals(core.MAX_CUSTOM_COLORS, full.size)
        assertEquals(full, core.addCustomColor(full, full.first().lowercase()))
        assertEquals(full.dropLast(1), core.removeCustomColor(full, full.last().lowercase()))
    }
}
