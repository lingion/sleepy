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
}
