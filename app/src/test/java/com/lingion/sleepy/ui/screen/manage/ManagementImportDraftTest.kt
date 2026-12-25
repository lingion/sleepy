package com.lingion.sleepy.ui.screen.manage

import android.content.Intent
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.ImportDraftEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.jw.JwCourse
import com.lingion.sleepy.data.jw.JwImportDraftCodec
import com.lingion.sleepy.data.jw.JwImportDraftPeriod
import com.lingion.sleepy.data.jw.JwImportDraftSnapshot
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.repository.ImportDraftRepository
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.screen.imports.JwImportActivity
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 课表管理页的导入草稿入口。导入页退出时可以保留草稿，这里是唯一能再打开或删除它的地方，
 * 入口被删掉后草稿只会留在数据库里。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class ManagementImportDraftTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var model: ScheduleViewModel

    @Before fun setup() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        installDependency("repository\$delegate", ScheduleRepository(db))
        installDependency("importDraftRepository\$delegate", ImportDraftRepository(db))
        AppPrefs.clearCurrentTableId(app)
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        runBlocking {
            db.timeTableDao().insert(TimeTableEntity(
                id = 1, name = "Original timetable", startDate = "2026-09-07", isDefault = true,
            ))
        }
        AppPrefs.setCurrentTableId(app, 1L)
        model = ScheduleViewModel()
        await { model.state.value.currentTable?.id == 1L }
    }

    @After fun cleanup() {
        val modelJob = model.viewModelScope.coroutineContext[Job]!!
        modelJob.cancel()
        await { modelJob.isCompleted }
        runBlocking { modelJob.cancelAndJoin() }
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        AppPrefs.clearCurrentTableId(app)
        db.close()
    }

    @Test fun entryAppearsOnlyWhileAReadableDraftExists() {
        insertDraft("broken", payload = "{}")
        showPage()
        compose.onNodeWithText("Original timetable").assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.import_drafts)).assertDoesNotExist()

        insertDraft("draft-1", payload = payload("Harbin Engineering University"))
        await { isShown("import_draft_restore#0") }
        scrollTo("import_draft_restore#0")
        compose.onNodeWithText(app.getString(R.string.import_drafts)).assertExists()
        compose.onNodeWithText("Harbin Engineering University").assertIsDisplayed()
        // 月份和分隔符随系统语言数据变化，只核对日期和分钟。
        compose.onNodeWithText("Dec 24, 2026", substring = true).assertIsDisplayed()
        compose.onNodeWithText(":37:", substring = true).assertIsDisplayed()
        assertEquals("读不出的草稿不列出来", 1,
            compose.onAllNodesWithText(app.getString(R.string.import_draft_saved_at, ""), substring = true)
                .fetchSemanticsNodes().size)
    }

    @Test fun restoreOpensTheImportPageWithThatDraft() {
        insertDraft("older", payload = payload("Older School"), updatedAt = savedAt - 60_000)
        insertDraft("newer", payload = payload("Newer School"))
        showPage()
        await { isShown("import_draft_restore#1") }
        scrollTo("import_draft_restore#1")
        compose.onNodeWithTag("import_draft_restore#1").performClick()
        assertOpened("older")

        compose.onNodeWithText("Newer School").performClick()
        assertOpened("newer")
        assertEquals("只打开导入页，草稿要等写入后才删", setOf("older", "newer"), draftIds())
    }

    @Test fun deleteRemovesOnlyTheConfirmedDraft() {
        insertDraft("older", payload = payload("Older School"), updatedAt = savedAt - 60_000)
        insertDraft("newer", payload = payload("Newer School"))
        showPage()
        await { isShown("import_draft_delete#1") }
        scrollTo("import_draft_delete#1")
        compose.onNodeWithTag("import_draft_delete#1").performClick()
        await { isShown("import_draft_delete_dismiss") }
        compose.onNodeWithTag("import_draft_delete_dismiss").performClick()
        await { !isShown("import_draft_delete_dismiss") }
        assertEquals(setOf("older", "newer"), draftIds())

        compose.onNodeWithTag("import_draft_delete#1").performClick()
        await { isShown("import_draft_delete_confirm") }
        compose.onNodeWithTag("import_draft_delete_confirm").performClick()
        await { draftIds() == setOf("newer") && !isShown("import_draft_delete#1") }
        compose.onNodeWithText("Newer School").assertExists()
        assertNull(shadowOf(app).nextStartedActivity)
    }

    private fun showPage() {
        // 桌面启动等无关的启动记录先清掉
        while (shadowOf(app).nextStartedActivity != null) Unit
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.Classic) {
                    ManagementPage(
                        onAddTable = {}, onManualAdd = {}, onEditCurrentTable = {}, onOpenPeriodTables = {},
                        onExportRequested = {}, onOpenAllTables = {}, viewModel = model,
                    )
                }
            }
        }
    }

    private fun assertOpened(id: String) {
        var started: Intent? = null
        await { started = started ?: shadowOf(app).nextStartedActivity; started != null }
        assertEquals(JwImportActivity::class.java.name, started!!.component?.className)
        assertEquals(id, started!!.getStringExtra(JwImportActivity.EXTRA_DRAFT_ID))
    }

    private val savedAt = LocalDateTime.of(2026, 12, 24, 10, 37, 5)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun insertDraft(id: String, payload: String, updatedAt: Long = savedAt) = runBlocking {
        db.importDraftDao().insert(ImportDraftEntity(
            id = id, sourceType = "jw", sourceUrl = "", payloadJson = payload,
            createdAt = updatedAt - 1_000, updatedAt = updatedAt,
        ))
    }

    private fun payload(schoolName: String) = JwImportDraftCodec.toJson(JwImportDraftSnapshot(
        school = JwSchoolInfo(sortKey = "H", name = schoolName),
        courses = listOf(JwCourse("Physics", "B202", "Teacher", 5, 1, 1, 1, 16)),
        periods = listOf(JwImportDraftPeriod(1, "08:00", "08:45")),
    ))

    private fun draftIds() = runBlocking { db.importDraftDao().getAll() }.map { it.id }.toSet()

    private fun isShown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun scrollTo(tag: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
    }

    private fun installDependency(field: String, value: Any) {
        SleepyApp::class.java.getDeclaredField(field).apply { isAccessible = true }.set(app, lazyOf(value))
    }

    private fun await(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }
}
