package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibratedRegularGlassTest {
    @Test
    fun calibratedRegularUsesModernOpticalParametersInLightAndDark() {
        val light = LiquidGlassStyle.calibratedRegular(lightColorScheme(), dark = false)
        val dark = LiquidGlassStyle.calibratedRegular(darkColorScheme(), dark = true)
        assertEquals(5.0, light.blur, 0.0)
        assertEquals(5.0, dark.blur, 0.0)
        assertTrue(light.saturation < 1.5)
        assertTrue(dark.saturation < 1.5)
        assertTrue(light.tint.alpha < 0.3f)
        assertTrue(dark.tint.alpha < 0.35f)
        assertEquals(0.25, light.lateralRefractionGain, 0.0)
        assertEquals(0.25, dark.lateralRefractionGain, 0.0)
    }

    @Test
    fun regularRimEnablesAnalyticStrokeAndDirectionalShine() {
        val lightRim = LiquidGlassRim.regular(dark = false)
        val darkRim = LiquidGlassRim.regular(dark = true)
        listOf(lightRim, darkRim).forEach { rim ->
            assertTrue(rim.analyticStroke)
            assertTrue(rim.screenMinimumShine)
            assertTrue(rim.shine > 0.0)
            assertTrue(rim.minimumShine > 0.0)
        }
    }
}
