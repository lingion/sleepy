package com.lingion.sleepy.widget.notification

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

class VendorLiveNotificationTest {
    @Test
    fun `manufacturer aliases map to vendor families that all have an adapter`() {
        for ((manufacturer, vendor) in listOf(
            "OPPO" to LiveCardVendor.OPPO, "OnePlus" to LiveCardVendor.ONEPLUS, "realme" to LiveCardVendor.REALME,
            "Xiaomi" to LiveCardVendor.XIAOMI, "POCO" to LiveCardVendor.XIAOMI, "samsung" to LiveCardVendor.SAMSUNG,
            "Redmi" to LiveCardVendor.XIAOMI, "vivo" to LiveCardVendor.VIVO, "iQOO" to LiveCardVendor.IQOO,
            "Meizu" to LiveCardVendor.MEIZU, "HUAWEI" to LiveCardVendor.HUAWEI, "HONOR" to LiveCardVendor.HONOR,
            "Acme" to LiveCardVendor.GENERIC,
        )) assertEquals(manufacturer, vendor, detectLiveCardVendor(manufacturer))
        for (vendor in LiveCardVendor.entries) assertEquals(vendor.name, vendor, vendorAdapterFor(vendor).vendor)
    }

    @Test
    fun `settings open channel then vendor then application page`() {
        // ColorOS 16 的流体云授权只在系统「实时更新」页, 通道页不承载; 该页 API 36 才有
        val promoted = setOf(LiveCardVendor.OPPO, LiveCardVendor.ONEPLUS, LiveCardVendor.REALME)
        for (vendor in LiveCardVendor.entries) for (sdk in listOf(0, 35, 36)) {
            val actions = vendorSettingsSpecs(vendor, sdkInt = sdk).map { it.action }
            val head = if (vendor in promoted && sdk == 36) {
                listOf(ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS, ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            } else listOf(ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            assertEquals("$vendor/$sdk", head, actions.take(head.size))
            assertEquals("$vendor/$sdk", ACTION_APP_NOTIFICATION_SETTINGS, actions.last())
            if (vendor in promoted) {
                assertEquals("$vendor/$sdk", listOf("com.coloros.notificationmanager.action.NOTIFICATION_SETTINGS"), actions.drop(head.size).dropLast(1))
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VendorLiveCardSupportTest {
    @Test
    fun `flyme version comes from the display string and a missing vivo extension is harmless`() {
        val original = Build.DISPLAY
        try {
            for ((display, major) in listOf("Flyme 11.2.0" to 11, "flyme 10" to 10, "Android 15" to -1)) {
                ReflectionHelpers.setStaticField(Build::class.java, "DISPLAY", display)
                assertEquals(display, major, VendorLiveCardSupport.flymeVersion())
            }
        } finally {
            ReflectionHelpers.setStaticField(Build::class.java, "DISPLAY", original)
        }
        assertFalse(VendorLiveCardSupport.vivoRegisterSceneList(ApplicationProvider.getApplicationContext<Context>(), listOf("course")))
    }
}
