package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 学校目录声明的协议决定走哪个解析器；行号换算类协议无法自动识别，声明错就会静默错节。 */
class JwSchoolCatalogContractTest {
    @Test fun `已适配学校保持各自协议与导入状态`() {
        val schools = JwImportViewModel.parseSchoolsJson(checkNotNull(javaClass.getResource("/jw/schools.json")).readText()).groupBy { it.name }
        val verified = setOf("安徽工业大学", "北京林业大学", "华东理工大学", "南京理工大学", "西南交通大学")
        for ((name, type) in listOf("吉林化工大学" to "jlict_qz_old", "安徽工业大学" to "qz_ahut", "北京林业大学" to "qz_bjfu", "华东理工大学" to "qz_ecust",
            "南京农业大学" to "qz_single_node", "南京理工大学" to "qz_njust", "青岛农业大学" to "qz_bjfu", "西南医科大学" to "qz_single_node",
            "上海工程技术大学高等职业技术学院" to "simc", "上海市高级技工学校" to "simc", "西南交通大学" to "yethan",
            "广州软件学院" to "seig", "广州大学华软软件学院" to "seig"))
            assertEquals(name, Triple(type, true, name !in verified), schools.getValue(name).single().run { Triple(this.type, canImport, isUnverified) })
        val swjtu = schools.getValue("西南交通大学").single()
        assertEquals("https://yhxt.swjtu.edu.cn/" to "xinanjiaotongdaxue", swjtu.url to swjtu.sortKeyFull)
    }
}
