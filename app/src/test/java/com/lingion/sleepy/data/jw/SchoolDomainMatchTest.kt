package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 用户输入门户网址时换成同一学校的目录条目(issue #25:输入 one.hfut.edu.cn 后得到零门课程)。
 * 换错学校比不换更糟,所以有歧义、未验证或经 WebVPN 改写的网址都不映射。
 */
class SchoolDomainMatchTest {

    private val hfut = JwSchoolInfo("H", "合肥工业大学", "https://jxglstu.hfut.edu.cn/eams5-student/for-std/course-table", "eams5")
    private val undergraduate = JwSchoolInfo("T", "本科", "https://jw.example.edu.cn/ug", "qz", catalogId = "one")
    private val graduate = undergraduate.copy(name = "研究生", url = "https://grad.example.edu.cn/", catalogId = "two")
    private val unverified = graduate.copy(status = JwSchoolInfo.STATUS_GRAD_UNVERIFIED)

    private fun match(expected: JwSchoolInfo?, url: String, vararg catalog: JwSchoolInfo) =
        assertEquals(url, expected, SchoolDomainMatch.matchSchool(url, catalog.toList()))

    @Test
    fun `portal hosts map to the only supported school of that domain`() {
        for (url in listOf("https://one.hfut.edu.cn/", "https://cas.hfut.edu.cn/cas/login", "https://www.hfut.edu.cn")) {
            match(hfut, url, hfut, undergraduate)
        }
        for (url in listOf(
            "https://webvpn.hfut.edu.cn/http/77726476706e697374/eams5-student/for-std/course-table",
            "https://webvpn.hfut.edu.cn/webvpn/jxglstu.hfut.edu.cn/eams5-student",
            "https://jxglstu.webvpn.hfut.edu.cn/eams5-student/for-std/course-table",
            "https://portal.other.edu.cn/", "", "not a url at all",
            "file://jw.hfut.edu.cn/timetable", "https://person@one.hfut.edu.cn/",
        )) match(null, url, hfut)
        match(null, "https://portal.hfut.edu.cn/", hfut.copy(status = JwSchoolInfo.STATUS_PENDING))
        match(null, "https://portal.hfut.edu.cn/", hfut.copy(url = ""))
    }

    @Test
    fun `sibling entries need an exact host or address and unverified ones never redirect`() {
        match(graduate, graduate.url, undergraduate, graduate)
        match(undergraduate, "https://jw.example.edu.cn/other", undergraduate, graduate)
        match(null, "https://portal.example.edu.cn/", undergraduate, graduate)
        val sameHost = graduate.copy(url = "https://jw.example.edu.cn/grad")
        match(sameHost, sameHost.url, undergraduate, sameHost)
        match(null, "https://jw.example.edu.cn/other", undergraduate, sameHost)

        match(undergraduate, undergraduate.url, undergraduate, unverified)
        match(null, unverified.url, undergraduate, unverified)
        match(null, "https://portal.example.edu.cn/", undergraduate, unverified)
        match(null, unverified.url, unverified)
    }

    @Test
    fun `typed address offers exact identities, otherwise the portal school or a custom entry`() {
        fun select(expected: List<JwSchoolInfo>, url: String, vararg catalog: JwSchoolInfo) =
            assertEquals(url, expected, SchoolDomainMatch.selectionsForUrl(url, catalog.toList(), "zf_new", "Custom"))
        val exact = unverified.copy(url = "https://jw.example.edu/login?app=one#student")
        select(listOf(exact), "https://JW.EXAMPLE.EDU:443/login?app=one#student", exact)
        val pending = exact.copy(status = JwSchoolInfo.STATUS_PENDING)
        select(listOf(pending), pending.url, pending)
        val shared = undergraduate.copy(url = exact.url)
        select(listOf(exact, shared), exact.url, exact, shared)
        select(listOf(shared, exact), exact.url, shared, exact)
        for ((entry, typed) in listOf("http://jw.example.edu" to "http://jw.example.edu:80/",
            "http://jw.example.edu/" to "http://jw.example.edu")) {
            val root = exact.copy(url = entry)
            select(listOf(root), typed, root)
        }
        select(listOf(hfut), "https://one.hfut.edu.cn/", hfut)

        for (url in listOf("https://jw.example.edu/other", "https://portal.example.edu/",
            "http://jw.example.edu:443/login?app=one#student", "https://jw.example.edu/login?app=two#student", "https://jw.example.edu/login?app=one#teacher")) {
            val custom = SchoolDomainMatch.selectionsForUrl(url, listOf(exact), "zf_new", "Custom").single()
            assertEquals(listOf("Custom", url, "zf_new", true), listOf(custom.name, custom.url, custom.type, custom.canImport))
        }
    }

    /** 与 WebView 证书豁免共用同一实现。 */
    @Test
    fun `registrable domain keeps three labels under academic suffixes`() {
        for ((host, domain) in mapOf("one.hfut.edu.cn" to "hfut.edu.cn", " ONE.HFUT.EDU.CN. " to "hfut.edu.cn",
            "www.ox.ac.uk" to "ox.ac.uk",
            "www.hku.edu.hk" to "hku.edu.hk", "jw.ntu.edu.tw" to "ntu.edu.tw", "a.u-tokyo.ac.jp" to "u-tokyo.ac.jp",
            "a.b.example.cn" to "example.cn", "a.b.example.com" to "example.com", "localhost" to "localhost", "edu.cn" to "edu.cn")) {
            assertEquals(host, domain, SchoolDomainMatch.registrableDomain(host))
        }
    }
}
