package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.PillNavItemSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 液态玻璃底栏的语义、按键、触摸归属、布局与父级平移。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w600dp-h800dp-mdpi")
class DockAccessibilityTest {
    @get:Rule val compose = createComposeRule()
    private val selected = mutableIntStateOf(0)
    private val callbacks = mutableListOf<Int>()
    private val labels = listOf("Home", "Courses", "Explore", "Settings")
    private val tabRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun show(count: Int = 4, width: Dp = 316.dp, rtl: Boolean = false, callerScale: Float = 1f) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalDockInputTimeNanos provides { (compose.mainClock.currentTime + 1) * 1_000_000L },
                ) {
                    Box(Modifier.graphicsLayer { scaleX = callerScale }) {
                        LiquidGlassNavigationBar(
                            labels.take(count).map { PillNavItemSpec(Icons.Filled.Home, it) },
                            selected.intValue, { callbacks += it; selected.intValue = it },
                            Modifier.width(width).testTag("dock"),
                        )
                    }
                }
            }
        }
    }

    private val dock get() = compose.onNodeWithTag("dock")
    private fun tab(label: String) = compose.onNode(tabRole and hasText(label))
    private fun lens(): Rect = compose.onNodeWithTag("dock-lens").fetchSemanticsNode().config[DockLensBoundsInRootPx]
    private fun labelBounds(label: String): Rect = compose.onAllNodesWithText(label, useUnmergedTree = true)
        .fetchSemanticsNodes().first().boundsInRoot
    private fun localCenter(label: String): Offset =
        labelBounds(label).center - dock.fetchSemanticsNode().boundsInRoot.topLeft
    private fun assertCallbacks(vararg expected: Int) =
        compose.runOnIdle { assertEquals(expected.toList(), callbacks) }

    @Test fun fourDestinationsExposeOneTabAndOneLabelEachAcrossOpticalLayers() {
        show()
        compose.onAllNodes(tabRole, useUnmergedTree = true).assertCountEquals(4)
        compose.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(4)
        labels.forEachIndexed { index, label ->
            // The raw unmerged tree intentionally retains optical painting
            // children; the accessible merged tree excludes the cleared copy.
            compose.onAllNodesWithText(label).assertCountEquals(1)
            tab(label).assertHasClickAction()
            if (index == 0) tab(label).assertIsSelected() else tab(label).assertIsNotSelected()
        }
        assertCallbacks()
    }

    @Test fun enterSpaceAndDpadCenterCommitOnlyOneCallbackPerDestination() {
        show()
        listOf("Settings" to Key.Enter, "Home" to Key.Spacebar, "Explore" to Key.DirectionCenter)
            .forEach { (label, key) ->
                tab(label).performSemanticsAction(SemanticsActions.RequestFocus) { it() }
                tab(label).performKeyInput { pressKey(key) }.assertIsSelected()
            }
        tab("Explore").performKeyInput { pressKey(Key.Enter) }
        assertCallbacks(3, 0, 2)
    }

    @Test fun heldKeyboardActivationWaitsForReleaseAndFocusLossCancelsIt() {
        show()
        tab("Courses").performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        tab("Courses").performKeyInput { keyDown(Key.Enter); advanceEventTime(500) }
        assertCallbacks()
        tab("Settings").performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        tab("Settings").performKeyInput { keyUp(Key.Enter) }
        assertCallbacks()
        tab("Settings").performKeyInput { pressKey(Key.Enter) }.assertIsSelected()
        assertCallbacks(3)
    }

    @Test fun semanticSelectionCancelsAHeldPointerBeforeItsLaterUp() {
        show()
        val courses = localCenter("Courses")
        dock.performTouchInput { down(courses) }
        tab("Settings").performSemanticsAction(SemanticsActions.OnClick) { it() }.assertIsSelected()
        dock.performTouchInput { up() }
        assertCallbacks(3)
    }

    @Test fun rtlDragPastTheEdgeSettlesThePaintedLensToTheLogicalLastDestination() {
        show(count = 3, rtl = true)
        val home = localCenter("Home")
        val last = localCenter("Explore")
        assertTrue("the first destination sits on the right", home.x > last.x)
        dock.performTouchInput { down(home); moveTo(last - Offset(40f, 0f), 300); advanceEventTime(250); up() }
        assertCallbacks(2)
        assertEquals(labelBounds("Explore").center.x, lens().center.x, 1f)
        compose.runOnIdle { selected.intValue = 0 }
        assertEquals("an external selection also moves the lens", labelBounds("Home").center.x, lens().center.x, 1f)
    }

    @Test fun pointerCancellationDuringDragDoesNotCommitItsDestination() {
        show(count = 3)
        val home = localCenter("Home")
        val last = localCenter("Explore")
        dock.performTouchInput { down(home); moveTo(last, 300); cancel() }
        assertCallbacks()
        assertEquals(labelBounds("Home").center.x, lens().center.x, 1f)
        repeat(2) { dock.performTouchInput { click(last) } }
        assertCallbacks(2)
    }

    @Test fun verticalExitAndUpStillCommitsThePressedDestination() {
        show()
        val explore = localCenter("Explore")
        dock.performTouchInput { down(explore); moveTo(explore + Offset(0f, -120f), 200); up() }
        assertCallbacks(2)
    }

    /** API 29 has no android.graphics.RuntimeShader; composing the fallback must not resolve it. */
    @Config(sdk = [29])
    @Test fun coldStartAndTabSelectionWorkWithoutRuntimeShader() {
        show()
        tab("Home").assertIsSelected()
        tab("Settings").performClick().assertIsSelected()
        assertCallbacks(3)
    }

    @Test fun threeTabsFitInsideFixedCallerWidth() {
        show(count = 3, width = 351.dp)
        val centers = compose.onAllNodes(tabRole).fetchSemanticsNodes().map { it.boundsInRoot.center.x }.sorted()
        assertEquals(3, centers.size)
        centers.zipWithNext().forEach { (a, b) -> assertEquals("tab pitch", 86f, b - a, .6f) }
        assertEquals("visible platter width", 274f,
            compose.onNodeWithTag("dock-lens").fetchSemanticsNode().boundsInRoot.width, .6f)
        assertEquals("lens width", 94f, lens().width, .6f)
        assertEquals("height preserves icon and label space", 62f, lens().height, .6f)
    }

    @Test fun threeTabSubthresholdMoveDoesNotTranslateTheParent() = assertEquals(0f, heldParentShift(3, 1f, 3f), .002f)

    @Test fun parentTranslationKeepsWindowUnitsAndFingerDirectionUnderCallerScaleInRtl() =
        assertEquals(-1.028793253051172f, heldParentShift(4, .8f, -100f, rtl = true), .003f)

    /** Move positions are root pixels, so the move stays the same physical distance under a caller transform. */
    private fun heldParentShift(count: Int, callerScale: Float, move: Float, rtl: Boolean = false): Float {
        show(count, 375.dp, rtl, callerScale)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun carrierX() = compose.onNodeWithTag("dock-parent").fetchSemanticsNode().boundsInRoot.center.x
        val rest = carrierX()
        val home = localCenter("Home")
        dock.performTouchInput { down(home) }
        dock.performTouchInput { moveTo(home + Offset(move, 0f), 16) }
        // Drain the snapshotFlow wake first, so the press origin precedes the settling frames.
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_500)
        compose.waitForIdle()
        return (carrierX() - rest).also {
            dock.performTouchInput { cancel() }
            compose.mainClock.autoAdvance = true
        }
    }
}
