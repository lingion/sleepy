package com.lingion.sleepy.console

import com.lingion.sleepy.console.handlers.EnableFlow
import com.lingion.sleepy.console.handlers.UnlockTapCounter
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 调试控制台的安全边界：解锁口令、令牌、鉴权白名单、路由与审计。 */
class BridgeUnitTest {
    private var fakeNow = 1_000_000L
    private val now: () -> Long = { fakeNow }

    @Before
    fun setUp() {
        DebugGate.reset(forTestNow = now)
        TokenStore.reset(passphrase = "right-pass", forTestNow = now)
        CommandRouter.reset()
        UnlockTapCounter.reset()
    }

    @After
    fun tearDown() {
        val sys = { System.currentTimeMillis() }
        DebugGate.reset(forTestNow = sys)
        TokenStore.reset(passphrase = "", forTestNow = sys)
        CommandRouter.reset()
        UnlockTapCounter.reset()
    }

    private fun call(path: String, method: String = "POST", body: String = "") =
        JSONObject(runBlocking { CommandRouter.dispatch(path, method, ConsoleRequest(body = body)) })

    // ---- 解锁 ----

    @Test
    fun seven_taps_within_the_window_arm_the_unlock() {
        repeat(6) { assertFalse(UnlockTapCounter.registerTap(nowMs = fakeNow + it * 100L)) }
        assertTrue(UnlockTapCounter.registerTap(nowMs = fakeNow + 600L))

        UnlockTapCounter.reset()
        repeat(3) { UnlockTapCounter.registerTap(nowMs = fakeNow) }
        val later = fakeNow + 61_000L
        repeat(6) { assertFalse("窗口过期后重新计数", UnlockTapCounter.registerTap(nowMs = later)) }
        assertTrue(UnlockTapCounter.registerTap(nowMs = later))
    }

    @Test
    fun passphrase_is_only_accepted_while_armed_for_up_to_60s() {
        assertEquals(UnlockResult.NOT_ARMED, TokenStore.attemptUnlock("right-pass"))
        DebugGate.armUnlock()
        assertTrue(DebugGate.isUnlockArmed)
        DebugGate.clearArm()
        assertFalse("关闭弹窗立即撤销等待态", DebugGate.isUnlockArmed)

        DebugGate.armUnlock()
        fakeNow += 60_001L
        assertFalse(DebugGate.isUnlockArmed)
        assertEquals(UnlockResult.NOT_ARMED, TokenStore.attemptUnlock("right-pass"))
        assertNull(TokenStore.issue())

        DebugGate.armUnlock()
        fakeNow += 60_000L
        assertEquals(UnlockResult.WRONG_PASSPHRASE, TokenStore.attemptUnlock("wrong"))
        assertNull(TokenStore.issue())
        assertEquals("整 60 秒仍在窗口内", UnlockResult.OK, TokenStore.attemptUnlock("right-pass"))
        assertTrue(DebugGate.isReleaseUnlocked)
        assertTrue(TokenStore.verify(TokenStore.issue()))
    }

    @Test
    fun repeated_wrong_passphrases_back_off_and_the_window_doubles() {
        DebugGate.armUnlock()
        repeat(3) { assertEquals(UnlockResult.WRONG_PASSPHRASE, TokenStore.attemptUnlock("bad")) }
        fakeNow += 7_999L
        assertEquals("退避期内口令正确也拒绝", UnlockResult.BACKOFF, TokenStore.attemptUnlock("right-pass"))
        fakeNow += 1L
        assertEquals(UnlockResult.WRONG_PASSPHRASE, TokenStore.attemptUnlock("bad"))
        fakeNow += 15_999L
        assertEquals(UnlockResult.BACKOFF, TokenStore.attemptUnlock("right-pass"))
        assertNull(TokenStore.issue())
        fakeNow += 1L
        assertEquals(UnlockResult.OK, TokenStore.attemptUnlock("right-pass"))
    }

    // ---- 令牌 ----

    @Test
    fun token_dies_on_expiry_replacement_and_revocation() {
        TokenStore.grantNewToken()
        val first = TokenStore.issue()!!
        assertEquals(64, first.length)
        assertTrue(TokenStore.verify(first))
        val tampered = (if (first.first() == 'a') "b" else "a") + first.drop(1)
        listOf(null, "", tampered).forEach { assertFalse("$it", TokenStore.verify(it)) }

        TokenStore.grantNewToken()
        val second = TokenStore.issue()!!
        assertNotEquals(first, second)
        assertFalse("换发后旧令牌立即失效", TokenStore.verify(first))

        TokenStore.revoke()
        assertFalse(TokenStore.verify(second))

        TokenStore.grantNewToken()
        val third = TokenStore.issue()!!
        fakeNow += 24L * 3_600_000L + 1L
        assertFalse("24 小时硬过期", TokenStore.verify(third))
        assertNull(TokenStore.issue())
    }

    @Test
    fun invalidating_the_gate_clears_activation_unlock_and_arming() {
        DebugGate.activate(debugBuild = false, releaseUnlocked = true)
        DebugGate.armUnlock()
        assertTrue(DebugGate.isActive && DebugGate.isReleaseUnlocked)
        DebugGate.invalidate()
        assertFalse(DebugGate.isActive || DebugGate.isReleaseUnlocked)
        assertNull(DebugGate.unlockArmedAt)
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        DebugGate.deactivate()
        assertFalse(DebugGate.isActive)
    }

    // ---- 鉴权与路由 ----

    @Test
    fun only_hello_and_enable_skip_authentication() {
        for (active in listOf(true, false)) for (valid in listOf(true, false)) {
            for (open in listOf("/v1/hello", "/v1/enable")) assertFalse(open, AuthGate.shouldReject(open, active, valid))
            for (path in listOf("/v1/data/tables", "/v1/log", "/", "")) {
                assertEquals("$path active=$active valid=$valid", !(active && valid), AuthGate.shouldReject(path, active, valid))
            }
        }
    }

