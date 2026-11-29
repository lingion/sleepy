package com.lingion.sleepy.ui.screen.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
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
import com.lingion.sleepy.util.TimeTableUtils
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
import kotlin.math.abs

/**
 * 同名课程新模式 (用户定令 2026-11-29)。
 * 新建课程时课名与当前课表里已有的课同名: 课名输入框正下方出红字「已存在同名课程」, 只给两条路:
 * 改名, 或者「在同名课程基础上修改」。后者把本页就地转成那门课的编辑页, 填过的时段和组色草稿一起带过去;
 * 没动过的空白卡不算填过 (这一条和回填后的落地由 GroupColorSavePipelineTest 锁)。
 *
 * 锁定契约:
 * 1. 提示永远紧跟课名输入框下方 (排在别名输入框之前), 两行字都是红色, 「改名」在前,
 *    「在同名课程基础上修改」在后;
 * 2. 同名口径与归组一致: 忽略大小写和首尾空格; 只看当前课表;
 * 3. 课名仍然同名时「创建课程」不可点, 改名后提示消失、按钮恢复;
 * 4. 「改名」把输入光标放回课名输入框;
 * 5. 「在同名课程基础上修改」: 页面变成那门课的编辑页, 带过来的时段排在已有时段之后, 先后不变;
 *    页面落在带过来的第一张卡上并把它展开, 别的卡保持原样;
 *    转换本身不写库; 保存后已有的行逐字节不变, 带过来的时段并进这门课并跟随组色;
 * 6. 带过来的时段填得不完整时, 提示只挂在它自己那张卡上 (带过来的卡和本课的时段编号不重复);
 * 7. 新页上新建的槽位跟着用它的那张卡一起带过去, 保存时和课程一起落库;
 * 8. 转换后不保存直接返回: 库里一行不动, 也不留撤回快照;
 * 9. 新页上选过的组色带进编辑页, 保存时写进整门课;
 * 10. 从空格子进来的简版表单同样有这条提示,「改名」同样把光标放回课名框, 带过去的就是点中的那一格;
 * 11. 编辑已有课程时不出这条提示。
 *
 * 全程走真实界面 (AddCourseScreen) + 真实 ScheduleViewModel + 内存库 + 真实仓库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class SameNameCourseTest {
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

    /** 当前课表里已有的「Math」: 两行跟随组色 (自定义色), 一行自己的颜色。都不在周一 1-2 节。 */
    private val existing = listOf(
        row(1, day = 3, node = 3, color = GROUP_COLOR, mode = CourseColorMode.GROUP),
        row(2, day = 5, node = 1, color = GROUP_COLOR, mode = CourseColorMode.GROUP),
        row(3, day = 2, node = 7, color = OWN_COLOR, mode = CourseColorMode.CUSTOM),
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
        .fetchSemanticsNodes().flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

    private val warning get() = app.getString(R.string.course_name_exists)
    private val ask get() = app.getString(R.string.course_name_exists_ask)
    private val renameText get() = app.getString(R.string.course_name_rename)
    private val modifyText get() = app.getString(R.string.course_name_modify_existing)

    private fun warningNode() = compose.onNodeWithText(warning)
    private fun renameNode() = compose.onNodeWithText(renameText)
    private fun modifyNode() = compose.onNodeWithText(modifyText)
    private fun nameField() = compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
    private fun aliasField() = compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.course_alias)))

    private fun waitForPrompt() = waitFor { compose.onAllNodesWithText(warning).fetchSemanticsNodes().isNotEmpty() }

    /** 进页面: 先等 ViewModel 选好课表、把当前课表的课程装进来, 同名提示靠的就是这份课程列表。 */
    private fun show(editingCourse: CourseEntity? = null, initialSlot: InitialCourseSlot? = null) {
        val expectedIds = runBlocking { db.courseDao().getByTable(table.id) }.map { it.id }.toSet()
        waitFor {
            model.state.value.effectiveCurrentTable?.id == table.id &&
                model.state.value.courses.map { it.id }.toSet() == expectedIds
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
                        initialSlot = initialSlot,
                        viewModel = model,
                    )
                }
            }
        }
        if (initialSlot == null) {
            compose.onNodeWithText(app.getString(if (editingCourse != null) R.string.edit_course else R.string.create_course))
                .assertExists()
        }
    }

    private fun typeName(name: String) = nameField().performTextReplacement(name)

    /** 滚到某个控件: 能按项滚动的列表先滚到那一项 (保证它已组合), 再把它滚进屏幕。 */
    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val paged = compose.onAllNodes(hasScrollToNodeAction())
        if (paged.fetchSemanticsNodes().isNotEmpty()) paged[0].performScrollToNode(matcher)
        return compose.onNode(matcher).performScrollTo()
    }

    private fun slotTitle(n: Int) = app.getString(R.string.slot_n, n)

    /** 点保存按钮 ([button], 新建页上叫「创建课程」), 等保存完成的回调到达。 */
    private fun save(button: Int = R.string.save_course) {
        scrollTo(hasText(app.getString(button))).performClick()
        waitFor { saved }
    }

    private fun back() {
        compose.onNodeWithContentDescription(app.getString(R.string.back)).performClick()
        assertTrue(backed)
    }

    /**
     * 点「在同名课程基础上修改」, 等页面变成那门课的编辑页、本课已有的时段回填完成; 返回带过来的第一张卡的标题。
     * 带过来的第一张卡永远排在本课已有的时段之后 (标题是「时段 N」, N = 已有时段数 + 1);
     * 页面自动落在它上面并把它展开: 它露在屏幕最上面, 紧挨着它上面那张卡 (本课最后一个时段) 在屏幕外。
     */
    private fun switchToTheExistingCourse(): String {
        scrollTo(hasText(modifyText)).performClick()
        compose.onNodeWithText(app.getString(R.string.edit_course)).assertIsDisplayed()
        warningNode().assertDoesNotExist()
        val carriedTitle = slotTitle(existing.size + 1)
        waitFor { compose.onAllNodesWithText(carriedTitle).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(carriedTitle).assertIsDisplayed()
        assertExpanded(carriedTitle)
        compose.onAllNodesWithText(slotTitle(existing.size)).assertCountEquals(0)
        return carriedTitle
    }

    /** 标题为 [title] 的那张卡, 摘要里写着星期几 (1 = 周一 ... 7 = 周日)。卡收起时摘要照样显示。 */
    private fun cardDays(title: String): Set<Int> {
        val texts = compose.onNodeWithText(title).fetchSemanticsNode()
            .config[SemanticsProperties.Text].map { it.text }
        return (1..7).filterTo(mutableSetOf()) { day -> texts.any { it.contains(DateUtils.localizedDay(day, app)) } }
    }

    /**
     * 打开第一张卡里「非常规节次」的开关, 停在选节次的对话框上。这一行只有开关本身能点, 文字不能点:
     * 取竖直中点离这行文字最近的那个开关 (页面上还有别的开关, 其中一个不占位置, 中点在左上角)。
     */
    private fun turnOnIrregularNodes() {
        val label = app.getString(R.string.irregular_node_switch)
        scrollTo(hasText(label))
        fun middle(bounds: androidx.compose.ui.unit.DpRect) = (bounds.top.value + bounds.bottom.value) / 2
        val labelMiddle = middle(compose.onNodeWithText(label).getBoundsInRoot())
        val switches = compose.onAllNodes(isToggleable())
        val nearest = (0 until switches.fetchSemanticsNodes().size)
            .minByOrNull { i -> abs(middle(switches[i].getBoundsInRoot()) - labelMiddle) }!!
        switches[nearest].performClick()
        compose.onNodeWithText(app.getString(R.string.irregular_node_pick)).assertExists()
    }

    /** 这张卡现在是展开还是收起的: 看卡标题上的状态, 不去数卡里的控件 (卡里滚出屏幕的控件照样在语义树里)。 */
    private fun assertExpanded(title: String) = assertAccordionState(title, R.string.accordion_expanded)
    private fun assertCollapsed(title: String) = assertAccordionState(title, R.string.accordion_collapsed)
    private fun assertAccordionState(title: String, state: Int) = compose.onNodeWithText(title)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, app.getString(state)))

    /** 点一个时间输入框, 时间选择盘不动直接点确定 (选择盘默认停在 08:00)。 */
    private fun pickTimeWithTheDefault(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithText(app.getString(R.string.select_time)).assertExists()
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.select_time)).assertDoesNotExist()
    }

    /** 组色一栏 (基础信息卡里) 当前显示的颜色值: 先滚回基础信息卡再读。 */
    private fun shownGroupColors(): List<String> {
        scrollTo(hasText(app.getString(R.string.change_group_color)))
        return hexTexts()
    }

    /** 点「改组色」, 在取色盘点一下色相滑条正中, 依次点「确定」和确认框里的确认; 返回选中色。 */
    private fun pickAndConfirmAnotherGroupColor(): String {
        scrollTo(hasText(app.getString(R.string.change_group_color))).performClick()
        compose.onNodeWithTag("color-hue-slider").performTouchInput { click() }
        compose.waitForIdle()
        val picked = hexTexts().single { it != GROUP_COLOR }
        compose.onNodeWithText(app.getString(R.string.ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertExists()
        compose.onNodeWithText(picked).assertExists()
        compose.onNodeWithText(app.getString(R.string.action_confirm)).performClick()
        compose.onNodeWithText(app.getString(R.string.group_color_confirm_title)).assertDoesNotExist()
        waitFor { picked in hexTexts() }
        return picked
    }
    // ── 1. 位置、颜色与顺序 (两行字是红色另见 SameNameCoursePromptTest) ──

    @Test fun thePromptSitsRightUnderTheNameFieldAndOffersRenamingFirst() {
        show()
        typeName("Math")
        waitForPrompt()

        val name = nameField().getBoundsInRoot()
        val warningBounds = warningNode().getBoundsInRoot()
        val askBounds = compose.onNodeWithText(ask).getBoundsInRoot()
        val rename = renameNode().getBoundsInRoot()
        val modify = modifyNode().getBoundsInRoot()
        val alias = aliasField().getBoundsInRoot()
        // 提示是课名输入框和别名输入框之间的那一段, 与课名框的间距就是表单的行距
        assertEquals(12f, (warningBounds.top - name.bottom).value, 0.5f)
        assertTrue(warningBounds.bottom <= askBounds.top)
        assertTrue(askBounds.bottom <= rename.top)
        assertTrue(modify.bottom <= alias.top)
        // 「改名」在前: 同一行时在左边, 放不下换行时在上边
        val renameFirst = rename.top < modify.top || (rename.top == modify.top && rename.left < modify.left)
        assertTrue("「改名」应排在「在同名课程基础上修改」之前", renameFirst)
    }
    // ── 2. 同名口径与范围 ──

    @Test fun thePromptIgnoresCaseAndSurroundingSpaces() {
        show()
        typeName(" math ")
        waitForPrompt()
        typeName("MATH")
        warningNode().assertExists()
        typeName("Math II")
        compose.waitForIdle()
        warningNode().assertDoesNotExist()
    }

    @Test fun aSameNameCourseInAnotherTimetableDoesNotTriggerThePrompt() {
        runBlocking {
            db.courseDao().replaceAll(table.id, emptyList())
            db.timeTableDao().insert(table.copy(id = 2, name = "Other", isDefault = false))
            db.courseDao().insert(row(11, day = 1, node = 1, color = GROUP_COLOR, mode = CourseColorMode.GROUP)
                .copy(tableId = 2, groupId = "other"))
        }
        show()
        typeName("Math")
        compose.waitForIdle()
        warningNode().assertDoesNotExist()

        save(R.string.create_course_btn)

        assertEquals("Math", rows().single().courseName)
    }
    // ── 3. 同名时不能创建 ──

    @Test fun creatingStaysDisabledWhileTheNameMatchesAndComesBackAfterRenaming() {
        show()
        typeName("Math")
        waitForPrompt()
        scrollTo(hasText(app.getString(R.string.create_course_btn))).assertIsNotEnabled()

        typeName("Physics")
        compose.waitForIdle()
        warningNode().assertDoesNotExist()
        renameNode().assertDoesNotExist()
        modifyNode().assertDoesNotExist()
        scrollTo(hasText(app.getString(R.string.create_course_btn))).assertIsEnabled()
    }
    // ── 4. 改名 ──

    @Test fun tappingRenamePutsTheCursorBackInTheNameField() {
        show()
        typeName("Math")
        waitForPrompt()
        aliasField().performClick() // 先把焦点挪开, 否则下面的断言空转
        aliasField().assertIsFocused()
        scrollTo(hasText(renameText)).performClick()

        nameField().assertIsFocused()
        // 只是把光标放回去: 课名原样不动, 提示也还在
        nameField().assertTextContains("Math")
        warningNode().assertExists()
    }
    // ── 5. 在同名课程基础上修改 ──

    @Test fun modifyingTheExistingCourseTurnsThePageIntoItsEditorAndCarriesTheTypedSlot() {
        show()
        typeName("Math")
        waitForPrompt()
        // 新页第一张卡默认是周一 1-2 节; 再勾上周日, 这张卡才算填过, 才会被带过去
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        val carriedTitle = switchToTheExistingCourse()
        // 只有带过来的这张卡展开着: 它下面的星期按钮是页面上唯一的一组
        val sunday = DateUtils.localizedDay(7, app)
        compose.onAllNodesWithText(sunday).assertCountEquals(1)
        assertTrue("星期按钮应在带过来的那张卡里",
            compose.onNodeWithText(sunday).getBoundsInRoot().top > compose.onNodeWithText(carriedTitle).getBoundsInRoot().top)
        // 组色一栏显示的是这门课已落库的组色
        assertTrue(GROUP_COLOR in shownGroupColors())

        // 转换本身不写库
        settle()
        assertEquals(existing.toSet(), rows().toSet())
        assertFalse("转换页面不得留下撤回快照", repo.canUndo)

        save()

        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
        val carried = rows().single { it.day == 7 }
        assertEquals("math", carried.groupId)
        assertEquals("Math", carried.courseName)
        assertEquals(1, carried.startNode)
        assertEquals(2, carried.step)
        assertEquals(CourseColorMode.GROUP, carried.colorMode)
        // 跟随组色的时段就是这门课的颜色, 不另起一种色
        assertEquals(GROUP_COLOR, carried.color)
    }

    @Test fun everyTypedSlotIsCarriedAfterTheExistingSlotsInItsOriginalOrder() {
        show()
        typeName("Math")
        waitForPrompt()
        // 新页上两张卡: 第一张周一 1-2 节, 再加一张 (默认周二 3-4 节)。各勾上另一个星期 (周日、周六),
        // 两张卡才算填过; 转走之前把两张都收起来
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        scrollTo(hasText(slotTitle(1))).performClick()
        scrollTo(hasText(app.getString(R.string.add_slot))).performClick()
        scrollTo(hasText(DateUtils.localizedDay(6, app))).performClick()
        scrollTo(hasText(slotTitle(2))).performClick()
        compose.waitForIdle()

        val first = switchToTheExistingCourse()

        // 页面落在带过来的第一张卡上并把它展开: 它下面的星期按钮是页面上唯一的一组
        assertExpanded(first)
        val monday = DateUtils.localizedDay(1, app)
        compose.onAllNodesWithText(monday).assertCountEquals(1)
        assertTrue(compose.onNodeWithText(monday).getBoundsInRoot().top >
            compose.onNodeWithText(first).getBoundsInRoot().top)
        assertEquals(setOf(1, 7), cardDays(first))
        // 本课已有的三个时段排在它前面
        scrollTo(hasText(slotTitle(1)))
        assertEquals(setOf(2, 3, 5),
            (1..existing.size).flatMapTo(mutableSetOf()) { cardDays(slotTitle(it)) })
        // 带过来的第二张卡排在最后; 转走之前是收起的, 现在也还是收起的
        val second = slotTitle(existing.size + 2)
        scrollTo(hasText(second))
        compose.onNodeWithText(second).assertIsDisplayed()
        assertEquals(setOf(2, 6), cardDays(second))
        assertCollapsed(second)

        save()

        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
        assertEquals("math", rows().single { it.day == 1 && it.startNode == 1 }.groupId)
        assertEquals("math", rows().single { it.day == 2 && it.startNode == 3 }.groupId)
    }
    // ── 6. 带过来的卡的编号 ──

    @Test fun aCarriedSlotShowsItsValidationMessageOnItsOwnCardOnly() {
        show()
        typeName("Math")
        waitForPrompt()
        // 新页第一张卡默认是周一 1-2 节; 再勾上周日, 这张卡才算填过, 才会被带过去
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        val carriedTitle = switchToTheExistingCourse()
        // 带过来的卡展开在屏幕最上面: 取消它的两个星期 (周日、周一), 再点标题把卡收起来, 然后点保存
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick()
        scrollTo(hasText(DateUtils.localizedDay(1, app))).performClick()
        scrollTo(hasText(carriedTitle)).performClick()
        scrollTo(hasText(app.getString(R.string.save_course))).performClick()
        compose.waitForIdle()

        // 滚到本课第一个时段: 本课的三张卡和带过来的那张卡都在屏幕上
        scrollTo(hasText(slotTitle(1)))
        val message = app.getString(R.string.slot_at_least_one_day, existing.size + 1)
        // 这条提示只出现一次 (提示原文不带顶部的圆点)
        compose.onAllNodesWithText(message).assertCountEquals(1)
        // 它挂在带过来的那张卡上, 卡收着也看得见
        compose.onNodeWithText(message).assertIsDisplayed()
        assertTrue(compose.onNodeWithText(message).getBoundsInRoot().top >
            compose.onNodeWithText(carriedTitle).getBoundsInRoot().top)
        // 时段没填完整, 保存被拦下: 库里一行不动
        assertFalse(saved)
        assertEquals(existing.toSet(), rows().toSet())
    }
    // ── 7. 新建的槽位跟着带过去 ──

    // 「新建槽位」对话框里是文本输入框。屏幕宽度不是 Robolectric 默认的 320dp 时, 带文本输入框的对话框
    // 布局停不下来, 测试永远等不到空闲 (Robolectric #8460; 处理办法同 HolidayGroupInteractionTest)。
    // 所以这一条在 320dp 下跑。
    @Config(qualifiers = "zh-rUS-w320dp-h800dp-mdpi")
    @Test fun aSlotCreatedOnTheNewPageTravelsWithItsCard() {
        show()
        // 新页第一张卡: 打开「非常规选项」和「非常规节次」, 新建一个课前槽位 (第 0 节)
        scrollTo(hasText(app.getString(R.string.irregular_options_section))).performClick()
        turnOnIrregularNodes()
        compose.onNodeWithText(app.getString(R.string.irregular_node_new, 0)).performClick()
        pickTimeWithTheDefault(app.getString(R.string.edge_insert_start_label))
        pickTimeWithTheDefault(app.getString(R.string.edge_insert_end_label))
        compose.onNodeWithText(app.getString(R.string.edge_insert_ok)).performClick()
        compose.onNodeWithText(app.getString(R.string.irregular_node_new_title, 0)).assertDoesNotExist()

        scrollTo(hasSetTextAction() and hasText(app.getString(R.string.course_name_required)))
            .performTextReplacement("Math")
        waitForPrompt()
        switchToTheExistingCourse()
        save()

        // 新建的槽位写进了课表, 带过来的那一行落在它上面
        val slot = TimeTableUtils.parseTimeSlotRows(runBlocking { repo.getTable(table.id) }!!.timeJson)
            .single { it.node == 0 }
        assertEquals("08:00", slot.start)
        assertEquals("08:00", slot.end)
        val carried = rows().single { it.day == 1 }
        assertEquals(0, carried.startNode)
        assertEquals(1, carried.step)
        assertEquals("math", carried.groupId)
    }
    // ── 8. 转换后不保存 ──

    @Test fun leavingTheSwitchedEditorWithoutSavingWritesNothing() {
        show()
        typeName("Math")
        waitForPrompt()
        // 转过去立刻返回, 不等回填
        scrollTo(hasText(modifyText)).performClick()
        compose.onNodeWithText(app.getString(R.string.edit_course)).assertExists()
        back()
        settle()
        assertEquals(existing.toSet(), rows().toSet())
        assertFalse("不保存就退出, 不得留下撤回快照", repo.canUndo)
    }
    // ── 9. 组色草稿带过去 ──

    @Test fun aGroupColorPickedOnTheNewPageReachesTheWholeCourseAfterSwitching() {
        show()
        typeName("Math")
        scrollTo(hasText(DateUtils.localizedDay(7, app))).performClick() // 这张卡勾了周日才算填过
        val picked = pickAndConfirmAnotherGroupColor()
        switchToTheExistingCourse()
        assertTrue("新页上选的组色应带进编辑页", picked in shownGroupColors())
        settle()
        assertEquals(existing.toSet(), rows().toSet())
        save()

        assertEquals(picked, rowById(1).color)
        assertEquals(picked, rowById(2).color)
        assertEquals(OWN_COLOR, rowById(3).color)
        assertEquals(picked, rows().single { it.day == 7 }.color)
    }
    // ── 10. 简版表单 ──

    @Test fun theCompactFormShowsThePromptTooAndCarriesTheTappedCell() {
        show(initialSlot = InitialCourseSlot(tableId = 1, week = 5, day = 2, node = 3, step = 3))
        compose.onNodeWithTag("single-occurrence-name").performScrollTo().performTextReplacement("Math")
        waitForPrompt()
        compose.onNodeWithTag("single-occurrence-save").assertIsNotEnabled()
        val name = compose.onNodeWithTag("single-occurrence-name").getBoundsInRoot()
        assertEquals(12f, (warningNode().getBoundsInRoot().top - name.bottom).value, 0.5f)
        val alias = compose.onNodeWithTag("single-occurrence-alias") // 先把焦点挪开, 否则下面的断言空转
        alias.performScrollTo().performClick()
        alias.assertIsFocused()
        renameNode().performScrollTo().performClick()
        compose.onNodeWithTag("single-occurrence-name").assertIsFocused()
        switchToTheExistingCourse()
        save()
        assertEquals(existing.toSet(), rows().filter { it.id in existing.map { it.id } }.toSet())
        val carried = rows().single { it.day == 2 && it.startNode == 3 }
        assertEquals("math", carried.groupId)
        assertEquals(5, carried.startWeek)
        assertEquals(5, carried.endWeek)
        assertEquals(3, carried.step)
    }
    // ── 11. 编辑已有课程 ──

    @Test fun editingAnExistingCourseNeverShowsThePrompt() {
        show(editingCourse = existing.first())
        compose.waitForIdle()
        warningNode().assertDoesNotExist()
        scrollTo(hasText(app.getString(R.string.save_course))).assertIsEnabled()
    }
}
