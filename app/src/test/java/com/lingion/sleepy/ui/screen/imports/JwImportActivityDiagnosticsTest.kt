package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwParseDiagnostics
import com.lingion.sleepy.data.jw.JwParseDiagnostics.Category
import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 抓取失败后给用户看的说明:每种原因说法不同,受限学校补充换网络的提示,原因不明时带上页面特征。 */
class JwImportActivityDiagnosticsTest {
    private fun school(type: String, url: String) = JwSchoolInfo("S", "某校", url, type, aliases = emptyList(), sortKeyFull = "s")
    private val linyi = school(JwProtocol.TYPE_ZF_NEW, "http://jwgl.lyu.edu.cn/jwglxt")
    private val qz = school(JwProtocol.TYPE_QZ, "http://jwgl.sdust.edu.cn")
    private val plain = school(JwProtocol.TYPE_PKU, "https://elective.pku.edu.cn")

    private fun message(category: Category, school: JwSchoolInfo) = DiagMapper.mapForTest(
        JwParseDiagnostics.Result(category, emptyList(), listOf("kbtable", "img_in_table"), 0, ""), school,
    )

    @Test
    fun everyFailureIsExplainedWithAdviceForTheSchool() {
        assertEquals(Category.entries.size, Category.entries.map { message(it, plain) }.toSet().size)
        for (category in Category.entries) {
            val base = message(category, plain)
            assertTrue("$category", base.startsWith("某校") && "强智" !in base && "校园网" !in base)
            assertTrue("$category", message(category, linyi).startsWith(base) && "校园网或 VPN" in message(category, linyi))
            assertTrue("$category", message(category, qz).startsWith(base) && "强智教务长时间无法加载" in message(category, qz))
        }
        assertTrue("会话已过期" in message(Category.SESSION_EXPIRED, plain))
        assertTrue("kbtable/img_in_table" in message(Category.UNKNOWN_EMPTY, plain))
    }
}
