package com.lingion.sleepy.ui.nav

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.awaitOnMainLooper
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.screen.schedule.ScheduleViewModel
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-port-xhdpi", application = SleepyApp::class)
class EditorCreationRoomTest {
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var model: ScheduleViewModel

    @Before fun setup() {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        AppPrefs.clearCurrentTableId(app)
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        runBlocking {
            db.timeTableDao().insert(
                TimeTableEntity(id = 1, name = "Original", startDate = "2026-09-07", isDefault = true)
            )
        }
        AppPrefs.setCurrentTableId(app, 1L)
        model = ScheduleViewModel()
        awaitOnMainLooper { model.state.value.currentTable?.id == 1L }
    }

    @After fun cleanup() {
        val modelJob = model.viewModelScope.coroutineContext[Job]!!
        modelJob.cancel()
        // Room query cancellation can finish on IO and dispatch back to Main. Pump
        // Main until every child stops before joining or closing its database.
        awaitOnMainLooper { modelJob.isCompleted }
        runBlocking { modelJob.cancelAndJoin() }
        ReminderRescheduler.resetForTest()
        UndoManager.clear()
        AppPrefs.clearCurrentTableId(app)
        db.close()
    }

    @Test fun newAndRestoredTablesUseOneRoomRowEachWithoutChangingSelection() {
        lateinit var creation: EditorCreation
        creation = model.newTableEditorCreation("new-table", restoredId = null, fallbackId = 1L)
        repeat(3) { creation.start() }
        val id = readyId(creation)
        val rows = tables()
        assertEquals(2, rows.size)
        assertNotNull(rows.find { it.id == id })
        assertFalse(rows.single { it.id == id }.isDefault)
        assertEquals(1L, rows.single { it.isDefault }.id)
        assertTrue(model.state.value.tables.any { it.id == id })
        assertEquals(1L, model.state.value.selectedTableId)
        assertEquals(1L, AppPrefs.getCurrentTableId(app))
        assertSame(creation, model.newTableEditorCreation("new-table", restoredId = id, fallbackId = 1L))

        // 进程重建后没有缓存, 只能凭恢复的 id 找回草稿
        lateinit var restored: EditorCreation
        restored = model.newTableEditorCreation("restored-table", restoredId = id, fallbackId = 1L)
        repeat(3) { restored.start() }
        assertEquals(id, readyId(restored))
        assertEquals(rows, tables())
        assertEquals(1L, model.state.value.selectedTableId)
    }

    @Test fun earlyTableBackDeletesRoomRowAndPublishedListBeforeCloseCallback() {
        var closed = false
        var roomIdsAtClose = emptyList<Long>()
        var visibleIdsAtClose = emptyList<Long>()
        var selectedAtClose: Long? = null
        val creation = model.newTableEditorCreation("discard-table", restoredId = null, fallbackId = 1L)
        creation.start()
        creation.discardAndClose {
            roomIdsAtClose = tables().map { it.id }
            visibleIdsAtClose = model.state.value.tables.map { it.id }
            selectedAtClose = model.state.value.selectedTableId
            closed = true
        }
        awaitOnMainLooper { closed }
        assertEquals(listOf(1L), roomIdsAtClose)
        assertEquals(listOf(1L), visibleIdsAtClose)
        assertEquals(1L, selectedAtClose)
        assertEquals(1L, tables().single { it.isDefault }.id)
    }

    @Test fun firstTableDraftIsReadyWithARealDefaultRow() {
        runBlocking { db.timeTableDao().deleteAll() }
        awaitOnMainLooper { model.state.value.tables.isEmpty() && model.state.value.selectedTableId == null }
        lateinit var creation: EditorCreation
        creation = model.newTableEditorCreation("first-table", restoredId = null, fallbackId = null)
        creation.start()
        val id = readyId(creation)
        assertEquals(id, tables().single().id)
        assertTrue(tables().single().isDefault)
        assertEquals(id, model.state.value.currentTable?.id)
    }

    @Test fun periodReadyAndDiscardUseTheRealRowAndWaitForListCleanup() {
        // 默认名称按应用内语言生成, 这里系统语言是 en
        val previousLocale = Locale.getDefault()
        val previousLanguage = AppPrefs.getLanguage(app)
        AppPrefs.setLanguage(app, "zh-CN")
        lateinit var creation: EditorCreation
        val id: Long
        try {
            creation = model.newPeriodEditorCreation("new-period", restoredId = null)
            creation.start()
            id = readyId(creation)
        } finally {
            AppPrefs.setLanguage(app, previousLanguage)
            Locale.setDefault(previousLocale)
        }
        val row = runBlocking { db.periodTableDao().getById(id) }
        assertNotNull(row)
        assertEquals("新建作息表", row!!.name)
        assertEquals(TimeTableUtils.DEFAULT_TIME_JSON, row.timeJson)
        assertTrue(model.allPeriodTables.value.any { it.id == id })
        assertEquals(1L, model.state.value.selectedTableId)

        var closed = false
        var deletedInRoomAtClose = false
        var deletedInListAtClose = false
        creation.discardAndClose {
            deletedInRoomAtClose = runBlocking { db.periodTableDao().getById(id) == null }
            deletedInListAtClose = model.allPeriodTables.value.none { it.id == id }
            closed = true
        }
        awaitOnMainLooper { closed }
        assertTrue(deletedInRoomAtClose)
        assertTrue(deletedInListAtClose)
        assertEquals(listOf(1L), tables().map { it.id })
    }

    private fun tables(): List<TimeTableEntity> = runBlocking { db.timeTableDao().getAll() }

    private fun readyId(creation: EditorCreation): Long {
        awaitOnMainLooper { creation.state.value !is EditorCreationState.Initializing }
        val state = creation.state.value
        if (state is EditorCreationState.Failed) throw AssertionError("Editor creation failed", state.cause)
        return (state as EditorCreationState.Ready).id
    }
}
