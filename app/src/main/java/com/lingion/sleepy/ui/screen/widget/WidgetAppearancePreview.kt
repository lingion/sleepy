package com.lingion.sleepy.ui.screen.widget

import android.content.Context
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.WeekDisplayResolver
import com.lingion.sleepy.util.WeekDisplayStatus
import com.lingion.sleepy.widget.DayData
import com.lingion.sleepy.widget.TodayWidgetAppearanceStore
import com.lingion.sleepy.widget.TodayWidgetReceiver
import com.lingion.sleepy.widget.TwoDayData
import com.lingion.sleepy.widget.TwoDayWidgetReceiver
import com.lingion.sleepy.widget.WidgetData
import com.lingion.sleepy.widget.WidgetWeekDataLoader
import java.time.LocalDate

/** Edit-page-only preview data. Samples never enter the user's schedule. */
internal object WidgetAppearancePreview {
    internal fun sampleCourses(context: Context, today: LocalDate): List<CourseEntity> = listOf(
        CourseEntity(
            id = -1L, groupId = "preview-1", tableId = -1L,
            courseName = context.getString(com.lingion.sleepy.R.string.widget_preview_sample_math),
            room = context.getString(com.lingion.sleepy.R.string.widget_preview_sample_math_room), day = today.dayOfWeek.value,
            startNode = 1, step = 2, startWeek = 1, endWeek = 16, color = "#FF6750A4"
        ),
        CourseEntity(
            id = -2L, groupId = "preview-2", tableId = -1L,
            courseName = context.getString(com.lingion.sleepy.R.string.widget_preview_sample_english),
            room = context.getString(com.lingion.sleepy.R.string.widget_preview_sample_english_room), day = today.dayOfWeek.value,
            startNode = 3, step = 2, startWeek = 1, endWeek = 16, color = "#FF3D8BCD"
        )
    )

    internal fun todaySample(context: Context, today: LocalDate, appearance: com.lingion.sleepy.widget.TodayWidgetAppearance) = WidgetData(
        date = today, courses = sampleCourses(context, today), timeJson = TimeTableUtils.DEFAULT_TIME_JSON,
        hasTable = true, themeKey = ThemePresets.KEY_DEFAULT, appearance = appearance
    )

    suspend fun loadToday(context: Context, widgetId: Int): WidgetData {
        val today = LocalDate.now(AppClock)
        val appearance = TodayWidgetAppearanceStore.read(context, widgetId)
        val source = WidgetWeekDataLoader.resolve(widgetId, nearestBusyDayEnabled = true) ?: return todaySample(context, today, appearance)
        val date = if (source.coursesOn(today).isNotEmpty()) today
            else source.display.targetDate.takeIf { source.coursesOn(it).isNotEmpty() } ?: today
        val data = TodayWidgetReceiver.loadDataForDate(context, widgetId, date, today)
        return if (data.courses.isNotEmpty()) data else todaySample(context, today, appearance).copy(
            isDark = data.isDark, themeKey = data.themeKey
        )
    }

    suspend fun loadTwoDay(context: Context, widgetId: Int): TwoDayData {
        val today = LocalDate.now(AppClock)
        val appearance = TodayWidgetAppearanceStore.read(context, widgetId)
        val data = TwoDayWidgetReceiver.loadDataSync(context, widgetId)
        if (data.days.any { it.courses.isNotEmpty() }) return data
        val source = WidgetWeekDataLoader.resolve(widgetId, nearestBusyDayEnabled = true)
        if (source != null && source.display.status == WeekDisplayStatus.NEAREST_BUSY_DAY) {
            val target = source.display.targetDate
            val dates = WeekDisplayResolver.findNearestBusyDays(
                startDate = source.table.startDate, actualWeek = source.display.actualWeek,
                maxWeek = source.table.maxWeek, today = today, courses = source.courses,
                count = 2, transfers = source.transfers
            ).let { nearest -> if (nearest.size >= 2) nearest.take(2) else listOf(target, target.plusDays(1)) }
            if (source.coursesOn(target).isNotEmpty()) return data.copy(days = dates.map { date ->
                DayData(date, date.dayOfWeek.value, source.coursesOn(date), source.tableFor(date).timeJson)
            }, hasTable = true, semesterStatus = com.lingion.sleepy.util.DateUtils.SemesterStatus.IN_RANGE)
        }
        val courses = sampleCourses(context, today)
        return TwoDayData(days = listOf(
            DayData(today, today.dayOfWeek.value, courses, TimeTableUtils.DEFAULT_TIME_JSON),
            DayData(today.plusDays(1), today.plusDays(1).dayOfWeek.value, emptyList(), TimeTableUtils.DEFAULT_TIME_JSON)
        ), hasTable = true, themeKey = data.themeKey, appearance = appearance)
    }
}
