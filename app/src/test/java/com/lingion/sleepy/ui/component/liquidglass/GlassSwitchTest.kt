package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
class GlassSwitchTest {
    @get:Rule val compose = createComposeRule()
    private val checked = mutableStateOf(false)
    private val style = mutableStateOf(UiStyle.LiquidGlass)
    private val changes = mutableListOf<Boolean>()

    private fun content(rtl: Boolean = false, host: Boolean = true, body: @Composable () -> Unit) = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(
                LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                LocalUiStyle provides style.value,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) { GlassHost(enabled = host, background = Color.Red) { body() } }
        }
    }

    @Composable private fun Control() = GlassSwitch(
        checked = checked.value,
        onCheckedChange = { changes += it; checked.value = it },
        modifier = Modifier.testTag("switch"),
        colors = SwitchDefaults.colors(
            uncheckedTrackColor = Color.Red, checkedTrackColor = Color.Red,
            uncheckedThumbColor = Color.White, checkedThumbColor = Color.White,
        ),
    )

    private val control get() = compose.onNodeWithTag("switch")

    @Test fun tapCommitsOnceAndExposesSwitchStateAndMinimumTarget() {
        content { Control() }
        control.assertIsOff().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performTouchInput { click() }.assertIsOn()
        compose.runOnIdle { assertEquals(listOf(true), changes) }
    }

    @Test fun dragReturningBelowThresholdDoesNotToggle() {
        content { Control() }
        control.performTouchInput {
            down(Offset(width / 6f, centerY)); moveTo(Offset(width * 5f / 6f, centerY), 200); moveTo(Offset(width / 6f, centerY), 200); up()
        }.assertIsOff()
        compose.runOnIdle { assertEquals(emptyList<Boolean>(), changes) }
    }

    @Test fun rtlDragMovesFromRightOffToLeftOn() {
        content(rtl = true) { Control() }
        control.performTouchInput { swipe(Offset(width * 5f / 6f, centerY), Offset(width / 6f, centerY), 300) }.assertIsOn()
        compose.runOnIdle { assertEquals(listOf(true), changes) }
    }

    @Test fun externalUpdateDuringDragCancelsStaleCommit() {
        content { Control() }
        control.performTouchInput { down(Offset(width / 6f, centerY)); moveTo(Offset(width * 5f / 6f, centerY), 200) }
        compose.runOnIdle { checked.value = true }
        control.performTouchInput { moveTo(Offset(width / 6f, centerY), 200); up() }.assertIsOn()
        compose.runOnIdle { assertEquals(emptyList<Boolean>(), changes) }
    }

    @Test fun keyboardActivationCommitsOnce() {
        lateinit var inputMode: InputModeManager
        content {
            inputMode = LocalInputModeManager.current
            Control()
        }
        compose.runOnIdle { assertTrue(inputMode.requestInputMode(InputMode.Keyboard)) }
        control.performSemanticsAction(SemanticsActions.RequestFocus) { it() }.assertIsFocused()
        control.performKeyInput { pressKey(Key.Spacebar) }.assertIsOn()
        compose.runOnIdle { assertEquals(listOf(true), changes) }
    }

    @Test fun missingHostAndClassicStyleUseMaterialInteraction() {
        content(host = false) { Control() }
        control.performClick().assertIsOn()
        compose.runOnIdle { style.value = UiStyle.Classic }
        control.performClick().assertIsOff()
        compose.runOnIdle { assertEquals(listOf(true, false), changes) }
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun thumbCrossfadesDuringBothRiseAndFall() {
        content { Control() }
        fun whiteness() = android.graphics.Color.green(control.captureToImage().asAndroidBitmap().getPixel(23, 24))
        val rest = whiteness()
        compose.mainClock.autoAdvance = false
        control.performTouchInput { down(center) }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(64)
        val rising = whiteness()
        compose.mainClock.advanceTimeBy(800)
        val held = whiteness()
        control.performTouchInput { cancel() }
        compose.runOnIdle { }
        compose.mainClock.advanceTimeBy(64)
        val lowering = whiteness()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("resting thumb is opaque", 255, rest)
        assertTrue("rise has a visible intermediate opacity", rising in 20..240)
        assertTrue("held lens reveals its red backdrop", held < rising)
        assertTrue("fall progressively restores the solid thumb", lowering > held && lowering < 250)
        assertEquals("settled thumb restores the original opaque fill", rest, whiteness())
    }

    private lateinit var scroll: ScrollableState
    private lateinit var scrollOffset: () -> Int
    private lateinit var scope: CoroutineScope
    private lateinit var fling: FlingBehavior

    private fun showInPage(parent: Modifier = Modifier, lazy: Boolean = false) {
        content {
            scope = rememberCoroutineScope()
            fling = ScrollableDefaults.flingBehavior()
            val page = parent.size(320.dp, 400.dp)
            if (lazy) {
                val list = rememberLazyListState(initialFirstVisibleItemScrollOffset = 300)
                scroll = list
                scrollOffset = { list.firstVisibleItemScrollOffset }
                LazyColumn(page.glassSwitchScrollParent(list), state = list) {
                    item { Spacer(Modifier.height(400.dp)) }
                    item { Control() }
                    item { Spacer(Modifier.height(1200.dp)) }
                }
            } else {
                val state = rememberScrollState(initial = 300)
                scroll = state
                scrollOffset = { state.value }
                Column(page.glassSwitchScrollParent(state).verticalScroll(state)) {
                    Spacer(Modifier.height(400.dp))
                    Control()
                    Spacer(Modifier.height(1200.dp))
                }
            }
        }
        compose.mainClock.autoAdvance = false
    }

    @Test fun parentInterceptingTheWholeSequencePreventsToggle() {
        var consumed = 0
        showInPage(Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                        it.consume()
                        consumed++
                    }
                }
            }
        })
        control.performTouchInput { click() }
        compose.mainClock.advanceTimeBy(32)
        control.assertIsOff()
        compose.runOnIdle {
            assertTrue(consumed >= 2)
            assertTrue(changes.isEmpty())
        }
    }

    @Test fun repeatedQuickTapsToggleWithoutWaitingForTheLens() {
        showInPage()
        repeat(3) { index ->
            control.performTouchInput { down(center); advanceEventTime(16); up() }
            compose.mainClock.advanceTimeBy(32)
            compose.runOnIdle {
                assertEquals("quick tap $index must toggle once", index % 2 == 0, checked.value)
                assertEquals(index + 1, changes.size)
                assertEquals(300, scrollOffset())
            }
        }
    }

    private fun pressDuringFling(lazy: Boolean = false) {
        showInPage(lazy = lazy)
        compose.runOnIdle {
            scope.launch { scroll.scroll(MutatePriority.Default) { with(fling) { performFling(800f) } } }
        }
        compose.mainClock.advanceTimeBy(64)
        compose.runOnIdle {
            assertTrue("fixture must have moved", scrollOffset() > 300)
            assertTrue("press must arrive during an active fling", scroll.isScrollInProgress)
        }
        control.performTouchInput { down(Offset(width * .2f, centerY)) }
        compose.mainClock.advanceTimeByFrame()
    }

    @Test fun quickTapDuringLazyListFlingTogglesOnce() {
        pressDuringFling(lazy = true)
        control.performTouchInput { advanceEventTime(16); up() }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertEquals(listOf(true), changes) }
    }

    @Test fun heldPressDuringFlingDoesNotToggle() {
        pressDuringFling()
        control.performTouchInput { advanceEventTime(1000); up() }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertTrue(changes.isEmpty()) }
    }

    @Test fun cancelledPressDuringFlingDoesNotToggle() {
        pressDuringFling()
        control.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(32)
        control.assertIsOff()
        compose.runOnIdle { assertTrue(changes.isEmpty()) }
    }

    @Test fun dragDuringFlingCannotBecomeATapWhenItReturnsToTheStart() {
        pressDuringFling()
        control.performTouchInput {
            moveBy(Offset(width * .6f, 0f))
            moveBy(Offset(-width * .6f, 0f))
            up()
        }
        compose.mainClock.advanceTimeBy(32)
        control.assertIsOff()
        compose.runOnIdle { assertTrue(changes.isEmpty()) }
    }

    @Test fun quickTapStopsFlingAndTogglesWithTheSamePress() {
        pressDuringFling()
        val frozen = compose.runOnIdle { scrollOffset() }
        control.performTouchInput { advanceEventTime(16); up() }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle {
            assertEquals("the press that stops the fling also operates the switch once", listOf(true), changes)
            assertEquals("the page must remain where the press stopped it", frozen, scrollOffset())
        }
    }

    // 以下用例由整行 toggleable 持有点击,对应提醒页写库期间先禁用、随后回显的流程。
    private val pendingTarget = mutableStateOf<Boolean?>(null)
    private val rowInteractions = MutableInteractionSource()
    private val row get() = compose.onNodeWithTag("row")

    private fun showInRow(writeDelayMillis: Long = 0L, acceptWrite: Boolean = true, enabled: Boolean = true, inPage: Boolean = false) {
        content {
            val pending = pendingTarget.value != null
            LaunchedEffect(pendingTarget.value) {
                val target = pendingTarget.value ?: return@LaunchedEffect
                delay(writeDelayMillis)
                if (acceptWrite) {
                    checked.value = target
                    // The database can emit before pending clears.
                    delay(32L)
                }
                pendingTarget.value = null
            }
            Row(Modifier.then(if (inPage) Modifier.verticalScroll(rememberScrollState()) else Modifier).testTag("row").toggleable(
                value = checked.value, enabled = enabled && !pending, role = Role.Switch,
                interactionSource = rowInteractions, indication = null,
                onValueChange = { target ->
                    changes += target
                    if (writeDelayMillis == 0L) checked.value = target else pendingTarget.value = target
                },
            )) {
                // A press here belongs to the parent, outside the switch hit box.
                Box(Modifier.width(40.dp).height(48.dp))
                GlassSwitch(
                    checked = checked.value, onCheckedChange = null, enabled = enabled && !pending,
                    interactionSource = rowInteractions, modifier = Modifier.testTag("switch"),
                    thumbContent = { Box(Modifier.fillMaxSize().testTag("thumb")) { Text("thumb") } },
                )
            }
        }
    }

    private fun thumb(): Rect = compose.onNodeWithTag("thumb", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun assertLifted(message: String, thumb: Rect) =
        assertTrue("$message: $thumb", thumb.width > 55f && thumb.height > 34f)

    @Test fun nullCallbackLeavesTouchAndSemanticActionToParent() {
        showInRow()
        compose.onNodeWithTag("switch", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick)).performTouchInput { click() }
        row.assertIsOn()
        compose.runOnIdle { assertEquals(listOf(true), changes) }
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
    }

    @Test fun parentTapKeepsItsLiftAcrossPendingDisableAndDelayedControlledEcho() {
        // A scrolling parent withholds the press until up, so press, release and disable arrive together.
        showInRow(writeDelayMillis = 120L, inPage = true)
        compose.mainClock.autoAdvance = false
        val rest = thumb()
        row.performTouchInput { click(Offset(8.dp.toPx(), centerY)) }
        var tallest = rest
        repeat(6) {
            compose.mainClock.advanceTimeByFrame()
            thumb().let { if (it.width > tallest.width) tallest = it }
        }
        row.assertIsOff().assertIsNotEnabled()
        assertLifted("accepted parent tap must start its lens before the delayed database echo", tallest)
        compose.mainClock.advanceTimeBy(48L)
        row.assertIsOn().assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(1_000L)
        row.assertIsOn()
        assertEquals(rest.width, thumb().width, 1f)
        assertTrue(thumb().center.x > rest.center.x + 20f)
        assertEquals(listOf(true), changes)
    }

    @Test fun cancelledParentPressLowersWithoutCommitting() {
        showInRow()
        compose.mainClock.autoAdvance = false
        val rest = thumb()
        row.performTouchInput { down(Offset(8.dp.toPx(), centerY)) }
        compose.mainClock.advanceTimeBy(240L)
        assertLifted("cancel regression must start from a raised parent lens", thumb())
        val foreign = PressInteraction.Press(Offset.Zero)
        compose.runOnIdle { assertTrue(rowInteractions.tryEmit(PressInteraction.Release(foreign))) }
        compose.mainClock.advanceTimeBy(240L)
        assertLifted("another press's release must not end this one", thumb())
        row.performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(1_000L)
        row.assertIsOff()
        assertEquals(rest.width, thumb().width, 1f)
        assertEquals(rest.center.x, thumb().center.x, 1f)
        assertEquals(emptyList<Boolean>(), changes)
    }

    @Test fun failedParentSaveRollsBackAfterPendingClears() {
        showInRow(writeDelayMillis = 120L, acceptWrite = false)
        compose.mainClock.autoAdvance = false
        val rest = thumb()
        row.performTouchInput { click(Offset(8.dp.toPx(), centerY)) }
        compose.mainClock.advanceTimeBy(96L)
        row.assertIsOff().assertIsNotEnabled()
        assertLifted("an accepted tap must rise before its save fails", thumb())
        compose.mainClock.advanceTimeBy(1_000L)
        row.assertIsOff().assertIsEnabled()
        assertEquals(rest.width, thumb().width, 1f)
        assertEquals(rest.center.x, thumb().center.x, 1f)
        assertEquals(listOf(true), changes)
    }

    @Test fun disabledParentRejectsTouchAndForeignPressWithoutLifting() {
        showInRow(enabled = false)
        compose.mainClock.autoAdvance = false
        val rest = thumb()
        row.assertIsNotEnabled().performTouchInput { click(Offset(8.dp.toPx(), centerY)) }
        compose.runOnIdle { assertTrue(rowInteractions.tryEmit(PressInteraction.Press(Offset.Zero))) }
        compose.mainClock.advanceTimeBy(240L)
        assertEquals(rest.width, thumb().width, 1f)
        assertEquals(rest.height, thumb().height, 1f)
        assertEquals(rest.center.x, thumb().center.x, 1f)
        row.assertIsOff().assertIsNotEnabled()
        assertEquals(emptyList<Boolean>(), changes)
    }
}
