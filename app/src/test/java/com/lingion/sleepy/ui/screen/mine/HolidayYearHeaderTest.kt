package com.lingion.sleepy.ui.screen.mine

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 年份行的不变量: 任何年份下三个元素的位置和宽度都不变, 边界年只置灰不换控件。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-mdpi", application = Application::class)
class HolidayYearHeaderTest {
    @get:Rule val compose = createComposeRule()

    private fun bounds(tag: String): Rect =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test fun classicHeaderKeepsGeometryAtYearBounds() = verifyHeader(UiStyle.Classic)

    @Test fun glassHeaderKeepsGeometryAtYearBounds() = verifyHeader(UiStyle.LiquidGlass)

    private fun verifyHeader(style: UiStyle) {
        var year by mutableStateOf(MIN)
        val changes = mutableListOf<Int>()
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalUiStyle provides style) {
                    GlassHost(enabled = style == UiStyle.LiquidGlass) {
                        HolidayYearHeader(year, MIN, MAX, { changes += it }, Modifier.testTag("header"))
                    }
                }
            }
        }
        var expected: List<Rect>? = null
        for (current in listOf(MIN, MIDDLE, MAX)) {
            compose.runOnIdle {
                year = current
                changes.clear()
            }
            compose.waitForIdle()
            val header = bounds("header")
            val value = bounds("holiday_year_value")
            val prev = bounds("holiday_year_prev")
            val next = bounds("holiday_year_next")
            val actual = listOf(value, prev, next)
            expected?.let { first ->
                first.zip(actual).forEach { (a, b) ->
                    assertEquals("$style $current: left", a.left, b.left, .5f)
                    assertEquals("$style $current: width", a.width, b.width, .5f)
                }
            }
            expected = expected ?: actual
            assertEquals("年份贴行首", header.left, value.left, .5f)
            assertTrue("年份在上一年之前", value.right <= prev.left + .5f)
            assertTrue("上一年在下一年之前", prev.right <= next.left + .5f)
            // 48dp 方槽内居中, 控件本身最多内缩 4dp
            assertTrue("按钮组贴行尾", header.right - next.right in -.5f..4.5f)

            compose.onNodeWithTag("holiday_year_prev").run {
                if (current == MIN) assertIsNotEnabled() else assertIsEnabled()
                performClick()
            }
            compose.onNodeWithTag("holiday_year_next").run {
                if (current == MAX) assertIsNotEnabled() else assertIsEnabled()
                performClick()
            }
            compose.runOnIdle {
                val wanted = listOfNotNull(
                    (current - 1).takeIf { current > MIN },
                    (current + 1).takeIf { current < MAX },
                )
                assertEquals("$style $current: 回调", wanted, changes)
            }
        }
    }

    private companion object {
        const val MIN = 2005
        const val MIDDLE = 2026
        const val MAX = 2049
    }
}
