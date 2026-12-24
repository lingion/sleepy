package com.lingion.sleepy.console

import android.app.Activity
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 前台页面要在解锁前就记录, 否则首次解锁后界面操控接口拿不到当前页面。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsoleActivityTrackingUnitTest {

    @Test fun activityResumedBeforeUnlockIsAlreadyTracked() {
        ConsoleBootstrap.rememberApp(RuntimeEnvironment.getApplication())
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        assertSame(controller.get(), ActivityTracker.currentActivity())
        controller.pause().stop().destroy()
    }
}
