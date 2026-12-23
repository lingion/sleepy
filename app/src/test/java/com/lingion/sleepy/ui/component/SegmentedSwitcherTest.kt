package com.lingion.sleepy.ui.component

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h900dp-mdpi")
class SegmentedSwitcherTest {
    @get:Rule val compose = createComposeRule()
    private val options = mutableStateOf(listOf(SegmentOption(0, "Grid"), SegmentOption(1, "Week"), SegmentOption(2, "Day")))
    private val selected = mutableIntStateOf(0)
    private val accept = mutableStateOf(true)
    private val direction = mutableStateOf(LayoutDirection.Ltr)
    private val fontScale = mutableStateOf(1f)
    private val minHeight = mutableStateOf<Dp?>(null)
    private val changes = mutableListOf<Int>()
    private val ticks = mutableListOf<Int>()

    private fun show(style: UiStyle = UiStyle.LiquidGlass) = compose.setContent {
        val context = LocalContext.current
        val view = remember {
            object : View(context) {
                override fun performHapticFeedback(feedbackConstant: Int, flags: Int): Boolean {
                    ticks += feedbackConstant
                    return true
                }
            }
        }
        MaterialTheme {
            CompositionLocalProvider(
                LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                LocalUiStyle provides style, LocalLayoutDirection provides direction.value,
                LocalDensity provides Density(1f, fontScale.value), LocalView provides view,
            ) {
                GlassHost {
                    Box(Modifier.padding(20.dp)) {
                        SegmentedSwitcher(options.value, selected.intValue,
                            { changes += it; if (accept.value) selected.intValue = it },
                            Modifier.width(300.dp).then(minHeight.value?.let { Modifier.height(it) } ?: Modifier).testTag("tabs"))
                    }
                }
            }
        }
    }

    private val tabs get() = compose.onNodeWithTag("tabs")
    private fun TouchInjectionScope.segment(index: Int) =
        Offset(width * (index + .5f) / options.value.size, centerY)
    private fun drag(from: Int, to: Int, millis: Long = 300) =
        tabs.performTouchInput { swipe(segment(from), segment(to), millis) }
    private fun expect(selection: Int, vararg expected: Int) = compose.runOnIdle {
        assertEquals(expected.toList(), changes)
        assertEquals(selection, selected.intValue)
        changes.clear()
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
    private fun height(tag: String) = bounds(tag).let { (it.bottom - it.top).value }

    @Test fun glassDragCommitsOnceOnReleaseAndHandlesCancelRejectionAndRtl() {
        show()
        tabs.performTouchInput { down(segment(0)); moveTo(segment(2), 250) }
        expect(0)
        tabs.performTouchInput { up() }
        expect(2, 2)

        tabs.performTouchInput { down(segment(2)); moveTo(segment(0), 250); cancel() }
        expect(2)

        // 从未选中的分段起拖不算选择。
        drag(1, 0)
        expect(2)

        compose.runOnIdle { accept.value = false }
        repeat(2) { drag(2, 1); compose.waitForIdle() }
        expect(2, 1, 1)

        compose.runOnIdle { accept.value = true; direction.value = LayoutDirection.Rtl }
        drag(0, 2) // RTL 下最左侧是第 3 项
        expect(0, 0)
    }

    @Test fun quickTapsAndDragsWorkWhileThePreviousLensIsStillMoving() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun tap(index: Int) {
            tabs.performTouchInput { down(segment(index)); advanceEventTime(16); up() }
            compose.runOnIdle { assertEquals(index, selected.intValue) }
            // 只把新选中态送进组合, 不等弹簧停下。
            compose.mainClock.advanceTimeByFrame()
            compose.runOnIdle { }
        }
        for (index in listOf(1, 0, 1)) tap(index)
        drag(1, 0, millis = 64)
        expect(0, 1, 0, 1, 0)
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { }
        drag(0, 1, millis = 64)
        expect(1, 1)
    }

