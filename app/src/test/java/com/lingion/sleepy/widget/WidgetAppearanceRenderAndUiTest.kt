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
import org.junit.Assert.assertFalse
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
    fun `store persists appearance and custom colors`() {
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

        TodayWidgetAppearanceStore.remove(app, 501)
        assertEquals(TodayWidgetAppearance(), TodayWidgetAppearanceStore.read(app, 501))
        // Shared user palette remains available for other widgets.
        assertTrue(TodayWidgetAppearanceStore.readCustomColors(app).contains("#2A3B4C"))
    }

    /** 系统会复用小组件编号，残留状态会让新组件显示别的课表或沿用旧外观。 */
    @Test
    fun `every registered widget clears its own state when it is removed`() {
        val defaultScroll = WidgetScrollStore.isScrollEnabled(app, 0)
        val defaultTodayFirst = WidgetCompactWindowStore.isTodayFirst(app, 0)
        ALL_WIDGET_VARIANTS.forEachIndexed { index, variant ->
            val name = variant.receiverClass.simpleName
            val id = 600 + index
            WidgetBindingStore.put(app, id, 7L)
            TodayWidgetAppearanceStore.write(app, id, TodayWidgetAppearance(opacity = 65))
            WidgetResizeCore.bump(id)
            // 宽版周视图没有滚动开关，三天窗口开关只有列表与周视图两族使用。
            val scrolls = WeekGridWideWidgetProvider.modeForReceiverName(name) == null
            val compact = name.startsWith("WeekList") || name.startsWith("WeekView")
            if (scrolls) WidgetScrollStore.setScrollEnabled(app, id, !defaultScroll)
            if (compact) WidgetCompactWindowStore.setTodayFirst(app, id, !defaultTodayFirst)

            variant.receiverClass.getDeclaredConstructor().newInstance().onDeleted(app, intArrayOf(id))

            assertNull(name, WidgetBindingStore.get(app, id))
            assertEquals(name, 0L, WidgetResizeCore.current(id))
            assertEquals(name, TodayWidgetAppearance(), TodayWidgetAppearanceStore.read(app, id))
            assertEquals(name, defaultScroll, WidgetScrollStore.isScrollEnabled(app, id))
            assertEquals(name, defaultTodayFirst, WidgetCompactWindowStore.isTodayFirst(app, id))
        }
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
    fun `every week preview renders the live appearance rather than the stored value`() = runBlocking {
        TodayWidgetAppearanceStore.write(app, 95, TodayWidgetAppearance())
        val live = TodayWidgetAppearance(opacity = 35, backgroundColorHex = "#223344")
        ALL_WIDGET_VARIANTS.map { it.receiverClass.simpleName }
            .filterNot { it.startsWith("Today") || it.startsWith("TwoDay") }
            .forEach { receiver ->
                val bitmap = com.lingion.sleepy.ui.screen.widget.WidgetAppearancePreview
                    .loadOtherBitmap(app, 95, receiver, live)
                if (receiver in listOf("WeekListSmallWidgetReceiver", "WeekViewSmallWidgetReceiver")) {
                    assertEquals("$receiver uses the compact preview width", 140, bitmap.width)
                }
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

    private fun nodeExists(tag: String) =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** 打开真实编辑页并等到滑杆与预览都出现。 */
    private fun openEditScreen(widgetId: Int, receiver: Class<*>) {
        Shadows.shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(
            widgetId, AppWidgetProviderInfo().apply { provider = ComponentName(app, receiver) },
        )
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = ThemePresets.KEY_DEFAULT) { WidgetEditScreen(widgetId, {}) }
        }
        compose.waitUntil(20_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            nodeExists("widget-opacity-slider") && nodeExists("widget-appearance-preview")
        }
    }

    @Test
    fun `edit screen persists opacity drags against the entry baseline then color and reset`() {
        TodayWidgetAppearanceStore.write(app, 95, TodayWidgetAppearance(opacity = 80))
        openEditScreen(95, TwoDayWidgetReceiver::class.java)
        fun stored() = TodayWidgetAppearanceStore.read(app, 95)
        val ghost = "widget-opacity-slider-ghost"
        assertFalse("基线等于现值时没有幽灵", nodeExists(ghost))

        val slider = compose.onNodeWithTag("widget-opacity-slider", useUnmergedTree = true)
        slider.performScrollTo()
        slider.performTouchInput { down(Offset(width - 12.dp.toPx(), centerY)) }
        slider.performTouchInput { moveTo(Offset(width * .6f, centerY), 200) }
        compose.waitForIdle()
        assertTrue("拖动中途即落库", stored().opacity in 51..79)
        assertTrue("离开基线后出现幽灵", nodeExists(ghost))
        slider.performTouchInput { moveTo(Offset(width * .5f, centerY), 400) }
        slider.performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(50, stored().opacity)
        assertTrue("落库后幽灵仍对照进页基线", nodeExists(ghost))
        for (percent in listOf(37, 0, 100, 80)) {
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(percent.toFloat()) }
            compose.waitUntil(5_000) { stored().opacity == percent }
        }
        assertFalse("回到基线后幽灵消失", nodeExists(ghost))

        compose.onNodeWithTag("widget-appearance-preview", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("widget-bg-swatch-#141619", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals("#141619", stored().backgroundColorHex)
        compose.onNodeWithTag("widget-reset-appearance", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(TodayWidgetAppearance(), stored())
    }

    @Test
    fun `week grid edit preview follows theme changes and has no course marker option`() {
        openEditScreen(93, WeekGridWidgetProvider::class.java)
        compose.onNodeWithTag("widget-bg-swatch-default", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        val preview = compose.onNodeWithTag("widget-appearance-preview", useUnmergedTree = true)
        preview.performScrollTo()
        fun background() = preview.captureToImage().toPixelMap().let { it[it.width / 2, it.height - 6] }
        val initial = background()
        com.lingion.sleepy.util.AppPrefs.setThemeKey(app, ThemePresets.KEY_OCEAN)
        compose.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            background() != initial
        }
        assertFalse(nodeExists("widget_course_marker"))
    }
}
