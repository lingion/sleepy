package com.lingion.sleepy.golden

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.lingion.sleepy.data.jw.JwSchoolInfo
import com.lingion.sleepy.data.jw.SchoolLocationState
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.SleepyGlasmioPageHost
import com.lingion.sleepy.ui.screen.imports.PossibleSchoolsCard
import com.lingion.sleepy.ui.screen.imports.SchoolSelectScreen
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 导入流程的学校选择页: 经典样式比像素基线, 同一页切到玻璃样式后查背板结构与搜索。
 * 目录来自 assets 的 schools.json, 定位状态保持 Idle。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rUS-w360dp-h640dp-port-xhdpi")
class SchoolSelectGoldenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun classicPickerMatchesGoldenAndGlassPickerKeepsBackplateAndSearch() {
        val glass = mutableStateOf(false)
        val imported = mutableListOf<String>()
        val diagnosed = mutableListOf<String>()
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                if (glass.value) {
                    CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                        GlassHost(Modifier.fillMaxSize()) {
                            SleepyGlasmioPageHost {
                                SchoolSelectScreen(
                                    onSchoolSelected = { imported += it.name },
                                    onBack = {},
                                    onDiagnoseSchool = { diagnosed += it.name },
                                )
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize()) { SchoolSelectScreen(onSchoolSelected = {}, onBack = {}) }
                }
            }
        }
        // IO 目录加载不属于 Compose 的 idle 判据；必须等真实学校行出现再截图。
        awaitSchools()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        GoldenCompare.assertGolden(bitmap, "school_select_light.png")
        bitmap.recycle()

        compose.runOnIdle { glass.value = true }
        awaitSchools()
        assertTrue(compose.onAllNodesWithTag("school_possible_backplate").fetchSemanticsNodes().isNotEmpty())
        val backplate = compose.onNodeWithTag("school_possible_backplate").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithTag("school_possible_title").fetchSemanticsNode().boundsInRoot
        val summary = compose.onNodeWithTag("school_possible_summary").fetchSemanticsNode().boundsInRoot
        assertTrue("可能的学校标题必须在同一块玻璃背板内", backplate.contains(title.center))
        assertTrue("定位状态说明必须在同一块玻璃背板内", backplate.contains(summary.center))
        assertTrue("状态说明应与标题左对齐", kotlin.math.abs(summary.left - title.left) <= 1f)
        assertTrue("两行文字应紧凑排列", summary.center.y - title.center.y < 48f)
        assertTrue("未定位时背板保持紧凑", backplate.height < 320f)
        compose.onAllNodesWithTag("school_locate").fetchSemanticsNodes().firstOrNull()?.let { locate ->
            assertTrue("定位按钮必须位于可能学校玻璃背板内", backplate.contains(locate.boundsInRoot.center))
            assertTrue("定位按钮应靠背板右侧", locate.boundsInRoot.center.x >= backplate.center.x)
            assertTrue("定位按钮必须与标题处于同一首行", locate.boundsInRoot.center.y <= title.center.y + title.height)
        }
        compose.onNodeWithTag("school_search").performTextInput("哈尔滨工程大学")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("school_diagnose", useUnmergedTree = true).fetchSemanticsNodes().size == 1
        }
        val diagnose = compose.onNodeWithTag("school_diagnose", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val arrow = compose.onAllNodesWithTag("settings-disclosure", useUnmergedTree = true).fetchSemanticsNodes()
            .single { diagnose.top <= it.boundsInRoot.center.y && it.boundsInRoot.center.y <= diagnose.bottom }.boundsInRoot
        assertTrue("排错按钮必须在向右箭头的左边", diagnose.right <= arrow.left)
        compose.onNodeWithTag("school_diagnose").performClick()
        compose.runOnIdle {
            assertEquals("点排错按钮只进入排错", listOf("哈尔滨工程大学"), diagnosed)
            assertEquals("点排错按钮不能触发导入", emptyList<String>(), imported)
        }
        compose.onNodeWithTag("school_item").performClick()
        compose.runOnIdle {
            assertEquals("点整行仍是导入", listOf("哈尔滨工程大学"), imported)
            assertEquals(1, diagnosed.size)
        }
    }

    private fun awaitSchools() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("school_item").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-port-xhdpi")
    fun readyLocationKeepsActionsVisibleClickableAndSchoolRowsScrollableInsideBackplate() {
        var permissionSettingsClicks = 0
        var locateClicks = 0
        val schools = (1..16).map { index ->
            JwSchoolInfo(
                sortKey = "S$index",
                name = "测试学校$index",
                url = "https://school$index.example.edu.cn",
                cities = listOf("北京"),
                catalogId = "school-$index",
            )
        }
        compose.setContent {
            SleepyThemeProvider(darkTheme = false, themeKey = "default") {
                CompositionLocalProvider(LocalUiStyle provides UiStyle.LiquidGlass) {
                    GlassHost(Modifier.fillMaxSize()) {
                        SleepyGlasmioPageHost {
                            PossibleSchoolsCard(
                                state = SchoolLocationState.Ready("北京"),
                                schools = schools,
                                isLoadingSchools = false,
                                onLocate = { locateClicks++ },
                                onPermissionSettings = { permissionSettingsClicks++ },
                                onSchoolSelected = {},
                            )
                        }
                    }
                }
            }
        }

        compose.onNodeWithTag("school_locate").performClick()
        compose.onNodeWithTag("school_permission_settings").assertExists().performClick()
        compose.onNodeWithTag("school_recommended_expand").assertExists().performClick()
        compose.waitForIdle()

        assertEquals("Ready 状态仍可重新定位", 1, locateClicks)
        assertEquals("权限设置入口可点击", 1, permissionSettingsClicks)

        val backplate = compose.onNodeWithTag("school_possible_backplate").fetchSemanticsNode().boundsInRoot
        val listBounds = compose.onNodeWithTag("school_possible_list").fetchSemanticsNode().boundsInRoot
        val expandBounds = compose.onNodeWithTag("school_recommended_expand").fetchSemanticsNode().boundsInRoot
        val permissionBounds = compose.onNodeWithTag("school_permission_settings").fetchSemanticsNode().boundsInRoot
        assertTrue("学校滚动视口必须限制在背板内部", backplate.contains(listBounds.center))
        assertTrue("展开控制必须留在背板内部可见", backplate.contains(expandBounds.center))
        assertTrue("权限设置必须留在背板内部可见", backplate.contains(permissionBounds.center))
        assertTrue("背板应在滚动容器约束内，而非随目录无限延伸: ${backplate.height}px", backplate.height <= 1_450f)

        compose.onNodeWithTag("school_possible_list").performScrollToIndex(15)
        compose.onNodeWithText("测试学校16").assertExists()
        compose.onNodeWithTag("school_permission_settings").performClick()
        assertEquals("滚动列表不会盖住背板底部权限操作", 2, permissionSettingsClicks)
    }
}
