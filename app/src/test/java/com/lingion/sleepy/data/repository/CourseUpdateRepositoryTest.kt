package com.lingion.sleepy.data.repository

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.diff.diffImportedCourses
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.TimeTableUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class CourseUpdateRepositoryTest {
    @get:Rule val room = RepositoryRule()
    private val repo get() = room.repo
    private val table = TimeTableEntity(id = 1, name = "Local", startDate = "2026-09-07", createdAt = 0)
    private val other = table.copy(id = 2, name = "Selected", isDefault = true)
    private val old = CourseEntity(id = 42, tableId = 1, groupId = "math", courseName = "Math",
        day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF00FF00", alias = "My math")

    @Before
    fun setup() = runBlocking {
        room.db.timeTableDao().insert(table)
        room.db.timeTableDao().insert(other)
        room.db.courseDao().insert(old)
        UndoManager.clear()
    }

    @Test fun updateKeepsGroupsSettingsSelectionAndUndoRedo() = runBlocking {
        val fresh = old.copy(id = 0, groupId = "", alias = "", room = "New room")
        val diff = diffImportedCourses(listOf(old), listOf(fresh, fresh.copy(day = 3)))
        repo.updateImportedCourses(1, diff.merged)
        val updated = repo.getCourses(1)
        assertEquals(2, updated.size)
        assertEquals(setOf("math"), updated.map { it.groupId }.toSet())
        assertEquals(setOf("My math"), updated.map { it.alias }.toSet())
        assertEquals(42L, updated.single { it.day == 1 }.id)
        assertEquals(table, repo.getTable(1))
        assertEquals(other, repo.getDefaultTable())
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(listOf(old), repo.getCourses(1))
        assertEquals(other, repo.getDefaultTable())
        assertTrue(repo.redoLastUndo())
        assertEquals(updated.toSet(), repo.getCourses(1).toSet())
    }

    @Test fun foreignCourseIdCannotBeMovedIntoTheUpdatedTable() = runBlocking {
        val foreign = old.copy(id = 99, tableId = 2)
        room.db.courseDao().insert(foreign)
        try {
            repo.updateImportedCourses(1, listOf(foreign))
            fail("Foreign IDs must be rejected before any write")
        } catch (_: IllegalArgumentException) { }
        assertEquals(listOf(old), repo.getCourses(1))
        assertEquals(listOf(foreign), repo.getCourses(2))
        assertFalse(repo.canUndo)
    }

    @Test fun automaticPreImportBackupDoesNotInheritJwUpdateQualification() = runBlocking {
        val timeJson = TimeTableUtils.buildTimeJsonFromRows(listOf(
            TimeTableUtils.TimeSlotRow(1, "08:00", "08:45"),
        ))
        val jwTable = table.copy(
            id = 3,
            timeJson = timeJson,
            jwSchoolSourceJson = "verified school source",
            jwSchoolSourceVerified = true,
        )
        room.db.timeTableDao().insert(jwTable)
        room.db.courseDao().insert(old.copy(id = 0, tableId = jwTable.id))

        repo.appendImportedCourses(
            tableId = jwTable.id,
            incoming = listOf(old.copy(id = 0, tableId = jwTable.id, day = 2, courseName = "Imported")),
            incomingTimeJson = timeJson,
            incomingNodes = 1,
            backupOriginal = true,
            appendConflicts = false,
            authoritativeGroups = true,
            backupName = "Before import",
        )

        val backup = repo.getAllTables().single { it.name.startsWith("Before import") }
        assertEquals("", backup.jwSchoolSourceJson)
        assertFalse(backup.jwSchoolSourceVerified)
        assertTrue(repo.getTable(jwTable.id)!!.jwSchoolSourceVerified)
        assertEquals("verified school source", repo.getTable(jwTable.id)!!.jwSchoolSourceJson)
    }

    @Test
    fun addedLateClassExtendsEffectiveSlotsAndUndoRestoresThem() = runBlocking {
        val original = TimeTableUtils.buildTimeJsonFromRows(
            listOf(TimeTableUtils.TimeSlotRow(1, "08:00", "08:45"), TimeTableUtils.TimeSlotRow(2, "09:00", "09:45")),
        )
        val period = PeriodTableEntity(id = 7, name = "Shared", timeJson = original, nodesPerDay = 2)
        room.db.periodTableDao().insert(period)
        val bound = table.copy(id = 4, periodTableId = 7, timeJson = original, nodesPerDay = 2)
        room.db.timeTableDao().insert(bound)
        repo.updateImportedCourses(4, listOf(old.copy(id = 0, tableId = 4, groupId = "", startNode = 3, step = 1)))

        val effective = repo.getTable(4)!!.hydratedWith(repo.effectivePeriodTable(4))
        assertEquals(3, effective.nodesPerDay)
        val rows = TimeTableUtils.parseTimeSlotRows(effective.timeJson)
        assertEquals("08:00", rows.single { it.node == 1 }.start)
        assertTrue(rows.single { it.node == 3 }.let { it.start.isNotBlank() && it.end.isNotBlank() })
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(period, repo.effectivePeriodTable(4))
        assertEquals(bound, repo.getTable(4))
        assertTrue(repo.getCourses(4).isEmpty())
    }

    private val slots = TimeTableUtils.buildTimeJsonFromRows(listOf(
        TimeTableUtils.TimeSlotRow(1, "08:00", "08:45"), TimeTableUtils.TimeSlotRow(2, "09:00", "09:45"),
    ))
    private val imported = TimeTableEntity(
        name = "Imported", startDate = "2027-03-01", maxWeek = 18, nodesPerDay = 2, timeJson = slots, createdAt = 0,
    )

    private suspend fun replace(
        courses: List<CourseEntity>, period: PeriodTableEntity? = null, bind: Long? = null, backup: String? = null,
        table: TimeTableEntity = imported.copy(periodTableId = bind),
    ) = repo.replaceTableWithImport(1, table, courses, period, bind, keepGroups = false, backupName = backup)

    @Test fun replacingImportSwapsContentsButKeepsIdentityAndUndoRestoresIt() = runBlocking {
        val mine = table.copy(color = "#FF123456", reminderEnabled = true, jwSchoolSourceJson = "school", jwSchoolSourceVerified = true)
        room.db.timeTableDao().update(mine)
        replace(
            listOf(old.copy(id = 0, tableId = 0, groupId = "", day = 4), old.copy(id = 0, tableId = 0, groupId = "", courseName = "Art")),
            period = PeriodTableEntity(name = "Imported", timeJson = slots, nodesPerDay = 2),
            backup = "Before import",
        )

        val after = repo.getTable(1)!!
        assertEquals("Imported", after.name)
        assertEquals("2027-03-01", after.startDate)
        assertEquals(18, after.maxWeek)
        assertEquals("#FF123456", after.color)
        assertTrue(after.reminderEnabled)
        assertFalse("覆盖后的课程不再来自学校", after.jwSchoolSourceVerified)
        assertEquals(slots, repo.effectivePeriodTable(1)!!.timeJson)
        assertEquals(1L, repo.getDefaultTable()!!.id)
        val courses = repo.getCourses(1)
        assertEquals(setOf("Math", "Art"), courses.map { it.courseName }.toSet())
        assertEquals("同名课程沿用原来的组和颜色", "math", courses.single { it.courseName == "Math" }.groupId)

        val backup = repo.getAllTables().single { it.name.startsWith("Before import") }
        assertEquals(listOf("Math"), repo.getCourses(backup.id).map { it.courseName })
        assertEquals("2026-09-07", backup.startDate)

        assertTrue(repo.restoreLastSnapshot())
        assertEquals(mine, repo.getTable(1))
        assertEquals(listOf(old), repo.getCourses(1))
        assertEquals(other, repo.getDefaultTable())
        assertEquals(2, repo.getAllTables().size)
    }

    @Test fun replacingImportRebindsWithoutEditingTheSharedSchedule() = runBlocking {
        val shared = PeriodTableEntity(id = 7, name = "Shared", timeJson = slots, nodesPerDay = 2)
        room.db.periodTableDao().insert(shared)
        room.db.timeTableDao().update(table.copy(periodTableId = 7))
        replace(listOf(old.copy(id = 0)), bind = 7, table = imported.copy(name = "Local", periodTableId = 7))
        assertEquals("名称没变时不加后缀", "Local", repo.getTable(1)!!.name)
        assertEquals(listOf(shared), room.db.periodTableDao().getAll())

        replace(listOf(old.copy(id = 0)), period = shared.copy(id = 0, name = "Imported"))
        assertEquals(shared, room.db.periodTableDao().getById(7))
        assertFalse(repo.getTable(1)!!.periodTableId == 7L)
        assertEquals("没有选备份就不留副本", 2, repo.getAllTables().size)
    }

    @Test fun rejectedReplacementLeavesTheTimetableUntouched() = runBlocking {
        for (courses in listOf(emptyList(), listOf(old.copy(id = 0, startNode = 9, step = 1)))) {
            try {
                replace(courses, backup = "Before import")
                fail("An import without courses or class times must be rejected")
            } catch (_: IllegalArgumentException) { }
        }
        assertEquals(table, repo.getTable(1))
        assertEquals(listOf(old), repo.getCourses(1))
        assertEquals(2, repo.getAllTables().size)
        assertFalse(repo.canUndo)
    }
}
