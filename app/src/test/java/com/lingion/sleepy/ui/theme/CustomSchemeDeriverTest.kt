package com.lingion.sleepy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.lingion.sleepy.data.CustomTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 自定义主题派生: 种子只给色相, 明度结构与语义色照抄模板。 */
class CustomSchemeDeriverTest {
    private fun theme(
        primary: String = "#7C4DFF",
        secondary: String = "#546E7A",
        tertiary: String = "#EF6C00",
        surfaceHue: Double = 265.0,
        surfaceChroma: Double = 8.0,
    ) = CustomTheme(
        id = "test", name = "test", primary = primary, secondary = secondary,
        tertiary = tertiary, surfaceHue = surfaceHue, surfaceChroma = surfaceChroma, createdAt = 0L,
    )

    private fun light(theme: CustomTheme = theme()) = CustomSchemeDeriver.derive(theme, isDark = false)
    private fun dark(theme: CustomTheme = theme()) = CustomSchemeDeriver.derive(theme, isDark = true)

    @Test
    fun anySeedOrSurfaceTendencyKeepsReadableTemplateLuminance() {
        val seeds = listOf("#000000", "#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "garbage", "", "#FFF", "#12")
            .map { it to theme(primary = it, secondary = it, tertiary = it) }
        val tendencies = listOf(0.0 to 0.0, 360.0 to 100.0, -40.0 to -5.0)
            .map { (hue, chroma) -> "$hue/$chroma" to theme(surfaceHue = hue, surfaceChroma = chroma) }
        for ((label, theme) in seeds + tendencies + ("default" to theme())) {
            val light = light(theme)
            val dark = dark(theme)
            assertTrue("$label 亮色背景", light.background.luma() > 0.5f)
            assertTrue("$label 暗色背景", dark.background.luma() < 0.5f)
            assertTrue("$label 容器", dark.primaryContainer.luma() < light.primaryContainer.luma())
            assertTrue("$label 表面", dark.surface.luma() < light.surface.luma())
        }
        with(light()) { assertTrue("深底浅字", primary.luma() < 0.5f && onPrimary.luma() > 0.5f) }
        with(dark()) { assertTrue("浅底深字", primary.luma() > 0.5f && onPrimary.luma() < 0.5f) }
        for (achromatic in listOf("#000000", "#FFFFFF")) {
            assertEquals(achromatic, LightScheme.primary.luma(), light(theme(primary = achromatic)).primary.luma(), 0.2f)
        }
    }

    @Test
    fun everyHueStaysReadableInBothModes() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance()
            val y = b.luminance()
            return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
        }
        for (hue in 0 until 360 step 30) {
            val rgb = CustomSchemeDeriver.hsvToColor(hue.toFloat(), 1f, 1f)
            val hex = "#%02X%02X%02X".format(
                (rgb.red * 255).toInt(), (rgb.green * 255).toInt(), (rgb.blue * 255).toInt()
            )
            val theme = theme(primary = hex, secondary = hex, tertiary = hex)
            with(light(theme)) {
                for (role in listOf(primary, secondary, tertiary)) {
                    assertTrue("$hex 亮色 surface", contrast(role, surface) >= 4.5f)
                    assertTrue("$hex 亮色 surfaceContainer", contrast(role, surfaceContainer) >= 4.5f)
                }
            }
            with(dark(theme)) {
                assertTrue("$hex 暗色主色容器", contrast(onPrimaryContainer, primaryContainer) >= 4.5f)
                assertTrue("$hex 暗色次色容器", contrast(onSecondaryContainer, secondaryContainer) >= 4.5f)
                assertTrue("$hex 暗色第三色容器", contrast(onTertiaryContainer, tertiaryContainer) >= 4.5f)
            }
        }
    }

    @Test
    fun errorFamilyAndScrimCopyTheTemplate() {
        fun fixed(scheme: WakeUpColorScheme) =
            with(scheme) { listOf(error, onError, errorContainer, onErrorContainer, scrim) }
        assertEquals(fixed(LightScheme), fixed(light()))
        assertEquals(fixed(DarkScheme), fixed(dark()))
    }

    @Test
    fun primaryFollowsItsSeedHueAndSurfaceFollowsTheSurfaceTendency() {
        fun red(hue: Float) = hue < 30f || hue > 330f
        val red = light(theme(primary = "#E53935", surfaceHue = 120.0, surfaceChroma = 10.0))
        assertTrue("红种子", red(hueOf(red.primary)))
        assertFalse("表面不继承主色色相", red(hueOf(red.surface)))
        assertTrue("绿种子", hueOf(light(theme(primary = "#43A047")).primary) in 90f..150f)
    }

    private fun hueOf(c: Color): Float {
        val r = c.red; val g = c.green; val b = c.blue
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        val d = max - min
        if (d < 1e-6f) return 0f
        val h = when (max) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        return if (h < 0) h + 360f else h
    }

    private fun Color.luma(): Float = 0.299f * red + 0.587f * green + 0.114f * blue
}
