package com.lingion.sleepy.data.jw

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 有专门适配或入口事故记录的学校：条目必须指向对应协议和真实登录入口。 */
class JwSchoolEntriesTest {
    private val schools = JwImportViewModel.parseSchoolsJson(File("src/main/assets/schools.json").readText())

    @Test fun `adapted schools keep their protocol and entry`() {
        for ((name, type) in mapOf("北京电影学院" to "bfa", "复旦大学个人数据中心" to "fdu", "复旦大学个人数据中心 - 研究生" to "fdu",
            "复旦大学 - 研究生" to "fdu", "浙江交通职业技术学院" to "ztvtit")) {
            val school = schools.single { it.name == name }
            assertEquals(name, type, school.type)
            assertTrue(name, school.isUnverified)
        }
        val cqu = schools.single { it.name == "重庆大学" }
        assertEquals(listOf("cqu", "https://my.cqu.edu.cn/", "chongqingdaxue", true), listOf(cqu.type, cqu.url, cqu.sortKeyFull, cqu.isSupported))
        assertTrue("cqu" in cqu.aliases)
        val jou = schools.single { it.name == "江苏海洋大学" }
        assertEquals(listOf("zf", "https://zf.jou.edu.cn/login_cas.aspx", "J", "jiangsuhaiyangdaxue", true),
            listOf(jou.type, jou.url, jou.sortKey, jou.sortKeyFull, jou.isSupported))
        // jwapp 根路径只返回 EMAP 欢迎语、不触发登录，必须走 forceCas 统一认证入口。
        assertTrue(schools.single { it.name == "武汉理工大学" }.url.let { "homeapp/index.do" in it && "forceCas=1" in it })
    }
}
