package com.lingion.sleepy.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.entity.TimeTableEntity
import com.lingion.sleepy.widget.WeekGridWideMode
import com.lingion.sleepy.widget.WeekGridWideWidgetProvider
import com.lingion.sleepy.widget.WidgetWeekSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NearestBusyDayControlsTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun course(day: Int, startNode: Int = 1, step: Int = 2) = CourseEntity(
        id = day.toLong(),
        tableId = 1L,
        groupId = "group-$day",
        courseName = "课程$day",
        day = day,
        startNode = startNode,
        step = step,
        startWeek = 1,
        endWeek = 16,
        type = 0,
        color = "#FF6750A4",
    )

    @Test
    fun triggerAfterClassesJumpsOnceTodayClassesEnd_emptyDayStaysOnToday() {
        val startDate = "2026-09-07" // Monday
        val mondayEvening = LocalDateTime.of(2026, 9, 7, 20, 0)
        val courses = listOf(course(day = 1, startNode = 1, step = 2), course(day = 3, startNode = 1, step = 2))

        val afterClasses = WeekDisplayResolver.resolve(
            startDate = startDate,
            maxWeek = 16,
            now = mondayEvening,
            courses = courses,
            timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
            enabled = true,
            trigger = NearestBusyDayTrigger.AFTER_CLASSES,
        )
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, afterClasses.status)
        assertEquals(LocalDate.of(2026, 9, 9), afterClasses.targetDate)

        val emptyDayOnly = WeekDisplayResolver.resolve(
            startDate = startDate,
            maxWeek = 16,
            now = mondayEvening,
            courses = courses,
            timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
            enabled = true,
            trigger = NearestBusyDayTrigger.EMPTY_DAY,
        )
        assertEquals(WeekDisplayStatus.NORMAL, emptyDayOnly.status)
        assertEquals(LocalDate.of(2026, 9, 7), emptyDayOnly.targetDate)
    }

    @Test
    fun triggerEmptyDayJumpsWhenTodayHasZeroClasses() {
        val startDate = "2026-09-07" // Monday
        val tuesdayMorning = LocalDateTime.of(2026, 9, 8, 9, 0)
        val courses = listOf(course(day = 1), course(day = 4))

        val result = WeekDisplayResolver.resolve(
            startDate = startDate,
            maxWeek = 16,
            now = tuesdayMorning,
            courses = courses,
            timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
            enabled = true,
            trigger = NearestBusyDayTrigger.EMPTY_DAY,
        )
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, result.status)
        assertEquals(LocalDate.of(2026, 9, 10), result.targetDate)
    }

    @Test
    fun prefsMasterSwitchGatesAllGranularScopesAndDefaultsTrue() {
        assertFalse(AppPrefs.isNearestBusyDay(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForSchedule(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForToday(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForWidgetToday(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForWidgetTwoDay(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForWidgetWeekGrid(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForWidgetWeekList(context))
        assertEquals(NearestBusyDayTrigger.AFTER_CLASSES, AppPrefs.getNearestBusyDayTrigger(context))

        AppPrefs.setNearestBusyDay(context, true)
        assertTrue(AppPrefs.isNearestBusyDayEnabledForSchedule(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForToday(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForWidgetToday(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForWidgetTwoDay(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForWidgetWeekGrid(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForWidgetWeekList(context))

        AppPrefs.setNearestBusyDayToday(context, false)
        AppPrefs.setNearestBusyDayWidgetWeekGrid(context, false)
        AppPrefs.setNearestBusyDayTrigger(context, AppPrefs.NEAREST_BUSY_DAY_TRIGGER_EMPTY_DAY)

        assertFalse(AppPrefs.isNearestBusyDayEnabledForToday(context))
        assertFalse(AppPrefs.isNearestBusyDayEnabledForWidgetWeekGrid(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForSchedule(context))
        assertTrue(AppPrefs.isNearestBusyDayEnabledForWidgetToday(context))
        assertEquals(NearestBusyDayTrigger.EMPTY_DAY, AppPrefs.getNearestBusyDayTrigger(context))
    }

    @Test
    fun weekGridWideAnchorsOnNearestBusyDayWhenResolved() = runBlocking {
        val startDate = "2026-09-07"
        val saturday = LocalDateTime.of(2026, 9, 12, 10, 0)
        val table = TimeTableEntity(
            id = 1L,
            name = "测试表",
            startDate = startDate,
            maxWeek = 16,
            timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
        )
        val courses = listOf(course(day = 1))
        val display = WeekDisplayResolver.resolve(
            startDate = startDate,
            maxWeek = 16,
            now = saturday,
            courses = courses,
            timeJson = table.timeJson,
            enabled = true,
        )
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, display.status)
        assertEquals(LocalDate.of(2026, 9, 14), display.targetDate)

        val source = WidgetWeekSource(table = table, courses = courses, display = display)
        val wideData = WeekGridWideWidgetProvider.dataForSource(
            context = context,
            source = source,
            mode = WeekGridWideMode.HORIZONTAL,
            now = saturday,
            dark = false,
            theme = "default",
        )
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, wideData.weekDisplayStatus)
        assertEquals(LocalDate.of(2026, 9, 14), wideData.nearestBusyTargetDate)
        assertTrue(wideData.days.any { it.date == LocalDate.of(2026, 9, 14) && it.courses.isNotEmpty() })

        val layout = com.lingion.sleepy.widget.WeekGridWideRenderer.layout(
            context = context,
            data = wideData,
            settings = com.lingion.sleepy.widget.WeekGridWideSettings(mode = WeekGridWideMode.HORIZONTAL),
            now = saturday,
            widthPx = 960,
            heightPx = 420,
        )
        assertEquals(LocalDate.of(2026, 9, 14), layout.dates.first())
        assertTrue(layout.cards.any { it.date == LocalDate.of(2026, 9, 14) })
    }

    @Test
    fun singleDigitHourEndTimeStillTriggersAfterClassesJump() {
        val startDate = "2026-09-07" // Monday
        val mondayAfternoon = LocalDateTime.of(2026, 9, 7, 13, 0)
        val courses = listOf(
            course(day = 1, startNode = 1, step = 2).copy(ownTime = true, startTime = "8:00", endTime = "9:50"),
            course(day = 2, startNode = 1, step = 2),
        )

        val result = WeekDisplayResolver.resolve(
            startDate = startDate,
            maxWeek = 16,
            now = mondayAfternoon,
            courses = courses,
            timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
            enabled = true,
            trigger = NearestBusyDayTrigger.AFTER_CLASSES,
        )
        assertEquals(WeekDisplayStatus.NEAREST_BUSY_DAY, result.status)
        assertEquals(LocalDate.of(2026, 9, 8), result.targetDate)
    }

    @Test
    fun viewModelObservesNearestBusyDayPrefsAndSettingsConsolidatedInOneCard() {
        val vm = com.lingion.sleepy.testutil.readProjectSource(
            "app/src/main/java/com/lingion/sleepy/ui/screen/schedule/ScheduleViewModel.kt",
        )
        assertTrue(vm.contains("observeNearestBusyDayPrefs()"))
        assertTrue(vm.contains("AppPrefs.KEY_NEAREST_BUSY_DAY"))
        assertTrue(vm.contains("fun refreshWeekDisplay()"))

        val groups = com.lingion.sleepy.testutil.readProjectSource(
            "app/src/main/java/com/lingion/sleepy/ui/screen/mine/ScheduleDisplayGroups.kt",
        )
        assertTrue(groups.contains("R.string.settings_nearest_busy_day_trigger"))
        assertFalse(
            "Nearest-busy-day trigger should live inside the same card rather than a separate SettingsFlatCard",
            groups.contains("SettingsFlatCard(\n                title = stringResource(R.string.settings_nearest_busy_day_trigger)"),
        )
    }
}
