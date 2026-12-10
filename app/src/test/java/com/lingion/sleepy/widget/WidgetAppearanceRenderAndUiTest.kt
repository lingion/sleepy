package com.lingion.sleepy.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.geometry.Offset
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.ui.screen.widget.WidgetEditScreen
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.util.DateUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Robolectric rendering, store cleanup, and Compose UI tests for Today and
 * TwoDay per-widget appearance customization.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-port-mdpi", application = SleepyApp::class)
class WidgetAppearanceRenderAndUiTest {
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

    private fun sampleCourse(id: Long = 1L) = CourseEntity(
        id = id,
        groupId = "g$id",
        tableId = 1L,
        courseName = "高等数学",
        room = "主楼 201",
        day = 1,
        startNode = 1,
        step = 2,
        startWeek = 1,
        endWeek = 16,
        color = "#FF6750A4"
    )

    @Test
    fun `store persists appearance and custom colors and onDeleted cleans per-widget state`() {
        val appearance = TodayWidgetAppearance(
            opacity = 65,
            courseColorMarker = true,
            showRemainingCourseCapsule = false,
            backgroundColorHex = "#2A3B4C"
        )
        TodayWidgetAppearanceStore.write(app, 501, appearance)
        TodayWidgetAppearanceStore.addCustomColor(app, "#2A3B4C")

        assertEquals(appearance, TodayWidgetAppearanceStore.read(app, 501))
        assertTrue(TodayWidgetAppearanceStore.readCustomColors(app).contains("#2A3B4C"))

        TwoDayWidgetReceiver().onDeleted(app, intArrayOf(501))
        assertEquals(TodayWidgetAppearance(), TodayWidgetAppearanceStore.read(app, 501))
        // Shared user palette remains available for other widgets.
        assertTrue(TodayWidgetAppearanceStore.readCustomColors(app).contains("#2A3B4C"))
    }

    @Test
    fun `today renderer keeps selected theme by default and respects custom color and opacity`() {
        val baseData = WidgetData(
            date = LocalDate.of(2026, 12, 7),
            courses = emptyList(),
            timeJson = "",
            hasTable = true,
            isDark = false,
            themeKey = ThemePresets.KEY_SPRING,
            semesterStatus = DateUtils.SemesterStatus.IN_RANGE,
            appearance = TodayWidgetAppearance()
        )
        val defaultBmp = WidgetBitmapRenderers.renderToday(app, baseData, 280f, 120f, showBackToToday = false)
        val springSurface = ThemePresets.SpringLight.surface
        val expectedSpringBg = (0xFF shl 24) or
            ((springSurface.red * 255).toInt() shl 16) or
            ((springSurface.green * 255).toInt() shl 8) or
            (springSurface.blue * 255).toInt()
        assertEquals(expectedSpringBg, defaultBmp.getPixel(defaultBmp.width / 2, defaultBmp.height - 6))

        val customBmp = WidgetBitmapRenderers.renderToday(
            app,
            baseData.copy(
                courses = listOf(sampleCourse()),
                appearance = TodayWidgetAppearance(
                    opacity = 50,
                    courseColorMarker = true,
                    backgroundColorHex = "#141619"
                )
            ),
            280f,
            120f,
            showBackToToday = false
        )
        val bgPixel = customBmp.getPixel(customBmp.width / 2, customBmp.height - 6)
        assertEquals((255 * 50 + 50) / 100, Color.alpha(bgPixel))
    }

    @Test
    fun `twoday renderer supports zero opacity transparent background and custom color markers`() {
        val d1 = DayData(LocalDate.of(2026, 12, 7), 1, listOf(sampleCourse(1L)), "")
        val d2 = DayData(LocalDate.of(2026, 12, 8), 2, listOf(sampleCourse(2L)), "")
        val twoDayData = TwoDayData(
            days = listOf(d1, d2),
            hasTable = true,
            isDark = false,
            themeKey = ThemePresets.KEY_OCEAN,
            semesterStatus = DateUtils.SemesterStatus.IN_RANGE
        )

        val defaultBmp = WidgetBitmapRenderers.renderTwoDay(app, twoDayData, 280f, 140f)
        val oceanSurface = ThemePresets.OceanLight.surface
        val expectedOceanBg = (0xFF shl 24) or
            ((oceanSurface.red * 255).toInt() shl 16) or
            ((oceanSurface.green * 255).toInt() shl 8) or
            (oceanSurface.blue * 255).toInt()
        assertEquals(expectedOceanBg, defaultBmp.getPixel(defaultBmp.width / 4, defaultBmp.height - 6))

        val transparentBmp = WidgetBitmapRenderers.renderTwoDay(
            app,
            twoDayData.copy(appearance = TodayWidgetAppearance(opacity = 0, courseColorMarker = true)),
            280f,
            140f
        )
        assertEquals(0, Color.alpha(transparentBmp.getPixel(transparentBmp.width / 4, transparentBmp.height - 6)))

        val customBmp = WidgetBitmapRenderers.renderTwoDay(
            app,
            twoDayData.copy(
                appearance = TodayWidgetAppearance(
                    opacity = 60,
                    courseColorMarker = true,
                    backgroundColorHex = "#223344"
                )
            ),
            280f,
            140f
        )
        val customPixel = customBmp.getPixel(customBmp.width / 4, customBmp.height - 6)
        assertEquals((255 * 60 + 50) / 100, Color.alpha(customPixel))
    }

