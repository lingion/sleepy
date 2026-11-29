package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.lingion.sleepy.util.CourseColorUtil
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
 * 课程编辑页和新建课程页「改组色」的保存管线。
 * 起因是编辑课程页的报障 (2026-11-28): 改了组色点保存没有任何生效;
 * 不保存直接退出编辑页面, 改组色反而生效。
 *
 * 锁定契约 (编辑课程页和新建课程页走同一条改组色逻辑, 两个页面各锁一遍):
 * 1. 改组色并确认后保存课程 / 创建课程: 跟随组色的行落新色, 自定义色行和自动散色行
 *    原样不动; 编辑页里改色与这次保存是同一份撤回快照;
 * 2. 改组色并确认后直接返回, 不保存 / 不创建: 库里一行不动, 也不留下撤回快照;
 * 3. 确认对话框点取消: 页面和库都保持原组色, 之后保存 / 创建也不改色;
 * 4. 没碰组色直接保存: 行与保存前逐字节一致;
 * 5. 新建课程页从确认到点「创建课程」之间只进草稿: 页面预览新色, 库里不写任何东西;
 * 6. 编辑课程时新增的时段跟随已落库的组色: 没改组色也要把组色写给「跟随组色却没有颜色值」的行。
 *
 * 新课与已有课程同名时走同名课程模式 (2026-11-29): 新建页不再直接创建同名课,
 * 「在同名课程基础上修改」带过去的时段算这门课新增的时段, 落的是上面第 6 条和第 1 条的规则;
 * 带过去的是填过的时段卡, 没动过的空白卡不带 (见文末「同名课程」一节)。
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
        /** 「未设置」的占位色值 */
        private const val UNSET = "#FF6750A4"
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

    /** 换一批已落库的行再进编辑页, 点开的是其中第一行; 等回填完成 (组色一栏显示 shownGroupColorHex)。 */
    private fun showCourseEditing(rows: List<CourseEntity>, shownGroupColorHex: String) {
        enterCourseEditing(rows)
        waitFor { shownGroupColorHex in hexTexts() }
    }

    /** 换一批已落库的行再进编辑页, 点开的是其中第一行。回填是异步的, 调用方自己等。 */
    private fun enterCourseEditing(rows: List<CourseEntity>) {
        runBlocking { db.courseDao().replaceAll(table.id, rows) }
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
                        editingCourse = rows.first(),
                        viewModel = model,
                    )
                }
            }
        }
    }

    /** 课表给这一行上的色 (亮色主题, 按行取色的入口)。 */
    private fun rendered(row: CourseEntity) =
        CourseColorUtil.pickCourseColorIntWithGroupRows(row, rows(), isDark = false, neutralColorInt = 0)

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

    // ── 新建课程页的公共步骤 ──

    /** 滚到某个控件: performScrollToNode 保证它已组合, performScrollTo 保证它露在屏幕里。 */
    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        return compose.onNode(matcher).performScrollTo()
    }

    private fun slotTitle(n: Int) = app.getString(R.string.slot_n, n)

    /** 新建课程页: 首张时段卡落在周一 1-2 节, 先清空旧课避免撞车确认框。 */
    private fun showNewCoursePage() {
        runBlocking { db.courseDao().replaceAll(table.id, emptyList()) }
        show(editingCourse = null)
    }

    private fun typeName(name: String) {
        compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
            .performTextReplacement(name)
    }

    private fun createCourse() {
        scrollTo(hasText(app.getString(R.string.create_course_btn))).performClick()
        waitFor { saved }
    }

    private fun back() {
        compose.onNodeWithContentDescription(app.getString(R.string.back)).performClick()
        assertTrue(backed)
    }

    /** 收起「时段 1」: 之后页面上只剩第二张卡的颜色开关, 不会点错卡。 */
    private fun collapseFirstSlot() {
        scrollTo(hasText(slotTitle(1))).performClick()
        compose.onAllNodesWithTag("course-color-custom-switch").assertCountEquals(0)
    }

    /** 点「新增一个上课时段」: 新卡落在周二 3-4 节, 与首卡不重叠。 */
    private fun clickAddSlot() {
        scrollTo(hasText(app.getString(R.string.add_slot))).performClick()
        compose.waitForIdle()
    }

    /** 点「新增一个上课时段」, 再滚到新加的「时段 2」。 */
    private fun addSecondSlot() {
        clickAddSlot()
        scrollTo(hasText(slotTitle(2)))
    }

    private fun turnSecondSlotToAutomatic() {
        scrollTo(hasTestTag("course-color-custom-switch"))
        compose.onAllNodesWithTag("course-color-custom-switch").assertCountEquals(1)
        compose.onNodeWithTag("course-color-custom-switch").performClick()
        scrollTo(hasTestTag("course-color-auto"))
    }

    /**
     * 第二张卡拨到自动散色后点自定义色块, 在取色盘把色相滑条点到四分之一处再确定。
     * 返回它自己的色值 (与点在滑条正中得到的组色不同)。
     */
    private fun giveSecondSlotItsOwnColor(picked: String): String {
        turnSecondSlotToAutomatic()
        scrollTo(hasTestTag("course-color-custom")).performClick()
        compose.onNodeWithTag("color-hue-slider").performTouchInput { click(Offset(width * 0.25f, height / 2f)) }
        compose.waitForIdle()
        val own = hexTexts().single { it != picked }
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        scrollTo(hasText(own))
        return own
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
     * 编辑课程时点「新增一个上课时段」, 新卡默认「跟随组色」但没有自己的颜色值。
     * 本课组色是自定义色时, 新卡保存后必须也是这个色; 否则它落成「未设置」, 课表上显示成另一种颜色。
     */
    @Test fun aSlotAddedWhileEditingFollowsTheSavedGroupColor() {
        show()
        addSecondSlot()
        save()

        val added = rows().single { it.day == 2 && it.startNode == 3 }
        assertEquals(CourseColorMode.GROUP, added.colorMode)
        assertEquals(GROUP_COLOR, added.color)
        // 课表上这一段和这门课的其它节次是同一个颜色
        assertEquals(rendered(rowById(1)), rendered(added))
        assertEquals(originals.toSet(), rows().filter { it.id <= 4L }.toSet())
    }

    /** 库里已有「跟随组色却没有颜色值」的行 (旧版本新增时段留下的), 保存课程时补上组色。 */
    @Test fun savingFillsRowsThatFollowTheGroupWithoutAColor() {
        runBlocking { db.courseDao().insert(row(5, day = 4, node = 1, color = UNSET, mode = CourseColorMode.GROUP)) }
        show()
        save()

        assertEquals(GROUP_COLOR, rowById(5).color)
        assertEquals(originals.toSet(), rows().filter { it.id <= 4L }.toSet())
    }

    /**
     * 本课的节次都不跟随组色时, 组色一栏显示的是第一节自己的颜色。
     * 新增的时段在页面上预览的就是这个色, 保存后也落在它上面, 不能变成另一种自动色。
     */
    @Test fun aSlotAddedToACourseWithoutSlotsFollowingTheGroupTakesTheColorShownAsGroupColor() {
        val existing = listOf(
            row(1, day = 1, node = 1, color = OWN_COLOR, mode = CourseColorMode.CUSTOM),
            row(2, day = 3, node = 3, color = "", mode = CourseColorMode.AUTO),
        )
        showCourseEditing(existing, shownGroupColorHex = OWN_COLOR)
        clickAddSlot()
        save()

        val added = rows().single { it.day == 2 && it.startNode == 3 }
        assertEquals(CourseColorMode.GROUP, added.colorMode)
        assertEquals(OWN_COLOR, added.color)
        assertEquals(existing.toSet(), rows().filter { it.id <= 2L }.toSet())
    }

    // ── 新建课程页: 与编辑课程页同一套规则 ──

    /**
     * 新建课程页的「改组色」同样生效: 确认后先进草稿并在页面预览, 点「创建课程」时
     * 写进新课里跟随组色的行。确认到创建之间库里不写任何东西。
     */
    @Test fun creatingACourseAppliesThePickedGroupColorToRowsThatFollowTheGroup() {
        showNewCoursePage()
        typeName("Physics")
        val picked = pickAnotherGroupColor()
        compose.onNodeWithText(app.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        // 确认后只进草稿: 页面预览新色, 库里一行没有, 也不留撤回快照
        waitFor { picked in hexTexts() }
        assertTrue(rows().isEmpty())
        assertFalse(repo.canUndo)

        createCourse()

        val created = rows().single()
        assertEquals("Physics", created.courseName)
        assertEquals(CourseColorMode.GROUP, created.colorMode)
        assertEquals(picked, created.color)
    }

    /** 新建课程页: 改了组色, 只有跟随组色的时段落新色, 自动散色的时段保持自动。 */
    @Test fun creatingACourseKeepsTheSlotOnAutomaticColorAutomatic() {
        showNewCoursePage()
        typeName("Physics")
        val picked = pickAnotherGroupColor()
        confirmGroupColor(picked)

        collapseFirstSlot()
        addSecondSlot()
        turnSecondSlotToAutomatic()
        createCourse()

        assertEquals(picked, rows().single { it.day == 1 }.color)
        val automatic = rows().single { it.day == 2 }
        assertEquals(CourseColorMode.AUTO, automatic.colorMode)
        assertEquals("", automatic.color)
    }

    /** 新建课程页: 改了组色, 自定义色的时段保持自己的颜色。 */
    @Test fun creatingACourseKeepsTheSlotWithItsOwnColorOnItsOwnColor() {
        showNewCoursePage()
        typeName("Physics")
        val picked = pickAnotherGroupColor()
        confirmGroupColor(picked)

        collapseFirstSlot()
        addSecondSlot()
        val own = giveSecondSlotItsOwnColor(picked)
        createCourse()

        assertEquals(picked, rows().single { it.day == 1 }.color)
        val custom = rows().single { it.day == 2 }
        assertEquals(CourseColorMode.CUSTOM, custom.colorMode)
        assertEquals(own, custom.color)
    }

    /** 新建课程页: 改了组色不点「创建课程」直接返回, 什么都不留。 */
    @Test fun leavingTheNewCoursePageWithoutCreatingDiscardsTheGroupColorChange() {
        showNewCoursePage()
        typeName("Physics")
        val picked = pickAnotherGroupColor()
        confirmGroupColor(picked)
        back()

        settle()
        assertTrue(rows().isEmpty())
        assertFalse("不创建就退出, 不得留下撤回快照", repo.canUndo)
    }

    /** 新建课程页: 确认对话框点取消, 之后创建出来的课仍是自动色。 */
    @Test fun cancellingTheConfirmationInTheNewCoursePageKeepsTheAutomaticColorEvenAfterCreating() {
        showNewCoursePage()
        typeName("Physics")
        val picked = pickAnotherGroupColor()
        compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        compose.waitForIdle()

        assertTrue(picked !in hexTexts())
        assertTrue(rows().isEmpty())
        assertFalse(repo.canUndo)

        createCourse()

        val created = rows().single()
        assertEquals(CourseColorMode.GROUP, created.colorMode)
        assertFalse(CourseColorUtil.hasCustomColor(created))
    }

    // ── 同名课程: 带进已有课程的是填过的时段 ──

    private val modifyExistingText get() = app.getString(R.string.course_name_modify_existing)
    private val sunday get() = DateUtils.localizedDay(7, app)

    /** 新建课程页, 库里先放好一门「Math」。同名提示看的是 ViewModel 装进来的课程, 先等它装好。 */
    private fun showNewCoursePageNextTo(existing: List<CourseEntity>) {
        runBlocking { db.courseDao().replaceAll(table.id, existing) }
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            model.state.value.effectiveCurrentTable?.id == table.id &&
                model.state.value.courses.map { it.id }.toSet() == existing.map { it.id }.toSet()
        }
        show(editingCourse = null)
    }

    /** 输入与已有课程同名的课名, 等同名提示出来。 */
    private fun typeTheSameName() {
        typeName("Math")
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.waitForIdle()
            compose.onAllNodesWithText(modifyExistingText).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** 点「在同名课程基础上修改」, 等页面转成那门课的编辑页、时段回填完成。 */
    private fun modifyTheExistingCourse() {
        scrollTo(hasText(modifyExistingText)).performClick()
        compose.onNodeWithText(app.getString(R.string.edit_course)).assertExists()
        // 回填完成后组色一栏才显示已落库的组色; 落地滚动可能把组色一栏滚出屏幕, 所以每次先滚回去看
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.onNode(hasScrollToNodeAction())
                .performScrollToNode(hasText(app.getString(R.string.change_group_color)))
            GROUP_COLOR in hexTexts()
        }
    }

    private fun switchToTheExistingCourse() {
        typeTheSameName()
        modifyTheExistingCourse()
    }

    /** 「与已有课程时间冲突」弹窗是否在屏幕上。 */
    private fun conflictDialogIsShown(): Boolean =
        compose.onAllNodesWithText(app.getString(R.string.conflict_detail_title)).fetchSemanticsNodes().isNotEmpty()

    /** 新建页开头那张卡是周一 1-2 节的空白卡。只输了课名就转去修改已有的课、再保存: 它不算填过的时段, 不往已有的课里加。 */
    @Test fun anUntouchedDefaultCardIsNotAddedToTheExistingCourse() {
        val existing = originals.filter { it.day != 1 }
        showNewCoursePageNextTo(existing)
        switchToTheExistingCourse()
        save()

        assertEquals(existing.toSet(), rows().toSet())
    }

    /** 已有的课在周一 1-2 节本来就有一节课: 没动过的空白卡不算另一节课, 保存直接完成, 不被撞车明细挡住, 库里一行不动。 */
    @Test fun anUntouchedDefaultCardDoesNotClashWithTheSlotTheCourseAlreadyHas() {
        val existing = originals.map {
            if (it.day == 1) it.copy(room = "A101", teacher = "Ms. Li", note = "Bring the book",
                color = OWN_COLOR, colorMode = CourseColorMode.CUSTOM) else it
        }
        showNewCoursePageNextTo(existing)
        switchToTheExistingCourse()
        scrollTo(hasText(app.getString(R.string.save_course))).performClick()
        // 保存要么直接完成, 要么被撞车明细挡住: 等到其中一种, 再看是哪一种
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.waitForIdle()
            saved || conflictDialogIsShown()
        }

        assertTrue("保存应直接完成", saved)
        assertFalse("没动过的空白卡不该和本课已有的时段撞车", conflictDialogIsShown())
        assertEquals(existing.toSet(), rows().toSet())
    }

    /** 「新增一个上课时段」加上去、一直没填的第二张卡同样不带; 填过的那张 (加了周日) 照常带过去。 */
    @Test fun aSecondSlotThatWasAddedButNeverFilledIsNotCarriedEither() {
        val existing = originals.filter { it.day != 1 }
        showNewCoursePageNextTo(existing)
        typeTheSameName()
        scrollTo(hasText(sunday)).performClick()
        clickAddSlot()
        modifyTheExistingCourse()
        save()

        val added = rows().filter { it.id !in existing.map { it.id } }
        assertEquals(setOf(1, 7), added.map { it.day }.toSet())
        assertEquals("周一和周日各一行, 没有周二 3-4 节", 2, added.size)
        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
    }

    // ── 回填之后的落地 ──

    /** 只有一个时段的课 (库里一行, 回填成一张卡): 回填前后卡数不变。 */
    private val oneSlotCourse = listOf(row(1, day = 3, node = 3, color = GROUP_COLOR, mode = CourseColorMode.GROUP))

    private fun assertExpanded(title: String) = compose.onNodeWithText(title)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, app.getString(R.string.accordion_expanded)))
    private fun assertCollapsed(title: String) = compose.onNodeWithText(title)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, app.getString(R.string.accordion_collapsed)))

    /**
     * 本课只有一个时段时, 回填前后卡数不变 (占位卡换成回填出来的那张), 只看卡数的话落地那一步不会再跑:
     * 打开时这张卡是收起的, 落地守卫还指着已经换掉的占位卡; 用户展开它、再收起、点「新增一个上课时段」,
     * 它又被强行撑开。现在回填完重新落一次地: 打开时这张卡是展开的, 收起之后新增时段也不再被撑开。
     */
    @Test fun theOnlySlotOfACourseOpensExpandedAndStaysCollapsedAfterASlotIsAdded() {
        enterCourseEditing(oneSlotCourse)
        // 页面落在时段卡上, 基础信息卡在屏幕外: 滚回去, 等组色一栏显示已落库的组色 (回填完成)
        waitFor {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(app.getString(R.string.change_group_color)))
            GROUP_COLOR in hexTexts()
        }

        scrollTo(hasText(slotTitle(1)))
        assertExpanded(slotTitle(1))
        compose.onNodeWithText(slotTitle(1)).performClick()
        clickAddSlot()

        scrollTo(hasText(slotTitle(1)))
        assertCollapsed(slotTitle(1))
        assertExpanded(slotTitle(2))
    }

    /** 带着一张填过的卡转进只有一个时段的课, 道理相同: 带过来的卡落地后保持展开, 用户收起它再新增时段, 它不会被强行撑开。 */
    @Test fun aCarriedCardStaysCollapsedAfterASlotIsAddedToACourseWithOneSlot() {
        showNewCoursePageNextTo(oneSlotCourse)
        typeTheSameName()
        scrollTo(hasText(sunday)).performClick()
        modifyTheExistingCourse()

        scrollTo(hasText(slotTitle(2)))
        assertExpanded(slotTitle(2))
        compose.onNodeWithText(slotTitle(2)).performClick()
        clickAddSlot()

        scrollTo(hasText(slotTitle(2)))
        assertCollapsed(slotTitle(2))
        assertExpanded(slotTitle(3))
    }
}
