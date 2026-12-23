package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.*
import org.junit.Test

/** 开关、分段与滑块共用的玻璃块运动，以及按接收时刻驱动它的手势事务。 */
class GlassControlMotionTest {
    private fun frame(ms: Long, previousMs: Long?) = ActiveFrame(ms * 1_000_000L, previousMs?.times(1_000_000L))
    private fun driver(spec: GlassControlMotionSpec = GlassControlMotionSpec.Native, initial: Float = 0f) =
        TimedGlassControlMotion(initial, spec, travelDistanceDp = 298f)
    private fun advance(motion: GlassControlMotion, milliseconds: Int) {
        repeat(milliseconds / 8) { motion.tick(.008) }
    }

    @Test fun aTapCoalescedIntoOneFrameStillMakesAFullPulseAndSettles() {
        for ((spec, peakLift) in listOf(GlassControlMotionSpec.Native to .9f, GlassControlMotionSpec.NativeSegmented to .975f)) {
            val motion = GlassControlMotion(0f, spec)
            motion.update(0f, pressed = true, dragging = false)
            motion.update(1f, pressed = false, dragging = false, activation = 1)
            assertEquals(0f, motion.elevation.value, 0f)
            assertEquals(0f, motion.position.value, 0f)
            var peak = 0f
            repeat(220) {
                motion.tick(.008)
                peak = maxOf(peak, motion.geometryLift)
            }
            assertTrue("$spec peak $peak", peak >= peakLift)
            assertEquals(1f, motion.position.value, .001f)
            assertEquals(0f, motion.lift, .001f)
            assertFalse(motion.isRunning)
        }
    }

    @Test fun reversingADragOrPressingAgainKeepsPositionAndVelocityContinuous() {
        val motion = GlassControlMotion(0f)
        motion.update(1f, pressed = true, dragging = true)
        advance(motion, 64)
        val travel = motion.position.value to motion.position.velocity
        assertTrue(travel.second > 0f)
        motion.update(0f, pressed = true, dragging = true)
        assertEquals(travel, motion.position.value to motion.position.velocity)
        advance(motion, 640)
        motion.update(1f, pressed = false, dragging = false, activation = 1)
        advance(motion, 80)
        val height = motion.elevation.value to motion.elevation.velocity
        motion.update(0f, pressed = true, dragging = false, activation = 1)
        assertEquals(height, motion.elevation.value to motion.elevation.velocity)
        advance(motion, 640)
        motion.update(0f, pressed = false, dragging = false, activation = 1)
        advance(motion, 1200)
        assertEquals(0f, motion.lift, 0f)
    }

    @Test fun movementStretchesAndBrakingSquashesBeforeReturningToRest() {
        val motion = GlassControlMotion(0f, travelDistanceDp = 112f)
        motion.update(0f, pressed = true, dragging = false)
        advance(motion, 640)
        var maximum = 0f
        repeat(20) { frame ->
            motion.update((frame + 1) / 20f, pressed = true, dragging = true)
            motion.tick(.016)
            maximum = maxOf(maximum, motion.stretch)
        }
        assertTrue("moving lens must stretch with speed", maximum > .05f)
        motion.update(1f, pressed = true, dragging = false)
        var minimum = 0f
        repeat(100) { motion.tick(.016); minimum = minOf(minimum, motion.stretch) }
        assertTrue("braking must visibly squash and rebound", minimum < -.005f)
        assertEquals(0f, motion.stretch, .004f)
    }

    @Test fun reducedMotionSettlesWithoutLeavingAnActiveFrameLoop() {
        val motion = GlassControlMotion(0f)
        motion.update(1f, pressed = false, dragging = false, activation = 1)
        advance(motion, 32)
        motion.finish()
        assertEquals(1f, motion.position.value, 0f)
        assertEquals(0f, motion.lift, 0f)
        assertFalse(motion.isRunning)
    }

