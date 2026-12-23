package com.lingion.sleepy.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.ui.component.liquidglass.GlassTextButton
import com.lingion.sleepy.util.AppPrefs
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
@Config(sdk = [35])
class UiStyleLiveSwitchTest {
    @get:Rule val compose = createComposeRule()

    /** 切样式和切深浅都不能重挂载, 否则丢编辑草稿; 深浅切换须有中间色而不是硬切。 */
    @Test fun styleAndDarkSwitchesKeepEditingStateAndDarkFades() {
        val context: Context = ApplicationProvider.getApplicationContext()
        AppPrefs.setUiStyle(context, UiStyle.Classic)
        var mounts = 0
        var observed = UiStyle.Classic
        var surface = Color.Unspecified
        val dark = mutableStateOf(false)
        compose.setContent {
            SleepyThemeProvider(darkTheme = dark.value, themeKey = "default") {
                observed = LocalUiStyle.current
                surface = MaterialTheme.colorScheme.surface
                LaunchedEffect(Unit) { mounts++ }
                var draft by rememberSaveable { mutableStateOf("original") }
                Column {
                    Text(draft)
                    GlassTextButton(onClick = { draft = "unsaved edit" }) { Text("Edit") }
                }
            }
        }
        compose.onNodeWithText("Edit").performClick()
        for (style in listOf(UiStyle.LiquidGlass, UiStyle.Classic)) {
            compose.runOnIdle { AppPrefs.setUiStyle(context, style) }
            compose.waitUntil { observed == style }
            compose.onNodeWithText("unsaved edit").assertExists()
        }

        fun switchDark(value: Boolean): Color {
            dark.value = value
            repeat(5) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val middle = surface
            compose.mainClock.advanceTimeBy(1500)
            compose.waitForIdle()
            return middle
        }
        val light = surface
        compose.mainClock.autoAdvance = false
        val middle = switchDark(true)
        assertNotEquals("中间帧仍是旧色", light, middle)
        assertNotEquals("中间帧已是终色", surface, middle)
        assertNotEquals("暗色终态没有换色", light, surface)
        switchDark(false)
        assertEquals("往返后复现亮色", light, surface)
        compose.onNodeWithText("unsaved edit").assertExists()
        assertEquals("全程只挂载一次", 1, mounts)
    }
}
