package com.lingion.sleepy.ui.screen.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.widget.TodayWidgetAppearanceStore
import com.lingion.sleepy.widget.WeekGridHorizontalWidgetProvider
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 预览置顶契约: 编辑页内每一张预览图都必须排在本页所有交互控件之上 —
 * 用户进页先看到组件长什么样, 再往下调设置。横向三天网格的预览此前排在
 * 外观/课表/别名等控制区之后, 这里按位置不变量锁「预览恒在控件上方」。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-mdpi", application = SleepyApp::class)
class WidgetEditPreviewOrderTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var app: SleepyApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(app, Configuration.Builder().build())
        }
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = ScheduleRepository(db)
        SleepyApp::class.java.getDeclaredField("database\$delegate").apply { isAccessible = true }.set(app, lazyOf(db))
        SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        runBlocking { repo.getAllTables() }
    }

    @Test
    fun `wide grid preview sits above every control on the edit screen`() {
        val info = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, WeekGridHorizontalWidgetProvider::class.java)
        }
        Shadows.shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(96, info)
        // 进页即有底色 → 外观分区立刻渲出滑杆, 不依赖异步取数。
        TodayWidgetAppearanceStore.write(app, 96, com.lingion.sleepy.widget.TodayWidgetAppearance(opacity = 80))
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) {
                WidgetEditScreen(96, {})
            }
        }
        compose.waitUntil(15_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("wide-preview-HORIZONTAL", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("widget-opacity-slider", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val previewTop = compose.onNodeWithTag("wide-preview-HORIZONTAL", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        val sliderTop = compose.onNodeWithTag("widget-opacity-slider", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "网格预览必须排在外观滑杆上方: previewTop=$previewTop sliderTop=$sliderTop",
            previewTop < sliderTop
        )
        val resetTop = compose.onNodeWithTag("widget-reset-appearance", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "网格预览必须排在重置行上方: previewTop=$previewTop resetTop=$resetTop",
            previewTop < resetTop
        )
    }
}