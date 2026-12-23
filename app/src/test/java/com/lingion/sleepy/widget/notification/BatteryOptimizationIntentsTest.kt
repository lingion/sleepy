package com.lingion.sleepy.widget.notification

import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryOptimizationIntentsTest {
    @Test
    fun `vendor power pages precede the request dialog and the native list`() {
        val standardOnly = setOf(LiveCardVendor.MEIZU, LiveCardVendor.SAMSUNG, LiveCardVendor.GENERIC)
        for (vendor in LiveCardVendor.entries) {
            val specs = vendorBatterySpecs(vendor)
            // 原生列表页没有"无限制后台活动"选项, 有厂商页的必须把厂商页排第一
            assertEquals("$vendor vendor page first", vendor !in standardOnly, specs.first().component != null)
            if (vendor in standardOnly) assertEquals("$vendor", 2, specs.size)
            assertEquals(
                "$vendor fallbacks",
                listOf(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                ),
                specs.mapNotNull { it.action }.takeLast(2),
            )
        }
        assertEquals(
            "com.miui.powerkeeper/com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
            vendorBatterySpecs(LiveCardVendor.XIAOMI).first().component,
        )
    }
}