    @Test
    fun router_matches_path_and_method_and_contains_handler_crashes() {
        CommandRouter.register("/v1/echo", "POST", requiresToken = false) { Envelope.ok("\"echo=${it.body}\"") }
        CommandRouter.register("/v1/boom", "GET", requiresToken = true) { error("x") }
        assertEquals("echo=ping", call("/v1/echo", body = "ping").getString("data"))
        assertEquals(404, call("/v1/echo", "GET").getInt("code"))
        assertEquals(404, call("/v1/nope").getInt("code"))
        assertEquals(500, call("/v1/boom", "GET").getInt("code"))
        assertTrue(CommandRouter.requiresTokenFor("/v1/boom", "GET"))
        assertFalse(CommandRouter.requiresTokenFor("/v1/echo", "POST"))
    }

    @Test
    fun routes_registered_while_dispatching_are_never_lost() {
        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val writer = pool.submit {
                barrier.await()
                repeat(200) { i -> CommandRouter.register("/v1/c$i", "GET", requiresToken = false) { Envelope.ok(null) } }
            }
            val reader = pool.submit(Callable {
                barrier.await()
                repeat(200) { i -> call("/v1/c$i", "GET") }
            })
            writer.get(10, TimeUnit.SECONDS)
            reader.get(10, TimeUnit.SECONDS)
        } finally {
            pool.shutdownNow()
        }
        repeat(200) { i -> assertTrue("/v1/c$i", call("/v1/c$i", "GET").getBoolean("ok")) }
    }

    @Test
    fun missingOrMistypedParameterIsACallerError() {
        ConsoleBootstrap.addHandler("/v1/param", "POST", requiresToken = false) { req ->
            Envelope.ok(JSONObject().put("n", JSONObject(req.body).getInt("n")).toString())
        }
        assertEquals(400, call("/v1/param", body = "{}").getInt("code"))
        assertEquals(400, call("/v1/param", body = """{"n":"abc"}""").getInt("code"))
    }

    // ---- 默认端点 ----

    @Test
    fun enable_endpoint_returns_a_token_only_after_an_armed_unlock() {
        ConsoleBootstrap.registerDefaultHandlers()
        val body = """{"passphrase":"right-pass"}"""
        assertEquals(400, call("/v1/enable", body = "not-json").getInt("code"))
        val refused = call("/v1/enable", body = body)
        assertFalse(refused.getBoolean("ok"))
        assertEquals(409, refused.getInt("code"))
        assertEquals("NOT_ARMED", refused.getString("error"))
        assertFalse(refused.has("data"))
        DebugGate.armUnlock()
        val granted = call("/v1/enable", body = body).getJSONObject("data")
        assertEquals("OK", granted.getString("result"))
        assertTrue(TokenStore.verify(granted.getString("token")))

        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        assertEquals("调试包无需口令", EnableFlow.Result.ALREADY_ACTIVE, EnableFlow.attempt("whatever"))
    }

    @Test
    fun hello_lists_capabilities_and_echoes_the_token_only_in_debug_builds() {
        ConsoleBootstrap.registerDefaultHandlers()
        val idle = call("/v1/hello").getJSONObject("data")
        val paths = idle.getJSONArray("paths").let { a -> (0 until a.length()).map { a.getString(it) } }
        assertTrue(paths.containsAll(listOf("/v1/hello", "/v1/enable")))
        listOf("debugBuild", "unlocked", "active").forEach { assertFalse(it, idle.getBoolean(it)) }

        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        TokenStore.grantNewToken()
        assertTrue(TokenStore.verify(call("/v1/hello").getJSONObject("data").getString("token")))

        DebugGate.reset(forTestNow = now)
        DebugGate.armUnlock()
        assertEquals(UnlockResult.OK, TokenStore.attemptUnlock("right-pass"))
        assertTrue("正式包解锁后也不得回显令牌", call("/v1/hello").getJSONObject("data").isNull("token"))
    }

    // ---- 应答与审计 ----

    @Test
    fun envelopes_have_the_wire_shape_clients_parse() {
        val err = JSONObject(Envelope.err(401, "missing token"))
        assertFalse(err.getBoolean("ok"))
        assertEquals("missing token" to 401, err.getString("error") to err.getInt("code"))
        val ok = JSONObject(Envelope.ok("""{"paths":["/v1/hello"]}"""))
        assertTrue(ok.getBoolean("ok"))
        assertEquals("/v1/hello", ok.getJSONObject("data").getJSONArray("paths").getString(0))
        assertEquals("{}", JSONObject(Envelope.ok(null)).getJSONObject("data").toString())
    }

    @Test
    fun audit_keeps_the_latest_entries_without_leaking_tokens() {
        val audit = AuditLog(capacity = 2)
        audit.record("GET", "/dropped", null, 200, 0L)
        audit.record("post", "/v1/data/course", "ABCDEFGH9999", 200, 1L)
        audit.record("POST", "/v1/enable", null, 401, 2L)
        val (withToken, anonymous) = audit.entries().also { assertEquals(2, it.size) }
        assertEquals("/v1/data/course", withToken.getString("path"))
        assertEquals("POST", withToken.getString("method"))
        assertEquals("9999", withToken.getString("tokenSuffix"))
        assertTrue(withToken.getBoolean("ok"))
        assertFalse("完整令牌不得入审计", withToken.toString().contains("ABCDEFGH"))
        assertFalse(anonymous.has("tokenSuffix"))
        assertFalse(anonymous.getBoolean("ok"))
        assertEquals(401, anonymous.getInt("code"))
    }
}