    @Test fun rapidUpDownBetweenFramesKeepsOldMomentumAndAppliesTheLatestEpochAtOneOrigin() {
        val driver = driver()
        driver.select(1f, 100_000_000L)
        driver.advanceFrame(frame(108, null), 1f)
        driver.advanceFrame(frame(116, 108), 1f)
        val first = driver.begin(true, true, 121_000_000L, 111)!!
        driver.release(first, 0f, true, 122_000_000L, 112)
        val next = driver.begin(true, true, 123_000_000L, 113)!!
        val expected = SpringState(0f)
        expected.springTo(1f, FlClashSprings.TravelSpring)
        expected.tickDelta(.016)

        driver.advanceFrame(frame(124, 116), 1f)

        assertEquals(next, driver.appliedPressEpoch)
        assertEquals(0f, driver.motion.position.target, 0f)
        assertEquals(expected.value, driver.motion.position.value, 1e-6f)
        assertEquals(expected.velocity, driver.motion.position.velocity, 1e-6f)
        assertTrue(driver.motion.position.velocity > 0f)
    }

    @Test fun aMatchingControlledEchoDoesNotCancelTheNextGestureBeforeItsLensArrives() {
        val driver = driver()
        val first = driver.begin(true, true, 100_000_000L, 90)!!
        driver.release(first, 1f, true, 101_000_000L, 91)
        val next = driver.begin(true, true, 102_000_000L, 92)!!
        driver.synchronize(1f, true, 103_000_000L)
        assertTrue(driver.isCurrent(next))
        driver.move(next, 0f, true, 104_000_000L, 94)
        assertTrue(driver.release(next, 0f, true, 105_000_000L, 95))
        driver.advanceFrame(frame(108, null), 0f)
        assertEquals(0f, driver.motion.position.value, 0f)
        assertEquals(0f, driver.motion.lift, 0f)
    }

    @Test fun aRejectedRequestRollsBackButAnOlderCompositionCannotRejectANewerOne() {
        val tapped = driver()
        val tapRevision = tapped.requestRevision
        tapped.select(1f, 100_000_000L)
        tapped.synchronize(0f, true, 101_000_000L, observedRevision = tapRevision)
        assertEquals(1f, tapped.requestedPosition, 0f)
        tapped.synchronize(0f, true, 102_000_000L)

        val dragged = driver(GlassControlMotionSpec.NativeSlider)
        val epoch = dragged.begin(true, true, 100_000_000L, 90)!!
        val dragRevision = dragged.requestRevision
        dragged.moveContinuously(epoch, .7f, 101_000_000L, 91)
        dragged.synchronize(0f, true, 102_000_000L, observedRevision = dragRevision)
        assertTrue(dragged.isCurrent(epoch))
        dragged.synchronize(0f, true, 103_000_000L)
        assertFalse(dragged.isCurrent(epoch))
        assertFalse(dragged.moveContinuously(epoch, .8f, 104_000_000L, 94))
        assertFalse(dragged.release(epoch, .8f, true, 105_000_000L, 95))

        for (driver in listOf(tapped, dragged)) {
            driver.advanceFrame(frame(108, null), 0f)
            assertEquals(0f, driver.requestedPosition, 0f)
            assertEquals(0f, driver.motion.position.value, 0f)
            assertEquals(0f, driver.motion.lift, 0f)
        }
    }

    @Test fun semanticSelectionSupersedesAHeldPointerAndPulsesOnlyWhenItMoves() {
        for (target in listOf(2f, 0f)) {
            val driver = driver(GlassControlMotionSpec.NativeSegmented)
            val epoch = driver.begin(true, false, 100_000_000L, 90)!!
            assertEquals(target != 0f, driver.select(target, 104_000_000L))
            assertFalse(driver.isCurrent(epoch))
            driver.move(epoch, 1f, true, 105_000_000L, 95)
            assertFalse(driver.release(epoch, 1f, true, 106_000_000L, 96))
            driver.advanceFrame(frame(108, null), 1f)
            assertNull(driver.appliedPressEpoch)
            assertEquals(target, driver.requestedPosition, 0f)
            assertEquals(target, driver.motion.position.target, 0f)
            driver.advanceFrame(frame(116, 108), 1f)
            assertEquals("target $target", target != 0f, driver.motion.lift > 0f)
            assertEquals("target $target", target != 0f, driver.needsFrame())
        }
    }

