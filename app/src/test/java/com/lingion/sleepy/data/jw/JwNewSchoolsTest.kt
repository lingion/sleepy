package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T12 合约: 临沂大学条目 + schools.json status 字段接入 + 审计块过滤
 *
 * 纯 JVM 单测: 无 Android 依赖, 只依赖 org.json + JUnit4。
 * schools.json 通过 classpath 加载，由 Gradle 从主资产生成。
 */
class JwNewSchoolsTest {

    /** 加载由 Gradle 生成的学校目录测试资源。 */
    private fun loadSchoolsJson(): String = requireNotNull(
        javaClass.classLoader?.getResourceAsStream("jw/schools.json")
    ) { "缺少自动生成的 jw/schools.json，请通过 Gradle 运行测试。" }
        .bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** 走生产同源解析路径(companion static, T12 方案 A) */
    private fun parse(text: String): List<JwSchoolInfo> = JwImportViewModel.parseSchoolsJson(text)

    // -------- 1. 学校条目存在性 + 字段正确性 --------

    @Test
    fun `Zhejiang University of Finance and Economics uses student SSO login`() {
        val schools = parse(loadSchoolsJson())
        val zufe = schools.single { it.name == "浙江财经大学" }
        assertEquals("学生入口必须使用统一身份认证地址", "http://jwxt.zufe.edu.cn/sso/driotlogin", zufe.url)
        assertEquals("浙江财经大学仍使用新版正方协议", "zf_new", zufe.type)
    }

    @Test
    fun `Linyi University is the single zf_new entry under sortKey L`() {
        val schools = parse(loadSchoolsJson())
        val lyu = schools.single { it.name == "临沂大学" }
        assertEquals("L", lyu.sortKey)
        assertEquals("linyidaxue", lyu.sortKeyFull)
        assertEquals("http://jwgl.lyu.edu.cn/jwglxt", lyu.url)
        assertEquals("zf_new", lyu.type)
        assertEquals(lyu.type, JwImportViewModel.detectProtocolFromUrlForTest(lyu.url))
        for (alias in listOf("lyu", "lyu.edu.cn", "linyidaxue")) {
            assertTrue("缺少别名 $alias", alias in lyu.aliases)
        }
        assertTrue(lyu.isSupported)
        assertTrue(lyu.canImport)
    }

    @Test
    fun `AHYZ uses the verified import entry URL`() {
        val schools = parse(loadSchoolsJson())
        val ahyz = schools.single { it.name == "安徽第二医学院" }
        assertEquals("http://ehall.ahyz.cn/new/index.html", ahyz.url)
        assertEquals(JwProtocol.TYPE_WISEDU, ahyz.type)
    }

    // -------- 2. parseSchoolsJson 读取 status 字段 --------

    @Test
    fun `parseSchoolsJson reads explicit status values`() {
        val mini = """
            [
              {"sortKey": "Z", "name": "测试A", "url": "https://a.edu/", "type": "zf_new", "aliases": [], "sortKeyFull": "a"},
              {"sortKey": "Z", "name": "测试B", "url": "https://b.edu/", "type": "qz", "aliases": [], "sortKeyFull": "b", "status": "pending"},
              {"sortKey": "Z", "name": "测试C", "url": "https://c.edu/", "type": "urp", "aliases": [], "sortKeyFull": "c", "status": "legacy"},
              {"sortKey": "Z", "name": "测试D", "url": "https://d.edu/", "type": "wisedu", "aliases": [], "sortKeyFull": "d", "status": "grad_supported"},
              {"sortKey": "Z", "name": "测试E", "url": "https://e.edu/", "type": "urp_new", "aliases": [], "sortKeyFull": "e", "status": "grad_pending"}
            ]
        """.trimIndent()
        val parsed = parse(mini)
        assertEquals(5, parsed.size)
        assertEquals(JwSchoolInfo.STATUS_SUPPORTED, parsed[0].status)
        assertEquals(JwSchoolInfo.STATUS_PENDING, parsed[1].status)
        assertEquals(JwSchoolInfo.STATUS_LEGACY, parsed[2].status)
        assertEquals(JwSchoolInfo.STATUS_GRAD_SUPPORTED, parsed[3].status)
        assertEquals(JwSchoolInfo.STATUS_GRAD_PENDING, parsed[4].status)
        assertTrue(parsed[0].isSupported)
        assertFalse(parsed[1].isSupported)
        assertFalse(parsed[2].isSupported)
        assertTrue(parsed[3].isSupported)
        assertFalse(parsed[4].isSupported)
        assertFalse(parsed[0].isGrad)
        assertTrue(parsed[3].isGrad)
        assertTrue(parsed[4].isGrad)
    }

