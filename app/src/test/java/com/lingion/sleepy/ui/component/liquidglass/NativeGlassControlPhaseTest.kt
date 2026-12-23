package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.SegmentedSwitcher
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Native iOS 26.5 presentation traces measured on November 11–12, 2026. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class NativeGlassControlPhaseTest {
    @get:Rule val compose = createComposeRule()

    private fun show(style: UiStyle = UiStyle.LiquidGlass, selection: (Int) -> Unit = {}) {
        val checked = mutableStateOf(false)
        val selected = mutableStateOf(0)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }, LocalUiStyle provides style) {
                    GlassHost(Modifier.fillMaxSize()) {
                        Column {
                            GlassSwitch(
                                checked.value, { checked.value = it }, Modifier.testTag("switch"),
                                thumbContent = { Box(Modifier.fillMaxSize().testTag("thumb")) },
                            )
                            SegmentedSwitcher(
                                options = listOf(0 to "First", 1 to "Second", 2 to "Third"),
                                selected = selected.value, onSelect = { selected.value = it; selection(it) },
                                modifier = Modifier.width(332.dp).testTag("segments"),
                            )
                        }
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
    }

    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot

    @Test fun releasedSwitchContractsWhileItIsStillTravelling() {
        show()
        val control = compose.onNodeWithTag("switch")
        control.performTouchInput { down(Offset(centerX, centerY)) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(500)
        val held = bounds("thumb")
        control.performTouchInput { up() }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(80)
        val falling = bounds("thumb")
        assertTrue("release restores the solid geometry before travel finishes", falling.width < held.width - 3f)
        assertTrue("fall and travel overlap", falling.center.x > held.center.x + 1f)
        compose.mainClock.advanceTimeBy(1_000)
        val settled = bounds("thumb")
        assertEquals(37f, settled.width, 1f)
        assertTrue("travel continues after contraction begins", settled.center.x > falling.center.x + 1f)
    }

    @Test fun segmentedHeldLensAddsTheNativeTwentyFourBySixteenPointGrowth() {
        show()
        val rest = bounds("segment-thumb")
        assertEquals("native resting lens height", 28f, rest.height, 1f)
        assertEquals("interaction height stays accessible", 48f, bounds("segments").height, 1f)
        assertEquals("native seat spans one third of the complete track", 332f / 6f,
            rest.center.x - bounds("segments").left, 1f)
        assertEquals("each lens has a 2 pt inset within its seat", 332f / 3f - 4f, rest.width, 1f)
        val control = compose.onNodeWithTag("segments")
        control.performTouchInput { down(Offset(width / 6f, centerY)) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(700)
        val held = bounds("segment-thumb")
        assertEquals("native held lens height", 44f, held.height, 1f)
        assertEquals(24f, held.width - rest.width, 1f)
        assertEquals(16f, held.height - rest.height, 1f)
        control.performTouchInput { cancel() }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(rest.width, bounds("segment-thumb").width, 1f)
        assertEquals(rest.height, bounds("segment-thumb").height, 1f)
    }

    @Test fun leavingAnUnselectedSegmentDoesNotActivateItOrLiftTheSelectedLens() {
        val changes = mutableListOf<Int>()
        show { changes += it }
        val rest = bounds("segment-thumb")
        val control = compose.onNodeWithTag("segments")
        control.performTouchInput { down(Offset(width / 2f, centerY)) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(300)
        assertEquals("a held unselected segment", rest, bounds("segment-thumb"))
        control.performTouchInput { moveBy(Offset(0f, 100f)) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(300)
        assertEquals("after leaving it", rest, bounds("segment-thumb"))
        control.performTouchInput { up() }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(rest, bounds("segment-thumb"))
        assertTrue(changes.isEmpty())
    }

    @Test fun cancellingASegmentDragReturnsTheLensWithoutCommitting() {
        val changes = mutableListOf<Int>()
        show { changes += it }
        val rest = bounds("segment-thumb")
        val control = compose.onNodeWithTag("segments")
        control.performTouchInput { down(Offset(width / 6f, centerY)); moveTo(Offset(width * 5 / 6f, centerY), 200) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(300)
        assertTrue("the lens must have left its seat", bounds("segment-thumb").center.x > rest.center.x + 60f)
        control.performTouchInput { cancel() }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(rest.center.x, bounds("segment-thumb").center.x, 1f)
        assertTrue(changes.isEmpty())
    }

    @Test fun heldLensFollowsADragAndReleasesOntoTheSegmentUnderTheFinger() {
        val changes = mutableListOf<Int>()
        show { changes += it }
        val rest = bounds("segment-thumb")
        val control = compose.onNodeWithTag("segments")
        fun pixels() = control.captureToImage().asAndroidBitmap().let { image ->
            IntArray(image.width * image.height).also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }
        }
        val restingPixels = pixels()
        control.performTouchInput { down(Offset(width / 6f, centerY)) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(400)
        val heldPixels = pixels()
        assertTrue("the raised lens is painted over the resting segment",
            restingPixels.indices.count { restingPixels[it] != heldPixels[it] } > 200)
        control.performTouchInput { moveTo(Offset(width * 5 / 6f, centerY), 200) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(200)
        assertTrue("the lens travels with the finger before release", bounds("segment-thumb").center.x > rest.center.x + 60f)
        control.performTouchInput { up() }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(2), changes)
        assertEquals("one lens travel is two seats", rest.center.x + 2 * 332f / 3f, bounds("segment-thumb").center.x, 1f)
    }

    @Test fun classicSegmentsReportOnlyARealChangeAndIgnoreDrags() {
        val changes = mutableListOf<Int>()
        show(UiStyle.Classic) { changes += it }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("First").performClick()
        compose.onNodeWithTag("segments").performTouchInput { swipe(Offset(width / 6f, centerY), Offset(width * 5 / 6f, centerY)) }
        compose.runOnIdle { assertTrue(changes.isEmpty()) }
        compose.onNodeWithText("Second").performClick()
        compose.runOnIdle { assertEquals(listOf(1), changes) }
    }
}
