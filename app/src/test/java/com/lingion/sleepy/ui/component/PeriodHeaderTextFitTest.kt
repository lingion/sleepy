package com.lingion.sleepy.ui.component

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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CourseEntity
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

/** 单元格里每段文字的完整宽高都落在单元格内。用段落自身的宽高, 不用被约束截过的布局尺寸。 */
internal fun assertHeaderTextInside(cell: SemanticsNode, message: String) {
    fun texts(node: SemanticsNode): List<SemanticsNode> =
        node.children.flatMap { listOf(it) + texts(it) }.filter { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
    val found = texts(cell)
    assertTrue("$message 没有文字", found.isNotEmpty())
    val box = cell.positionInRoot
    for (node in found) {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val paragraph = results.single().multiParagraph
        val at = "$message \"${results.single().layoutInput.text}\" at ${node.positionInRoot - box} " +
            "${paragraph.maxIntrinsicWidth}x${paragraph.height} in ${cell.size}"
        val left = node.positionInRoot.x - box.x
        val top = node.positionInRoot.y - box.y
        assertTrue(at, left >= 0f && left + paragraph.maxIntrinsicWidth <= cell.size.width)
        assertTrue(at, top >= 0f && top + paragraph.height <= cell.size.height)
        assertEquals(at, 1, paragraph.lineCount)
    }
}

/** 真实网格左侧节次栏: 任何布局、样式、滑杆极值和系统字号下都不裁字。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp-port-xhdpi")
class PeriodHeaderTextFitTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private data class Layout(val name: String, val alignment: String = "dash", val hideTime: Boolean = false, val hanging: Float = 0f)
    private data class Env(val gridScale: Float, val rowScale: Float, val systemFont: Float)

    @Before
    fun setUp() {
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPrefs.clearMemoryCachesForTesting()
    }

    // 起止时间长短不一, 连字符两侧不等宽; 到第 12 节以覆盖最长的节次文字
    private val slots = List(12) { i ->
        val (start, end) = listOf("8:00" to "8:45", "9:55" to "10:40", "10:50" to "11:35")[i % 3]
        TimeSlot("${i + 1}", LocalTime.of(8 + i, 0), LocalTime.of(8 + i, 45), start, end, i + 1, i + 1)
    }

    private val course = CourseEntity(
        id = 1, groupId = "g", tableId = 1, courseName = "高等数学", day = 1,
        startNode = 1, step = 1, startWeek = 1, endWeek = 16, color = "#FF6750A4",
    )

    @Test
    fun header_text_is_never_clipped() {
        val layouts = listOf(
            Layout("legacy"), Layout("legacy", alignment = "center"), Layout("legacy", hideTime = true),
            Layout("three_line", hanging = -1f), Layout("three_line"), Layout("three_line", hanging = 1f),
        )
        val sizes = listOf(1f to 1f, 1.5f to 0.7f, 0.7f to 1.5f, 1.5f to 1.5f, 0.7f to 0.7f)
        val envs = listOf(Env(1f, 1f, 1f), Env(1.3f, 1f, 1.5f), Env(0.7f, 0.5f, 2f))
        val case = mutableStateOf(0)
        val env = mutableStateOf(envs.first())
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(LocalDensity provides Density(2f, env.value.systemFont)) {
                    key(case.value) {
                        Box(Modifier.size(360.dp, 640.dp)) {
                            CardsGridView(
                                courses = listOf(course), timeSlots = slots, today = 3,
                                todayDate = LocalDate.of(2026, 9, 30), startDate = "2026-09-28",
                                rowHeightScale = env.value.rowScale, onCourseClick = {},
                            )
                        }
                    }
                }
            }
        }
        for (e in envs) for (layout in layouts) for (style in listOf("financial", "roman")) for ((font, width) in sizes) {
            AppPrefs.setGridScale(context, e.gridScale)
            AppPrefs.setPeriodHeaderLayout(context, layout.name)
            AppPrefs.setPeriodHeaderTimeAlignment(context, layout.alignment)
            AppPrefs.setPeriodHeaderHideTime(context, layout.hideTime)
            AppPrefs.setPeriodHeaderHanging(context, layout.hanging)
            AppPrefs.setPeriodHeaderStyle(context, style)
            AppPrefs.setPeriodHeaderShowX(context, style == "financial")
            AppPrefs.setPeriodHeaderFontScale(context, font)
            AppPrefs.setPeriodHeaderWidthScale(context, width)
            compose.runOnIdle { env.value = e; case.value++ }
            compose.waitForIdle()
            val cells = compose.onAllNodesWithTag("period-header-cell", useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals(slots.size, cells.size)
            for (cell in cells) assertHeaderTextInside(cell, "$e $layout $style font=$font width=$width")
        }
    }
}
