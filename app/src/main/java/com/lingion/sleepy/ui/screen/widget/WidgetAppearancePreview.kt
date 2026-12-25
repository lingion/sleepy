package com.lingion.sleepy.ui.screen.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import com.lingion.sleepy.widget.RemoteViewsWidgetHelper
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.util.AppClock
import com.lingion.sleepy.util.TimeTableUtils
import com.lingion.sleepy.util.WeekDisplayResolver
import com.lingion.sleepy.util.WeekDisplayStatus
import com.lingion.sleepy.widget.DayData
import com.lingion.sleepy.widget.TodayWidgetAppearance
import com.lingion.sleepy.widget.TodayWidgetAppearanceStore
import com.lingion.sleepy.widget.TodayWidgetReceiver
import com.lingion.sleepy.widget.TwoDayData
import com.lingion.sleepy.widget.TwoDayWidgetReceiver
import com.lingion.sleepy.widget.WidgetData
import com.lingion.sleepy.widget.WeekData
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
        hasTable = true, isDark = isDark(context), themeKey = AppPrefs.getThemeKey(context), appearance = appearance
    )

    /** 与各小组件装载器同口径的明暗判定。 */
    private fun isDark(context: Context): Boolean {
        val night = context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return AppPrefs.isDarkMode(context, night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
    }

    /** 桌面上该实例的真实尺寸(dp); 启动器还没给尺寸时返回 null。 */
    private fun instanceSizeDp(context: Context, widgetId: Int): Pair<Int, Int>? {
        val options = runCatching { AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId) }.getOrNull()
            ?: return null
        if (options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) <= 0 ||
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) <= 0
        ) return null
        return RemoteViewsWidgetHelper.computeSizeDp(options)
    }

    /** 预览渲染尺寸: 优先真实实例尺寸, 否则用调用方给的默认档。 */
    internal fun previewSizeDp(context: Context, widgetId: Int, fallbackW: Int, fallbackH: Int): Pair<Float, Float> {
        val (w, h) = instanceSizeDp(context, widgetId) ?: (fallbackW to fallbackH)
        return w.toFloat() to h.toFloat()
    }

    /**
     * Week-family (WeekGrid/WeekList/WeekView, including the wide grid) edit-preview
     * fallback. loadOtherBitmap renders the real week/list/view data directly with no
     * sample injection, so a user with no courses anywhere in the previewed week sees a
     * genuinely empty widget preview (same gap already fixed for Today/TwoDay above).
     * Mirrors loadToday/loadTwoDay: keep real data if any day has courses, otherwise
     * inject the six-language sample courses into today's slot.
     */
    internal fun WeekData.withSampleFallback(context: Context, today: LocalDate): WeekData {
        if (hasTable && days.isNotEmpty() && days.any { it.courses.isNotEmpty() }) return this
        val courses = sampleCourses(context, today)
        val baseDays = days.ifEmpty {
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            (0L until 7).map { offset ->
                val date = monday.plusDays(offset)
                DayData(date, date.dayOfWeek.value, emptyList(), TimeTableUtils.DEFAULT_TIME_JSON)
            }
        }
        val patchedDays = baseDays.map { d -> if (d.date == today) d.copy(courses = courses) else d }
        return copy(days = patchedDays, hasTable = true)
    }

    suspend fun loadOtherBitmap(
        context: Context, widgetId: Int, receiverName: String, appearance: TodayWidgetAppearance
    ): android.graphics.Bitmap {
        val density = context.resources.displayMetrics.density
        if (receiverName.startsWith("WeekGridVertical") || receiverName.startsWith("WeekGridHorizontal")) {
            val settings = com.lingion.sleepy.widget.WeekGridWideSettingsStore.read(context, widgetId)
            val now = java.time.LocalDateTime.now(AppClock)
            val data = com.lingion.sleepy.widget.WeekGridWideWidgetProvider.loadData(context, widgetId, settings, now)
                .copy(appearance = appearance)
                .withSampleFallback(context, now.toLocalDate())
            return com.lingion.sleepy.widget.WeekGridWideRenderer.renderBitmap(
                context, data, settings, now, (280f * density).toInt(), (160f * density).toInt())
        }
        val data = (if (receiverName.startsWith("WeekList")) {
            com.lingion.sleepy.widget.WeekListWidgetReceiver.loadDataSync(context, widgetId)
        } else if (receiverName.startsWith("WeekView")) {
            com.lingion.sleepy.widget.WeekViewWidgetReceiver.loadDataSync(context, widgetId)
        } else {
            com.lingion.sleepy.widget.WeekGridWidgetProvider.loadWeekData(context, widgetId)
        }).copy(appearance = appearance)
            .withSampleFallback(context, LocalDate.now(AppClock))
        val small = receiverName.startsWith("WeekListSmall") || receiverName.startsWith("WeekViewSmall")
        val variant = if (small) com.lingion.sleepy.widget.WidgetVariant.SMALL else com.lingion.sleepy.widget.WidgetVariant.REGULAR
        val (width, height) = previewSizeDp(context, widgetId, if (small) 140 else 280, 160)
        if (receiverName.startsWith("WeekList")) {
            return com.lingion.sleepy.widget.WidgetBitmapRenderers.renderWeekList(context, data, width, height, variant)
        }
        if (receiverName.startsWith("WeekView")) {
            return com.lingion.sleepy.widget.WidgetBitmapRenderers.renderWeekView(context, data, width, height, variant)
        }
        if (receiverName.startsWith("WeekGridSmall")) {
            val (w, h) = previewSizeDp(context, widgetId, 140, 160)
            // 与 WeekGridWidgetProvider 同一分档: 小尺寸实例拉宽后画完整周网格
            if (w < 150f) {
                val today = com.lingion.sleepy.widget.WidgetBitmapRenderers.weekGridMinimumTodayData(data, LocalDate.now(AppClock))
                return com.lingion.sleepy.widget.WidgetBitmapRenderers.renderToday(
                    context, today.copy(appearance = appearance), w, h, showBackToToday = false)
            }
        }
        val (gridW, gridH) = previewSizeDp(context, widgetId, 280, 250)
        return com.lingion.sleepy.widget.WeekGridWidgetProvider.renderBitmap(
            context, data, (gridW * density).toInt(), (gridH * density).toInt())
    }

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
        ), hasTable = true, isDark = data.isDark, themeKey = data.themeKey, appearance = appearance)
    }
}
