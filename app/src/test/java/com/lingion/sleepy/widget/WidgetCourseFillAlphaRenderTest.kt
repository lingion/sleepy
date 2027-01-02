package com.lingion.sleepy.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.data.entity.CourseEntity
import com.lingion.sleepy.ui.theme.ThemePresets
import com.lingion.sleepy.util.AppClock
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
import kotlin.math.roundToInt

/** 周列表、周视图的列背景，以及周列表、两种周网格的课程底色，都跟随小组件背景透明度。 */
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

    @Test fun weekListFillFollowsOpacityOverTheColumn() = forEachState { opacity, dark, grey ->
        val data = week(listOf(blank), opacity, dark, grey)
        val backdrop = weekList(week(emptyList(), opacity, dark, grey)).getPixel(LIST_X, LIST_Y)
        assertPixel("list $opacity dark=$dark grey=$grey",
            over(base(data).secondaryContainer, fill(opacity, if (grey) 153 else 255), backdrop),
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
            assertTrue(weekView(plain).sameAs(weekView(full)))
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
        assertFalse("没有课名时该区域不应有亮色文字",
            grid(week(listOf(blank), 0)).hasPixel(area, ::isBrightInk))
        assertTrue("grid", grid(named).hasPixel(area, ::isBrightInk))
        for (mode in WeekGridWideMode.entries) {
            assertTrue("wide $mode", wide(named, mode).hasPixel(wideCard(named, mode), ::isBrightInk))
        }
    }

    /** 浅色课程色在深色自定义底上调淡后，实际背景是深色，课名要换成亮字。 */
    @Test fun faintFillOnADarkCustomBackgroundUsesBrightText() {
        fun faint(name: String) = week(listOf(blank.copy(courseName = name)), null)
            .copy(appearance = TodayWidgetAppearance(opacity = 20, backgroundColorHex = "#000000"))
        for ((name, expected) in listOf("" to false, "MMM" to true)) {
            val data = faint(name)
            assertEquals("list '$name'", expected,
                weekList(data).hasPixel(columnArea(1, 52f, 68f), ::isBrightInk))
            assertEquals("grid '$name'", expected,
                grid(data).hasPixel(RectF(60f, 70f, 280f, 300f), ::isBrightInk))
            for (mode in WeekGridWideMode.entries) assertEquals("wide $mode '$name'", expected,
                wide(data, mode).hasPixel(wideCard(data, mode), ::isBrightInk))
        }
    }

    /** 课程数小标签也跟随透明度，0% 时不能留下黑色胶囊。 */
    @Test fun countChipFollowsOpacity() = forEachState { opacity, dark, grey ->
        val data = week(listOf(blank), opacity, dark, grey)
        val empty = week(emptyList(), opacity, dark, grey)
        for ((name, render) in listOf<Pair<String, (WeekData) -> Bitmap>>("list" to ::weekList, "view" to ::weekView)) {
            assertPixel("$name chip $opacity dark=$dark grey=$grey",
                over(base(data).surfaceVariant, fill(opacity, if (grey) 153 else 255), render(empty).getPixel(CHIP_X, CHIP_Y)),
                render(data), CHIP_X, CHIP_Y)
        }
    }

    /** 列背景与整体背景同步变透明；今天列与其他列各用自己的颜色。 */
    @Test fun weekColumnsFollowOpacity() {
        for (opacity in listOf(null, 100, 50, 0)) for (dark in listOf(false, true)) {
            val data = week(emptyList(), opacity, dark).startingToday()
            val theme = base(data)
            val alpha = (opacity ?: 100) / 100f
            val backdrop = over(theme.bg, alpha, Color.TRANSPARENT)
            for ((name, bitmap) in listOf("list" to weekList(data), "view" to weekView(data))) {
                for (day in data.days) {
                    val column = if (day.date == data.days.first().date) theme.primaryContainer else theme.surfaceContainer
                    assertPixel("$name $opacity dark=$dark dow=${day.dayOfWeek}",
                        over(column, alpha, backdrop), bitmap, columnCenter(day.dayOfWeek), 150)
                }
            }
        }
    }

    /** 0% 时文字直接压在壁纸上：亮字保证暗壁纸可读，阴影保证亮壁纸可读。今天列同样适用。 */
    @Test fun zeroOpacityWeekTextIsBrightWithAShadow() {
        for (dark in listOf(false, true)) {
            val named = listOf(blank.copy(courseName = "MMM"))
            val data = week(named, 0, dark).startingToday()
            for ((name, bitmap) in listOf("list" to weekList(data), "view" to weekView(data))) {
                for (day in data.days) {
                    val title = columnArea(day.dayOfWeek, 6f, 22f)
                    assertTrue("$name 标题亮字 dow=${day.dayOfWeek}", bitmap.hasPixel(title, ::isBrightInk))
                    assertTrue("$name 标题阴影 dow=${day.dayOfWeek}", bitmap.hasPixel(title, ::isShadow))
                }
                val course = columnArea(data.days.first().dayOfWeek, 52f, 68f)
                assertTrue("$name 课名亮字", bitmap.hasPixel(course, ::isBrightInk))
                assertTrue("$name 课名阴影", bitmap.hasPixel(course, ::isShadow))
            }
        }
    }

    /** 把首日挪到今天，其余依次顺延，用于检查今天列。 */
    private fun WeekData.startingToday(): WeekData {
        val today = LocalDate.now(AppClock)
        return copy(days = days.mapIndexed { i, day ->
            val date = today.plusDays(i.toLong())
            day.copy(date = date, dayOfWeek = date.dayOfWeek.value)
        })
    }

    // 280dp 宽、外边距 6dp、列间距 4dp 的七列布局。
    private fun columnCenter(dayOfWeek: Int) = (6f + (dayOfWeek - 1) * (COLUMN_W + 4f) + COLUMN_W / 2f).toInt()
    private fun columnArea(dayOfWeek: Int, top: Float, bottom: Float) =
        columnCenter(dayOfWeek).let { RectF(it - 16f, top, it + 16f, bottom) }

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
    private fun weekView(data: WeekData) = WidgetBitmapRenderers.renderWeekView(context, data, 280f, 160f)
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
        fun mix(channel: (Int) -> Int) = ((channel(color) * alpha + channel(backdrop) * under) / out).roundToInt()
        return Color.argb((out * 255).roundToInt(), mix(Color::red), mix(Color::green), mix(Color::blue))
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

    private fun isShadow(pixel: Int) = Color.alpha(pixel) > 20 && luminance(pixel) < 0.3f

    private fun luminance(pixel: Int) =
        (0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)) / 255f

    private companion object {
        const val LIST_X = 23
        const val LIST_Y = 60
        // 首列课程数小标签左端，避开中间的文字。
        const val CHIP_X = 11
        const val CHIP_Y = 39
        const val COLUMN_W = (280f - 12f - 24f) / 7f
    }
}
