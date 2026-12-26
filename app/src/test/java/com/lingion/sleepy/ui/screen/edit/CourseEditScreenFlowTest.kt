package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import com.lingion.sleepy.awaitOnMainLooper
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
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.abs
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
 * 新建和编辑课程页的完整流程: 真实界面 (AddCourseScreen) + 真实 ScheduleViewModel + 内存库 + 真实仓库。
 *
 * 组色: 确认后只进草稿并预览, 保存时才写给跟随组色的行; 自定义色和自动散色的行不动; 与这次保存共用一份撤回快照。
 * 同名课程: 新课与当前课表里的课同名时不能创建, 可以改名, 也可以带着填过的时段卡转进那门课的编辑页。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-mdpi", application = SleepyApp::class)
class CourseEditScreenFlowTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private val queries = QueryExecutor()
    private lateinit var repo: ScheduleRepository
    private lateinit var model: ScheduleViewModel
    @Volatile private var saved = false
    @Volatile private var backed = false

    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07",
        maxWeek = 16, createdAt = 0, isDefault = true)

    private fun row(id: Long, day: Int, node: Int, color: String = GROUP_COLOR, mode: Int = CourseColorMode.GROUP) =
        CourseEntity(id = id, tableId = 1, groupId = "math", courseName = "Math", day = day,
            startNode = node, step = 2, startWeek = 1, endWeek = 16, color = color, colorMode = mode)

    /** 两行跟随组色, 一行自定义色, 一行自动散色; 都不在周一 1-2 节 (新建页首卡的默认位置)。 */
    private val math = listOf(
        row(1, day = 3, node = 3),
        row(2, day = 5, node = 1),
        row(3, day = 2, node = 7, color = OWN_COLOR, mode = CourseColorMode.CUSTOM),
        row(4, day = 4, node = 5, color = "", mode = CourseColorMode.AUTO),
    )

    @Before fun setup() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries()
            .setQueryExecutor(queries).setTransactionExecutor(queries.pool).build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        AppPrefs.setHolidayTransfers(app, table.id, emptyList())
        runBlocking { db.timeTableDao().insert(table) }
        model = ScheduleViewModel()
        UndoManager.clear()
    }

    @After fun cleanup() {
        val job = model.viewModelScope.coroutineContext[Job]!!
        model.viewModelScope.cancel()
        // 取消是异步的, 等 Room 的观察协程收尾后再关连接池
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            job.isCompleted
        }
        ReminderRescheduler.resetForTest()
        db.close()
        queries.pool.shutdown()
        UndoManager.clear()
    }

    private fun waitFor(predicate: () -> Boolean) = try {
        compose.waitUntil(20_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.waitForIdle()
            predicate()
        }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("等不到要的界面状态。${screenState()}", e)
    }

    /** 超时时留下的现场: 选中的课表、列表滚动位置、界面上的文字和各自的纵坐标。 */
    private fun screenState(): String {
        val scroll = compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes()
            .map { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
            .map { "${it?.value?.invoke()}/${it?.maxValue?.invoke()}" }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString("") { it.text } + "@" + node.boundsInRoot.top.toInt() }
        return "选中课表=${model.state.value.selectedTableId} 滚动=$scroll 界面=$texts"
    }

    private fun rows() = runBlocking { repo.getCourses(table.id) }

    /** 让可能还在飞行中的写库协程跑完, 再断言库里一行没动、也没有撤回快照。 */
    private fun assertNothingWritten(expected: List<CourseEntity>) {
        repeat(8) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            rows()
            Thread.sleep(25)
        }
        compose.waitForIdle()
        assertEquals(expected.toSet(), rows().toSet())
        assertFalse("没有保存就不得留下撤回快照", repo.canUndo)
    }

    private fun assertStillThere(existing: List<CourseEntity>) =
        assertEquals(existing.toSet(), rows().filter { r -> existing.any { it.id == r.id } }.toSet())

    private fun string(id: Int, vararg args: Any) = app.getString(id, *args)
    private fun day(n: Int) = DateUtils.localizedDay(n, app)
    private fun slotTitle(n: Int) = string(R.string.slot_n, n)
    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** 库里放好 [existing], 等 ViewModel 装进课程列表 (同名提示看的就是它) 再进页面。 */
    private fun show(existing: List<CourseEntity>, editing: Boolean = false, initialSlot: InitialCourseSlot? = null, queriesReturnAtOnce: Boolean = false) {
        runBlocking { db.courseDao().replaceAll(table.id, existing) }
        awaitOnMainLooper(20_000) {
            model.state.value.effectiveCurrentTable?.id == table.id &&
                model.state.value.courses.map { it.id }.toSet() == existing.map { it.id }.toSet()
        }
        queries.returnAtOnce = queriesReturnAtOnce
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    AddCourseScreen(
                        onBack = { backed = true },
                        onSaved = { saved = true },
                        editingCourse = if (editing) existing.first() else null,
                        initialSlot = initialSlot,
                        viewModel = model,
                    )
                }
            }
        }
    }

    /** 能按项滚动的列表先滚到那一项 (保证它已组合), 再把它滚进屏幕。 */
    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val paged = compose.onAllNodes(hasScrollToNodeAction())
        if (paged.fetchSemanticsNodes().isNotEmpty()) paged[0].performScrollToNode(matcher)
        return compose.onNode(matcher).performScrollTo()
    }

    private fun tap(text: String) {
        scrollTo(hasText(text)).performClick()
        compose.waitForIdle()
    }

    /** 保存按钮固定在页面底部, 不在可滚动区域里, 直接按它。 */
    private fun saveButton(button: Int = R.string.save_course) = compose.onNode(hasText(string(button)) and hasClickAction())

    private fun tapSave(button: Int = R.string.save_course) {
        saveButton(button).performClick()
        compose.waitForIdle()
    }

    private fun save(button: Int = R.string.save_course) {
        tapSave(button)
        waitFor { saved }
    }

    private fun nameField() = compose.onNode(hasSetTextAction() and hasText(string(R.string.course_name_required)))

    private fun typeName(name: String) {
        scrollTo(hasSetTextAction() and hasText(string(R.string.course_name_required))).performTextReplacement(name)
        compose.waitForIdle()
    }

    /** 界面上所有八位十六进制颜色值文字。 */
    private fun hexTexts(): List<String> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        .fetchSemanticsNodes()
        .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
        .filter(HEX::matches)

    /** 等本课时段回填完成: 滚回基础信息卡, 组色一栏显示 [hex]。 */
    private fun waitForGroupColor(hex: String) = waitFor {
        scrollTo(hasText(string(R.string.change_group_color)))
        hex in hexTexts()
    }

    /** 点「改组色」, 在取色盘点一下色相滑条正中再确定; 停在「确认修改组色」对话框。返回选中色。 */
    private fun pickGroupColor(): String {
        tap(string(R.string.change_group_color))
        compose.onNodeWithTag("color-hue-slider").performTouchInput { click() }
        compose.waitForIdle()
        val picked = hexTexts().single { it != GROUP_COLOR }
        compose.onNodeWithText(string(R.string.ok)).performClick()
        compose.onNodeWithText(string(R.string.group_color_confirm_title)).assertExists()
        compose.onNodeWithText(picked).assertExists()
        return picked
    }

    private fun answerGroupColorDialog(button: Int) {
        compose.onNodeWithText(string(button)).performClick()
        compose.onNodeWithText(string(R.string.group_color_confirm_title)).assertDoesNotExist()
    }

    private fun assertExpanded(title: String) = assertAccordion(title, R.string.accordion_expanded)
    private fun assertCollapsed(title: String) = assertAccordion(title, R.string.accordion_collapsed)
    private fun assertAccordion(title: String, state: Int) = scrollTo(hasText(title))
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, string(state)))

    /** 这张卡的摘要里写着星期几。卡收起时摘要照样显示。 */
    private fun cardDays(title: String): Set<Int> {
        val texts = scrollTo(hasText(title)).fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        return (1..7).filterTo(mutableSetOf()) { n -> texts.any { day(n) in it } }
    }

    private val warning get() = string(R.string.course_name_exists)
    private val modify get() = string(R.string.course_name_modify_existing)

    /** 点「在同名课程基础上修改」, 等页面转成那门课的编辑页、时段回填完成。 */
    private fun switchToExisting(shownGroupColor: String = GROUP_COLOR) {
        tap(modify)
        compose.onNodeWithText(string(R.string.edit_course)).assertExists()
        waitForGroupColor(shownGroupColor)
        compose.onNodeWithText(warning).assertDoesNotExist()
    }

    /**
     * 取消 [title] 这张展开着的卡上的星期 [days], 收起它再点保存: 提示只出现一次, 挂在它自己的卡上,
     * 收着也看得见; 保存被拦下。最后把星期勾回来。
     */
    private fun assertMissingDayIsReportedOnItsOwnCard(slot: Int, days: List<Int>, existing: List<CourseEntity>) {
        val title = slotTitle(slot)
        days.forEach { tap(day(it)) }
        tap(title)
        tapSave()
        scrollTo(hasText(title))
        val message = string(R.string.slot_at_least_one_day, slot)
        compose.onAllNodesWithText(message).assertCountEquals(1)
        scrollTo(hasText(message)).assertIsDisplayed()
        assertTrue(compose.onNodeWithText(message).getBoundsInRoot().top >= compose.onNodeWithText(title).getBoundsInRoot().top)
        assertFalse(saved)
        assertEquals(existing.toSet(), rows().toSet())
        tap(title)
        days.forEach { tap(day(it)) }
    }

    // ── 页面结构 ──

    @Test fun saveButtonIsVisibleWithoutScrolling() {
        show(math, editing = true)
        saveButton().assertIsDisplayed()
    }

    // ── 编辑已有课程 ──

    /** 改色只在保存时落库, 落在跟随组色的行和同一次编辑里新增的时段上; 撤回一次整体回到保存前。 */
    @Test fun changedGroupColorIsSavedToFollowingRowsAndUndoneAsOneStep() {
        show(math, editing = true)
        waitForGroupColor(GROUP_COLOR)
        compose.onNodeWithText(warning).assertDoesNotExist() // 编辑已有课程从不提示同名
        val picked = pickGroupColor()
        answerGroupColorDialog(R.string.ok)
        waitFor { picked in hexTexts() }
        assertNothingWritten(math)
        save()

        assertEquals(math.map { if (it.colorMode == CourseColorMode.GROUP) it.copy(color = picked) else it }.toSet(),
            rows().toSet())
        assertTrue(runBlocking { repo.restoreLastSnapshot() })
        assertEquals(math.toSet(), rows().toSet())
        assertFalse(repo.canUndo)
    }

    /** 取消改色后照常保存: 组色不变; 旧版本留下的「跟随组色却没有颜色值」的行和新增的时段补上已落库的组色。 */
    @Test fun cancelledColorChangeKeepsSavedColorAndFillsUncoloredFollowers() {
        val uncolored = row(5, day = 4, node = 1, color = UNSET)
        show(math + uncolored, editing = true)
        waitForGroupColor(GROUP_COLOR)
        val picked = pickGroupColor()
        answerGroupColorDialog(R.string.cancel)
        compose.waitForIdle()
        assertTrue(picked !in hexTexts())
        tap(string(R.string.add_slot)) // 默认落在周二 3-4 节
        save()

        assertStillThere(math + uncolored.copy(color = GROUP_COLOR))
        val added = rows().single { it.id > 5 }
        assertEquals(listOf(2, 3), listOf(added.day, added.startNode))
        assertEquals(CourseColorMode.GROUP, added.colorMode)
        assertEquals(GROUP_COLOR, added.color)
        val widgetColors = rows().filter { it.id == 1L || it == added }
            .map { CourseColorUtil.pickCourseColorIntWithGroupRows(it, rows(), isDark = false, neutralColorInt = 0) }
        assertEquals("小组件上新增的时段和这门课同色", listOf(0xFF3399DD.toInt(), 0xFF3399DD.toInt()), widgetColors)
    }

    /** 没有节次跟随组色时, 组色一栏显示第一节自己的颜色, 新增的时段落的就是这个色。 */
    @Test fun addedSlotIsValidatedOnItsOwnCardAndTakesTheShownGroupColor() {
        val existing = listOf(
            row(1, day = 1, node = 1, color = OWN_COLOR, mode = CourseColorMode.CUSTOM),
            row(2, day = 3, node = 3, color = "", mode = CourseColorMode.AUTO),
        )
        show(existing, editing = true)
        waitForGroupColor(OWN_COLOR)
        tap(slotTitle(1)) // 收起点进来的那张卡, 页面上只剩新卡的星期按钮
        tap(string(R.string.add_slot))
        assertMissingDayIsReportedOnItsOwnCard(slot = 3, days = listOf(2), existing = existing)
        save()

        assertStillThere(existing)
        val added = rows().single { it.id > 2 }
        assertEquals(CourseColorMode.GROUP, added.colorMode)
        assertEquals(OWN_COLOR, added.color)
    }

    /**
     * 只有一个时段的课回填前后卡数不变, 落地那一步也要重跑: 打开时这张卡展开;
     * 用户收起它再新增时段, 它不会被强行撑开。
     */
    @Test fun onlySlotOpensExpandedAndStaysCollapsedAfterAddingAnother() {
        show(math.take(1), editing = true)
        waitForGroupColor(GROUP_COLOR)
        assertExpanded(slotTitle(1))
        tap(slotTitle(1))
        tap(string(R.string.add_slot))
        assertCollapsed(slotTitle(1))
        assertExpanded(slotTitle(2))
    }

    /** 本课时段的查询当场就返回时 (回填先于落地那一步写完), 页面照样落在点进来的那张卡上。 */
    @Test fun landsOnTheOpenedSlotWhenTheGroupQueryReturnsAtOnce() {
        val opened = row(9, day = 6, node = 1)
        show(listOf(opened) + math, editing = true, queriesReturnAtOnce = true)
        val title = slotTitle(math.size + 1)
        waitFor { shown(title) }
        compose.onNodeWithText(title).assertIsDisplayed()
        assertExpanded(title)
        assertCollapsed(slotTitle(1))
    }

    // ── 新建课程 ──

    @Test fun createdCourseUsesPickedGroupColorExceptForSlotWithItsOwnColor() {
        show(emptyList())
        typeName("Physics")
        val picked = pickGroupColor()
        answerGroupColorDialog(R.string.ok)
        waitFor { picked in hexTexts() }
        assertNothingWritten(emptyList())

        tap(slotTitle(1)) // 收起首卡, 页面上只剩第二张卡的颜色开关
        tap(string(R.string.add_slot))
        scrollTo(hasTestTag("course-color-custom-switch")).performClick()
        scrollTo(hasTestTag("course-color-custom")).performClick()
        compose.onNodeWithTag("color-hue-slider").performTouchInput { click(Offset(width * 0.25f, height / 2f)) }
        compose.waitForIdle()
        val own = hexTexts().single { it != picked }
        compose.onNodeWithText(string(R.string.ok)).performClick()
        save(R.string.create_course_btn)

        assertEquals(setOf(
            listOf("Physics", 1, 1, CourseColorMode.GROUP, picked),
            listOf("Physics", 2, 3, CourseColorMode.CUSTOM, own),
        ), rows().map { listOf(it.courseName, it.day, it.startNode, it.colorMode, it.color) }.toSet())
    }

    /** 提示紧跟课名框, 不分大小写和首尾空格, 只看当前课表; 同名时不能创建, 改名把光标放回课名框。 */
    @Test fun sameNamePromptBlocksCreatingUntilRenamed() {
        runBlocking {
            db.timeTableDao().insert(table.copy(id = 2, name = "Other", isDefault = false))
            db.courseDao().insert(row(11, day = 1, node = 1).copy(tableId = 2, groupId = "other", courseName = "Physics"))
        }
        show(math)
        typeName(" math ")
        waitFor { shown(warning) }
        typeName("MATH")
        val alias = compose.onNode(hasSetTextAction() and hasText(string(R.string.course_alias)))
        assertEquals(12f, (compose.onNodeWithText(warning).getBoundsInRoot().top - nameField().getBoundsInRoot().bottom).value, 0.5f)
        assertTrue(compose.onNodeWithText(modify).getBoundsInRoot().bottom <= alias.getBoundsInRoot().top)

        alias.performClick() // 先把焦点挪开, 否则下面的断言空转
        alias.assertIsFocused()
        tap(string(R.string.course_name_rename))
        nameField().assertIsFocused().assertTextContains("MATH")
        saveButton(R.string.create_course_btn).assertIsNotEnabled()

        typeName("Physics") // 只在另一张课表里有
        compose.onNodeWithText(warning).assertDoesNotExist()
        compose.onNodeWithText(modify).assertDoesNotExist()
        saveButton(R.string.create_course_btn).assertIsEnabled()
        save(R.string.create_course_btn)
        val created = rows().single { row -> math.none { it.id == row.id } }
        assertEquals("Physics", created.courseName)
        assertFalse("没选过颜色的新课不能存成自定义颜色", CourseColorUtil.hasCustomColor(created))
    }

    // ── 在同名课程基础上修改 ──

    /** 没动过的空白卡不算填过的时段: 不加进已有的课, 也不和那门课本来就在同一位置的时段撞车。 */
    @Test fun untouchedCardIsNotCarriedAndDoesNotClash() {
        val existing = math + row(5, day = 1, node = 1, color = OWN_COLOR, mode = CourseColorMode.CUSTOM)
            .copy(room = "A101", teacher = "Ms. Li", note = "Bring the book")
        show(existing)
        typeName("Math")
        waitFor { shown(warning) }
        switchToExisting()
        tapSave()
        waitFor { saved || shown(string(R.string.conflict_detail_title)) }
        assertTrue("保存应直接完成, 不被撞车明细挡住", saved)
        assertEquals(existing.toSet(), rows().toSet())
    }

    @Test fun leavingSwitchedEditorWritesNothing() {
        show(math)
        typeName("Math")
        val picked = pickGroupColor()
        answerGroupColorDialog(R.string.ok)
        waitFor { shown(warning) }
        switchToExisting(shownGroupColor = picked)
        compose.onNodeWithContentDescription(string(R.string.back)).performClick()
        assertTrue(backed)
        assertNothingWritten(math)
    }

    /** 转进已有的课时, 本课时段的查询当场就返回, 页面照样落在带过来的第一张卡上。 */
    @Test fun landsOnTheCarriedCardWhenTheGroupQueryReturnsAtOnce() {
        show(math)
        typeName("Math")
        tap(day(7))
        queries.returnAtOnce = true
        tap(modify)
        val carried = slotTitle(math.size + 1)
        waitFor { shown(carried) }
        compose.onNodeWithText(carried).assertIsDisplayed()
        assertExpanded(carried)
        assertEquals(setOf(1, 7), cardDays(carried))
        assertCollapsed(slotTitle(1))
    }

    /** 填过的卡按原顺序排在本课时段之后带过去, 新页选的组色也带过去; 没填的卡不带。保存前不写库。 */
    @Test fun filledCardsAndPickedColorAreCarriedIntoExistingCourse() {
        show(math)
        typeName("Math")
        val picked = pickGroupColor()
        answerGroupColorDialog(R.string.ok)
        // 首卡周一加周日, 第二张周二加周六; 第三张加上去之后没动过
        tap(day(7))
        tap(slotTitle(1))
        tap(string(R.string.add_slot))
        tap(day(6))
        tap(slotTitle(2))
        tap(string(R.string.add_slot))
        tap(slotTitle(3))

        tap(modify)
        compose.onNodeWithText(string(R.string.edit_course)).assertIsDisplayed()
        val first = slotTitle(math.size + 1)
        val second = slotTitle(math.size + 2)
        waitFor { shown(first) }
        // 页面自动落在带过来的第一张卡上, 它上面那张卡在屏幕外
        compose.onNodeWithText(first).assertIsDisplayed()
        compose.onAllNodesWithText(slotTitle(math.size)).assertCountEquals(0)
        assertExpanded(first)
        assertEquals(setOf(1, 7), cardDays(first))
        assertEquals(setOf(2, 6), cardDays(second))
        assertCollapsed(second)
        compose.onAllNodesWithText(slotTitle(math.size + 3)).assertCountEquals(0)
        assertEquals(setOf(2, 3, 4, 5), (1..math.size).flatMapTo(mutableSetOf()) { cardDays(slotTitle(it)) })
        waitForGroupColor(picked)
        assertNothingWritten(math)
        save()

        val carried = rows().filter { r -> math.none { it.id == r.id } }
        assertStillThere(math.map { if (it.colorMode == CourseColorMode.GROUP) it.copy(color = picked) else it })
        assertEquals(setOf(1 to 1, 7 to 1, 2 to 3, 6 to 3), carried.map { it.day to it.startNode }.toSet())
        assertEquals(4, carried.size)
        carried.forEach {
            assertEquals(listOf("math", "Math", 2, CourseColorMode.GROUP, picked),
                listOf(it.groupId, it.courseName, it.step, it.colorMode, it.color))
        }
    }

    /** 从空格子点开的简版表单也走同名提示, 点中的那一格带进已有的课。 */
    @Test fun compactFormCarriesTappedCellIntoExistingCourse() {
        val existing = math.take(1)
        show(existing, initialSlot = InitialCourseSlot(tableId = 1, week = 5, day = 6, node = 3, step = 3))
        val name = compose.onNodeWithTag("single-occurrence-name")
        name.performScrollTo().performTextReplacement("Math")
        waitFor { shown(warning) }
        compose.onNodeWithTag("single-occurrence-save").assertIsNotEnabled()
        assertEquals(12f, (compose.onNodeWithText(warning).getBoundsInRoot().top - name.getBoundsInRoot().bottom).value, 0.5f)
        compose.onNodeWithTag("single-occurrence-alias").performScrollTo().performClick().assertIsFocused()
        compose.onNodeWithText(string(R.string.course_name_rename)).performScrollTo().performClick()
        name.assertIsFocused()

        switchToExisting()
        assertExpanded(slotTitle(2))
        assertMissingDayIsReportedOnItsOwnCard(slot = 2, days = listOf(6), existing = existing)
        // 本课只有一个时段时, 带过来的卡收起之后再新增时段, 它也不会被强行撑开
        tap(slotTitle(2))
        tap(string(R.string.add_slot))
        assertCollapsed(slotTitle(2))
        assertExpanded(slotTitle(3))
        save()

        assertStillThere(existing)
        val carried = rows().single { it.day == 6 }
        assertEquals("math", carried.groupId)
        assertEquals(listOf(3, 3, 5, 5), listOf(carried.startNode, carried.step, carried.startWeek, carried.endWeek))
        assertEquals("跟随组色的时段就是这门课的颜色", GROUP_COLOR, carried.color)
    }

    // 「新建槽位」对话框里有文本输入框, 屏幕宽度不是 320dp 时布局停不下来 (Robolectric #8460)。
    @Config(qualifiers = "zh-rUS-w320dp-h800dp-mdpi")
    @Test fun newlyCreatedEdgeSlotTravelsWithItsCard() {
        show(math)
        tap(string(R.string.irregular_options_section))
        // 这一行只有开关能点: 取竖直中点离文字最近的那个开关
        val label = string(R.string.irregular_node_switch)
        fun SemanticsNodeInteraction.middle() = getBoundsInRoot().let { (it.top.value + it.bottom.value) / 2 }
        val labelMiddle = scrollTo(hasText(label)).middle()
        val switches = compose.onAllNodes(isToggleable())
        switches[(0 until switches.fetchSemanticsNodes().size).minByOrNull { abs(switches[it].middle() - labelMiddle) }!!]
            .performClick()
        compose.onNodeWithText(string(R.string.irregular_node_new, 0)).performClick()
        listOf(R.string.edge_insert_start_label, R.string.edge_insert_end_label).forEach {
            // 选择盘默认停在 08:00, 直接点确定
            compose.onNodeWithText(string(it)).performClick()
            compose.onNodeWithText(string(R.string.ok)).performClick()
            compose.onNodeWithText(string(R.string.select_time)).assertDoesNotExist()
        }
        compose.onNodeWithText(string(R.string.edge_insert_ok)).performClick()

        typeName("Math")
        waitFor { shown(warning) }
        switchToExisting()
        save()

        val slot = TimeTableUtils.parseTimeSlotRows(runBlocking { repo.getTable(table.id) }!!.timeJson).single { it.node == 0 }
        assertEquals("08:00" to "08:00", slot.start to slot.end)
        val carried = rows().single { it.day == 1 }
        assertEquals(listOf("math", 0, 1), listOf(carried.groupId, carried.startNode, carried.step))
    }

    /** 查询平时在后台线程跑。[returnAtOnce] 打开后在发起的线程上当场跑完, 发起查询的协程不会挂起。 */
    private class QueryExecutor : Executor {
        val pool = Executors.newFixedThreadPool(4)
        @Volatile var returnAtOnce = false

        override fun execute(command: Runnable) {
            if (returnAtOnce) command.run() else pool.execute(command)
        }
    }

    private companion object {
        const val GROUP_COLOR = "#FF3399DD"
        const val OWN_COLOR = "#FFAA0000"
        /** 「未设置」的占位色值 */
        const val UNSET = "#FF6750A4"
        val HEX = Regex("^#[0-9A-F]{8}$")
    }
}
