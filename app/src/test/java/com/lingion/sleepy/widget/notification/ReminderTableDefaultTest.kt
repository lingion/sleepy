package com.lingion.sleepy.widget.notification

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.AppPrefs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class ReminderTableDefaultTest {
    private lateinit var app: SleepyApp
    private lateinit var db: AppDatabase
    private lateinit var repo: ScheduleRepository

    @Before fun setup() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        UndoManager.clear()
        ReminderRescheduler.resetForTest()
        db.timeTableDao().insert(TimeTableEntity(id = 1, name = "Default", startDate = "2026-09-07", isDefault = true))
        db.timeTableDao().insert(TimeTableEntity(id = 2, name = "Selected", startDate = "2026-09-07"))
        AppPrefs.setCurrentTableId(app, 2)
    }

    @After fun cleanup() {
        UndoManager.clear()
        ReminderRescheduler.resetForTest()
        AppPrefs.clearCurrentTableId(app)
        db.close()
    }

    private suspend fun enabledIds() = AndroidBeforeClassDataSource(app).resolveReminderTables().map { it.id }.toSet()

    @Test fun automaticModeFollowsTheCurrentSelectionAndFallsBackToTheDefaultTable() = runBlocking {
        for ((current, enabled) in listOf(2L to 2L, 1L to 1L, 99L to 1L)) {
            AppPrefs.setCurrentTableId(app, current)
            assertEquals("current=$current", setOf(enabled), enabledIds())
        }
        db.timeTableDao().update(db.timeTableDao().getById(1)!!.copy(reminderEnabled = false))
        assertEquals("fallback was switched off", emptySet<Long>(), enabledIds())
    }

    @Test fun manualSelectionSurvivesImportsSwitchingAndRepositoryRecreation() = runBlocking {
        repo.setTableReminderEnabled(1, true)
        assertEquals(setOf(1L, 2L), enabledIds())
        repo.setTableReminderEnabled(2, false)
        AppPrefs.setCurrentTableId(app, 2)
        repo.importNewTable(TimeTableEntity(name = "Imported", startDate = "2026-09-07"), emptyList(), null)
        assertEquals(setOf(1L), enabledIds())
        val reloaded = ScheduleRepository(db).getReminderTables()
        assertEquals(setOf(1L), reloaded.filter { it.reminderEnabled }.map { it.id }.toSet())
        assertEquals("Selected" to "2026-09-07", reloaded.first { it.id == 2L }.let { it.name to it.startDate })
    }

    @Test fun settingsAndDailyAgendasUseTheSameSelectionAsBeforeClassReminders() = runBlocking {
        suspend fun agendaTables(day: Int) =
            loadDailyAgenda(app, LocalDate.of(2026, 11, day)).agenda.sourceTables.map { it.id }.toSet()
        assertEquals(setOf(2L), repo.observeReminderTables().first().filter { it.reminderEnabled }.map { it.id }.toSet())
        for (day in 4..5) assertEquals(setOf(2L), agendaTables(day))
        repo.setTableReminderEnabled(1, true)
        assertEquals(setOf(1L, 2L), agendaTables(4))
    }

    @Test fun turningOffTheOnlyTableEnablesNoOtherAndUndoRestoresAutomaticMode() = runBlocking {
        repo.setTableReminderEnabled(2, false)
        assertEquals(emptySet<Long>(), enabledIds())
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(setOf(2L), enabledIds())
        assertTrue(repo.redoLastUndo())
        AppPrefs.setCurrentTableId(app, 1)
        assertEquals(emptySet<Long>(), enabledIds())
    }
}
