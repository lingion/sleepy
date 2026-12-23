package com.lingion.sleepy.ui.screen.mine

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.util.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 「显示设置」滑杆: 残影标出进页时的值, 松手落库后仍在, 拖回原值或离页重进才消失。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class DisplaySliderGhostPipelineTest {

    @get:Rule val compose = createComposeRule()


    /** 文档序第 0 条滑杆 = gridScale。默认 conflictStyle="rail" → 页面恰有四条
     *  (gridScale/weekScale/cornerRatio + 导轨内缩), 计数断言防布局漂移后静默拿错目标。 */
    @OptIn(ExperimentalTestApi::class)
    private fun gridScaleSlider() = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
    ).apply { assertEquals("载体页面必须恰有四条滑杆 (三缩放 + rail inset)", 4, fetchSemanticsNodes().size) }[0]


    /** gridScale 现值 (语义读数, 免靠 locale 文案)。 */
    private fun currentGridScale(): Float =
        gridScaleSlider().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    private fun ghostExists(): Boolean =
        compose.onAllNodesWithTag("display-slider-ghost", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** 第 0 条仍是 Material gridScale，按默认4dp handle的真实行程分步横移。 */
    private fun dragTo(targetValue: Float) {
        val slider = gridScaleSlider()
        val railWidth = slider.fetchSemanticsNode().boundsInRoot.width - 4f * 2f
        val delta = (targetValue - currentGridScale()) / .6f * railWidth
        val startX = 2f * compose.density.density + railWidth * (currentGridScale() - .7f) / .6f
        slider.performTouchInput {
            down(Offset(startX, centerY))
            repeat(6) { moveBy(Offset(delta / 6f, 0f)) }
            up()
        }
        compose.waitForIdle()
    }

    @Test fun ghostMarksThePageEntryValueUntilReturnOrReentry() {
        val shown = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                if (shown.value) ScheduleDisplayContent(modifier = Modifier.fillMaxSize().padding(16.dp))
            }
        }
        assertFalse("进页时没有残影", ghostExists())
        dragTo(1.12f) // 落在 [1.1, 1.15) 内
        assertTrue("拖动必须真的改值", currentGridScale() != 1.0f)
        assertEquals("松手已落库", currentGridScale(), AppPrefs.getGridScale(ApplicationProvider.getApplicationContext()), 0f)
        assertTrue("落库后残影仍标着进页时的值", ghostExists())
        dragTo(1.02f) // 落在 [1.0, 1.05) 内, 吸附回 1.0
        assertEquals(1.0f, currentGridScale(), 0f)
        assertFalse("拖回原值残影消失", ghostExists())

        dragTo(1.12f)
        val persisted = currentGridScale()
        shown.value = false
        compose.waitForIdle()
        shown.value = true
        compose.waitForIdle()
        assertEquals(persisted, currentGridScale(), 0f)
        assertFalse("重进后以当前值为准", ghostExists())
    }
}
