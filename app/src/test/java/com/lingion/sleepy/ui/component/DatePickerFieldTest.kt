package com.lingion.sleepy.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class DatePickerFieldTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pickerOpensOnTheCurrentFieldValue() {
        val app = RuntimeEnvironment.getApplication()
        val picked = mutableListOf<String>()
        compose.setContent {
            MaterialTheme { DatePickerField(value = "2026-03-05", onValueChange = { picked += it }, label = "date") }
        }
        compose.onNodeWithContentDescription(app.getString(R.string.select_date)).performClick()
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        assertEquals(listOf("2026-03-05"), picked)
    }

    @Test fun confirmStaysDisabledUntilADateIsSelected() {
        val app = RuntimeEnvironment.getApplication()
        compose.setContent {
            MaterialTheme { DatePickerField(value = "", onValueChange = {}, label = "date") }
        }
        compose.onNodeWithContentDescription(app.getString(R.string.select_date)).performClick()
        compose.onNodeWithText(app.getString(R.string.ok)).assertIsNotEnabled()
    }
}
