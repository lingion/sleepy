package com.lingion.sleepy.data.jw

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassicEamsWebVpnTest {
    private fun school(url: String, type: String?, enableFetch: Boolean) =
        JwSchoolInfo(sortKey = "测", name = "测试校", url = url, type = type, enableFetch = enableFetch)

    @Test
    fun `initialDesktopUa 仅 NBCC-Q1 门户形态为 true`() {
        // NBCC-Q1: 门户 /login + classic_eams + enableFetch → true
        assertTrue(ClassicEamsWebVpn.initialDesktopUa(
            school("https://webvpn.nbcc.edu.cn/login", JwProtocol.TYPE_CLASSIC_EAMS, true)))
        // NBCC hex 段深层路径同样吃门户 host → true
        assertTrue(ClassicEamsWebVpn.initialDesktopUa(
            school("https://webvpn.nbcc.edu.cn/https/77726476/eams/courseTableForStd.action",
                JwProtocol.TYPE_CLASSIC_EAMS, true)))
        // NBCC-Q2: jwgl.webvpn 直链 host 非门户 → false
        assertFalse(ClassicEamsWebVpn.initialDesktopUa(
            school("https://jwgl.webvpn.nbcc.cn/eams/courseTableForStd.action",
                JwProtocol.TYPE_CLASSIC_EAMS, true)))
        // 任一既有 classic_eams 校 (enableFetch=false) → false
        assertFalse(ClassicEamsWebVpn.initialDesktopUa(
            school("https://jwgl.hpu.edu.cn/eams/courseTableForStd.action",
                JwProtocol.TYPE_CLASSIC_EAMS, false)))
        // classic_eams + enableFetch 但非 NBCC 门户 host (假设第二校) → false
        assertFalse(ClassicEamsWebVpn.initialDesktopUa(
            school("https://webvpn.other.edu.cn/login", JwProtocol.TYPE_CLASSIC_EAMS, true)))
        // NBCC 门户 host 但 type 不同 → false
        assertFalse(ClassicEamsWebVpn.initialDesktopUa(
            school("https://webvpn.nbcc.edu.cn/login", "shuwei_json", true)))
        // url 非法/为空 → false
        assertFalse(ClassicEamsWebVpn.initialDesktopUa(school("", JwProtocol.TYPE_CLASSIC_EAMS, true)))
        assertFalse(ClassicEamsWebVpn.initialDesktopUa(school("ht tp://bad url", JwProtocol.TYPE_CLASSIC_EAMS, true)))
    }
}
