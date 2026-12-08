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
    fun conflictLayerPreferenceKeepsItsPersistedKey() {
        assertEquals("conflict_default_top", AppPrefs.KEY_CONFLICT_DEFAULT_TOP)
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
}
