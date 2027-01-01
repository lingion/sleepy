package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.click
import com.lingion.sleepy.ui.theme.UiStyle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.CourseOccurrence
import com.lingion.sleepy.util.CourseOccurrences
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import kotlin.math.round
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 「调本次课」弹窗: 只改这一周的地点, 以及节次一行在滑杆和文本框之间的取舍。真实弹窗 + 内存库 + 真实仓库。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class OccurrenceEditorTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var repo: ScheduleRepository
    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07", maxWeek = 16, createdAt = 0)
    /** 导入的地点可能带首尾空白。 */
    private val course = CourseEntity(id = 7, tableId = 1, groupId = "math", courseName = "Math", room = "A101 ",
        day = 1, startNode = 3, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4")
    private val date = java.time.LocalDate.parse("2026-10-05") // 第 5 周周一
    /** 弹窗开着时非空; 保存成功 (onDismiss) 后变成空。 */
    private var editing by mutableStateOf<CourseOccurrence?>(null)

    @Before fun setup() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        AppPrefs.setHolidayTransfers(app, table.id, emptyList())
        db.timeTableDao().insert(table)
        db.courseDao().insert(course)
        UndoManager.clear()
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                editing?.let { key(it) { OccurrenceEditor(it, table, onDismiss = { editing = null }, startInEdit = true) } }
            }
        }
    }

    @After fun cleanup() { ReminderRescheduler.resetForTest(); db.close(); UndoManager.clear() }

    private fun open(edited: CourseEntity = course) {
        editing = CourseOccurrences.resolve(edited, date, emptyList())!!
        compose.waitForIdle()
    }

    private fun save() = compose.onNodeWithText(app.getString(R.string.occurrence_save)).performScrollTo().performClick()

    private fun waitFor(predicate: () -> Boolean) = compose.waitUntil(10_000) {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        compose.waitForIdle()
        predicate()
    }

    /** 什么都不改直接保存, 课程行逐字不变; 改了地点只落在这一周, 首尾空白去掉, 一次撤回复原。 */
    @Test fun roomChangeIsTrimmedAndAppliesToThisWeekOnly() = runBlocking {
        open()
        save()
        waitFor { editing == null }
        assertEquals("没改地点必须并回一条, 不得因为空白拆行", listOf(course), repo.getCourses(1))

        open()
        compose.onNodeWithTag("occurrence-room").performScrollTo().performTextReplacement(" B202 ")
        save()
        waitFor { editing == null }
        val rows = repo.getCourses(1)
        assertEquals(setOf("1-4 A101 ", "5-5 B202", "6-16 A101 "),
            rows.map { "${it.startWeek}-${it.endWeek} ${it.room}" }.toSet())
        assertEquals(3, rows.size)
        assertEquals(setOf(listOf(1, 3, 2)), rows.map { listOf(it.day, it.startNode, it.step) }.toSet())
        assertEquals("B202", repo.getCoursesForDate(table, date).single().room)
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(listOf(course), repo.getCourses(1))
    }

    @Test fun concurrentChangeIsNotOverwritten() = runBlocking {
        open()
        compose.onNodeWithTag("occurrence-room").performScrollTo().performTextReplacement("B202")
        db.courseDao().update(course.copy(room = "C303")) // 弹窗打开后另一处改了同一行
        save()
        waitFor { compose.onAllNodesWithText(app.getString(R.string.occurrence_stale)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("C303", repo.getCourses(1).single().room)
        assertTrue("被拒绝时弹窗不关", editing != null)
    }

    @Test fun confirmingUnchangedGlassTimesPreservesSecondsAndTheRecurringCourse() = runBlocking {
        val previous = AppPrefs.getUiStyle(app)
        AppPrefs.setUiStyle(app, UiStyle.LiquidGlass)
        try {
            val timed = course.copy(
                ownTime = true, isIrregularTime = true, startTime = "08:30:45", endTime = "09:40:15",
            ).normalizeNode(table.timeJson)
            db.courseDao().update(timed)
            open(timed)
            for (tag in listOf("occurrence-start", "occurrence-end")) {
                compose.onNodeWithTag(tag).performScrollTo().performTouchInput { click() }
                compose.onNodeWithTag("glass-time-wheels").assertExists()
                compose.onNodeWithText(app.getString(R.string.ok)).performClick()
            }
            save()
            waitFor { editing == null }
            assertEquals(listOf(timed), repo.getCourses(table.id))
        } finally {
            AppPrefs.setUiStyle(app, previous)
        }
    }

    @Test fun glassDateFieldRejectsSwipesAndOpensOnTap() {
        val previous = AppPrefs.getUiStyle(app)
        AppPrefs.setUiStyle(app, UiStyle.LiquidGlass)
        try {
            open()
            val field = compose.onNodeWithTag("occurrence-date").performScrollTo()
            field.performTouchInput { swipeRight() }
            compose.onNodeWithText(app.getString(R.string.ok)).assertDoesNotExist()
            field.performTouchInput { click() }
            compose.onNodeWithText(app.getString(R.string.ok)).assertExists()
            compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
            field.assertExists()
            compose.onNodeWithText(app.getString(R.string.occurrence_custom_time)).performScrollTo().performClick()
            for (tag in listOf("occurrence-start", "occurrence-end")) {
                compose.onNodeWithTag(tag).performScrollTo().performTouchInput { click() }
                compose.onNodeWithTag("glass-time-wheels").assertExists()
                compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
            }
        } finally {
            AppPrefs.setUiStyle(app, previous)
        }
    }

    private fun rangeSummary(end: Int) = app.getString(R.string.slot_summary_period_range, 3, end, end - 2)

    private fun ghostExists() = compose.onAllNodesWithTag("slider-ghost").fetchSemanticsNodes().isNotEmpty()

    private fun assertTextFields(shown: Boolean) = listOf(R.string.occurrence_node, R.string.occurrence_step).forEach {
        compose.onNodeWithText(app.getString(it)).run { if (shown) assertExists() else assertDoesNotExist() }
    }

    /** 终点滑块从 [from] 拖到 [to]: 按 material3 RangeSlider 的摆放算横坐标, 域是默认作息的 1..12 节。 */
    private fun dragEnd(from: Int, to: Int) {
        val slider = compose.onNodeWithContentDescription(rangeSummary(from))
        val size = slider.fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        fun x(value: Int) = 2f * density + round((size.width - 20f * density) * (value - 1) / 11f) + 8f * density
        slider.performTouchInput {
            down(Offset(x(from), size.height / 2f))
            repeat(6) { i -> moveTo(Offset(x(from) + (x(to) - x(from)) * (i + 1) / 6f, size.height / 2f)) }
            up()
        }
        compose.onNodeWithContentDescription(rangeSummary(to)).assertExists()
    }

    /** 普通节次用一条双头滑杆, 拖离打开时的值才出现残影; 非常规节次和标准范围外的节次保留文本框。 */
    @Test fun periodSliderMarksUnsavedChangeAndYieldsToTextFieldsOutsideItsRange() {
        open()
        assertTextFields(shown = false)
        assertFalse(ghostExists())
        dragEnd(from = 4, to = 6)
        assertTrue(ghostExists())
        dragEnd(from = 6, to = 4)
        assertFalse("拖回原值残影消失", ghostExists())
        dragEnd(from = 4, to = 6)

        editing = null
        compose.waitForIdle()
        open()
        assertFalse("重开后以当前值为准", ghostExists())
        compose.onNodeWithContentDescription(rangeSummary(4)).assertExists()

        mapOf("非常规节次" to course.copy(isIrregularNode = true), "标准范围外" to course.copy(startNode = 13, step = 1))
            .forEach { (name, edited) ->
                open(edited)
                assertTrue(name, compose.onAllNodesWithTag("occurrence-node-slider").fetchSemanticsNodes().isEmpty())
                assertTextFields(shown = true)
            }
    }

    /** 副标题用本地化完整日期, 不直接显示 ISO 字符串; 点文字也能切换自定义时间。 */
    @Test fun subtitleIsLocalizedAndCustomTimeRowTogglesFromItsLabel() {
        open()
        val formatted = date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)
            .withLocale(app.resources.configuration.locales[0]))
        compose.onNodeWithText("$formatted · ${course.nodeString(app)}").assertExists()
        compose.onNodeWithText(app.getString(R.string.occurrence_start)).assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.occurrence_custom_time)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.occurrence_start)).assertExists()
    }
}
