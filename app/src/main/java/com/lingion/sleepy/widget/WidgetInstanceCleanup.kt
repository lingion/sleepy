package com.lingion.sleepy.widget

import android.content.Context

/** 小组件删除后的每实例状态清理; 系统会复用编号, 新增每实例存储时只改这里。 */
internal object WidgetInstanceCleanup {
    fun clear(context: Context, widgetId: Int) {
        WidgetBindingStore.remove(context, widgetId)
        TodayDateNavStore.remove(context, widgetId)
        WidgetScrollStore.remove(context, widgetId)
        TodayWidgetAppearanceStore.remove(context, widgetId)
        WidgetCompactWindowStore.remove(context, widgetId)
        WeekGridWideSettingsStore.remove(context, widgetId)
        WidgetResizeCore.remove(widgetId)
    }
}
