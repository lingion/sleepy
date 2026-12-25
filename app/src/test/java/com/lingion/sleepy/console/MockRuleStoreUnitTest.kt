package com.lingion.sleepy.console

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 回放规则: 同模式覆盖旧规则, 响应的 MIME 与编码按 content_type 拆分。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MockRuleStoreUnitTest {

    @After fun tearDown() {
        MockRuleStore.clear()
        DebugGate.reset()
    }

    private fun rule(pattern: String, body: String, contentType: String = "text/html") =
        MockRuleStore.MockRule(pattern, 200, contentType, emptyMap(), body.toByteArray())

    private fun served(url: String) = MockRuleStore.intercept(url)!!

    @Test fun puttingTheSamePatternReplacesTheRuleInPlace() {
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        MockRuleStore.clear()
        MockRuleStore.put(rule("kbcx", "old"))
        MockRuleStore.put(rule("jw", "other"))
        MockRuleStore.put(rule("kbcx", "new"))
        assertEquals(listOf("kbcx", "jw"), MockRuleStore.list().map { it.urlPattern })
        assertEquals("new", served("https://jw.test/kbcx").data.readBytes().decodeToString())
    }

    @Test fun responseCarriesFullMimeTypeAndCharset() {
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        MockRuleStore.clear()
        MockRuleStore.put(rule("plain", "a"))
        MockRuleStore.put(rule("gbk", "b", "application/json; charset=GBK"))
        served("https://x/plain").let {
            assertEquals("text/html", it.mimeType)
            assertEquals("utf-8", it.encoding)
        }
        served("https://x/gbk").let {
            assertEquals("application/json", it.mimeType)
            assertEquals("GBK", it.encoding)
        }
    }
}
