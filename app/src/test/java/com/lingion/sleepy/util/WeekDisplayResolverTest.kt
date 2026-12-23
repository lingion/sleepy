package com.lingion.sleepy.util

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.NearestBusyDayTrigger.AFTER_CLASSES
import com.lingion.sleepy.util.NearestBusyDayTrigger.EMPTY_DAY
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** 今天的课上完或今天没课时，跳到最近有课的一天。2026-09-14 是第 1 周周一。 */
class WeekDisplayResolverTest {
    private fun course(day: Int, end: String = "09:00", firstWeek: Int = 1, lastWeek: Int = 3) = CourseEntity(
        id = day.toLong(), groupId = "g$day", tableId = 1, courseName = "课$day", day = day,
        startNode = 1, step = 1, startWeek = firstWeek, endWeek = lastWeek, color = "",
        ownTime = true, startTime = "8:00", endTime = end,
    )

    private fun resolve(
        now: String,
        vararg courses: CourseEntity,
        maxWeek: Int = 3,
        enabled: Boolean = true,
        trigger: NearestBusyDayTrigger = AFTER_CLASSES,
        transfers: List<HolidayTransferEntry> = emptyList(),
    ) = WeekDisplayResolver.resolve(
        "2026-09-14", maxWeek, LocalDateTime.parse("2026-$now"), courses.toList(),
        TimeTableUtils.DEFAULT_TIME_JSON, enabled, transfers, trigger,
    )

    private fun check(name: String, context: WeekDisplayContext, date: String, week: Int, jumped: Boolean) = assertEquals(
        name,
        Triple(LocalDate.parse("2026-$date"), week, if (jumped) WeekDisplayStatus.NEAREST_BUSY_DAY else WeekDisplayStatus.NORMAL),
        Triple(context.targetDate, context.targetWeek, context.status),
    )

    @Test
    fun target_followsRemainingClassesAndTrigger() {
        val monday = course(1)
        val wednesday = course(3)
        check("还没下课", resolve("09-14T08:59", monday, wednesday), "09-14", 1, false)
        check("刚好下课", resolve("09-14T09:00", monday, wednesday), "09-16", 1, true)
        val regular = course(1).copy(ownTime = false, startTime = "", endTime = "")
        check("常规课按作息表下课", resolve("09-14T12:00", regular, wednesday), "09-16", 1, true)
        check("下课但只在空日触发", resolve("09-14T20:00", monday, wednesday, trigger = EMPTY_DAY), "09-14", 1, false)
        check("空日触发", resolve("09-15T07:00", monday, wednesday, trigger = EMPTY_DAY), "09-16", 1, true)
        check("一位数小时按数值比较", resolve("09-14T13:00", course(1, end = "9:50"), wednesday), "09-16", 1, true)
        check("结束时间无法解析时当作还没下课", resolve("09-14T23:00", course(1, end = "bad"), wednesday), "09-14", 1, false)
        check("跨周", resolve("09-19T10:00", course(1, firstWeek = 2)), "09-21", 2, true)
        check("本周不上的课不算今天有课", resolve("09-15T07:00", course(2, firstWeek = 2)), "09-22", 2, true)
        check("之后再也没课", resolve("09-20T23:00", monday, maxWeek = 1), "09-20", 1, false)
        check("学期未开始", resolve("09-01T07:00", monday), "09-01", 1, false)
        check("开关关闭", resolve("09-14T20:00", monday, wednesday, enabled = false), "09-14", 1, false)
    }

    /** 补班日落在学期结束之后，仍按真实周次显示，也仍能被找到。 */
    @Test
    fun makeupAfterSemester_keepsItsRealWeek() {
        val moves = listOf(HolidayTransferEntry(LocalDate.of(2026, 9, 18), LocalDate.of(2026, 9, 27), "s"))
        check("当天是补班日", resolve("09-27T07:00", course(5), maxWeek = 1, enabled = false, transfers = moves), "09-27", 2, false)
        check("没有补班则停在最后一周", resolve("09-27T07:00", course(5), maxWeek = 1, enabled = false), "09-27", 1, false)
        check("学期内最后一天跳到补班日", resolve("09-20T07:00", course(5), maxWeek = 1, transfers = moves), "09-27", 2, true)
    }

    /** 标签只出现在自动跳到的那一天，手动翻到同周其他天必须消失。 */
    @Test
    fun label_showsOnlyOnTheTargetDate() {
        val context = resolve("09-19T23:00", course(1, firstWeek = 2))
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, WeekDisplayResolver.statusForSelectedDate(context, context.targetDate))
        assertEquals(WeekDisplayStatus.NORMAL, WeekDisplayResolver.statusForSelectedDate(context, context.targetDate.plusDays(1)))
        assertEquals(WeekDisplayStatus.NORMAL, WeekDisplayResolver.statusForSelectedDate(context, context.today))
    }
}
