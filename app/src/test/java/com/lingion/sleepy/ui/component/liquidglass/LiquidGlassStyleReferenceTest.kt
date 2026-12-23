package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import material.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 材质参数的缩放、插值与降级：几何支撑宽度保持不变，只有强度随抬升淡入淡出。 */
class LiquidGlassStyleReferenceTest {
    private val plain = LiquidGlassStyle(Color.White, refraction = 7.8, dispersion = 5.0, rimBlur = 1.5)
    private val dispersion = LiquidGlassDispersionProfile(6.5)
    private val shoulder = LiquidGlassRefractionShoulder(7.5)
    private val band = LiquidGlassFrostBand(1.5, 7.0, .5, 1.1)
    private val profiled = plain.copy(dispersionProfile = dispersion, refractionShoulder = shoulder, frostBand = band)

    @Test fun scalingFadesStrengthButKeepsEverySupportWidth() {
        for (amount in listOf(-1.0, 0.0, .5, 1.0, 2.0)) {
            val t = amount.coerceIn(0.0, 1.0)
            val actual = profiled.scale(amount)
            assertEquals(dispersion, actual.dispersionProfile)
            assertEquals(shoulder, actual.refractionShoulder)
            assertEquals(band.copy(blurDp = 1.1 * t), actual.frostBand)
            assertEquals(7.8 * t, actual.refraction, 0.0)
            assertEquals(5.0 * t, actual.dispersion, 0.0)
            assertEquals(1.5 * t, actual.rimBlur, 0.0)
        }
    }

    @Test fun enteringAndLeavingAnOptionalProfileBlendsWithoutCollapsingItsSupport() {
        for (t in listOf(0.0, 1e-6, .25, .5, 1.0)) {
            for ((style, blend) in listOf(
                LiquidGlassStyle.lerp(plain, profiled, t) to t,
                LiquidGlassStyle.lerp(profiled, plain, t) to 1.0 - t,
            )) {
                assertEquals(dispersion.copy(blend = blend), style.dispersionProfile)
                assertEquals(shoulder.copy(blend = blend), style.refractionShoulder)
                assertEquals(band.copy(blend = blend), style.frostBand)
            }
        }
        assertNull(LiquidGlassStyle.lerp(plain, plain, .5).refractionShoulder)
    }

    @Test fun twoExplicitProfilesInterpolateTheirWidths() {
        val other = profiled.copy(
            dispersionProfile = LiquidGlassDispersionProfile(8.5),
            refractionShoulder = LiquidGlassRefractionShoulder(9.5, .5),
            frostBand = band.copy(endDp = 9.0),
            refractionLimit = 2.0,
        )
        val middle = LiquidGlassStyle.lerp(profiled, other, .5)
        assertEquals(LiquidGlassDispersionProfile(7.5), middle.dispersionProfile)
        assertEquals(LiquidGlassRefractionShoulder(8.5, .75), middle.refractionShoulder)
        assertEquals(band.copy(endDp = 8.0), middle.frostBand)
        assertEquals(1.5, middle.refractionLimit, 0.0)
        assertEquals(plain.refraction, middle.refraction, 0.0)
    }

    @Test fun standardQualityReplacesHazeWithOneBlurAndDropsDispersion() {
        val hazed = plain.copy(blur = 2.0, haze = .5, hazeBlur = 12.0)
        assertEquals(hazed.copy(blur = 12.0, haze = 0.0, hazeBlur = 0.0, dispersion = 0.0), LiquidGlassStyle.standard(hazed))
        val clear = plain.copy(dispersion = 0.0)
        assertEquals(clear, LiquidGlassStyle.standard(clear))
    }

    @Test fun neutralPresentationsDoNotBorrowTheThemeSurfaceOrSelectedColor() {
        for (dark in listOf(false, true)) {
            val colors = if (dark) darkColorScheme() else lightColorScheme()
            val changed = colors.copy(primary = Color.Red, surfaceBright = Color.Green, surfaceContainerHighest = Color.Blue)
            assertEquals(LiquidGlassStyle.menu(colors, dark), LiquidGlassStyle.menu(changed, dark))
            assertEquals(LiquidGlassStyle.alert(colors, dark), LiquidGlassStyle.alert(changed, dark))
            assertEquals(Color.Red.copy(alpha = .82f), LiquidGlassStyle.tinted(changed, changed.primary, dark).tint)
        }
    }

    @Test fun toneShiftMovesLightnessKeepsHueAndClampsAtBlackAndWhite() {
        val original = Color(0xFF336699)
        val before = Hct.fromInt(original.toArgb())
        val after = Hct.fromInt(original.shiftTone(7.0).toArgb())
        assertEquals(before.tone + 7.0, after.tone, .5)
        assertEquals(before.hue, after.hue, 1.0)
        assertEquals(Color.Black, original.shiftTone(-200.0))
        assertEquals(Color.White, original.shiftTone(200.0))
    }
}
