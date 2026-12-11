package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 末列长按菜单契约: 课程在本周最右一列时, 横向双按钮会伸出屏幕被裁 —
 * 改为「调整本次」卡顶居中、「删除本次」卡底居中的竖排; 其余列保持完整横向。
 * 触发只看「本周最右列」, 不随浮起后的位置变化扩展边界。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class FloatMenuEdgeColumnTest {
    @get:Rule val compose = createComposeRule()
    private val state = CourseFloatState()
    private var edits = 0
    private var deletes = 0

    private fun course(day: Int) = CourseEntity(
        id = 7, tableId = 1, groupId = "math", courseName = "Math",
        day = day, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4"
    )

    private fun showGrid(day: Int) {
        val c = course(day)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        Box(Modifier.size(360.dp, 640.dp)) {
                            CardsGridView(
                                courses = listOf(c),
                                timeSlots = TimeTableUtils.timeSlotsFor(TimeTableUtils.DEFAULT_TIME_JSON),
                                currentWeek = 1, floatState = state,
                                onCourseClick = {},
                                onOccurrenceMove = { _, _, _, _, _, result -> result(true) },
                                onOccurrenceEdit = { edits++ }, onOccurrenceDelete = { deletes++ },
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle { state.lift(c, day, 1, 1, 2, 80.dp, 0.dp, 60.dp, 80.dp, false) }
        compose.onNodeWithTag("float-edit").assertIsDisplayed()
        compose.onNodeWithTag("float-delete").assertIsDisplayed()
    }

    private fun centerX(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center.x
    private fun top(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top
    private fun bottom(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.bottom
    private fun right(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.right

    @Test
    fun lastColumnStacksEditAboveCardAndDeleteBelowCardBothCentered() {
        showGrid(day = 7)
        val cardCenter = centerX("float-card")
        assertTrue(
            "末列「调整本次」必须水平居中于卡片",
            kotlin.math.abs(centerX("float-edit") - cardCenter) <= 2f
        )
        assertTrue(
            "末列「删除本次」必须水平居中于卡片",
            kotlin.math.abs(centerX("float-delete") - cardCenter) <= 2f
        )
        assertTrue(
            "末列「调整本次」必须在卡片上方",
            bottom("float-edit") <= top("float-card") + 1f
        )
        assertTrue(
            "末列「删除本次」必须在卡片下方",
            top("float-delete") >= bottom("float-card") - 1f
        )
        assertTrue(
            "末列两个按钮都不得伸出屏幕右缘",
            right("float-edit") <= 360f && right("float-delete") <= 360f
        )
        compose.onNodeWithTag("float-edit").performClick()
        compose.runOnIdle { assertEquals(1, edits) }
    }

    @Test
    fun lastColumnDeleteActionStillDeletes() {
        showGrid(day = 7)
        compose.onNodeWithTag("float-delete").performClick()
        compose.runOnIdle { assertEquals(1, deletes) }
    }

    @Test
    fun middleColumnKeepsTheFullHorizontalRowAboveTheCard() {
        showGrid(day = 3)
        assertTrue(
            "非末列必须保持横向一排: 两按钮纵向重叠",
            top("float-delete") < bottom("float-edit") && top("float-edit") < bottom("float-delete")
        )
        assertTrue(
            "非末列「删除本次」仍在「调整本次」右侧",
            centerX("float-delete") > centerX("float-edit")
        )
        assertTrue(
            "非末列整条菜单仍在卡片上方",
            bottom("float-delete") <= top("float-card") + 1f
        )
    }
}