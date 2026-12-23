package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** 协议识别:每个网址锚点、网页指纹和让路顺序各一行。期望 null 表示交给下一层判断。 */
class JwProtocolDetectionTest {

    @Test
    fun `URL markers select a protocol in priority order`() {
        val hex = "https://webvpn.example.edu.cn/http/7f3a9c"
        listOf(
            // 金智及同路径的专属学校
            "https://jwgl.hrbeu.edu.cn/jwapp/sys/wdkb/modules/xskcb/xskcb.do" to "wisedu",
            "https://byxt.buaa.edu.cn/jwapp/sys/homeapp/index.do" to "neu",
            "https://byxt.buaa.edu.cn/" to "neu",
            "http://jw.nuit.edu.cn/jwapp/sys/homeapp/home/index.html" to "nuit",
            "https://i.kust.edu.cn/" to "kust",
            // 树维
            "https://tam.nwupl.edu.cn/eams/courseTableForStd.action" to "classic_eams",
            "https://lxjw.lixin.edu.cn/edu/lesson/std/timetable!courseTable.action" to "classic_eams",
            "https://eamis.nankai.edu.cn/" to null, // 根地址没有路径指纹,由学校目录决定
            // 单校域名
            "https://xkgo.ucas.ac.cn:3000/course/personSchedule" to "ucas",
            // iEAS 路径里也有 /kbcx/,必须先于新正方
            "https://jwxt.buaa.edu.cn:7001/ieas2.1/kbcx/queryGrkb" to "qz_ieas",
            "https://jwxt-7001.e2.buaa.edu.cn/ieas2.1" to "qz_ieas",
            // 新旧正方
            "http://jwgl.sjzc.edu.cn/jwglxt/xtgl/login_slogin.html" to "zf_new",
            "https://jwgl.example.edu.cn/xtgl" to "zf_new",
            "http://jwgl.hebtu.edu.cn/xtgl/" to "zf_new",
            "https://qzu.example.edu.cn/jwglxt/xtgl/login_slogin.html" to "zf_new", // 域名里的 qz 不算强智
            "https://jwgl.example.edu.cn/jwglxt/kbcx/xskbcx_cxXsKb.html?from=default2.aspx" to "zf_new",
            "https://jw.usts.edu.cn/default2.aspx" to "zf",
            "https://jw.usts.edu.cn/xskbcx.aspx" to "zf",
            // 强智
            "http://jiaowu.tjutcm.edu.cn/jsxsd/xskb/xskb_list.do" to "qz",
            "http://jwxt.lyu.edu.cn/jxd" to "qz",
            "http://jwgl.sdust.edu.cn/Logon.do?method=logon" to "qz",
            "http://jwgl.sdust.edu.cn/verifycode.servlet" to "qz",
            "https://example.edu.cn/jxdvanced" to null,
            "https://myjxd.example.edu.cn/" to null,
            // 新旧 URP;只有域名带 urp 不足以判断
            "https://BKJW.EXAMPLE.EDU.CN/XKACTION.DO" to "urp",
            "https://jwxt.imu.edu.cn/student/thisSemesterCurriculum/callback" to "urp_new",
            "https://urpjw.example.edu.cn/courseSelect" to "urp_new",
            "https://urp.cqupt.edu.cn/courseTable/show" to null,
            // 乘方、北大、北师珠、湖南科大
            "https://jxfw.gdut.edu.cn/xsgrkbcx!xsAllKbList.action" to "cf",
            "https://zhjw.smu.edu.cn/new/xskb/list" to "cf",
            "https://elective.pku.edu.cn/elective2008/syllabusV2/" to "pku",
            "https://es.bnuz.edu.cn/default.aspx" to "bnuz",
            "http://kdjw.hnust.cn:8080/kdjw" to "hnust",
            "https://xxjw.hnust.edu.cn/" to "hnust",
            // 超星只认学校租户域名,学习通聚合域和仿冒后缀不算
            "https://hbut.jw.chaoxing.com/admin" to "chaoxing",
            "http://ynzi.fanya.chaoxing.com/portal/index!utp" to "chaoxing",
            "https://chaoxing.com/mooc-enc/video" to null,
            "https://jw.chaoxing.example.org/login" to null,
            "https://notjw.chaoxing.com.cn/x" to null,
            // WebVPN 三种改写:明文域名、十六进制路径、域名改写
            "https://webvpn.example.edu.cn/webvpn/jw.example.edu.cn/xskbcx.aspx" to "zf",
            "$hex/jwglxt/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151" to "zf_new",
            "https://http-jwxt-example-edu-cn-80.webvpn.example.edu.cn/jsxsd/xskb/xskb_list.do" to "qz",
            "$hex/jwapp/sys/wdkb/modules/xskcb/xskcb.do" to "wisedu",
            "$hex/student/courseSelect/thisSemesterCurriculum/callback" to "urp_new",
            "$hex/xkAction.do?actionType=6" to "urp",
            "$hex/hbut.jw.chaoxing.com/admin" to "chaoxing",
            "https://jwgl.webvpn.nbcc.cn/eams/courseTableForStd.action" to "classic_eams",
            "https://webvpn.nbcc.edu.cn/https/77726476706e69737468656265737421fae0/eams/courseTableForStd.action" to
                "classic_eams",
            // 改写后没有可靠网址指纹的协议交给网页判断
            "$hex/xsgrkbcx!xsAllKbList.action" to null,
            "https://webvpn.example.edu.cn/webvpn/elective.pku.edu.cn/elective2008/" to null,
            "$hex/default.aspx" to null,
            // 统一认证网关即使携带目标地址也不判断
            "https://cas.example.edu.cn/authserver/login?service=https://jwgl.example.edu.cn/jwglxt/" to null,
            "https://sso.example.edu.cn/cas/login" to null,
            "http://jwgl.sdust.edu.cn/" to null,
            "   " to null,
        ).forEach { (url, expected) ->
            assertEquals(url, expected, JwImportViewModel.detectProtocolFromUrlForTest(url))
        }
    }

