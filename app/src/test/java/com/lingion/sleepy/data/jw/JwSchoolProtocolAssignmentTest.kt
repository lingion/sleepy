package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 学校目录中已核实的协议归属。未经真实账号验证的学校必须保持未验证标记。 */
class JwSchoolProtocolAssignmentTest {
    private val schools = JwImportViewModel.parseSchoolsJson(javaClass.getResource("/jw/schools.json")!!.readText())

    @Test fun `unverified schools use their native protocol`() {
        for ((type, names) in mapOf(
            "aic" to listOf("上海出版印刷高等专科学校", "广东女子职业技术学院", "成都职业技术学院", "湖北城市建设职业技术学院",
                "湖北生物科技职业学院", "湘潭医卫职业技术学院", "赣州师范高等专科学校", "辽宁职业学院"),
            "gdei" to listOf("广东省外语艺术职业学院", "广东第二师范学院", "广西信息职业技术学院", "江西应用科技学院", "泸州医疗器械职业学院"),
            "fstvc" to listOf("福州职业技术学院", "福州软件职业技术学院", "福建体育职业技术学院"),
            "hbmzu" to listOf("恩施职业技术学院"), "nua" to listOf("南京艺术学院"), "ccibe" to listOf("重庆对外经贸学院"),
            "cppu" to listOf("中国人民警察大学"), "shcc" to listOf("上海海关学院"), "cnu" to listOf("长春师范大学"),
            "jlu_post" to listOf("吉林大学新研究生管理系统2022 - 研究生"),
        )) for (name in names) {
            val school = schools.single { it.name == name }
            assertEquals(name, type, school.type)
            assertTrue(name, school.isUnverified)
        }
    }

    @Test fun `schools sharing a family parser are not moved to a school specific protocol`() {
        for ((name, type) in mapOf("安徽信息工程学院" to "zf_new", "华中科技大学" to "sg_asset", "福建信息职业技术学院" to "sg_asset",
            "上海科技大学 - 研究生" to "shtu_post_2024", "上海科技大学（新） - 研究生" to "shtu_post_2024",
            "青岛大学" to "sg_asset", "南通理工学院（2023届及之后）" to "zf_new", "北京理工大学" to "wisedu", "中南大学" to "qz",
            "华南理工大学" to "zf_new", "山东大学（威海）" to "qz", "合肥工业大学" to "eams5")) {
            assertEquals(name, type, schools.single { it.name == name }.type)
        }
        for ((id, type) in mapOf("moe:4136011318" to "zf_new", "wakeup:fd1f929ef2d8152a969e" to "tju", "moe:4137013378" to "zf_new")) {
            assertEquals(id, type, schools.single { it.catalogId == id }.type)
        }
        val xju = schools.single { it.name == "新疆大学" }
        assertEquals(listOf("xju_post", "https://yjspy.xju.edu.cn/Gstudent/Default.aspx", true, true, "xinjiangdaxue", "X"),
            listOf(xju.type, xju.url, xju.isSupported, xju.isGrad, xju.sortKeyFull, xju.sortKey))
    }

    @Test fun `schools without a usable entry stay unroutable even when a parser exists`() {
        assertTrue(JwParserRegistry.supports("ruc"))
        for (name in listOf("桂林电子科技大学北海校区", "中国人民大学（微人大） - 研究生")) {
            val school = schools.firstOrNull { it.name == name } ?: continue
            assertTrue(name, school.url.isNullOrEmpty() && school.type == null)
        }
    }
}
