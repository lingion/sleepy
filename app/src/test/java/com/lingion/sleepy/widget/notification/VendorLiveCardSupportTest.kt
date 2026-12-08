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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VendorLiveCardSupportTest {
    @Test fun flymeVersionReadsTheDisplayStringOrReturnsUnknown() {
        val original = Build.DISPLAY
        try {
            for ((display, major) in listOf("Flyme 11.2.0" to 11, "flyme 10" to 10, "Android 15" to -1)) {
                ReflectionHelpers.setStaticField(Build::class.java, "DISPLAY", display)
                assertEquals(display, major, VendorLiveCardSupport.flymeVersion())
            }
        } finally {
            ReflectionHelpers.setStaticField(Build::class.java, "DISPLAY", original)
        }
    }

    @Test fun missingVivoExtensionLeavesStandardNotificationsAvailable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(VendorLiveCardSupport.vivoRegisterSceneList(context, listOf("course")))
    }
}
