package com.lingion.sleepy.data.jw

import org.junit.Assert.assertTrue
import org.junit.Test

class JwImportViewModelBridgeTest {
    @Test
    fun `NEU fetch JS follows the mobile schedule API sequence`() {
        val js = com.lingion.sleepy.ui.screen.imports.NEU_FETCH_JS
        assertTrue(js.contains("/jwapp/sys/homeapp/api/home/currentUser.do"))
        assertTrue(js.contains("getMyScheduledCampus.do?termCode="))
        assertTrue(js.contains("getMyScheduleDetail.do"))
        assertTrue(js.contains("termCode="))
        assertTrue(js.contains("campusCode="))
        assertTrue(js.contains("type=term"))
        assertTrue(js.contains("arrangedList"))
        assertTrue(js.contains("onWiseduResult"))
        // 2026-09-19 byxt.buaa.edu.cn 加入同协议族: host 闸从单域名字面量扩为 NEU_HOSTS 白名单数组
        assertTrue("host 闸必须为 NEU_HOSTS 白名单 (NEU + byxt)",
            js.contains("NEU_HOSTS = ['jwxt.neu.edu.cn', 'byxt.buaa.edu.cn']"))
        assertTrue(js.contains("isSupportedHost"))
    }
}
