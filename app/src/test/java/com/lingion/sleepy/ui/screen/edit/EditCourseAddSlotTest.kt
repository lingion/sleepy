package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseColorMode
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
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

/**
 * 编辑课程页点「新增一个上课时段」加出来的那张卡。
 *
 * 锁定契约:
 * 1. 新卡的编号接着本课已有的时段往下排 (已有时段从 1 开始编号)。校验提示按编号挂到卡上:
 *    新卡填得不完整时, 提示只挂在新卡上, 不会同时挂到编号相同的旧卡上。
 *
 * 新卡的颜色另见 GroupColorSavePipelineTest (跟随已落库的组色)。
 * 全程走真实界面 (AddCourseScreen) + 真实 ScheduleViewModel + 内存库 + 真实仓库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class EditCourseAddSlotTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var repo: ScheduleRepository
    private lateinit var model: ScheduleViewModel
    @Volatile private var saved = false

    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07",
        maxWeek = 16, createdAt = 0, isDefault = true)

    companion object {
        private const val GROUP_COLOR = "#FF3399DD"
    }

    private fun row(id: Long, day: Int, node: Int) = CourseEntity(
        id = id, tableId = 1, groupId = "math", courseName = "Math", day = day,
        startNode = node, step = 2, startWeek = 1, endWeek = 16,
        color = GROUP_COLOR, colorMode = CourseColorMode.GROUP)

    /** 「Math」有两个时段: 周一 1-2 节、周三 3-4 节。新加的时段落在周二 3-4 节, 与它们都不重叠。 */
    private val existing = listOf(row(1, day = 1, node = 1), row(2, day = 3, node = 3))

    @Before fun setup() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        AppPrefs.setHolidayTransfers(app, table.id, emptyList())
        runBlocking {
            db.timeTableDao().insert(table)
            db.courseDao().insertAll(existing)
        }
        compose.runOnIdle { model = ScheduleViewModel() }
        UndoManager.clear()
    }

    @After fun cleanup() {
        val job = model.viewModelScope.coroutineContext[Job]!!
        compose.runOnIdle { model.viewModelScope.cancel() }
        // 取消是异步的, 等 Room 的观察协程收尾后再关连接池
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            job.isCompleted
        }
        ReminderRescheduler.resetForTest()
        db.close()
        UndoManager.clear()
    }

    private fun waitFor(predicate: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.waitForIdle()
            predicate()
        }
    }

    private fun rows() = runBlocking { repo.getCourses(table.id) }

    private fun slotTitle(n: Int) = app.getString(R.string.slot_n, n)

    private val hexMatcher = SemanticsMatcher("hex color text") { node ->
        node.config.contains(SemanticsProperties.Text) &&
            node.config[SemanticsProperties.Text].any { Regex("#[0-9A-F]{8}").containsMatchIn(it.text) }
    }

    /** 界面上所有八位十六进制颜色值文字。 */
    private fun hexTexts(): List<String> = compose.onAllNodes(hexMatcher)
        .fetchSemanticsNodes()
        .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

    /** 进编辑页, 点开的是「时段 1」那一行; 等本课的时段回填完成 (组色一栏显示已落库的组色)。 */
    private fun show() {
        // 编辑回填只在进入页面那一刻读一次选中的课表: 先等 ViewModel 选好表再进页面
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            model.state.value.effectiveCurrentTable?.id == table.id
        }
        saved = false
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    AddCourseScreen(
                        onBack = {},
                        onSaved = { saved = true },
                        editingCourse = existing.first(),
                        viewModel = model,
                    )
                }
            }
        }
        waitFor { GROUP_COLOR in hexTexts() }
    }

    /** 滚到某个控件: performScrollToNode 保证它已组合, performScrollTo 保证它露在屏幕里。 */
    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        return compose.onNode(matcher).performScrollTo()
    }

    /** 点「新增一个上课时段」。 */
    private fun clickAddSlot() {
        scrollTo(hasText(app.getString(R.string.add_slot))).performClick()
        compose.waitForIdle()
    }

    @Test fun aSlotAddedAfterSeveralSlotsShowsItsValidationMessageOnItsOwnCardOnly() {
        show()
        clickAddSlot()

        // 页面展开着「时段 1」(点进来的就是它那一行): 先把它收起, 之后页面上只剩新卡的星期按钮
        scrollTo(hasText(slotTitle(1))).performClick()
        // 新加的是「时段 3」: 取消它唯一的星期 (周二), 再点标题把卡收起来
        scrollTo(hasText(DateUtils.localizedDay(2, app))).performClick()
        scrollTo(hasText(slotTitle(3))).performClick()
        scrollTo(hasText(app.getString(R.string.save_course))).performClick()
        compose.waitForIdle()

        // 滚到「时段 2」, 它和紧挨着的「时段 3」都在屏幕上
        scrollTo(hasText(slotTitle(2)))
        val message = app.getString(R.string.slot_at_least_one_day, 3)
        // 这条提示只出现一次 (提示原文不带顶部的圆点)
        compose.onAllNodesWithText(message).assertCountEquals(1)
        // 它挂在「时段 3」那张卡上, 卡收着也看得见
        scrollTo(hasText(message))
        compose.onNodeWithText(message).assertIsDisplayed()
        assertTrue(compose.onNodeWithText(message).getBoundsInRoot().top >=
            compose.onNodeWithText(slotTitle(3)).getBoundsInRoot().top)
        // 新卡没填完整, 保存被拦下: 库里一行不动
        assertFalse(saved)
        assertEquals(existing.toSet(), rows().toSet())
    }
}
