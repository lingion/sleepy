package com.lingion.sleepy.widget

import com.lingion.sleepy.R
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.DateUtils.SemesterStatus
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.WeekDisplayResolver
import com.lingion.sleepy.util.WeekDisplayStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** 渲染前的数据整形：紧凑文案、三日窗口、最近有课日、课程副行。 */
class WidgetRenderDataTest {
    private val monday = LocalDate.of(2026, 8, 31)

    private fun course(
        name: String, alias: String = "", day: Int = 2, startWeek: Int = 1, endWeek: Int = 16,
    ) = CourseEntity(
        groupId = name, tableId = 1L, courseName = name, alias = alias, day = day,
        startNode = 1, step = 2, startWeek = startWeek, endWeek = endWeek, color = "",
    )

    private fun day(date: LocalDate, vararg courses: CourseEntity) =
        DayData(date, date.dayOfWeek.value, courses.toList(), TimeTableUtils.DEFAULT_TIME_JSON)

    private fun week(busy: Set<Int> = (1..7).toSet()) = WeekData(
        days = (0L..6L).map { monday.plusDays(it) }.map { date ->
            val dow = date.dayOfWeek.value
            if (dow in busy) day(date, course("周$dow")) else day(date)
        },
        hasTable = true,
    )

    @Test
    fun `compact texts show every course by alias or name and one line per status`() {
        val names = mapOf(
            R.string.widget_create_schedule to "建课表",
            R.string.semester_not_started to "未开学",
            R.string.semester_ended to "已结束",
            R.string.today_no_course to "今日无课",
            R.string.no_course to "无课",
        )
        val math = course("高等数学", alias = "高数")
        val english = course("大学英语")
        val today = WidgetData(monday, listOf(math, english), "", hasTable = true)
        val twoDay = TwoDayData(listOf(day(monday, math), day(monday.plusDays(1), english)), hasTable = true)

        val rows = listOf<Pair<List<String>, (Boolean) -> List<List<String>>>>(
            listOf("建课表") to { alias -> listOf(
                WidgetBitmapRenderers.todayCompactTexts(names::getValue, alias, today.copy(hasTable = false)),
                WidgetBitmapRenderers.twoDayCompactTexts(names::getValue, alias, twoDay.copy(hasTable = false)),
            ) },
            listOf("未开学") to { alias -> listOf(
                WidgetBitmapRenderers.todayCompactTexts(names::getValue, alias, today.copy(semesterStatus = SemesterStatus.BEFORE_START)),
                WidgetBitmapRenderers.twoDayCompactTexts(names::getValue, alias, twoDay.copy(semesterStatus = SemesterStatus.BEFORE_START)),
            ) },
            listOf("已结束") to { alias -> listOf(
                WidgetBitmapRenderers.todayCompactTexts(names::getValue, alias, today.copy(semesterStatus = SemesterStatus.AFTER_END)),
                WidgetBitmapRenderers.twoDayCompactTexts(names::getValue, alias, twoDay.copy(semesterStatus = SemesterStatus.AFTER_END)),
            ) },
            listOf("今日无课") to { alias -> listOf(
                WidgetBitmapRenderers.todayCompactTexts(names::getValue, alias, today.copy(courses = emptyList())),
            ) },
            listOf("无课") to { alias -> listOf(
                WidgetBitmapRenderers.twoDayCompactTexts(names::getValue, alias, twoDay.copy(days = listOf(day(monday)))),
            ) },
        )
        for ((expected, actual) in rows) for (alias in listOf(false, true)) {
            actual(alias).forEach { assertEquals("alias=$alias", expected, it) }
        }
        for ((alias, expected) in listOf(false to listOf("高等数学", "大学英语"), true to listOf("高数", "大学英语"))) {
            assertEquals(expected, WidgetBitmapRenderers.todayCompactTexts(names::getValue, alias, today))
            assertEquals(expected, WidgetBitmapRenderers.twoDayCompactTexts(names::getValue, alias, twoDay))
        }
    }

    @Test
    fun `legacy compact columns keep today and skip other empty days`() {
        assertEquals(listOf(2, 3, 4), WidgetBitmapRenderers.weekViewCompactColumns(week(), todayDow = 3, maxColumns = 3))
        assertEquals(listOf(3, 4), WidgetBitmapRenderers.weekViewCompactColumns(week(setOf(4)), todayDow = 3, maxColumns = 3))
    }

    @Test
    fun `three day window follows its anchor across the week boundary`() {
        fun offsets(today: LocalDate, todayFirst: Boolean, anchor: LocalDate = today) =
            WidgetBitmapRenderers.compactWindowDates(today, todayFirst, anchorDate = anchor)
                .map { it.toEpochDay() - anchor.toEpochDay() }
        val sunday = monday.plusDays(6)
        assertEquals("今天在首列", listOf(0L, 1L, 2L), offsets(sunday, true))
        assertEquals("今天在第二列", listOf(-1L, 0L, 1L), offsets(monday, false))
        assertEquals("锚定最近有课日", listOf(0L, 1L, 2L), offsets(monday, true, sunday))
        assertEquals("锚定最近有课日", listOf(-1L, 0L, 1L), offsets(monday, false, sunday))
    }

