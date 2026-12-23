package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwSchoolInfo
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 用户导出的排查包:内容要够定位问题,登录凭据不能带出去。 */
class JwCaptureDumpContentTest {

    private fun stubSchool() = JwSchoolInfo(
        sortKey = "test/xju_post",
        name = "新疆大学",
        url = "https://yjspy.xju.edu.cn",
        type = "xju_post",
    )

    private fun stubResult() = FrameCaptureResult(
        selectedFramePath = listOf("(top)", "PageFrame"),
        html = "<html><body>孙冬璞 高级算法</body></html>",
        matchedAnchors = listOf("_dgdata"),
        courseCount = 12,
        status = FrameCaptureStatus.WRONG_PAGE,
        blockedFrames = emptyList(),
        retryCount = 3,
        maxDepthReached = 2,
        skippedFrames = emptyList(),
        diagnosticHint = "当前页面未检测到课表容器",
    )

    /** 解出压缩包里的全部文件。 */
    private fun dump(
        result: FrameCaptureResult = stubResult(), inventory: String? = null, cookies: String? = null,
        storage: String? = null, links: String? = null, replay: String? = null, live: String? = null,
    ): Map<String, String> {
        val bytes = JwCaptureDump.buildZip(
            ctx = null, school = stubSchool(), result = result, domInventoryJson = inventory, cookiesFull = cookies,
            storageJson = storage, linksJson = links, resourceReplayJson = replay, networkLiveJson = live,
        )
        return ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().toString(Charsets.UTF_8) }
        }
    }

    private fun assertContains(text: String?, vararg parts: String) =
        parts.forEach { assertTrue("缺少 $it: $text", text.orEmpty().contains(it)) }

    @Test
    fun captureStateAndEveryFrameAreExported() {
        val files = dump()
        assertTrue("${files.keys}", files.keys.containsAll(listOf("summary.txt", "netlog.txt", "console.txt", "dom-inventory.txt")))
        assertContains(
            files["summary.txt"], "WRONG_PAGE", "_dgdata", "PageFrame", "retryCount=3", "diagnosticHint=当前页面未检测到课表容器",
            "school=", "appVersion=", "新疆大学",
        )
        assertContains(files["dom-inventory.txt"], "\"total\":0")
        assertContains(files.entries.single { it.key.startsWith("frames/") }.value, "孙冬璞 高级算法")

        val all = dump(stubResult().copy(allFrames = listOf("(top)" to "<html>top</html>", "(top)_PageFrame" to "<html>课表 frame</html>")))
        val frames = all.filterKeys { it.startsWith("frames/") }.values
        for (text in listOf("<html>top</html>", "课表 frame")) assertTrue(text, frames.any { it.contains(text) })
    }

    @Test
    fun cookiesAndStorageKeepNamesButNotValues() {
        val files = dump(
            inventory = "{}", cookies = "sid=full-cookie-value; uid=202501",
            storage = """{"localStorage":{"token":"full-token"}}""", links = """{"links":["https://xju.edu.cn/schedule"]}""",
        )
        assertContains(files["cookies-full.txt"], "sid=<redacted>")
        assertContains(files["5-storage/storage.json"], "\"token\":\"<redacted>\"")
        assertContains(files["2-inline/links.json"], "https://xju.edu.cn/schedule")
        assertContains(files["INDEX.txt"], "cookies-full.txt", "env/device.txt")
        for ((name, text) in files) for (secret in listOf("full-cookie-value", "202501", "full-token")) assertFalse("$name $secret", text.contains(secret))
    }

    @Test
    fun networkRecordsKeepCoursesButNotCredentials() {
        val files = dump(live = """
            {"live":[{
              "url":"https://yjspy.xju.edu.cn/api/schedule?token=secret-query","method":"POST","status":200,
              "requestHeaders":{"Cookie":"sid=full-cookie","Authorization":"Bearer full-token"},
              "requestBody":"password=full-password&week=1",
              "responseHeaders":{"Set-Cookie":"sid=full-cookie"},
              "responseBody":"{\"courses\":[{\"name\":\"高等数学\"}],\"token\":\"response-token\"}"
            }]}""")
        assertContains(
            files["4-net-live/manifest.json"], "token=<redacted>", "\"Cookie\":\"<redacted>\"",
            "\"Authorization\":\"<redacted>\"", "password=<redacted>",
        )
        assertContains(files["4-net-live/1.body"], "高等数学", "\"token\":\"<redacted>\"")
        for ((name, text) in files) for (secret in listOf("secret-query", "full-cookie", "full-token", "full-password", "response-token")) {
            assertFalse("$name $secret", text.contains(secret))
        }
    }

    @Test
    fun replayedResourcesKeepBodiesAndFailuresKeepReasons() {
        val files = dump(replay = """[
            {"url":"https://yjspy.xju.edu.cn/static/app.js","status":200,"mime":"application/javascript","body":"window.__xju=1"},
            {"url":"https://cdn.example.test/app.wasm","status":0,"mime":"application/wasm","error":"cross-origin"}]""")
        assertContains(files["4-net-replay/manifest.json"], "cross-origin")
        assertEquals("失败的资源不能写出假内容", mapOf("4-net-replay/1.body" to "window.__xju=1"), files.filterKeys { it.endsWith(".body") })
    }

    @Test
    fun runtimeSummaryHarAndWeekPlansDescribeTheCapture() {
        val files = dump(live = """
            {"live":[
              {"url":"https://yjspy.xju.edu.cn/login","method":"GET","status":302,
               "responseHeaders":{"Content-Type":"text/html"},"responseBody":"","finalUrl":"https://yjspy.xju.edu.cn/index"},
              {"url":"https://yjspy.xju.edu.cn/api/schedule","method":"POST","status":200,
               "requestHeaders":{"Content-Type":"application/json"},"responseHeaders":{"Content-Type":"application/json"},
               "responseBody":"课表","finalUrl":""}],
             "replay":[{"url":"https://yjspy.xju.edu.cn/api/schedule","status":200}],
             "weeks":[{"week":1,"status":200},{"week":2,"status":0,"error":"abort"}]}""")
        val summary = JSONObject(files.getValue("6-logs/collection-summary.json"))
        assertEquals(listOf(2, 1, 2), listOf("networkRecords", "replayRecords", "weekPlans").map(summary::getInt))
        val weeks = JSONArray(files.getValue("4-net-replay-weeks/manifest.json"))
        assertEquals(listOf(1, 2), List(weeks.length()) { weeks.getJSONObject(it).getInt("week") })
        assertContains(files["6-logs/collect-log.txt"], "summary.txt", "4-net-live/2.body", "4-net-replay-weeks/manifest.json", "6-logs/capture.har")

        val log = JSONObject(files.getValue("6-logs/capture.har")).getJSONObject("log")
        assertEquals("1.2", log.getString("version"))
        val entries = List(2) { log.getJSONArray("entries").getJSONObject(it) }
        val responses = entries.map { it.getJSONObject("response") }
        assertEquals("只有跳转才有目标地址", listOf("https://yjspy.xju.edu.cn/index", ""), responses.map { it.getString("redirectURL") })
        for (key in listOf("time", "cache", "timings")) assertTrue(key, entries[1].has(key))
        assertTrue(entries[1].getJSONObject("request").has("queryString"))
        assertEquals("长度按字节计", 6L, responses[1].getJSONObject("content").getLong("size"))
    }

    /** 网页脚本可能直接返回数组,结果也可能被系统再包一层引号,两种都不能被当成没有数据。 */
    @Test
    fun networkRecordsSurviveArrayAndQuotedResults() {
        val rows = """[{"url":"https://yjspy.xju.edu.cn/a","method":"GET","status":200,"responseBody":"bodyA"}]"""
        for (live in listOf(rows, JSONObject.quote("""{"live":$rows}"""))) {
            val files = dump(live = live)
            assertEquals(live, 1, JSONArray(files.getValue("4-net-live/manifest.json")).length())
            assertContains(files["4-net-live/1.body"], "bodyA")
        }
        assertEquals("没有记录时仍给出空清单", 0, JSONArray(dump(live = "{}").getValue("4-net-live/manifest.json")).length())
    }
}
