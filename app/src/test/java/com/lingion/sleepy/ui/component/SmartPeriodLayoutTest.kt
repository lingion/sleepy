package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.DurationOption
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 窄屏加大字体下的节次编辑器: 自动模式网格、数值框, 手动行增删。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h1800dp-mdpi")
class SmartPeriodLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun show(width: Int, style: UiStyle = UiStyle.LiquidGlass, content: @Composable () -> Unit) = compose.setContent {
        SleepyThemeProvider(darkTheme = false, themeKey = "default") {
            CompositionLocalProvider(
                LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                LocalUiStyle provides style,
                LocalDensity provides Density(1f, 1.5f),
            ) {
                GlassHost { Box(Modifier.width(width.dp)) { content() } }
            }
        }
    }

    private fun box(tag: String) = compose.onNodeWithTag(tag, true).fetchSemanticsNode().boundsInRoot

    @Test fun narrowGridWrapsIntoTouchableCellsAndKeepsLabelsWhole() {
        var width by mutableIntStateOf(264)
        show(320) {
            Box(Modifier.width(width.dp)) {
                SmartPeriodEditor(
                    config = SmartPeriodConfig(totalPeriods = 12, durations = listOf(DurationOption(30, false))),
                    onConfigChange = {}, dbgTagPrefix = "smart",
                )
            }
        }
        val cells = (0..11).map { box("smart_dur#0_pos#$it") }
        cells.forEach { assertTrue("格子可点: $it", it.width >= 47.9f && it.height >= 47.9f) }
        assertTrue("第八格之前必须换行", cells[7].top > cells[0].top)
        for (a in cells.indices) for (b in a + 1 until cells.size) assertTrue("格子 $a 与 $b 重叠", !cells[a].overlaps(cells[b]))
        val delete = box("smart_dur#0_del")
        assertTrue("输入框与删除键之间留 8dp", delete.left - box("smart_dur#0_min").right >= 7.9f)
        assertTrue("删除键可点", delete.width >= 47.9f && delete.height >= 47.9f)

        width = 216
        for (tag in listOf("smart_dur_short", "smart_dur_long", "smart_break_short", "smart_break_long")) {
            assertWhole(tag, hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag)))
        }
        for (label in listOf("每节时长", "总节数")) assertWhole(label, hasText(label))
    }

    @Test fun numberFieldEditReachesTheConfig() {
        var changed = 0
        show(216, UiStyle.Classic) { SmartPeriodEditor(SmartPeriodConfig(), { changed = it.periodMinutes }, dbgTagPrefix = "smart") }
        compose.onNodeWithTag("smart_duration").performTextReplacement("50")
        assertEquals(50, changed)
    }

    @Test fun rejectedInputShowsAnInlineReasonWithoutAToast() {
        show(400, UiStyle.Classic) { SmartPeriodEditor(SmartPeriodConfig(), {}, dbgTagPrefix = "smart") }
        compose.onNodeWithTag("smart_duration").performTextReplacement("999")
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        compose.onNodeWithText(app.getString(com.lingion.sleepy.R.string.smart_period_exceeds_day)).assertExists()
        assertEquals(null, org.robolectric.shadows.ShadowToast.getLatestToast())
    }

    @Test fun manualRowsShowWholeTimesAndTheLastRowCannotBeDeleted() {
        var rows by mutableStateOf(listOf(TimeSlotRow(1, "08:00", "08:45")))
        var width by mutableIntStateOf(216)
        var tags by mutableStateOf<String?>(null)
        show(400) {
            Box(Modifier.width(width.dp)) {
                TimeSlotEditor(rows = rows, onRowsChange = { rows = it }, reorderEnabled = false, dbgTagPrefix = tags)
            }
        }
        fun assertRows(count: Int, deletable: Int) {
            compose.onAllNodesWithTag("timeslot-row").assertCountEquals(count)
            compose.onAllNodesWithTag("timeslot-delete", useUnmergedTree = true).assertCountEquals(deletable)
            assertEquals(count, rows.size)
        }
        for (time in listOf("08:00", "08:45")) assertWhole(time, hasText(time))
        assertRows(1, deletable = 0)
        compose.onNodeWithTag("timeslot-add-row").performClick()
        assertRows(2, deletable = 2)
        compose.onAllNodesWithTag("timeslot-delete", useUnmergedTree = true)[0].performClick()
        assertRows(1, deletable = 0)

        // 宽屏显示完整节次名; 重叠的两行都就地报错, 空白行不算冲突
        width = 390
        tags = "slot"
        rows = listOf(TimeSlotRow(1, "08:00", "08:45"), TimeSlotRow(2, "08:30", "09:00"), TimeSlotRow(3, "", ""))
        val conflict = TimeTableUtils.PeriodValidationResult.Overlap(1, "08:45", 2, "08:30")
            .errorMessage(ApplicationProvider.getApplicationContext())
        compose.onAllNodesWithText(conflict, substring = true).assertCountEquals(2)
        compose.onAllNodesWithText("第2节", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag("slot_row#1_delete").performClick()
        compose.onAllNodesWithText(conflict, substring = true).assertCountEquals(0)
        compose.onNodeWithTag("slot_add").performClick()
        assertEquals(3, rows.size)
    }

    @Test fun initialManualRowsHaveFullHeightOnTheFirstFrame() {
        compose.mainClock.autoAdvance = false
        val rows = (1..3).map { TimeSlotRow(it, "", "") }
        show(400) { TimeSlotEditor(rows = rows, onRowsChange = {}) }
        val items = compose.onAllNodesWithTag("timeslot-row")
        items.assertCountEquals(3)
        repeat(3) {
            val bounds = items[it].getUnclippedBoundsInRoot()
            assertTrue("第 ${it + 1} 行首帧高度过小", bounds.bottom - bounds.top >= 40.dp)
        }
    }

    private fun assertWhole(name: String, matcher: SemanticsMatcher) {
        val layouts = compose.onAllNodes(matcher and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), true)
            .fetchSemanticsNodes()
            .flatMap { node -> mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) } }
        assertTrue("$name 没有文字排版", layouts.isNotEmpty())
        layouts.forEach {
            assertTrue(
                "$name 必须完整显示 ${it.layoutInput.text}",
                it.lineCount == 1 && it.getLineEnd(0, visibleEnd = true) == it.layoutInput.text.length &&
                    it.getLineRight(0) <= it.size.width + 0.5f,
            )
        }
    }
}
