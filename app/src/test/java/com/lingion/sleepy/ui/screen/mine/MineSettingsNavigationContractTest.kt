package com.lingion.sleepy.ui.screen.mine

import com.lingion.sleepy.testutil.readProjectSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps the Mine settings navigation entries from silently losing their themed leading icons. */
class MineSettingsNavigationContractTest {
    private val source = readProjectSource(
        "app/src/main/java/com/lingion/sleepy/ui/screen/mine/MineScreen.kt",
    )

    @Test
    fun every_settings_entry_declares_a_leading_icon() {
        val entries = Regex("SettingsItem\\(\\s*icon\\s*=").findAll(source).count()

        assertEquals("外观与显示 2 项、提醒与日程 3 项、通用与数据 2 项、关于 1 项都必须保留图标", 8, entries)
        assertTrue("设置行必须继续渲染 leading 图标", source.contains("leading = {"))
        assertTrue("设置入口必须继续显示右侧跳转箭头", source.contains("showDisclosure = true"))
    }
}
