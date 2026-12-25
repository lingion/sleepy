package com.lingion.sleepy.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import com.lingion.sleepy.R

/** 整张位图小组件的读屏描述: 组件名称加当前数据里的课程名。 */
internal object WidgetDescription {

    fun of(context: Context, awm: AppWidgetManager, widgetId: Int, data: Any?): String {
        val provider = awm.getAppWidgetInfo(widgetId)?.provider?.className
        val labelRes = ALL_WIDGET_VARIANTS.firstOrNull { it.receiverClass.name == provider }
            ?.displayNameRes ?: R.string.app_name
        return compose(context.getString(labelRes), courseNames(data))
    }

    fun compose(label: String, courseNames: List<String>): String =
        (listOf(label) + courseNames.distinct()).joinToString(", ")

    fun courseNames(data: Any?): List<String> = when (data) {
        is WidgetData -> data.courses
        is TwoDayData -> data.days.flatMap { it.courses }
        is WeekData -> data.days.flatMap { it.courses }
        else -> emptyList()
    }.map { it.courseName }
}
