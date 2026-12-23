package com.lingion.sleepy.ui.component.liquidglass

import android.view.Window
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import com.lingion.sleepy.ui.theme.LocalDarkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GlassModalScrimTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dialogDimFollowsTheThemeAndIsRestoredWhenGlassOrTheDialogLeaves() {
        val shown = mutableStateOf(true)
        val glass = mutableStateOf(false)
        val dark = mutableStateOf(false)
        lateinit var window: Window
        compose.setContent {
            CompositionLocalProvider(LocalDarkTheme provides dark.value) {
                if (shown.value) Dialog(onDismissRequest = {}) {
                    window = (LocalView.current.parent as DialogWindowProvider).window
                    GlassDialogScrim(glass.value)
                    Box(Modifier.size(80.dp))
                }
            }
        }
        fun assertDim(expected: Float) = compose.runOnIdle { assertEquals(expected, window.attributes.dimAmount, 0f) }
        compose.runOnIdle { window.setDimAmount(0.71f); glass.value = true }
        assertDim(0.2f)
        compose.runOnIdle { dark.value = true }
        assertDim(0.48f)
        compose.runOnIdle { glass.value = false }
        assertDim(0.71f)
        compose.runOnIdle { glass.value = true }
        assertDim(0.48f)
        compose.runOnIdle { shown.value = false }
        assertDim(0.71f)
    }

    @Test fun onlyAnUnspecifiedGlassSheetScrimUsesTheNativeFit() {
        val material = Color.Black.copy(alpha = 0.32f)
        for (dark in listOf(false, true)) {
            assertEquals(Color.Black.copy(alpha = if (dark) 0.48f else 0.2f),
                glassModalScrimColor(Color.Unspecified, true, dark, material))
            assertEquals(material, glassModalScrimColor(Color.Unspecified, false, dark, material))
            // Explicit caller values, including transparent and the Material default itself, win.
            for (requested in listOf(Color.Transparent, material, Color.Red.copy(alpha = 0.6f)))
                assertEquals(requested, glassModalScrimColor(requested, true, dark, material))
        }
    }
}
