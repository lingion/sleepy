package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * 逐校核实过的事实(跨仓验证、采集包、学生真机回传),防止批量改目录时回漂。
 * 依据见 docs/history 与各校适配记录;入口或协议真的变更时连同新证据一起改这里。
 */
class Schools179CrossValidationTest {

    private val json = File("src/main/assets/schools.json").readText()
    private val schools = JwImportViewModel.parseSchoolsJson(json).associateBy { it.name }

    /** [url] 带协议头时入口必须完全相同,否则只核对包含的片段;协议、状态、抓取开关和目录标识为空表示不约束。 */
    private class Fact(val name: String, val url: String, val type: String? = null, val status: String? = null,
        val fetch: Boolean? = null, val id: String? = null)

    @Test
    fun `verified schools keep their entry, protocol and status`() {
        val facts = listOf(
            // 学生真机导入成功后定案。
            Fact("宁波城市职业技术学院", "https://webvpn.nbcc.edu.cn/login", "classic_eams", "supported", true, "moe:4133012645"),
            Fact("南开大学", "https://eamis.nankai.edu.cn/", "classic_eams", "supported", true, "N_南开大学"),
            Fact("青岛城市学院", "http://jwgl.qdc.edu.cn/jwglxt/xtgl/login_slogin.html", "zf_new", "supported", false, "moe:4137013378"),
            Fact("同济大学 - 研究生", "https://1.tongji.edu.cn/", "tju", "grad_supported", false, "wakeup:fd1f929ef2d8152a969e"),
            Fact("江西科技师范大学", "https://cas-jxstnu-edu-cn-s.atrust.jxstnu.edu.cn/lyuapServer/login", "zf_new", "supported", false,
                "moe:4136011318"),
            Fact("青岛大学", "https://xjw.qdu.edu.cn/", "sg_asset", "supported"),
            Fact("南通理工学院（2023届及之后）", "zfjw.ntit.edu.cn", "zf_new", "supported"),
            Fact("临沂大学", "http://jwgl.lyu.edu.cn/jwglxt", "zf_new", "supported"),
            Fact("安徽第二医学院", "http://ehall.ahyz.cn/new/index.html", "wisedu"),
            // 采集包或官方页面定案。
            Fact("燕山大学", "https://cer.ysu.edu.cn/authserver/login?service=https%3A%2F%2Fyjsxt.ysu.edu.cn%2Fapi%2FcasLogin%2Fysu",
                "boya_pp", "grad_supported"),
            Fact("吉林工商学院", "jwxt.jlbtc.edu.cn", "chaoxing", "supported"),
            Fact("湖北商贸学院", "jwxt.hbc.edu.cn", "zf_new", "supported"),
            Fact("广东医科大学", "jw.gdmu.edu.cn", "zf_new", "supported"),
            Fact("广州医科大学", "https://jwgl.gzhmu.edu.cn/jsxsd", "qz", "supported"),
            // 选课系统未登录时直接返回错误页,只有 SEP 根地址能登录。
            Fact("中国科学院大学", "https://sep.ucas.ac.cn/", "ucas", "supported"),
            Fact("浙江财经大学", "http://jwxt.zufe.edu.cn/sso/driotlogin", "zf_new"),
            Fact("广州大学 - 研究生", "", "gzhuyjs", "grad_unverified", false),
            Fact("浙江邮电职业技术学院", "https://www.zptc.cn", "zptc", "unverified", false),
            // 协议按实际系统改判过。
            Fact("郑州大学西亚斯国际学院", "jwxt.sias.edu.cn", "classic_eams"),
            Fact("郑州航空工业管理学院", "", "classic_eams"),
            Fact("西安建筑科技大学", "", "classic_eams"),
            Fact("齐鲁工业大学", "jw.qlu.edu.cn", "zf_new"),
            Fact("浙江万里学院", "", "zf_new"),
            Fact("湖南城市学院", "rzpt.hncu.edu.cn", "qz"),
            Fact("华南农业大学", "", "qz"),
            Fact("潍坊学院", "jw.wfu.edu.cn", "qz"),
            Fact("渭南师范学院", "", "zf_new"),
            Fact("茂名职业技术学院", "", "zf_new"),
            Fact("西安外事学院", "jwxt.xaiu.edu.cn", "zf_new"),
            Fact("辽宁工业大学", "jwglxt.lnut.edu.cn", "zf_new"),
            Fact("成都理工大学", "", "qz"),
            Fact("东华大学", "", "wisedu"),
            Fact("三峡大学", "", "wisedu"),
            Fact("华东交通大学", "", "sg_asset"),
            // 旧入口已失效,换成核实过的新域名。
            Fact("徐州医科大学", "jwpt.xzhmu.edu.cn"),
            Fact("徐州幼儿师范高等专科学校", "jwgl.xzyz.edu.cn"),
            Fact("浙江农林大学", "jwxt.zafu.edu.cn"),
            Fact("南宁师范大学", "jw.nnnu.edu.cn"),
            Fact("南昌大学", "jwpt.ncu.edu.cn"),
            Fact("南京师范大学中北学院", "zbjw.nnudy.edu.cn"),
            Fact("西南民族大学", "jwglxt/xtgl/login_slogin.html"),
            Fact("中国矿业大学徐海学院", "jwxt.cumtxh.cn"),
            Fact("成都理工大学工程技术学院", "jwgl.cdutetc.cn"),
            Fact("长春大学", "jwxt.ccu.edu.cn"),
            Fact("杭州电子科技大学", "newjw.hdu.edu.cn"),
            Fact("广东海洋大学", "jw.gdou.edu.cn"),
            Fact("嘉兴南湖学院", "jwzx.jxnhu.edu.cn"),
            Fact("济南大学", "jwgl.ujn.edu.cn"),
            Fact("江苏工程职业技术学院", "jw.jcet.edu.cn"),
            Fact("青岛科技大学", "jwglxt.qust.edu.cn"),
            Fact("湖南科技大学", "kdjw.hnust.edu.cn"),
            Fact("湖南科技大学潇湘学院", "xxjw.hnust.edu.cn"),
            Fact("四川大学", "zhjw.scu.edu.cn"),
            Fact("重庆交通大学", "jwgln.cqjtu.edu.cn"),
            Fact("福建师范大学", "jwglxt.fjnu.edu.cn/jwglxt/"),
            Fact("河南工程学院", "jwgl.haue.edu.cn"),
            Fact("四川轻化工大学", "jwgl.suse.edu.cn"),
            Fact("苏州科技大学天平学院", "tpjw-n.usts.edu.cn"),
            Fact("山西工程技术学院", "xsjw.sxit.edu.cn"),
            Fact("湖北医药学院", "https://jw.hbmu.edu.cn"),
            Fact("山东第二医科大学", "http://jwgl.sdsmu.edu.cn/jwglxt", "zf_new", "supported"),
            Fact("哈尔滨商业大学", "jw.hrbcu.edu.cn"),
        )
        val drifted = facts.filterNot { fact ->
            val school = schools[fact.name]
            val sameEntry = if (fact.url.startsWith("http")) fact.url == school?.url else fact.url in school?.url.orEmpty()
            school != null && sameEntry && (fact.id ?: school.catalogId) == school.catalogId && (fact.type ?: school.type) == school.type &&
                (fact.status ?: school.status) == school.status && (fact.fetch ?: school.enableFetch) == school.enableFetch
        }.map { fact -> fact.name to schools[fact.name] }
        assertEquals(emptyList<Pair<String, JwSchoolInfo?>>(), drifted)
    }

    @Test
    fun `renamed and withdrawn schools do not come back`() {
        for (old in listOf("滨州医学院", "潍坊医学院", "嘉兴学院南湖学院", "信阳师范学院", "三峡电力职业学院")) {
            assertEquals(old, null, schools[old])
        }
        assertEquals(true, "信阳师院" in schools.getValue("信阳师范大学").aliases)
        // 滨州医学院更名为山东医药大学,潍坊医学院更名为山东第二医科大学,是两所学校。
        assertFalse("滨州医学院" in schools.getValue("山东第二医科大学").aliases)
        assertFalse("潍坊医学院" in schools.getValue("山东医药大学").aliases)
        // 已转设、内网化或复制错误的条目不能标为已支持。
        for (name in listOf("广西大学行健文理学院", "广东环境保护工程职业学院", "广西师范学院")) {
            assertEquals(name, false, schools[name]?.isSupported ?: false)
        }
    }

    @Test
    fun `entries never use sold domains or private addresses`() {
        val unreachable = Regex("""https?://(10\.|172\.(1[6-9]|2\d|3[01])\.|192\.168\.)|caie\.org/""")
        assertEquals(emptyList<String>(), schools.values.filter { unreachable.containsMatchIn(it.url) }.map { it.name })
    }
}
