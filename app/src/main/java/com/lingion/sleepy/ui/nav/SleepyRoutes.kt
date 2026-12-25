package com.lingion.sleepy.ui.nav

import kotlinx.serialization.Serializable
import androidx.navigation3.runtime.NavKey

/** Stable, typed keys for the app's single navigation stack. */
@Serializable
sealed interface SleepyRoute : NavKey {
    @Serializable data object Main : SleepyRoute
    @Serializable data object AddTable : SleepyRoute
    @Serializable data class AddCourseEntry(val tableId: Long) : SleepyRoute
    @Serializable data class AddCourse(val courseId: Long = NO_ID, val editing: Boolean = false, val tableId: Long = NO_ID, val week: Int = 0, val day: Int = 1, val node: Int = 1, val step: Int = 1) : SleepyRoute
    @Serializable data object AllTables : SleepyRoute
    @Serializable data class CreateTable(val requestId: String, val prevDefault: Long = NO_ID) : SleepyRoute
    @Serializable data class CreatePeriodTable(val requestId: String) : SleepyRoute
    @Serializable data object CourseList : SleepyRoute
    @Serializable data class EditTable(
        val tableId: Long = NO_ID,
        val pendingNew: Long = NO_ID,
        val prevDefault: Long = NO_ID,
    ) : SleepyRoute
    @Serializable data object Appearance : SleepyRoute
    @Serializable data class CustomThemeEditor(val themeId: String? = null) : SleepyRoute
    @Serializable data object PeriodHeaderSettings : SleepyRoute
    @Serializable data object GridTextSettings : SleepyRoute
    @Serializable data object ScheduleDisplay : SleepyRoute
    @Serializable data object Backup : SleepyRoute
    @Serializable data class TableHoliday(val tableId: Long) : SleepyRoute
    @Serializable data object General : SleepyRoute
    @Serializable data object Holiday : SleepyRoute
    @Serializable data object Export : SleepyRoute
    @Serializable data object TableReminder : SleepyRoute
    @Serializable data object Reminder : SleepyRoute
    @Serializable data object About : SleepyRoute
    // Older saved back stacks can still contain the former license screen.
    @Serializable data object License : SleepyRoute
    @Serializable data object WidgetManagement : SleepyRoute
    @Serializable data object WidgetSettings : SleepyRoute
    @Serializable data object WidgetGallery : SleepyRoute
    @Serializable data class WidgetEdit(val widgetId: Int) : SleepyRoute
    @Serializable data object PeriodTables : SleepyRoute
    @Serializable data class PeriodEdit(val periodId: Long, val isNew: Boolean = false) : SleepyRoute

    companion object { const val NO_ID = -1L }
}
