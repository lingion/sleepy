package com.lingion.sleepy.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.WeekDisplayResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-mdpi", application = SleepyApp::class)
class WeekGridWideRenderTest {
    private val monday = LocalDate.of(2026, 9, 28)
    private val early = monday.atTime(7, 0)
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun bindApplication() {
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, context)
    }

    private fun course(id: Long, node: Int, step: Int, name: String = "高等数学", room: String = "A201") = CourseEntity(
        id = id, groupId = "g$id", tableId = 1, courseName = name, day = 1, startNode = node,
        step = step, startWeek = 1, endWeek = 16, room = room, color = "#FF6750A4",
    )

    private fun week(vararg mondayCourses: CourseEntity, timeJson: String = TimeTableUtils.DEFAULT_TIME_JSON) = WeekData(
        days = (0L..6L).map { DayData(monday.plusDays(it), it.toInt() + 1,
            if (it == 0L) mondayCourses.toList() else emptyList(), timeJson) },
        hasTable = true,
    )

    private fun layout(data: WeekData, settings: WeekGridWideSettings = WeekGridWideSettings(), now: LocalDateTime = early, height: Int = 160) =
        WeekGridWideRenderer.layout(context, data, settings, now, 300, height)

    @Test fun verticalShowsWholeRowsAndTallerWidgetsShowMore() {
        val single = layout(week(*(1..4).map { course(it.toLong(), it, 1) }.toTypedArray()))
        assertEquals(7, single.dates.size)
        assertEquals(PeriodWindow(0, 4), single.window)
        assertEquals("没有星期标题行", 6f, single.body.top, .01f)
        assertEquals("四门单节课是四张卡", listOf(1L, 2L, 3L, 4L), single.cards.map { it.course.id })
        assertTrue(single.cards.all { it.bounds.top >= single.body.top && it.bounds.bottom <= single.body.bottom })
        assertTrue(layout(week(), height = 240).window.count > 4)
    }

    @Test fun nameAndRoomAreDrawnInTheTightestCards() {
        val a = course(1, 1, 1, "Mathematics", "A201")
        val b = course(2, 1, 1, "Physics", "B202")
        val long = course(1, 1, 4)
        listOf(
            Triple("长课只剩最后一节", listOf(long), monday.atTime(10, 45)),
            Triple("两门冲突课并排", listOf(a, b), early),
        ).forEach { (name, courses, now) ->
            fun render(rows: List<CourseEntity>) =
                WeekGridWideRenderer.renderBitmap(context, week(*rows.toTypedArray()), WeekGridWideSettings(), now, 300, 160)
            val drawn = render(courses)
            val blank = render(courses.map { it.copy(courseName = "", room = "") })
            val cards = layout(week(*courses.toTypedArray()), now = now).cards
            assertEquals(name, courses.size, cards.size)
            for (card in cards) {
                assertTrue("$name 只占一行", card.bounds.height() < 40f)
                assertTrue(name, card.title.baseline > card.bounds.top && card.room.baseline > card.title.baseline &&
                    card.room.baseline <= card.bounds.bottom)
                for (text in listOf(card.title, card.room)) {
                    assertTrue("$name: ${text.text}", text.text.any(Char::isLetterOrDigit))
                    assertTrue("$name 必须真正画出文字", differs(drawn, blank, text.bounds))
                }
            }
        }
    }

    @Test fun horizontalKeepsDateOrderAndPutsLabelsOnTheChosenSide() {
        val dates = WeekGridWideWindowCore.visibleDates(monday.plusDays(6), WeekGridWideMode.HORIZONTAL)
        val data = WeekData(dates.map { DayData(it, it.dayOfWeek.value, listOf(course(it.toEpochDay(), 1, 4)),
            TimeTableUtils.DEFAULT_TIME_JSON) }, hasTable = true)
        for (side in WeekGridWideLabelSide.entries) {
            val layout = layout(data, WeekGridWideSettings(WeekGridWideMode.HORIZONTAL, side), dates.first().atTime(9, 0))
            assertEquals(dates, layout.dates)
            assertEquals(3, layout.cards.size)
            assertTrue("时间轴横向", layout.cards.first().bounds.run { width() > height() })
            assertTrue("$side", if (side == WeekGridWideLabelSide.LEFT) layout.body.left > 6f else layout.body.right < 294f)
        }
    }

    @Test fun customTimesOccupyTheirFractionOfAPeriodInBothModes() {
        val custom = course(1, 1, 1).copy(ownTime = true, isIrregularTime = true, startTime = "08:20", endTime = "08:30")
        for (mode in WeekGridWideMode.entries) {
            val layout = layout(week(custom), WeekGridWideSettings(mode))
            val card = layout.cards.single().bounds
            val vertical = mode == WeekGridWideMode.VERTICAL
            val start = if (vertical) card.top - layout.body.top else card.left - layout.body.left
            assertEquals("$mode", layout.periodExtent * 20f / 45f + 1f, start, .1f)
            assertEquals("$mode", layout.periodExtent * 10f / 45f - 2f, if (vertical) card.height() else card.width(), .1f)
        }
    }

    @Test fun unreadableTimesKeepTheirRowsAndStopTheRefreshChain() {
        val json = """[{"node":1,"start":"08:00","end":"08:45"},{"node":3,"start":"bad","end":"09:40"},{"node":5,"start":"10:00","end":""},{"node":7,"start":"11:00","end":"11:45"},{"node":9,"start":"12:00","end":"12:45"}]"""
        val periods = WeekGridWideRenderer.periods(json)
        assertEquals(listOf(WidePeriod(1, 480, 525), WidePeriod(3, null, 580), WidePeriod(5, 600, null)), periods.take(3))
        assertEquals(monday.atTime(8, 45), WidgetBoundaryScheduler.nextWidePeriodBoundary(periods, monday.atTime(8, 0), 4))
        assertNull(WidgetBoundaryScheduler.nextWidePeriodBoundary(periods, monday.atTime(9, 40), 4))
        val layout = layout(week(timeJson = json))
        assertEquals(5, layout.periods.size)
        assertEquals(4, layout.window.count)
    }

    @Test fun eachDatePicksItsOwnCoursesAcrossSemesterBoundaries() {
        val table = TimeTableEntity(id = 1, name = "T", startDate = "2026-09-28", maxWeek = 1)
        val rows = listOf(course(1, 1, 1), course(2, 1, 1).copy(fixedDate = "2026-09-28"), course(3, 1, 1).copy(fixedDate = "2026-10-12"))
        fun ids(today: LocalDate, date: LocalDate): List<Long> {
            val display = WeekDisplayResolver.resolve(table.startDate, table.maxWeek, today.atTime(8, 0), rows, table.timeJson, false)
            return WeekGridWideWidgetProvider.coursesForDate(WidgetWeekSource(table, rows, display), date).map { it.id }.sorted()
        }
        assertEquals("开学前仍显示每周课", listOf(1L), ids(monday.minusWeeks(1), monday.minusWeeks(1)))
        assertEquals(listOf(1L, 2L), ids(monday.plusWeeks(1), monday))
        assertEquals("学期后只剩固定日期课", listOf(3L), ids(monday.plusWeeks(2), monday.plusWeeks(2)))
    }

    private fun differs(a: Bitmap, b: Bitmap, bounds: RectF): Boolean =
        (bounds.top.toInt().coerceAtLeast(0) until bounds.bottom.toInt().coerceAtMost(a.height)).any { y ->
            (bounds.left.toInt().coerceAtLeast(0) until bounds.right.toInt().coerceAtMost(a.width)).any { x ->
                a.getPixel(x, y) != b.getPixel(x, y)
            }
        }
}
