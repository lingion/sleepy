package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageMenuMotionTest {
    private val anchor = Rect(20f, 208f, 382f, 208f + 154f / 3f)
    private val menu = Rect(76f, 208f, 326f, 438f)

    @Test fun coldPopupKeepsSourceUntilItsOwnFrameThenWaitsForCardlessBackdrop() {
        val handoff = LanguageMenuHandoff()
        assertEquals(1f, handoff.sourceCardAlpha, 0f)
        assertFalse(handoff.canAnimate)
        assertFalse("a host frame cannot stand in for the missing popup", handoff.sourceHiddenFrameSubmitted())
        assertEquals(1f, handoff.sourceCardAlpha, 0f)
        assertTrue(handoff.popupFrameSubmitted())
        assertEquals(0f, handoff.sourceCardAlpha, 0f)
        assertTrue(handoff.awaitingSourceFrame)
        assertFalse("do not sample the still-visible source card into the popup", handoff.canAnimate)
        assertTrue(handoff.sourceHiddenFrameSubmitted())
        assertTrue(handoff.canAnimate)
        assertFalse(handoff.popupFrameSubmitted())
    }

    @Test fun disposedOrReplacedSessionIgnoresLateWindowCallbacks() {
        listOf(false, true).forEach { popupWasSubmitted ->
            val old = LanguageMenuHandoff()
            if (popupWasSubmitted) old.popupFrameSubmitted()
            old.dispose()
            val reopened = LanguageMenuHandoff()
            assertFalse(old.popupFrameSubmitted())
            assertFalse(old.sourceHiddenFrameSubmitted())
            assertFalse(old.canAnimate)
            assertEquals(1f, old.sourceCardAlpha, 0f)
            assertEquals("late callbacks cannot hide a freshly reopened card", 1f, reopened.sourceCardAlpha, 0f)
            assertFalse(reopened.canAnimate)
        }
    }

    @Test fun closingRetainsReplacementUntilRestoredSourceWindowSubmits() {
        val handoff = LanguageMenuHandoff()
        assertFalse(handoff.restoreSource())
        handoff.popupFrameSubmitted()
        handoff.sourceHiddenFrameSubmitted()
        assertEquals(0f, handoff.sourceCardAlpha, 0f)
        assertFalse("an unrelated early frame cannot finish dismissal", handoff.sourceRestoredFrameSubmitted())
        assertTrue(handoff.restoreSource())
        assertEquals(1f, handoff.sourceCardAlpha, 0f)
        assertTrue(handoff.awaitingRestoredSourceFrame)
        assertTrue("the matching popup is retained during the reverse handoff", handoff.canAnimate)
        assertFalse(handoff.restoreSource())
        assertTrue(handoff.sourceRestoredFrameSubmitted())
        assertFalse(handoff.awaitingRestoredSourceFrame)
        assertFalse("only one owner may finish dismissal", handoff.sourceRestoredFrameSubmitted())
        handoff.dispose()
        assertFalse(handoff.sourceRestoredFrameSubmitted())
    }

    @Test fun visibleSourceHandoffDoesNotWaitForTheHidden850MillisecondPathTail() {
        listOf(1f, 2.975f, 4f).forEach { density ->
            val motion = LanguageMenuMotion().apply { finish(); close() }
            var age = 0.0
            while (!motion.sourceReadyForHandoff(anchor, menu, 1f / density) && age < 2.0) {
                motion.tick(.001)
                age += .001
            }
            assertTrue("density $density must return before the unpainted path tail, got $age", age < .85)
            assertTrue("the tail still exists; visible completion is a separate contract", motion.isRunning)
            val geometry = motion.geometry(anchor, menu)
            val scale = geometry.anchorContentScale
            val actualTop = geometry.anchor.center.y - anchor.height * scale / 2f
            val actualBottom = geometry.anchor.center.y + anchor.height * scale / 2f
            assertEquals(anchor.left, geometry.anchor.left, 1f / density)
            assertEquals(anchor.right, geometry.anchor.right, 1f / density)
            assertEquals(anchor.top, actualTop, 1f / density)
            assertEquals(anchor.bottom, actualBottom, 1f / density)
            assertTrue(motion.anchorContentAlpha >= 254f / 255f)
            assertTrue(motion.sourceMaterialAlpha <= 1f / 255f)
        }
        assertFalse(LanguageMenuMotion().sourceReadyForHandoff(anchor, menu, 1f))
        val closing = LanguageMenuMotion().apply { finish(); close(); finish() }
        assertFalse(closing.sourceReadyForHandoff(anchor, menu, Float.NaN))
        assertFalse(closing.sourceReadyForHandoff(anchor, menu, 0f))
    }

    @Test fun invisibleGenericMenuCanLeaveOnlyOnItsDescendingBranch() {
        assertFalse(glassMenuExitOutputGone(.1f, -1f))
        assertFalse(glassMenuExitOutputGone(0f, 1f))
        assertFalse(glassMenuExitOutputGone(Float.NaN, -1f))
        assertTrue(glassMenuExitOutputGone(1f / 255f, -.1f))
        assertTrue(glassMenuExitOutputGone(-.01f, -.1f))
    }

    @Test fun closeDuringOpeningKeepsPositionAndVelocity() {
        val step = .00001
        listOf(0.0, .02, .07, .15, .27, .45, .8).forEach { age ->
            val motion = LanguageMenuMotion().apply { tick(age) }
            val before = coordinates(motion.geometry(anchor, menu))
            val prior = LanguageMenuMotion().apply { tick((age - step).coerceAtLeast(0.0)) }
            val expectedVelocity = if (age == 0.0) DoubleArray(before.size) else {
                val after = LanguageMenuMotion().apply { tick(age + step) }
                val left = coordinates(prior.geometry(anchor, menu))
                val right = coordinates(after.geometry(anchor, menu))
                DoubleArray(before.size) { (right[it] - left[it]) / (2.0 * step) }
            }
            val progress = motion.progress.value
            val velocity = motion.progress.velocity
            motion.close()
            assertEquals(progress, motion.progress.value, 0f)
            assertEquals(velocity, motion.progress.velocity, 0f)
            coordinates(motion.geometry(anchor, menu)).forEachIndexed { i, value ->
                assertEquals("position at opening age $age, coordinate $i", before[i], value, .0001)
            }
            motion.tick(step)
            coordinates(motion.geometry(anchor, menu)).forEachIndexed { i, value ->
                // Compare tiny displacement, avoiding Float-to-velocity
                // amplification when checking an interrupted trajectory.
                assertEquals("velocity at opening age $age, coordinate $i", before[i] + expectedVelocity[i] * step, value, .00012)
            }
        }
    }

    @Test fun removalWaitsForTheReturningAnchorToSettle() {
        val motion = LanguageMenuMotion().apply { finish(); close() }
        motion.tick(.65)
        assertTrue(motion.isRunning)
        assertFalse(motion.canRemove)
        assertTrue(motion.geometry(anchor, menu).anchor.width - anchor.width > .6f)
        motion.tick(.20)
        assertFalse(motion.canRemove)
        motion.tick(.15)
        assertTrue(motion.canRemove)
        assertFalse(motion.isRunning)
        val settled = motion.geometry(anchor, menu).anchor
        assertEquals(anchor.left, settled.left, .0001f)
        assertEquals(anchor.top, settled.top, .0001f)
        assertEquals(anchor.width, settled.width, .0001f)
        assertEquals(anchor.height, settled.height, .0001f)
    }

    @Test fun finishAndInvalidFrameDeltasKeepStableGeometry() {
        val motion = LanguageMenuMotion()
        val initial = coordinates(motion.geometry(anchor, menu))
        listOf(Double.NaN, Double.POSITIVE_INFINITY, -.1, 0.0).forEach(motion::tick)
        assertTrue(initial.contentEquals(coordinates(motion.geometry(anchor, menu))))
        motion.finish()
        assertFalse(motion.isRunning)
        assertEquals(menu, motion.geometry(anchor, menu).material)
        motion.close()
        motion.finish()
        assertTrue(motion.canRemove)
        assertEquals(anchor, motion.geometry(anchor, menu).anchor)
    }

    @Test fun openingAndClosingKeepBothContoursInsideTheSmallestWholePixelLayer() {
        // 负坐标对应锚点滚出窗口左上方时的弹窗，此时必须向外取整而不是向零截断。
        for ((scale, shift) in listOf(1f to 0f, 1f to -900.3f, 2.75f to 0f, 2.975f to 0f, 4f to 0f)) {
            fun physical(rect: Rect) = Rect(rect.left * scale, rect.top * scale, rect.right * scale, rect.bottom * scale)
                .translate(shift, shift)
            val motion = LanguageMenuMotion()
            repeat(180) { frame ->
                val geometry = motion.geometry(physical(anchor), physical(menu))
                val carrier = geometry.carrier
                listOf(carrier.left, carrier.top, carrier.right, carrier.bottom).forEach { edge ->
                    assertEquals("whole pixel edge survives layout placement", edge.toInt().toFloat(), edge, 0f)
                }
                // 实际图层尺寸会先从像素换算成 dp 再换回来，不能因此裁掉边缘。
                with(Density(scale)) {
                    assertEquals(carrier.width.toInt(), carrier.width.toDp().roundToPx())
                    assertEquals(carrier.height.toInt(), carrier.height.toDp().roundToPx())
                }
                val gaps = listOf(
                    minOf(geometry.anchor.left, geometry.material.left) - carrier.left,
                    minOf(geometry.anchor.top, geometry.material.top) - carrier.top,
                    carrier.right - maxOf(geometry.anchor.right, geometry.material.right),
                    carrier.bottom - maxOf(geometry.anchor.bottom, geometry.material.bottom),
                )
                assertTrue("both contours fit with under one spare pixel: $gaps", gaps.all { it >= 0f && it < 1f })
                if (frame == 89) motion.close()
                motion.tick(1.0 / 60.0)
            }
        }
    }

    private fun coordinates(geometry: LanguageMenuGeometry): DoubleArray = with(geometry) {
        doubleArrayOf(material.left.toDouble(), material.top.toDouble(), material.width.toDouble(), material.height.toDouble(),
            content.height.toDouble(), anchor.left.toDouble(), anchor.top.toDouble(), anchor.width.toDouble(), anchor.height.toDouble())
    }
}
