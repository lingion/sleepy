package com.lingion.sleepy.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.TimeTableUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs

/** 周列表、周网格、宽版周网格的课程底色跟随小组件背景透明度。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp-mdpi", application = SleepyApp::class)
class WidgetCourseFillAlphaRenderTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val monday = LocalDate.of(2026, 9, 28)
    private val now = monday.atTime(7, 0)
    // 空课名保证采样点只有课程底色；#FF6750A4 视为未设置自定义色。
    private val blank = CourseEntity(id = 1, groupId = "fill-alpha", tableId = 1,
        courseName = "", room = "", day = 1, startNode = 1, step = 4,
        startWeek = 1, endWeek = 16, color = "#FF6750A4")

    @Before fun prepare() {
        SleepyApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, context)
        AppPrefs.setWidgetColorless(context, true)
        AppPrefs.setGridLongBreakSpacing(context, false)
        AppPrefs.setGridShowSeparators(context, false)
    }

    @Test fun weekListFillFollowsOpacityOverTheOpaqueColumn() = forEachState { opacity, dark, grey ->
        val data = week(listOf(blank), opacity, dark, grey)
        val base = base(data)
        assertPixel("list $opacity dark=$dark grey=$grey",
            over(base.secondaryContainer, fill(opacity, if (grey) 153 else 255), base.surfaceContainer),
            weekList(data), LIST_X, LIST_Y)
    }

    @Test fun weekGridFillFollowsOpacity() = forEachState { opacity, dark, grey ->
        val data = week(listOf(blank), opacity, dark, grey)
        val backdrop = grid(week(emptyList(), opacity, dark, grey)).getPixel(180, 180)
        assertPixel("grid $opacity dark=$dark grey=$grey",
            over(base(data).secondaryContainer, fill(opacity, if (grey) 153 else 255), backdrop),
            grid(data), 180, 180)
    }

    @Test fun wideGridFillFollowsOpacityInBothModes() = forEachState { opacity, dark, grey ->
        val data = week(listOf(blank), opacity, dark, grey)
        val scheme = WidgetBitmapRenderers.resolveTodayScheme(base(data), data.appearance)
        for (mode in WeekGridWideMode.entries) {
            val card = wideCard(data, mode)
            assertPixel("wide $mode $opacity dark=$dark grey=$grey",
                over(scheme.secondaryContainer, fill(opacity, if (grey) 153 else 255), scheme.bg),
                wide(data, mode), card.centerX().toInt(), card.centerY().toInt())
        }
    }

    /** 100% 与没有设置外观逐像素一致。周网格两者的整体背景色本就不同，由上面的底色用例覆盖。 */
    @Test fun fullOpacityKeepsTheUnconfiguredPixels() {
        for (colorless in listOf(true, false)) for (dark in listOf(false, true)) for (grey in listOf(false, true)) {
            AppPrefs.setWidgetColorless(context, colorless)
            val named = listOf(blank.copy(courseName = "MATH", room = "A1"))
            val plain = week(named, null, dark, grey)
            val full = week(named, 100, dark, grey)
            assertTrue(weekList(plain).sameAs(weekList(full)))
            for (mode in WeekGridWideMode.entries) assertTrue(wide(plain, mode).sameAs(wide(full, mode)))
        }
    }

    /** 矮网格只剩色条、不写课名；色条若跟着变透明，课程会整个消失。 */
    @Test fun colorBandStaysOpaqueAtEveryOpacity() {
        val band = blank.copy(step = 12)
        for (opacity in listOf(100, 50, 0)) {
            val data = week(listOf(band), opacity)
            assertPixel("band $opacity", base(data).secondaryContainer,
                WeekGridWidgetProvider.renderBitmap(context, data, 300, 160), 180, 100)
        }
    }

    @Test fun zeroOpacityGridTextUsesTheBrightAppearanceInk() {
        val named = week(listOf(blank.copy(courseName = "MATH")), 0)
        val area = RectF(60f, 60f, 280f, 300f)
        assertFalse("没有课程时该区域不应有亮色文字",
            grid(week(emptyList(), 0)).hasPixel(area, ::isBrightInk))
        assertTrue("grid", grid(named).hasPixel(area, ::isBrightInk))
        for (mode in WeekGridWideMode.entries) {
            assertTrue("wide $mode", wide(named, mode).hasPixel(wideCard(named, mode), ::isBrightInk))
        }
    }

    /** 周列表的列背景始终不透明，0% 时课名要与列背景形成对比，不能用给壁纸准备的亮色墨水。 */
    @Test fun zeroOpacityListTextContrastsWithTheOpaqueColumn() {
        val capsule = RectF(10f, 53f, 37f, 67f)
        val named = listOf(blank.copy(courseName = "MMM"))
        assertTrue("浅色主题用深字", weekList(week(named, 0)).hasPixel(capsule) { luminance(it) < 0.45f })
        assertTrue("深色主题用亮字", weekList(week(named, 0, dark = true)).hasPixel(capsule) { luminance(it) > 0.55f })
    }

    private fun forEachState(check: (opacity: Int?, dark: Boolean, grey: Boolean) -> Unit) {
        for (opacity in listOf(null, 100, 50, 0)) for (dark in listOf(false, true)) for (grey in listOf(false, true)) {
            check(opacity, dark, grey)
        }
    }

    private fun week(courses: List<CourseEntity>, opacity: Int?, dark: Boolean = false, grey: Boolean = false) = WeekData(
        days = (0L..6L).map { i -> DayData(monday.plusDays(i), i.toInt() + 1,
            if (i == 0L) courses else emptyList(), TimeTableUtils.DEFAULT_TIME_JSON, isGrey = grey) },
        hasTable = true, isDark = dark, themeKey = ThemePresets.KEY_DEFAULT, visibleDays = setOf(1),
        appearance = opacity?.let { TodayWidgetAppearance(opacity = it) })

    private fun base(data: WeekData) =
        WidgetBitmapRenderers.schemeForAppearance(context, data.themeKey, data.isDark)

    private fun weekList(data: WeekData) = WidgetBitmapRenderers.renderWeekList(context, data, 280f, 160f)
    private fun grid(data: WeekData) = WeekGridWidgetProvider.renderBitmap(context, data, 300, 320)
    private fun wide(data: WeekData, mode: WeekGridWideMode) =
        WeekGridWideRenderer.renderBitmap(context, data, WeekGridWideSettings(mode), now, 300, 160)
    private fun wideCard(data: WeekData, mode: WeekGridWideMode) =
        WeekGridWideRenderer.layout(context, data, WeekGridWideSettings(mode), now, 300, 160).cards.single().bounds

    /** 期望的课程底色 alpha：外观透明度乘以原有的灰显淡化。 */
    private fun fill(opacity: Int?, original: Int): Float = (opacity ?: 100) / 100f * original / 255f

    /** 普通叠加 [color] 到 [backdrop]，返回非预乘 ARGB。 */
    private fun over(color: Int, alpha: Float, backdrop: Int): Int {
        val under = Color.alpha(backdrop) / 255f * (1f - alpha)
        val out = alpha + under
        if (out == 0f) return Color.TRANSPARENT
        fun mix(channel: (Int) -> Int) = ((channel(color) * alpha + channel(backdrop) * under) / out).toInt()
        return Color.argb((out * 255).toInt(), mix(Color::red), mix(Color::green), mix(Color::blue))
    }

    private fun assertPixel(label: String, expected: Int, bitmap: Bitmap, x: Int, y: Int) {
        val actual = bitmap.getPixel(x, y)
        if (Color.alpha(expected) == 0) {
            assertEquals(label, 0, Color.alpha(actual))
            return
        }
        val channels = listOf<(Int) -> Int>(Color::alpha, Color::red, Color::green, Color::blue)
        assertTrue("$label expected=${Integer.toHexString(expected)} actual=${Integer.toHexString(actual)}",
            channels.all { abs(it(expected) - it(actual)) <= 3 })
    }

    private fun Bitmap.hasPixel(area: RectF, match: (Int) -> Boolean): Boolean =
        (area.top.toInt() until area.bottom.toInt()).any { y ->
            (area.left.toInt() until area.right.toInt()).any { x -> match(getPixel(x, y)) }
        }

    private fun isBrightInk(pixel: Int) = Color.alpha(pixel) > 120 && luminance(pixel) > 0.7f

    private fun luminance(pixel: Int) =
        (0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)) / 255f

    private companion object {
        const val LIST_X = 23
        const val LIST_Y = 60
    }
}
