package com.lingion.sleepy.console

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lingion.sleepy.SleepyApp
import com.lingion.sleepy.util.AppClock
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SPEC §8 总验收自动化面（Task 8 Step 4）。
 *
 * 自动化部分在本类; 另有 2 条人工（M1 真机通知到达截图、M2 release 拒连实测 —
 * 需 adb shell 外执行, checklist 在 docs/agent-debug-console/AGENT-SKILL.md
 * 验收清单节, 装机需用户明示且一律 com.lingion.sleepy.debug 包）。
 *
 * 走真装配链（ConsoleBootstrap.start 已由 provider 在进程启动完成,
 * DebugGate.isActive=true）：真数据库、真 HTTP 端口、debug 包特有的触发端点。
 */
@RunWith(AndroidJUnit4::class)
class ConsoleAcceptanceAndroidTest {

    private val tag = "acc-${System.nanoTime()}"
    private lateinit var app: android.app.Application

    @Before
    fun setUp() {
        app = InstrumentationRegistry.getInstrumentation().targetContext
            .applicationContext as android.app.Application
        assertTrue("debug 包 console 必须已激活", DebugGate.isActive && DebugGate.debugBuild)
        // 测试隔离（2026-10-30 全量实跑）：同类 clockToFuture… 用例末尾的
        // /v1/session/reset 会 revoke token（TokenStore 注释"session 复位用"），
        // JUnit 方法序不可依赖 → 每用例自签, 与 provider debug 装配同构。
        TokenStore.grantNewToken()
    }

