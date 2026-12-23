package com.lingion.sleepy.ui.screen.schedule

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.ui.screen.edit.OccurrenceSaveDialogs
import com.lingion.sleepy.util.HolidayTransferEntry
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.widget.notification.ReminderRescheduler
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Contract for the float drag/delete persistence path: a legal grid drop moves exactly the
 * occurrence shown on the page (the rest of the recurring course stays intact), a resize
 * rewrite lands on that occurrence's span, deletes keep the standard veto dialog, and any
 * stale snapshot or vetoed dialog must leave the database untouched.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class FloatOccurrenceHandlerTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ScheduleRepository
    private lateinit var dialogs: OccurrenceSaveDialogs
    private lateinit var app: SleepyApp
    private val asked = mutableListOf<Pair<String, String>>()
    private val table = TimeTableEntity(id = 1, name = "Table", startDate = "2026-10-05", maxWeek = 16, createdAt = 0)
    private val course = CourseEntity(id = 7, tableId = 1, groupId = "math", courseName = "Math", day = 1,
        startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4")
    private val monday = LocalDate.parse("2026-10-05")
    private val wednesday = LocalDate.parse("2026-10-07")

    @Before fun setup() = runBlocking {
        app = ApplicationProvider.getApplicationContext<SleepyApp>()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        ReminderRescheduler.resetForTest()
        AppPrefs.setHolidayTransfers(app, table.id, emptyList())
        db.timeTableDao().insert(table)
        db.courseDao().insert(course)
        UndoManager.clear()
        dialogs = OccurrenceSaveDialogs(app)
    }

    @After fun cleanup() { ReminderRescheduler.resetForTest(); db.close(); UndoManager.clear() }

    private fun handler() = FloatOccurrenceHandler(app, repo, dialogs, table)

    private fun update(row: CourseEntity) = row.also { runBlocking { db.courseDao().update(it) } }
    private fun rows() = runBlocking { repo.getCourses(table.id) }
    private fun on(date: LocalDate) = runBlocking { repo.getCoursesForDate(table, date) }

    private fun drop(row: CourseEntity, day: Int, node: Int, step: Int = 2, week: Int = 1, sourceWeek: Int = week,
        answers: List<Int?> = listOf(0), expected: FloatOccurrenceHandler.Outcome = FloatOccurrenceHandler.Outcome.SAVED,
    ) = runWithDialogAnswers(*answers.toTypedArray()) {
        assertEquals(expected, handler().move(row, week = week, day = day, node = node, step = step, sourceWeek = sourceWeek))
    }

    private fun assertAsked(title: Int, vararg parts: String) {
        assertEquals(app.getString(title), asked.first().first)
        parts.forEach { assertTrue("${asked.first().second} 应包含 $it", asked.first().second.contains(it)) }
    }

    @Test fun legalDropMovesOnlyThatOccurrenceAfterConfirming() {
        drop(course, day = 3, node = 4)
        assertAsked(R.string.occurrence_move_confirm_title, "Math", "1-2", "4-5")
        assertEquals(2, rows().size) // 去掉首周只剩 2-16 一条, 加上移走的单周
        assertTrue(on(monday).isEmpty())
        val moved = on(wednesday).single()
        assertEquals(course.copy(id = moved.id, day = 3, startNode = 4, startWeek = 1, endWeek = 1), moved)

        // 再放回同一格: 不多记一步撤回
        drop(moved, day = 3, node = 4, answers = emptyList())
        runBlocking { assertTrue(repo.restoreLastSnapshot()) }
        assertEquals(listOf(course), rows())
        assertFalse(repo.canUndo)
        assertTrue(repo.canRedo)
        // 原位松手也不能清掉重做
        drop(course, day = 1, node = 1, answers = emptyList())
        runBlocking { assertTrue(repo.redoLastUndo()) }
        assertEquals(moved, on(wednesday).single())
    }

    @Test fun droppingBackOnTheDisplayedCellChangesNothing() {
        val custom = course.copy(ownTime = true, isIrregularTime = true, startTime = "08:07", endTime = "09:43")
        val shownElsewhere = custom.copy(startTime = "10:10", endTime = "11:20") // 存的是 1-2 节, 按时间显示在 3-4 节
        val projected = shownElsewhere.normalizeNode(table.timeJson)
        assertEquals(3 to 2, projected.startNode to projected.step)
        val fixed = course.copy(fixedDate = monday.toString(), endWeek = 1)
        for ((name, stored, shown) in listOf(
            Triple("普通课", course, course),
            Triple("自定义时间", custom, custom),
            Triple("按时间换算过节次", shownElsewhere, projected),
            Triple("固定日期", fixed, fixed),
            Triple("调休搬来的课", course, course.copy(day = 7)),
        )) {
            update(stored)
            AppPrefs.setHolidayTransfers(app, table.id,
                if (shown.day == 7) listOf(HolidayTransferEntry(monday, monday.plusDays(6), "holiday")) else emptyList())
            drop(shown, day = shown.day, node = shown.startNode, answers = emptyList())
            assertEquals(name, listOf(stored), rows())
            assertFalse(name, repo.canUndo)
        }
    }

    @Test fun movingCustomTimeCourseToItsStoredButNotDisplayedNodesIsARealMove() {
        val custom = update(course.copy(ownTime = true, isIrregularTime = true, startTime = "10:10", endTime = "11:20"))
        drop(custom.normalizeNode(table.timeJson), day = 1, node = 1)
        assertAsked(R.string.occurrence_move_confirm_title, "3-4", "1-2")
        val moved = on(monday).single()
        assertEquals("08:00" to "09:40", moved.startTime to moved.endTime)
        runBlocking { assertTrue(repo.restoreLastSnapshot()) }
        assertEquals(listOf(custom), rows())
    }

    @Test fun resizeRewritesOnlyThatOccurrenceSpan() {
        drop(course, day = 1, node = 1, step = 3)
        assertAsked(R.string.occurrence_span_confirm_title, "1-2", "1-3")
        assertEquals(2, rows().size)
        assertEquals(1 to 3, on(monday).single().let { it.startNode to it.step })
    }

    /** 翻页后松手: 目标周同一格本来就有这门课的重复行, 曾被当成没有变化而静默丢掉。 */
    @Test fun crossWeekDropToTheSameCellStillAsksAndMovesThatOccurrence() {
        drop(course, day = 1, node = 1, week = 2, sourceWeek = 1, answers = listOf(0, 0))
        assertAsked(R.string.occurrence_move_confirm_title, "Math",
            app.getString(R.string.schedule_current_week, 1), app.getString(R.string.schedule_current_week, 2))
        assertTrue(on(monday).isEmpty())
        assertEquals("原有重复行加上用户确认重叠的单周", 2, on(monday.plusWeeks(1)).size)
        assertTrue(UndoManager.hasSnapshot)
    }

    @Test fun crossWeekDropToAnotherCellMovesThatOccurrence() {
        drop(course, day = 3, node = 4, week = 2, sourceWeek = 1)
        assertTrue(on(monday).isEmpty())
        val moved = on(wednesday.plusWeeks(1)).single()
        assertEquals(course.copy(id = moved.id, day = 3, startNode = 4, startWeek = 2, endWeek = 2), moved)
        assertEquals(listOf(course.copy(startWeek = 2)), rows() - moved)
    }

    @Test fun anyVetoKeepsTheScheduleUntouched() {
        val eng = course.copy(id = 8, groupId = "eng", courseName = "Eng", day = 3, startNode = 4)
        runBlocking { db.courseDao().insert(eng) }
        val canceled = FloatOccurrenceHandler.Outcome.CANCELED
        val no = listOf<Int?>(null)
        drop(course, day = 5, node = 4, answers = no, expected = canceled) // 移动
        drop(course, day = 1, node = 1, step = 3, answers = no, expected = canceled) // 改跨度
        drop(course, day = 5, node = 4, week = 2, sourceWeek = 1, answers = no, expected = canceled) // 跨周
        drop(course, day = 3, node = 4, answers = listOf(0, null), expected = canceled) // 冲突
        runWithDialogAnswers(null) { assertEquals(canceled, handler().delete(course, week = 1)) }
        assertEquals(setOf(course, eng), rows().toSet())
        assertFalse(repo.canUndo)

        drop(course, day = 3, node = 4, answers = listOf(0, 0)) // 冲突确认后两门都留下
        assertEquals(setOf("Math", "Eng"), on(wednesday).map { it.courseName }.toSet())
    }

    @Test fun deleteRemovesOnlyThatOccurrenceOrTheWholeCourseWhenItIsTheLast() {
        runWithDialogAnswers(0) { assertEquals(FloatOccurrenceHandler.Outcome.SAVED, handler().delete(course, week = 1)) }
        assertEquals(listOf(course.copy(startWeek = 2)), rows())
        runBlocking { assertTrue(repo.restoreLastSnapshot()) }
        assertEquals(listOf(course), rows())

        val single = update(course.copy(startWeek = 5, endWeek = 5))
        runWithDialogAnswers(0) { assertEquals(FloatOccurrenceHandler.Outcome.SAVED, handler().delete(single, week = 5)) }
        assertTrue(rows().isEmpty())
    }

    @Test fun unknownCourseIdAfterARefreshIsNotFound() {
        drop(course.copy(id = 999), day = 3, node = 4, answers = emptyList(), expected = FloatOccurrenceHandler.Outcome.NOT_FOUND)
        assertEquals(listOf(course), rows())
    }

    /**
     * Runs [body] on another thread; answers the dialogs the handler raises, in order, from
     * [answers] (null = veto). Fails when the handler raises more dialogs than scripted, and
     * records every raised (title, message) in [asked] for wording assertions.
     */
    private fun runWithDialogAnswers(vararg answers: Int?, body: suspend () -> Unit) {
        asked.clear()
        val started = CountDownLatch(1)
        var failure: Throwable? = null
        val running = Thread {
            started.countDown()
            try { runBlocking { body() } } catch (t: Throwable) { failure = t }
        }
        running.start()
        started.await()
        val scripted = answers.toList()
        var idx = 0
        val deadline = System.currentTimeMillis() + 5_000
        while (running.isAlive) {
            val q = dialogs.question
            if (q != null) {
                asked += q.title to q.message
                if (idx >= scripted.size) {
                    dialogs.answer(null)
                    throw AssertionError("handler raised more dialogs than scripted: ${q.title}")
                }
                dialogs.answer(scripted[idx++])
            }
            if (System.currentTimeMillis() > deadline) {
                failure?.let { throw AssertionError("handler body must not throw", it) }
                throw AssertionError("timed out after $idx/${scripted.size} scripted answers")
            }
            Thread.sleep(5)
        }
        running.join(5_000)
        failure?.let { throw AssertionError("handler body must not throw", it) }
        assertEquals("all scripted answers consumed", scripted.size, idx)
    }
}