    @Test
    fun `twoday window reclaims footer height when remaining capsule is hidden`() {
        val courses = (1..5).map { idx ->
            sampleCourse(idx.toLong()).copy(
                id = idx.toLong(),
                groupId = "g$idx",
                startNode = (idx - 1) * 2 + 1,
                step = 1
            )
        }
        val data = TwoDayData(
            days = listOf(DayData(LocalDate.of(2026, 12, 8), 2, courses, "")),
            hasTable = true
        )
        // availH = 140 - 44 = 96; with footerH=20 -> 76dp (1 row: 36+6+36=78 > 76),
        // with footerH=0 -> 96dp (2 rows: 78 <= 96).
        val withCapsule = TwoDayWidgetReceiver.computeTwoDayWindows(data, 140f, null, FixedWindowCore.FOOTER_H_DP)
        val withoutCapsule = TwoDayWidgetReceiver.computeTwoDayWindows(data, 140f, null, 0f)
        assertEquals(1, withCapsule.single().visible.size)
        assertEquals(2, withoutCapsule.single().visible.size)
    }

    @Test
    fun `widget edit screen shows appearance controls for TwoDay and hides for WeekGrid`() {
        val twoDayInfo = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, TwoDayWidgetReceiver::class.java)
        }
        val gridInfo = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, WeekGridWidgetProvider::class.java)
        }
        val shadowAwm = Shadows.shadowOf(AppWidgetManager.getInstance(app))
        shadowAwm.addBoundWidget(91, twoDayInfo)
        shadowAwm.addBoundWidget(92, gridInfo)

        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) {
                WidgetEditScreen(91, {})
            }
        }
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("widget-opacity-slider", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("widget-appearance-preview", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("widget-appearance-preview", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("widget-bg-swatch-default", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("widget-bg-swatch-#141619", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals("#141619", TodayWidgetAppearanceStore.read(app, 91).backgroundColorHex)

        compose.onNodeWithTag("widget-reset-appearance", useUnmergedTree = true).performScrollTo().performClick()
        assertNull(TodayWidgetAppearanceStore.read(app, 91).backgroundColorHex)
        assertEquals(TodayWidgetAppearance(), TodayWidgetAppearanceStore.read(app, 91))
    }

    @Test
    fun `opacity drag persists the intermediate value delivered at release`() {
        val info = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, TwoDayWidgetReceiver::class.java)
        }
        Shadows.shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(94, info)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) {
                WidgetEditScreen(94, {})
            }
        }
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("widget-opacity-slider", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val slider = compose.onNodeWithTag("widget-opacity-slider", useUnmergedTree = true)
        slider.performScrollTo().performTouchInput {
            down(Offset(width * .8f, centerY))
            moveTo(Offset(width * .5f, centerY), 200)
            up()
        }
        compose.waitUntil(5_000) { TodayWidgetAppearanceStore.read(app, 94).opacity != 100 }
        // Relative drag: moving 30% of the track left from 100% yields 68% after the 2dp inset.
        assertEquals(68, TodayWidgetAppearanceStore.read(app, 94).opacity)
        for (percent in listOf(37, 1, 99, 0, 100)) {
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(percent.toFloat()) }
            compose.waitUntil(5_000) { TodayWidgetAppearanceStore.read(app, 94).opacity == percent }
            assertEquals(percent, TodayWidgetAppearanceStore.read(app, 94).opacity)
        }
    }

    @Test
    fun `widget edit screen hides appearance section for WeekGrid`() {
        val gridInfo = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, WeekGridWidgetProvider::class.java)
        }
        Shadows.shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(93, gridInfo)

        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) {
                WidgetEditScreen(93, {})
            }
        }
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTag("widget-opacity-slider", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