    /** SPEC#3: 虚拟时钟拨到未来周三 → ui/tree 指纹跟随; session/reset 复原。 */
    @Test
    fun clockToFutureWednesday_treeFollows_andResetRestores() {
        val realToday = LocalDate.now(AppClock)
        // 找到 30 天内下一个周三
        var target = realToday.plusDays(1)
        while (target.dayOfWeek != java.time.DayOfWeek.WEDNESDAY) target = target.plusDays(1)
        val epochMs = target.atTime(9, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()

        val set = JSONObject(dispatch("/v1/clock", "POST",
            """{"mode":"absolute","epochMs":$epochMs}"""))
        assertTrue(set.getBoolean("ok"))
        assertEquals(target, LocalDate.now(AppClock))
        assertEquals(java.time.DayOfWeek.WEDNESDAY, LocalDate.now(AppClock).dayOfWeek)

        val tree = JSONObject(dispatch("/v1/ui/tree", "GET", ""))
        assertTrue("ui/tree 必须可答(agent 的眼睛不能瞎): " + tree.opt("error"), tree.getBoolean("ok"))

        val reset = JSONObject(dispatch("/v1/session/reset", "POST", ""))
        assertTrue(reset.getBoolean("ok"))
        assertEquals("reset 后时钟必须归零", realToday, LocalDate.now(AppClock))
        assertEquals(0L, AppClock.offsetMs)
    }

    /** SPEC reset 判据: console: 前缀表删净, 非前缀表一张不少。 */
    @Test
    fun sessionReset_deletesOnlyConsolePrefixed() = runBlocking {
        val repo = SleepyApp.get().repository
        // 收尾自清: 本用例造的 console: 表由 reset 删除, 断言链即验收判据
        val keepBefore = repo.getAllTables().count { !it.name.startsWith("console:") }
        val mk = JSONObject(dispatch("/v1/data/table", "POST",
            """{"op":"create","name":"console: $tag","startDate":"2026-09-01"}"""))
        assertTrue(mk.getBoolean("ok"))
        val id = mk.getJSONObject("data").getLong("id")

        val r = JSONObject(dispatch("/v1/session/reset", "POST", ""))
        assertTrue(r.getBoolean("ok"))
        val deleted = r.getJSONObject("data").getJSONArray("tables_deleted")
        assertTrue("reset 必须报出删掉的 console: 表",
            (0 until deleted.length()).any { deleted.getString(it) == "console: $tag" })
        val keepAfter = repo.getAllTables().count { !it.name.startsWith("console:") }
        assertEquals("非前缀表守恒(用户数据零触碰)", keepBefore, keepAfter)
        assertTrue("console: 表清零",
            repo.getAllTables().none { it.name.startsWith("console:") })
    }

    /** 注入的课与触发出的课都真的落进数据库, 并能从读端点看到。 */
    @Test
    fun injectedAndTriggeredCoursesLandInTheRealDatabase() = runBlocking {
        val repo = SleepyApp.get().repository
        val before = repo.getAllTables().map { it.id }.toSet()
        val originalDefault = repo.getDefaultTable()?.id
        try {
            val id = ok(dispatch("/v1/data/table", "POST",
                """{"op":"create","name":"$tag","startDate":"2026-09-01","isDefault":false}""")).getLong("id")
            assertEquals(1, ok(dispatch("/v1/data/course", "POST", """{"tableId":$id,"courses":[{"courseName":"$tag 高数",
                "day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":16}]}""")).getInt("inserted"))
            val tables = ok(dispatch("/v1/data/tables", "GET", "")).getJSONArray("tables")
            val course = (0 until tables.length()).map(tables::getJSONObject).single { it.getLong("id") == id }
                .getJSONArray("courses").getJSONObject(0)
            assertEquals("$tag 高数", course.getString("courseName"))
            assertTrue("必须生成非空 groupId", course.getString("groupId").isNotBlank())
            ok(dispatch("/v1/data/table", "POST", """{"op":"setDefault","id":$id}"""))
            assertEquals(id, repo.getDefaultTable()?.id)

            AppClock.setAbsolute(LocalDate.now(AppClock).atTime(8, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli())
            val result = ok(dispatch("/v1/trigger", "POST",
                """{"type":"add_soonest_course","delayMin":2,"courseName":"$tag 课","room":"$tag 楼"}""")).getString("result")
            val soon = repo.getCourses(result.substringAfter("tableId=").substringBefore(" ").toLong())
                .single { it.courseName.contains(tag) }
            assertEquals(listOf("08:02", "08:47", true), listOf(soon.startTime, soon.endTime, soon.ownTime))
            assertEquals(400, JSONObject(dispatch("/v1/trigger", "POST", """{"type":"warp_drive"}""")).getInt("code"))
        } finally {
            AppClock.reset()
            repo.getAllTables().filter { it.id !in before }.forEach { repo.deleteTable(it.id) }
            originalDefault?.let { repo.setDefault(it) }
        }
    }

    private fun ok(response: String): JSONObject =
        JSONObject(response).also { assertTrue(response, it.getBoolean("ok")) }.getJSONObject("data")

    /**
     * wire 契约回归(2026-10-30 复盘): NanoHTTPD 2.3.1 状态行 =
     * "HTTP/1.1"+getDescription()+" \r\n", StatusLine 描述必须自带数字码 —
     * 畸形行(`HTTP/1.1OK`)标准客户端全数拒收。2xx/4xx 双形态同测。
     */
    @Test
    fun wireResponses_carryStandardStatusLines() {
        val hello = wireCall("POST", "/v1/hello", "")
        assertEquals(200, hello.code)
        assertEquals("application/json", hello.header("Content-Type")?.substringBefore(";"))
        val body = JSONObject(hello.body!!.string())
        assertTrue(body.getBoolean("ok"))
        val paths = body.getJSONObject("data").getJSONArray("paths").let { a -> (0 until a.length()).map(a::getString) }
        assertTrue("能力清单必须含各组端点: $paths", paths.containsAll(listOf("/v1/hello", "/v1/enable", "/v1/clock",
            "/v1/data/tables", "/v1/ui/tree", "/v1/trigger", "/v1/jw/mock", "/v1/session/reset", "/v1/log")))
        // 审计环只收经真端口的请求, 刚才这一发必须在最后
        val audit = JSONObject(dispatch("/v1/log", "GET", "")).getJSONObject("data").getJSONArray("audit")
        audit.getJSONObject(audit.length() - 1).let {
            assertEquals("/v1/hello", it.getString("path"))
            assertEquals(200, it.getInt("code"))
        }
        // debug 装配自动签发 → hello 必须带 token(SPEC §3: 跳口令不跳 token)
        // 长度字面值 = 实现面 32B x2 hex = 128(JVM GrantNewTokenUnitTest:47 同钉;
        // 2026-10-30 设备实跑 token 为 null 暴露本行 64 是错口径, 一并纠)
        assertTrue("debug hello 必须暴露 token",
            body.getJSONObject("data").getString("token").length == 128)

        val token = TokenStore.issue()
        val clock = wireCall("GET", "/v1/clock", "", token)
        assertEquals(200, clock.code)
        assertTrue(JSONObject(clock.body!!.string()).getBoolean("ok"))

        // 错误面同样必须是可解析的标准状态行(401 = 无 token 打受保护端点)
        val unauth = wireCall("GET", "/v1/clock", "", token = null)
        assertEquals(401, unauth.code)
        assertEquals(401, JSONObject(unauth.body!!.string()).getInt("code"))

        // POST-with-body 必须走真 socket 到 handler(2026-10-31 M1 真机复盘):
        // dispatch 直调不过 NanoHTTPD 临时文件层, 抓不到外部客户端 body 丢失。
        // 默认 TempFileManager 写 java.io.tmpdir=/tmp(app 不可写, 771 shell) →
        // 读空。dayOffset=2 拨完必须能在 GET 快照里看到 2 天偏移。
        val posted = wireCall("POST", "/v1/clock",
            """{"mode":"offset","dayOffset":2}""", token)
        assertEquals(200, posted.code)
        val pb = JSONObject(posted.body!!.string())
        assertTrue("真 wire POST body 必须送达 handler(空=回环坏): " + pb.opt("error"),
            pb.getBoolean("ok"))
        val snap = JSONObject(wireCall("GET", "/v1/clock", "", token).body!!.string())
        assertEquals("dayOffset=2 必须经真 socket 送达 handler",
            2L * 86_400_000L, snap.getJSONObject("data").getLong("offsetMs"))
        // 用例自清: 复位虚拟时钟, 不污染同类其他用例
        wireCall("POST", "/v1/clock", """{"mode":"reset"}""", token)
    }

    // ---- wire helpers: 真 HTTP 环(optHttp 禁用自动重定向, 状态行逐字节到达) ----

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS).build()
    }

    private fun wireCall(method: String, path: String, body: String, token: String? = TokenStore.issue()): Response {
        val media = "application/json; charset=utf-8".toMediaType()
        val req = Request.Builder().url("http://127.0.0.1:3737$path")
            .method(method, if (method == "GET") null else body.toRequestBody(media))
            .apply { token?.let { header("X-Sleepy-Token", it) } }
            .build()
        return http.newCall(req).execute()
    }

    // 测试线程即桥: dispatch 内部 runBlocking — 与生产 DebugConsoleServer.serve
    // 的 runBlocking 收敛同形态, 测试面不再逐个包协程。
    private fun dispatch(path: String, method: String, body: String): String =
        runBlocking { CommandRouter.dispatch(path, method, ConsoleRequest(body = body, query = emptyMap())) }
}
