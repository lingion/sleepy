package com.lingion.sleepy.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioTypeScale
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** On Android 12–13, SFCompose glyph bounds use AndroidX's native path iterator. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 31, maxSdkVersion = 33)
class GlasmioSettingsDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun glassSettingsDisclosureAndClick() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        SleepyGlasmioTypeScale {
                            check(SettingsLayout.isGlasmioSettings)
                            SettingsGroupedList {
                                SettingsListRow(title = "Appearance", onClick = { clicks++ })
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("settings-disclosure", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Appearance").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
