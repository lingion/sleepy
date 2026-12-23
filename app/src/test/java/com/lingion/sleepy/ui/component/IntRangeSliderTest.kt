package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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

class SliderLogicTest {
    @Test fun ghostIsVisibleOnlyBeyondTheTolerance() {
        for ((current, baseline, epsilon, visible) in listOf(
            Ghost(8f, null, .5f, false), Ghost(7f, 7f, .5f, false),
            Ghost(7.06f, 7f, .05f, true), Ghost(6.94f, 7f, .05f, true),
            // 恰好等于容差算回到原档; 用二进制精确值避免浮点误差。
            Ghost(.75f, .5f, .25f, false), Ghost(.25f, .5f, .25f, false), Ghost(.7500001f, .5f, .25f, true),
            Ghost(Float.NaN, 7f, .05f, false), Ghost(Float.POSITIVE_INFINITY, 7f, .05f, false),
            Ghost(7f, Float.NaN, .05f, false), Ghost(7f, Float.NEGATIVE_INFINITY, .05f, false),
        )) assertEquals("$current/$baseline/$epsilon", visible, singleSliderGhostVisible(current, baseline, epsilon))
    }

    private data class Ghost(val current: Float, val baseline: Float?, val epsilon: Float, val visible: Boolean)

    @Test fun rangesSnapToIntegersAndClampDirtyData() {
        for ((input, max, expected) in listOf(
            Triple(1.6f..3.4f, 10, 2 to 3), Triple(.2f..11.9f, 10, 1 to 10),
            Triple(30f..1f, 16, 16 to 16), Triple(1f..9f, 1, 1 to 1),
        )) assertEquals("$input", expected, snapRangeToInt(input, 1, max))
    }

    /** 只看方向不看幅度: 慢速下滑每帧都很小, 设幅度闸会让列表跨帧累计后带滚。 */
    @Test fun onlyVerticallyDominantFramesAreVetoed() {
        for ((x, y) in listOf(0f to 20f, 0f to -20f, 3f to 15f, 1f to 3f))
            assertEquals("$x,$y", SliderFrameDecision.Veto, sliderFrameDecision(x, y))
        for ((x, y) in listOf(-20f to 2f, 15f to 15f, 3f to 0f, 0f to 0f, 9f to 2f))
            assertEquals("$x,$y", SliderFrameDecision.PassToSlider, sliderFrameDecision(x, y))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class IntRangeSliderTest {
    @get:Rule val compose = createComposeRule()
    // 上下两个方向都有内容可滚, 页面不动才有意义。
    private val list = LazyListState(firstVisibleItemIndex = 5)
    private var range by mutableStateOf(1 to 8)
    private var initial by mutableStateOf<Pair<Int?, Int?>>(null to null)
    private var changes = 0

    private fun show() = compose.setContent {
        SleepyThemeProvider(darkTheme = false, themeKey = "default") {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().testTag("page")) {
                items(List(8) { "filler-$it" }) { Text(it, Modifier.padding(24.dp)) }
                item {
                    Box(Modifier.padding(8.dp)) {
                        IntRangeSlider(summary = "第${range.first}–${range.second}周", minValue = 1, maxValue = 16,
                            startValue = range.first, endValue = range.second,
                            onValueChange = { start, end -> range = start to end; changes++ },
                            initialStart = initial.first, initialEnd = initial.second)
                    }
                }
                items(List(15) { "tail-$it" }) { Text(it, Modifier.padding(24.dp)) }
            }
        }
    }

    private val slider get() = compose.onNodeWithContentDescription("第${range.first}–${range.second}周")
    private val page get() = compose.onNodeWithTag("page")
    private fun assertFrozen(name: String) = compose.runOnIdle {
        assertEquals(name, 5 to 0, list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
    }

    @Test fun pressingTheSliderFreezesThePageButKeepsHorizontalDragging() {
        show()
        for ((name, frames, delta) in listOf(Triple("快拨", 4, 40f), Triple("慢速小步", 24, 3f))) {
            slider.performTouchInput { down(center); repeat(frames) { moveBy(Offset(0f, delta)) }; up() }
            assertFrozen(name)
        }

        // 掌缘先落在摘要上并中途抬起, 主指继续下扯: 只要区域内还有手指就保持冻结。
        val origin = page.fetchSemanticsNode().boundsInRoot.topLeft
        val bounds = slider.fetchSemanticsNode().boundsInRoot
        page.performTouchInput {
            down(0, Offset(bounds.left + 30f, bounds.top - 20f) - origin)
            down(1, bounds.center - origin)
            repeat(4) { moveBy(1, Offset(0f, 40f)) }
            up(0)
            repeat(4) { moveBy(1, Offset(0f, 40f)) }
            up(1)
        }
        assertFrozen("第二指抬起")
        assertEquals("纵向拖动不改值", 0, changes)

        slider.performTouchInput { down(center); repeat(3) { moveBy(Offset(-40f, 25f)) }; up() }
        assertFrozen("斜向拖动")
        assertTrue("横向分量必须改值", changes > 0)

        page.performTouchInput { down(Offset(100f, 100f)); repeat(3) { moveBy(Offset(0f, -150f)) }; up() }
        compose.runOnIdle { assertTrue("滑杆之外照常滚动", list.firstVisibleItemIndex > 5) }
    }

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** 复刻 Material 的摆放公式: 轨道内缩半个手柄, 非端点档位再内缩半个轨道高。 */
    private fun dragEndThumb(delta: Float, afterEvent: () -> Unit = {}) = slider.performTouchInput {
        val thumb = 4.dp.toPx()
        val corner = 8.dp.toPx()
        val x = thumb / 2 + corner + (width - thumb - corner * 2) * (range.second - 1) / 15f
        down(Offset(x, centerY)); afterEvent()
        repeat(6) { moveBy(Offset(delta / 6, 0f)); afterEvent() }
        up(); afterEvent()
    }

    @Test fun originalRangeAppearsAwayFromItAndKeepsDrawingWhileLeaving() {
        show()
        dragEndThumb(60f)
        compose.runOnIdle { assertTrue(range.second > 8) }
        assertFalse("新建课程没有原值", exists("slider-ghost"))

        compose.runOnIdle { range = 1 to 8; initial = -1 to 8 }
        compose.waitForIdle()
        assertFalse("越界基线夹取后与现值相同", exists("slider-ghost"))
        compose.runOnIdle { initial = 1 to 8 }
        dragEndThumb(60f)
        compose.onNodeWithTag("slider-ghost").assertIsDisplayed()
        assertTrue(exists("slider-ghost-canvas"))

        fun frame() { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
        compose.mainClock.autoAdvance = false
        dragEndThumb(-60f, ::frame)
        assertEquals(1 to 8, range)
        repeat(3) { frame() }
        assertTrue("退场期间仍要有内容", exists("slider-ghost") && exists("slider-ghost-canvas"))
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        assertFalse(exists("slider-ghost") || exists("slider-ghost-canvas"))
    }
}
