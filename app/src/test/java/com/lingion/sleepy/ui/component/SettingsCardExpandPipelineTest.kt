package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsCardExpandPipelineTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tappingHeaderExpandsAndCollapsesContent() {
        compose.setContent {
            SleepyThemeProvider {
                var expanded by remember { mutableStateOf(false) }
                SettingsCard(title = "Options", expanded = expanded, onToggle = { expanded = !expanded }) {
                    Box(Modifier.size(24.dp).testTag("card-content"))
                }
            }
        }

        val content = compose.onNodeWithTag("card-content")
        val header = compose.onNodeWithText("Options")
        content.assertDoesNotExist()
        header.performClick()
        content.assertIsDisplayed()
        header.performClick()
        content.assertDoesNotExist()
    }
}
