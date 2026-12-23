package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 学校条目的准入状态与 schools.json 读取规则。 */
class JwSchoolInfoTest {

    private fun parse(vararg entries: String) = JwImportViewModel.parseSchoolsJson(entries.joinToString(",", "[", "]"))
    private fun entry(status: String?, type: String = "\"qz\"", url: String = "https://jw.example.edu/") =
        parse("""{"name":"测试大学","sortKey":"T","url":"$url","type":$type${status?.let { ""","status":"$it"""" }.orEmpty()}}""").single()

    @Test
    fun `status decides support, admission and graduate scope`() {
        // 状态文本 -> 读取后的状态、已支持、可导入、研究生、待适配
        for ((status, expected) in mapOf(
            null to listOf("supported", true, true, false, false),
            "" to listOf("supported", true, true, false, false),
            "supported" to listOf("supported", true, true, false, false),
            "grad_supported" to listOf("grad_supported", true, true, true, false),
            "unverified" to listOf("unverified", false, true, false, false),
            "grad_unverified" to listOf("grad_unverified", false, true, true, false),
            "pending" to listOf("pending", false, false, false, true),
            "grad_pending" to listOf("grad_pending", false, false, true, true),
            "legacy" to listOf("legacy", false, false, false, false),
            "garbage_value" to listOf("pending", false, false, false, true),
        )) {
            val school = entry(status)
            assertEquals("$status", expected,
                listOf(school.status, school.isSupported, school.canImport, school.isGrad, school.isPending))
        }
    }

    @Test
    fun `unverified schools need a safe web URL and a known protocol`() {
        for (url in listOf("", "javascript:alert(1)", "file:///tmp/page", "https:///missing-host", "https://user@school.edu/")) {
            assertFalse(url, entry("unverified", url = url).canImport)
        }
        assertFalse(entry("unverified", type = "\"future_protocol\"").canImport)
        assertEquals("JSON null 不能变成字符串", null, entry("unverified", type = "null").type)
        assertFalse(entry("unverified", type = "null").canImport)
        assertFalse(entry("supported", url = "").hasUrl)
    }

    @Test
    fun `catalog identity survives edits and audit blocks are skipped`() {
        val schools = parse(
            """{"name":"测试学校","sortKey":"T","catalogId":"source:123","url":"https://jw.example.edu/","type":"qz","enableFetch":true}""",
            """{"__audit_status__":{"nxdomain":[{"name":"X大学","url":"http://nx.edu/","type":"qf"}]}}""",
            """{"_legacy_entry":{"name":"Y大学"}}""",
        )
        val school = schools.single()
        assertTrue(school.enableFetch)
        assertEquals("source:123", school.copy(name = "新校名", url = "https://new.edu/").stableKey)
        assertEquals("旧数据没有目录标识", "T_测试大学", entry(null).stableKey)
        assertFalse(entry(null).enableFetch)
        assertEquals(listOf("T|ceshidaxue", "T|测试大学", "★|测试大学"), listOf(entry(null).copy(sortKeyFull = "ceshidaxue"),
            entry(null), entry(null).copy(sortKey = "")).map { it.sortOrderKey })
    }
}
