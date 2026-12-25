package com.lingion.sleepy.ui.screen.imports

import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.MainActivity
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.widget.notification.ReminderRescheduler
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

/** 从其他应用分享或打开的课表文件: 已有课表时先问写到哪里, 没有课表时直接新建。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class ExternalImportTargetTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private var model: ScheduleViewModel? = null

    private val sharedText =
        """{"name":"Shared","startDate":"2026-09-07","courses":[{"name":"Physics","day":2,"startNode":3,"step":2}]}"""

    @Before fun setup() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val delegate = SleepyApp::class.java.getDeclaredField("repository\$delegate")
        delegate.isAccessible = true
        delegate.set(app, lazyOf(ScheduleRepository(db)))
        AppPrefs.clearCurrentTableId(app)
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        MainActivity.pendingImportText = null
    }

    @After fun cleanup() {
        MainActivity.pendingImportText = null
        model?.viewModelScope?.coroutineContext?.get(Job)?.let { job ->
            job.cancel()
            await { job.isCompleted }
            runBlocking { job.cancelAndJoin() }
        }
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        AppPrefs.clearCurrentTableId(app)
        db.close()
    }

    @Test fun targetIsTheSelectedTableThenTheDefaultOne() = runBlocking {
        assertNull(externalAppendTarget(app))
        insertTables()
        assertEquals("没有选过课表时用默认课表", 1L, externalAppendTarget(app)?.id)
        AppPrefs.setCurrentTableId(app, 2L)
        assertEquals(2L, externalAppendTarget(app)?.id)
        AppPrefs.setCurrentTableId(app, 99L)
        assertEquals("选过的课表已删除时回到默认课表", 1L, externalAppendTarget(app)?.id)
    }

    @Test fun appendWritesTheCoursesIntoTheCurrentTable() {
        insertTables()
        AppPrefs.setCurrentTableId(app, 2L)
        openSharedText()
        await { isShown("import_external_third") }
        compose.onNodeWithText(app.getString(R.string.import_external_body, "Selected timetable")).assertExists()
        assertNull("取出后清空, 不重复导入", MainActivity.pendingImportText)

        compose.onNodeWithTag("import_external_third").performClick()
        await { isShown("import_select_confirm") }
        compose.onNodeWithTag("import_select_confirm").performClick()
        await { isShown("import_preview_apply") }
        compose.onNodeWithTag("import_preview_apply").performClick()
        await { courseNames(2L) == listOf("Physics") }
        assertEquals(emptyList<String>(), courseNames(1L))
    }

    /** 给另一张课表导入后首页会切到它, 但保存的选择仍是旧课表 */
    @Test fun appendTargetFollowsTheHomePageAfterAnImportSwitchedIt() {
        insertTables()
        val viewModel = ScheduleViewModel()
        model = viewModel
        await { viewModel.state.value.tables.size == 2 }
        viewModel.selectTable(2L)
        await { viewModel.state.value.tables.find { it.isDefault }?.id == 2L }
        runBlocking { SleepyApp.get().repository.setDefault(1L) }
        await { viewModel.state.value.selectedTableId == 1L }
        assertEquals("保存的选择没有跟着变", 2L, AppPrefs.getCurrentTableId(app))

        openSharedText(viewModel = viewModel)
        await { isShown("import_external_third") }
        compose.onNodeWithText(app.getString(R.string.import_external_body, "Default timetable")).assertExists()
    }

    // 确认页弹窗里有文本输入框, 屏幕宽度不是 320dp 时布局停不下来 (Robolectric #8460)。
    @Config(qualifiers = "en-w320dp-h640dp-port-mdpi")
    @Test fun newTableGoesToTheConfirmPageWithoutTouchingTheCurrentTable() {
        insertTables()
        AppPrefs.setCurrentTableId(app, 2L)
        openSharedText()
        await { isShown("import_external_confirm") }
        compose.onNodeWithTag("import_external_confirm").performClick()
        await { isShown("import_confirm_dialog_confirm") }
        assertEquals(emptyList<String>(), courseNames(2L))
    }

    @Test fun cancelImportsNothing() {
        insertTables()
        openSharedText()
        await { isShown("import_external_dismiss") }
        compose.onNodeWithTag("import_external_dismiss").performClick()
        await { !isShown("import_external_dismiss") }
        assertEquals(false, isShown("import_confirm_dialog_confirm") || isShown("import_select_confirm"))
        assertEquals(emptyList<String>(), courseNames(1L))
    }

    // 确认页弹窗里有文本输入框, 屏幕宽度不是 320dp 时布局停不下来 (Robolectric #8460)。
    @Config(qualifiers = "en-w320dp-h640dp-port-mdpi")
    @Test fun withoutAnyTableTheChoiceIsSkipped() {
        openSharedText()
        await { isShown("import_confirm_dialog_confirm") }
        assertEquals(false, isShown("import_external_third"))
    }

    @Test fun addCoursePageLeavesTheSharedTextForTheImportPage() {
        insertTables()
        openSharedText(targetTableId = 1L, addingCourses = true)
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(sharedText, MainActivity.pendingImportText)
        assertEquals(false, isShown("import_external_third") || isShown("import_select_confirm"))
    }

    private fun insertTables() = runBlocking {
        db.timeTableDao().insert(TimeTableEntity(
            id = 1, name = "Default timetable", startDate = "2026-09-07", isDefault = true,
        ))
        db.timeTableDao().insert(TimeTableEntity(
            id = 2, name = "Selected timetable", startDate = "2026-09-07", isDefault = false,
        ))
        Unit
    }

    private fun openSharedText(
        targetTableId: Long = 0L, addingCourses: Boolean = false, viewModel: ScheduleViewModel = ScheduleViewModel(),
    ) {
        model = viewModel
        MainActivity.pendingImportText = sharedText
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.Classic) {
                    AddTableScreen(
                        onBack = {}, onCreateNewTable = {}, onJwImportRequested = {}, onImported = {},
                        targetTableId = targetTableId, addingCourses = addingCourses, viewModel = viewModel,
                    )
                }
            }
        }
    }

    private fun courseNames(tableId: Long) =
        runBlocking { SleepyApp.get().repository.getCourses(tableId) }.map { it.courseName }

    private fun isShown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun await(condition: () -> Boolean) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }
}