    @Test fun disablingRejectsNewAndStaleInputAndImmediatelySettlesTheEligibleDisabledTransaction() {
        val driver = driver()
        val epoch = driver.begin(true, true, 100_000_000L, 90)!!
        driver.move(epoch, .7f, true, 101_000_000L, 91)
        driver.synchronize(0f, false, 102_000_000L)
        assertNull(driver.begin(true, true, 103_000_000L, 93))
        assertFalse(driver.release(epoch, 1f, true, 104_000_000L, 94))
        assertFalse(driver.select(1f, 105_000_000L))
        driver.advanceFrame(frame(108, null), 1f)
        assertEquals(0f, driver.motion.position.value, 0f)
        assertEquals(0f, driver.motion.lift, 0f)
        assertFalse(driver.needsFrame())
    }

    @Test fun cancelBeforeTheFirstFrameDoesNotGenerateAReleasedTapPulse() {
        val driver = driver()
        val epoch = driver.begin(true, true, 100_000_000L, 90)!!
        driver.cancel(epoch, 101_000_000L, 91)
        driver.advanceFrame(frame(108, null), 1f)
        driver.advanceFrame(frame(116, 108), 1f)
        assertEquals(0f, driver.motion.lift, 0f)
        assertEquals(0f, driver.motion.position.value, 0f)
        assertFalse(driver.needsFrame())
    }

    @Test fun cancelAfterAMoveRestoresADiscreteSeatButKeepsTheSliderValueAlreadyPublished() {
        for ((continuous, kept) in listOf(false to 0f, true to .7f)) {
            val driver = driver(GlassControlMotionSpec.NativeSlider)
            val epoch = driver.begin(true, true, 100_000_000L, 90)!!
            if (continuous) driver.moveContinuously(epoch, .7f, 101_000_000L, 91)
            else driver.move(epoch, .7f, true, 101_000_000L, 91)
            driver.cancel(epoch, 102_000_000L, 92)
            assertFalse("continuous=$continuous", driver.release(epoch, 1f, true, 103_000_000L, 93))
            driver.advanceFrame(frame(108, null), 1f)
            assertEquals("continuous=$continuous", kept, driver.requestedPosition, 0f)
            assertEquals("continuous=$continuous", kept, driver.motion.position.target, 0f)
            assertEquals("continuous=$continuous", 0f, driver.motion.elevation.target, 0f)
        }
    }

    @Test fun animatorDurationScaleIsAppliedOnceToPositionLiftAndDeformation() {
        val (normal, slow) = listOf(1L, 2L).map { scale ->
            driver().also {
                val epoch = it.begin(true, true, scale * 100_000_000L, 90)!!
                it.advanceFrame(frame(scale * 108, null), scale.toFloat())
                it.move(epoch, .8f, true, scale * 111_000_000L, 101)
                it.advanceFrame(frame(scale * 116, scale * 108), scale.toFloat())
            }.motion
        }
        assertTrue(normal.position.velocity > 0f)
        for ((name, spring) in listOf<Pair<String, (GlassControlMotion) -> SpringState>>(
            "position" to { it.position }, "lift" to { it.elevation }, "deformation" to { it.jelly },
        )) {
            assertEquals(name, spring(normal).value, spring(slow).value, 1e-6f)
            assertEquals(name, spring(normal).velocity, spring(slow).velocity, 1e-6f)
        }
    }

