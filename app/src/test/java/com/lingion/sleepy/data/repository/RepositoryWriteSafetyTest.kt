package com.lingion.sleepy.data.repository

import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.data.undo.UndoManager
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.TimeTableUtils.TimeSlotRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
