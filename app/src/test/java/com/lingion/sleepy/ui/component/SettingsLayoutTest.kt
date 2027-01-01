package com.lingion.sleepy.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.lingion.sleepy.ui.component.liquidglass.GlassHost
import com.lingion.sleepy.ui.component.liquidglass.LocalDockInputTimeNanos
import com.lingion.sleepy.ui.component.liquidglass.ProvideSleepyGlasmioTheme
import com.lingion.sleepy.ui.screen.mine.ReminderCard
import com.lingion.sleepy.ui.screen.mine.ReminderHeaderRow
import com.lingion.sleepy.ui.screen.mine.ReminderTimeRow
import com.lingion.sleepy.ui.screen.mine.ReminderReliabilityCard
import com.lingion.sleepy.ui.screen.mine.WeekDisplaySettings
import com.lingion.sleepy.ui.screen.mine.WidgetSettingsScreen
import com.lingion.sleepy.ui.screen.widget.WidgetEditAliasSection
import com.lingion.sleepy.ui.screen.widget.WidgetEditScope
import com.lingion.sleepy.ui.screen.widget.WidgetEditScrollSection
import com.lingion.sleepy.ui.theme.LocalUiStyle
import com.lingion.sleepy.ui.theme.SleepyThemeProvider
import com.lingion.sleepy.ui.theme.UiStyle
import com.lingion.sleepy.widget.notification.BackgroundReliabilitySnapshot
import com.lingion.sleepy.widget.notification.LiveCardVendor
import com.lingion.sleepy.widget.notification.VendorCapabilityState
import io.github.neoruaa.glasmio.core.LocalGlassColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 设置页共用的卡片、分组与行: 对齐、换行、分隔线、圆角内距与展开收起。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h900dp-port-xhdpi")
class SettingsLayoutTest {
    @get:Rule val compose = createComposeRule()

    private data class Page(
        val style: UiStyle, val width: Int, val scale: Float, val dark: Boolean, val content: @Composable () -> Unit,
    )

    private var page by mutableStateOf<Page?>(null)

