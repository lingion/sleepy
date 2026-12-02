package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.testutil.readProjectSource
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps custom schedule-display sections from regressing to horizontal-only padding. */
class ScheduleDisplaySpacingContractTest {
    private val groups = readProjectSource(
        "app/src/main/java/com/lingion/sleepy/ui/screen/mine/ScheduleDisplayGroups.kt",
    )
    private val screen = readProjectSource(
        "app/src/main/java/com/lingion/sleepy/ui/screen/mine/ScheduleDisplayScreen.kt",
    )

    @Test
    fun rich_schedule_sections_use_shared_vertical_inset() {
        assertTrue("周视图必须使用复杂分组内距", groups.contains("DisplaySettingsGroup(richContent = true)"))
        assertTrue("网格视图必须使用复杂分组内距", groups.contains("DisplaySettingsGroup(richContent = true)"))
        assertTrue("复杂分组必须同时定义水平和垂直内距", groups.contains("horizontalInset = 20.dp") && groups.contains("verticalInset = 16.dp"))
        assertTrue("冲突课程样式必须使用复杂分组内距", screen.contains("DisplaySettingsGroup(richContent = true)"))
    }

    @Test
    fun period_header_navigation_is_a_complete_grouped_list() {
        val row = readProjectSource(
            "app/src/main/java/com/lingion/sleepy/ui/screen/mine/AppearanceNavigationRow.kt",
        )
        assertTrue("节次表头跳转行必须有完整 grouped list 容器", row.contains("SettingsGroupedList"))
    }

    @Test
    fun inset_groups_do_not_draw_a_separator_above_their_first_row() {
        assertTrue("显示切换首行必须关闭顶部分隔线", groups.contains("settings_show_view_switcher") && firstRowSeparatorDisabledNear("settings_show_view_switcher"))
        assertTrue("周视图首行必须关闭顶部分隔线", groups.contains("settings_week_two_column") && firstRowSeparatorDisabledNear("settings_week_two_column"))
        assertTrue("网格视图首行必须关闭顶部分隔线", groups.contains("settings_grid_alias") && firstRowSeparatorDisabledNear("settings_grid_alias"))
        assertTrue("节假日首行必须关闭顶部分隔线", groups.contains("settings_holiday_holiday") && firstRowSeparatorDisabledNear("settings_holiday_holiday"))
        assertTrue("长选项列表必须只保留行间分隔线", readProjectSource("app/src/main/java/com/lingion/sleepy/ui/component/SettingsCards.kt").contains("showTopSeparator = index > 0"))
    }

    private fun firstRowSeparatorDisabledNear(label: String): Boolean {
        val start = groups.indexOf(label)
        if (start < 0) return false
        return groups.substring(start, (start + 260).coerceAtMost(groups.length)).contains("showTopSeparator = false")
    }
}
