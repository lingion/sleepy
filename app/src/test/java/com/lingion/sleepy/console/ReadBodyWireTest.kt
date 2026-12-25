package com.lingion.sleepy.console

import com.lingion.sleepy.util.AppLog
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 真 HTTP 环锁定 readBody 的 nanohttpd 2.3.1 分支语义(2026-10-31 M1 复盘:
 * 只查 map["content"] 键, 全部 POST 恒空 → 控制面写端点外部客户端 100% 400)。
 *   POST + application/json (任意大小) → map["postData"] = 体字符串(内存, 不落盘)
 *   PUT                                → map["content"]  = 临时文件路径(依赖可写 tmpdir)
 *   DELETE                             → 库丢弃请求体, 按 content-length 自读
 * 非 application/json 的请求体在来源校验处即 415。
 */
class ReadBodyWireTest {

    private lateinit var server: DebugConsoleServer

    /** echo handler: 把读到的体原样回显, 零业务依赖。 */
    private fun registerEcho() {
        // Envelope 形返回: codeOf 按 ok 字段定码, 裸体会被默认 500
        ConsoleBootstrap.addHandler("/echo", "POST", requiresToken = true) { req ->
            Envelope.ok(JSONObject().put("body", req.body).toString())
        }
        ConsoleBootstrap.addHandler("/echo", "PUT", requiresToken = true) { req ->
            Envelope.ok(JSONObject().put("body", req.body).toString())
        }
        ConsoleBootstrap.addHandler("/echo", "DELETE", requiresToken = true) { req ->
            Envelope.ok(JSONObject().put("body", req.body).toString())
        }
    }

    @Before
    fun startServer() {
        CommandRouter.reset()
        // 真 socket 过 serve() 层 AuthGate 真值表(白名单外 = active×valid):
        // JVM 测试面手动装门, 设备面由 ConsoleBootstrap.start 自动装配, 同构
        DebugGate.activate(debugBuild = true, releaseUnlocked = false)
        TokenStore.grantNewToken()
        registerEcho()
        server = DebugConsoleServer()
        server.start()
    }

    @After
    fun stopServer() {
        server.stop()
        CommandRouter.reset()
        TokenStore.revoke()
        DebugGate.reset { System.currentTimeMillis() }
    }

    private fun post(path: String, body: String, contentType: String?, method: String = "POST"): String {
        val conn = URL("http://127.0.0.1:${DebugConsoleServer.PORT}$path")
            .openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.setRequestProperty("X-Sleepy-Token", TokenStore.issue())
        if (contentType != null) conn.setRequestProperty("Content-Type", contentType)
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toByteArray()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText() ?: ""
        if (code !in 200..299) System.err.println("NON200 $code: $text")
        assertEquals("端点应答 200", 200, code)
        return text
    }

    /** NanoHTTPD 按方法与类型把请求体放在不同位置：postData、查询串或临时文件。 */
    @Test
    fun bodyArrivesIntactForEveryMethodAndContentType() {
        val json = "application/json"
        listOf(
            Triple("POST", json, """{"mode":"offset","dayOffset":2}"""),
            Triple("POST", json, "{\"pad\":\"${"x".repeat(4096)}\"}"),
            Triple("POST", "application/json; charset=utf-8", """{"n":1}"""),
            Triple("PUT", json, """{"a":1}"""),
            Triple("DELETE", json, """{"url_pattern":"课表.*"}"""),
        ).forEach { (method, type, body) ->
            val echoed = JSONObject(post("/echo", body, type, method)).getJSONObject("data").getString("body")
            assertEquals("$method $type ${body.length}", body, echoed)
        }
    }

    @Test
    fun oversizedBodyOnTokenFreePathIsRejected() {
        ConsoleBootstrap.addHandler("/v1/hello", "POST", requiresToken = false) { Envelope.ok("{}") }
        val conn = URL("http://127.0.0.1:${DebugConsoleServer.PORT}/v1/hello")
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        conn.outputStream.use { it.write(ByteArray(64 * 1024) { 'x'.code.toByte() }) }
        assertEquals(413, conn.responseCode)
    }

