package com.lingion.sleepy.ui.component

import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.ProvideSleepyGlasmioTheme
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyTypography
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.ui.screen.mine.WidgetSettingsScreen
import com.lingion.sleepy.ui.screen.widget.WidgetEditAliasSection
import com.lingion.sleepy.ui.screen.widget.WidgetEditScope
import com.lingion.sleepy.ui.screen.widget.WidgetEditScrollSection
import io.github.neoruaa.glasmio.core.LocalGlassColors
import java.io.File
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
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h900dp-port-xhdpi")
class SettingsLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun page(width: Int = 360, scale: Float = 1f, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }, LocalDensity provides Density(LocalDensity.current.density, scale)) {
                SleepyThemeProvider(darkTheme = dark, themeKey = "default") {
                    Surface(Modifier.width(width.dp).testTag("settings-sample")) { content() }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun glassPage(width: Int = 320, scale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L }) {
                MaterialTheme(
                    colorScheme = lightColorScheme(
                        primary = Color(0xFF6750A4),
                        background = Color(0xFFFFFBFF),
                        surfaceContainer = Color(0xFFF0ECF6),
                        surfaceContainerHighest = Color(0xFFE3DDEB),
                        onSurface = Color(0xFF1D1B20),
                        onSurfaceVariant = Color(0xFF49454F),
                    ),
                    typography = SleepyTypography,
                ) {
                    CompositionLocalProvider(
                        LocalUiStyle provides UiStyle.LiquidGlass,
                        LocalDensity provides Density(LocalDensity.current.density, scale),
                    ) {
                        GlassHost(Modifier.width(width.dp).testTag("settings-sample")) {
                            ProvideSleepyGlasmioTheme { content() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun screenshot(name: String) {
        // Opt in with -PsettingsScreenshots=true; normal test runs only check layout and interaction.
        if (!System.getProperty("sleepy.test.settingsScreenshots", "false").toBoolean()) return
        val directory = File("build/reports/settings-layout").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use {
            assertTrue(compose.onNodeWithTag("settings-sample").captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun short_choices_stay_inline_and_selectable() {
        var selected = -1
        page {
            SettingsFlatCard("样式", options = listOf("贴底", "悬浮"), onSelect = { selected = it })
        }
        assertEquals(bounds("样式").center.y, bounds("贴底").center.y, 2f)
        assertTrue(bounds("样式").right < bounds("贴底").left)
        compose.onNodeWithText("悬浮").performClick()
        assertEquals(1, selected)
        screenshot("inline-light")
    }

    @Test fun long_title_moves_choices_below_without_compressing_title() {
        val title = "默认打开时优先显示的课表以及页面布局方式"
        val description = "选择启动时默认展示的课表视图"
        page(width = 320) {
            SettingsFlatCard(title, subtitle = description, options = listOf("周视图", "网格"))
        }
        assertTrue(bounds(title).bottom <= bounds("周视图").top)
        val option = compose.onNodeWithText("周视图").fetchSemanticsNode().boundsInRoot
        assertTrue(bounds(description).top - option.bottom >= with(compose.density) { 8.dp.toPx() })
        screenshot("wrapped-light")
    }

    @Test fun large_font_long_options_remain_readable_and_selectable() {
        var selected = -1
        val first = "按课程数量自动平衡"
        val second = "按每一天分别显示"
        page(width = 280, scale = 2f, dark = true) {
            SettingsFlatCard("两栏布局", options = listOf(first, second), onSelect = { selected = it })
        }
        assertTrue(bounds(first).bottom <= bounds(second).top)
        assertEquals(bounds("两栏布局").left, bounds(first).left, 1f)
        val container = compose.onNodeWithTag("settings-sample").fetchSemanticsNode().boundsInRoot
        assertTrue(bounds(second).right <= container.right)
        compose.onNodeWithText(second).performClick()
        assertEquals(1, selected)
        screenshot("large-font-dark")
    }

    @Test fun expanded_rows_align_with_card_heading_and_empty_description_has_no_height() {
        page {
            Column(verticalArrangement = Arrangement.spacedBy(SettingsLayout.cardGap)) {
                SettingsCard("显示设置", expanded = true, onToggle = {}) {
                    SettingToggleRow("显示日期", true, {}, subtitle = "在表头显示具体日期")
                    DisplayModeOption("普通模式", "", true, {})
                }
                Column(Modifier.testTag("without-description").padding(16.dp)) {
                    SettingToggleRow("第一项", false, {})
                }
                Column(Modifier.testTag("blank-description").padding(16.dp)) {
                    SettingToggleRow("第二项", false, {}, subtitle = "  ")
                }
            }
        }
        assertEquals(bounds("显示设置").left, bounds("显示日期").left, 1f)
        assertEquals(bounds("显示设置").left, bounds("普通模式").left, 1f)
        assertEquals(bounds("显示日期").left, bounds("在表头显示具体日期").left, 1f)
        assertEquals(
            compose.onNodeWithTag("without-description").fetchSemanticsNode().boundsInRoot.height,
            compose.onNodeWithTag("blank-description").fetchSemanticsNode().boundsInRoot.height, 1f,
        )
        screenshot("aligned-rows-light")
    }

    @Test fun expanded_weekday_preferences_render_as_seven_inset_rows() {
        val days = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        glassPage(width = 360) {
            Column {
                SettingsSectionTitle("课表")
                SettingsCard("显示星期", expanded = true, onToggle = {}) {
                    SettingsFooter("取消勾选的星期将在课表页和小组件中隐藏")
                    days.forEachIndexed { index, day ->
                        SettingToggleRow(day, checked = index < 5, onCheckedChange = {})
                    }
                }
            }
        }

        screenshot("glass-expanded-weekdays")
        val cardTitle = bounds("显示星期")
        val dayBounds = days.map(::bounds)
        assertTrue("星期项必须各占一行，不能叠在一起", dayBounds.zipWithNext().all { (top, bottom) ->
            top.bottom <= bottom.top
        })
        assertTrue("星期行必须按周一到周日的顺序排列", dayBounds.zipWithNext().all { (top, bottom) ->
            top.center.y < bottom.center.y
        })
        assertEquals("子项文字应与分组标题保持同一内容边线", cardTitle.left, dayBounds.first().left, 1f)
        assertTrue("展开内容应有七行的实际高度", dayBounds.last().bottom - dayBounds.first().top >= with(compose.density) { 7 * 40.dp.toPx() })

        val pixels = compose.onNodeWithTag("settings-sample").captureToImage().toPixelMap()
        val inset = with(compose.density) { 16.dp.roundToPx() }
        val separatorColor = Color(0xFFE6E6E6)
        var separatorRuns = 0
        var previousRowWasSeparator = false
        for (y in 0 until pixels.height) {
            val matchingPixels = (inset until pixels.width - inset)
                .count { x -> pixels[x, y] == separatorColor }
            val isSeparator = matchingPixels >= (pixels.width - 2 * inset) * 9 / 10
            if (isSeparator && !previousRowWasSeparator) separatorRuns++
            previousRowWasSeparator = isSeparator
        }
        assertTrue("七个星期行必须显示 Glasmio 的横向分隔线", separatorRuns >= 7)
    }

    @Test fun widget_advanced_toggle_aligns_with_the_adjacent_navigation_and_appearance_rows() {
        page { WidgetSettingsScreen() }
        val left = bounds("共享课表显示").left
        for (label in listOf("高级选项", "小组件竖排标点优化（实验）", "小组件统一课程底色")) {
            assertEquals(label, left, bounds(label).left, 1f)
        }
        screenshot("widget-advanced-material")
    }

    @Test fun widget_editor_options_use_one_card_inset_in_both_bare_and_padded_groups() {
        val scope = WidgetEditScope(widgetId = 1, currentBinding = null, availableTables = emptyList(), onSelectTable = {})
        page(width = 320, scale = 1.5f) {
            Column {
                WidgetEditAliasSection.Content(scope)
                WidgetEditScrollSection.Content(scope)
                SettingsGroupedList {
                    SettingsGroupedContent {
                        SettingToggleRow("内嵌开关", checked = false, onCheckedChange = {})
                    }
                }
            }
        }
        val card = compose.onNodeWithTag("settings-sample").fetchSemanticsNode().boundsInRoot
        val left = card.left + with(compose.density) { 16.dp.toPx() }
        for (label in listOf("课程名显示", "原名", "高级选项", "开启强制滚动（实验）？", "内嵌开关")) {
            assertEquals(label, left, bounds(label).left, 1f)
        }
    }

    @Test fun glass_settings_keep_sleepy_surface_hierarchy_and_wrap_long_labels() {
        val title = "默认打开的课表显示方式"
        val description = "选择启动时默认展示的课表视图"
        var selected = -1
        var groupFill = Color.Unspecified
        var dockFill = Color.Unspecified
        glassPage(width = 288) {
            dockFill = LocalGlassColors.current.container
            Column {
                SettingsSectionTitle("显示设置")
                Box(Modifier.testTag("settings-group")) {
                    SettingsFlatCard(
                        title = title,
                        subtitle = description,
                        options = listOf("周视图", "网格"),
                        selectedKey = selected.coerceAtLeast(0),
                        onSelect = { selected = it },
                    )
                }
                SettingsGroupedList {
                    groupFill = MaterialTheme.colorScheme.surfaceContainer
                    SettingToggleRow("底部设置项", checked = false, onCheckedChange = {})
                }
            }
        }
        assertEquals(Color(0xFFF0ECF6), groupFill)
        assertTrue("设置组应保留 Sleepy 色阶，与底部玻璃色块区分", groupFill != dockFill)
        assertTrue("长标题应自然换行", bounds(title).height > with(compose.density) { 20.dp.toPx() })
        assertTrue("说明应排在标题下方", bounds(title).bottom <= bounds(description).top)
        assertTrue(
            "选项控件应与说明留出呼吸间距",
            bounds("周视图").top - bounds(description).bottom >= with(compose.density) { 8.dp.toPx() },
        )
        val groupBounds = compose.onNodeWithTag("settings-group").fetchSemanticsNode().boundsInRoot
        val titleBounds = compose.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
        with(compose.density) {
            assertTrue(
                "标题不得被分组圆角裁切",
                titleBounds.left >= groupBounds.left.toDp() && titleBounds.right <= groupBounds.right.toDp(),
            )
        }
        compose.onNode(SemanticsMatcher("segmented control") {
            it.config.contains(SemanticsProperties.SelectableGroup)
        }, useUnmergedTree = true).performTouchInput {
            val target = Offset(width * .75f, centerY)
            down(target)
            up()
        }
        assertEquals(1, selected)
        screenshot("glass-settings-themed-long-label")
    }

    @Test fun glass_settings_large_text_grows_rows_without_clipping() {
        val title = "选择默认课表的显示方式"
        val subtitle = "此说明需要完整显示，并保持与选项之间的间距"
        glassPage(width = 280, scale = 1.8f) {
            SettingsGroupedList {
                SettingsFlatCard(
                    title = title,
                    subtitle = subtitle,
                    options = listOf("按课程数量自动平衡", "按每一天分别显示"),
                )
            }
        }
        val groupBounds = compose.onNodeWithTag("settings-sample").fetchSemanticsNode().boundsInRoot
        val titleVisible = bounds(title)
        val titleFull = compose.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val visibleTitleHeight = with(compose.density) { titleVisible.height.toDp() }
        assertEquals("标题完整可见，不被圆角或固定行高裁切", titleFull.bottom.value - titleFull.top.value, visibleTitleHeight.value, 1.dp.value)
        assertTrue("说明不得与标题重叠", titleVisible.bottom <= bounds(subtitle).top)
        assertTrue("设置文案保持在屏幕内容范围内", titleVisible.right <= groupBounds.right)
        screenshot("glass-settings-large-text")
    }

    @Test fun large_font_glasmio_section_titles_and_rows_grow_without_overlap() {
        val title = "这是一个需要在辅助功能字体大小下完整显示的设置项"
        val subtitle = "说明文字也必须随系统字体大小自然换行"
        glassPage(width = 300, scale = 2f) {
            Column {
                SettingsSectionTitle("应用设置")
                SettingsGroupedList {
                    SettingsListRow(
                        title = title,
                        subtitle = subtitle,
                        onClick = {},
                        modifier = Modifier.testTag("large-font-settings-row"),
                    )
                }
            }
        }
        val section = bounds("应用设置")
        val titleBounds = bounds(title)
        val subtitleBounds = bounds(subtitle)
        val row = compose.onNodeWithTag("large-font-settings-row").fetchSemanticsNode().boundsInRoot
        assertTrue("大字体分组标题不得覆盖第一行", section.bottom <= row.top)
        assertTrue("大字体设置标题不得与说明重叠", titleBounds.bottom <= subtitleBounds.top)
        assertTrue("大字体设置行应按内容自然增高", row.height > with(compose.density) { 68.dp.toPx() })
    }

    @Test fun glasmio_navigation_rows_keep_dividers_and_room_for_disclosure() {
        glassPage(width = 360) {
            Column {
                SettingsSectionTitle("课表管理")
                SettingsGroupedList {
                    SettingsListRow(
                        title = "所有课表",
                        leading = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.testTag("navigation-icon")) },
                        onClick = {},
                        showTopSeparator = false,
                        modifier = Modifier.testTag("navigation-row-first"),
                    )
                    SettingsListRow(
                        title = "作息表管理",
                        leading = { Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.testTag("navigation-icon")) },
                        onClick = {},
                        modifier = Modifier.testTag("navigation-row-second"),
                    )
                    SettingsListRow(
                        title = "节假日与调休",
                        leading = { Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.testTag("navigation-icon")) },
                        onClick = {},
                        modifier = Modifier.testTag("navigation-row-third"),
                    )
                }
            }
        }
        val first = compose.onNodeWithTag("navigation-row-first").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("navigation-row-second").fetchSemanticsNode().boundsInRoot
        val third = compose.onNodeWithTag("navigation-row-third").fetchSemanticsNode().boundsInRoot
        assertTrue("iOS 单行设置行至少保持 52dp", first.height >= with(compose.density) { 52.dp.toPx() })
        assertTrue("每个导航项应独立成行", first.center.y < second.center.y && second.center.y < third.center.y)
        assertEquals("课表管理的三行入口都必须保留前置图标", 3, compose.onAllNodesWithTag("navigation-icon", useUnmergedTree = true).fetchSemanticsNodes().size)

        val image = compose.onNodeWithTag("settings-sample").captureToImage().toPixelMap()
        val separator = Color(0xFFE6E6E6)
        val inset = with(compose.density) { 16.dp.roundToPx() }
        screenshot("glass-navigation-rows")
        val matching = ((second.top.toInt() - 2).coerceAtLeast(0)..(second.top.toInt() + 2).coerceAtMost(image.height - 1))
            .maxOf { y -> (inset until image.width - inset).count { x -> image[x, y] == separator } }
        assertTrue("分组行之间必须保留 Glasmio 发丝分隔线", matching >= image.width / 3)
    }

    @Test fun custom_group_content_stays_inside_the_rounded_surface_inset() {
        glassPage(width = 320) {
            Column {
                SettingsSectionTitle("提醒")
                Box(Modifier.testTag("inset-group")) {
                    SettingsGroupedList {
                        SettingsGroupedContent {
                            Text("权限与后台运行", modifier = Modifier.testTag("inset-label"))
                            Text("小组件作为参考，后台活动可能受到系统限制", modifier = Modifier.testTag("inset-description"))
                        }
                    }
                }
            }
        }
        val group = compose.onNodeWithTag("inset-group").fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithTag("inset-label").fetchSemanticsNode().boundsInRoot
        val description = compose.onNodeWithTag("inset-description").fetchSemanticsNode().boundsInRoot
        val inset = with(compose.density) { 16.dp.toPx() }
        assertTrue("标题应远离圆角左缘", label.left >= group.left + inset)
        assertTrue("说明应远离圆角左缘", description.left >= group.left + inset)
        assertTrue("标题应远离圆角右缘", label.right <= group.right - inset)
        assertTrue("说明应远离圆角右缘", description.right <= group.right - inset)
        assertTrue("复杂分组标题应远离上方圆角", label.top >= group.top + inset)
        assertTrue("复杂分组说明应远离下方圆角", description.bottom <= group.bottom - inset)
        assertTrue("长说明应自然换行而不覆盖相邻文字", label.bottom <= description.top)
        screenshot("glass-rich-content-inset")
    }

}