    /** 首次调用建立组合, 之后只换内容。 */
    private fun show(
        style: UiStyle = UiStyle.Classic, width: Int = 360, scale: Float = 1f, dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val first = page == null
        page = Page(style, width, scale, dark, content)
        if (first) compose.setContent {
            val p = page!!
            key(p) {
                SleepyThemeProvider(darkTheme = p.dark, themeKey = "default") {
                    CompositionLocalProvider(
                        LocalDockInputTimeNanos provides { compose.mainClock.currentTime * 1_000_000L },
                        LocalUiStyle provides p.style,
                        LocalDensity provides Density(LocalDensity.current.density, p.scale),
                    ) {
                        if (p.style == UiStyle.LiquidGlass) {
                            GlassHost(Modifier.width(p.width.dp).testTag("page")) { ProvideSleepyGlasmioTheme { p.content() } }
                        } else {
                            Surface(Modifier.width(p.width.dp).testTag("page")) { p.content() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun box(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun px(dp: Int) = with(compose.density) { dp.dp.toPx() }

    @Test fun horizontalSwipesCancelNavigationAndSelectionWithoutBlockingScroll() {
        for (style in UiStyle.entries) {
            var opens = 0
            var selections = 0
            var slop = 0f
            lateinit var scroll: androidx.compose.foundation.ScrollState
            show(style) {
                slop = androidx.compose.ui.platform.LocalViewConfiguration.current.touchSlop
                scroll = rememberScrollState()
                Column(Modifier.height(240.dp).verticalScroll(scroll)) {
                    SettingsGroupedList {
                        SettingsListRow("Open page", onClick = { opens++ }, showTopSeparator = false)
                        DisplayModeOption("Choose style", "", false, { selections++ })
                    }
                    Spacer(Modifier.height(600.dp))
                }
            }
            val row = compose.onNodeWithText("Open page")
            val choice = compose.onNodeWithText("Choose style")
            row.performTouchInput { swipeRight() }
            choice.performTouchInput { swipeLeft() }
            row.performTouchInput {
                down(center)
                moveTo(Offset(width * .75f, centerY))
                moveTo(center)
                up()
            }
            compose.runOnIdle { assertEquals("horizontal selection", 0, selections) }
            choice.performTouchInput {
                down(center)
                moveTo(Offset(centerX, centerY + slop + 2f))
                up()
            }
            compose.runOnIdle {
                assertEquals("$style navigation swipe", 0, opens)
                assertEquals("$style option swipe", 0, selections)
            }
            row.performTouchInput { click() }
            choice.performTouchInput {
                down(center)
                moveTo(Offset(centerX, centerY + slop / 2))
                up()
            }
            choice.performTouchInput { swipeUp() }
            compose.runOnIdle {
                assertEquals(1, opens)
                assertEquals(1, selections)
                assertTrue("$style vertical scroll", scroll.value > 0)
            }
        }
    }

    @Test fun flat_card_stacks_title_description_and_full_width_choices() {
        for (style in UiStyle.entries) {
            var selected = -1
            show(style) {
                SettingsFlatCard("样式", subtitle = "选择底栏样式", options = listOf("贴底", "悬浮"), onSelect = { selected = it })
            }
            assertTrue("$style 说明在标题下面", bounds("样式").bottom <= bounds("选择底栏样式").top)
            assertTrue("$style 选项在说明下面", bounds("选择底栏样式").bottom <= bounds("贴底").top)
            val pageCenter = box("page").center.x
            assertTrue("$style 选项平分整行", bounds("贴底").center.x < pageCenter && bounds("悬浮").center.x > pageCenter)
            assertEquals("$style 左右对称", pageCenter - bounds("贴底").center.x, bounds("悬浮").center.x - pageCenter, 2f)
            compose.onNodeWithText("悬浮").performClick()
            compose.runOnIdle { assertEquals("$style 点选项文字", 1, selected) }
        }
    }

    @Test fun section_title_card_title_and_row_share_one_left_edge() {
        for (style in UiStyle.entries) {
            show(style) {
                Column {
                    SettingsSectionTitle("分组")
                    SettingsGroupedList { SettingsListRow("列表行", subtitle = "列表说明") }
                    SettingsFormCard("表单卡", "表单说明") {}
                }
            }
            for (label in listOf("分组", "列表行", "列表说明", "表单卡", "表单说明")) {
                assertEquals("$style $label", box("page").left + px(16), bounds(label).left, 1f)
            }
            assertTrue("$style 分组标题在卡片上面", bounds("分组").bottom <= bounds("列表行").top)
        }
    }

    @Test fun flat_card_falls_back_to_rows_when_choices_do_not_fit() {
        var selected = -1
        val (first, second) = listOf("按课程数量自动平衡", "按每一天分别显示")
        show(width = 280, scale = 2f, dark = true) {
            SettingsFlatCard("两栏布局", options = listOf(first, second), onSelect = { selected = it + 10 })
        }
        assertTrue("大字体选项上下排", bounds(first).bottom <= bounds(second).top)
        assertEquals(bounds("两栏布局").left, bounds(first).left, 1f)
        assertTrue(bounds(second).right <= box("page").right)
        compose.onNodeWithText(second).performClick()
        assertEquals(11, selected)
    }

    @Test fun choice_control_shares_one_row_and_stacks_when_text_grows() {
        val labels = listOf("每周", "单周", "双周", "按周次")
        for (style in UiStyle.entries) for (onPage in listOf(false, true)) {
            var selected = -1
            val control = @Composable {
                SettingsChoiceControl(
                    options = labels.mapIndexed { index, label -> index to label },
                    selected = 0, onSelect = { selected = it }, onPage = onPage,
                )
            }
            show(style = style, width = 320, content = control)
            val row = labels.map { bounds(it) }
            assertTrue("$style 同一行从左到右", row.zipWithNext().all { (a, b) -> a.right <= b.left && a.center.y == b.center.y })
            show(style = style, width = 320, scale = 2f, content = control)
            val stacked = labels.map { bounds(it) }
            assertTrue("$style 放不下时按原顺序上下排", stacked.zipWithNext().all { (a, b) -> a.bottom <= b.top })
            compose.onNodeWithText(labels.last()).performClick()
            assertEquals(labels.lastIndex, selected)
        }
    }

    @Test fun card_expands_and_its_rows_align_with_the_heading() {
        var expanded by mutableStateOf(false)
        var normal by mutableStateOf(false)
        show {
            Column {
                SettingsCard("显示设置", expanded = expanded, onToggle = { expanded = !expanded }) {
                    SettingToggleRow("显示日期", true, {}, subtitle = "在表头显示具体日期")
                    DisplayModeOption("普通模式", "每天一列", normal, { normal = !normal })
                }
                Column(Modifier.testTag("without-description")) { SettingToggleRow("第一项", false, {}) }
                Column(Modifier.testTag("blank-description")) { SettingToggleRow("第二项", false, {}, subtitle = "  ") }
            }
        }
        compose.onNodeWithText("显示日期").assertDoesNotExist()
        compose.onNodeWithText("显示设置").performClick()
        for (label in listOf("显示日期", "普通模式", "在表头显示具体日期")) {
            assertEquals(label, bounds("显示设置").left, bounds(label).left, 1f)
        }
        assertEquals("空白说明不占高度", box("without-description").height, box("blank-description").height, 1f)
        for (checks in listOf(0, 1, 0)) {
            compose.onAllNodesWithTag("display-mode-check", useUnmergedTree = true).assertCountEquals(checks)
            compose.onNodeWithText("普通模式").performClick()
        }
        compose.onNodeWithText("显示设置").performClick()
        compose.onNodeWithText("显示日期").assertDoesNotExist()
    }

    @Test fun one_line_card_heading_is_as_tall_as_a_row() {
        for (style in UiStyle.entries) {
            show(style) { Column(Modifier.testTag("card")) { SettingsCard("折叠卡", expanded = false, onToggle = {}) {} } }
            assertEquals("$style", px(52).toFloat(), box("card").height, px(4))
        }
    }

    /** 卡片不再额外加上下内距: 单行的提醒卡就是一行的高度, 说明只多出自己的那一行。 */
    @Test fun reminder_card_adds_no_blank_above_or_below_its_row() {
        for (style in UiStyle.entries) {
            show(style) {
                Column(Modifier.testTag("card")) { ReminderCard { ReminderHeaderRow("每日摘要", "每晚推送明日课程", false, {}) } }
            }
            assertTrue("$style 上方空白", bounds("每日摘要").top - box("card").top <= px(16))
            assertTrue("$style 下方空白", box("card").bottom - bounds("每晚推送明日课程").bottom <= px(16))
            assertTrue("$style 标题与说明", bounds("每晚推送明日课程").top - bounds("每日摘要").bottom <= px(6))
        }
    }

    /** 示例是时间行的说明, 不是另起一段。 */
    @Test fun reminder_time_example_sits_right_under_its_label() {
        for (style in UiStyle.entries) {
            show(style) { ReminderCard { ReminderTimeRow("今日摘要时间", "07:00", "示例：今日无课") {} } }
            assertTrue("$style", bounds("示例：今日无课").top - bounds("今日摘要时间").bottom in 0f..px(6))
        }
    }

    @Test fun a_switch_does_not_make_a_one_line_row_taller() {
        for (style in UiStyle.entries) {
            show(style) { Column(Modifier.testTag("row")) { SettingToggleRow("显示日期", true, {}) } }
            assertEquals("$style", px(52).toFloat(), box("row").height, px(4))
        }
    }

    @Test fun reliability_lines_sit_close_together_even_when_one_can_be_fixed() {
        val ready = BackgroundReliabilitySnapshot(
            vendor = LiveCardVendor.GENERIC, notificationPermissionGranted = true, exactAlarmAllowed = true,
            batteryOptimizationIgnored = false, widgetBound = true,
            liveCardState = VendorCapabilityState.ENABLED, promotedOngoingAllowed = true,
        )
        for (style in UiStyle.entries) {
            show(style) { ReminderReliabilityCard(ready, {}, {}, {}) }
            val lines = listOf("通知权限：已满足", "精确提醒：已满足", "电池优化：未满足", "桌面小组件：已满足").map(::bounds)
            lines.zipWithNext { above, below ->
                assertTrue("$style 行距 ${below.top - above.bottom}", below.top - above.bottom in 0f..px(6))
            }
        }
    }

    @Test fun classic_toggle_row_switches_when_its_label_is_tapped() {
        var checked by mutableStateOf(false)
        show { SettingToggleRow("整行开关", checked, { checked = it }) }
        compose.onNodeWithText("整行开关").performClick()
        compose.runOnIdle { assertTrue(checked) }
    }

    @Test fun widget_settings_and_editor_sections_share_one_inset() {
        show { WidgetSettingsScreen() }
        for (label in listOf("高级选项", "小组件竖排标点优化（实验）", "小组件统一课程底色")) {
            assertEquals(label, bounds("共享课表显示").left, bounds(label).left, 1f)
        }
        val scope = WidgetEditScope(widgetId = 1, currentBinding = null, availableTables = emptyList(), onSelectTable = {})
        show(width = 320, scale = 1.5f) {
            Column {
                WidgetEditAliasSection.Content(scope)
                WidgetEditScrollSection.Content(scope)
                SettingsGroupedList { SettingsGroupedContent { SettingToggleRow("内嵌开关", checked = false, onCheckedChange = {}) } }
            }
        }
        for (label in listOf("课程名显示", "原名", "高级选项", "开启强制滚动（实验）？", "内嵌开关")) {
            assertEquals(label, box("page").left + px(16), bounds(label).left, 1f)
        }
    }

    @Test fun week_settings_keep_one_inset_divider_between_visible_rows() {
        for (style in UiStyle.entries) {
            show(style) {
                SettingsCard("周视图", expanded = true, onToggle = {}) { WeekDisplaySettings() }
            }
            for (step in 0..2) {
                if (step > 0) compose.onNodeWithText("周视图两栏显示").performClick()
                val labels = buildList {
                    add("周视图")
                    add("周视图缩放")
                    add("周视图两栏显示")
                    if (step == 1) {
                        add("按天对半分")
                        add("按课程数平衡")
                    }
                    add("周视图隐藏无课日")
                    add("周视图显示别名")
                }
                val pixels = compose.onNodeWithTag("page").captureToImage().toPixelMap()
                val inset = px(16).toInt()
                labels.zipWithNext { above, below ->
                    val start = (bounds(above).bottom - box("page").top).toInt()
                    val end = (bounds(below).top - box("page").top).toInt()
                    val lines = (start until end).filter { y ->
                        val color = pixels[inset, y]
                        pixels[inset - 1, y] != color && pixels[pixels.width - inset, y] != color &&
                            (inset until pixels.width - inset).all { pixels[it, y] == color }
                    }
                    assertEquals("$style $above → $below", 1, lines.count { it - 1 !in lines })
                }
            }
        }
    }

    @Test fun glass_groups_draw_a_hairline_between_rows() {
        val days = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        show(UiStyle.LiquidGlass) {
            SettingsCard("显示星期", expanded = true, onToggle = {}) {
                SettingsFooter("取消勾选的星期将隐藏")
                days.forEach { SettingToggleRow(it, checked = true, onCheckedChange = {}) }
            }
        }
        val rows = days.map(::bounds)
        assertTrue("每个星期独占一行", rows.zipWithNext().all { (a, b) -> a.bottom <= b.top && b.top - a.top >= px(40) })
        assertEquals("子项与标题同一边线", bounds("显示星期").left, rows.first().left, 1f)
        assertTrue("七行都有分隔线", hairlines() >= 7)

        show(UiStyle.LiquidGlass) {
            SettingsGroupedList {
                listOf("所有课表", "作息表管理", "节假日与调休").forEachIndexed { index, title ->
                    SettingsListRow(
                        title = title,
                        leading = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.testTag("navigation-icon")) },
                        onClick = {}, showTopSeparator = index > 0, modifier = Modifier.testTag("row-$index"),
                    )
                }
            }
        }
        val navigation = (0..2).map { box("row-$it") }
        assertTrue("单行至少 52dp", navigation.first().height >= px(52))
        assertTrue(navigation.zipWithNext().all { (a, b) -> a.center.y < b.center.y })
        compose.onAllNodesWithTag("navigation-icon", useUnmergedTree = true).assertCountEquals(3)
        assertEquals("首行不画分隔线", 2, hairlines(share = 3))
    }

    /** 数横向分隔线: 去掉左右内距后, 至少 1/share 宽度是分隔线颜色的连续行段。 */
    private fun hairlines(share: Int = 2): Int {
        val pixels = compose.onNodeWithTag("page").captureToImage().toPixelMap()
        val inset = px(16).toInt()
        val lines = (0 until pixels.height).map { y ->
            (inset until pixels.width - inset).count { pixels[it, y] == Color(0xFFE6E6E6) } >= (pixels.width - 2 * inset) / share
        }
        return lines.indices.count { lines[it] && (it == 0 || !lines[it - 1]) }
    }

    @Test fun glass_group_keeps_its_surface_and_wraps_long_text_inside_the_rounded_inset() {
        val title = "默认打开的课表显示方式"
        val description = "选择启动时默认展示的课表视图"
        var selected = 0
        var group = Color.Unspecified
        var themed = Color.Unspecified
        var dock = Color.Unspecified
        // 大字放不下分段时改成逐行单选
        for ((scale, options) in listOf(1f to listOf("周视图", "网格"), 1.8f to listOf("按课程数量自动平衡", "按每一天分别显示"))) {
            show(UiStyle.LiquidGlass, width = 288, scale = scale) {
                dock = LocalGlassColors.current.container
                themed = MaterialTheme.colorScheme.surfaceContainer
                Box(Modifier.testTag("group")) {
                    SettingsGroupedList {
                        group = MaterialTheme.colorScheme.surfaceContainer
                        SettingsFlatCard(title, subtitle = description, options = options, selectedKey = selected, onSelect = { selected = it })
                    }
                }
            }
            assertTrue("$scale 倍长标题换行", bounds(title).height > px(20))
            assertTrue("$scale 倍说明在标题下方", bounds(title).bottom <= bounds(description).top)
            assertTrue("$scale 倍选项与说明留 8dp", bounds(options[0]).top - bounds(description).bottom >= px(8))
            val full = compose.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
            with(compose.density) {
                assertEquals("$scale 倍标题不被裁切", (full.bottom - full.top).toPx(), bounds(title).height, 1f)
                assertTrue(full.left.toPx() >= box("group").left && full.right.toPx() <= box("group").right)
            }
            if (scale == 1f) {
                track().performTouchInput { down(Offset(width * .75f, centerY)); up() }
                assertEquals(1, selected)
            } else {
                assertTrue(bounds(options[0]).bottom < bounds(options[1]).top)
                compose.onNodeWithText(options[0]).performClick()
                assertEquals(0, selected)
            }
        }
        assertEquals("分组沿用主题色阶", themed, group)
        assertTrue("分组与底栏玻璃色块可区分", group != dock)

        val longTitle = "这是一个需要在辅助功能字体大小下完整显示的设置项"
        val longDescription = "说明文字也必须随系统字体大小自然换行"
        show(UiStyle.LiquidGlass, width = 300, scale = 2f) {
            Column {
                SettingsSectionTitle("应用设置")
                SettingsGroupedList {
                    SettingsListRow(title = longTitle, subtitle = longDescription, onClick = {}, modifier = Modifier.testTag("row"))
                }
                Box(Modifier.testTag("group")) {
                    SettingsGroupedList {
                        SettingsGroupedContent {
                            Text("权限与后台运行", modifier = Modifier.testTag("inset-label"))
                            Text("小组件作为参考，后台活动可能受到系统限制", modifier = Modifier.testTag("inset-description"))
                        }
                    }
                }
            }
        }
        assertTrue("分组标题不盖第一行", bounds("应用设置").bottom <= box("row").top)
        assertTrue("行内标题不盖说明", bounds(longTitle).bottom <= bounds(longDescription).top)
        assertTrue("行随内容增高", box("row").height > px(68))
        val (outer, label, text) = listOf("group", "inset-label", "inset-description").map(::box)
        for (inner in listOf(label, text)) {
            assertTrue("自由内容左右留 16dp", inner.left >= outer.left + px(16) - 1f && inner.right <= outer.right - px(16) + 1f)
            assertTrue("自由内容上下留 12dp", inner.top >= outer.top + px(12) - 1f && inner.bottom <= outer.bottom - px(12) + 1f)
        }
        assertTrue(label.bottom <= text.top)
    }

    private fun track() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true)

    @Test fun fast_drag_lets_the_lens_leave_the_card_unclipped() {
        var selected by mutableIntStateOf(0)
        show(UiStyle.LiquidGlass, width = 400) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 64.dp)) {
                Box(Modifier.testTag("card")) {
                    SettingsFlatCard("时间对齐方式", options = listOf("短横线对齐", "时间整体居中"), selectedKey = selected, onSelect = { selected = it })
                }
            }
        }
        val lens = compose.onNodeWithTag("segment-thumb", useUnmergedTree = true)
        val cardRight = box("card").right
        compose.mainClock.autoAdvance = false
        fun frame() {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        var overflowing = 0
        fun assertUnclipped() {
            val full = with(compose.density) { lens.getUnclippedBoundsInRoot().right.toPx() }
            if (full <= cardRight + px(2)) return
            overflowing++
            assertEquals("透镜超出卡片的部分被祖先裁掉", full, lens.fetchSemanticsNode().boundsInRoot.right, 1f)
        }
        track().performTouchInput { down(Offset(width / 4f, centerY)) }
        repeat(32) { frame() }
        // 只有快速甩动的形变才会越过卡片边缘
        repeat(4) { index ->
            track().performTouchInput { moveTo(Offset(width * (.25f + .125f * (index + 1)), centerY), 16) }
            frame()
            assertUnclipped()
        }
        repeat(18) { frame(); assertUnclipped() }
        assertTrue("手势没有产生越界的透镜", overflowing > 0)
        track().performTouchInput { up() }
        compose.mainClock.autoAdvance = true
    }
}
