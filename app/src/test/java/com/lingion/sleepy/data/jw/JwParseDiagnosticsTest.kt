package com.lingion.sleepy.data.jw

import com.lingion.sleepy.data.jw.JwParseDiagnostics.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 没解析出课程时给用户的原因分类;提示文字不得带出页面原文或会话字段。 */
class JwParseDiagnosticsTest {

    private fun fixture(path: String) = File("src/test/resources/jw_fixtures/$path").readText()

    @Test
    fun `each empty page is classified by its own cause`() {
        val expired = "adversarial/login-expired"
        val images = "adversarial/image-table"
        val cases = listOf(
            Triple("$expired/zf_new_fetch_expired_returns_login.html", JwProtocol.TYPE_ZF_NEW, Category.SESSION_EXPIRED),
            Triple("$expired/qz_sdust_logon_login.html", JwProtocol.TYPE_QZ_CRAZY, Category.SESSION_EXPIRED),
            Triple("$expired/wisedu_cas_login_expired.html", JwProtocol.TYPE_ZF_NEW, Category.SESSION_EXPIRED),
            Triple("$expired/bnuz_es_default_login.html", JwProtocol.TYPE_BNUZ, Category.SESSION_EXPIRED),
            Triple("$expired/pku_iaaa_login_redirect.html", JwProtocol.TYPE_PKU, Category.SESSION_EXPIRED),
            Triple("$images/blank_no_table.html", JwProtocol.TYPE_ZF_NEW, Category.NO_TABLE_CONTAINER),
            Triple("$images/zf_image_cell.html", JwProtocol.TYPE_ZF_NEW, Category.IMAGE_OR_EMPTY_CELLS),
            Triple("adversarial/empty-semester/unknown_protocol_all_parsers_empty.html", JwProtocol.TYPE_ZF_NEW,
                Category.EMPTY_SEMESTER),
            Triple("adversarial/cross-fp-parsers/zf_old_table1_into_newzf.html", JwProtocol.TYPE_QZ_CRAZY,
                Category.WRONG_PROTOCOL),
        ).map { (path, type, category) -> Triple(fixture(path), type, category) to path } +
            (Triple("<table id='Table1'><tr><td>课程</td></tr></table>", JwProtocol.TYPE_ZF_NEW, Category.HEADER_NO_NODE) to
                "只有表头")
        val sensitive = Regex("(?i)sessionid|csrf|token|cookie|password|<html|<body|<script")
        for ((case, name) in cases) {
            val (html, type, category) = case
            val result = JwParseDiagnostics.classify(html, "https://jw.example.edu.cn/",
                JwSchoolInfo("T", "测试大学", "https://jw.example.edu.cn/", type), emptyList())
            assertEquals(name, category, result.category)
            assertEquals(name, 0, result.courseCount)
            assertFalse("$name: ${result.userMessage}", sensitive.containsMatchIn(result.userMessage))
            if (category == Category.SESSION_EXPIRED) assertTrue(name, "登录" in result.userMessage)
        }

        // 北京大学选课页本来就用 datagrid,不能提示协议选错。
        val pku = JwParseDiagnostics.classify(fixture("detection-pages/pku-elective-datagrid.html"),
            "https://elective.pku.edu.cn/", JwSchoolInfo("B", "北京大学", "https://elective.pku.edu.cn", JwProtocol.TYPE_PKU),
            emptyList())
        assertTrue("datagrid" in pku.matchedFeatures)
        assertFalse(pku.category == Category.WRONG_PROTOCOL)
    }
}
