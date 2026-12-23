package com.lingion.sleepy.ui.component.liquidglass

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Receipt-time parent translation; native measurements cover a four-tab 333 x 62pt platter. */
class NativeDockParentMotionTest {
    private fun ms(value: Long) = value * 1_000_000L
    private fun frame(atMs: Long, previousMs: Long? = null) = ActiveFrame(ms(atMs), previousMs?.let(::ms))

    @Test fun negativeFingerDisplacementTranslatesNegativelyAndReleaseReturnsToRest() {
        val motion = NativeDockParentMotion()
        motion.press(1, 306f, ms(0))
        motion.move(1, 167.5f, ms(0))

        motion.advanceFrame(frame(100), 1f)

        assertEquals(-1.424878655475873f, motion.translation.target, 1e-6f)
        assertEquals(-.421485451521314f, motion.translation.value, 1e-6f)
        assertEquals(-6.532549370469026f, motion.translation.velocity, 1e-5f)
        motion.release(1, ms(100))
        motion.advanceFrame(frame(120, 100), 1f)
        assertTrue("release continues the moving state", motion.translation.value < 0f)
        motion.advanceFrame(frame(3_000, 120), 1f)
        assertEquals(0f, motion.translation.value, 0f)
        assertFalse(motion.needsFrame())
    }

    @Test fun futureReceiptCannotApplyOnAnEarlierFrame() {
        val motion = NativeDockParentMotion()
        motion.press(1, 69f, ms(10))
        motion.move(1, 190.5f, ms(50))

        motion.advanceFrame(frame(20), 1f)

        assertEquals(0f, motion.translation.target, 0f)
        assertEquals(0f, motion.translation.value, 0f)
        assertTrue(motion.needsFrame())
        motion.advanceFrame(frame(62, 20), 1f)
        assertEquals(.007731619774142f, motion.translation.value, 1e-6f)
    }

    @Test fun multipleReceiptsWithinOneFrameKeepTheirOrderAndElapsedSegments() {
        val whole = NativeDockParentMotion()
        val split = NativeDockParentMotion()
        listOf(whole, split).forEach {
            it.press(1, 69f, ms(0))
            it.move(1, 190.5f, ms(8))
            it.move(1, 30f, ms(15))
        }

        whole.advanceFrame(frame(30), 1f)
        split.advanceFrame(frame(8), 1f)
        split.advanceFrame(frame(15, 8), 1f)
        split.advanceFrame(frame(30, 15), 1f)

        assertTrue(abs(whole.translation.value) > 1e-4f)
        assertEquals(split.translation.target, whole.translation.target, 0f)
        assertEquals(split.translation.value, whole.translation.value, 1e-6f)
        assertEquals(split.translation.velocity, whole.translation.velocity, 1e-5f)
    }

    @Test fun callersWithoutPhysicalCoordinatesKeepTheLegacyTranslationPath() {
        val motion = NativeDockParentMotion()
        motion.press(1, null, ms(0))
        motion.move(1, null, ms(10))
        motion.move(1, 100f, ms(20))

        motion.advanceFrame(frame(100), 1f)

        assertEquals(0f, motion.translation.value, 0f)
        assertEquals(0f, motion.translation.target, 0f)
        assertFalse(motion.needsFrame())
    }

    @Test fun cancelledEpochRejectsLaterMoveAndRelease() {
        val motion = NativeDockParentMotion()
        motion.press(1, 69f, ms(0))
        motion.cancel(ms(1))
        motion.move(1, 362f, ms(2))
        motion.release(1, ms(3))

        motion.advanceFrame(frame(100), 0f)

        assertEquals(0f, motion.translation.target, 0f)
        assertEquals(0f, motion.translation.value, 0f)
        assertFalse(motion.needsFrame())
    }

    @Test fun repeatedDownPreservesStateAndVelocityAndStartsANewPhysicalAnchor() {
        val motion = NativeDockParentMotion()
        motion.press(1, 69f, ms(0))
        motion.move(1, 190.5f, ms(0))
        motion.advanceFrame(frame(100), 1f)
        val value = motion.translation.value
        val velocity = motion.translation.velocity
        assertTrue(value > 0f && velocity > 0f)
        motion.press(2, 200f, ms(100))

        motion.advanceFrame(frame(100, 100), 1f)

        // Interrupted DOWN continuity is an Android policy, outside the resting native fit.
        assertEquals(value, motion.translation.value, 0f)
        assertEquals(velocity, motion.translation.velocity, 0f)
        assertEquals(0f, motion.translation.target, 0f)
        motion.move(1, 362f, ms(101))
        motion.release(1, ms(102))
        motion.move(2, 180f, ms(103))
        motion.advanceFrame(frame(110, 100), 0f)
        assertEquals(-.205758650610234f, motion.translation.value, 1e-6f)
    }

    @Test fun disabledAnimationsSettleHeldInputsAndReturnTransactionsWithoutAnIdleLoop() {
        val motion = NativeDockParentMotion()
        motion.press(1, 69f, ms(0))
        motion.move(1, 362f, ms(10))
        motion.advanceFrame(frame(20), 0f)
        assertEquals(3.014364231439934f, motion.translation.value, 1e-6f)
        assertEquals(0f, motion.translation.velocity, 0f)
        assertFalse(motion.needsFrame())
        motion.move(1, 20f, ms(30))
        assertTrue(motion.needsFrame())
        motion.advanceFrame(frame(40), 0f)
        assertEquals(-.504108693995074f, motion.translation.value, 1e-6f)
        assertFalse(motion.needsFrame())
        motion.release(1, ms(50))
        motion.advanceFrame(frame(60), 0f)
        assertEquals(0f, motion.translation.value, 0f)
        assertFalse(motion.needsFrame())
        motion.press(2, 306f, ms(70))
        motion.move(2, 167.5f, ms(71))
        motion.cancel(ms(72))
        motion.advanceFrame(frame(80), 0f)
        assertEquals(0f, motion.translation.value, 0f)
        assertFalse(motion.needsFrame())
    }

    @Test fun durationScaleIsAppliedOnceIncludingFirstFrameReceiptElapsedTime() {
        val normal = NativeDockParentMotion()
        val slowed = NativeDockParentMotion()
        normal.press(1, 69f, ms(100))
        slowed.press(1, 69f, ms(200))
        normal.move(1, 190.5f, ms(108))
        slowed.move(1, 190.5f, ms(216))
        normal.advanceFrame(frame(120), 1f)
        slowed.advanceFrame(frame(240), 2f)
        assertEquals(.007731619774142f, normal.translation.value, 1e-6f)
        assertEquals(normal.translation.value, slowed.translation.value, 1e-6f)
        assertEquals(normal.translation.velocity, slowed.translation.velocity, 1e-5f)
        normal.move(1, 167.5f, ms(125))
        slowed.move(1, 167.5f, ms(250))
        normal.advanceFrame(frame(140, 120), 1f)
        slowed.advanceFrame(frame(280, 240), 2f)
        assertEquals(normal.translation.value, slowed.translation.value, 1e-6f)
        assertEquals(normal.translation.velocity, slowed.translation.velocity, 1e-5f)
    }
}
