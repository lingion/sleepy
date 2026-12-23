package com.lingion.sleepy

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.util.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AppPrefsIsolationTest {
    @Test
    fun courseAndWidgetColorSettingsUseIndependentPersistedKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("course_colorless", true).putBoolean("widget_colorless", false).apply()
        assertTrue(AppPrefs.isCourseColorless(context))
        assertFalse(AppPrefs.isWidgetColorless(context))

        AppPrefs.setWidgetColorless(context, true)
        AppPrefs.setCourseColorless(context, false)
        assertTrue(prefs.getBoolean("widget_colorless", false))
        assertFalse(prefs.getBoolean("course_colorless", true))
    }

    @Test
    fun gridOptionsDefaultOffAndUseTheirOwnPersistedValues() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE)
        assertFalse(AppPrefs.isGridPinchZoom(context))
        assertFalse(AppPrefs.isGridShowSeparators(context))
        assertFalse(AppPrefs.isGridLongBreakSpacing(context))

        prefs.edit().putFloat("grid_row_scale", 1.25f).apply()
        AppPrefs.setGridPinchZoom(context, true)
        assertTrue(prefs.getBoolean("grid_pinch_zoom", false))
        assertEquals(1.25f, AppPrefs.getGridRowScale(context), 0f)
        assertTrue(AppPrefs.isGridPinchZoom(context))
        AppPrefs.setGridShowSeparators(context, true)
        assertTrue(prefs.getBoolean("grid_show_separators", false))
        assertTrue(AppPrefs.isGridShowSeparators(context))
        assertFalse(AppPrefs.isGridLongBreakSpacing(context))
        AppPrefs.setGridLongBreakSpacing(context, true)
        AppPrefs.setGridShowSeparators(context, false)
        assertTrue(prefs.getBoolean("grid_long_break_spacing", false))
        assertTrue(AppPrefs.isGridLongBreakSpacing(context))
        assertFalse(AppPrefs.isGridShowSeparators(context))
    }

    /** 键名改了,老用户的设置就丢了;默认值改了,老用户的提醒行为就变了。 */
    @Test
    fun existingUsersKeepTheirStoredSettingsAndDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE)
        assertTrue(AppPrefs.isTodayReminderEnabled(context))
        assertFalse(AppPrefs.isTomorrowReminderEnabled(context))
        assertEquals("22:00", AppPrefs.getTomorrowReminderTime(context))
        assertEquals(AppPrefs.COURSE_COLOR_MODE_CLASSIC, AppPrefs.getCourseColorMode(context))
        assertEquals(-1f, AppPrefs.getCourseColorSeedHue(context), 0f)

        prefs.edit().putBoolean("today_reminder", false).putBoolean("tomorrow_reminder", true)
            .putString("tomorrow_reminder_time", "21:30").putInt("course_color_mode", 2).putFloat("course_color_seed_hue", 120f)
            .putBoolean("nav_dock", true).putString("start_view", "today").putInt("undo_depth", 9)
            .putBoolean("period_header_hide_time", true).apply()
        assertTrue(AppPrefs.isNavDock(context))
        assertEquals("today", AppPrefs.getStartView(context))
        assertEquals(9, AppPrefs.getUndoDepth(context))
        assertTrue(AppPrefs.isPeriodHeaderHideTime(context))
        assertFalse(AppPrefs.isTodayReminderEnabled(context))
        assertTrue(AppPrefs.isTomorrowReminderEnabled(context))
        assertEquals("21:30", AppPrefs.getTomorrowReminderTime(context))
        assertEquals(AppPrefs.COURSE_COLOR_MODE_CUSTOM, AppPrefs.getCourseColorMode(context))
        assertEquals(120f, AppPrefs.getCourseColorSeedHue(context), 0f)
        AppPrefs.setConflictDefaultTop(context, mapOf("1:1:2" to 5L))
        assertEquals("""{"1:1:2":5}""", prefs.getString("conflict_default_top", null))
    }
}
