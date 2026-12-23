package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Explicit source declarations decide what a pane may sample. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w240dp-h240dp-mdpi")
class GlassHostCaptureTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var state: GlassHostState

    private fun show(background: Color = Color.White, content: @Composable BoxScope.() -> Unit) = compose.setContent {
        state = rememberGlassHostState()
        GlassHost(Modifier.size(120.dp), state, background = background, content = content)
    }

    private fun display() = compose.onRoot().captureToImage().asAndroidBitmap()
    private fun GraphicsLayer.bitmap() = runBlocking { toImageBitmap() }.asAndroidBitmap()

    @Test fun overlaySceneIncludesOrdinaryPageContentNotRegisteredAsInlineBackground() {
        show(Color.Green) { Box(Modifier.size(120.dp).background(Color.Red)) }
        display()
        assertEquals("undeclared ordinary drawing is not guessed into inline prefixes",
            android.graphics.Color.GREEN, state.sourceLayer.bitmap().getPixel(30, 30))
        assertEquals("a separate popup samples the already completed page",
            android.graphics.Color.RED, state.sceneLayer.bitmap().getPixel(30, 30))
    }

    @Test fun lateFilterRequestWakesAStaticHostAndMatchingMaterialsShareItsResource() {
        show { Box(Modifier.size(120.dp).background(Color.Red)) }
        display()
        var band: GlassFilterBand? = null
        compose.runOnIdle {
            band = state.filterBand(1f, true, 16f)
            assertNotNull(band)
            assertSame(band, state.filterBand(1f, true, 16f))
            assertNotSame(band, state.filterBand(1f, false, 16f))
            assertNull("a different prefix cannot reuse the default prefix", state.filterBand(3f, false, 16f))
        }
        display()
        compose.runOnIdle { assertTrue("a popup's first request cannot remain on the raw source", band?.ready == true) }
    }

    @Test fun paneSourceDoesNotIncludeLaterOrdinaryDrawing() {
        show {
            GlassBackground(depth = 0f, modifier = Modifier.size(120.dp)) { Box(Modifier.size(120.dp).background(Color.Green)) }
            GlassSurface(Modifier.size(80.dp)) { Box(Modifier.size(80.dp).background(Color.Blue)) }
            GlassBackground(depth = 2f, modifier = Modifier.size(80.dp)) {
                Box(Modifier.size(80.dp).background(Color.Red.copy(alpha = 0.5f)))
            }
            Box(Modifier.size(20.dp).background(Color.Red))
        }
        assertEquals("glass is not lifted above a later opaque sibling",
            android.graphics.Color.RED, display().getPixel(10, 10))
        assertEquals("later translucent content must not be refracted as earlier background",
            android.graphics.Color.GREEN, state.sourceLayer.bitmap().getPixel(30, 30))
    }

    @Test fun equalDepthBackgroundsCanBeAddedAndRemovedWhileDrawing() {
        val visible = mutableStateOf(false)
        show {
            Box(Modifier.size(40.dp).glassBackdropSource(0f).background(Color.Red))
            if (visible.value) GlassBackground(depth = 0f, modifier = Modifier.offset(60.dp, 0.dp).size(40.dp)) {
                Box(Modifier.size(40.dp).background(Color.Green))
            }
        }
        for (shown in listOf(false, true, false)) {
            compose.runOnIdle { visible.value = shown }
            display()
            val source = state.sourceLayer.bitmap()
            assertEquals(android.graphics.Color.RED, source.getPixel(20, 20))
            assertEquals("second source shown=$shown",
                if (shown) android.graphics.Color.GREEN else android.graphics.Color.WHITE, source.getPixel(80, 20))
        }
    }

    @Test fun retainedPaneContentAndBackdropUpdateWithoutSelfFeedback() {
        val background = mutableStateOf(Color.Red)
        val foreground = mutableStateOf(Color.Blue)
        show {
            GlassBackground(depth = 0f, modifier = Modifier.size(120.dp)) { Box(Modifier.size(120.dp).background(background.value)) }
            GlassSurface(Modifier.offset(20.dp, 20.dp).size(40.dp)) { Box(Modifier.size(40.dp).background(foreground.value)) }
            GlassSurface(Modifier.offset(40.dp, 40.dp).size(40.dp)) { Box(Modifier.size(40.dp).background(Color.Yellow)) }
        }
        compose.runOnIdle { background.value = Color.Green; foreground.value = Color.Magenta }
        val display = display()
        val source = state.sourceLayer.bitmap()
        assertEquals(android.graphics.Color.MAGENTA, display.getPixel(30, 30))
        assertEquals("later pane retains paint order", android.graphics.Color.YELLOW, display.getPixel(50, 50))
        assertEquals(android.graphics.Color.GREEN, source.getPixel(30, 30))
        assertEquals(android.graphics.Color.GREEN, source.getPixel(50, 50))
    }
}
