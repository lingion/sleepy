package com.lingion.sleepy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.nav.RightHalfTabContent
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the production containers with sparse pages and checks single-page transition behavior. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-port-xhdpi")
class TabContentTransitionPixelTest {
    @get:Rule val compose = createComposeRule()

    /** 主页与右侧栏共用同一个切换容器,这里用右侧栏深色检查画面,主页由下面的滚动用例检查。 */
    @Test
    fun switchingDrawsOnlyTheTargetPageRisingToItsFinalPosition() {
        val first = Tab.Today
        val second = Tab.Manage
        val current = mutableStateOf(first)
        var background = Color.Unspecified
        compose.setContent {
            SleepyThemeProvider(darkTheme = true, themeKey = "default") {
                background = MaterialTheme.colorScheme.background
                // 蓝色底用来发现没有被页面盖住的区域。
                Box(Modifier.size(240.dp, 320.dp).background(Color.Blue).testTag("viewport")) {
                    RightHalfTabContent(current.value) { tab ->
                        Canvas(Modifier.fillMaxSize().testTag(tab.name)) {
                            drawRect(
                                color = if (tab == first) Color.Red else Color.Green,
                                topLeft = Offset(size.width * (if (tab == first) .15f else .65f), size.height * .3f),
                                size = Size(size.width * .2f, size.height * .4f),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        /** 核对画面只有目标页,返回目标页色块的顶边与最终位置之差。 */
        fun offsetOf(target: Tab): Int {
            val pixels = compose.onNodeWithTag("viewport").captureToImage().toPixelMap()
            val marker = if (target == first) Color.Red else Color.Green
            val markerX = (pixels.width * if (target == first) .25f else .75f).toInt()
            val blankX = (pixels.width * if (target == first) .75f else .25f).toInt()
            for (y in pixels.height / 2 - 3..pixels.height / 2 + 3) {
                assertEquals("$target 的色块可见", marker.toArgb(), pixels[markerX, y].toArgb())
                assertEquals("上一页没有残留", background.toArgb(), pixels[blankX, y].toArgb())
            }
            return (0 until pixels.height).first { pixels[markerX, it].toArgb() == marker.toArgb() } - (pixels.height * .3f).toInt()
        }
        // 第二次切换发生在第一次动画途中。
        for (target in listOf(second, first)) {
            compose.runOnIdle { current.value = target }
            pumpFrames(4)
            compose.onNodeWithTag(target.name).assertExists()
            compose.onNodeWithTag((if (target == first) second else first).name).assertDoesNotExist()
            assertTrue("目标页从下方进入", offsetOf(target) > 0)
        }
        settle()
        assertEquals(0, offsetOf(first))
    }

    @Test fun mainTabScrollStateSurvivesDisposalAndReturn() {
        val current = mutableStateOf(Tab.Schedule)
        val mounted = mutableSetOf<Tab>()
        val scrollStates = mutableMapOf<Tab, ScrollState>()
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                val holder = rememberSaveableStateHolder()
                Box(Modifier.size(240.dp, 320.dp)) {
                    MainTabContent(current.value) { tab ->
                        holder.SaveableStateProvider(tab.name) {
                            val scroll = rememberScrollState()
                            DisposableEffect(tab, scroll) {
                                mounted.add(tab)
                                scrollStates[tab] = scroll
                                onDispose { mounted.remove(tab) }
                            }
                            Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                                Box(Modifier.height(1600.dp))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { scrollStates.getValue(Tab.Schedule).dispatchRawDelta(180f) }
        compose.runOnIdle { current.value = Tab.Today }
        settle()
        compose.runOnIdle {
            assertFalse(mounted.contains(Tab.Schedule))
            scrollStates.getValue(Tab.Today).dispatchRawDelta(260f)
            current.value = Tab.Schedule
        }
        settle()
        compose.runOnIdle {
            assertEquals(180, scrollStates.getValue(Tab.Schedule).value)
            assertFalse(mounted.contains(Tab.Today))
            current.value = Tab.Today
        }
        settle()
        compose.runOnIdle {
            assertTrue(mounted.contains(Tab.Today))
            assertEquals(260, scrollStates.getValue(Tab.Today).value)
            current.value = Tab.Schedule
        }
        pumpFrames(4)
        compose.runOnIdle { current.value = Tab.Today }
        pumpFrames(4)
        compose.runOnIdle {
            assertEquals(180, scrollStates.getValue(Tab.Schedule).value)
            assertEquals(260, scrollStates.getValue(Tab.Today).value)
        }
    }

    private fun pumpFrames(count: Int) {
        repeat(count) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    private fun settle() {
        pumpFrames(3)
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
    }
}
