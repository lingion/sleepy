package com.lingion.sleepy.widget

import android.widget.FrameLayout
import android.widget.RemoteViews
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.R
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.util.TimeTableUtils
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 今日课程的「+N」胶囊必须可点。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = SleepyApp::class)
class WidgetCapsuleTapTest {
    @Test
    fun `capsule opens the configure page`() {
        val app = ApplicationProvider.getApplicationContext<SleepyApp>()
        val views = RemoteViews(app.packageName, R.layout.widget_today_nav_static)
        val data = WidgetData(
            date = LocalDate.of(2026, 11, 2), courses = emptyList(),
            timeJson = TimeTableUtils.DEFAULT_TIME_JSON, hasTable = true,
            isDark = false, themeKey = "default", isToday = true
        )
        TodayWidgetReceiver.configureTodayBar(app, views, 7, TodayWidgetReceiver::class.java, data, 2, 300)
        val root = views.apply(app, FrameLayout(app))
        assertTrue(root.findViewById<View>(R.id.widget_nav_more).hasOnClickListeners())
    }
}
