package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.component.SleepyMessages
import com.lingion.sleepy.ui.component.SleepyMessagesPopup
import com.lingion.sleepy.ui.component.TimePickerField
import com.lingion.sleepy.ui.component.rememberSleepyMessages
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-mdpi")
class GlassFeedbackTest {
    @get:Rule val compose = createComposeRule()

    @Test fun popupOnlyCapturesThePageWhileItsMessageIsVisible() {
        lateinit var host: GlassHostState
        lateinit var messages: SleepyMessages
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    host = rememberGlassHostState()
                    GlassHost(state = host) {
                        messages = rememberSleepyMessages()
                        SleepyMessagesPopup(messages)
                    }
                }
            }
        }
        compose.runOnIdle {
            assertFalse(host.needsScene)
            messages.show("Saved")
        }
        compose.onNodeWithText("Saved").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(host.needsScene)
            messages.host.currentSnackbarData!!.dismiss()
        }
        compose.onNodeWithText("Saved").assertDoesNotExist()
        compose.runOnIdle {
            assertFalse(host.needsScene)
            assertTrue(host.activeBands.isEmpty())
        }
    }

    @Test fun queuedMessagesKeepActionsAndDismissalAcrossStyleChanges() {
        val host = SnackbarHostState()
        val style = mutableStateOf(UiStyle.Classic)
        val results = mutableListOf<SnackbarResult>()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides style.value) {
                    GlassHost {
                        GlassSnackbarHost(host, Modifier.width(280.dp))
                        LaunchedEffect(host) {
                            results += host.showSnackbar("First", "Undo", duration = SnackbarDuration.Indefinite)
                            results += host.showSnackbar("Second", withDismissAction = true, duration = SnackbarDuration.Indefinite)
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("First").assertIsDisplayed()
        val first = compose.runOnIdle { host.currentSnackbarData }
        compose.runOnIdle { style.value = UiStyle.LiquidGlass }
        compose.runOnIdle { assertSame(first, host.currentSnackbarData) }
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Second").assertIsDisplayed()
        compose.onNode(hasClickAction()).performClick()
        compose.runOnIdle {
            assertNull(host.currentSnackbarData)
            assertEquals(listOf(SnackbarResult.ActionPerformed, SnackbarResult.Dismissed), results)
        }
    }

    @Test fun messageBlocksTheControlBelowWhileItsActionStillWorks() {
        var taps = 0
        val host = SnackbarHostState()
        var result: SnackbarResult? = null
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        Box(Modifier.fillMaxSize().clickable { taps++ })
                        GlassSnackbarHost(host)
                        LaunchedEffect(host) {
                            result = host.showSnackbar("Saved", "Undo", duration = SnackbarDuration.Indefinite)
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Saved").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(0, taps)
            assertNull(result)
        }
        compose.onNodeWithText("Undo").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(0, taps)
            assertEquals(SnackbarResult.ActionPerformed, result)
        }
    }

    @Test fun queuedWheelTapsBlockConfirmationEvenBeforeScrollingStarts() {
        lateinit var state: SleepyTimePickerState
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        state = rememberSleepyTimePickerState(12, 37)
                        GlassTimePicker(state)
                    }
                }
            }
        }
        val picked = mutableListOf<String>()
        compose.runOnIdle {
            // Hold the dispatch queue so the check runs in the gap between tap and animation.
            val queue = ArrayDeque<Runnable>()
            val dispatcher = Executor { queue.addLast(it) }.asCoroutineDispatcher()
            val hourScope = CoroutineScope(dispatcher)
            val minuteScope = CoroutineScope(dispatcher)
            state.selectPage(hourScope, checkNotNull(state.hours), 13)
            state.selectPage(minuteScope, checkNotNull(state.minutes), 38)
            assertFalse(state.canConfirm)
            state.confirm { picked += it }
            assertTrue(picked.isEmpty())
            hourScope.cancel()
            queue.removeFirst().run()
            assertFalse(state.canConfirm)
            minuteScope.cancel()
            while (queue.isNotEmpty()) queue.removeFirst().run()
            assertTrue(state.canConfirm)
        }
        compose.onNodeWithText("13").performClick()
        compose.runOnIdle {
            state.confirm { picked += it }
            assertEquals(listOf("13:37"), picked)
        }
    }

    @Test fun immediateConfirmationDuringOverlappingFlingsCannotSaveAnOldOrPartialTime() {
        val app = RuntimeEnvironment.getApplication()
        val picked = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        TimePickerField("03:07", { picked += it }, "Time", Modifier.testTag("field"))
                    }
                }
            }
        }
        val field = compose.onNodeWithTag("field")
        field.performTouchInput { swipeRight() }
        compose.onNodeWithTag("glass-time-wheels").assertDoesNotExist()
        field.performTouchInput { click() }
        val wheels = compose.onNodeWithTag("glass-time-wheels").assertIsDisplayed()
        val ok = compose.onNodeWithText(app.getString(R.string.ok))
        compose.mainClock.autoAdvance = false
        wheels.performTouchInput {
            swipe(Offset(width * .25f, height * .85f), Offset(width * .25f, height * .25f), 100L)
            swipe(Offset(width * .75f, height * .85f), Offset(width * .75f, height * .25f), 100L)
        }
        ok.performTouchInput { click() }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { assertTrue(picked.isEmpty()) }
        ok.assertIsNotEnabled()
        compose.mainClock.autoAdvance = true
        ok.assertIsEnabled().performClick()
        compose.runOnIdle {
            val (h, m) = picked.single().split(":").map { it.toInt() }
            assertTrue("hour was lost", h in 4..23)
            assertTrue("minute was lost", m in 8..59)
        }
    }

    @Test fun cancellingTimeEditDiscardsDraftAndReopeningUsesCurrentValue() {
        val app = RuntimeEnvironment.getApplication()
        val picked = mutableListOf<String>()
        val value = mutableStateOf("12:37")
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        SleepyGlasmioPageHost {
                            TimePickerField(value.value, { picked += it }, "Time", Modifier.testTag("field"))
                        }
                    }
                }
            }
        }
        val field = compose.onNodeWithTag("field")
        field.performTouchInput { click() }
        compose.onNodeWithTag("glass-time-wheels").performTouchInput {
            swipe(Offset(width * .25f, height * .72f), Offset(width * .25f, height * .42f), 450L)
        }
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
        compose.runOnIdle {
            assertTrue(picked.isEmpty())
            value.value = "23:59"
        }
        field.performTouchInput { click() }
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        compose.runOnIdle { assertEquals(listOf("23:59"), picked) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun eachTimeWheelChangesOnlyItsOwnFieldAndPreservesMinutePrecision() {
        lateinit var state: SleepyTimePickerState
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        SleepyGlasmioPageHost {
                            state = rememberSleepyTimePickerState(initialHour = 12, initialMinute = 37)
                            GlassTimePicker(state)
                        }
                    }
                }
            }
        }
        val picker = compose.onNodeWithTag("glass-time-wheels")
        fun scroll(fraction: Float) {
            picker.performTouchInput {
                swipe(Offset(width * fraction, height * .72f), Offset(width * fraction, height * .42f), 450L)
            }
            compose.mainClock.advanceTimeBy(1500)
            compose.waitForIdle()
        }
        scroll(.25f)
        val hour = compose.runOnIdle {
            assertEquals(37, state.minute)
            assertTrue(state.hour in 13..23)
            state.hour
        }
        scroll(.75f)
        compose.runOnIdle {
            assertEquals(hour, state.hour)
            assertTrue(state.minute in 38..59)
        }
    }
}
