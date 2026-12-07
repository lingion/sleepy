package com.lingion.sleepy.widget

import android.graphics.Color
import com.lingion.sleepy.ui.screen.widget.WidgetEditAppearanceSection
import com.lingion.sleepy.util.CourseColorUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure-JVM tests for widget appearance color derivation, custom swatch
 * management, receiver scoping, and Today bottom bar layout invariants.
 */
class WidgetAppearanceTest {

    private val lightBase = WidgetBitmapRenderers.Scheme(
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

    @Test
    fun `default appearance keeps base theme scheme untouched`() {
        val resolved = WidgetBitmapRenderers.resolveTodayScheme(lightBase, TodayWidgetAppearance())
        assertEquals(lightBase.bg, resolved.bg)
        assertEquals(lightBase.primary, resolved.primary)
        assertEquals(lightBase.onSurface, resolved.onSurface)
        assertEquals(lightBase.onSurfaceVariant, resolved.onSurfaceVariant)
        assertEquals(lightBase.surfaceVariant, resolved.surfaceVariant)
        assertFalse(resolved.minimal)
        assertFalse(resolved.courseColorMarker)
        assertNull(resolved.courseFillAlpha)
    }

    @Test
    fun `translucent default appearance preserves theme hues and applies background alpha`() {
        val appearance = TodayWidgetAppearance(opacity = 50, courseColorMarker = true)
        val resolved = WidgetBitmapRenderers.resolveTodayScheme(lightBase, appearance)
        val expectedAlpha = (255 * 50 + 50) / 100
        assertEquals((expectedAlpha shl 24) or (lightBase.bg and 0x00FFFFFF), resolved.bg)
        assertEquals((expectedAlpha shl 24) or (lightBase.surfaceVariant and 0x00FFFFFF), resolved.surfaceVariant)
        assertEquals(lightBase.primary, resolved.primary)
        assertEquals(lightBase.onSurface, resolved.onSurface)
        assertEquals(expectedAlpha, resolved.courseFillAlpha)
        assertTrue(resolved.courseColorMarker)
        assertFalse(resolved.minimal)
    }

    @Test
    fun `zero opacity enters minimal mode with warm white foreground and transparent background`() {
        val resolved = WidgetBitmapRenderers.resolveTodayScheme(
            lightBase,
            TodayWidgetAppearance(opacity = 0, backgroundColorHex = "#141619", courseColorMarker = true)
        )
        assertTrue(resolved.minimal)
        assertEquals(0, resolved.bg ushr 24)
        assertEquals(Color.TRANSPARENT, resolved.surfaceVariant)
        assertEquals(0xFFFFF8EB.toInt(), resolved.onSurface)
        assertEquals(0xFFFFF8EB.toInt(), resolved.primary)
        assertEquals(0, resolved.courseFillAlpha)
        assertTrue(resolved.courseColorMarker)
    }

    @Test
    fun `custom dark background adapts ink to light and marks scheme dark`() {
        val resolved = WidgetBitmapRenderers.resolveTodayScheme(
            lightBase,
            TodayWidgetAppearance(opacity = 80, backgroundColorHex = "#141619")
        )
        assertTrue(resolved.isDark)
        assertFalse(resolved.minimal)
        assertEquals(0x141619, resolved.bg and 0x00FFFFFF)
        assertEquals((255 * 80 + 50) / 100, resolved.bg ushr 24)
        assertTrue(
            "dark custom background must yield bright legible text",
            CourseColorUtil.luminance(resolved.onSurface) > 0.7f
        )
        assertTrue(
            "dark custom background must yield bright primary accent",
            CourseColorUtil.luminance(resolved.primary) > 0.7f
        )
    }

    @Test
    fun `custom light background adapts ink to dark and marks scheme light`() {
        val resolved = WidgetBitmapRenderers.resolveTodayScheme(
            lightBase.copy(isDark = true),
            TodayWidgetAppearance(opacity = 100, backgroundColorHex = "#FFF6EC")
        )
        assertFalse(resolved.isDark)
        assertEquals(0xFFF6EC, resolved.bg and 0x00FFFFFF)
        assertEquals(0xFF, resolved.bg ushr 24)
        assertNull(resolved.courseFillAlpha)
        assertTrue(
            "light custom background must yield dark legible text",
            CourseColorUtil.luminance(resolved.onSurface) < 0.3f
        )
    }

    @Test
    fun `custom color helpers normalize dedup cap and remove cleanly`() {
        assertEquals("#1A2B3C", TodayWidgetAppearanceCore.normalizeHex("#ff1a2b3c"))
        assertEquals("#1A2B3C", TodayWidgetAppearanceCore.normalizeHex(" #1a2b3c "))
        assertNull(TodayWidgetAppearanceCore.normalizeHex("not-a-color"))
        assertNull(TodayWidgetAppearanceCore.normalizeHex("#12345"))

        var list = emptyList<String>()
        // Presets should not be duplicated into custom user colors.
        list = TodayWidgetAppearanceCore.addCustomColor(list, TodayWidgetAppearanceCore.PRESET_BACKGROUND_HEXES.first())
        assertTrue(list.isEmpty())

        for (i in 1..15) {
            list = TodayWidgetAppearanceCore.addCustomColor(list, String.format("#%02X1122", i))
        }
        assertEquals(TodayWidgetAppearanceCore.MAX_CUSTOM_COLORS, list.size)
        // Duplicate add keeps list unchanged.
        assertEquals(list, TodayWidgetAppearanceCore.addCustomColor(list, list.first().lowercase()))

        val removed = TodayWidgetAppearanceCore.removeCustomColor(list, list.last().lowercase())
        assertEquals(list.size - 1, removed.size)
        assertFalse(removed.contains(list.last()))
    }

    @Test
    fun `appearance section applies to all Today and TwoDay receivers only`() {
        val supported = listOf(
            "TodayWidgetReceiver",
            "TodaySmallWidgetReceiver",
            "TodayWideWidgetReceiver",
            "TwoDayWidgetReceiver",
            "TwoDaySmallWidgetReceiver",
            "TwoDayWideWidgetReceiver",
        )
        supported.forEach { assertTrue("$it should be supported", WidgetEditAppearanceSection.appliesTo(it)) }

        val unsupported = listOf(
            null,
            "WeekGridWidgetProvider",
            "WeekGridSmallWidgetProvider",
            "WeekGridHorizontalWidgetProvider",
            "WeekGridVerticalWidgetProvider",
            "WeekListWidgetReceiver",
            "WeekListSmallWidgetReceiver",
            "WeekListWideWidgetReceiver",
            "WeekViewWidgetReceiver",
            "WeekViewSmallWidgetReceiver",
        )
        unsupported.forEach { assertFalse("$it should not be supported", WidgetEditAppearanceSection.appliesTo(it)) }
    }

    @Test
    fun `today static nav layout keeps 40dp buttons with 6dp spacing and bottom anchoring`() {
        var dir: File? = File(".").absoluteFile
        while (dir != null && !File(dir, "app/src/main").isDirectory) dir = dir.parentFile
        assertNotNull(dir)
        val xml = File(dir, "app/src/main/res/layout/widget_today_nav_static.xml").readText()
        assertTrue(xml.contains("android:id=\"@+id/widget_today_nav_prev\""))
        assertTrue(xml.contains("android:layout_width=\"40dp\""))
        assertTrue(xml.contains("android:layout_marginStart=\"6dp\""))
        assertTrue(xml.contains("android:layout_marginEnd=\"6dp\""))

        val todaySource = File(dir, "app/src/main/java/com/lingion/sleepy/widget/TodayWidget.kt").readText()
        assertFalse(
            "TodayWidget bottom bar must stay anchored at bottom instead of floating up via MARGIN_BOTTOM",
            todaySource.contains("RemoteViews.MARGIN_BOTTOM")
        )
    }
}