    @Test fun classicTapsWithoutDraggingAndOptionsMayDisappearAndReturn() {
        show(UiStyle.Classic)
        val before = bounds("tabs")
        drag(0, 2)
        expect(0)
        assertEquals(before, bounds("tabs"))

        val original = options.value
        compose.runOnIdle { options.value = emptyList() }
        tabs.assertDoesNotExist()
        compose.runOnIdle { options.value = original }
        compose.onNodeWithText("Week").performTouchInput { click() }
        expect(1, 1)
    }

    @Test fun trackAndLensFollowLargeTextBadgesAndATallerCaller() {
        show()
        assertEquals(48f, height("tabs"), .5f)
        assertEquals(32f, height("segment-track"), .5f)
        assertEquals(28f, height("segment-thumb"), .5f)
        assertTextFits("Grid")

        compose.runOnIdle {
            fontScale.value = 2f
            options.value = listOf(SegmentOption(0, "Time", "New\nPreview\nMode"), SegmentOption(1, "Week"))
        }
        val track = height("segment-track")
        assertTrue("$track", track > 48f)
        assertEquals("触摸区必须包住整个轨道", track, height("tabs"), .5f)
        assertEquals("静止透镜跟随轨道增高", track - 4f, height("segment-thumb"), .5f)
        for (text in listOf("Time", "Week", "New\nPreview\nMode")) assertTextFits(text)

        compose.runOnIdle {
            options.value = listOf(SegmentOption(0, "Time"), SegmentOption(1, "Week"))
            minHeight.value = 80.dp
        }
        assertEquals(80f, height("tabs"), .5f)
        val outer = bounds("tabs")
        val inner = bounds("segment-track")
        assertTrue(height("segment-track") > 32f)
        assertEquals((outer.top + outer.bottom).value / 2, (inner.top + inner.bottom).value / 2, .5f)
        assertTextFits("Time")
    }

    /** 逐字检查墨迹: Text 会把盒子收窄到最宽一行, 只看宽度会误报。 */
    private fun assertTextFits(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        text.forEachIndexed { index, character ->
            if (character.isWhitespace()) return@forEachIndexed
            val glyph = layout.getBoundingBox(index)
            assertTrue("$text[$index] escapes ${layout.size}: $glyph",
                glyph.left >= -.5f && glyph.right <= layout.size.width + .5f &&
                    glyph.top >= -.5f && glyph.bottom <= layout.size.height + .5f)
        }
        assertTrue(layout.size.height + 1f >= layout.multiParagraph.height)
    }

    @Test fun heldLensRisesOverBothTrackEdgesTicksAcrossSegmentsAndLowersContinuously() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun advance(ms: Int) = repeat(ms / 16) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        val resting = bounds("segment-thumb")
        tabs.performTouchInput { down(segment(0)) }
        compose.runOnIdle { }
        advance(160)
        assertTrue("160ms 时仍在上升", height("segment-thumb") in 40f..49.5f)
        advance(800)
        val held = bounds("segment-thumb")
        val track = bounds("segment-track")
        assertEquals(44f, height("segment-thumb"), 1f)
        assertTrue("$held / $track", held.top < track.top && held.bottom > track.bottom)
        assertEquals((resting.left + resting.right).value / 2, (held.left + held.right).value / 2, 1f)
        assertEquals((resting.top + resting.bottom).value / 2, (held.top + held.bottom).value / 2, 1f)

        tabs.performTouchInput { up() }
        advance(80)
        assertTrue("松手后立即连续下降", height("segment-thumb") in 28f..43f)
        advance(1504)
        assertEquals(28f, height("segment-thumb"), 1f)

        ticks.clear()
        tabs.performTouchInput {
            down(segment(0)); moveTo(segment(1), 200); moveTo(segment(2), 200)
        }
        compose.runOnIdle { assertTrue("按下与两次跨段都要有触感: $ticks", ticks.size >= 3) }
        tabs.performTouchInput { up() }
    }
}
