package com.lingion.sleepy.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.widget.WeekGridWideMode
import com.lingion.sleepy.widget.WeekGridWideRenderer
import com.lingion.sleepy.widget.WeekGridWideSettings
import com.lingion.sleepy.widget.WeekGridWideWidgetProvider
import com.lingion.sleepy.widget.WidgetWeekSource
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NearestBusyDayControlsTest {
    /** 周六没课时，宽版周网格从下周一开始画，并画出那天的课。 */
    @Test
    fun weekGridWide_startsAtTheNearestBusyDay() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val saturday = LocalDateTime.of(2026, 9, 12, 10, 0)
        val monday = LocalDate.of(2026, 9, 14)
        val table = TimeTableEntity(
            id = 1L, name = "测试表", startDate = "2026-09-07", maxWeek = 16, timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
        )
        val courses = listOf(CourseEntity(
            id = 1, tableId = 1L, groupId = "g", courseName = "课", day = 1, startNode = 1, step = 2,
            startWeek = 1, endWeek = 16, color = "",
        ))
        val display = WeekDisplayResolver.resolve(table.startDate, 16, saturday, courses, table.timeJson, enabled = true)
        val data = WeekGridWideWidgetProvider.dataForSource(
            context = context,
            source = WidgetWeekSource(table = table, courses = courses, display = display),
            mode = WeekGridWideMode.HORIZONTAL,
            now = saturday,
            dark = false,
            theme = "default",
        )
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, data.weekDisplayStatus)
        assertEquals(monday, data.nearestBusyTargetDate)
        val layout = WeekGridWideRenderer.layout(
            context = context,
            data = data,
            settings = WeekGridWideSettings(mode = WeekGridWideMode.HORIZONTAL),
            now = saturday,
            widthPx = 960,
            heightPx = 420,
        )
        assertEquals(monday, layout.dates.first())
        assertTrue(layout.cards.any { it.date == monday })
    }
}
