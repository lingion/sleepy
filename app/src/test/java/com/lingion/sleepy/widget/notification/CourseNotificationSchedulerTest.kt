package com.lingion.sleepy.widget.notification

import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.HolidayRangeOps
import com.lingion.sleepy.util.HolidayTransferEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TimeZone

/**
 * 7 天课前闹钟预排: 窗口内每门课一颗精确闹钟, 仍需要的槽位原地覆盖,
 * 不再需要的按持久化账本撤销。
 */
class CourseNotificationSchedulerTest {
    private val today: LocalDate = LocalDate.of(2026, 10, 7) // 星期三

    private fun epoch(time: LocalDateTime) = time.atZone(AppClock.zone).toInstant().toEpochMilli()
    private fun alarm(id: Int, daysAhead: Long, hour: Int, minute: Int) =
        100 + id to epoch(today.plusDays(daysAhead).atTime(hour, minute))

    private class FakeAlarmPort : BeforeClassAlarmPort {
        val armed = LinkedHashMap<Int, Long>()
        val names = LinkedHashMap<Int, Any?>()
        val cancels = mutableListOf<Int>()
        var setCount = 0
        override fun setExact(requestCode: Int, epochMs: Long, extras: Map<String, Any?>) {
            setCount++
            armed[requestCode] = epochMs
            names[requestCode] = extras["courseName"]
        }
        override fun cancel(requestCode: Int) {
            cancels += requestCode
            armed.remove(requestCode)
        }
    }

    private class FakeEnv(private val now: Long, private val today: LocalDate) : BeforeClassEnv {
        var enabled = true
        var ledger: Set<Int> = emptySet()
        override fun isBeforeClassEnabled() = enabled
        override fun beforeClassMinutes() = 10
        override fun nowEpochMs() = now
        override fun todayDate() = today
        override fun loadArmedCodes() = ledger
        override fun saveArmedCodes(codes: Set<Int>) { ledger = codes }
    }

    private class FakeDataSource(
        var table: TimeTableEntity?,
        var courses: List<CourseEntity>,
        private val holidays: Set<LocalDate> = emptySet(),
        private val courseDate: (LocalDate) -> LocalDate? = { it },
    ) : BeforeClassDataSource {
        override suspend fun resolveCurrentTable() = table
        override suspend fun coursesForDay(tableId: Long, dayOfWeek: Int) = courses.filter { it.day == dayOfWeek }
        override suspend fun allCourseIds() = courses.map { it.id }
        override fun courseDateForDate(tableId: Long?, date: LocalDate) = courseDate(date)
        override fun isPublicHoliday(tableId: Long, date: LocalDate) = date in holidays
    }

    private inner class Harness(val source: FakeDataSource, today: LocalDate = this@CourseNotificationSchedulerTest.today, now: LocalDateTime = today.atTime(9, 0)) {
        val port = FakeAlarmPort()
        val env = FakeEnv(epoch(now), today)
        private val scheduler = CourseNotificationScheduler(port, env, source)
        fun schedule() = apply { runBlocking { scheduler.scheduleNext7DaysExactAlarms() } }
    }

    private fun table(startDate: LocalDate = today.minusDays(7), id: Long = 1L) =
        TimeTableEntity(id = id, name = "t", startDate = startDate.toString(), maxWeek = 20)

    private fun course(id: Long, day: Int, ownStart: String? = null) = CourseEntity(
        id = id, groupId = "g$id", tableId = 1L, courseName = "课$id", teacher = "师", room = "101",
        day = day, startNode = 1, step = 1, startWeek = 1, endWeek = 20, type = 0, color = "#FF6750A4",
        ownTime = ownStart != null, startTime = ownStart.orEmpty(), endTime = "",
    )

