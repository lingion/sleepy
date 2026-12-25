package com.lingion.sleepy.ui.screen.imports

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwImportDraftPeriod
import com.lingion.sleepy.data.jw.JwImportDraftPhase
import com.lingion.sleepy.data.jw.JwImportDraftSnapshot
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.repository.ImportDraftRepository
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import java.lang.reflect.Field
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

/** 导入最后一步的确认页:真实页面加真实数据库,核对恢复草稿、改周数与保存。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-xhdpi", application = Application::class)
@OptIn(ExperimentalTestApi::class)
class JwSourceConfirmationOrderTest {
    @get:Rule val compose = createEmptyComposeRule()

    private lateinit var context: Application
    private lateinit var database: AppDatabase
    private lateinit var repository: ScheduleRepository
    private lateinit var drafts: ImportDraftRepository
    private var activity: ActivityScenario<JwImportActivity>? = null
    private val replacedFields = mutableListOf<RestoredField>()

    private val initialTableName = "P15 内存恢复课表"
    private val editedTableName = "P15 周数确认后的课表"
    private val metadata = """{"schemaVersion":1,"adapter":{"schoolId":"UJS","adapterId":"UJS_02","name":"研究生","category":"研究生","importUrl":"https://example.edu.cn/yjs"},"config":{"semesterStartDate":null,"semesterTotalWeeks":24,"defaultClassDuration":50,"defaultBreakDuration":0,"firstDayOfWeek":7}}"""

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ScheduleRepository(database)
        drafts = ImportDraftRepository(database)

        // Do not run SleepyApp.onCreate: it starts unrelated background database readers.
        // The real Activity gets its context from Robolectric's isolated Application;
        // this attached SleepyApp holds only the real dependencies installed below.
        val app = SleepyApp()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }
            .invoke(app, context)
        replaceField(SleepyApp::class.java, app, "database\$delegate", lazyOf(database))
        replaceField(SleepyApp::class.java, app, "repository\$delegate", lazyOf(repository))
        replaceField(SleepyApp::class.java, app, "importDraftRepository\$delegate", lazyOf(drafts))
        // Some production readers call AppDatabase.get directly rather than the app delegate.
        replaceField(AppDatabase::class.java, null, "instance", database)
        replaceField(SleepyApp::class.java, null, "instance", app)
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
    }

    @After fun cleanup() {
        try {
            // Closing the real Activity clears its ViewModelStore and disposes its Compose tree.
            activity?.close()
        } finally {
            try {
                ReminderRescheduler.resetForTest()
                shadowOf(Looper.getMainLooper()).idle()
                if (::database.isInitialized) database.close()
            } finally {
                replacedFields.asReversed().forEach { it.field.set(it.owner, it.originalValue) }
                replacedFields.clear()
                UndoManager.clear()
            }
        }
    }

    @Test fun editedSemesterWeeksCheckpointAndPersistWithoutChangingSourceClocks() {
        val draftId = openConfirmationDraft()
        compose.onNodeWithTag("jw_weeks_field").assertTextContains("24")
        compose.onNodeWithTag("jw_date_field").assertTextContains("2026-09-07")
        compose.onNodeWithTag("jw_name_field").assertTextContains(initialTableName)
        // 来源给出的节次建议只展示,不改动已有节次。
        for (text in listOf(
            context.getString(R.string.jw_source_entry, "研究生"),
            context.getString(R.string.jw_source_class_minutes, "50"),
            context.getString(R.string.jw_source_break_minutes, "0"),
            context.getString(R.string.jw_source_first_weekday, context.resources.getStringArray(R.array.day_names)[6]),
        )) compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        replaceWeeks("26")
        // Wait for the real checkpoint before another edit, so writes cannot overtake each other.
        awaitState { runBlocking { drafts.get(draftId)?.termWeekCount == 26 } }
        compose.onNodeWithTag("jw_name_field").performScrollTo().performTextReplacement(editedTableName)
        awaitState {
            runBlocking {
                drafts.get(draftId)?.let { it.termWeekCount == 26 && it.tableName == editedTableName } == true
            }
        }
        val checkpoint = requireNotNull(runBlocking { drafts.get(draftId) })
        assertEquals(metadata, checkpoint.importSourceJson)
        assertEquals("UJS_02", checkpoint.selectedSgAdapterId)
        assertEquals(JwImportDraftPhase.CONFIGURE_CONFIRM, checkpoint.phase)
        assertEquals("2026-09-07", checkpoint.termStartDate)
        assertEquals("", checkpoint.datedCourseOrigin)
        assertEquals(listOf(JwImportDraftPeriod(1, "08:00", "08:45")), checkpoint.periods)
        assertEquals("08:00", checkpoint.courses.single().startTime)
        assertEquals("08:45", checkpoint.courses.single().endTime)
        assertNoImportedRows()

        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        awaitState {
            runBlocking {
                database.timeTableDao().count() == 1 && database.courseDao().getAll().size == 1 &&
                    database.importDraftDao().getById(draftId) == null
            }
        }
        val table = runBlocking { database.timeTableDao().getAll().single() }
        assertEquals(editedTableName, table.name)
        assertEquals("2026-09-07", table.startDate)
        assertEquals(26, table.maxWeek)
        assertEquals(metadata, table.importSourceJson)
        assertEquals(1, table.nodesPerDay)

        val course = runBlocking { database.courseDao().getByTable(table.id).single() }
        assertEquals("离散数学", course.courseName)
        assertEquals("甲", course.teacher)
        assertEquals("A101", course.room)
        assertEquals(1, course.day)
        assertEquals(1, course.startNode)
        assertEquals(1, course.step)
        assertEquals(1, course.startWeek)
        assertEquals(16, course.endWeek)
        assertTrue(course.ownTime)
        assertTrue(course.isIrregularTime)
        assertEquals("08:00", course.startTime)
        assertEquals("08:45", course.endTime)

        assertEquals(1, runBlocking { database.periodTableDao().getAll().size })
        assertNotNull("The restored automatic bell schedule must be saved", table.periodTableId)
        val period = runBlocking { database.periodTableDao().getById(table.periodTableId!!) }
        assertNotNull(period)
        val effectiveRows = TimeTableUtils.parseTimeSlotRows(table.hydratedWith(period).timeJson)
        assertEquals(1, effectiveRows.size)
        assertEquals(1, effectiveRows.single().node)
        assertEquals("08:00", effectiveRows.single().start)
        assertEquals("08:45", effectiveRows.single().end)
        assertNull(runBlocking { database.importDraftDao().getById(draftId) })
    }

    @Test fun invalidSemesterWeekCheckpointRemainsReadableAndKeepsTheTypedValue() {
        val draftId = openConfirmationDraft()
        val weekError = context.getString(R.string.jw_invalid_semester_weeks, 16)
        // 最后一门课在第十六周,学期不能更短。
        replaceWeeks("15")
        awaitState { runBlocking { drafts.get(draftId)?.termWeekCount == 15 } }
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        compose.onNodeWithText(weekError).performScrollTo().assertIsDisplayed()
        assertNoImportedRows()
        val beforePayload = requireNotNull(runBlocking {
            database.importDraftDao().getById(draftId)
        }).payloadJson
        replaceWeeks("367")
        // Both the broken and repaired implementations change the real stored payload.
        // Waiting for that change prevents an early read of the original valid 24-week draft.
        awaitState {
            runBlocking {
                database.importDraftDao().getById(draftId)?.payloadJson?.let { it != beforePayload } == true
            }
        }
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        compose.onNodeWithText(weekError).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("jw_weeks_field").assertTextContains("367")
        assertNoImportedRows()
        activity!!.onActivity { assertFalse(it.isFinishing) }

        val checkpoint = runBlocking { drafts.get(draftId) }
        assertNotNull("A rejected week edit must leave the checkpoint readable", checkpoint)
        val recovered = requireNotNull(checkpoint)
        assertEquals(metadata, recovered.importSourceJson)
        assertEquals("UJS_02", recovered.selectedSgAdapterId)
        assertEquals(listOf(JwImportDraftPeriod(1, "08:00", "08:45")), recovered.periods)
        assertEquals("08:00", recovered.courses.single().startTime)
        assertEquals("08:45", recovered.courses.single().endTime)

        // Rebuild the real Activity rather than reseeding fields or replacing setContent.
        activity!!.recreate()
        awaitState { compose.onAllNodesWithTag("jw_config_confirm").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("jw_weeks_field").performScrollTo().assertTextContains("367")
        compose.onNodeWithTag("jw_name_field").assertTextContains(initialTableName)
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        compose.onNodeWithText(weekError).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("jw_weeks_field").assertTextContains("367")
        assertNoImportedRows()

        // Only this explicit correction is allowed to become the imported semester length.
        replaceWeeks("26")
        awaitState { runBlocking { drafts.get(draftId)?.termWeekCount == 26 } }
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        awaitState {
            runBlocking {
                database.timeTableDao().count() == 1 && database.courseDao().getAll().size == 1 &&
                    database.importDraftDao().getById(draftId) == null
            }
        }
        val table = runBlocking { database.timeTableDao().getAll().single() }
        assertEquals(26, table.maxWeek)
        assertEquals(metadata, table.importSourceJson)
        val course = runBlocking { database.courseDao().getByTable(table.id).single() }
        assertEquals("08:00", course.startTime)
        assertEquals("08:45", course.endTime)
        assertTrue(course.ownTime)
        assertTrue(course.isIrregularTime)
        val period = runBlocking { database.periodTableDao().getById(requireNotNull(table.periodTableId)) }
        val rows = TimeTableUtils.parseTimeSlotRows(table.hydratedWith(period).timeJson)
        assertEquals(listOf(TimeTableUtils.TimeSlotRow(1, "08:00", "08:45")), rows)
    }

    @Test fun confirmationPageOffersTheDiagnosticExportWithoutImporting() {
        openConfirmationDraft()
        compose.onNodeWithTag("jw_config_diagnostics_export").assertDoesNotExist()
        compose.onNodeWithTag("jw_config_diagnostics_toggle").performScrollTo().performClick()
        compose.onNodeWithTag("jw_config_diagnostics_export").performScrollTo().assertIsEnabled().performClick()
        // 恢复的草稿没有抓取记录，原因要写在弹窗里，不能只出现在被弹窗挡住的底部提示。
        compose.onNodeWithTag("jw_config_diagnostics_status").performScrollTo().assertIsDisplayed()
            .assertTextContains(context.getString(R.string.jw_diag_export_failed, "无抓取记录"))
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled()
        assertNoImportedRows()
    }

    @Test fun schoolRowDiagnosticsCapturesWithoutSavingAnything() {
        val recentBefore = AppPrefs.getRecentJwSchoolKeys(context)
        startHeuCapture(
            """[{"KCM":"复变函数","SKJS":"教师甲","SKXQ":2,"KSJC":3,"JSJC":4,"SKZC":"111110111111","JASMC":"A101"},
                {"KCM":"大学物理","SKJS":"","SKXQ":5,"KSJC":1,"JSJC":2,"SKZC":"111100000000","JASMC":"B202"}]"""
        )
        awaitState {
            // 桩网页不会执行脚本，排查快照的每次页面读取都要由测试回应。
            shadowOf(currentWebView()).lastEvaluatedJavascriptCallback?.onReceiveValue("null")
            compose.onAllNodesWithTag("jw_diag_result").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag("jw_diag_result").assertTextContains("教师甲", substring = true)
        compose.onNodeWithTag("jw_diag_result").assertTextContains("大学物理", substring = true)
        compose.onNodeWithTag("jw_diag_result_export").assertIsEnabled()
        compose.onNodeWithTag("jw_config_confirm").assertDoesNotExist()
        compose.onNodeWithTag("jw_diag_result_close").performClick()
        compose.onNodeWithTag("jw_diag_result").assertDoesNotExist()
        // 关掉结果后仍停在教务页面，可以换一页再抓。
        compose.onNodeWithTag("jw_capture").assertExists()
        assertNoImportedRows()
        assertTrue(runBlocking { database.importDraftDao().getAll().isEmpty() })
        assertEquals(recentBefore, AppPrefs.getRecentJwSchoolKeys(context))
    }

    @Test fun leavingDiagnosticsDiscardsTheUnfinishedCapture() {
        startHeuCapture("[]")
        awaitState { shadowOf(currentWebView()).lastEvaluatedJavascriptCallback != null }
        val pendingRead = shadowOf(currentWebView()).lastEvaluatedJavascriptCallback
        activity!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        awaitState { compose.onAllNodesWithTag("school_diagnose").fetchSemanticsNodes().isNotEmpty() }

        // 空课表本应弹出错误；用户已经离开，迟到的结果不能再出现在学校列表上。
        pendingRead.onReceiveValue("null")
        repeat(20) {
            Thread.sleep(50)
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
        }
        compose.onNodeWithText(context.getString(R.string.jw_error_dialog_title)).assertDoesNotExist()
        assertNoImportedRows()
    }

    /** 抓到课程后退出并保留草稿，再用这份草稿启动，应当能接着确认并写入。 */
    @Test fun keptDraftFromAFreshImportCanBeContinuedAndWritten() {
        captureOneCourse()
        assertTrue(storedDrafts().isEmpty())
        compose.onNodeWithTag("jw_config_cancel").performClick()
        awaitState { isShown("exit_draft_third") }
        compose.onNodeWithTag("exit_draft_third").performClick()
        awaitState { storedDrafts().size == 1 }
        assertNoImportedRows()
        val id = storedDrafts().single().id
        val kept = requireNotNull(runBlocking { drafts.get(id) })
        assertEquals("哈尔滨工程大学", kept.school.name)
        assertEquals(listOf("大学物理"), kept.courses.map { it.name })
        assertEquals(JwImportDraftPhase.CONFIGURE_CONFIRM, kept.phase)
        activity!!.close()

        launchDraft(id, "jw_config_confirm")
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        awaitState { storedDrafts().isEmpty() }
        val table = runBlocking { database.timeTableDao().getAll().single() }
        assertEquals("2026-09-07", table.startDate)
        assertEquals(listOf("大学物理"), courseNames(table.id))
    }

    @Test fun discardingAFreshImportLeavesNoDraft() {
        captureOneCourse()
        compose.onNodeWithTag("jw_config_cancel").performClick()
        awaitState { isShown("exit_draft_confirm") }
        compose.onNodeWithTag("exit_draft_confirm").performClick()
        awaitState {
            var closing = activity!!.state == Lifecycle.State.DESTROYED
            if (!closing) activity!!.onActivity { closing = it.isFinishing }
            closing
        }
        assertTrue(storedDrafts().isEmpty())
        assertNoImportedRows()
    }

    @Test fun draftForAnExistingTimetableIsWrittenBackIntoIt() {
        val target = runBlocking {
            database.timeTableDao().insert(TimeTableEntity(name = "原有课表", startDate = "2026-09-07"))
        }
        val id = saveDraft(confirmationSnapshot().copy(targetTableId = target))
        launchDraft(id, "import_select_confirm")
        compose.onNodeWithTag("import_select_confirm").performClick()
        awaitState { isShown("jw_preview_apply") }
        compose.onNodeWithTag("jw_preview_apply").performClick()
        awaitState { storedDrafts().isEmpty() }
        assertEquals(listOf("离散数学"), courseNames(target))
        assertTrue("继续导入不能另建一张课表",
            runBlocking { database.timeTableDao().getAll() }.none { it.name == initialTableName })
    }

    @Test fun draftWhoseTimetableWasDeletedBecomesANewTimetable() {
        val id = saveDraft(confirmationSnapshot().copy(targetTableId = 99))
        launchDraft(id, "jw_config_confirm")
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        awaitState { storedDrafts().isEmpty() }
        val table = runBlocking { database.timeTableDao().getAll().single() }
        assertEquals(initialTableName, table.name)
        assertEquals(listOf("离散数学"), courseNames(table.id))
    }

    /** 未验证学校写入后会停在报告弹窗，这时草稿必须已经删掉，否则退出后还能再导入一遍。 */
    @Test fun draftIsGoneBeforeTheUnverifiedSchoolReportCloses() {
        val snapshot = confirmationSnapshot()
        val id = saveDraft(snapshot.copy(school = snapshot.school.copy(status = JwSchoolInfo.STATUS_UNVERIFIED)))
        launchDraft(id, "jw_config_confirm")
        compose.onNodeWithTag("jw_config_confirm").assertIsEnabled().performClick()
        awaitState { isShown("jw_report_confirm") }
        assertTrue(storedDrafts().isEmpty())
        assertEquals(1, runBlocking { database.timeTableDao().count() })
        activity!!.onActivity {
            assertEquals("写入后要告诉添加页可以关闭", Activity.RESULT_OK, shadowOf(it).resultCode)
        }
    }

    /** 正常导入一门课，停在配置确认页。 */
    private fun captureOneCourse() {
        startHeuCapture(
            """[{"KCM":"大学物理","SKJS":"教师乙","SKXQ":5,"KSJC":1,"JSJC":2,"SKZC":"111100000000","JASMC":"B202"}]""",
            diagnostic = false,
        )
        awaitState {
            if (!isShown("jw_config_confirm")) {
                currentWebViewOrNull()?.let { shadowOf(it).lastEvaluatedJavascriptCallback?.onReceiveValue("null") }
            }
            isShown("jw_config_confirm")
        }
    }

    /**
     * 从学校列表打开哈工程并抓取，由教务接口返回 [rows]。
     * [diagnostic] 为真时点排错按钮，否则点学校走正常导入。
     */
    private fun startHeuCapture(rows: String, diagnostic: Boolean = true) {
        activity = ActivityScenario.launch(Intent(context, JwImportActivity::class.java))
        awaitState { compose.onAllNodesWithTag("school_index_bar").fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasTestTag("school_search") and hasSetTextAction()).fetchSemanticsNodes().isEmpty()) {
            compose.onAllNodesWithTag("school_search").onFirst().performClick()
        }
        compose.onNode(hasTestTag("school_search") and hasSetTextAction()).performTextInput("哈尔滨工程大学")
        awaitState { compose.onAllNodesWithTag("school_diagnose").fetchSemanticsNodes().size == 1 }
        if (diagnostic) {
            compose.onNodeWithTag("school_diagnose").performClick()
        } else {
            compose.onNode(hasTestTag("school_item") and hasText("哈尔滨工程大学")).performScrollTo().performClick()
        }
        awaitState { compose.onAllNodes(hasTestTag("jw_capture") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithTag("jw_capture").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val web = currentWebView()
        val captureId = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
            .find(shadowOf(web).lastEvaluatedJavascript)!!.value
        val payload = JSONObject()
            .put("ok", true).put("captureId", captureId).put("xnxq", "2026-2027-1").put("startDate", "2026-09-07")
            .put("data", """{"code":"0","datas":{"xskcb":{"totalSize":${JSONArray(rows).length()},"rows":$rows}}}""")
            .put("periods", JSONArray("""[{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"08:50","end":"09:35"}]"""))
        val bridge = shadowOf(web).getJavascriptInterface("__sleepyBridge")
        bridge.javaClass.getMethod("onWiseduResult", String::class.java).apply { isAccessible = true }
            .invoke(bridge, payload.toString())
    }

    private fun currentWebView(): WebView = requireNotNull(currentWebViewOrNull())

    private fun currentWebViewOrNull(): WebView? {
        var web: WebView? = null
        activity!!.onActivity { web = findWebView(it.window.decorView) }
        return web
    }

    private fun findWebView(view: View): WebView? = when (view) {
        is WebView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findWebView(view.getChildAt(it)) }
        else -> null
    }

    private fun openConfirmationDraft(): String {
        val id = saveDraft(confirmationSnapshot())
        assertNoImportedRows()
        launchDraft(id, "jw_config_confirm")
        return id
    }

    private fun confirmationSnapshot() = JwImportDraftSnapshot(
        school = JwSchoolInfo(
            sortKey = "UJS", name = "P15 内存回归学校", url = "https://example.edu.cn/yjs",
            type = JwProtocol.TYPE_SG_ASSET, status = JwSchoolInfo.STATUS_SUPPORTED,
        ),
        courses = listOf(JwCourse(
            name = "离散数学", room = "A101", teacher = "甲", day = 1,
            startNode = 1, endNode = 1, startWeek = 1, endWeek = 16, type = 0,
            startTime = "08:00", endTime = "08:45",
        )),
        periods = listOf(JwImportDraftPeriod(1, "08:00", "08:45")),
        termStartDate = "2026-09-07",
        tableName = initialTableName,
        phase = JwImportDraftPhase.CONFIGURE_CONFIRM,
        termWeekCount = 24,
        datedCourseOrigin = "",
        importSourceJson = metadata,
        selectedSgAdapterId = "UJS_02",
    )

    private fun saveDraft(snapshot: JwImportDraftSnapshot): String {
        val id = runBlocking { drafts.save(snapshot, sourceType = "jw", sourceUrl = snapshot.school.url) }
        assertEquals(snapshot, runBlocking { drafts.get(id) })
        return id
    }

    /** 与添加课表页的草稿入口相同：只带草稿编号启动导入页，等到 [awaitTag] 出现。 */
    private fun launchDraft(id: String, awaitTag: String) {
        activity = ActivityScenario.launch<JwImportActivity>(
            Intent(context, JwImportActivity::class.java).putExtra(JwImportActivity.EXTRA_DRAFT_ID, id)
        )
        awaitState { isShown(awaitTag) }
    }

    private fun isShown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun storedDrafts() = runBlocking { database.importDraftDao().getAll() }

    private fun courseNames(tableId: Long) =
        runBlocking { database.courseDao().getByTable(tableId) }.map { it.courseName }

    private fun replaceWeeks(value: String) {
        compose.onNodeWithTag("jw_weeks_field").performScrollTo().performTextReplacement(value)
        compose.onNodeWithTag("jw_weeks_field").assertTextContains(value)
    }

    private fun assertNoImportedRows() {
        assertEquals("An unconfirmed or rejected import must not create a timetable", 0,
            runBlocking { database.timeTableDao().count() })
        assertTrue("An unconfirmed or rejected import must not insert courses",
            runBlocking { database.courseDao().getAll().isEmpty() })
        assertTrue("An unconfirmed or rejected import must not create a bell schedule",
            runBlocking { database.periodTableDao().getAll().isEmpty() })
    }

    private fun awaitState(predicate: () -> Boolean) {
        compose.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            predicate()
        }
        compose.waitForIdle()
    }

    private fun replaceField(type: Class<*>, owner: Any?, name: String, value: Any?) {
        val field = type.getDeclaredField(name).apply { isAccessible = true }
        replacedFields += RestoredField(field, owner, field.get(owner))
        field.set(owner, value)
    }

    private data class RestoredField(val field: Field, val owner: Any?, val originalValue: Any?)
}
