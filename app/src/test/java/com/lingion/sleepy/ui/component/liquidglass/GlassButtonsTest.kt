package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton as MaterialTonalButton
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w600dp-h800dp-mdpi")
class GlassButtonsTest {
    @get:Rule val compose = createComposeRule()
    private val wrappedVisible = mutableStateOf(true)

    @Test fun glassButtonsKeepCallbacksDisabledSemanticsAndFullTouchTargets() {
        var calls = 0
        showGlass {
            Column {
                GlassButton({ calls++ }) { Text("Save") }
                GlassTextButton({ calls += 10 }, enabled = false) { Text("Delete") }
                Row {
                    repeat(2) { index ->
                        GlassIconButton({ calls += 100 }, Modifier.testTag("target$index")) {
                            Box(Modifier.fillMaxSize().testTag("pane$index"))
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Delete").assertIsNotEnabled()
        compose.onNodeWithTag("target0").performClick()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        assertEquals(101, calls)
        val first = compose.onNodeWithTag("pane0", true).fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("pane1", true).fetchSemanticsNode().boundsInRoot
        assertTrue("adjacent discs keep visible space", second.left - first.right >= 11.9f)
    }

    @Test fun heldGlassFollowsTheFingerOutsideItsSlotWithoutClicking() {
        var calls = 0
        compose.mainClock.autoAdvance = false
        showGlass {
            Box(Modifier.size(400.dp).padding(100.dp)) {
                Box(Modifier.testTag("slot")) {
                    GlassButton({ calls++ }, Modifier.testTag("target")) { Box(Modifier.size(20.dp).testTag("pane")) }
                }
            }
        }
        fun bounds(tag: String) = compose.onNodeWithTag(tag, true).fetchSemanticsNode().boundsInRoot
        val target = compose.onNodeWithTag("target")
        val rest = bounds("pane")
        val slot = bounds("slot")
        target.performTouchInput { down(center) }
        settle()
        target.performTouchInput { moveBy(Offset(80f, 80f), 200) }
        settle()
        val pulled = bounds("pane")
        assertTrue("$rest -> $pulled", pulled.center.x - rest.center.x > 3f && pulled.center.y - rest.center.y > 3f)
        assertTrue("held glass stays raised after the click cancels", pulled.width > rest.width)
        assertEquals("layout slot stays fixed", slot, bounds("slot"))
        target.performTouchInput { cancel() }
        repeat(3) { settle() }
        val released = bounds("pane")
        assertEquals(rest.center.x, released.center.x, .2f)
        assertEquals(rest.center.y, released.center.y, .2f)
        assertEquals(rest.width, released.width, .2f)
        assertEquals(0, calls)
        target.performClick()
        assertEquals(1, calls)
    }

    private fun showGlass(content: @Composable () -> Unit) = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) { GlassHost(content = { content() }) }
        }
    }

    @Test
    fun materialExplicitShapeColorsBorderPaddingAndElevationMatchOfficialButtons() {
        assertOfficialParity(overriddenPairs())
    }

    @Test
    fun materialNeverInvokesGlassControlEvenWhenItWouldReturnAnUnchangedModifier() {
        val withoutHost = mutableStateOf(false)
        val calls = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                GlassHost(enabled = !withoutHost.value) {
                    CompositionLocalProvider(
                        LocalUiStyle provides if (withoutHost.value) UiStyle.LiquidGlass else UiStyle.Classic,
                        // glassControl checks this before its Material/no-host early return.
                        LocalGlassSourceContent provides true,
                    ) {
                        Column {
                            GlassButton({ calls += "filled" }, Modifier.testTag("filled")) { Text("Save") }
                            GlassTonalButton({ calls += "tonal" }, Modifier.testTag("tonal")) { Text("Open") }
                            GlassTextButton({ calls += "text" }, Modifier.testTag("text"), enabled = false) { Text("Delete") }
                            GlassOutlinedButton({ calls += "outlined" }, Modifier.testTag("outlined")) { Text("Edit") }
                            GlassIconButton({ calls += "icon" }, Modifier.testTag("icon")) { Text("Back") }
                        }
                    }
                }
            }
        }
        repeat(2) { mode ->
            compose.runOnIdle { withoutHost.value = mode == 1 }
            compose.onNodeWithTag("text").assertIsNotEnabled()
            listOf("filled", "tonal", "outlined", "icon").forEach { tag ->
                compose.onNodeWithTag(tag).performClick()
            }
        }
        assertEquals(List(2) { listOf("filled", "tonal", "outlined", "icon") }.flatten(), calls)
    }

    private data class ButtonPair(
        val name: String,
        val wrapped: @Composable (Modifier, MutableInteractionSource) -> Unit,
        val official: @Composable (Modifier, MutableInteractionSource) -> Unit,
    )

