package com.lingion.sleepy.ui.component.liquidglass

import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.NavIconDriver
import com.lingion.sleepy.ui.component.NavIconMotionKey
import com.lingion.sleepy.ui.component.PillNavItemSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 玻璃 dock 的按住动效跟随手指所在格, 不跟随仍在滑行的透镜。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class GlassDockIconPressTest {
    @get:Rule val compose = createComposeRule()
    private val selected = mutableIntStateOf(0)
    private val keys = listOf(
        NavIconMotionKey.PageFlip, NavIconMotionKey.Hop, NavIconMotionKey.GearSpin, NavIconMotionKey.Jelly,
    )

    private fun show() {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                ) {
                    LiquidGlassNavigationBar(
                        keys.map { PillNavItemSpec(Icons.Filled.Home, it.name, motionKey = it) },
                        selected.intValue,
                        { selected.intValue = it },
                        Modifier.width(340.dp).testTag("dock"),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun drivers(): List<NavIconDriver> =
        compose.onNodeWithTag("dock-material").fetchSemanticsNode().config[DockIconDrivers]

    private fun center(index: Int): Offset {
        val dock = compose.onNodeWithTag("dock").fetchSemanticsNode().boundsInRoot
        return compose.onAllNodesWithText(keys[index].name, useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot.center - dock.topLeft
    }

    @Test fun holdingAnUnselectedTab_movesOnlyThatIcon_whileTheLensTravels() {
        show()
        val drivers = drivers()
        val mine = center(3)
        compose.onNodeWithTag("dock").performTouchInput { down(mine) }
        compose.waitForIdle()
        val firstMovedFrame = mutableMapOf<NavIconMotionKey, Int>()
        repeat(46) { frame ->
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            drivers.forEach { if (it.pressValue() != 0f) firstMovedFrame.putIfAbsent(it.key, frame) }
        }
        assertEquals("只有按住的图标可以动, 首次动作帧 $firstMovedFrame", setOf(keys[3]), firstMovedFrame.keys)
        assertTrue("按住的图标没有立即响应: $firstMovedFrame", firstMovedFrame.getValue(keys[3]) < 6)
        compose.onNodeWithTag("dock").performTouchInput { cancel() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        assertEquals("取消后未复位", 0f, drivers[3].pressValue(), 0f)
    }

    @Test fun dragging_handsThePressMotionToTheTabUnderTheFinger() {
        show()
        val drivers = drivers()
        val mine = center(3)
        val today = center(1)
        val dock = compose.onNodeWithTag("dock")
        dock.performTouchInput { down(mine) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        dock.performTouchInput { moveTo(today) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        assertTrue("手指所在格没有动", drivers[1].pressValue() != 0f)
        assertEquals("手指离开的格没有复位", 0f, drivers[3].pressValue(), 0f)
        assertEquals("未触及的格被带动", 0f, drivers[0].pressValue(), 0f)
        dock.performTouchInput { up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        assertEquals("松手后未复位", 0f, drivers[1].pressValue(), 0f)
    }
}