    @Test
    fun `page fingerprints select a protocol and list the matched features`() {
        val zfNew = listOf("zftal-ui-", "title:教学管理信息服务平台")
        listOf(
            Page("detection-pages/wisedu-login", "wisedu", listOf("/jwapp/sys/")),
            Page("detection-pages/zf-new-login", "zf_new", zfNew),
            Page("detection-pages/zf-old-login", "zf", listOf("__VIEWSTATE")),
            Page("detection-pages/qz-base-login", "qz", listOf("verifycode.servlet", "/framework/", "qzdatasoft.com")),
            Page("detection-pages/qz-base-xskb-courses", "qz", listOf("qzdatasoft.com")),
            Page("detection-pages/urp-new-login", "urp_new", listOf("/js/sm3/", "URPNova")),
            Page("detection-pages/urp-new-schedule-courses", "urp_new", listOf("URPNova")),
            Page("detection-pages/urp-old-login", "urp", listOf("/js/xkAction.js", "/checkCode")),
            Page("adversarial/fp-url-confusion/urp-old-displaytag", "urp", listOf("displaytag")),
            Page("detection-pages/cf-chengfang-login", "cf", listOf("乘方教务", "乘方科技")),
            Page("detection-pages/cf-chengfang-kbxx-empty", "cf", listOf("乘方科技")),
            Page("detection-pages/pku-elective-login", "pku", listOf("iaaa.pku.edu.cn", "pku.edu.cn")),
            Page("detection-pages/pku-elective-datagrid", "pku", listOf("北京大学选课系统")),
            // 北师珠登录页也有 __VIEWSTATE,不能被老正方抢走
            Page("detection-pages/bnuz-es-login", "bnuz", listOf("__VIEWSTATE", "form action=default.aspx")),
            Page("detection-pages/bnuz-es-table1", "bnuz", listOf("title:北师大珠海")),
            Page("detection-pages/cas-gateway", null, emptyList()),
        ).forEach { (file, expected, features) ->
            val html = File("src/test/resources/jw_fixtures/$file.html").readText()
            assertEquals(file, expected, JwImportViewModel.detectProtocolFromHtmlForTest(html))
            assertEquals(file, features.sorted(), JwImportViewModel.detectProtocolHitFeaturesForTest(html).sorted())
        }
        listOf(
            """<form action="default.aspx"><input name="__VIEWSTATE"></form><!-- default2.aspx -->""" to "zf",
            "<title>教学管理信息服务平台</title>" to "zf_new",
            """<a href="/xtgl/login_slogin.html">登录</a>""" to "zf_new",
            """<a href="/jwapp/sys/wdkb/index.do">课表</a>""" to "wisedu",
            """<form action="/authserver/login"><input name="execution="></form>""" to "wisedu",
            """{"courseName":"Physics","classDateAndPlace":"2-8周/星期一/第1节-第2节"}""" to "nuit",
            """{"data":{"resultsJsonArr":[],"zs":"1"}}""" to "kust",
            "   " to null,
        ).forEach { (html, expected) ->
            assertEquals(html, expected, JwImportViewModel.detectProtocolFromHtmlForTest(html))
        }
    }

    @Test
    fun `combined detection prefers the URL and falls back to the page`() {
        val newZfPage = """<link href="/zftal-ui-v5-1.0.2/x.css"><input name="__VIEWSTATE">"""
        listOf(
            Triple("https://jw.example.edu.cn/xskbcx.aspx", newZfPage, "zf"),
            Triple("https://jw.example.edu.cn/", newZfPage, "zf_new"),
            Triple(null, newZfPage, "zf_new"),
            Triple("https://cas.example.edu.cn/authserver/login", "<html></html>", null),
        ).forEach { (url, html, expected) ->
            assertEquals("$url", expected, JwImportViewModel.detectProtocolForTest(html, url))
        }
    }

    private data class Page(val file: String, val protocol: String?, val features: List<String>)
}
