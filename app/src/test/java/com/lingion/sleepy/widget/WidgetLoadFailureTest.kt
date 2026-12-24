package com.lingion.sleepy.widget

import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 读库异常必须与没有课表区分开。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = SleepyApp::class)
class WidgetLoadFailureTest {
    private val app get() = ApplicationProvider.getApplicationContext<SleepyApp>()

    @Before
    fun breakDatabase() {
        for (name in listOf("database", "repository")) {
            SleepyApp::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }
                .set(app, lazy<Any> { error("database busy") })
        }
    }

    @Test
    fun `every loader reports a failed read`() {
        assertTrue(TodayWidgetReceiver.loadDataSync(app, 1).loadFailed)
        assertTrue(TwoDayWidgetReceiver.loadDataSync(app, 1).loadFailed)
        assertTrue(WeekListWidgetReceiver.loadDataSync(app, 1).loadFailed)
        assertTrue(WeekViewWidgetReceiver.loadDataSync(app, 1).loadFailed)
        assertTrue(WeekGridWidgetProvider.loadWeekData(app, 1).loadFailed)
    }
}
