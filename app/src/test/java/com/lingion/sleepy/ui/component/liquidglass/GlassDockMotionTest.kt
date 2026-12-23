package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 底栏玻璃块的时序：输入按实际收到的时刻生效，被打断时位置与速度保持连续。 */
class GlassDockMotionTest {
    private fun frame(ms: Long, previousMs: Long?) = ActiveFrame(ms * 1_000_000L, previousMs?.times(1_000_000L))
    private fun motion() = GlassDockMotion(0f).also { it.distancePerPosition = 69f }
    private fun springs(motion: GlassDockMotion) = listOf(
        motion.position, motion.lift, motion.swell, motion.pull, motion.jelly, motion.glow, motion.glowSpread,
    )

    @Test fun staleFramePreservesOldTargetAndMomentumUntilTheFirstEligiblePressOrigin() {
        val motion = motion()
        val oldPosition = SpringState(0f)
        motion.position.springTo(1f, FlClashSprings.TravelSpring)
        oldPosition.springTo(1f, FlClashSprings.TravelSpring)
        motion.advanceFrame(frame(100, null), 1f)
        val epoch = motion.press(3f, 110_000_000L, sampleUptimeMillis = 80, glowAt = Offset(12f, 24f))

        motion.advanceFrame(frame(108, 100), 1f)
        oldPosition.tickDelta(.008)
        assertNull(motion.appliedPressEpoch)
        assertEquals(1f, motion.position.target, 0f)
        assertEquals(oldPosition.value, motion.position.value, 1e-6f)
        assertEquals(oldPosition.velocity, motion.position.velocity, 1e-6f)
        assertEquals(0f, motion.lift.value, 0f)
        assertEquals(Offset.Zero, motion.glowAt)

        motion.advanceFrame(frame(116, 108), 1f)
        oldPosition.tickDelta(.008)
        assertEquals(epoch, motion.appliedPressEpoch)
        assertEquals(3f, motion.position.target, 0f)
        assertEquals(oldPosition.value, motion.position.value, 1e-6f)
        assertEquals(oldPosition.velocity, motion.position.velocity, 1e-6f)
        assertTrue(motion.position.velocity > 0f)
        assertEquals(0f, motion.lift.value, 0f)
        assertEquals(0f, motion.jelly.value, 0f)
        assertEquals(0f, motion.stretchY, 0f)
        assertEquals(Offset(12f, 24f), motion.glowAt)

        oldPosition.springTo(3f, FlClashSprings.TravelSpring)
        oldPosition.tickDelta(.008)
        motion.advanceFrame(frame(124, 116), 1f)
        assertEquals(oldPosition.value, motion.position.value, 1e-6f)
        assertEquals(oldPosition.velocity, motion.position.velocity, 1e-6f)
        assertTrue(motion.lift.value > 0f)
        assertTrue(motion.jelly.value > 0f)
    }

    @Test fun upThenDownBetweenFramesActivatesANewEpochWithoutDiscardingOldVelocity() {
        val motion = motion()
        val first = motion.press(3f, 100_000_000L, 90)
        motion.advanceFrame(frame(108, null), 1f)
        motion.advanceFrame(frame(116, 108), 1f)
        motion.advanceFrame(frame(124, 116), 1f)
        val expected = SpringState(0f)
        expected.springTo(3f, FlClashSprings.TravelSpring)
        expected.tickDelta(.024)
        motion.release(first, 3f, 130_000_000L, 120)
        val next = motion.press(0f, 131_000_000L, 121)

        motion.advanceFrame(frame(132, 124), 1f)

        assertTrue(next > first)
        assertEquals(next, motion.appliedPressEpoch)
        assertEquals(0f, motion.position.target, 0f)
        assertEquals(expected.value, motion.position.value, 1e-6f)
        assertEquals(expected.velocity, motion.position.velocity, 1e-6f)
        assertTrue(motion.position.velocity > 0f)
        expected.springTo(0f, FlClashSprings.TravelSpring)
        expected.tickDelta(.008)
        motion.advanceFrame(frame(140, 132), 1f)
        assertEquals(expected.value, motion.position.value, 1e-6f)
        assertEquals(expected.velocity, motion.position.velocity, 1e-6f)
    }

