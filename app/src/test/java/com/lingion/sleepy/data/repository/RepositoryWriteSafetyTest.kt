package com.lingion.sleepy.data.repository

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.HolidayTransferEntry
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 写路径的数据安全: 季节作息不污染基准时间, 撤回不丢步、不丢调休映射。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class RepositoryWriteSafetyTest {
    @get:Rule val room = RepositoryRule()
    private val repo get() = room.repo
    private val table = TimeTableEntity(id = 1, name = "Local", startDate = "2026-09-07", createdAt = 0, isDefault = true)
    private val course = CourseEntity(id = 42, tableId = 1, groupId = "math", courseName = "Math",
        day = 1, startNode = 1, step = 1, startWeek = 1, endWeek = 16, color = "#FF00FF00")
    private val baseJson = TimeTableUtils.buildTimeJsonFromRows(listOf(
        TimeSlotRow(1, "08:00", "08:45"), TimeSlotRow(2, "09:00", "09:45"),
    ))
    private val period = PeriodTableEntity(id = 7, name = "Seasonal", nodesPerDay = 2, timeJson = baseJson,
        comboScheduleJson = """{"publicSchedules":[{"name":"w","startDate":"2000-01-01","endDate":"2099-12-31","timeSlots":[{"number":1,"startTime":"08:30","endTime":"09:00"}]}]}""")

    @Before
    fun setup() = runBlocking {
        room.db.timeTableDao().insert(table)
        room.db.courseDao().insert(course)
        UndoManager.clear()
    }

    private suspend fun bindSeasonal(): TimeTableEntity {
        room.db.periodTableDao().insert(period)
        room.db.timeTableDao().update(TimeTableEntity.snapshotForBind(table, period.id))
        return repo.getTable(1)!!
    }

    @Test fun jwUpdateKeepsSeasonalBaseTimes() = runBlocking {
        bindSeasonal()
        repo.updateImportedCourses(1, listOf(course.copy(room = "New room")))
        assertEquals(baseJson, repo.getPeriodTable(period.id)!!.timeJson)
    }

    @Test fun savingAnEdgeSlotKeepsSeasonalBaseTimes() = runBlocking {
        val expected = bindSeasonal().hydratedWith(period)
        listOf(TimeTableUtils.EdgeClass.After, TimeTableUtils.EdgeClass.Before).forEach { edge ->
            val current = repo.getTable(1)!!.hydratedWith(repo.effectivePeriodTable(1))
            val (start, end) = if (edge == TimeTableUtils.EdgeClass.After) "21:00" to "21:45" else "07:00" to "07:45"
            val edited = TimeTableUtils.insertEdgeNode(current.timeJson, edge, start, end)
            val node = if (edge == TimeTableUtils.EdgeClass.After) 3 else 0
            val draft = course.copy(id = 0, groupId = "", courseName = "Edge $node", startNode = node, isIrregularNode = true)
            assertEquals(true, repo.saveCourseDraft(listOf(draft), null, repo.getCourses(1), current, edited, emptyList()))
        }
        val saved = repo.getPeriodTable(period.id)!!
        val rows = TimeTableUtils.parseTimeSlotRows(saved.timeJson)
        assertEquals(listOf(0, 1, 2, 3), rows.map { it.node })
        assertEquals("08:00", rows.single { it.node == 1 }.start)
        assertEquals(4, saved.nodesPerDay)
        // 有课前时段时季节规则仍然生效。
        assertEquals("08:30", TimeTableUtils.parseTimeSlotRows(expected.hydratedWith(saved).timeJson).single { it.node == 1 }.start)
    }

    @Test fun undoingATableDeletionRestoresHolidayTransfers() = runBlocking {
        val transfers = listOf(HolidayTransferEntry(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-10"), "s"))
        AppPrefs.setHolidayTransfers(room.app, 1, transfers)
        repo.deleteTable(1)
        assertEquals(emptyList<HolidayTransferEntry>(), AppPrefs.getHolidayTransfers(room.app, 1))
        repo.restoreLastSnapshot()
        assertEquals(transfers, AppPrefs.getHolidayTransfers(room.app, 1))
        repo.redoLastUndo()
        assertEquals(emptyList<HolidayTransferEntry>(), AppPrefs.getHolidayTransfers(room.app, 1))
    }

    @Test fun deletingTheDefaultTableHandsDefaultAndCurrentToTheNewestRemaining() = runBlocking {
        room.db.timeTableDao().insert(table.copy(id = 2, name = "Older", createdAt = 1, isDefault = false))
        room.db.timeTableDao().insert(table.copy(id = 3, name = "Newer", createdAt = 2, isDefault = false))
        AppPrefs.setCurrentTableId(room.app, 1)
        repo.deleteTable(1)
        assertEquals(listOf(3L), room.db.timeTableDao().getAll().filter { it.isDefault }.map { it.id })
        assertEquals(3L, AppPrefs.getCurrentTableId(room.app))
    }

    @Test fun undoingACurrentTableDeletionReselectsItAndRedoHandsOverAgain() = runBlocking {
        room.db.timeTableDao().insert(table.copy(id = 2, name = "Other", createdAt = 1, isDefault = false))
        AppPrefs.setCurrentTableId(room.app, 1)
        repo.deleteTable(1)
        assertEquals(2L, AppPrefs.getCurrentTableId(room.app))
        repo.restoreLastSnapshot()
        assertEquals(1L, AppPrefs.getCurrentTableId(room.app))
        assertEquals(1L, room.db.timeTableDao().getDefault()?.id)
        repo.redoLastUndo()
        assertEquals(2L, AppPrefs.getCurrentTableId(room.app))
    }

    @Test fun deletingNothingLeavesNoUndoStep() = runBlocking {
        repo.deleteCourse(999)
        repo.deleteCourseGroup(1, "")
        repo.deleteCourseGroup(1, "missing")
        assertFalse(repo.canUndo)
    }

    @Test fun failedUndoKeepsTheStep() = runBlocking {
        // 引用不存在课表的课程行会让恢复事务因外键失败。
        UndoManager.capture(emptyList(), listOf(course.copy(tableId = 999)), null)
        assertTrue(runCatching { repo.restoreLastSnapshot() }.isFailure)
        assertTrue(repo.canUndo)
        assertFalse(repo.canRedo)
        assertEquals(listOf(course), repo.getCourses(1))
    }

    @Test fun failureInsideACompositeWriteRollsEverythingBack() = runBlocking {
        val result = runCatching {
            repo.atomically {
                repo.updateTable(table.copy(name = "Renamed"))
                repo.deleteCourse(course.id)
                error("boom")
            }
        }
        assertTrue(result.isFailure)
        assertEquals("Local", repo.getTable(1)!!.name)
        assertEquals(listOf(course), repo.getCourses(1))
    }
}
