package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import com.lingion.sleepy.ui.component.liquidglass.GlassSlider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Render Material sliders and their original-value markers, comparing pixel centers.
 * The 12px row crosses the 44dp Material handle above its 16dp rail at density 2.
 * Cases retain continuous/discrete values, endpoints and off-center values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class SingleSliderGhostGeometryTest {

    @get:Rule val compose = createComposeRule()

    private data class Case(
        val name: String,
        val value: Float,
        val start: Float,
        val end: Float,
        val steps: Int,
    )

    private val cases = listOf(
        Case("cont-lo", 4f, 4f, 20f, 0),
        Case("cont-mid", 12f, 4f, 20f, 0),
        Case("cont-hi", 20f, 4f, 20f, 0),
        Case("step-lo", -1f, -1f, 1f, 19),
        Case("step-q", -0.6f, -1f, 1f, 19),
        Case("step-mid", 0f, -1f, 1f, 19),
        Case("step-hi", 1f, -1f, 1f, 19),
        Case("s11-mid", 1.0f, 0.7f, 1.3f, 11),
    )

    @androidx.compose.runtime.Composable
    private fun sample(tag: String, case: Case, value: Float, initial: Float? = null) {
        Box(Modifier.size(width = 360.dp, height = 48.dp).testTag(tag)) {
            GlassSlider(value, {}, modifier = Modifier.fillMaxWidth(), valueRange = case.start..case.end,
                steps = case.steps, initialValue = initial)
        }
    }

    @Test fun originalValueAlignsWithTheMaterialThumbAcrossStopsAndEndpoints() {
        val selected = mutableStateOf(cases.first())
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                val case = selected.value
                val away = if (case.value == case.start) case.end else case.start
                key(case.name) {
                    Column {
                        sample("thumb", case, case.value)
                        sample("plain", case, away)
                        sample("with-marker", case, away, initial = case.value)
                    }
                }
            }
        }
        for (case in cases) {
            compose.runOnIdle { selected.value = case }
            fun image(tag: String) = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
            val thumb = image("thumb")
            val plain = image("plain")
            val marked = image("with-marker")
            val y = 12 // At xhdpi this row intersects the Material thumb above the track.
            val background = (0 until thumb.width).groupingBy { thumb.getPixel(it, 1) }.eachCount().maxBy { it.value }.key
            val thumbColumns = (0 until thumb.width).filter { thumb.getPixel(it, y) != background }
            val markerColumns = (0 until plain.width).filter { marked.getPixel(it, y) != plain.getPixel(it, y) }
            check(thumbColumns.isNotEmpty() && markerColumns.isNotEmpty()) { "Missing handle or marker for ${case.name}" }
            val thumbCenter = (thumbColumns.first() + thumbColumns.last()) / 2f
            val markerCenter = (markerColumns.first() + markerColumns.last()) / 2f
            assertEquals(case.name, thumbCenter, markerCenter, 2f)
        }
    }
}