    @Test
    fun `窗口内每门课只在最早的未来上课日排一颗闹钟`() {
        val friday = course(7, day = 5)
        val saturday = course(8, day = 6)
        val cases = listOf(
            Triple("开课前十分钟", FakeDataSource(table(), listOf(friday)), mapOf(alarm(7, 2, 7, 50))),
            Triple("今天已过触发点", FakeDataSource(table(), listOf(course(3, day = 3), friday)),
                mapOf(alarm(7, 2, 7, 50))),
            Triple("自定时间", FakeDataSource(table(), listOf(course(9, day = 5, ownStart = "15:30"))), mapOf(alarm(9, 2, 15, 20))),
            Triple("非法时间", FakeDataSource(table(), listOf(course(9, day = 5, ownStart = "25:99"))), emptyMap()),
            Triple("学期未开始", FakeDataSource(table(today.plusDays(30)), listOf(friday)), emptyMap()),
            Triple("法定节假日", FakeDataSource(table(), listOf(friday, saturday), setOf(today.plusDays(2))), mapOf(alarm(8, 3, 7, 50))),
            Triple("周六补周五的课", FakeDataSource(table(), listOf(friday)) { date ->
                if (date == today.plusDays(3)) today.plusDays(2) else date
            }, mapOf(alarm(7, 2, 7, 50))),
        )
        for ((name, source, expected) in cases) assertEquals(name, expected, Harness(source).schedule().port.armed)
    }

    @Test
    fun `跨周调休按来源周的单双周选课 排在目标日`() {
        val target = LocalDate.of(2026, 10, 18)
        val odd = course(91, 3).copy(type = 1)
        val transfers = listOf(HolidayTransferEntry(today, target, "test"))
        val source = FakeDataSource(table(LocalDate.of(2026, 9, 7)), listOf(odd, course(92, 3).copy(type = 2))) {
            HolidayRangeOps.HolidayTransferOps.courseDateForDate(it, transfers)
        }
        val port = Harness(source, target, target.atStartOfDay()).schedule().port
        val targetEpoch = epoch(target.atTime(7, 50))
        assertEquals(listOf<Any?>(odd.courseName), port.armed.filterValues { it == targetEpoch }.keys.map(port.names::get))
    }

    @Test
    fun `设备时区不是课表时区时闹钟仍按课表时区换算`() {
        val old = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val port = Harness(FakeDataSource(table(), listOf(course(7, day = 5)))).schedule().port
            assertEquals(mapOf(alarm(7, 2, 7, 50)), port.armed)
        } finally {
            TimeZone.setDefault(old)
        }
    }

    @Test
    fun `重复调用原地覆盖仍需要的槽位 不先撤销`() {
        val run = Harness(FakeDataSource(table(), listOf(course(7, day = 5)))).schedule()
        run.port.cancels.clear() // 首轮清理旧版本遗留
        run.port.setCount = 0
        run.schedule()
        assertEquals("先撤再排会留下丢闹钟的空窗", emptyList<Int>(), run.port.cancels)
        assertEquals(mapOf(alarm(7, 2, 7, 50)), run.port.armed)
        assertEquals(1, run.port.setCount)
        assertEquals(setOf(107), run.env.ledger)
    }

    @Test
    fun `不再需要的闹钟按账本撤销`() {
        val changes: List<Triple<String, Set<Int>, (Harness) -> Unit>> = listOf(
            Triple("换课表", setOf(108)) { it.source.table = table(id = 2); it.source.courses = listOf(course(8, day = 4)) },
            Triple("删课", setOf(107)) { it.source.courses = listOf(course(7, day = 5)) },
            Triple("关闭提醒", emptySet()) { it.env.enabled = false },
            Triple("课表消失", emptySet()) { it.source.table = null },
        )
        for ((name, remaining, change) in changes) {
            val run = Harness(FakeDataSource(table(), listOf(course(5, day = 4), course(7, day = 5)))).schedule()
            assertEquals(name, setOf(105, 107), run.port.armed.keys)
            change(run)
            run.schedule()
            assertEquals(name, remaining, run.port.armed.keys)
            assertEquals(name, remaining, run.env.ledger)
        }
    }
}
