package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.GlassIconButton
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class AccordionControlsTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun Fixture(style: UiStyle = UiStyle.Classic, content: @Composable () -> Unit) {
        MaterialExpressiveTheme {
            CompositionLocalProvider(LocalUiStyle provides style) {
                GlassHost(enabled = style == UiStyle.LiquidGlass) { content() }
            }
        }
    }

    @Test
    fun headerHasOneAccessibleToggleAndReportsTheCurrentState() {
        var style by mutableStateOf(UiStyle.Classic)
        var expanded by mutableStateOf(false)
        var collapsedLabel = ""
        var expandedLabel = ""
        compose.setContent {
            Fixture(style) {
                collapsedLabel = LocalContext.current.getString(R.string.accordion_collapsed)
                expandedLabel = LocalContext.current.getString(R.string.accordion_expanded)
                AccordionHeader(expanded, { expanded = !expanded }, Modifier.testTag("header")) {
                    Text("Section")
                }
            }
        }
        listOf(UiStyle.Classic, UiStyle.LiquidGlass).forEach { current ->
            compose.runOnIdle { style = current }
            compose.onAllNodes(hasClickAction()).assertCountEquals(1)
            compose.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(1)
            val arrow = compose.onNodeWithTag(AccordionHeaderChevronTag, useUnmergedTree = true)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            compose.onNodeWithTag("header").assert(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsedLabel),
            ).performClick()
            compose.onNodeWithTag("header").assert(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expandedLabel),
            )
            assertTrue(expanded)
            // The semantics-free physical arrow still handles real touch input.
            arrow.performTouchInput { click() }
            assertFalse(expanded)
            compose.onNodeWithTag("header").assert(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsedLabel),
            )
        }
    }

    @Test
    fun focusSkipsTheInternalArrowAndTheDeleteActionDoesNotToggleTheHeader() {
        var toggles = 0
        var removals = 0
        var style by mutableStateOf(UiStyle.Classic)
        val headerFocus = FocusRequester()
        lateinit var focus: FocusManager
        lateinit var inputMode: InputModeManager
        compose.setContent {
            Fixture(style) {
                focus = LocalFocusManager.current
                inputMode = LocalInputModeManager.current
                Column {
                    AccordionHeader(
                        expanded = false,
                        onToggle = { toggles++ },
                        modifier = Modifier.focusRequester(headerFocus).testTag("header"),
                        actions = {
                            GlassIconButton({ removals++ }, Modifier.testTag("delete")) { Text("X") }
                        },
                    ) { Text("Section") }
                    AccordionIconButton(false, {}, Modifier.testTag("standalone"))
                }
            }
        }
        // Foundation clickables intentionally reject keyboard focus while in touch input mode.
        compose.runOnIdle { assertTrue(inputMode.requestInputMode(InputMode.Keyboard)) }
        listOf(UiStyle.Classic, UiStyle.LiquidGlass).forEach { current ->
            compose.runOnIdle { style = current }
            compose.runOnIdle { headerFocus.requestFocus() }
            compose.onNodeWithTag("header").assertIsFocused()
            compose.runOnIdle { assertTrue(focus.moveFocus(FocusDirection.Next)) }
            compose.onNodeWithTag("delete").assertIsFocused()
            compose.runOnIdle { assertTrue(focus.moveFocus(FocusDirection.Next)) }
            compose.onNodeWithTag("standalone").assertIsFocused()
        }
        compose.onNodeWithTag("delete").performClick()
        assertEquals(1, removals)
        assertEquals(0, toggles)
    }

    @Test fun onlyTheHeaderCollapsesTheCard() {
        var style by mutableStateOf(UiStyle.Classic)
        var expanded by mutableStateOf(true)
        compose.setContent {
            Fixture(style) {
                SettingsCard("Section", expanded, { expanded = !expanded }) { Text("Body", Modifier.testTag("body")) }
            }
        }
        for (current in listOf(UiStyle.Classic, UiStyle.LiquidGlass)) {
            compose.runOnIdle { style = current; expanded = true }
            compose.onNodeWithTag("body").performTouchInput { click() }
            assertTrue("$current", expanded)
            compose.onNodeWithText("Section").performClick()
            compose.onNodeWithTag("body").assertDoesNotExist()
        }
    }

    @Test
    fun settingsCardHeightChangesGraduallyWithoutReboundingInEitherDirection() {
        var style by mutableStateOf(UiStyle.Classic)
        var expanded by mutableStateOf(false)
        var height = 0
        compose.setContent {
            Fixture(style) {
                Column(Modifier.onSizeChanged { height = it.height }) {
                    SettingsCard("Section", expanded, { expanded = !expanded }) {
                        Box(Modifier.size(300.dp, 360.dp))
                    }
                }
            }
        }
        fun toggleAndMeasure(): List<Int> {
            val heights = mutableListOf(height)
            compose.onNodeWithText("Section").performClick()
            repeat(40) {
                advanceFrames(16)
                heights += height
            }
            return heights
        }

        for (current in listOf(UiStyle.Classic, UiStyle.LiquidGlass)) {
            compose.runOnIdle { style = current }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            val opening = toggleAndMeasure()
            val closing = toggleAndMeasure()
            compose.mainClock.autoAdvance = true
            assertEquals(opening.first() + 360, opening.last()) // 360dp body at mdpi
            assertTrue(
                "$current should reveal intermediate heights: $opening",
                opening.any { it > opening.first() && it < opening.last() },
            )
            assertTrue(
                "$current should collapse gradually: $closing",
                closing.any { it < closing.first() && it > closing.last() },
            )
            assertTrue("$current bounced on open: $opening", opening.zipWithNext().all { (a, b) -> a <= b })
            assertTrue("$current bounced on close: $closing", closing.zipWithNext().all { (a, b) -> a >= b })
            assertEquals(opening.first(), closing.last())
        }
    }

    @Test
    fun bothStylesKeepExitingContentAndAllowAnImmediateReversal() {
        var expanded by mutableStateOf(true)
        compose.setContent {
            Column {
                listOf(UiStyle.Classic, UiStyle.LiquidGlass).forEach { style ->
                    Fixture(style) {
                        AccordionContent(expanded) {
                            Box(Modifier.size(100.dp, 80.dp).testTag("body-$style"))
                        }
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { expanded = false }
        advanceFrames(64)
        listOf(UiStyle.Classic, UiStyle.LiquidGlass).forEach {
            compose.onNodeWithTag("body-$it").assertExists()
        }
        compose.runOnIdle { expanded = true }
        advanceFrames(1000)
        listOf(UiStyle.Classic, UiStyle.LiquidGlass).forEach {
            compose.onNodeWithTag("body-$it").assertExists()
        }
        compose.runOnIdle { expanded = false }
        advanceFrames(1000)
        listOf(UiStyle.Classic, UiStyle.LiquidGlass).forEach {
            compose.onNodeWithTag("body-$it").assertDoesNotExist()
        }
    }

    private fun advanceFrames(milliseconds: Int) {
        // Size transitions need the Android host to measure/layout between animation frames.
        repeat((milliseconds + 15) / 16) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }
}