    @Test
    fun `parseSchoolsJson defaults status to supported when missing or blank`() {
        val mini = """
            [
              {"sortKey": "Z", "name": "测试X", "url": "https://x.edu/", "type": "zf_new", "aliases": [], "sortKeyFull": "x"},
              {"sortKey": "Z", "name": "测试Y", "url": "https://y.edu/", "type": "qz", "aliases": [], "sortKeyFull": "y", "status": ""}
            ]
        """.trimIndent()
        val parsed = parse(mini)
        assertEquals(2, parsed.size)
        assertEquals(JwSchoolInfo.STATUS_SUPPORTED, parsed[0].status)
        assertEquals(JwSchoolInfo.STATUS_SUPPORTED, parsed[1].status)
    }

    @Test
    fun `parseSchoolsJson normalizes unknown status values to pending`() {
        val mini = """
            [{"sortKey": "Z", "name": "测试Z", "url": "https://z.edu/", "type": "qz", "aliases": [], "sortKeyFull": "z", "status": "garbage_value"}]
        """.trimIndent()
        val parsed = parse(mini)
        assertEquals(1, parsed.size)
        assertEquals(JwSchoolInfo.STATUS_PENDING, parsed[0].status)
        assertFalse(parsed[0].canImport)
    }

    @Test
    fun `catalog identity fetch switch and unverified status survive loading`() {
        val school = parse("""[{"name":"测试学校","catalogId":"source:123","status":"unverified","url":"https://jw.example.edu/","type":"qz","enableFetch":true}]""").single()
        assertEquals("source:123", school.stableKey)
        assertTrue(school.enableFetch)
        assertTrue(school.isUnverified)
        assertTrue(school.canImport)
        assertFalse(school.isSupported)
    }

    @Test fun `null absent and unknown protocols cannot enable unverified entries`() {
        val parsed = parse("""[
            {"name":"Null","type":null,"url":"https://jw.example.edu/","status":"unverified"},
            {"name":"Absent","url":"https://jw.example.edu/","status":"unverified"},
            {"name":"Unknown","type":"future_protocol","url":"https://jw.example.edu/","status":"unverified"}
        ]""")
        assertEquals(null, parsed[0].type)
        assertEquals(null, parsed[1].type)
        assertTrue(parsed.none { it.canImport })
    }

    // -------- 3. 审计块过滤 --------

    @Test
    fun `parseSchoolsJson skips audit block entries whose keys start with underscore`() {
        val mini = """
            [
              {"sortKey": "L", "name": "临沂大学", "url": "http://jwgl.lyu.edu.cn/jwglxt", "type": "zf_new", "aliases": ["lyu"], "sortKeyFull": "linyidaxue"},
              {"__audit_status_2026_08_30__": {"__note__": "T12 audit snapshot", "nxdomain": [{"name": "X大学", "url": "http://nx.edu/", "type": "qf"}]}},
              {"_legacy_entry": {"name": "Y大学"}}
            ]
        """.trimIndent()
        val parsed = parse(mini)
        assertEquals("审计块必须被过滤, 只剩 1 条运行时条目", 1, parsed.size)
        assertEquals("临沂大学", parsed[0].name)
        assertFalse(parsed.any { it.name == "X大学" })
        assertFalse(parsed.any { it.name == "Y大学" })
    }
}
