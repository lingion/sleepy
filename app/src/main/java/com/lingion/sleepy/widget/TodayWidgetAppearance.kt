package com.lingion.sleepy.widget

import android.content.Context

data class TodayWidgetAppearance(
    val opacity: Int = 100,
    val courseColorMarker: Boolean = false
) {
    internal val backgroundAlpha: Int get() = (255 * opacity.coerceIn(0, 100) + 50) / 100
}

internal object TodayWidgetAppearanceStore {
    private fun preferences(context: Context) =
        context.getSharedPreferences("widget_today_appearance", Context.MODE_PRIVATE)

    fun read(context: Context, id: Int): TodayWidgetAppearance {
        val prefs = preferences(context)
        return TodayWidgetAppearance(
            opacity = prefs.getInt(id.toString(), 100).coerceIn(0, 100),
            courseColorMarker = prefs.getBoolean("course_marker_$id", false)
        )
    }

    fun write(context: Context, id: Int, appearance: TodayWidgetAppearance) {
        preferences(context).edit()
            .putInt(id.toString(), appearance.opacity)
            .putBoolean("course_marker_$id", appearance.courseColorMarker)
            .apply()
    }

    fun remove(context: Context, id: Int) {
        preferences(context).edit()
            .remove(id.toString())
            .remove("course_marker_$id")
            .apply()
    }
}
