package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 可见玻璃比可点区域矮; 点在上下留白处也要生效, 并抬起同一块玻璃。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "mdpi")
class GlassStandaloneButtonLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun touchPaddingActivatesAndLiftsTheVisibleBody() {
        var calls = 0
        lateinit var label: LayoutCoordinates
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(modifier = Modifier.size(320.dp, 240.dp)) {
                        Column(Modifier.padding(20.dp)) {
                            GlassButton({ calls++ }, Modifier.width(240.dp).height(48.dp).testTag("target")) {
                                Text("Continue", Modifier.onGloballyPositioned { label = it })
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val target = compose.onNodeWithTag("target")
        val outer = target.fetchSemanticsNode().boundsInRoot
        val body = bodyOf(label)
        assertEquals(33.5f, body.height, 1f)
        assertEquals(outer.width, body.width, 1f)
        assertEquals(outer.center.y, body.center.y, 1f)
        target.performTouchInput { click(Offset(centerX, 1f)) }
        compose.runOnIdle { assertEquals(1, calls) }

        val rest = label.boundsInRoot()
        compose.mainClock.autoAdvance = false
        target.performTouchInput { down(Offset(centerX, 1f)) }
        compose.mainClock.advanceTimeBy(400)
        val held = compose.runOnIdle { label.boundsInRoot() }
        assertTrue("$rest -> $held", held.height > rest.height + .5f)
        target.performTouchInput { moveTo(Offset(centerX + 30f, -24f)); up() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.runOnIdle {
            assertEquals(rest.height, label.boundsInRoot().height, .5f)
            assertEquals("拖出按钮后松手不触发", 1, calls)
        }
    }

    /** 文字的父布局就是玻璃本体, 沿它自己的修饰链走到最外层。 */
    private fun bodyOf(content: LayoutCoordinates): Rect {
        var body = checkNotNull(content.parentLayoutCoordinates)
        val owner = body.parentLayoutCoordinates
        while (true) body = body.parentCoordinates?.takeIf { it !== owner } ?: return body.boundsInRoot()
    }
}
