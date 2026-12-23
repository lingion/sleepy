package com.lingion.sleepy.data.repository

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.*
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class CourseOccurrenceRepositoryTest {
    @get:Rule val room = RepositoryRule()
    private val repo get() = room.repo
    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-09-07", maxWeek = 16, createdAt = 0)
    private val course = CourseEntity(
        id = 7, tableId = 1, groupId = "math", courseName = "Math", day = 1,
        startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4",
    )
    private val monday = LocalDate.parse("2026-10-05")

    @Before
    fun setup() = runBlocking {
        AppPrefs.setHolidayTransfers(room.app, table.id, emptyList())
        room.db.timeTableDao().insert(table)
        room.db.courseDao().insert(course)
        UndoManager.clear()
    }

    /** 把 [from] 那天的一次课移到 [to];[to] 为空表示取消这一次。 */
    private suspend fun move(row: CourseEntity, from: LocalDate, to: LocalDate?, seen: List<CourseEntity>? = null) =
        repo.saveOccurrence(
            CourseOccurrences.resolve(row, from, emptyList())!!, to?.let { CourseOccurrences.atDate(row, it, table, false) },
            seen ?: repo.getCourses(1), table, emptyList(),
        )

    @Test
    fun movingOneClassAwayAndBackMergesTheSplitAndEachUndoRestoresItsStart() = runBlocking {
        val tuesday = monday.plusDays(1)
        assertTrue(move(course, monday, tuesday))
        val split = repo.getCourses(1)
        assertEquals(3, split.size)
        assertTrue(repo.getCoursesForDate(table, monday).isEmpty())
        val moved = repo.getCoursesForDate(table, tuesday).single()

        assertTrue(move(moved, tuesday, monday))
        assertEquals(listOf(course), repo.getCourses(1))
        assertTrue(repo.getCoursesForDate(table, tuesday).isEmpty())

        assertTrue(repo.restoreLastSnapshot())
        assertEquals(split, repo.getCourses(1))
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(listOf(course), repo.getCourses(1))

        // 同一次课连续移动两次,中间那天不留多余的课。
        assertTrue(move(course, monday, tuesday))
        assertTrue(move(repo.getCoursesForDate(table, tuesday).single(), tuesday, tuesday.plusDays(1)))
        assertEquals(3, repo.getCourses(1).size)
        assertEquals(listOf(0, 0, 1), (0L..2L).map { repo.getCoursesForDate(table, monday.plusDays(it)).size })
    }

    @Test
    fun cancellingTheOnlyOccurrenceRemovesTheCourseAndUndoRestoresIt() = runBlocking {
        val single = course.copy(startWeek = 5, endWeek = 5)
        room.db.courseDao().update(single)
        assertTrue(move(single, monday, null))
        assertTrue(repo.getCourses(1).isEmpty())
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(listOf(single), repo.getCourses(1))
    }

    @Test
    fun savingAnAlreadySplitCourseMergesMatchingBlocksAndPreservesOtherCourses() = runBlocking {
        val split = listOf(
            course.copy(endWeek = 4), course.copy(id = 8, startWeek = 5, endWeek = 5), course.copy(id = 9, startWeek = 6),
        )
        val other = course.copy(id = 10, groupId = "another")
        room.db.courseDao().replaceAll(table.id, split + other)
        assertTrue(repo.saveCourseDraft(split, course.groupId, repo.getCourses(1), table, table.timeJson, emptyList()))
        assertEquals(setOf(course, other), repo.getCourses(1).toSet())
    }

    @Test
    fun editingAGroupUpdatesInsertsAndDeletesAsOneUndoableStep() = runBlocking {
        val unrelated = course.copy(id = 9, groupId = "other", courseName = "Physics")
        room.db.courseDao().insertAll(listOf(course.copy(id = 8, day = 2), unrelated))
        val before = repo.getCourses(table.id)
        val renamed = course.copy(alias = "Math alias", note = "Updated note")
        val added = course.copy(id = 0, day = 3, room = "Lab")
        assertTrue(repo.saveCourseDraft(listOf(renamed, added), course.groupId, before, table, table.timeJson, emptyList()))
        val after = repo.getCourses(table.id)
        assertEquals(setOf(renamed, unrelated, added), after.map { if (it.day == 3) it.copy(id = 0) else it }.toSet())
        assertTrue(repo.restoreLastSnapshot())
        assertEquals(before, repo.getCourses(table.id))
        assertFalse(repo.canUndo)
        assertTrue(repo.redoLastUndo())
        assertEquals(after, repo.getCourses(table.id))
    }

    @Test
    fun confirmationIsRejectedWhenCoursesOrTransfersChangedMeanwhile() = runBlocking {
        val seen = repo.getCourses(1)
        val edited = course.copy(room = "new room")
        room.db.courseDao().update(edited)
        assertFalse(move(course, monday, null, seen))
        AppPrefs.setHolidayTransfers(room.app, 1, listOf(HolidayTransferEntry(monday, monday.plusDays(6), "holiday")))
        assertFalse(move(edited, monday, null))
        assertEquals(listOf(edited), repo.getCourses(1))
        assertFalse(repo.canUndo)
    }
}
