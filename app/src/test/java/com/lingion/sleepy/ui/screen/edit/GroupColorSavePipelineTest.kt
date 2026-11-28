package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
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
 * 编辑课程页「改组色」的保存管线 (用户转述报障 2026-11-28: 改了组色点保存没有任何生效;
 * 不保存直接退出编辑页面, 改组色反而生效)。
 *
 * 锁定契约:
 * 1. 改组色并确认后点保存课程: 跟随组色的行落新色, 自定义色行和自动散色行原样不动,
 *    改色与这次保存是同一份撤回快照;
 * 2. 改组色并确认后直接返回, 不保存: 库里一行不动, 也不留下撤回快照;
 * 3. 确认对话框点取消: 页面和库都保持原组色, 之后保存也不改色;
 * 4. 没碰组色直接保存: 行与保存前逐字节一致;
 * 5. 新建课程页的「改组色」保持原样: 确认后不预览、不写库 (本次只修编辑课程)。
 *
 * 全程走真实界面 (AddCourseScreen) + 真实 ScheduleViewModel + 内存库 + 真实仓库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class GroupColorSavePipelineTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var repo: ScheduleRepository
    private lateinit var model: ScheduleViewModel
    @Volatile private var saved = false
    @Volatile private var backed = false

    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07",
        maxWeek = 16, createdAt = 0, isDefault = true)

    companion object {
        private const val GROUP_COLOR = "#FF3399DD"
        private const val OWN_COLOR = "#FFAA0000"
        private val HEX = Regex("^#[0-9A-F]{8}$")
    }

    private fun row(id: Long, day: Int, node: Int, color: String, mode: Int) = CourseEntity(
        id = id, tableId = 1, groupId = "math", courseName = "Math", day = day,
        startNode = node, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode)

    /** 同组四行: 两行跟随组色, 一行自定义色, 一行自动散色 — 改组色只应动前两行。 */
    private val originals = listOf(
        row(1, day = 1, node = 1, color = GROUP_COLOR, mode = CourseColorMode.GROUP),
        row(2, day = 3, node = 3, color = GROUP_COLOR, mode = CourseColorMode.GROUP),
        row(3, day = 5, node = 5, color = OWN_COLOR, mode = CourseColorMode.CUSTOM),
        row(4, day = 2, node = 7, color = "", mode = CourseColorMode.AUTO),
    )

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
            db.courseDao().insertAll(originals)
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

    /** 让可能还在飞行中的写库协程跑完, 之后的「什么都没发生」断言才作数。 */
    private fun settle() {
        repeat(20) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            rows()
            Thread.sleep(25)
        }
        compose.waitForIdle()
    }

    private fun rows() = runBlocking { repo.getCourses(table.id) }

    private fun rowById(id: Long) = rows().single { it.id == id }

    private val hexMatcher = SemanticsMatcher("hex color text") { node ->
        node.config.contains(SemanticsProperties.Text) &&
            node.config[SemanticsProperties.Text].any { HEX.matches(it.text) }
    }

    /** 界面上所有八位十六进制颜色值文字。 */
    private fun hexTexts(): List<String> = compose.onAllNodes(hexMatcher)
        .fetchSemanticsNodes()
        .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

    private fun show(editingCourse: CourseEntity? = originals.first()) {
        // 编辑回填只在进入页面那一刻读一次选中的课表: 先等 ViewModel 选好表再进页面
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            model.state.value.effectiveCurrentTable?.id == table.id
        }
        saved = false
        backed = false
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    AddCourseScreen(
                        onBack = { backed = true },
                        onSaved = { saved = true },
                        editingCourse = editingCourse,
                        viewModel = model,
                    )
                }
            }
        }
        if (editingCourse != null) {
            // 同组行回填完成后, 组色一栏显示已落库的组色
            waitFor { GROUP_COLOR in hexTexts() }
        } else {
            compose.onNodeWithText(app.getString(R.string.create_course)).assertExists()
        }
    }

    /** 点「改组色」, 在取色盘点一下色相滑条正中, 点确定; 停在「确认修改组色」对话框。返回选中色。 */
    private fun pickAnotherGroupColor(): String {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(app.getString(R.string.change_group_color)))
        compose.onNodeWithText(app.getString(R.string.change_group_color)).performClick()
        compose.onNodeWithTag("color-hue-slider").performTouchInput { click() }
        compose.waitForIdle()
        val picked = hexTexts().single { it != GROUP_COLOR }
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertExists()
        compose.onNodeWithText(picked).assertExists()
        return picked
    }

    /** 在「确认修改组色」对话框点确定, 等组色一栏显示新色 (保存前的预览)。 */
    private fun confirmGroupColor(picked: String) {
        compose.onNodeWithText(app.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        waitFor { picked in hexTexts() }
    }

    private fun save() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(app.getString(R.string.save_course)))
        compose.onNodeWithText(app.getString(R.string.save_course)).performClick()
        waitFor { saved }
    }

    @Test fun savingAfterChangingTheGroupColorKeepsTheNewColorOnRowsThatFollowTheGroup() {
        show()
        val picked = pickAnotherGroupColor()
        confirmGroupColor(picked)
        save()

        assertEquals(picked, rowById(1).color)
        assertEquals(picked, rowById(2).color)
        val own = rowById(3)
        assertEquals(OWN_COLOR, own.color)
        assertEquals(CourseColorMode.CUSTOM, own.colorMode)
        val auto = rowById(4)
        assertEquals("", auto.color)
        assertEquals(CourseColorMode.AUTO, auto.colorMode)
        // 改色与这次保存共用一份撤回快照: 撤回一次整体回到保存前
        assertTrue(runBlocking { repo.restoreLastSnapshot() })
        assertEquals(originals.toSet(), rows().toSet())
        assertFalse(repo.canUndo)
    }

    @Test fun leavingWithoutSavingDiscardsTheGroupColorChange() {
        show()
        val picked = pickAnotherGroupColor()
        confirmGroupColor(picked)
        compose.onNodeWithContentDescription(app.getString(R.string.back)).performClick()
        assertTrue(backed)

        settle()
        assertEquals(originals.toSet(), rows().toSet())
        assertFalse("不保存就退出, 不得留下撤回快照", repo.canUndo)
    }

    @Test fun cancellingTheConfirmationKeepsTheSavedGroupColorEvenAfterSaving() {
        show()
        val picked = pickAnotherGroupColor()
        compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        compose.waitForIdle()

        assertTrue(picked !in hexTexts())
        assertEquals(originals.toSet(), rows().toSet())
        assertFalse(repo.canUndo)

        save()
        assertEquals(originals.toSet(), rows().toSet())
    }

    @Test fun savingWithoutTouchingTheGroupColorLeavesEveryRowByteIdentical() {
        show()
        save()
        assertEquals(originals.toSet(), rows().toSet())
    }

    /**
     * 新建课程页也有「改组色」按钮, 但确认后一直不生效。本次只修编辑课程,
     * 这里锁住新建课程的行为没有被动到: 不预览新色, 不写库, 建出来的课仍是默认组色。
     */
    @Test fun creatingACourseKeepsBehavingAsBefore() {
        // 新课默认落在周一 1-2 节, 先清空旧课避免撞车确认框
        runBlocking { db.courseDao().replaceAll(table.id, emptyList()) }
        show(editingCourse = null)

        val picked = pickAnotherGroupColor()
        compose.onNodeWithText(app.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        compose.waitForIdle()
        assertTrue(picked !in hexTexts())
        assertTrue(rows().isEmpty())
        assertFalse(repo.canUndo)

        compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
            .performTextReplacement("Physics")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(app.getString(R.string.create_course_btn)))
        compose.onNodeWithText(app.getString(R.string.create_course_btn)).performClick()
        waitFor { saved }

        val created = rows().single()
        assertEquals("Physics", created.courseName)
        assertEquals(CourseColorMode.GROUP, created.colorMode)
        assertEquals("#FF6750A4", created.color)
    }
}
