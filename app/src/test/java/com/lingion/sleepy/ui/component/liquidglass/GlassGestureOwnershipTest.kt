package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.HueSlider
import com.lingion.sleepy.ui.component.IntRangeSlider
import com.lingion.sleepy.ui.component.SegmentedSwitcher
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 可滚动页面里的真实控件:手势归控件时页面不动,手势结束后页面恢复滚动。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
class GlassGestureOwnershipTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var scroll: ScrollState
    private val visible = mutableStateOf(true)
    private val enabled = mutableStateOf(true)
    private val checked = mutableStateOf(false)
    private val value = mutableFloatStateOf(.3f)
    private val selected = mutableIntStateOf(0)
    private val range = mutableStateOf(2 to 8)
    private val style = mutableStateOf(UiStyle.LiquidGlass)
    private var finished = 0

    private fun show(
        kind: String, style: UiStyle = UiStyle.LiquidGlass,
        direction: LayoutDirection = LayoutDirection.Ltr, steps: Int = 0,
    ) {
        this.style.value = style
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                    LocalUiStyle provides this@GlassGestureOwnershipTest.style.value, LocalLayoutDirection provides direction,
                ) {
                    GlassHost {
                        scroll = rememberScrollState()
                        Column(Modifier.size(320.dp, 400.dp).testTag("page").verticalScroll(scroll)) {
                            Spacer(Modifier.height(100.dp))
                            val tag = Modifier.width(280.dp).testTag("control")
                            if (visible.value) when (kind) {
                                "switch" -> GlassSwitch(checked.value, { checked.value = it }, tag, enabled = enabled.value)
                                "hue" -> HueSlider(value.floatValue * 360f, { value.floatValue = it / 360f }, tag.height(48.dp))
                                "slider" -> GlassSlider(value.floatValue, { value.floatValue = it }, tag, enabled = enabled.value, steps = steps,
                                    onValueChangeFinished = { finished++ })
                                "weeks" -> IntRangeSlider("weeks", minValue = 1, maxValue = 20,
                                    startValue = range.value.first, endValue = range.value.second,
                                    onValueChange = { first, last -> range.value = first to last }, modifier = tag)
                                else -> SegmentedSwitcher(listOf(0 to "First", 1 to "Second"), selected.intValue, { selected.intValue = it }, tag)
                            }
                            Spacer(Modifier.height(1200.dp))
                        }
                    }
                }
            }
        }
    }

    private val control get() = compose.onNodeWithTag("control")
    private fun assertPageStill(message: String = "the control owns the gesture") =
        compose.runOnIdle { assertEquals(message, 0, scroll.value) }

    private fun assertPageScrolls() {
        compose.onNodeWithTag("page").performTouchInput {
            swipe(Offset(centerX, height - 30f), Offset(centerX, 40f), 400)
        }
        compose.runOnIdle { assertTrue("page must scroll after release", scroll.value > 0) }
    }

    /** 先竖直离开控件,再斜向拖到另一端。 */
    private fun detourDrag() {
        control.performTouchInput {
            down(Offset(width * .25f, centerY))
            advanceEventTime(300)
            moveBy(Offset(0f, -100f))
            moveBy(Offset(width * .65f, -80f))
            moveBy(Offset(0f, 40f))
        }
        assertPageStill()
    }

    @Test fun tabsOwnVerticalAndDiagonalDrag() {
        show("tabs")
        detourDrag()
        control.performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, selected.intValue) }
        assertPageScrolls()
    }

    @Test fun classicHueOwnsDrag() {
        show("hue", UiStyle.Classic)
        detourDrag()
        control.performTouchInput { up() }
        compose.runOnIdle { assertTrue(value.floatValue > .5f) }
        assertPageScrolls()
    }

    @Test fun cancelledSliderReleasesThePage() {
        show("slider")
        detourDrag()
        control.performTouchInput { cancel() }
        compose.runOnIdle { assertEquals(0, finished) }
        assertPageScrolls()
    }

    @Test fun integerRangeKeepsItsPointerAfterVerticalDetourAndControlledEchoes() {
        show("weeks")
        val page = compose.onNodeWithTag("page")
        val thumb = compose.onNodeWithTag("glass-slider-end").fetchSemanticsNode().boundsInRoot.center -
            page.fetchSemanticsNode().boundsInRoot.topLeft
        page.performTouchInput { down(thumb); moveBy(Offset(0f, -32f)) }
        compose.runOnIdle { assertEquals("a vertical detour keeps the range unchanged", 2 to 8, range.value) }
        assertPageStill()
        page.performTouchInput { moveBy(Offset(48f, 0f)) }
        val first = compose.runOnIdle { range.value.second }
        assertTrue("the original pointer must still move the end handle", first > 8)
        page.performTouchInput { moveBy(Offset(48f, 20f)) }
        compose.runOnIdle {
            assertTrue("an integer callback echo must preserve the next move", range.value.second > first)
            assertEquals(2, range.value.first)
        }
        assertPageStill()
        page.performTouchInput { up() }
        assertPageScrolls()
    }

    @Test fun switchVerticalFirstDragScrollsPageWithoutToggling() {
        show("switch")
        control.performTouchInput { down(center); advanceEventTime(300); moveBy(Offset(0f, -100f)) }
        compose.runOnIdle { assertTrue("a vertical-first movement must scroll the page", scroll.value > 0) }
        control.performTouchInput {
            moveBy(Offset(width * .65f, -80f))
            moveBy(Offset(0f, 40f))
            // Hold after reversing direction so a return fling does not erase the scroll.
            advanceEventTime(200)
            move()
            up()
        }
        compose.runOnIdle {
            assertTrue(scroll.value > 0)
            assertFalse("a yielded scroll gesture must not toggle the switch", checked.value)
        }
    }

    @Test fun switchHorizontalFirstDragOwnsWholeGesture() {
        show("switch")
        control.performTouchInput { down(center); moveBy(Offset(width * .55f, 0f)) }
        assertPageStill()
        control.performTouchInput { moveBy(Offset(0f, -100f)); moveBy(Offset(0f, 40f)) }
        assertPageStill("a locked switch keeps vertical detours off the page")
        control.performTouchInput { up() }
        compose.runOnIdle { assertTrue("horizontal drag must toggle on release", checked.value) }
        assertPageScrolls()
    }

    @Test fun switchCancelAfterHorizontalLockReleasesThePageWithoutToggling() {
        show("switch")
        control.performTouchInput { down(center); moveBy(Offset(width * .55f, 0f)); moveBy(Offset(0f, -100f)); cancel() }
        assertPageStill()
        compose.runOnIdle { assertFalse(checked.value) }
        assertPageScrolls()
    }

    @Test fun disabledSliderLeavesTheDragToThePageInBothStyles() {
        enabled.value = false
        show("slider")
        for (style in listOf(UiStyle.LiquidGlass, UiStyle.Classic)) {
            compose.runOnIdle { this.style.value = style; scroll.dispatchRawDelta(-10_000f) }
            assertPageStill("$style starts at the top")
            control.performTouchInput { swipe(center, center + Offset(40f, -100f), 300) }
            compose.runOnIdle {
                assertTrue("$style page must scroll", scroll.value > 0)
                assertEquals("$style value", .3f, value.floatValue, 0f)
                assertEquals("$style finished", 0, finished)
            }
        }
    }

    @Test fun secondaryFingerKeepsOwnershipUntilLastUp() {
        show("switch")
        control.performTouchInput {
            down(0, center)
            down(1, center + Offset(5f, 0f))
            up(0)
            moveBy(1, Offset(0f, -120f))
        }
        assertPageStill()
        control.performTouchInput { up(1) }
        assertPageScrolls()
    }

    @Test fun disablingOrRemovingAPressedControlDoesNotLockThePage() {
        show("switch")
        val page = compose.onNodeWithTag("page")
        control.performTouchInput { down(center) }
        compose.runOnIdle { enabled.value = false }
        page.performTouchInput { up() }
        compose.runOnIdle { assertFalse(checked.value) }
        assertPageScrolls()
        compose.runOnIdle { enabled.value = true; scroll.dispatchRawDelta(-10_000f) }
        assertPageStill()
        control.performTouchInput { down(center) }
        compose.runOnIdle { visible.value = false }
        page.performTouchInput { up() }
        assertPageScrolls()
    }

    @Test fun classicSliderRtlDragAndTrackTap() {
        show("slider", UiStyle.Classic, LayoutDirection.Rtl)
        control.performTouchInput { down(center); moveBy(Offset(-50f, -100f)) }
        compose.runOnIdle { assertTrue(value.floatValue > .3f) }
        assertPageStill()
        control.performTouchInput { up(); click(Offset(width * .1f, centerY)) }
        compose.runOnIdle { assertTrue(value.floatValue > .8f); assertEquals(2, finished) }
        assertPageScrolls()
    }

    @Test fun classicSteppedSliderAccumulatesSmallMovementsAcrossGestures() {
        value.floatValue = .25f
        show("slider", UiStyle.Classic, steps = 3)
        val railWidth = 280f - 4f
        // Fifty individually sub-step deltas must accumulate to one quarter of the domain.
        fun TouchInjectionScope.crawl() = repeat(50) { moveBy(Offset(railWidth * .25f / 50f, 0f)) }
        control.performTouchInput { down(Offset(2f + railWidth * .25f, centerY)); crawl() }
        compose.runOnIdle { assertEquals(.5f, value.floatValue, .001f) }
        assertPageStill()
        control.performTouchInput { up(); down(center); crawl(); up() }
        compose.runOnIdle { assertEquals(.75f, value.floatValue, .001f); assertEquals(2, finished) }
    }

    @Test fun classicSliderSecondFingerContinuesWithoutValueJump() {
        show("slider", UiStyle.Classic)
        control.performTouchInput { down(0, center); moveBy(0, Offset(40f, -80f)) }
        val first = compose.runOnIdle { value.floatValue }
        control.performTouchInput { down(1, center + Offset(90f, 0f)); up(0) }
        compose.runOnIdle { assertEquals(first, value.floatValue, .001f); assertEquals(0, finished) }
        control.performTouchInput { moveBy(1, Offset(40f, -80f)) }
        compose.runOnIdle { assertTrue(value.floatValue > first) }
        assertPageStill()
        control.performTouchInput { up(1) }
        compose.runOnIdle { assertEquals(1, finished) }
        assertPageScrolls()
    }

    @Test fun classicSliderCancellationDoesNotFinishOrRetainLock() {
        show("slider", UiStyle.Classic)
        control.performTouchInput { down(center); moveBy(Offset(40f, -100f)); cancel() }
        compose.runOnIdle { assertEquals(0, finished) }
        assertPageStill()
        assertPageScrolls()
    }

    @Test fun classicSliderFineDragKeepsItsValueOnReleaseBelowTouchSlop() {
        value.floatValue = .4f
        show("slider", UiStyle.Classic)
        compose.onNodeWithTag("glass-slider-end", useUnmergedTree = true).assertDoesNotExist()
        // Default M3's 4dp handle leaves 2dp at either end of its travel.
        control.performTouchInput { down(Offset(2f + (width - 4f) * .4f, centerY)); moveBy(Offset(1f, 0f)) }
        val dragged = compose.runOnIdle { value.floatValue }
        assertTrue("a fine horizontal drag updates immediately", dragged > .4f)
        control.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals("release must not replace the fine drag with its down position", dragged, value.floatValue, .00001f)
            assertEquals(1, finished)
        }
        assertPageStill()
    }
}
