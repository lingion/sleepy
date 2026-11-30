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
        assertEquals(2.5, light.blur, 0.0)
        assertEquals(2.5, dark.blur, 0.0)
        assertTrue(light.tint.alpha < 0.35f)
        assertTrue(dark.tint.alpha < 0.4f)
        assertEquals(0.34, light.rim, 0.0)
        assertEquals(0.34, dark.rim, 0.0)
        assertEquals(0.45, light.rimAdded, 0.0)
        assertEquals(0.45, dark.rimAdded, 0.0)
        assertEquals(0.75, light.hairlineSideOrHairline, 0.0)
        assertEquals(0.75, dark.hairlineSideOrHairline, 0.0)
        assertEquals(1.25, light.refractionLimit, 0.0)
        assertEquals(1.25, dark.refractionLimit, 0.0)
    }
}
