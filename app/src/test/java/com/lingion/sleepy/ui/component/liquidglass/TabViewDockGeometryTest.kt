package com.lingion.sleepy.ui.component.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 底栏玻璃块的排布几何，以及它依赖的弹簧与越界阻尼。 */
class TabViewDockGeometryTest {
    @Test
    fun responsiveAndroidPolicyKeepsEvenCentersAndBothEdgeInsets() {
        for (count in 1..5) {
            for (callerWidth in listOf(240f, 280f, 320f, 351f, 375f, 430f, 600f)) {
                val barWidth = minOf(callerWidth - 42f, 86f * count + 16f)
                val span = barWidth - 8f
                val layout = tabViewDockLayout(span, count)
                assertTrue("positive input pitch at $callerWidth/$count", layout.pitch > 0f)
                assertTrue("lens fits content at $callerWidth/$count", layout.lens in 0f..span)
                assertEquals("weighted row matches lens centers at $callerWidth/$count",
                    span - 2f * layout.inset, count * layout.pitch, .0001f)
                assertEquals("leading inset at $callerWidth/$count", 4f, lensLeft(layout, 0), .0001f)
                assertEquals("trailing inset at $callerWidth/$count", barWidth - 4f,
                    lensLeft(layout, count - 1) + layout.lens, .0001f)
                for (index in 0 until count - 1) {
                    assertEquals("equal centers at $callerWidth/$count", layout.pitch,
                        lensLeft(layout, index + 1) - lensLeft(layout, index), .0001f)
                }
            }
        }
    }

    @Test
    fun fourTabLensUsesAvailableSpaceWithoutBecomingAGlobalWidthChange() {
        val compact = tabViewDockLayout(301f, 4)
        val measured = tabViewDockLayout(325f, 4)
        val intrinsic = tabViewDockLayout(352f, 4)
        assertEquals(88.25f, compact.lens, .0001f)
        assertTrue(compact.pitch < measured.pitch)
        assertTrue(measured.pitch < intrinsic.pitch)
        assertEquals(94f, intrinsic.lens, .0001f)
        for (count in listOf(1, 2, 3, 5)) {
            assertEquals(FlClashDockPhysics.dockLayout(266f, count), tabViewDockLayout(266f, count))
        }
    }

    @Test
    fun lensRectGeometryScalesWithStretchAndLift() {
        val base = FlClashDockPhysics.lensRect(
            position = 1f,
            stretch = 0f,
            pitch = 88f,
            width = 96f,
            height = 62f,
            lift = 0f,
        )
        // center = (1 + 0.5) * 88 = 132
        // left = 132 - 48 = 84, right = 132 + 48 = 180
        assertEquals(84f, base.left, 1e-4f)
        assertEquals(180f, base.right, 1e-4f)
        assertEquals(0f, base.top, 1e-4f)
        assertEquals(62f, base.bottom, 1e-4f)

        // Lift = 1: growth = 8 * 2 = 16 -> width = 112, height = 78
        val lifted = FlClashDockPhysics.lensRect(
            position = 1f,
            stretch = 0f,
            pitch = 88f,
            width = 96f,
            height = 62f,
            lift = 1f,
        )
        assertEquals(112f, lifted.width, 1e-4f)
        assertEquals(78f, lifted.height, 1e-4f)
    }

    @Test
    fun rubberBandSymmetryAndBounding() {
        assertEquals(0f, FlClashDockPhysics.rubberBand(0f, 20f), 1e-6f)
        val positive = FlClashDockPhysics.rubberBand(50f, 20f)
        val negative = FlClashDockPhysics.rubberBand(-50f, 20f)
        assertEquals(positive, -negative, 1e-6f)
        assertTrue("Must be less than limit", positive < 20f)
        assertTrue("Must be positive for positive overshoot", positive > 0f)
    }

    @Test
    fun springsStartAtRestAndConvergeAndOnlyBouncyOnesOvershoot() {
        for (bounce in listOf(0.0, 0.15)) {
            val spring = SpringDescription.withDurationAndBounce(durationMs = 500L, bounce = bounce)
            val simulation = SpringSimulation(spring, start = 0.0, end = 100.0, initialVelocity = 0.0)
            assertEquals(0.0, simulation.x(0.0), 1e-6)
            assertEquals(0.0, simulation.dx(0.0), 1e-6)
            assertFalse(simulation.isDone(0.0))
            assertTrue(simulation.x(.5) > 90.0)
            assertEquals("bounce $bounce", bounce > 0, (1..200).any { simulation.x(it * .01) > 100.01 })
            assertTrue(simulation.isDone(2.5))
            assertEquals(100.0, simulation.x(2.5), .1)
        }
    }

    private fun lensLeft(layout: FlClashDockPhysics.DockLayout, index: Int): Float =
        4f + layout.inset + FlClashDockPhysics.lensRect(
            position = index.toFloat(), stretch = 0f, pitch = layout.pitch,
            width = layout.lens, height = 54f, lift = 0f,
        ).left
}
