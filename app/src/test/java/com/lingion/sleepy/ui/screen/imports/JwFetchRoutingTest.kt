package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwProtocol
import org.junit.Assert.assertEquals
import org.junit.Test

class JwFetchRoutingTest {
    @Test fun `declared type and page address decide whether the ZF fetch runs`() {
        for ((type, url, expected) in listOf(
            Triple(JwProtocol.TYPE_ZF_NEW, "", true),
            Triple(null, "https://jw.example.edu.cn/JWGLXT/index", true),
            Triple(null, "https://jw.example.edu.cn/kbcx/index", true),
            // 网页代理会改写地址,只剩加密的主机段。
            Triple(null, "https://vpn.example.edu.cn/http/7f3a9c/index", true),
            // 强智 IEAS 的地址里也有 kbcx,声明的类型和页面地址都优先于正方特征。
            Triple(JwProtocol.TYPE_QZ_IEAS, "https://vpn.example.edu.cn/http/7f3a9c/kbcx/index", false),
            Triple(JwProtocol.TYPE_ZF_NEW, "https://vpn.example.edu.cn/http/7f3a9c/IEAS2.1/kbcx/index", false),
            Triple(JwProtocol.TYPE_ZF, "", false),
            Triple(JwProtocol.TYPE_ZF, "https://jw.example.edu.cn/xskbcx.aspx", false),
            Triple(JwProtocol.TYPE_ZF, "https://jw.example.edu.cn/jsxsd/xskb/xskb_list.do", false),
        )) assertEquals("$type $url", expected, shouldUseZfNewFetch(type, url))
    }
}
