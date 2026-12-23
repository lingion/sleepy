package com.lingion.sleepy.ui.screen.schedule

import org.junit.Assert.assertFalse
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w900dp-h1800dp-mdpi")
class ScheduleToolbarLayoutTest {
    @get:Rule val compose = createComposeRule()
    @After fun clearHistory() { UndoManager.clear() }

    private data class Case(val width: Int, val font: Float = 1f, val history: Boolean = true, val rtl: Boolean = false,
        val confirm: Boolean = history, val density: Float = 1f, val grouped: Boolean = false)

    private var case by mutableStateOf(Case(360, history = false))
    private val presses = mutableListOf<String>()

    private fun render() = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass, LocalDensity provides Density(case.density, case.font),
                LocalLayoutDirection provides if (case.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                GlassHost {
                    Box(Modifier.width(case.width.dp)) {
                        TopBar(2, 20, "2099-09-01", null, {}, {}, {}, case.confirm, {}, { presses += "上一周" }, { presses += "下一周" },
                            { presses += "选周" }, {}, {}, {})
                    }
                }
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun assertSeparated(history: Boolean, confirm: Boolean = history, minimum: Int = 32) {
        val tags = listOf("schedule_switch_table", "schedule_prev_week", "schedule_week_label", "schedule_next_week", "schedule_add_course", "schedule_share") +
            (if (history) listOf("schedule_undo", "schedule_redo") else emptyList()) +
            if (confirm) listOf("schedule_scale_keep") else emptyList()
        val boxes = tags.map(::bounds)
        for (a in boxes.indices) for (b in a + 1 until boxes.size) {
            assertTrue("${tags[a]} must not overlap ${tags[b]}: ${boxes[a]}, ${boxes[b]}", !boxes[a].overlaps(boxes[b]))
        }
        val previous = bounds("schedule_prev_week")
        val next = bounds("schedule_next_week")
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals("week navigation is centered on the entire toolbar", root.center.x, (previous.left + next.right) / 2f, .6f)
        boxes.forEach {
            assertTrue("every action stays inside the toolbar: $it, $root", it.left >= root.left - .6f && it.right <= root.right + .6f)
            assertEquals("all actions always share a single row", previous.center.y, it.center.y, 1f)
        }
        listOf("schedule_switch_table", "schedule_prev_week", "schedule_next_week", "schedule_add_course", "schedule_share").forEach {
            compose.onNodeWithTag(it).assertWidthIsAtLeast(minimum.dp).assertHeightIsAtLeast(minimum.dp)
        }
    }

    /** 从宽到窄: 先缩两侧按钮, 再把三个周次按钮并成一颗胶囊; 任何宽度都不换行、不重叠、都能点。 */
    @Test fun controlsStayOnOneCenteredRowAtEveryWidth() {
        render()
        for (next in listOf(
            Case(360, history = false), Case(360, confirm = false), Case(840), Case(520), Case(520, rtl = true), Case(440),
            Case(320, grouped = true), Case(280, 1.5f, grouped = true), Case(180, 2f, grouped = true),
            Case(120, 2f, grouped = true), Case(109, 2f, grouped = true),
        )) {
            if (next.history) UndoManager.capture(emptyList(), emptyList(), null)
            case = next
            compose.waitForIdle()
            assertSeparated(next.history, next.confirm, minimum = if (next.grouped) 1 else 32)
            val label = compose.onNodeWithTag("schedule_week_label")
            if (next.grouped) {
                val group = bounds("schedule_week_group")
                assertEquals("$next: 胶囊居中", compose.onRoot().fetchSemanticsNode().boundsInRoot.center.x, group.center.x, .001f)
                presses.clear()
                listOf("schedule_prev_week", "schedule_week_label", "schedule_next_week").forEach {
                    val child = bounds(it)
                    assertTrue("$next: $it 在胶囊内", child.left >= group.left && child.right <= group.right)
                    compose.onNodeWithTag(it).performTouchInput { click(center) }
                }
                assertEquals("$next", listOf("上一周", "选周", "下一周"), presses)
                val description = label.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
                assertTrue("短标签仍带完整说明: $description", description.contains("学期未开始") && description.contains("第 2 周"))
            } else {
                label.assertTextEquals("第 2 周")
                compose.onNodeWithTag("schedule_week_group").assertDoesNotExist()
            }
            if (next.width == 440) assertTrue("先缩两侧按钮", bounds("schedule_switch_table").width < 48f)
            if (next.width <= 280) label.assertTextEquals("2")
        }
        // 小数像素密度下完整周次文字不能被截断
        case = Case(520, history = false, density = 1.25f)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("schedule_week_label").assertTextEquals("第 2 周")
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().run { hasVisualOverflow || isLineEllipsized(0) })
    }

    @Test fun disabledRedoCannotLiftTheSharedCapsuleButEnabledUndoCan() {
        compose.mainClock.autoAdvance = false
        UndoManager.capture(emptyList(), emptyList(), null)
        case = Case(360)
        render()
        val resting = bounds("schedule_undo")
        compose.onNodeWithTag("schedule_redo").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(600)
        assertEquals("disabled half cannot raise its shared pane", resting.width, bounds("schedule_undo").width, .2f)
        compose.onNodeWithTag("schedule_redo").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithTag("schedule_undo").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(600)
        assertTrue("enabled half retains the shared optical feedback", bounds("schedule_undo").width > resting.width)
        compose.onNodeWithTag("schedule_undo").performTouchInput { up() }
    }

}
