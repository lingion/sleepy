package com.lingion.sleepy.ui.screen.mine

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.component.CardsGridView
import com.lingion.sleepy.ui.component.GridEnvironment
import com.lingion.sleepy.ui.component.TimeSlot
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 设置页预览里的卡片与真实网格里的卡片一样大, 文字的位置和字号也一样。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp-port-xhdpi")
class GridPreviewSizeTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private enum class Page { Grid, Header, CardText }

    private data class Case(
        val gridScale: Float = 1f,
        val rowScale: Float = 1f,
        val adaptive: Boolean = false,
        val systemFont: Float = 1f,
        val layout: String = "legacy",
        val alignment: String = "dash",
        val style: String = "arabic",
        val fontScale: Float = 1f,
        val widthScale: Float = 1f,
        val days: Set<Int> = (1..7).toSet(),
    )

    private data class DrawnText(val text: String, val x: Float, val y: Float, val fontSize: Float)
    private data class Cell(val size: IntSize, val texts: List<DrawnText>)
    private data class GridSizes(val header: Cell, val onePeriod: IntSize, val twoPeriodsHeight: Float)

    private val slots = List(12) { i ->
        val (start, end) = listOf("8:00" to "8:45", "9:55" to "10:40", "10:50" to "11:35")[i % 3]
        TimeSlot("${i + 1}", LocalTime.of(8 + i, 0), LocalTime.of(8 + i, 45), start, end, i + 1, i + 1)
    }
    private val course = CourseEntity(
        id = 1, groupId = "g", tableId = 1, courseName = "高等数学", day = 1,
        startNode = 1, step = 1, startWeek = 1, endWeek = 16, color = "#FF6750A4",
    )

    private val page = mutableStateOf(Page.Grid)
    private val case = mutableStateOf(Case())
    private val visit = mutableStateOf(0)

    @Before
    fun setUp() {
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPrefs.clearMemoryCachesForTesting()
        GridEnvironment.last = null
    }

    private fun start() = compose.setContent {
        CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(LocalDensity provides Density(2f, case.value.systemFont)) {
                    key(visit.value) {
                        when (page.value) {
                            Page.Grid -> Box(Modifier.size(360.dp, 640.dp)) {
                                CardsGridView(
                                    courses = listOf(course), timeSlots = slots, today = 3,
                                    todayDate = LocalDate.of(2026, 9, 30), startDate = "2026-09-28",
                                    visibleDays = case.value.days,
                                    rowHeightScale = case.value.rowScale, onCourseClick = {},
                                )
                            }
                            Page.Header -> PeriodHeaderSettingsScreen(onBack = {})
                            Page.CardText -> GridTextSettingsScreen(onBack = {})
                        }
                    }
                }
            }
        }
    }

    private fun open(target: Page, next: Case) {
        AppPrefs.setGridScale(context, next.gridScale)
        AppPrefs.setGridRowScale(context, next.rowScale)
        AppPrefs.setGridAdaptiveHeight(context, next.adaptive)
        AppPrefs.setVisibleDays(context, next.days)
        AppPrefs.setPeriodHeaderLayout(context, next.layout)
        AppPrefs.setPeriodHeaderTimeAlignment(context, next.alignment)
        AppPrefs.setPeriodHeaderStyle(context, next.style)
        AppPrefs.setPeriodHeaderFontScale(context, next.fontScale)
        AppPrefs.setPeriodHeaderWidthScale(context, next.widthScale)
        compose.runOnIdle { case.value = next; page.value = target; visit.value++ }
        compose.waitForIdle()
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

    private fun cell(node: SemanticsNode): Cell {
        fun all(parent: SemanticsNode): List<SemanticsNode> = parent.children.flatMap { listOf(it) + all(it) }
        val texts = all(node).mapNotNull { child ->
            val action = child.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return@mapNotNull null
            val result = mutableListOf<TextLayoutResult>().also { action(it) }.single()
            val at = child.positionInRoot - node.positionInRoot
            DrawnText(result.layoutInput.text.text, at.x, at.y, result.layoutInput.style.fontSize.value)
        }
        return Cell(node.size, texts)
    }

    private fun measureGrid(next: Case): GridSizes {
        open(Page.Grid, next)
        val first = node("add-course-2-1")
        val second = node("add-course-2-2")
        return GridSizes(
            header = cell(compose.onAllNodesWithTag("period-header-cell", useUnmergedTree = true).fetchSemanticsNodes().last()),
            onePeriod = first.size,
            twoPeriodsHeight = second.positionInRoot.y + second.size.height - first.positionInRoot.y,
        )
    }

    private fun assertSameSize(message: String, expected: IntSize, actual: IntSize) {
        assertEquals("$message 宽", expected.width.toFloat(), actual.width.toFloat(), 1f)
        assertEquals("$message 高", expected.height.toFloat(), actual.height.toFloat(), 1f)
    }

    private fun assertHeaderPreview(expected: Cell, case: Case) {
        val actual = cell(node("header-style-card-${case.style}"))
        assertSameSize("$case 节次卡", expected.size, actual.size)
        assertEquals("$case", expected.texts.map { it.text }, actual.texts.map { it.text })
        assertTrue("$case 没有文字", actual.texts.isNotEmpty())
        expected.texts.zip(actual.texts).forEach { (grid, preview) ->
            assertEquals("$case ${grid.text} 字号", grid.fontSize, preview.fontSize, 0.05f)
            assertEquals("$case ${grid.text} 左右", grid.x, preview.x, 1f)
            assertEquals("$case ${grid.text} 上下", grid.y, preview.y, 1f)
        }
    }

    private fun assertCardTextPreview(expected: GridSizes, case: Case) {
        assertSameSize("$case 一节课", expected.onePeriod, node("grid-text-preview-card-0").size)
        val two = node("grid-text-preview-card-1").size
        assertSameSize("$case 两节课", IntSize(expected.onePeriod.width, expected.twoPeriodsHeight.toInt()), two)
    }

    @Test
    fun previews_match_the_rendered_grid() {
        start()
        val cases = listOf(
            Case(),
            Case(layout = "three_line"),
            Case(gridScale = 0.7f, style = "roman"),
            Case(gridScale = 1.3f, layout = "three_line", style = "financial"),
            Case(rowScale = 1.5f, alignment = "center", fontScale = 1.5f),
            Case(rowScale = 0.7f, layout = "three_line", widthScale = 0.7f),
            Case(adaptive = true, style = "chinese", widthScale = 1.5f),
            Case(adaptive = true, layout = "three_line", gridScale = 1.3f),
            Case(systemFont = 1.5f, layout = "three_line", style = "circled"),
            Case(systemFont = 1.5f, fontScale = 0.7f, widthScale = 1.5f),
            Case(days = (1..5).toSet()),
        )
        for (next in cases) {
            val grid = measureGrid(next)
            open(Page.Header, next)
            assertHeaderPreview(grid.header, next)
            open(Page.CardText, next)
            assertCardTextPreview(grid, next)
        }
    }

    /** 改完网格缩放、行高或自适应后直接进预览, 不必先回到课表。 */
    @Test
    fun previews_follow_grid_settings_changed_after_the_grid_was_drawn() {
        start()
        val changes = listOf(
            Case(gridScale = 1.3f), Case(rowScale = 1.4f, layout = "three_line"),
            Case(adaptive = true), Case(days = (1..5).toSet()),
        )
        for (next in changes) {
            measureGrid(Case())
            open(Page.Header, next)
            val header = cell(node("header-style-card-${next.style}"))
            open(Page.CardText, next)
            val card = node("grid-text-preview-card-0").size
            val grid = measureGrid(next)
            assertSameSize("$next 节次卡", grid.header.size, header.size)
            assertSameSize("$next 一节课", grid.onePeriod, card)
        }
    }

    /** 还没画过网格时按屏幕估算, 两页都能打开。 */
    @Test
    fun previews_open_before_any_grid_was_drawn() {
        page.value = Page.Header
        start()
        for (tag in listOf("header-style-card-arabic", "header-style-card-roman")) {
            assertTrue(tag, node(tag).size.let { it.width > 0 && it.height > 0 })
        }
        open(Page.CardText, Case())
        assertTrue(node("grid-text-preview-card-1").size.let { it.width > 0 && it.height > 0 })
    }
}
