package com.lingion.sleepy.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeekGridWideSettingsTest {
    @Test fun receiverFixesTheLayoutAndOnlyTheLabelSideIsStoredPerWidget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        listOf(21 to WeekGridHorizontalWidgetProvider::class.java, 22 to WeekGridHorizontalWidgetProvider::class.java,
            23 to WeekGridVerticalWidgetProvider::class.java).forEach { (id, receiver) ->
            manager.addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(context, receiver) })
        }
        val prefs = context.getSharedPreferences("widget_wide_grid", Context.MODE_PRIVATE)
        prefs.edit().putString("mode_21", "VERTICAL").putString("mode_23", "ORIGINAL").putString("side_22", "future_side").commit()
        fun read(id: Int) = WeekGridWideSettingsStore.read(context, id)
        val horizontal = WeekGridWideSettings(WeekGridWideMode.HORIZONTAL)

        assertEquals("旧版本写入的布局不生效", horizontal, read(21))
        assertEquals(WeekGridWideMode.VERTICAL, read(23).mode)
        assertEquals("未知标签位置回退到左侧", horizontal, read(22))

        val right = horizontal.copy(labelSide = WeekGridWideLabelSide.RIGHT)
        WeekGridWideSettingsStore.write(context, 21, right.copy(mode = WeekGridWideMode.VERTICAL))
        assertEquals(right, read(21))
        assertEquals(horizontal, read(22))
        assertFalse(prefs.contains("mode_21"))
        WeekGridHorizontalWidgetProvider().onDeleted(context, intArrayOf(21))
        assertEquals("删除后系统可能复用同一 id", horizontal, read(21))
    }
}
