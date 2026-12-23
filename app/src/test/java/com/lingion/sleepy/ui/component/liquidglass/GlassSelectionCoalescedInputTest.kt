package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.PillNavItemSpec
import com.lingion.sleepy.ui.component.SegmentedSwitcher
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Consecutive requests must not depend on a parent recomposition between taps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class GlassSelectionCoalescedInputTest {
    @get:Rule val compose = createComposeRule()
    private val selected = mutableIntStateOf(0)
    private val callbacks = mutableListOf<Int>()

    private fun show(dock: Boolean, acceptChanges: Boolean) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalUiStyle provides UiStyle.LiquidGlass,
                    LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                ) {
                    GlassHost {
                        val labels = listOf("First", "Second", "Third")
                        val onSelect: (Int) -> Unit = { callbacks += it; if (acceptChanges) selected.intValue = it }
                        val modifier = Modifier.width(316.dp).testTag("control")
                        if (dock) LiquidGlassNavigationBar(
                            labels.map { PillNavItemSpec(Icons.Filled.Home, it) }, selected.intValue, onSelect, modifier)
                        else SegmentedSwitcher(
                            labels.mapIndexed { index, label -> index to label }, selected.intValue, onSelect, modifier)
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun tap(gesture: TouchInjectionScope.() -> Unit) = compose.onNodeWithTag("control").performTouchInput(gesture)
    private fun TouchInjectionScope.tapA() = tapAt(.2f)
    private fun TouchInjectionScope.tapB() = tapAt(.5f)
    private fun TouchInjectionScope.tapAt(x: Float) {
        down(Offset(width * x, centerY)); advanceEventTime(16); up(); advanceEventTime(16)
    }

    private fun assertRequests(message: String, vararg expected: Int) = compose.runOnIdle {
        assertEquals(message, expected.toList(), callbacks)
        assertEquals("the controller keeps its own selection", 0, selected.intValue)
    }

    /** One frame lets composition confirm the refused value without waiting for the lens animation. */
    private fun confirmRefusal() {
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { }
    }

    @Test fun dockAcceptsBThenAWithinOneInputBatch() {
        show(dock = true, acceptChanges = true)
        tap { tapB(); tapA() }
        assertRequests("both accepted requests are delivered before parent recomposition", 1, 0)
    }

    @Test fun segmentedReconcilesRejectedRequestsBeforeTheNextGesture() {
        show(dock = false, acceptChanges = false)
        tap { tapB(); tapA() }
        assertRequests("requests remain ordered even if the controller rejects them", 1, 0)
        confirmRefusal()
        tap { tapB() }
        assertRequests("a rejected request must not poison subsequent input", 1, 0, 1)
    }

    @Test fun segmentedDropsARejectedOptimisticSelection() = rejectedSelectionReconciles(dock = false)
    @Test fun dockDropsARejectedOptimisticSelection() = rejectedSelectionReconciles(dock = true)

    private fun rejectedSelectionReconciles(dock: Boolean) {
        show(dock, acceptChanges = false)
        tap { tapB() }
        assertRequests("the request is delivered once", 1)
        confirmRefusal()
        tap { tapA(); tapB() }
        assertRequests("after rejection A is selected again; only the new B requests a change", 1, 1)
    }
}
