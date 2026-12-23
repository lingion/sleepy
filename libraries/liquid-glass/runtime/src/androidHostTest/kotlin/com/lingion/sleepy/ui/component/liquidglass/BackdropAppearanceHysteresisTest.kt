package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropAppearanceHysteresisTest {
    private fun candidate(dark: Boolean = true) = BackdropAppearanceHysteresis(
        dark, enterLightLuma = 223.5f / 255f, enterDarkLuma = 153.5f / 255f,
    )

    @Test fun sameGrayRetainsDifferentStatesOnTheRiseAndReturnPaths() {
        val state = candidate()
        val gray = listOf(179, 204, 217, 230, 204, 179, 128, 77, 26)
        val expected = listOf(true, true, true, false, false, false, true, true, true)
        assertEquals(expected, gray.map { state.accept(it / 255f) })
        assertFalse(state.accept(state.enterLightLuma))
        assertTrue(state.accept(state.enterDarkLuma))
    }

    @Test fun invalidSamplesCannotChangeTheRetainedState() {
        val dark = candidate()
        val light = candidate(false)
        listOf(Float.NaN, Float.POSITIVE_INFINITY, -1f, 2f).forEach {
            assertTrue("$it", dark.accept(it))
            assertFalse("$it", light.accept(it))
        }
    }

    @Test fun thresholdsMustBeFiniteOrderedAndNormalized() {
        listOf(0f to 0f, .7f to .6f, -.1f to .8f, .2f to 1.1f, Float.NaN to .8f).forEach { (low, high) ->
            assertThrows("$low..$high", IllegalArgumentException::class.java) {
                BackdropAppearanceHysteresis(true, high, low)
            }
        }
    }
}
