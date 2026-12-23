package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassInputBlurTest {
    private fun assertRejected(label: String, call: () -> Unit) {
        assertThrows(label, IllegalArgumentException::class.java) { call() }
    }

    @Test fun androidRadiusAndSigmaConvertBothWaysAndRejectUnrepresentableValues() {
        assertEquals(5.1188f, androidBlurRadiusToSigma(8f), .000001f)
        assertEquals(9.7376f, androidBlurRadiusToSigma(16f), .000001f)
        for (radius in listOf(0f, .75f, 8f, 48f)) {
            assertEquals(radius, androidBlurSigmaToRadius(androidBlurRadiusToSigma(radius)), .00001f)
        }
        val invalid = listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        invalid.forEach { assertRejected("radius=$it") { androidBlurRadiusToSigma(it) } }
        (invalid + listOf(.1f, .5f, Float.MAX_VALUE)).forEach {
            assertRejected("sigma=$it") { androidBlurSigmaToRadius(it) }
        }
    }

    @Test fun onlyTheMissingVarianceIsAdded() {
        assertEquals(8f, liquidGlassInputBlur(0f, 8f).additionalBlurPx, 0f)
        val sampled = androidBlurRadiusToSigma(4f)
        val target = androidBlurRadiusToSigma(8f)
        val blur = liquidGlassInputBlur(sampled, target)
        val added = androidBlurRadiusToSigma(androidBlurSigmaToRadius(blur.additionalBlurPx))
        assertEquals(target * target, sampled * sampled + added * added, .00001f)
        assertEquals(target, blur.heldBlurPx, 0f)
    }

    @Test fun existingOrUnrepresentableBlurAddsNoPassAndReportsTheRealSigma() {
        for ((sampled, target, held) in listOf(
            Triple(16f, 0f, 16f), Triple(16f, 8f, 16f), Triple(8f, 8f, 8f),
            Triple(0f, 0f, 0f), Triple(0f, .5f, 0f), Triple(8f, 8.01f, 8f),
        )) {
            val blur = liquidGlassInputBlur(sampled, target)
            assertEquals("$sampled to $target", 0f, blur.additionalBlurPx, 0f)
            assertEquals("$sampled to $target", held, blur.heldBlurPx, 0f)
            assertEquals("$sampled to $target", 0f, blur.capturePaddingPx(), 0f)
        }
    }

    @Test fun sourcePaddingCoversInputAndFollowingHazeKernels() {
        val blur = liquidGlassInputBlur(sampledBlurPx = 4f, inputBlurPx = 8f)
        val support = 3f * (blur.additionalBlurPx + 5f)
        val padding = blur.capturePaddingPx(followingBlurPx = 5f)
        assertTrue(padding >= support && padding < support + 1f)
    }

    @Test fun invalidOrOverflowingInputsNeverReachTheGpuGraph() {
        for (invalid in listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertRejected("sampled=$invalid") { liquidGlassInputBlur(invalid, 8f) }
            assertRejected("target=$invalid") { liquidGlassInputBlur(0f, invalid) }
        }
        val huge = liquidGlassInputBlur(Float.MAX_VALUE / 2f, Float.MAX_VALUE)
        assertTrue(huge.additionalBlurPx.isFinite())
        assertRejected("padding overflow") { huge.capturePaddingPx() }
    }
}
