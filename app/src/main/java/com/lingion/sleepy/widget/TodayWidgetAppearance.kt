package com.lingion.sleepy.widget

import android.content.Context

data class TodayWidgetAppearance(
    val opacity: Int = 100,
    val courseColorMarker: Boolean = false,
    val showRemainingCourseCapsule: Boolean = true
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
            courseColorMarker = prefs.getBoolean("course_marker_$id", false),
            showRemainingCourseCapsule = prefs.getBoolean("remaining_capsule_$id", true)
        )
    }

    fun write(context: Context, id: Int, appearance: TodayWidgetAppearance) {
        preferences(context).edit()
            .putInt(id.toString(), appearance.opacity)
            .putBoolean("course_marker_$id", appearance.courseColorMarker)
            .putBoolean("remaining_capsule_$id", appearance.showRemainingCourseCapsule)
            .apply()
    }

    fun remove(context: Context, id: Int) {
        preferences(context).edit()
            .remove(id.toString())
            .remove("course_marker_$id")
            .remove("remaining_capsule_$id")
            .apply()
    }
}
