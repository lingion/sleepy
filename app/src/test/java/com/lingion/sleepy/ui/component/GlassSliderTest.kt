package com.lingion.sleepy.ui.component

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.liquidglass.*
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.GlassRangeSlider
import com.lingion.sleepy.ui.component.liquidglass.GlassSlider
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class GlassSliderTest {
    @get:Rule val compose = createComposeRule()
    private val style = mutableStateOf(UiStyle.LiquidGlass)
    private val rtl = mutableStateOf(false)
    private val enabled = mutableStateOf(true)
    private val value = mutableFloatStateOf(.4f)
    private val range = mutableStateOf(2f..7f)
    private val ticks = mutableListOf<Int>()
    private var commits = 0
    private var updates = 0

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        val context = LocalContext.current
        val view = remember {
            object : View(context) {
                override fun performHapticFeedback(feedbackConstant: Int, flags: Int): Boolean {
                    ticks += feedbackConstant
                    return true
                }
            }
        }
        SleepyThemeProvider(darkTheme = false, themeKey = "default") {
            CompositionLocalProvider(
                LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                LocalUiStyle provides style.value, LocalView provides view,
                LocalLayoutDirection provides if (rtl.value) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) { GlassHost { content() } }
        }
    }

    private fun showSingle() = show {
        Box(Modifier.padding(32.dp)) {
            GlassSlider(value.floatValue, { value.floatValue = it }, Modifier.width(280.dp).testTag("slider"),
                enabled.value, steps = 9, onValueChangeFinished = { commits++ }, initialValue = .4f, ghostTag = "ghost")
        }
    }

    private fun showRange(domain: ClosedFloatingPointRange<Float> = 1f..10f, steps: Int = 8) = show {
        GlassRangeSlider(range.value, { range.value = it; updates++ },
            Modifier.width(280.dp).testTag("slider"), domain, steps)
    }

    private val slider get() = compose.onNodeWithTag("slider")
    private val startThumb get() = compose.onNodeWithTag("glass-slider-start")
    private val endThumb get() = compose.onNodeWithTag("glass-slider-end")
    private fun SemanticsNodeInteraction.setProgress(target: Float, accepted: Boolean = true) =
        performSemanticsAction(SemanticsActions.SetProgress) { assertEquals(accepted, it(target)) }
    private fun tap(fraction: Float) = slider.performTouchInput { click(Offset(width * fraction, centerY)) }
    private fun expect(expected: Float, commitCount: Int) = compose.runOnIdle {
        assertEquals(expected, value.floatValue, .001f)
        assertEquals(commitCount, commits)
    }

    @Test fun glassSliderSnapsCommitsOnceAndHonorsGhostCancelDisabledAndRtl() {
        showSingle()
        val half = endThumb.fetchSemanticsNode().boundsInRoot.width / 2f
        fun tapValue(fraction: Float) = slider.performTouchInput {
            click(Offset(half + (width - half * 2) * fraction, centerY))
        }
        tapValue(.8f)
        expect(.8f, 1)
        compose.onNodeWithTag("ghost").assertExists()
        endThumb.setProgress(.4f)
        expect(.4f, 2)
        compose.onNodeWithTag("ghost").assertDoesNotExist()

        slider.performTouchInput {
            down(Offset(width * .4f, centerY)); moveTo(Offset(width * .8f, centerY), 200); cancel()
        }
        compose.runOnIdle {
            assertTrue("移动过程照常上报", value.floatValue > .4f)
            assertEquals("系统取消不算提交", 2, commits)
            rtl.value = true
        }
        tapValue(.8f)
        expect(.2f, 3)

        compose.runOnIdle { enabled.value = false }
        tapValue(.2f)
        endThumb.assertIsNotEnabled().setProgress(.8f, accepted = false)
        expect(.2f, 3)
    }

    @Test fun heldThumbGrowsAroundItsCenterAndSettlesBack() {
        showSingle()
        fun box() = endThumb.getUnclippedBoundsInRoot()
        fun assertSize(name: String, width: Float, height: Float) = box().let {
            assertEquals("$name width", width, (it.right - it.left).value, 1f)
            assertEquals("$name height", height, (it.bottom - it.top).value, 1f)
        }
        assertSize("rest", 37f, 24f)
        val center = box().let { (it.left + it.right).value / 2 }
        endThumb.performTouchInput { down(this.center) }
        compose.waitForIdle()
        assertSize("held", 57.35f, 37.2f)
        assertEquals(center, box().let { (it.left + it.right).value / 2 }, 1f)
        endThumb.performTouchInput { up() }
        compose.waitForIdle()
        assertSize("settled", 37f, 24f)
    }

    @Test fun roundedControlledUpdatesDoNotCancelContinuousDragInEitherStyle() {
        show {
            key(style.value) {
                GlassSlider(value.floatValue, { value.floatValue = it.roundToInt().toFloat() },
                    Modifier.width(280.dp).testTag("slider"), valueRange = 0f..100f,
                    // 玻璃连续取值, 父级取整写回的值与上报值不同, 不能因此中断拖动。
                    steps = if (style.value == UiStyle.Classic) 99 else 0,
                    onValueChangeFinished = { commits++ })
            }
        }
        for (current in UiStyle.entries) {
            compose.runOnIdle { style.value = current; value.floatValue = 100f; commits = 0 }
            slider.performTouchInput { down(Offset(width - 12.dp.toPx(), centerY)) }
            slider.performTouchInput { moveTo(Offset(width * .6f, centerY), 200) }
            val first = compose.runOnIdle { value.floatValue }
            assertTrue("$current 首次移动: $first", first < 100f)
            slider.performTouchInput { moveTo(Offset(width * .5f, centerY), 400); up() }
            compose.runOnIdle {
                assertTrue("$current 第二次移动仍属同一手势", value.floatValue < first)
                if (current == UiStyle.Classic) assertEquals("$current", 50f, value.floatValue, .001f)
                assertEquals("$current", 1, commits)
            }
        }
    }

    @Test fun classicSliderFollowsStateTicksAcrossStepsAndStaysSilentWhenDisabled() {
        style.value = UiStyle.Classic
        showSingle()
        fun assertProgress(expected: Float) = slider.assert(SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(expected, 0f..1f, 9)))
        compose.runOnIdle { value.floatValue = .8f }
        assertProgress(.8f)
        expect(.8f, 0)
        slider.setProgress(.4f)
        assertProgress(.4f)
        expect(.4f, 1)

        ticks.clear()
        slider.performTouchInput {
            down(Offset(2.dp.toPx() + (width - 4.dp.toPx()) * .4f, centerY))
            repeat(6) { moveBy(Offset((width - 4.dp.toPx()) * .05f, 0f)) }
        }
        compose.runOnIdle { assertTrue("按下加跨三档至少四次微振: $ticks", ticks.size >= 4) }
        slider.performTouchInput { up() }
        expect(.7f, 2)

        compose.runOnIdle { enabled.value = false; ticks.clear() }
        slider.performTouchInput {
            down(Offset(width * .7f, centerY)); moveTo(Offset(width * .4f, centerY), 200); up()
        }
        expect(.7f, 2)
        assertTrue("$ticks", ticks.isEmpty())
    }

    @Test fun rangeAccessibilityExposesFullDomainStepsAndThumbsCannotCross() {
        showRange(1f..20f, 18)
        fun info(node: SemanticsNodeInteraction) =
            node.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(ProgressBarRangeInfo(2f, 1f..7f, 5), info(startThumb))
        startThumb.setProgress(3f)
        compose.runOnIdle { assertEquals(3f..7f, range.value) }
        assertEquals(ProgressBarRangeInfo(7f, 3f..20f, 16), info(endThumb))
        endThumb.setProgress(6f)
        compose.runOnIdle { assertEquals(3f..6f, range.value) }
        endThumb.setProgress(6f, accepted = false)
        startThumb.setProgress(3.1f, accepted = false)
        compose.runOnIdle { assertEquals("未变化的值不上报", 2, updates) }

        startThumb.setProgress(9f)
        compose.runOnIdle { assertEquals(6f..6f, range.value) }
        endThumb.setProgress(1f, accepted = false)
        compose.runOnIdle { assertEquals(6f..6f, range.value) }
    }

    @Test fun rangeTouchSeparatesCoincidentThumbsAndYieldsToExternalUpdates() {
        val steps = mutableIntStateOf(0)
        show {
            GlassRangeSlider(range.value, { range.value = it; updates++ },
                Modifier.width(280.dp).testTag("slider"), 0f..10f, steps.intValue)
        }
        for (mirrored in listOf(false, true)) {
            compose.runOnIdle { rtl.value = mirrored; range.value = 5f..5f; updates = 0 }
            tap(if (mirrored) .9f else .1f)
            compose.runOnIdle {
                assertTrue("rtl=$mirrored ${range.value}", range.value.start < 2f && range.value.endInclusive == 5f)
                assertEquals(1, updates)
                range.value = 5f..5f
            }
            tap(if (mirrored) .1f else .9f)
            compose.runOnIdle {
                assertTrue("rtl=$mirrored ${range.value}", range.value.start == 5f && range.value.endInclusive > 8f)
                assertEquals(2, updates)
            }
        }

        compose.runOnIdle { rtl.value = false; steps.intValue = 9; range.value = 5f..5f }
        fun dragFromMiddle(target: Float) = slider.performTouchInput {
            down(center); moveTo(Offset(width * target, centerY), 200); up()
        }
        dragFromMiddle(.1f)
        compose.runOnIdle { assertTrue("${range.value}", range.value.start <= 2f && range.value.endInclusive == 5f) }
        dragFromMiddle(.9f)
        compose.runOnIdle { assertTrue("${range.value}", range.value.start <= 2f && range.value.endInclusive >= 8f) }

        // 拖动期间另一端被外部改写: 本次手势到此为止, 不得用旧值盖回去。
        compose.runOnIdle { range.value = 2f..7f }
        slider.performTouchInput { down(Offset(width * .7f, centerY)) }
        slider.performTouchInput { moveTo(Offset(width * .6f, centerY), 200) }
        compose.runOnIdle { range.value = 3f..range.value.endInclusive; updates = 0 }
        slider.performTouchInput { moveTo(Offset(width * .5f, centerY), 400); up() }
        compose.runOnIdle {
            assertEquals(3f, range.value.start, 0f)
            assertEquals(0, updates)
        }
    }

    @Test fun hueSliderCommitsOnReleaseAndShowsItsOriginalHue() {
        var hue by mutableFloatStateOf(180f)
        var delivered = 0f
        val baseline = mutableStateOf<Float?>(180f)
        val controlled = mutableStateOf(true)
        val commitsDuringDrag = mutableListOf<Int>()
        val committed = mutableListOf<Float>()
        style.value = UiStyle.Classic
        show {
            HueSlider(hue, {
                delivered = it
                commitsDuringDrag += committed.size
                if (controlled.value) hue = it
            }, Modifier.fillMaxWidth().height(48.dp).testTag("slider"),
                onHueCommit = { committed += it }, initialHue = baseline.value)
        }
        fun ghost() = compose.onAllNodesWithTag("hue-ghost", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        fun drag(target: Float) {
            committed.clear(); commitsDuringDrag.clear()
            slider.performTouchInput {
                val from = hue / 360f * width
                down(Offset(from, centerY))
                repeat(6) { moveBy(Offset((target / 360f * width - from) / 6f, 0f)) }
                up()
            }
            compose.runOnIdle {
                assertEquals(target, hue, .01f)
                assertTrue("拖动中不提交", commitsDuringDrag.isNotEmpty() && commitsDuringDrag.all { it == 0 })
                assertEquals(1, committed.size)
            }
        }
        assertFalse("基线等于现值", ghost())
        drag(300f)
        assertTrue("拖离基线", ghost())
        drag(180.4f)
        assertFalse("回到半度容差内", ghost())
        compose.runOnIdle { baseline.value = null }
        drag(300f)
        assertFalse("没有基线", ghost())

        // 父级还没重绘时松手, 提交的也必须是刚送出的值。
        compose.runOnIdle { style.value = UiStyle.LiquidGlass; hue = 0f; controlled.value = false; committed.clear() }
        tap(.8f)
        compose.runOnIdle {
            assertTrue(delivered > 250f)
            assertEquals(listOf(delivered), committed)
        }
    }

    @Test fun classicSlidersKeepNativeMaterialPixelsInsideAGlassHost() {
        style.value = UiStyle.Classic
        show {
            Column(Modifier.width(280.dp)) {
                GlassSlider(.4f, {}, Modifier.testTag("single-app"), steps = 9)
                Slider(remember { SliderState(.4f, steps = 9) }, {}, Modifier.testTag("single-native"))
                GlassRangeSlider(.2f.. .8f, {}, Modifier.testTag("range-app"), 0f..1f, 9)
                RangeSlider(remember { RangeSliderState(.2f, .8f, steps = 9) }, {}, Modifier.testTag("range-native"))
            }
        }
        for (kind in listOf("single", "range")) {
            assertTrue(kind, image("$kind-app").sameAs(image("$kind-native")))
        }
    }

    private fun image(tag: String) = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()

    @Test fun originalValueMarkerAlignsWithTheMaterialThumbAcrossStopsAndEndpoints() {
        class Case(val value: Float, val domain: ClosedFloatingPointRange<Float>, val steps: Int) {
            override fun toString() = "$value in $domain steps=$steps"
        }
        val cases = listOf(Case(4f, 4f..20f, 0), Case(12f, 4f..20f, 0), Case(-1f, -1f..1f, 19),
            Case(-.6f, -1f..1f, 19), Case(1f, -1f..1f, 19), Case(1f, .7f..1.3f, 11))
        val selected = mutableStateOf(cases.first())
        style.value = UiStyle.Classic
        show {
            val case = selected.value
            val away = if (case.value == case.domain.start) case.domain.endInclusive else case.domain.start
            key(case) {
                Column {
                    for ((tag, current, initial) in listOf(Triple("thumb", case.value, null),
                        Triple("plain", away, null), Triple("marked", away, case.value))) {
                        Box(Modifier.size(360.dp, 48.dp).testTag(tag)) {
                            GlassSlider(current, {}, Modifier.fillMaxWidth(), valueRange = case.domain,
                                steps = case.steps, initialValue = initial)
                        }
                    }
                }
            }
        }
        for (case in cases) {
            compose.runOnIdle { selected.value = case }
            val thumb = image("thumb")
            val plain = image("plain")
            val marked = image("marked")
            val y = 12 // xhdpi 下这一行穿过 44dp 的滑块手柄, 又在 16dp 轨道之上。
            val background = thumb.getPixel(thumb.width / 4, 1)
            val thumbColumns = (0 until thumb.width).filter { thumb.getPixel(it, y) != background }
            val markerColumns = (0 until plain.width).filter { marked.getPixel(it, y) != plain.getPixel(it, y) }
            assertTrue("$case 缺手柄或标记", thumbColumns.isNotEmpty() && markerColumns.isNotEmpty())
            assertEquals("$case", (thumbColumns.first() + thumbColumns.last()) / 2f,
                (markerColumns.first() + markerColumns.last()) / 2f, 2f)
        }
    }
}
