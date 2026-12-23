package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class GlassSliderEndpointInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val value = mutableFloatStateOf(.75f)
    private val changes = mutableListOf<Float>()
    private var finishes = 0

    private fun show(rtl: Boolean = false, acceptChanges: Boolean = true, enabled: Boolean = true) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalUiStyle provides UiStyle.LiquidGlass,
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalDockInputTimeNanos provides { (compose.mainClock.currentTime + 1) * 1_000_000L },
                ) {
                    GlassHost {
                        Box(Modifier.padding(20.dp)) {
                            GlassSlider(value.floatValue, {
                                changes += it
                                if (acceptChanges) value.floatValue = it
                            }, Modifier.width(335.dp).testTag("slider"), enabled = enabled, onValueChangeFinished = { finishes++ })
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) = compose.onNodeWithTag("slider").performTouchInput(gesture)

    private fun settleHeld() = repeat(4) {
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    @Test fun rtlThumbCanBePulledPastTheEndpointWhilePublishedValuesStayClamped() {
        show(rtl = true)
        val slider = compose.onNodeWithTag("slider").getUnclippedBoundsInRoot()
        fun thumb() = compose.onNodeWithTag("glass-slider-end").getUnclippedBoundsInRoot()
        fun thumbCenter() = ((thumb().left + thumb().right) / 2).value
        val downX = thumbCenter() - slider.left.value
        // 逻辑终点在物理左侧:10dp 触摸阈值加四分之一轨道后业务值到达 1。
        val businessThreshold = downX - 10f - .25f * 335f
        val endpoint = slider.left.value + (thumb().right - thumb().left).value / 2
        touch { down(Offset(downX, centerY)) }
        settleHeld()
        touch { moveTo(Offset(businessThreshold - 10.25f, centerY), 16) }
        settleHeld()

        assertEquals("A held thumb may pass its business endpoint", 4.353380581148f, endpoint - thumbCenter(), .75f)
        val publications = compose.runOnIdle {
            assertEquals(1f, value.floatValue, 0f)
            assertTrue("Published values remain clamped", changes.isNotEmpty() && changes.all { it in 0f..1f })
            changes.size
        }
        val beforeFurtherPull = thumbCenter()
        touch { moveTo(Offset(businessThreshold - 20f, centerY), 16) }
        settleHeld()
        assertTrue("Matching endpoint echoes retain a pointer that can pull farther", beforeFurtherPull - thumbCenter() > 1f)
        compose.runOnIdle { assertEquals("Extra visual pull does not republish endpoint values", publications, changes.size) }
        touch { up() }
        settleHeld()
        assertEquals(endpoint, thumbCenter(), .75f)
        compose.runOnIdle { assertEquals(1, finishes) }
    }

    @Test fun aTrackTapDraggedBeyondTheRailStaysOnTheEndpointWithoutOverpull() {
        show()
        val slider = compose.onNodeWithTag("slider").getUnclippedBoundsInRoot()
        touch { down(Offset(width * .1f, centerY)) }
        settleHeld()
        touch { moveTo(Offset(width * 1.15f, centerY), 16) }
        settleHeld()
        val thumb = compose.onNodeWithTag("glass-slider-end").getUnclippedBoundsInRoot()
        assertEquals("absolute track input has no thumb overpull",
            slider.right.value - 37f / 2f, ((thumb.left + thumb.right) / 2).value, .75f)
        compose.runOnIdle { assertTrue(changes.first() < .2f); assertEquals(1f, value.floatValue, 0f) }
        touch { up() }
    }

    @Test fun aDisabledSliderIgnoresTapsAndDragsAndSaysSo() {
        show(enabled = false)
        touch { down(Offset(width * .75f, centerY)); moveTo(Offset(width * .2f, centerY), 100); up() }
        touch { click(Offset(width * .1f, centerY)) }
        settleHeld()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsNotEnabled()
        compose.runOnIdle { assertEquals(emptyList<Float>(), changes); assertEquals(0, finishes) }
    }

    @Test fun aParentRefusingAPublishedDragValueCancelsThePointerBeforeAnotherMoveOrFinish() {
        value.floatValue = .25f
        show(acceptChanges = false)
        touch { down(Offset(width * .25f, centerY)) }
        compose.mainClock.advanceTimeByFrame()
        touch { moveTo(Offset(width * .65f, centerY), 16) }
        compose.mainClock.advanceTimeByFrame()
        assertTrue(changes.isNotEmpty())
        val publishedBeforeRefusal = changes.size
        touch { moveTo(Offset(width * .9f, centerY), 16); up() }
        compose.runOnIdle {
            assertEquals("A refused continuous request ends its input epoch", publishedBeforeRefusal, changes.size)
            assertEquals(.25f, value.floatValue, 0f)
            assertEquals("A refused pointer gesture cannot finish later", 0, finishes)
        }
    }
}