    private fun overriddenPairs(): List<ButtonPair> {
        val shape = RoundedCornerShape(5.dp)
        val border = BorderStroke(2.dp, Color.Green)
        val padding = PaddingValues(horizontal = 31.dp, vertical = 19.dp)
        return listOf(
            ButtonPair("filled-overrides", { modifier, source ->
                GlassButton(
                    {}, modifier, shape = shape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }, { modifier, source ->
                MaterialButton(
                    {}, shapes = ButtonDefaults.shapes(shape, shape), modifier = modifier,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }),
            ButtonPair("tonal-overrides", { modifier, source ->
                GlassTonalButton(
                    {}, modifier, shape = shape,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.filledTonalButtonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }, { modifier, source ->
                MaterialTonalButton(
                    {}, shapes = ButtonDefaults.shapes(shape, shape), modifier = modifier,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.filledTonalButtonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }),
            ButtonPair("text-overrides", { modifier, source ->
                GlassTextButton(
                    {}, modifier, shape = shape,
                    colors = ButtonDefaults.textButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }, { modifier, source ->
                MaterialTextButton(
                    {}, shapes = ButtonDefaults.shapes(shape, shape), modifier = modifier,
                    colors = ButtonDefaults.textButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }),
            ButtonPair("outlined-overrides", { modifier, source ->
                GlassOutlinedButton(
                    {}, modifier, shape = shape,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }, { modifier, source ->
                MaterialOutlinedButton(
                    {}, shapes = ButtonDefaults.shapes(shape, shape), modifier = modifier,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp, pressedElevation = 11.dp),
                    border = border, contentPadding = padding, interactionSource = source,
                ) { Marker() }
            }),
            ButtonPair("icon-overrides", { modifier, source ->
                GlassIconButton(
                    {}, modifier, colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    interactionSource = source,
                ) { IconMarker() }
            }, { modifier, source ->
                MaterialIconButton(
                    {}, shapes = IconButtonDefaults.shapes(), modifier = modifier,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Magenta, contentColor = Color.Blue),
                    interactionSource = source,
                ) { IconMarker() }
            }),
            // 显式传 null 表示去掉边框与阴影，不能被默认值覆盖。
            ButtonPair("outlined-null-overrides", { modifier, source ->
                GlassOutlinedButton({}, modifier, border = null, elevation = null, interactionSource = source) { Marker() }
            }, { modifier, source ->
                MaterialOutlinedButton(
                    {}, shapes = ButtonDefaults.shapes(), modifier = modifier,
                    border = null, elevation = null, interactionSource = source,
                ) { Marker() }
            }),
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun assertOfficialParity(pairs: List<ButtonPair>) {
        compose.mainClock.autoAdvance = false
        val selected = mutableStateOf(pairs.first())
        val source = MutableInteractionSource()
        compose.setContent {
            MaterialExpressiveTheme {
                CompositionLocalProvider(
                    LocalUiStyle provides UiStyle.Classic,
                    // Native RippleDrawable uses the platform clock, not mainClock. Sequential
                    // captures can differ even for two official buttons. Isolate that indication
                    // while still comparing shape morphs, colors, borders, elevation and dimensions.
                    LocalRippleConfiguration provides null,
                ) {
                    // Keep both shadows at the same window coordinates and the same animation time.
                    Box(Modifier.background(Color.White)) {
                        key(selected.value.name) {
                            selected.value.wrapped(Modifier.testTag("app").graphicsLayer {
                                alpha = if (wrappedVisible.value) 1f else 0f
                            }, source)
                            selected.value.official(Modifier.testTag("official").graphicsLayer {
                                alpha = if (wrappedVisible.value) 0f else 1f
                            }, source)
                        }
                    }
                }
            }
        }
        pairs.forEach { pair ->
            compose.runOnIdle { selected.value = pair }
            settle()
            assertSamePixels("${pair.name} resting")
            val press = PressInteraction.Press(Offset(20f, 20f))
            compose.runOnIdle { assertTrue(source.tryEmit(press)) }
            settle()
            assertSamePixels("${pair.name} pressed")
            compose.runOnIdle { assertTrue(source.tryEmit(PressInteraction.Release(press))) }
            settle()
        }
    }

    private fun settle() {
        compose.waitForIdle()
        // The official default shape morph updates its outline during host layout/draw.
        // Drive both controls through those frames, rather than only advancing Compose time.
        repeat(30) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    private fun assertSamePixels(label: String) {
        compose.runOnIdle { wrappedVisible.value = true }
        compose.waitForIdle()
        val actual = compose.onNodeWithTag("app").captureToImage().asAndroidBitmap()
        compose.runOnIdle { wrappedVisible.value = false }
        compose.waitForIdle()
        val expected = compose.onNodeWithTag("official").captureToImage().asAndroidBitmap()
        assertTrue(
            "$label must match the official Expressive component's pixels and dimensions " +
                "(${actual.width}x${actual.height}, official ${expected.width}x${expected.height})",
            actual.sameAs(expected),
        )
    }

    @Composable
    private fun Marker() {
        Box(Modifier.size(20.dp).background(LocalContentColor.current))
    }

    @Composable
    private fun IconMarker() {
        Box(Modifier.fillMaxSize().background(LocalContentColor.current))
    }
}
