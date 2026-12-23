package com.lingion.sleepy.ui.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.util.AppPrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UiStylePreferenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE)
    @Before fun clearTestPreferences() { prefs.edit().clear().commit() }

    @Test fun readResolvesNewKeyThenLegacyDockWithoutWriting() {
        data class Case(val name: String, val legacy: String?, val stored: String?, val expected: UiStyle)
        for (case in listOf(
            Case("首次安装", null, null, UiStyle.Classic),
            Case("旧底栏选择被继承", "liquid_glass", null, UiStyle.LiquidGlass),
            Case("新键优先", "liquid_glass", "classic", UiStyle.Classic),
            Case("无效新值不复活旧选择", "liquid_glass", "broken", UiStyle.Classic),
        )) {
            prefs.edit().clear().putBoolean(AppPrefs.KEY_NAV_DOCK, false).apply {
                case.legacy?.let { putString(AppPrefs.KEY_DOCK_THEME, it) }
                case.stored?.let { putString(AppPrefs.KEY_UI_STYLE, it) }
            }.commit()
            val before = prefs.all.toMap()
            assertEquals(case.name, case.expected, AppPrefs.getUiStyle(context))
            assertFalse(case.name, AppPrefs.isNavDock(context))
            assertEquals(case.name, before, prefs.all)
        }
    }

    @Test fun writesGoToTheNewKeyOnlyAndLegacyAccessorsFollowIt() = runBlocking {
        prefs.edit().putString(AppPrefs.KEY_THEME_MODE, "dark")
            .putString(AppPrefs.KEY_DOCK_THEME, "liquid_glass").commit()
        AppPrefs.setDockTheme(context, AppPrefs.DOCK_THEME_LIQUID_GLASS)
        assertEquals("liquid_glass", prefs.getString(AppPrefs.KEY_UI_STYLE, ""))
        assertEquals(UiStyle.LiquidGlass, AppPrefs.uiStyleFlow(context).first())
        assertEquals("liquid_glass", AppPrefs.dockThemeFlow(context).first())
        AppPrefs.setUiStyle(context, UiStyle.Classic)
        assertEquals("classic", AppPrefs.getDockTheme(context))
        assertEquals("旧键只读, 不随新选择改写", "liquid_glass", prefs.getString(AppPrefs.KEY_DOCK_THEME, ""))
        assertEquals("dark", prefs.getString(AppPrefs.KEY_THEME_MODE, ""))
    }
}