    @Test
    fun nonJsonBodyIsRejected() {
        listOf("text/plain", "application/x-www-form-urlencoded").forEach { type ->
            val conn = URL("http://127.0.0.1:${DebugConsoleServer.PORT}/echo")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("X-Sleepy-Token", TokenStore.issue())
            conn.setRequestProperty("Content-Type", type)
            conn.doOutput = true
            conn.outputStream.use { it.write("{}".toByteArray()) }
            assertEquals(type, 415, conn.responseCode)
        }
    }

    /** HttpURLConnection 不允许自设 Host 和 Origin, 这两条直接锁判定函数。 */
    @Test
    fun foreignHostOrAnyOriginIsRejected() {
        assertEquals(403, AuthGate.originViolation("evil.example:3737", null, null, 0)?.first)
        assertEquals(403, AuthGate.originViolation(null, null, null, 0)?.first)
        assertEquals(403, AuthGate.originViolation("127.0.0.1:3737", "http://evil.example", null, 0)?.first)
        assertEquals(null, AuthGate.originViolation("localhost:3737", null, null, 0))
        assertEquals(null, AuthGate.originViolation("127.0.0.1:3737", null, "application/json", 2))
    }

    @Test
    fun put_bodyTempFile_isDeletedAfterRead() {
        // 请求体不留痕迹(安全要求): PUT 临时文件读出后即删
        // 仅追踪本请求的文件，避免系统 tmpdir 中旧文件/其他进程造成误报。
        val tempFiles = CopyOnWriteArrayList<File>()
        val factory = server.tempFileManagerFactory
        server.setTempFileManagerFactory {
            val manager = factory.create()
            object : NanoHTTPD.TempFileManager by manager {
                override fun createTempFile(prefix: String?): NanoHTTPD.TempFile =
                    manager.createTempFile(prefix).also { tempFiles.add(File(it.name)) }
            }
        }
        val deletedBeforeDispatch = AtomicBoolean(false)
        ConsoleBootstrap.addHandler("/echo", "PUT", requiresToken = true) { req ->
            deletedBeforeDispatch.set(tempFiles.isNotEmpty() && tempFiles.none { it.exists() })
            Envelope.ok(JSONObject().put("body", req.body).toString())
        }
        post("/echo", """{"secret":"tmpfile-must-die"}""", "application/json", method = "PUT")
        assertFalse("请求必须实际创建临时文件", tempFiles.isEmpty())
        assertTrue("临时文件必须在分发到 handler 前删除: $tempFiles", deletedBeforeDispatch.get())
    }

    @Test
    fun tmpDirMissing_putFaultInjection_bodyEmptyAndExceptionLogged() {
        // R1 评审锁(根因 3 失败形态回归防线): catch-all 吞异常不得再"body 恒空、
        // 无日志"。故障注入: 服务器装配后删掉注入目录 → PUT 落盘时
        // FileOutputStream 抛 java.io.FileNotFoundException, 被 saveTmpFile
        // catch-Exception 包成 Error(NanoHTTPD.java L1204/L1211-1212)→ 进
        // readBody catch。判据: 应答仍 200 且体空(降级语义), AppLog 环必现
        // 异常记录, 且日志绝不带请求体内容。
        server.stop()
        val tmp = File(System.getProperty("java.io.tmpdir"), "console-tmp-fault-${System.nanoTime()}")
        tmp.mkdirs()
        try {
            server = DebugConsoleServer(tmp)
            server.start()
            tmp.delete() // 装配完成后抽走目录 = 落盘必炸
            AppLog.clear()
            val resp = post("/echo", """{"mode":"reset"}""", "application/json", method = "PUT")
            assertEquals("降级语义: 读体失败仍回空体", "", JSONObject(resp).getJSONObject("data").getString("body"))
            val logged = AppLog.snapshot().lastOrNull {
                it.level == "E" && it.message.contains("readBody")
            }
            assertNotNull("异常必须入日志环(静默吞通道已封死)", logged)
            assertTrue("记录异常类名+message: ${logged?.message}",
                logged!!.message.contains("java.io.FileNotFoundException"))
            assertFalse("请求体内容禁止进入日志", logged.message.contains("reset"))
        } finally {
            tmp.mkdirs()
            tmp.delete()
        }
    }
}
