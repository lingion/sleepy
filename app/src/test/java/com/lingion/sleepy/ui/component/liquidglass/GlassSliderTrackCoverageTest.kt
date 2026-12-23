package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The rail pixels that the transparent thumb samples, and the thumb's own deformation. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "mdpi")
class GlassSliderTrackCoverageTest {
    @get:Rule val compose = createComposeRule()

    @Test fun railCoversMirroredEndpointsAndKeepsPartialFillAndGradientAnchors() {
        compose.setContent {
            MaterialTheme {
                Column {
                    val rainbow = Brush.horizontalGradient(listOf(Color.Red, Color.Green, Color.Blue))
                    for ((tag, end, brush) in listOf(
                        Triple("mirrored", 1f, null), Triple("partial", .25f, null), Triple("gradient", .5f, rainbow),
                        Triple("range", .75f, null),
                    )) CompositionLocalProvider(
                        LocalLayoutDirection provides if (tag == "mirrored") LayoutDirection.Rtl else LayoutDirection.Ltr,
                    ) {
                        Box(Modifier.background(Color.White).testTag(tag)) {
                            AppSliderTrack({ if (tag == "range") .25f else 0f }, { end }, tickCount = 11, modifier = Modifier.width(280.dp),
                                inset = (GlassSliderThumbMetrics.width(tag == "range") / 2f).dp,
                                range = tag == "range", activeColor = Color.Red, trackBrush = brush)
                        }
                    }
                }
            }
        }
        fun rail(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap().let { map -> { x: Int -> map[x, 24] } }
        fun assertRail(tag: String, expected: Color, vararg xs: Int) = xs.forEach { x ->
            val actual = rail(tag)(x)
            assertEquals("$tag R at x=$x", expected.red, actual.red, .02f)
            assertEquals("$tag G at x=$x", expected.green, actual.green, .02f)
            assertEquals("$tag B at x=$x", expected.blue, actual.blue, .02f)
        }
        assertRail("mirrored", Color.Red, 2, 18, 140, 261, 277)
        // Quarter center is 18.5 + (280 - 37) / 4 = 79.25.
        assertRail("partial", Color.Red, 24, 77)
        assertEquals(rail("partial")(90), rail("partial")(270))
        assertEquals("the outer half is the same inactive rail", rail("partial")(270), rail("partial")(277))
        assertRail("range", Color.Red, 90, 190)
        assertEquals("both sides of a range stay inactive", rail("partial")(270), rail("range")(20))
        assertEquals("both sides of a range stay inactive", rail("partial")(270), rail("range")(260))
        assertRail("gradient", Color.Red, 2, 18)
        assertRail("gradient", Color.Blue, 262, 277)
        assertEquals(1f, rail("gradient")(140).green, .02f)
    }

    @Test fun singleThumbDeformsPerAxisInsideAnIsotropicTouchOwnerWhileRangeStaysIsotropic() {
        val motion = GlassControlMotion(0f, GlassControlMotionSpec.NativeSlider)
        motion.elevation.jumpTo(1f)
        motion.jelly.jumpTo(.15f)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        Column {
                            for (range in listOf(false, true)) {
                                Box(Modifier.size(120.dp, 96.dp), contentAlignment = Alignment.Center) {
                                    GlassSliderThumb(null, Modifier.testTag("range=$range"), range = range, motionOverride = motion)
                                }
                            }
                        }
                    }
                }
            }
        }
        fun carrier(range: Boolean) = compose.onNode(
            hasTestTag("glass-slider-thumb-carrier") and hasAnyAncestor(hasTestTag("range=$range")), useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot
        fun assertSize(name: String, width: Float, height: Float, actual: Rect) {
            assertEquals("$name width", width, actual.width, 1f)
            assertEquals("$name height", height, actual.height, 1f)
        }
        fun verify(lift: Float, stretch: Float) {
            val scale = 1f + .55f * lift
            val spec = NativeGlassDragDeformation.Spec.Slider
            val y = -stretch * (if (stretch >= 0f) spec.positiveXAspect else spec.negativeXAspect).toFloat()
            val single = carrier(range = false)
            assertSize("single carrier", 37f * scale * (1f + stretch), 24f * scale * (1f + y), single)
            assertEquals("deformation keeps the horizontal center", 60f, single.center.x, 1f)
            assertEquals("deformation keeps the vertical center", 48f, single.center.y, 1f)
            assertSize("touch owner", 37f * scale, 24f * scale,
                compose.onNodeWithTag("range=false", true).fetchSemanticsNode().boundsInRoot)
            assertSize("range carrier", 27.75f * scale, 18f * scale, carrier(range = true))
        }
        verify(1f, .15f)
        compose.runOnIdle { motion.jelly.jumpTo(-.15f) }
        verify(1f, -.15f)
        compose.runOnIdle { motion.elevation.jumpTo(0f) }
        verify(0f, -.15f)
    }
}