    @Test fun cancelOrSemanticSelectionBeforeTheFirstFrameSupersedesThePointer() {
        val cancelled = motion()
        val cancelledEpoch = cancelled.press(3f, 100_000_000L, 90)
        cancelled.cancel(0f, 101_000_000L, 91)
        cancelled.release(cancelledEpoch, 3f, 102_000_000L, 92)
        val selected = motion()
        val selectedEpoch = selected.press(3f, 100_000_000L, 90)
        selected.select(1f, 105_000_000L)
        selected.drag(selectedEpoch, 2f, 10f, 106_000_000L, 96)
        selected.release(selectedEpoch, 2f, 107_000_000L, 97)
        for ((motion, target) in listOf(cancelled to 0f, selected to 1f)) {
            motion.advanceFrame(frame(108, null), 1f)
            assertNull(motion.appliedPressEpoch)
            assertEquals(target, motion.requestedPosition, 0f)
            assertEquals(target, motion.position.target, 0f)
            assertEquals(0f, motion.lift.target, 0f)
            assertFalse(motion.dropping)
        }
    }

    @Test fun durationScaleIsAppliedOnceToEveryTimedMotionAxis() {
        val normal = motion()
        val slowed = motion()
        val normalEpoch = normal.press(3f, 100_000_000L, 90)
        val slowedEpoch = slowed.press(3f, 200_000_000L, 180)
        normal.advanceFrame(frame(108, null), 1f)
        slowed.advanceFrame(frame(216, null), 2f)
        normal.drag(normalEpoch, 1.5f, 4f, 111_000_000L, 101)
        slowed.drag(slowedEpoch, 1.5f, 4f, 222_000_000L, 202)
        normal.advanceFrame(frame(116, 108), 1f)
        slowed.advanceFrame(frame(232, 216), 2f)
        springs(normal).zip(springs(slowed)).forEach { (a, b) ->
            assertEquals(a.value, b.value, 1e-6f)
            assertEquals(a.velocity, b.velocity, 1e-6f)
        }
        assertEquals(normal.stretchY, slowed.stretchY, 1e-6f)
    }

    @Test fun disabledAnimationTracksEachHeldDragTransactionWithoutAnIdleLoop() {
        val motion = motion()
        val epoch = motion.press(0f, 100_000_000L, 90)
        motion.drag(epoch, 1.5f, 6f, 101_000_000L, 91)
        motion.advanceFrame(frame(108, null), 0f)
        assertEquals(1.5f, motion.position.value, 0f)
        assertEquals(6f, motion.pull.value, 0f)
        assertEquals(1f, motion.lift.value, 0f)
        assertFalse(motion.needsFrame(0f))
        motion.drag(epoch, 2f, -4f, 200_000_000L, 190)
        motion.advanceFrame(frame(208, null), 0f)
        assertEquals(2f, motion.position.value, 0f)
        assertEquals(-4f, motion.pull.value, 0f)
        assertFalse(motion.needsFrame(0f))
        motion.release(epoch, 2f, 300_000_000L, 290)
        motion.advanceFrame(frame(308, null), 0f)
        assertEquals(2f, motion.position.value, 0f)
        assertEquals(0f, motion.pull.value, 0f)
        assertEquals(0f, motion.lift.value, 0f)
        assertFalse(motion.needsFrame(0f))
    }

    @Test fun disablingAnimationMidDragSettlesEverySpringOnItsHeldTarget() {
        val motion = motion()
        val epoch = motion.press(2f, 100_000_000L, 90)
        motion.advanceFrame(frame(108, null), 1f)
        motion.drag(epoch, 2f, 12f, 110_000_000L, 100)
        for (ms in 116L..140L step 8) motion.advanceFrame(frame(ms, ms - 8), 1f)
        assertTrue(motion.position.velocity > 0f && motion.jelly.isRunning)
        motion.advanceFrame(frame(148, 140), 0f)
        springs(motion).forEach {
            assertEquals(it.target, it.value, 0f)
            assertEquals(0f, it.velocity, 0f)
        }
        assertEquals(listOf(2f, 1f, 12f), listOf(motion.position.value, motion.lift.value, motion.pull.value))
        assertEquals(0f, motion.jelly.value, 0f)
        assertFalse(motion.needsFrame(0f))
    }

    @Test fun releaseLowersTheLensOnlyNearItsDestination() {
        val motion = motion()
        val epoch = motion.press(0f, 100_000_000L, 90)
        for (ms in 108L..900L step 8) motion.advanceFrame(frame(ms, (ms - 8).takeIf { ms > 108L }), 1f)
        motion.release(epoch, 2f, 901_000_000L, 891)
        motion.advanceFrame(frame(908, 900), 1f)
        motion.advanceFrame(frame(916, 908), 1f)
        assertTrue(motion.dropping)
        assertEquals("still far away", 1f, motion.lift.target, 0f)
        for (ms in 924L..4_000L step 8) motion.advanceFrame(frame(ms, ms - 8), 1f)
        assertEquals(2f, motion.position.value, 0f)
        assertEquals(0f, motion.lift.value, 0f)
        assertFalse(motion.isRunning)
    }
}
