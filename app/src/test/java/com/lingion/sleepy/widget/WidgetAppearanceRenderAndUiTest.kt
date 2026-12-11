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
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.AppDatabase
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.data.repository.ScheduleRepository
import com.lingion.sleepy.ui.screen.widget.WidgetAppearancePreview
import com.lingion.sleepy.ui.screen.widget.WidgetEditScreen
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.util.DateUtils
import com.lingion.sleepy.util.TimeTableUtils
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
    fun `every registered widget receiver supports background appearance`() {
        val missing = ALL_WIDGET_VARIANTS.map { it.receiverClass.simpleName }.filterNot {
            com.lingion.sleepy.ui.screen.widget.WidgetEditAppearanceSection.appliesTo(it)
        }
        assertEquals(emptyList<String>(), missing)
        assertEquals(15, ALL_WIDGET_VARIANTS.size)
    }

    @Test
    fun `week family renderers apply custom background opacity`() {
        val week = WeekData(
            days = emptyList(), hasTable = false,
            appearance = TodayWidgetAppearance(opacity = 40, backgroundColorHex = "#223344")
        )
        val bitmaps = listOf(
            WidgetBitmapRenderers.renderWeekList(app, week, 280f, 160f),
            WidgetBitmapRenderers.renderWeekView(app, week, 280f, 160f),
            WeekGridWidgetProvider.renderBitmap(app, week, 280, 250),
            WeekGridWideRenderer.renderBitmap(
                app, week, WeekGridWideSettings(), java.time.LocalDateTime.now(), 280, 160)
        )
        val background = WidgetBitmapRenderers.resolveTodayScheme(
            WidgetBitmapRenderers.schemeForAppearance(app, week.themeKey, week.isDark), week.appearance).bg
        assertEquals(102, Color.alpha(background))
        assertEquals(0x223344, background and 0xFFFFFF)
        bitmaps.forEach { bitmap ->
            // Bottom-center is inside the background, beyond both the empty-state
            // copy and the rounded-corner antialiasing region.
            val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height - 6)
            assertEquals("Every renderer applies the requested alpha", 102, Color.alpha(pixel))
            val expectedRgb = background and 0xFFFFFF
            assertTrue("Every renderer keeps the selected RGB within pre-multiplied pixel rounding",
                listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)).zip(
                    listOf(Color.red(background), Color.green(background), Color.blue(background))
                ).all { (actual, expected) -> kotlin.math.abs(actual - expected) <= 3 })
        }
    }

    @Test
    fun `twoday preview windows match desktop clipping and hidden course counts`() {
        val courses = (1..4).map { index ->
            sampleCourse(index.toLong()).copy(startNode = (index - 1) * 2 + 1, step = 1)
        }
        val data = TwoDayData(
            days = listOf(DayData(LocalDate.now(com.lingion.sleepy.util.AppClock), 1, courses, TimeTableUtils.DEFAULT_TIME_JSON)),
            hasTable = true
        )
        val windows = TwoDayWidgetReceiver.computeTwoDayWindows(data, 120f, null)
        assertEquals(1, windows.single().visible.size)
        assertEquals(3, windows.single().hiddenAheadCourses)
        assertTrue(windows.single().footer)
    }

    @Test
    fun `every week preview renders the live appearance rather than the stored value`() = runBlocking {
        TodayWidgetAppearanceStore.write(app, 95, TodayWidgetAppearance())
        val live = TodayWidgetAppearance(opacity = 35, backgroundColorHex = "#223344")
        ALL_WIDGET_VARIANTS.map { it.receiverClass.simpleName }
            .filterNot { it.startsWith("Today") || it.startsWith("TwoDay") }
            .forEach { receiver ->
                val bitmap = com.lingion.sleepy.ui.screen.widget.WidgetAppearancePreview
                    .loadOtherBitmap(app, 95, receiver, live)
                // Each variant lays out headers and columns differently. Locate
                // an actual background pixel without depending on that layout.
                val alpha = 89
                val expectedChannels = listOf(0x22, 0x33, 0x44).map { (it * alpha + 127) / 255 }
                val matchesLiveBackground = (0 until bitmap.height).any { y ->
                    (0 until bitmap.width).any { x ->
                        val pixel = bitmap.getPixel(x, y)
                        val channels = listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                        Color.alpha(pixel) == alpha &&
                            (channels.zip(expectedChannels).all { (actual, target) ->
                                kotlin.math.abs(actual - target) <= 1
                            } || channels.zip(listOf(0x22, 0x33, 0x44)).all { (actual, target) ->
                                kotlin.math.abs(actual - target) <= 3
                            })
                    }
                }
                assertTrue("$receiver uses the live opacity and color", matchesLiveBackground)
            }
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
    fun `twoday preview inputs preserve capsule scroll and all done states`() {
        // 造数日期与业务判定同用 AppClock (Asia/Shanghai): 裸 LocalDate.now() 走
        // JVM 默认时区, CI 在 UTC 16 时后与业务日期差一天, 「今天」列判定翻转。
        val today = LocalDate.now(com.lingion.sleepy.util.AppClock)
        val data = TwoDayData(
            days = listOf(
                DayData(today, today.dayOfWeek.value, listOf(sampleCourse()), TimeTableUtils.DEFAULT_TIME_JSON),
                DayData(today.plusDays(1), today.plusDays(1).dayOfWeek.value, listOf(sampleCourse(2)), TimeTableUtils.DEFAULT_TIME_JSON)
            ),
            hasTable = true
        )
        val capsuleOff = TwoDayWidgetReceiver.computeTwoDayWindowInputs(
            app, data, 120f, 23 * 60, showCapsule = false, forceScroll = false)
        assertNull(capsuleOff.footerTexts)
        assertEquals(listOf("", null), capsuleOff.statusByCol)
        assertEquals(emptyList<Any>(), capsuleOff.visibleByCol?.first())

        val scrolling = TwoDayWidgetReceiver.computeTwoDayWindowInputs(
            app, data, 120f, 23 * 60, showCapsule = true, forceScroll = true)
        assertNull(scrolling.visibleByCol)
        assertNull(scrolling.footerTexts)
        assertNull(scrolling.statusByCol)
    }

    @Test
    fun `small week previews use compact widget dimensions`() = runBlocking {
        val appearance = TodayWidgetAppearance(opacity = 40, backgroundColorHex = "#223344")
        for (receiver in listOf("WeekListSmallWidgetReceiver", "WeekViewSmallWidgetReceiver")) {
            val bitmap = WidgetAppearancePreview.loadOtherBitmap(app, 96, receiver, appearance)
            assertEquals("$receiver must use the compact preview width", 140, bitmap.width)
        }
    }

    @Test
    fun `widget edit screen shows appearance controls for TwoDay and WeekGrid`() {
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
    fun `opacity ghost anchors page entry baseline and survives live persistence`() {
        val info = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, TwoDayWidgetReceiver::class.java)
        }
        Shadows.shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(95, info)
        TodayWidgetAppearanceStore.write(app, 95, TodayWidgetAppearance(opacity = 80))
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) {
                WidgetEditScreen(95, {})
            }
        }
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("widget-opacity-slider", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val ghostTag = "widget-opacity-slider-ghost"
        org.junit.Assert.assertFalse(
            "进页基线=现值时不得渲染幽灵",
            compose.onAllNodesWithTag(ghostTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
        val slider = compose.onNodeWithTag("widget-opacity-slider", useUnmergedTree = true)
        slider.performScrollTo()
        slider.performTouchInput { down(Offset(width - 12.dp.toPx(), centerY)) }
        slider.performTouchInput { moveTo(Offset(width * .5f, centerY), 300) }
        compose.waitForIdle()
        assertTrue(
            "拖离进页基线后幽灵必须出现",
            compose.onAllNodesWithTag(ghostTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
        slider.performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(50, TodayWidgetAppearanceStore.read(app, 95).opacity)
        assertTrue(
            "落库后幽灵必须仍对照进页基线80显示 (基线绝不接 setter)",
            compose.onAllNodesWithTag(ghostTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(80f) }
        compose.waitUntil(5_000) { TodayWidgetAppearanceStore.read(app, 95).opacity == 80 }
        org.junit.Assert.assertFalse(
            "拖回进页基线刻度后幽灵必须消失",
            compose.onAllNodesWithTag(ghostTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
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
        slider.performScrollTo()
        slider.performTouchInput { down(Offset(width - 12.dp.toPx(), centerY)) }
        slider.performTouchInput { moveTo(Offset(width * .6f, centerY), 200) }
        compose.runOnIdle {
            assertTrue("The real edit screen must retain a live drag", TodayWidgetAppearanceStore.read(app, 94).opacity < 100)
        }
        slider.performTouchInput { moveTo(Offset(width * .5f, centerY), 400) }
        slider.performTouchInput { up() }
        compose.waitForIdle()
        val persisted = TodayWidgetAppearanceStore.read(app, 94).opacity
        assertEquals(50, persisted)
        // The second move occurs after the parent has persisted and recomposed the rounded value.
        assertEquals(50, TodayWidgetAppearanceStore.read(app, 94).opacity)
        for (percent in listOf(37, 1, 99, 0, 100)) {
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(percent.toFloat()) }
            compose.waitUntil(5_000) { TodayWidgetAppearanceStore.read(app, 94).opacity == percent }
            assertEquals(percent, TodayWidgetAppearanceStore.read(app, 94).opacity)
        }
    }

    @Test
    fun `widget edit screen shows background appearance for WeekGrid`() {
        val gridInfo = AppWidgetProviderInfo().apply {
            provider = ComponentName(app, WeekGridWidgetProvider::class.java)
        }
        Shadows.shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(93, gridInfo)

        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) {
                WidgetEditScreen(93, {})
            }
        }
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("widget-opacity-slider", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("widget-bg-swatch-default", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("widget-appearance-preview", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val preview = compose.onNodeWithTag("widget-appearance-preview", useUnmergedTree = true)
        preview.performScrollTo()
        val defaultImage = preview.captureToImage().toPixelMap()
        val defaultPixel = defaultImage[defaultImage.width / 2, defaultImage.height - 6]
        com.lingion.sleepy.util.AppPrefs.setThemeKey(app, ThemePresets.KEY_OCEAN)
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val image = preview.captureToImage().toPixelMap()
            image[image.width / 2, image.height - 6] != defaultPixel
        }
        assertEquals(0, compose.onAllNodesWithTag("widget_course_marker", useUnmergedTree = true)
            .fetchSemanticsNodes().size)
    }
}
