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
}
