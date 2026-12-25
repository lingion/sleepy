package com.lingion.sleepy.ui.screen.mine

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 草稿有改动时返回必须先确认, 没改动时直接返回。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CustomThemeEditorDiscardTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var backCount = 0

    private fun show() = compose.setContent {
        SleepyThemeProvider(darkTheme = false, themeKey = "default") {
            CustomThemeEditorScreen(
                editing = null,
                nextThemeNumber = 1,
                onBack = { backCount++ },
                onSaved = {},
                onDeleted = {},
            )
        }
    }

    private fun clickBack() =
        compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()

    @Test fun untouchedDraftLeavesImmediately() {
        show()
        clickBack()
        compose.runOnIdle { assertEquals(1, backCount) }
    }

    @Test fun editedDraftAsksBeforeDiscarding() {
        show()
        compose.onNode(hasSetTextAction()).performTextReplacement("changed")
        clickBack()
        compose.onNodeWithText(context.getString(R.string.theme_editor_discard_title)).assertExists()
        compose.runOnIdle { assertEquals(0, backCount) }
        compose.onNodeWithText(context.getString(R.string.theme_editor_discard_action)).performClick()
        compose.runOnIdle { assertEquals(1, backCount) }
    }
}
