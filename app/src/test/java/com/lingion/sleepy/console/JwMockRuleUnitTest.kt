package com.lingion.sleepy.console

import com.lingion.sleepy.console.MockRuleStore.MockRule
import com.lingion.sleepy.console.MockRuleStore.matchRuleIn
import com.lingion.sleepy.console.MockRuleStore.resolveBodyFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Task 6 jw-mock 纯逻辑面（brief Step 1）：正则命中 → 构造响应字段对;
 * 未命中 → null; respond_with=file 拒绝 filesDir 外路径; 空规则恒 null
 * （Review Focus 5: 未注入 mock 时教务真实通路零影响 = 链头拦截点必须
 * 在空表时短路返回 null, 不改变任何既有 WebView 行为）。
 */
class JwMockRuleUnitTest {

    private fun rule(
        pattern: String,
        status: Int = 200,
        contentType: String = "text/html",
        body: String = "<html>mock</html>",
        headers: Map<String, String> = emptyMap(),
    ) = MockRule(
        urlPattern = pattern,
        status = status,
        contentType = contentType,
        headers = headers,
        body = body.toByteArray(),
    )

    @Test
    fun firstMatchingRuleWins_andInvalidPatternsAreSkipped() {
        val rules = listOf(
            rule("([unclosed", body = "BAD"),
            rule("""https://jw\.x\.edu/.*query""", body = "A", status = 302, headers = mapOf("Location" to "https://h/home")),
            rule("query", body = "B"),
        )
        val hit = matchRuleIn(rules, "https://jw.x.edu/xkbcx/query?fx=1")!!
        assertEquals("A", String(hit.body))
        assertEquals(302, hit.status)
        assertEquals("https://h/home", hit.headers["Location"])
        assertEquals("B", String(matchRuleIn(rules, "https://other/query")!!.body))
        assertNull(matchRuleIn(rules, "https://jw.x.edu/logout"))
        assertNull(matchRuleIn(emptyList(), "https://anything"))
    }

    @Test
    fun fileBody_rejectsTraversalOutsideFilesDir() {
        val filesDir = File("build/test-mock-filesdir").apply { mkdirs() }
        val ok = resolveBodyFile(filesDir, "mock_kbcx.html")
        assertNotNull(ok)
        assertTrue(ok!!.canonicalPath.startsWith(filesDir.canonicalPath))
        assertNotNull(resolveBodyFile(filesDir, "sub/mock_kbcx.html"))
        listOf(
            "/etc/passwd",
            "\\etc\\passwd",
            "C:/Windows/win.ini",
            "C:\\Windows\\win.ini",
            "C:outside.html",
            "\\\\server\\share\\outside.html",
            "../../../etc/passwd",
            "sub/../../outside.html",
            "..\\outside.html",
            "sub\\..\\..\\outside.html",
            "sub/..\\outside.html",
            "",
            " ",
        ).forEach { bad ->
            assertNull("必须拒绝 filesDir 外路径: $bad", resolveBodyFile(filesDir, bad))
        }
    }
}
