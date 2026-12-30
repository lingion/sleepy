package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w420dp-h800dp-mdpi")
class GlassTextFieldTest {
    @get:Rule val compose = createComposeRule()
    private val input get() = compose.onNodeWithTag("input")
    private val modifier = Modifier.width(220.dp).testTag("input")

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                GlassHost { Column { content() } }
            }
        }
    }

    @Test fun focusAndValidationChangeTheBackingWithoutMovingTheEditor() {
        val error = mutableStateOf(false)
        val value = mutableStateOf("")
        show {
            GlassTextField(
                value.value, { value.value = it }, modifier,
                label = { Text("Duration") }, suffix = { Text("min") },
                supportingText = { Text("1–120") }, singleLine = true, isError = error.value,
            )
        }
        fun color() = input.captureToImage().asAndroidBitmap().getPixel(110, 32)
        val bounds = input.fetchSemanticsNode().boundsInRoot
        val idle = color()
        input.performClick().performTextInput("45")
        input.assertIsFocused()
        val focused = color()
        assertNotEquals(idle, focused)
        compose.runOnIdle { error.value = true }
        input.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        assertNotEquals(focused, color())
        assertEquals(bounds, input.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("1–120", useUnmergedTree = true).assertIsDisplayed()
        assertEquals("45", value.value)
    }

    @Test fun passwordAndImeActionStillUseTheOnlyEditor() {
        val value = mutableStateOf("")
        var submits = 0
        show {
            GlassTextField(
                value.value, { value.value = it }, modifier,
                label = { Text("Password") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submits++ }),
                visualTransformation = PasswordVisualTransformation(),
            )
        }
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        input.performClick().performTextInput("abc")
        input.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)).performImeAction()
        assertEquals("abc", value.value)
        assertEquals(1, submits)
    }

    @Test fun multilineNotesRetainLineBreaksAndDisabledInputsStayDisabled() {
        val value = mutableStateOf("")
        show {
            GlassTextField(value.value, { value.value = it }, modifier, minLines = 2, maxLines = 4)
            GlassTextField("08:00", {}, Modifier.testTag("time"), enabled = false, singleLine = true)
        }
        input.performTextInput("one\ntwo")
        assertEquals("one\ntwo", value.value)
        compose.onNodeWithTag("time").assertIsNotEnabled().assertTextContains("08:00")
    }
}
