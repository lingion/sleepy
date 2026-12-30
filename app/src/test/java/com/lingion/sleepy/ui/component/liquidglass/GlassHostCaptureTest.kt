package com.lingion.sleepy.ui.component.liquidglass

import android.os.Binder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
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
        state = rememberGlassHostState(captureLayers = true)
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

    private class CountingContext(private val original: GraphicsContext) : GraphicsContext by original {
        var live = 0
        var created = 0
        override fun createGraphicsLayer(): GraphicsLayer {
            live++
            created++
            return original.createGraphicsLayer()
        }

        override fun releaseGraphicsLayer(layer: GraphicsLayer) {
            live--
            original.releaseGraphicsLayer(layer)
        }
    }

    @Test fun disabledHostKeepsContentButAllocatesNoLayers() {
        val enabled = mutableStateOf(false)
        lateinit var counter: CountingContext
        var mounts = 0
        compose.setContent {
            val graphics = LocalGraphicsContext.current
            counter = remember(graphics) { CountingContext(graphics) }
            CompositionLocalProvider(LocalGraphicsContext provides counter) {
                GlassHost(Modifier.size(120.dp), enabled = enabled.value) {
                    remember { ++mounts }
                    Box(Modifier.size(120.dp).background(Color.Red))
                }
            }
        }
        assertEquals(android.graphics.Color.RED, display().getPixel(30, 30))
        assertEquals(0, counter.created)
        compose.runOnIdle { enabled.value = true }
        display()
        assertEquals(2, counter.live)
        compose.runOnIdle { enabled.value = false }
        display()
        assertEquals(0, counter.live)
        assertEquals(1, mounts)
    }

    @Test fun inlineBlurFollowsTheFirstAndLastSourceWithoutRecordingAnOverlay() {
        val visible = mutableStateOf(false)
        lateinit var counter: CountingContext
        lateinit var band: GlassFilterBand
        compose.setContent {
            val graphics = LocalGraphicsContext.current
            counter = remember(graphics) { CountingContext(graphics) }
            CompositionLocalProvider(LocalGraphicsContext provides counter) {
                state = rememberGlassHostState()
                GlassHost(Modifier.size(120.dp), state, background = Color.White) {
                    band = checkNotNull(state.rememberFilterBand(1f, false, 2.5f))
                    if (visible.value) {
                        GlassBackground(0f, Modifier.size(120.dp)) { Box(Modifier.size(120.dp).background(Color.Green)) }
                    }
                }
            }
        }
        display()
        assertEquals(2, counter.live)
        assertTrue(band.ready && !band.hasLayers)
        repeat(2) {
            compose.runOnIdle { visible.value = true }
            display()
            assertEquals(5, counter.live) // Host pair, a source, one shared blur pair.
            assertEquals(android.graphics.Color.GREEN, state.sourceLayer.bitmap().getPixel(30, 30))
            val created = counter.created
            display()
            assertEquals(created, counter.created)
            compose.runOnIdle { visible.value = false }
            display()
            assertEquals(2, counter.live)
            assertEquals(0, state.sceneVersion)
        }
    }

    @Test fun lateFilterRequestWakesAStaticHostAndMatchingMaterialsShareItsResource() {
        val count = mutableStateOf(0)
        var band: GlassFilterBand? = null
        var second: GlassFilterBand? = null
        var inline: GlassFilterBand? = null
        var otherDepth: GlassFilterBand? = null
        compose.setContent {
            state = rememberGlassHostState()
            GlassHost(Modifier.size(120.dp), state) {
                Box(Modifier.size(120.dp).background(Color.Red))
                if (count.value > 0) band = state.rememberFilterBand(1f, true, 16f)
                if (count.value > 1) {
                    second = state.rememberFilterBand(1f, true, 16f)
                    inline = state.rememberFilterBand(1f, false, 16f)
                    otherDepth = state.rememberFilterBand(3f, false, 16f)
                }
            }
        }
        display()
        assertEquals(0, state.sceneVersion)
        compose.runOnIdle { count.value = 2 }
        display()
        compose.runOnIdle {
            assertNotNull(band)
            assertSame(band, second)
            assertNotSame(band, inline)
            assertNull("a different prefix cannot reuse the default prefix", otherDepth)
            assertTrue("late demand must wake a static page", band!!.ready && band!!.hasLayers)
            assertTrue("a solid prefix needs no blur layers", inline!!.ready && !inline!!.hasLayers)
            count.value = 1
        }
        display()
        compose.runOnIdle {
            assertTrue("another reader still uses the band", band!!.hasLayers)
            count.value = 0
        }
        display()
        val stopped = state.sceneVersion
        display()
        assertEquals(stopped, state.sceneVersion)
        assertTrue(state.activeBands.isEmpty())
        assertTrue(!band!!.ready && !band!!.hasLayers)
    }

    @Test fun nativeWindowUsesViewportUntilReadbackAndStopsWithItsLastReader() {
        val visible = mutableStateOf(false)
        compose.setContent {
            state = rememberGlassHostState()
            GlassHost(Modifier.size(120.dp), state) {
                GlassNativeViewBackdrop(view = null, modifier = Modifier.size(120.dp))
                if (visible.value) state.rememberOverlayBackdrop()
            }
        }
        display()
        val scene = state.nativeScenes.single()
        val geometry = GlassNativeWindowGeometry(
            IntSize(120, 120), IntRect(0, 0, 120, 120), IntOffset.Zero, IntSize(120, 120), Binder(),
        )
        fun frame(color: Color): GlassNativeWindowFrame {
            val bitmap = ImageBitmap(60, 60)
            androidx.compose.ui.graphics.Canvas(bitmap).drawRect(
                0f, 0f, 60f, 60f, androidx.compose.ui.graphics.Paint().apply { this.color = color },
            )
            return GlassNativeWindowFrame(bitmap, geometry)
        }
        compose.runOnIdle {
            assertTrue(!scene.needsWindow)
            scene.publishViewport(frame(Color.Red))
            visible.value = true
        }
        display()
        assertTrue(scene.needsWindow)
        assertEquals(android.graphics.Color.RED, state.sceneLayer.bitmap().getPixel(30, 30))
        val before = state.version
        compose.runOnIdle { scene.publishWindow(frame(Color.Green)) }
        display()
        assertEquals(android.graphics.Color.GREEN, state.sceneLayer.bitmap().getPixel(30, 30))
        assertEquals("Window pixels must not invalidate toolbar sources", before, state.version)
        compose.runOnIdle { visible.value = false }
        display()
        assertTrue(!scene.needsWindow)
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
