package com.lingion.sleepy.ui.screen.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.component.FullWeekView
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 锁住课表页头部的可见间距：两种风格一致，切换栏上下相等，隐藏切换栏时也不变。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w900dp-h1800dp-mdpi")
class ScheduleHeaderSpacingTest {
    @get:Rule val compose = createComposeRule()
    private var added = 0

    @After fun clearHistory() { UndoManager.clear() }

    private fun render(
        style: UiStyle, switcher: Boolean = true, font: Float = 1f, width: Dp = 400.dp,
        content: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth().height(60.dp).background(Color.Red).testTag("content"))
        },
    ) = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalUiStyle provides style, LocalDensity provides Density(1f, font)) {
                GlassHost {
                    Column(Modifier.width(width).background(MaterialTheme.colorScheme.surface).testTag("page")) {
                        TopBar(
                            currentWeek = 2, maxWeek = 20, startDate = "2099-09-01", displayContext = null,
                            onSwitchTable = {}, onUndo = {}, onRedo = {}, scaleUncommitted = false, onScaleCommit = {},
                            onPrevWeek = {}, onNextWeek = {}, onJumpToActual = {}, onSelectWeek = {},
                            onAddCourse = { added++ }, onShare = {},
                        )
                        if (switcher) ScheduleViewSwitcher(ViewMode.Full) {}
                        content()
                    }
                }
            }
        }
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** 加号按钮的可见上下边缘。Material 读实际像素，玻璃按钮的可见尺寸就是触摸位。 */
    private fun visibleButton(style: UiStyle): Pair<Float, Float> {
        val seat = bounds("schedule_add_course")
        if (style == UiStyle.LiquidGlass) return seat.top to seat.bottom
        val pixels = compose.onNodeWithTag("page").captureToImage().toPixelMap()
        val x = seat.center.x.toInt()
        val background = pixels[2, 1]
        val rows = (0 until bounds(if (hasSwitcher) "segment-track" else "content").top.toInt())
            .filter { pixels[x, it] != background }
        return rows.first().toFloat() to rows.last() + 1f
    }

    private var hasSwitcher = true

    private fun check(style: UiStyle, switcher: Boolean) {
        hasSwitcher = switcher
        render(style, switcher)
        val (top, bottom) = visibleButton(style)
        assertEquals("状态栏到顶栏按钮", 4f, top, 1f)
        if (switcher) {
            val track = bounds("segment-track")
            assertEquals("顶栏按钮到切换栏", 12f, track.top - bottom, 1f)
            assertEquals("切换栏到课表内容", 12f, bounds("content").top - track.bottom, 1f)
        } else {
            assertEquals("顶栏按钮到课表内容", 12f, bounds("content").top - bottom, 1f)
        }
    }

    @Test fun materialGaps() = check(UiStyle.Classic, switcher = true)
    @Test fun glassGaps() = check(UiStyle.LiquidGlass, switcher = true)
    @Test fun materialGapsWithoutSwitcher() = check(UiStyle.Classic, switcher = false)
    @Test fun glassGapsWithoutSwitcher() = check(UiStyle.LiquidGlass, switcher = false)

    /** 真实周视图自己不能再叠加顶部留白。 */
    @Test fun weekViewStartsRightBelowSwitcher() {
        render(UiStyle.Classic) {
            Box(Modifier.fillMaxWidth().height(600.dp)) { FullWeekView(courses = emptyList(), onCourseClick = {}) }
        }
        val pixels = compose.onNodeWithTag("page").captureToImage().toPixelMap()
        val trackBottom = bounds("segment-track").bottom.toInt()
        val firstDay = (trackBottom + 1 until pixels.height).first { pixels[40, it] != pixels[2, 1] }
        assertEquals(12f, (firstDay - trackBottom).toFloat(), 1f)
    }

    private fun checkGrouped(style: UiStyle) {
        UndoManager.capture(emptyList(), emptyList(), null)
        render(style, font = 2f, width = 320.dp)
        val group = bounds("schedule_week_group")
        assertEquals("状态栏到周次组", 4f, group.top, 1f)
        assertEquals("周次组到切换栏", 12f, bounds("segment-track").top - group.bottom, 1f)
    }

    @Test fun materialGroupedGapsOnNarrowScreen() = checkGrouped(UiStyle.Classic)
    @Test fun glassGroupedGapsOnNarrowScreen() = checkGrouped(UiStyle.LiquidGlass)

    @Test fun materialTouchTargetExtendsBelowVisibleCircle() {
        render(UiStyle.Classic)
        val seat = bounds("schedule_add_course")
        assertEquals(48f, seat.height, .6f)
        // 可见圆下方、仍属触摸位的位置也要能点中。
        compose.onNodeWithTag("page").performTouchInput {
            click(Offset(seat.center.x, seat.bottom - 2f))
        }
        compose.runOnIdle { assertEquals(1, added) }
    }

    @Test fun largeFontLabelDoesNotTouchSwitcher() {
        render(UiStyle.Classic, font = 2f)
        assertEquals(12f, bounds("segment-track").top - bounds("schedule_week_label").bottom, 1f)
    }
}
