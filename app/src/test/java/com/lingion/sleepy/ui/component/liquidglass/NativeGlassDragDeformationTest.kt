package com.lingion.sleepy.ui.component.liquidglass

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 玻璃块随速度形变的物理状态：连续、有界、最终归零，从右到左时方向随实际位移翻转。 */
class NativeGlassDragDeformationTest {
    @Test fun physicalStateSurvivesDirectionChangesAndSettlesAfterReset() {
        val motion = NativeGlassDragDeformation()
        repeat(20) { motion.advance(1.0 / 120, it * 8f) }
        val before = motion.x
        motion.advance(0.0, -160f)
        assertEquals("changing input never teleports the lens deformation", before, motion.x, 0f)
        repeat(600) { motion.advance(1.0 / 120, -160f) }
        assertFalse(motion.isRunning)
        assertEquals(0f, motion.x, 0f)
        motion.reset(42f)
        assertEquals(0f, motion.y, 0f)
        assertFalse(motion.isRunning)
    }

    @Test fun rightToLeftLogicalSelectionUsesTheActualLeftwardPhysicalDirection() {
        val right = GlassControlMotion(0f, GlassControlMotionSpec.NativeSegmented, travelDistanceDp = 112f)
        val left = GlassControlMotion(0f, GlassControlMotionSpec.NativeSegmented, travelDistanceDp = -112f)
        right.update(0f, pressed = true, dragging = false)
        left.update(0f, pressed = true, dragging = false)
        repeat(60) { right.tick(1.0 / 120); left.tick(1.0 / 120) }
        repeat(30) { frame ->
            val target = (frame + 1) / 15f
            right.update(target, pressed = true, dragging = true)
            left.update(target, pressed = true, dragging = true)
            right.tick(1.0 / 120)
            left.tick(1.0 / 120)
        }
        var greatest = 0f
        repeat(60) {
            right.tick(1.0 / 120)
            left.tick(1.0 / 120)
            if (right.stretch > greatest) {
                greatest = right.stretch
                assertTrue("the same logical target moves in the opposite physical direction in RTL", left.stretch < 0f)
                assertTrue("a leftward lens compresses horizontally and grows vertically", left.stretchY > 0f)
            }
        }
        assertTrue("exercise a visible stopping deformation", greatest > .10f)
    }

    @Test fun logicalRtlMovementUsesOppositePhysicalDeformationAndKeepsTheVerticalSign() {
        val right = NativeGlassDragDeformation(NativeGlassDragDeformation.Spec.Slider)
        val left = NativeGlassDragDeformation(NativeGlassDragDeformation.Spec.Slider)
        var visible = false
        repeat(180) { frame ->
            val input = if (frame < 24) frame * 4f else 92f
            right.advance(1.0 / 120, input)
            left.advance(1.0 / 120, -input)
            if (abs(right.x) > .025f) {
                visible = true
                assertTrue("physical X sign reverses", right.x * left.x < 0)
                assertTrue("vertical sign opposes physical X", left.x * left.y < 0 && right.x * right.y < 0)
            }
        }
        assertTrue(visible)
    }

    @Test fun extremeFullTravelStepsStayBoundedAndResetWithoutStaleVelocity() {
        val motion = NativeGlassDragDeformation(NativeGlassDragDeformation.Spec.Slider)
        var greatest = 0f
        repeat(1200) { frame ->
            // 静止后整段甩出再停住,随后每两帧往返一次。
            val input = when {
                frame < 27 || frame in 45..<600 -> 0f
                frame < 45 -> 298f
                else -> if (frame % 4 < 2) 298f else 0f
            }
            motion.advance(1.0 / 60, input)
            assertTrue(motion.x.isFinite() && motion.y.isFinite() && motion.velocity.isFinite())
            greatest = maxOf(greatest, abs(motion.x), abs(motion.y))
        }
        assertTrue("bounded but visibly clamped: $greatest", greatest in .2199f.. .2213f)
        motion.reset(42f)
        assertTrue(listOf(motion.x, motion.y, motion.velocity).all { it == 0f })
        motion.advance(1.1, 42f)
        assertFalse("a long frame gap restarts from rest", motion.isRunning)
    }

    @Test fun modeHandoffsKeepBothAxesAndTheirVelocitiesContinuous() {
        val dock = NativeDockDeformation()
        repeat(16) { dock.advance(1.0 / 120, 207f, dragging = false, lift = 1f) }
        val directX = dock.x
        val directVelocity = dock.velocity
        val directY = dock.verticalDeformation(dock.x)
        val directYVelocity = dock.verticalVelocity
        assertTrue("The handoff exercises visible deformation", abs(directY) > .03f)
        dock.advance(0.0, 207f, dragging = true, lift = 1f)
        assertEquals(directX, dock.x, 1e-6f)
        assertEquals(directVelocity, dock.velocity, 1e-6f)
        assertEquals("Direct to drag Y", directY, dock.verticalDeformation(dock.x), 1e-6f)
        assertEquals("Direct to drag Y velocity", directYVelocity, dock.verticalVelocity, 1e-5f)
        repeat(10) { dock.advance(1.0 / 120, 207f - it * 8f, dragging = true, lift = 1f) }
        val draggedX = dock.x
        val draggedVelocity = dock.velocity
        val draggedY = dock.verticalDeformation(dock.x)
        val draggedYVelocity = dock.verticalVelocity
        dock.beginDirect()
        assertEquals(draggedX, dock.x, 1e-6f)
        assertEquals(draggedVelocity, dock.velocity, 1e-6f)
        assertEquals("Drag to direct Y", draggedY, dock.verticalDeformation(dock.x), 1e-6f)
        assertEquals("Drag to direct Y velocity", draggedYVelocity, dock.verticalVelocity, 1e-5f)
        repeat(1_200) { dock.advance(1.0 / 120, 0f, dragging = false, lift = 0f) }
        assertFalse("The handoff residual settles with the physical state", dock.isRunning)
        assertEquals(0f, dock.verticalDeformation(dock.x), 0f)
        assertEquals(0f, dock.verticalVelocity, 0f)
    }

    @Test fun rapidReversalDoesNotEraseMomentumAndSettlesAfterTheLastCommand() {
        val dock = NativeDockDeformation()
        repeat(8) { dock.advance(1.0 / 120, 207f, dragging = false, lift = 1f) }
        val x = dock.x
        val velocity = dock.velocity
        assertTrue(abs(velocity) > .001f)
        dock.beginDirect()
        dock.advance(0.0, 0f, dragging = false, lift = 1f)
        assertEquals(x, dock.x, 0f)
        assertEquals(velocity, dock.velocity, 0f)
        repeat(6) { tap ->
            dock.beginDirect()
            repeat(13) { dock.advance(1.0 / 120, if (tap % 2 == 0) 0f else 207f, dragging = false, lift = 1f) }
        }
        repeat(1_200) { dock.advance(1.0 / 120, 0f, dragging = false, lift = 0f) }
        assertFalse(dock.isRunning)
        assertEquals(0f, dock.x, 0f)
        assertEquals(0f, dock.velocity, 0f)
    }
}