    @Test fun cancellingAnUnselectedSeatDoesNotTruncateThePreviousValidSelectionPulse() {
        val actual = driver(GlassControlMotionSpec.NativeSegmented)
        val uninterrupted = driver(GlassControlMotionSpec.NativeSegmented)
        for (candidate in listOf(actual, uninterrupted)) {
            candidate.select(1f, 100_000_000L)
            candidate.advanceFrame(frame(108, null), 1f)
            candidate.advanceFrame(frame(116, 108), 1f)
        }
        val epoch = actual.begin(false, false, 120_000_000L, 110)!!
        actual.advanceFrame(frame(124, 116), 1f)
        uninterrupted.advanceFrame(frame(124, 116), 1f)
        actual.cancel(epoch, 128_000_000L, 118)
        actual.advanceFrame(frame(132, 124), 1f)
        uninterrupted.advanceFrame(frame(132, 124), 1f)

        assertNull(actual.appliedPressEpoch)
        assertEquals(1f, actual.motion.elevation.target, 0f)
        assertEquals(uninterrupted.motion.position.value, actual.motion.position.value, 1e-6f)
        assertEquals(uninterrupted.motion.elevation.value, actual.motion.elevation.value, 1e-6f)
        assertEquals(uninterrupted.motion.elevation.velocity, actual.motion.elevation.velocity, 1e-6f)
    }

    @Test fun endpointOverdriveStaysVisualThroughEchoesAndRetractsOnRelease() {
        val overdrive = 1f + 4.35f / 298f
        val driver = driver(GlassControlMotionSpec.NativeSlider, initial = .75f)
        val epoch = driver.begin(true, true, 100_000_000L, 90)!!
        assertTrue(driver.moveContinuously(epoch, 1f, 110_000_000L, 100, visualTarget = overdrive))
        driver.synchronize(1f, true, 111_000_000L)
        driver.advanceFrame(frame(116, null), 0f)
        assertEquals(1f, driver.motion.lift, 0f)
        assertFalse("a still finger must not keep an idle frame loop", driver.needsFrame())
        val revision = driver.requestRevision
        driver.moveContinuously(epoch, 1f, 120_000_000L, 110, visualTarget = overdrive + .005f)
        driver.synchronize(1f, true, 121_000_000L)
        driver.advanceFrame(frame(124, 116), 0f)
        assertEquals("further pull publishes no new business value", revision, driver.requestRevision)
        assertTrue(driver.isCurrent(epoch))
        assertEquals(1f, driver.requestedPosition, 0f)
        assertEquals(overdrive + .005f, driver.motion.position.value, 0f)

        assertTrue(driver.release(epoch, driver.requestedPosition, true, 130_000_000L, 120))
        driver.advanceFrame(frame(132, 124), 1f)
        assertNull(driver.appliedPressEpoch)
        assertEquals(1f, driver.motion.position.target, 0f)
        assertEquals(0f, driver.motion.elevation.target, 0f)
        assertFalse(driver.release(epoch, 1f, true, 133_000_000L, 123))
    }

    @Test fun visualOverdriveDoesNotEnterTheFrozenBusinessDeformationForcing() {
        val overdriven = driver(GlassControlMotionSpec.NativeSlider, initial = .75f)
        val ordinary = driver(GlassControlMotionSpec.NativeSlider, initial = .75f)
        val a = overdriven.begin(true, true, 100_000_000L, 90)!!
        val b = ordinary.begin(true, true, 100_000_000L, 90)!!
        overdriven.advanceFrame(frame(108, null), 1f)
        ordinary.advanceFrame(frame(108, null), 1f)
        overdriven.moveContinuously(a, 1f, 110_000_000L, 100, visualTarget = 1.0146f)
        ordinary.moveContinuously(b, 1f, 110_000_000L, 100)
        for (ms in 116L..1516L step 8) {
            val previous = if (ms == 116L) 108L else ms - 8
            overdriven.advanceFrame(frame(ms, previous), 1f)
            ordinary.advanceFrame(frame(ms, previous), 1f)
            assertEquals(ordinary.motion.stretch, overdriven.motion.stretch, 0f)
            assertEquals(ordinary.motion.stretchY, overdriven.motion.stretchY, 0f)
        }
        assertTrue(overdriven.motion.position.value > 1f)
        assertEquals(1f, overdriven.requestedPosition, 0f)
    }
}
