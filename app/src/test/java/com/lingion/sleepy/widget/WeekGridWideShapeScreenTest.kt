package com.lingion.sleepy.widget

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lingion.sleepy.ui.screen.widget.WidgetEditScope
import com.lingion.sleepy.ui.screen.widget.WideGridPreviewContent
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-mdpi", application = com.lingion.sleepy.SleepyApp::class)
class WeekGridWideShapeScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun previewShowsItsFixedLayoutInEveryStatusAndOnlyHorizontalCanMoveLabels() {
        var settings by mutableStateOf(WeekGridWideSettings(WeekGridWideMode.HORIZONTAL))
        var status by mutableStateOf(WideGridPreviewStatus.READY)
        val bitmap = Bitmap.createBitmap(300, 160, Bitmap.Config.ARGB_8888)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                val frames = listOf(WideGridPreview(settings.mode, WeekData(emptyList(), true), bitmap))
                WideGridPreviewContent(settings,
                    WideGridPreviews(status, frames.takeIf { status == WideGridPreviewStatus.READY }.orEmpty()),
                    onLabelSideChange = { settings = settings.copy(labelSide = it) })
            }
        }
        compose.onNodeWithTag("wide-label-RIGHT").performClick().assertIsSelected()
        assertEquals(WeekGridWideSettings(WeekGridWideMode.HORIZONTAL, WeekGridWideLabelSide.RIGHT), settings)
        compose.runOnIdle { settings = settings.copy(mode = WeekGridWideMode.VERTICAL) }
        for (state in WideGridPreviewStatus.entries) {
            compose.runOnIdle { status = state }
            compose.onNodeWithTag("wide-fixed-layout-VERTICAL").assertExists()
            compose.onNodeWithTag("wide-label-RIGHT").assertDoesNotExist()
            val ready = if (state == WideGridPreviewStatus.READY) 1 else 0
            compose.onAllNodesWithTag("wide-preview-VERTICAL", useUnmergedTree = true).assertCountEquals(ready)
            compose.onAllNodesWithTag("wide-preview-status").assertCountEquals(1 - ready)
        }
    }

    @Test fun instanceEditShowsOnlyItsOwnLivePreviewAndPersistsLabelSide() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<com.lingion.sleepy.SleepyApp>()
        // 共享 JVM 里其他测试类可能已初始化 (CI 类序不定), 裸 initialize 会抛 already initialized。
        if (!androidx.work.WorkManager.isInitialized()) {
            androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build())
        }
        com.lingion.sleepy.SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        val db = androidx.room.Room.inMemoryDatabaseBuilder(app, com.lingion.sleepy.data.AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val repo = com.lingion.sleepy.data.repository.ScheduleRepository(db)
        com.lingion.sleepy.SleepyApp::class.java.getDeclaredField("database\$delegate").apply { isAccessible = true }.set(app, lazyOf(db))
        com.lingion.sleepy.SleepyApp::class.java.getDeclaredField("repository\$delegate").apply { isAccessible = true }.set(app, lazyOf(repo))
        val info = android.appwidget.AppWidgetProviderInfo().apply {
            provider = android.content.ComponentName(app, WeekGridHorizontalWidgetProvider::class.java)
        }
        org.robolectric.Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app)).addBoundWidget(81, info)
        kotlinx.coroutines.runBlocking { repo.getAllTables() }
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                com.lingion.sleepy.ui.screen.widget.WidgetEditScreen(81, {})
            }
        }
        compose.waitUntil(10_000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("wide-preview-HORIZONTAL", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("wide-preview-VERTICAL", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("widget-opacity-slider", useUnmergedTree = true)
            .performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(55f) }
        compose.onNodeWithTag("wide-preview-HORIZONTAL", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("wide-preview-status", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("wide-label-RIGHT").performScrollTo().performClick().assertIsSelected()
        assertEquals(WeekGridWideLabelSide.RIGHT, WeekGridWideSettingsStore.read(app, 81).labelSide)
        assertEquals(WeekGridWideMode.HORIZONTAL, WeekGridWideSettingsStore.read(app, 81).mode)
    }
}
