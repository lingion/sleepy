package com.lingion.sleepy.console

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 令牌过期: debug 构建探活时重新签发; release 解锁态整体关闭。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsoleTokenExpiryUnitTest {

    private var now = 1_000_000L

    @After fun tearDown() {
        ConsoleBootstrap.stop()
        DebugGate.reset()
        TokenStore.reset()
        CommandRouter.reset()
    }

    @Test fun debugHelloIssuesAFreshTokenAfterExpiry() {
        TokenStore.reset(forTestNow = { now })
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        TokenStore.grantNewToken()
        ConsoleBootstrap.registerDefaultHandlers()
        now += TokenStore.TOKEN_TTL_MS

        val hello = runBlocking { CommandRouter.dispatch("/v1/hello", "POST", ConsoleRequest("")) }

        val token = JSONObject(hello).getJSONObject("data").getString("token")
        assertTrue(TokenStore.verify(token))
    }

    @Test fun expiredReleaseSessionIsShutDown() {
        assertTrue(ConsoleBootstrap.armForUnlock(RuntimeEnvironment.getApplication()))
        DebugGate.reset()
        TokenStore.reset(passphrase = "test-only-key", forTestNow = { now })
        CommandRouter.reset()
        DebugGate.armUnlock()
        ConsoleBootstrap.unlock("test-only-key")
        assertNotNull(TokenStore.issue())

        assertFalse(ConsoleBootstrap.expireReleaseSession(debugBuild = false))
        now += TokenStore.TOKEN_TTL_MS
        assertTrue(ConsoleBootstrap.expireReleaseSession(debugBuild = false))
        assertFalse(DebugGate.isActive)
    }
}
