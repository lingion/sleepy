package com.lingion.sleepy.console

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 放弃解锁或窗口到期后 release 不得继续监听; 已解锁和 debug 不受影响。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsoleUnlockExpiryUnitTest {

    @After fun tearDown() {
        ConsoleBootstrap.stop()
        DebugGate.reset()
    }

    @Test fun abandonedUnlockStopsReleaseConsoleButKeepsUnlockedOne() {
        ConsoleBootstrap.start(RuntimeEnvironment.getApplication())
        DebugGate.activate(debugBuild = false, releaseUnlocked = true)
        ConsoleBootstrap.stopIfNotUnlocked(debugBuild = false)
        assertTrue(DebugGate.isActive)

        DebugGate.invalidate()
        DebugGate.activate(debugBuild = false, releaseUnlocked = false)
        ConsoleBootstrap.stopIfNotUnlocked(debugBuild = false)
        assertFalse(DebugGate.isActive)
    }
}
