package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.SmartPeriodConfig
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class EditTableDraftRestoreTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var model: ScheduleViewModel

    @Before fun setup() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        runBlocking { db.timeTableDao().insert(TimeTableEntity(id = 1, name = "Original", startDate = "2026-09-07", isDefault = true)) }
        model = ScheduleViewModel()
    }

    @After fun cleanup() {
        model.viewModelScope.cancel()
        ReminderRescheduler.resetForTest()
        db.close()
    }


    /** 周数为 0、空白或溢出时不能开始保存; 单周课表可以。 */
    @Test fun weekCountIsValidatedBeforeSavingStarts() {
        var saveStarts = 0
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                EditTableScreen(tableId = 1, onBack = {}, onSaved = {}, onDeleted = {}, viewModel = model,
                    onSaveStarted = { saveStarts++; false })
            }
        }
        awaitField(R.string.edit_table_max_week)
        for ((value, expected) in listOf("0" to 0, "" to 0, "999999999999999" to 0, "1" to 1)) {
            scrollTo(app.getString(R.string.edit_table_max_week))
            compose.onNode(hasSetTextAction() and hasText(app.getString(R.string.edit_table_max_week))).performTextReplacement(value)
            scrollTo(app.getString(R.string.edit_table_save))
            compose.onNodeWithText(app.getString(R.string.edit_table_save)).performClick()
            compose.runOnIdle { assertEquals("周数 '$value'", expected, saveStarts) }
        }
        assertEquals(20, runBlocking { db.timeTableDao().getById(1)!!.maxWeek })
    }

    private fun awaitField(label: Int) = compose.waitUntil(10_000) {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        compose.onAllNodes(hasSetTextAction() and hasText(app.getString(label))).fetchSemanticsNodes().size == 1
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    /** 去节假日页再回来 (进程恢复后内存里的保存策略已丢), 所有未保存的输入都在, 写共用作息前仍要确认。 */
    @Test fun restoredDraftKeepsEveryInputAndStillConfirmsBeforeWritingASharedSchedule() {
        val original = """[{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"09:00","end":"09:45"}]"""
        runBlocking {
            db.periodTableDao().insert(PeriodTableEntity(id = 10, name = "Shared", nodesPerDay = 2, timeJson = original))
            db.timeTableDao().update(TimeTableEntity.snapshotForBind(db.timeTableDao().getById(1)!!, 10))
            db.timeTableDao().insert(TimeTableEntity(id = 2, name = "Other", startDate = "2026-09-07", periodTableId = 10))
        }
        val editing = mutableStateOf(true)
        var saved = false
        var holidayTable: Long? = null
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                    val holder = rememberSaveableStateHolder()
                    if (editing.value) holder.SaveableStateProvider("shared-editor") {
                        EditTableScreen(tableId = 1, onBack = {}, onSaved = { saved = true }, onDeleted = {},
                            onOpenHoliday = { holidayTable = it; editing.value = false }, viewModel = model)
                    } else {
                        Button(onClick = {
                            // Reproduce the lost in-memory policy state after process restoration.
                            model.removeEditState(1)
                            editing.value = true
                        }) { Text("Restore editor") }
                    }
                }
            }
        }
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            model.state.value.effectivePeriodTable?.id == 10L
        }
        awaitField(R.string.edit_table_name)
        val inputs = mapOf(R.string.edit_table_name to "Unsubmitted name", R.string.edit_table_start_date to "2026-09-14",
            R.string.edit_table_max_week to "23")
        inputs.forEach { (label, value) -> compose.onNodeWithText(app.getString(label)).performTextReplacement(value) }
        scrollTo(app.getString(R.string.edit_table_time_slots))
        compose.onNodeWithText(app.getString(R.string.edit_table_time_slots)).performClick()
        scrollTo("09:00")
        compose.onAllNodesWithContentDescription(app.getString(R.string.delete_period))[1].performClick()
        scrollTo(app.getString(R.string.settings_holiday_title_rules))
        compose.onNodeWithText(app.getString(R.string.settings_holiday_title_rules)).performClick()
        assertEquals(1L, holidayTable)
        compose.onNodeWithText("Restore editor").performClick()
        scrollTo(app.getString(R.string.edit_table_name))
        inputs.forEach { (label, value) -> compose.onNodeWithText(app.getString(label)).assertTextContains(value) }
        scrollTo(app.getString(R.string.edit_table_save))
        compose.onNodeWithText(app.getString(R.string.edit_table_save)).performClick()
        compose.onNodeWithText(app.getString(R.string.schedule_conflict_dialog_title)).assertIsDisplayed()
        assertFalse(saved)
        assertEquals("Original", runBlocking { db.timeTableDao().getById(1)!!.name })
        assertEquals(original, runBlocking { db.periodTableDao().getById(10)!!.timeJson })
        assertEquals(10L, runBlocking { db.timeTableDao().getById(2)!!.periodTableId })
        compose.onNodeWithText(app.getString(R.string.schedule_conflict_option_detach_title)).performClick()
        scrollTo(app.getString(R.string.edit_table_save))
        compose.onNodeWithText(app.getString(R.string.edit_table_save)).performClick()
        compose.waitUntil(10_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            saved
        }
        val row = runBlocking { db.timeTableDao().getById(1)!! }
        assertEquals(listOf("Unsubmitted name", "2026-09-14", 23, null, ""),
            listOf(row.name, row.startDate, row.maxWeek, row.periodTableId, row.preBindSnapshotJson))
        assertEquals(original, runBlocking { db.periodTableDao().getById(10)!!.timeJson })
    }
}