    @Test
    fun `window days stay in date order while regular columns sort by weekday`() {
        val sun = day(monday.minusDays(1))
        val mon = day(monday)
        val tue = day(monday.plusDays(1))
        val window = listOf(sun, mon, tue)
        val all = (1..7).toSet()
        val data = week().copy(compactWindow = window)

        assertEquals(window, WidgetBitmapRenderers.compactShownDays(data, all, todayDow = 1))
        assertEquals("用户隐藏周日", listOf(mon, tue), WidgetBitmapRenderers.compactShownDays(data, setOf(1, 2), todayDow = 1))
        assertEquals("过滤后为空时保留整个窗口", window, WidgetBitmapRenderers.compactShownDays(data, setOf(5), todayDow = 1))
        assertEquals("没有窗口时用旧的取列规则", listOf(2, 3, 4),
            WidgetBitmapRenderers.compactShownDays(week(), all, todayDow = 3).map { it.dayOfWeek })

        assertEquals(window, WidgetBitmapRenderers.visibleDaysForRender(window, all, keepDateOrder = true))
        assertEquals(listOf(mon, tue), WidgetBitmapRenderers.visibleDaysForRender(window, (1..5).toSet(), keepDateOrder = true))
        assertEquals(listOf(mon, tue, sun), WidgetBitmapRenderers.visibleDaysForRender(window, all, keepDateOrder = false))
    }

    @Test
    fun `smallest week grid shows today or the nearest busy day`() {
        val wednesday = monday.plusDays(2)
        val today = WidgetBitmapRenderers.weekGridMinimumTodayData(week(), wednesday)
        assertEquals(wednesday, today.date)
        assertEquals(listOf("周3"), today.courses.map { it.courseName })
        assertEquals(TimeTableUtils.DEFAULT_TIME_JSON, today.timeJson)
        assertTrue(today.isToday)

        val styled = WidgetBitmapRenderers.weekGridMinimumTodayData(
            week().copy(themeKey = "ocean", isDark = true, semesterStatus = SemesterStatus.AFTER_END), wednesday)
        assertEquals("主题、深色与学期状态原样带入", Triple("ocean", true, SemesterStatus.AFTER_END),
            Triple(styled.themeKey, styled.isDark, styled.semesterStatus))

        val empty = WidgetBitmapRenderers.weekGridMinimumTodayData(week(emptySet()), wednesday)
        assertTrue("今天没课不等于没有课表", empty.hasTable && empty.courses.isEmpty())
        assertFalse(WidgetBitmapRenderers.weekGridMinimumTodayData(week().copy(hasTable = false), wednesday).hasTable)

        val nearest = week(setOf(3)).copy(weekDisplayStatus = WeekDisplayStatus.NEAREST_BUSY_DAY)
        listOf(
            "窗口首日就是目标日" to nearest.copy(days = nearest.days.drop(2)),
            "整周数据按显式目标日" to nearest.copy(nearestBusyTargetDate = wednesday),
        ).forEach { (name, data) ->
            val mapped = WidgetBitmapRenderers.weekGridMinimumTodayData(data, monday)
            assertEquals(name, wednesday, mapped.date)
            assertEquals(name, listOf("周3"), mapped.courses.map { it.courseName })
            assertFalse(name, mapped.isToday)
            assertEquals(name, WeekDisplayStatus.NEAREST_BUSY_DAY, mapped.weekDisplayStatus)
        }
    }

    @Test
    fun `nearest busy days cross weeks and months in calendar order`() {
        val next = WeekDisplayResolver.resolve(
            startDate = "2026-09-14", maxWeek = 3, now = LocalDateTime.parse("2026-09-14T23:00"),
            courses = listOf(course("周三课", day = 3)), timeJson = TimeTableUtils.DEFAULT_TIME_JSON, enabled = true,
        )
        assertEquals(LocalDate.of(2026, 9, 16), next.targetDate)
        assertEquals(1, next.targetWeek)
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, next.status)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 12, 2)),
            WeekDisplayResolver.findNearestBusyDays(
                startDate = "2026-09-21", actualWeek = 1, maxWeek = 12, today = LocalDate.of(2026, 9, 25),
                courses = listOf(
                    course("十一月", day = 1, startWeek = 7, endWeek = 7),
                    course("十二月", day = 3, startWeek = 11, endWeek = 12),
                ),
                count = 2,
            ),
        )
    }

    @Test
    fun `course meta stays on one line and ellipsizes both halves`() {
        fun lines(width: Float, time: String, room: String) =
            WidgetBitmapRenderers.courseMetaLines({ it.length * 10f }, width, time, room)
        assertEquals(listOf("3-4节 · 教3-101"), lines(200f, "3-4节", "教3-101"))
        assertEquals(listOf("3-… · 教3…"), lines(100f, "3-4节", "教3-101"))
        assertEquals("极窄也只占一行", 1, lines(10f, "3-4节", "教3-101").size)
        assertEquals(listOf("3-4节"), lines(200f, "3-4节", ""))
        assertEquals(listOf("教3-101"), lines(200f, "", "教3-101"))
        assertEquals(emptyList<String>(), lines(200f, "", "  "))
    }

    @Test
    fun `midnight refresh waits until the next local day`() {
        listOf(
            LocalDateTime.of(2026, 9, 10, 23, 59, 30) to 30_000L,
            LocalDateTime.of(2026, 9, 10, 0, 0) to 86_400_000L,
            LocalDateTime.of(2026, 3, 8, 13, 45) to 36_900_000L,
        ).forEach { (now, delay) -> assertEquals("$now", delay, WidgetUpdater.nextMidnightDelayMillis(now)) }
    }
}
