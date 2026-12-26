package com.lingion.sleepy.ui.screen.mine

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.lingion.sleepy.ui.component.GridCardText
import com.lingion.sleepy.ui.component.GridEnvironment
import com.lingion.sleepy.ui.component.assertHeaderTextInside
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.util.AppPrefs
import com.lingion.sleepy.util.GridCardTextSpec
import com.lingion.sleepy.util.GridTextSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 「卡片文字」与节次栏尺寸: 滑杆落库、恢复默认、卡片文字真的移动。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp-port-xhdpi")
class GridAppearanceSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val sliders = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)

    @Before
    fun setUp() {
        context.getSharedPreferences("sleepy_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPrefs.clearMemoryCachesForTesting()
        GridEnvironment.last = null
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
            SleepyThemeProvider(darkTheme = false, themeKey = "default", content = content)
        }
    }

    private fun setSlider(index: Int, value: Float) {
        compose.onAllNodes(sliders)[index].performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        compose.waitForIdle()
    }

    @Test
    fun card_text_sliders_persist_in_order_and_reset_restores_defaults() {
        AppPrefs.setGridSubInfo(context, "room")
        show { GridTextSettingsScreen(onBack = {}) }
        assertEquals(8, compose.onAllNodes(sliders).fetchSemanticsNodes().size)
        // 每段依次为字号、行数、上下、左右; 先课程名后副信息
        listOf(1.2f, 3f, 0f, 0.25f, 0.8f, 1f, 0.5f, 1f).forEachIndexed(::setSlider)
        assertEquals(
            GridCardTextSpec(
                name = GridTextSpec(scale = 1.2f, maxLines = 3, x = 0.25f, y = 0f),
                sub = GridTextSpec(scale = 0.8f, maxLines = 1, x = 1f, y = 0.5f),
            ),
            AppPrefs.getGridCardText(context),
        )
        compose.onNodeWithTag("grid-text-reset").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(GridCardTextSpec(), AppPrefs.getGridCardText(context))
    }

    @Test
    fun hidden_sub_info_leaves_only_course_name_sliders() {
        AppPrefs.setGridSubInfo(context, "none")
        show { GridTextSettingsScreen(onBack = {}) }
        assertEquals(4, compose.onAllNodes(sliders).fetchSemanticsNodes().size)
    }

    @Test
    fun header_size_sliders_persist_and_reset_restores_defaults() {
        AppPrefs.setPeriodHeaderFontScale(context, 0.8f)
        AppPrefs.setPeriodHeaderWidthScale(context, 1.3f)
        show { PeriodHeaderSettingsScreen(onBack = {}) }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("header-size-reset"))
        compose.onNodeWithTag("header-size-reset").performClick()
        compose.waitForIdle()
        assertEquals(1f, AppPrefs.getPeriodHeaderFontScale(context), 0f)
        assertEquals(1f, AppPrefs.getPeriodHeaderWidthScale(context), 0f)
    }

    @Test
    fun header_style_options_share_one_size_and_stay_solid_under_liquid_glass() {
        AppPrefs.setUiStyle(context, UiStyle.LiquidGlass)
        val variant = mutableStateOf(0)
        var solid = Color.Unspecified
        show {
            solid = MaterialTheme.colorScheme.surfaceContainer
            key(variant.value) { PeriodHeaderSettingsScreen(onBack = {}) }
        }
        val styles = listOf("arabic", "chinese", "financial", "circled", "roman")
        listOf("legacy", "three_line").forEachIndexed { index, layout ->
            AppPrefs.setPeriodHeaderLayout(context, layout)
            AppPrefs.setPeriodHeaderShowX(context, true)
            compose.runOnIdle { variant.value = index + 1 }
            compose.waitForIdle()
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("header-style-roman"))
            for (prefix in listOf("header-style-", "header-style-card-")) {
                val sizes = styles.map { compose.onNodeWithTag(prefix + it, useUnmergedTree = true).fetchSemanticsNode().size }
                assertEquals("$layout $prefix $sizes", 1, sizes.toSet().size)
            }
            for (style in styles) {
                assertHeaderTextInside(
                    compose.onNodeWithTag("header-style-card-$style", useUnmergedTree = true).fetchSemanticsNode(),
                    "$layout $style",
                )
            }
            // 未选中项的底色就是主题实色, 没有叠玻璃材质
            val image = compose.onNodeWithTag("header-style-roman").captureToImage().toPixelMap()
            assertEquals(layout, solid.toArgb(), image[6, image.height / 2].toArgb())
        }
    }

    @Test
    fun card_text_moves_with_its_position() {
        val spec = mutableStateOf(GridCardTextSpec())
        show {
            Box(Modifier.size(80.dp, 120.dp)) {
                GridCardText(
                    name = "高数", sub = "A301",
                    nameStyle = MaterialTheme.typography.labelSmall, subStyle = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface, spec = spec.value,
                )
            }
        }
        fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        val before = bounds("高数")
        assertTrue(before.top < bounds("A301").top)

        spec.value = GridCardTextSpec(
            name = GridTextSpec(scale = 1f, maxLines = 6, x = 1f, y = 1f),
            sub = GridTextSpec(scale = 1f, maxLines = 2, x = 0f, y = 0f),
        )
        compose.waitForIdle()
        assertTrue(bounds("高数").left > before.left)
        assertTrue(bounds("A301").top < bounds("高数").top)
        assertEquals(120f, bounds("高数").bottom.value, 1f)
        assertEquals(0f, bounds("A301").top.value, 1f)
    }
}
