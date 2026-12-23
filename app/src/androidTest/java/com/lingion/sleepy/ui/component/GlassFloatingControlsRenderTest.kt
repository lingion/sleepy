package com.lingion.sleepy.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lingion.sleepy.ui.component.liquidglass.*
import com.lingion.sleepy.ui.theme.LocalDarkTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real renderer assertions keep sampled frames and geometry in memory. */
@RunWith(AndroidJUnit4::class)
class GlassFloatingControlsRenderTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var surface: OpticalCaptureWindow

    private fun capture(): Bitmap {
        compose.waitForIdle()
        return surface.capture()
    }

    private fun labelInkWidth(bitmap: Bitmap): Int {
        val bounds = compose.onNodeWithText("For You").fetchSemanticsNode().boundsInRoot
        val origin = surface.origin()
        var left = bitmap.width
        var right = -1
        for (y in (bounds.top.toInt() + origin[1] - 24).coerceAtLeast(0) until
            (bounds.bottom.toInt() + origin[1] + 24).coerceAtMost(bitmap.height)) {
            for (x in (bounds.left.toInt() + origin[0] - 24).coerceAtLeast(0) until
                (bounds.right.toInt() + origin[0] + 24).coerceAtMost(bitmap.width)) {
                val color = bitmap.getPixel(x, y)
                if (android.graphics.Color.red(color) < 100 && android.graphics.Color.green(color) < 100 &&
                    android.graphics.Color.blue(color) < 100) {
                    left = minOf(left, x)
                    right = maxOf(right, x)
                }
            }
        }
        assertTrue("fixture must contain visible label ink", right >= left)
        return right - left + 1
    }

    private fun showControls(opticalPattern: State<Boolean> = mutableStateOf(false)) {
        compose.setContent {
            ObserveCaptureWindow { surface = it }
            var selected by remember { mutableIntStateOf(0) }
            var checked by remember { mutableStateOf(true) }
            var value by remember { mutableFloatStateOf(.55f) }
            val background = Color(0xFFF3F7F8)
            MaterialTheme(colorScheme = lightColorScheme()) {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass, LocalDarkTheme provides false) {
                    GlassHost(modifier = Modifier.fillMaxSize(), background = background) {
                        GlassBackground(depth = 0f, modifier = Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().background(background).drawBehind {
                            if (opticalPattern.value) {
                                val stripe = 6.dp.toPx()
                                var x = 0f
                                var index = 0
                                while (x < size.width) {
                                    drawRect(if (index++ % 2 == 0) Color.Black else Color.White,
                                        Offset(x, 0f), Size(stripe, size.height))
                                    x += stripe
                                }
                            }
                            })
                        }
                        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            Text("Toggle", color = MaterialTheme.colorScheme.onSurface)
                            GlassSwitch(checked, { checked = it }, Modifier.testTag("toggle"),
                                thumbContent = { Box(Modifier.fillMaxSize().testTag("switch-lens")) },
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759),
                                    checkedThumbColor = Color.White, uncheckedThumbColor = Color.White))
                            Spacer(Modifier.height(8.dp))
                            Text("Tab", color = MaterialTheme.colorScheme.onSurface)
                            SegmentedSwitcher(listOf(0 to "For You", 1 to "Library"), selected, { selected = it }, Modifier.width(224.dp).testTag("tabs"))
                            Spacer(Modifier.height(8.dp))
                            Text("Slider", color = MaterialTheme.colorScheme.onSurface)
                            GlassSlider(value, { value = it }, Modifier.fillMaxWidth().testTag("slider"), initialValue = .55f, thumbColor = Color(0xFF59A9EB))
                        }
                    }
                }
            }
        }
    }

    @Test fun motionFramesShowProgressiveLiftJellyAndRainbowEdges() {
        val opticalPattern = mutableStateOf(false)
        showControls(opticalPattern)
        compose.mainClock.autoAdvance = false
        fun advance(ms: Int) {
            repeat(ms / 16) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
            }
        }
        for ((control, rootTag, lensTag) in listOf(
            Triple("tab", "tabs", "segment-thumb"),
            Triple("toggle", "toggle", "switch-lens"),
            Triple("slider", "slider", "glass-slider-end"),
        )) {
            val node = compose.onNodeWithTag(rootTag)
            val lens = compose.onNodeWithTag(lensTag, true)
            val rest = lens.getUnclippedBoundsInRoot()
            val restHeight = (rest.bottom - rest.top).value
            node.performTouchInput {
                down(Offset(width * when (control) { "tab" -> .25f; "slider" -> .55f; else -> .67f }, centerY))
            }
            for (frame in 0..20) {
                advance(16)
                if (frame == 9) {
                    val height = lens.getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
                    assertTrue("$control must have an intermediate rising frame", height > restHeight + 2f)
                }
            }
            advance(320)
            val full = lens.getUnclippedBoundsInRoot()
            val fullWidth = (full.right - full.left).value
            if (control == "tab") {
                // Black/white scene gives RGB dispersion an achromatic high-contrast source.
                // A pale gray track alone cannot produce saturated channel differences.
                compose.runOnUiThread { opticalPattern.value = true }
                advance(32)
                val held = capture()
                try {
                    val bounds = node.fetchSemanticsNode().boundsInRoot
                    val origin = surface.origin()
                    var colored = 0
                    for (y in (bounds.top.toInt() + origin[1] - 24).coerceAtLeast(0) until
                        (bounds.bottom.toInt() + origin[1] + 24).coerceAtMost(held.height)) {
                        for (x in bounds.left.toInt().coerceAtLeast(0) until bounds.right.toInt().coerceAtMost(held.width)) {
                            val pixel = held.getPixel(x, y)
                            val channels = listOf(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel), android.graphics.Color.blue(pixel))
                            if (channels.max() - channels.min() > 65) colored++
                        }
                    }
                    assertTrue("achromatic scene must produce actual RGB edge separation, pixels=$colored", colored > 10)
                } finally { held.recycle() }
                compose.runOnUiThread { opticalPattern.value = false }
                advance(32)
            }
            var widest = fullWidth
            for (frame in 1..15) {
                val fraction = frame / 15f
                node.performTouchInput {
                    val x = when (control) {
                        "tab" -> .25f + .5f * fraction
                        "slider" -> .55f + .3f * fraction
                        else -> .67f - .5f * fraction
                    }
                    moveTo(Offset(width * x, centerY), 16)
                }
                advance(16)
                val bounds = lens.getUnclippedBoundsInRoot()
                widest = maxOf(widest, (bounds.right - bounds.left).value)
            }
            assertTrue("$control must stretch while moving: held=$fullWidth moving=$widest", widest > fullWidth * 1.015f)
            node.performTouchInput { up() }
            for (frame in 0..30) {
                advance(32)
            }
            val finalHeight = lens.getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
            assertEquals("$control must return to its resting height", restHeight, finalHeight, 1f)
        }
        compose.mainClock.autoAdvance = true
    }

    @Test fun heldTabMagnifiesItsLabelAndOverflowsTheTrackOnBothEdges() {
        showControls()
        fun ink(): Int = capture().let { try { labelInkWidth(it) } finally { it.recycle() } }
        val restingInk = ink()
        val tabs = compose.onNodeWithTag("tabs")
        tabs.performTouchInput { down(Offset(width / 4f, centerY)) }
        compose.waitForIdle()
        val track = tabs.getUnclippedBoundsInRoot()
        val held = compose.onNodeWithTag("segment-thumb", true).getUnclippedBoundsInRoot()
        assertTrue("glass must extend above track", held.top < track.top)
        assertTrue("glass must extend below track", held.bottom > track.bottom)
        val heldInk = ink()
        assertTrue("content lens must visibly magnify glyphs: resting=$restingInk, held=$heldInk",
            heldInk >= restingInk * 1.1f)
        tabs.performTouchInput { up() }
    }
}
