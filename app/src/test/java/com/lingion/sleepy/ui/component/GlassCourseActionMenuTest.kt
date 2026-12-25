package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Production grid state changes only; these do not exercise complex course dragging. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class GlassCourseActionMenuTest {
    @get:Rule val compose = createComposeRule()
    private val course = CourseEntity(id = 7, tableId = 1, groupId = "math", courseName = "Math",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4")
    private val state = CourseFloatState()
    private var edits = 0
    private var deletes = 0

    private fun advanceGridFrames(milliseconds: Long) {
        val target = compose.mainClock.currentTime + milliseconds
        // CardsGridView subcomposes during Android measure/layout. Pump that
        // host work between Compose frames, as a real window does each vsync.
        while (compose.mainClock.currentTime < target) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    private fun lift(day: Int) = compose.runOnIdle {
        state.lift(course.copy(day = day), day, 1, 1, 2, 80.dp, 0.dp, 60.dp, 80.dp, false)
    }

    private fun showGrid(pauseBeforeLift: Boolean = false, days: List<Int> = listOf(1)) {
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost {
                        Box(Modifier.size(360.dp, 640.dp)) {
                            CardsGridView(courses = days.map { course.copy(id = it.toLong(), day = it) },
                                timeSlots = TimeTableUtils.timeSlotsFor(TimeTableUtils.DEFAULT_TIME_JSON),
                                currentWeek = 1, floatState = state,
                                onCourseClick = {},
                                onOccurrenceMove = { _, _, _, _, _, result -> result(true) },
                                onOccurrenceEdit = { edits++ }, onOccurrenceDelete = { deletes++ })
                        }
                    }
                }
            }
        }
        // CardsGridView clears a previous float when the initial course set is
        // loaded. A real lift happens after that load, as it does here.
        compose.waitForIdle()
        if (pauseBeforeLift) compose.mainClock.autoAdvance = false
        lift(days.first())
        if (!pauseBeforeLift) compose.onNodeWithTag("float-edit").assertIsDisplayed()
    }

    @Test fun editingRetainsTheExitButDisablesBothActionsUntilItFinishes() {
        showGrid()
        compose.mainClock.autoAdvance = false
        val staleDelete = compose.onNodeWithTag("float-delete").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.onNodeWithTag("float-edit").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("float-edit").assertIsNotEnabled()
        compose.onNodeWithTag("float-delete").assertIsNotEnabled()
        compose.runOnIdle {
            staleDelete()
            assertEquals(1, edits)
            assertEquals(0, deletes)
            assertNull(state.popupBounds)
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithTag("float-popup").assertExists()
        compose.mainClock.advanceTimeBy(1_500)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("float-popup").assertDoesNotExist()
        compose.runOnIdle { assertTrue(!state.active) }
    }

    @Test fun openingIsUnclippedAndAQuickReturnFromMovingRetainsTheMenuAndRestoresItsActionBounds() {
        showGrid(pauseBeforeLift = true)
        // 淡入途中, 「删除」文字就应画到卡片宽度以外, 不能被课程列裁掉。
        advanceGridFrames(128)
        val popup = compose.onNodeWithTag("float-popup")
        val left = popup.fetchSemanticsNode().boundsInRoot.left
        val cardRight = compose.onNodeWithTag("float-card").fetchSemanticsNode().boundsInRoot.right
        val pixels = popup.captureToImage().toPixelMap()
        // 半透明的细笔画偏淡, 阈值取底色与主色都达不到的 .12; 被裁掉时这一侧没有红字。
        val redness = ((cardRight - left).toInt() + 1 until pixels.width).maxOf { x ->
            (0 until pixels.height).maxOf { y -> pixels[x, y].let { minOf(it.red - it.green, it.red - it.blue) } }
        }
        assertTrue("卡片外最红处 $redness", redness > .12f)
        advanceGridFrames(1_500)
        val originalId = compose.onNodeWithTag("float-popup").fetchSemanticsNode().id
        compose.runOnIdle { state.dragging = true }
        advanceGridFrames(100)
        compose.runOnIdle {
            assertTrue(state.active)
            assertTrue(state.dragging)
        }
        compose.onNodeWithTag("float-edit").assertIsNotEnabled()
        compose.runOnIdle { assertNull(state.popupBounds) }
        compose.runOnIdle { state.dragging = false }
        advanceGridFrames(1_500)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("float-edit").assertIsEnabled()
        assertEquals(originalId, compose.onNodeWithTag("float-popup").fetchSemanticsNode().id)
        compose.runOnIdle {
            assertTrue(state.popupBounds != null)
            assertEquals(0, edits)
            assertEquals(0, deletes)
        }
        compose.onNodeWithTag("float-edit").performClick()
        compose.runOnIdle { assertEquals(1, edits) }
    }

    @Test fun lastColumnStacksCenteredActionsAroundTheCardWhileOthersUseOneRow() {
        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        showGrid(days = listOf(7, 3))
        var card = bounds("float-card")
        var edit = bounds("float-edit")
        var delete = bounds("float-delete")
        assertEquals(card.center.x, edit.center.x, 2f)
        assertEquals(card.center.x, delete.center.x, 2f)
        assertTrue(edit.bottom <= card.top + 1f)
        assertTrue(delete.top >= card.bottom - 1f)
        val screenRight = with(compose.density) { 360.dp.toPx() }
        assertTrue(edit.right <= screenRight && delete.right <= screenRight)
        compose.onNodeWithTag("float-delete").performClick()
        compose.runOnIdle { assertEquals(1, deletes); state.dismiss() }
        lift(7)
        compose.onNodeWithTag("float-edit").performClick()
        compose.runOnIdle { assertEquals(1, edits); state.dismiss() }

        lift(3)
        card = bounds("float-card")
        edit = bounds("float-edit")
        delete = bounds("float-delete")
        assertTrue(delete.top < edit.bottom && edit.top < delete.bottom)
        assertTrue(delete.center.x > edit.center.x)
        assertTrue(delete.bottom <= card.top + 1f)
    }
}
