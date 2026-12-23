package com.lingion.sleepy.data

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.PeriodTableEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Test

/** issue #40:绑定独立作息表不覆盖用户原有作息,解绑能恢复。 */
class TimeTableBindingSnapshotTest {
    private val ownTimes = """[{"node":1,"start":"08:00","end":"08:45"},{"node":2,"start":"08:55","end":"09:40"}]"""
    private val sharedTimes = """[{"node":1,"start":"08:30","end":"09:15"},{"node":2,"start":"09:25","end":"10:10"},{"node":3,"start":"10:20","end":"11:05"}]"""
    private val original = TimeTableEntity(
        id = 7, name = "正式课表", startDate = "2026-02-23", maxWeek = 16, nodesPerDay = 2,
        timeJson = ownTimes, smartConfigJson = "manual", isDefault = true,
    )
    private val shared = PeriodTableEntity(id = 42, name = "春季作息", nodesPerDay = 3, timeJson = sharedTimes)

    @Test
    fun unbindRestoresTheTimesFromBeforeTheFirstBind() {
        val bound = TimeTableEntity.snapshotForBind(original, targetId = 42)
        assertEquals("绑定只记下快照,不改兼容列", original.copy(periodTableId = 42, preBindSnapshotJson = bound.preBindSnapshotJson), bound)
        val rebound = bound.copy(periodTableId = 99, timeJson = sharedTimes, nodesPerDay = 3, smartConfigJson = "changed")
        assertEquals(original, TimeTableEntity.restoredForUnbind(rebound))
        // 快照缺失时保留现有兼容列,只解除绑定。
        val withoutSnapshot = original.copy(periodTableId = 99, timeJson = "[]")
        assertEquals(withoutSnapshot.copy(periodTableId = null), TimeTableEntity.restoredForUnbind(withoutSnapshot))
    }

    @Test
    fun boundTableReadsSharedTimesWithoutLosingItsOwnFields() {
        val bound = original.copy(periodTableId = 42)
        val hydrated = bound.hydratedWith(shared)
        assertEquals(listOf(sharedTimes, 3), listOf(hydrated.timeJson, hydrated.nodesPerDay))
        assertEquals(bound, hydrated.copy(timeJson = ownTimes, nodesPerDay = 2, smartConfigJson = "manual"))
        assertEquals("未绑定或绑定已失效时原样返回", bound, bound.hydratedWith(null))
    }

    /** 换作息只改变节次对应的钟点:节次编号不改写,自定义时间课程不受影响。 */
    @Test
    fun changingPeriodTimesNeverRewritesCourses() {
        val regular = CourseEntity(
            groupId = "g", tableId = 7, courseName = "高数", day = 1, startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4",
        )
        val custom = regular.copy(courseName = "自定义课", ownTime = true, startTime = "07:00", endTime = "08:30")
        val changes = TimeTableUtils.previewPeriodTableChange(ownTimes, sharedTimes, listOf(custom, regular)).changedCourses
        assertEquals(listOf(Triple("高数", 1, 2)), changes.map { Triple(it.courseName, it.startNode, it.step) })
        for (times in listOf(ownTimes, sharedTimes)) {
            assertEquals("07:00" to "08:30", TimeTableUtils.effectiveCourseTime(true, "07:00", "08:30", 1, 2, times))
        }
    }
}
