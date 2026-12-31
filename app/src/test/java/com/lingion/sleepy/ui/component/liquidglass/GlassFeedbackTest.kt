package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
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
        lateinit var state: TimePickerState
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        SleepyGlasmioPageHost {
                            state = rememberTimePickerState(initialHour = 12, initialMinute = 37, is24Hour = true)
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
