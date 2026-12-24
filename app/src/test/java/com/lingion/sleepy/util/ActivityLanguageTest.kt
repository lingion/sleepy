package com.lingion.sleepy.util

import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.ui.screen.imports.ImportReceiverActivity
import com.lingion.sleepy.ui.screen.imports.JwImportActivity
import com.lingion.sleepy.widget.WidgetConfigureActivity
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 系统语言为英文、应用内语言为简体中文时, 独立页面也要显示中文。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en", application = SleepyApp::class)
class ActivityLanguageTest {
    private lateinit var app: SleepyApp
    private lateinit var previousLocale: Locale
    private lateinit var previousLanguage: String

    @Before fun setup() {
        previousLocale = Locale.getDefault()
        app = ApplicationProvider.getApplicationContext()
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        previousLanguage = AppPrefs.getLanguage(app)
        AppPrefs.setLanguage(app, "zh-CN")
    }

    @After fun cleanup() {
        AppPrefs.setLanguage(app, previousLanguage)
        Locale.setDefault(previousLocale)
    }

    @Test fun jwImportActivityFollowsAppLanguage() = assertChinese(JwImportActivity::class.java)

    @Test fun importReceiverActivityFollowsAppLanguage() = assertChinese(ImportReceiverActivity::class.java)

    @Test fun widgetConfigureActivityFollowsAppLanguage() = assertChinese(WidgetConfigureActivity::class.java)

    private fun <T : ComponentActivity> assertChinese(type: Class<T>) {
        val activity = Robolectric.buildActivity(type).get()
        assertEquals("课程数", activity.getString(R.string.mine_stat_courses))
    }
}
