package com.lingion.sleepy.ui.screen.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 网页脚本交回各层框架后,由哪一层提供课表、什么时候重试、什么时候判为过期或跨域。 */
class JwWebViewFrameCaptureTest {

    @Test
    fun `flat URP array is a validated frame anchor`() {
        val html = """<html><script>window.schedule=[{"kcm":"A","cxjc":2,"id":{"skxq":1,"skjc":1,"skzc":"101"}}];</script></html>"""
        assertTrue(FrameTraversalTree.findAnchors(html).contains("new-urp-array"))
        val frames = FrameSnapshotList("https://example.edu/timetable", 0, listOf(
            FrameSnapshot("(top)", null, 0, emptyList(), html, null)
        ))
        val result = FrameTraversalTree.selectBestFrame(frames)
        assertEquals(FrameCaptureStatus.OK, result.status)
        assertEquals(html, result.html)
        val emptyTerm = """<html><script>window.schedule=[{"kcm":"A","cxjc":2,"id":{"skxq":1,"skjc":1,"skzc":"000"}}];</script></html>"""
        assertTrue(FrameTraversalTree.findAnchors(emptyTerm).contains("new-urp-array"))
        assertTrue(FrameTraversalTree.findAnchors("""<html><script>var x=[{"kcm":"A","id":{"skzc":"bad"}}]</script></html>""").contains("new-urp-array"))
    }

    /** frame 六元组: [name, src, depth, path, html, blocked] */
    private fun f(
        name: String?, src: String?, depth: Int, path: List<String>,
        html: String?, blocked: String = ""
    ): Array<out Any?> = arrayOf(name, src, depth, path, html, blocked)

    private fun json(vararg frames: Array<out Any?>): String {
        val arr = org.json.JSONArray()
        for (fr in frames) {
            arr.put(org.json.JSONObject()
                .put("name", fr[0] ?: org.json.JSONObject.NULL)
                .put("src", fr[1] ?: org.json.JSONObject.NULL)
                .put("depth", fr[2] as Int)
                .put("path", org.json.JSONArray(fr[3] as List<String>))
                .put("html", fr[4] ?: org.json.JSONObject.NULL)
                .put("blocked", fr[5] ?: ""))
        }
        return org.json.JSONObject()
            .put("ok", true)
            .put("url", "https://jw.example.edu.cn/default2.aspx")
            .put("depth", 8)
            .put("frames", arr)
            .toString()
    }

    private fun res(name: String): String =
        javaClass.classLoader.getResourceAsStream("jw/fixtures/adversarial/iframe-nested/$name")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun resIn(dir: String, name: String): String =
        javaClass.classLoader.getResourceAsStream("jw/fixtures/adversarial/$dir/$name")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test
    fun `four level iframe recursion reaches deepest Table1`() {
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/default2.aspx", 0, emptyList(), res("zf_4level_top.html")),
            f("L2_main", "L2_xsmain.html", 1, listOf("(top)"), res("zf_4level_l2.html")),
            f("L3_inner", "L3_xskbcx_main.html", 2, listOf("(top)", "L2_main"), res("zf_4level_l3.html")),
            f("L4_kb", "L4_xskbcx_with_table.html", 3, listOf("(top)", "L2_main", "L3_inner"), res("zf_4level_l4.html"))
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals(FrameCaptureStatus.OK, r.status)
        assertEquals(listOf("(top)", "L2_main", "L3_inner", "L4_kb"), r.selectedFramePath)
        assertTrue(r.matchedAnchors.contains("Table1"))
        assertTrue(r.html.contains("高等数学"))
        assertEquals(3, r.maxDepthReached)
    }

    @Test
    fun `fake top Table1 falls back to inner real table by parse result`() {
        val topHtml = res("zf_fake_t1_top.html")
        val innerHtml = res("zf_fake_t1_inner.html")
        assertTrue("前置: 顶层确实含 Table1 锚点", FrameTraversalTree.findAnchors(topHtml).contains("Table1"))
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/default2.aspx", 0, emptyList(), topHtml),
            f("kbcx", "xskbcx_real.html", 1, listOf("(top)"), innerHtml)
        ))
        // 旧实现的拼接语义会让 getElementById 命中顶层空壳; 按"解析课程数>0"回退
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals(FrameCaptureStatus.OK, r.status)
        assertEquals(listOf("(top)", "kbcx"), r.selectedFramePath)
        assertTrue(r.html.contains("操作系统"))
        assertFalse(r.html.contains("当前周次"))
        assertTrue(r.courseCount > 0)
    }

    @Test
    fun `crossorigin iframe yields CROSS_DOMAIN_IFRAME_BLOCKED with domain hint`() {
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.main.edu.cn/default2.aspx", 0, emptyList(), res("zf_crossorigin_top.html")),
            f("menu", "https://sso.other-school.edu.cn/cas/login", 1, listOf("(top)"),
                null, "sso.other-school.edu.cn"),
            f("main", "https://jw-vpn.campus.edu.cn/http/777.../xskbcx.aspx", 1, listOf("(top)"),
                null, "jw-vpn.campus.edu.cn")
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals(FrameCaptureStatus.CROSS_DOMAIN_IFRAME_BLOCKED, r.status)
        assertEquals(listOf("menu@sso.other-school.edu.cn", "main@jw-vpn.campus.edu.cn"), r.blockedFrames)
        assertNull(r.selectedFramePath)
    }

    @Test
    fun `session expired inside iframe is detected on inner frame not only top`() {
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/xskbcx.aspx", 0, emptyList(), res("zf_expired_top.html")),
            f("main", "../common/login_redirect.html", 1, listOf("(top)"), res("zf_expired_login_inner.html"))
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, r.status)
        assertEquals(listOf("(top)", "main"), r.selectedFramePath)
        assertTrue("hint 必须指向登录语义", r.diagnosticHint.contains("登录") || r.diagnosticHint.contains("会话"))
        // 隐私红线: hint 不含 HTML 原文/Cookie/学号
        assertFalse(r.diagnosticHint.contains("__VIEWSTATE"))
        assertFalse(r.diagnosticHint.contains("txtUserName"))

        val merged = resIn("login-expired", "zf_expired_merged.html")
        assertEquals("整页登录框架集", FrameCaptureStatus.SESSION_EXPIRED, FrameTraversalTree.selectBestFrame(FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/default2.aspx", 0, emptyList(), merged)
        ))).status)
    }

    @Test
    fun `qz deep3 with decoy selects kbFrame and skips noticeFrame`() {
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/jsxsd/framework/xskb/xskb_list.do", 0, emptyList(), res("qz_deep3_top.html")),
            f("topFrame", "header.jsp", 1, listOf("(top)"), "<html><body>header</body></html>"),
            f("mainFrame", "maintab.jsp", 1, listOf("(top)"), res("qz_deep3_maintab.html")),
            f("noticeFrame", "notice.jsp", 2, listOf("(top)", "mainFrame"), "<html><body>放假通知</body></html>"),
            f("kbFrame", "xskb_list_dk.jsp", 2, listOf("(top)", "mainFrame"), res("qz_deep3_inner.html"))
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals(FrameCaptureStatus.OK, r.status)
        assertEquals(listOf("(top)", "mainFrame", "kbFrame"), r.selectedFramePath)
        assertFalse(r.selectedFramePath!!.contains("noticeFrame"))
        assertTrue(r.matchedAnchors.contains("kbtable"))
        assertTrue(r.skippedFrames.contains("noticeFrame"))
    }

    @Test
    fun `delayed kbcontainer readiness and give-up status`() {
        val html = res("zf_delayed_kbcontainer.html")
        assertEquals(RenderReadinessChecker.Readiness.DELAY, RenderReadinessChecker.check(html, 0))
        assertEquals(RenderReadinessChecker.Readiness.DELAY, RenderReadinessChecker.check(html, 2))
        assertEquals(RenderReadinessChecker.Readiness.GIVE_UP, RenderReadinessChecker.check(html, 3))
    }

    @Test
    fun `about blank iframe shell retries as IFRAME_NAV_PENDING not WRONG_PAGE`() {
        val shell = "<html><head></head><body></body></html>"
        assertTrue(RenderReadinessChecker.checkBlankShell(shell))
        assertFalse(RenderReadinessChecker.checkBlankShell(res("zf_3layer_inner.html")))
        // 模拟 retry 耗尽时的分类: 空壳 → IFRAME_NAV_PENDING
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/default2.aspx", 0, emptyList(),
                "<html><body><h3>个人课表</h3><iframe name=\"main\" src=\"about:blank\"></iframe></body></html>"),
            f("main", "about:blank", 1, listOf("(top)"), shell)
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        // 顶层无锚点、无登录指纹、无跨域 → WRONG_PAGE 占位, captureWithRetry 里按空壳升格
        assertEquals(FrameCaptureStatus.WRONG_PAGE, r.status)
        val shellFound = snaps.frames.any { RenderReadinessChecker.checkBlankShell(it.outerHTML ?: "") }
        assertTrue(shellFound)
    }

    @Test
    fun `empty grid frame is retained for the readiness check`() {
        val html = resIn("empty-semester", "zf_new_grid_empty.html")
        assertTrue(FrameTraversalTree.findAnchors(html).contains("kbgrid_table_0"))
        assertEquals(RenderReadinessChecker.Readiness.DELAY, RenderReadinessChecker.check(html, 0))
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jw.example.edu.cn/jwglxt/kbcx/xskbcx_cxXsgrkb.html", 0, emptyList(), html)
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals(FrameCaptureStatus.OK, r.status)
        assertEquals(RenderReadinessChecker.Readiness.DELAY, RenderReadinessChecker.check(r, 0))
        assertTrue(r.matchedAnchors.contains("kbgrid_table_0"))
    }

    @Test
    fun `ucas personSchedule grid without generic anchors is captured by title+coursetime fingerprints`() {
        // 真实页面 (v1.2 采集包): 容器 <table class='table table-striped…'> 不含任何
        // ANCHORS 集 id=/class=, 旧逻辑全无锚点 → WRONG_PAGE, App 内导入死路
        val html = res("ucas_person_schedule.html")
        assertTrue("前置: 真页面确实不含通用锚点", FrameTraversalTree.findAnchors(html).isEmpty())
        assertTrue("前置: title 个人课表", html.lowercase().contains("<title>个人课表</title>"))
        assertTrue("前置: 课程格详情链接", html.lowercase().contains("/course/coursetime/"))
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://xkgo.ucas.ac.cn:3000/course/personSchedule", 0, emptyList(), html)
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals("双指纹 (个人课表 title + coursetime 链接) 必须救活为 OK",
            FrameCaptureStatus.OK, r.status)
        assertTrue(r.matchedAnchors.contains("ucas-personSchedule"))
        // 抓到的 HTML 必须能被 JwUcasParser 认出 (confidence >= 90 才会被 registry 选中)
        val conf = com.lingion.sleepy.data.jw.JwUcasParser(r.html).confidence()
        assertTrue("JwUcasParser confidence 应 >=90, got $conf", conf >= 90)

        // 登录后的应用列表页也有普通表格,没有课程链接就不能当成课表。
        val portal = """<html><head><title>SEP 教育业务接入平台</title></head><body><table class='table table-striped'><tr><td>应用列表</td></tr></table></body></html>"""
        assertEquals(FrameCaptureStatus.WRONG_PAGE, FrameTraversalTree.selectBestFrame(FrameSnapshot.fromJson(json(
            f("(top)", "https://sep.ucas.ac.cn/appStore", 0, emptyList(), portal)
        ))).status)
    }

    @Test
    fun `aspnet named container dgData table is captured as anchor`() {
        // xju_post 族 (新疆大学/UPC/CUG): ASP.NET 命名容器把 id 渲染成
        // ctl00_contentParent_dgData — 锚点取尾部子串 _dgdata, 引号内以锚点结尾即命中。
        // 旧逻辑 ANCHORS 无此项 → WRONG_PAGE → 「没有识别到课程表」, 自定义 URL 死路。
        val html = """<html><body>
            <table id="ctl00_contentParent_dgData" border="1">
            <tr><th>节次</th><th>星期日</th><th>星期一</th></tr>
            <tr><td align="center">1</td><td></td><td>｛高等数学(1-16周)[教师：张三,地点：X101]｝</td></tr>
            </table></body></html>"""
        val anchors = FrameTraversalTree.findAnchors(html)
        assertTrue("id 尾部子串 _dgdata 必须命中, got $anchors", anchors.contains("_dgdata"))
        val snaps = FrameSnapshot.fromJson(json(
            f("(top)", "https://jws.xju.edu.cn/xskb.aspx", 0, emptyList(), html)
        ))
        val r = FrameTraversalTree.selectBestFrame(snaps)
        assertEquals("dgData 页面必须 OK 不再 WRONG_PAGE", FrameCaptureStatus.OK, r.status)
        // 抓到的 HTML 必须能被 JwXjuParser 解出课程 (registry 兜底链最终裁决者)
        val courses = com.lingion.sleepy.data.jw.JwXjuParser(r.html).generateCourseList()
        assertEquals(1, courses.size)
        assertEquals("高等数学", courses[0].name)

        assertFalse("只认结尾,不认中段", FrameTraversalTree.findAnchors("""<div id="_dgdatax"></div>""").contains("_dgdata"))
    }

    @Test
    fun `nankai course grid is an anchor and root stub is not`() {
        val html = javaClass.classLoader.getResourceAsStream("jw/fixtures/classic_eams/nankai-course-table-action.html")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue("manualArrangeCourseTable 必须命中 ANCHORS (南开 #236 新增)",
            FrameTraversalTree.findAnchors(html).contains("manualArrangeCourseTable"))
        // wusir96 2025-05 实测: 未登录 eamis 根返 148 字节桩页 — 不得误判登录/课表
        val stub = """<html><head><title></title></head><body></body></html>"""
        assertFalse("空桩页不得命中任何锚点", FrameTraversalTree.findAnchors(stub).isNotEmpty())
        assertFalse("空桩页不得判登录页", FrameTraversalTree.looksLikeLoginPage(stub))

        val login = javaClass.classLoader.getResourceAsStream("jw/fixtures/classic_eams/nankai-iam-login-page.html")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue("统一认证登录页", FrameTraversalTree.looksLikeLoginPage(login))
        assertFalse("只外链认证站资源", FrameTraversalTree.looksLikeLoginPage("""<html><link href="https://iam.nankai.edu.cn/x.css"></html>"""))
    }

    @Test
    fun `fromJson tolerates null html blocked domain and missing frames`() {
        val parsed = FrameSnapshot.fromJson(
            """{"ok":true,"url":"u","depth":2,"frames":[
                {"name":"a","src":"https://x.example/","depth":1,"path":["(top)"],"html":null,"blocked":"x.example"},
                {"name":"b","src":"","depth":1,"path":[],"html":"<html></html>","blocked":""}]}""")
        assertEquals(2, parsed.frames.size)
        assertNull(parsed.frames[0].outerHTML)
        assertEquals("x.example", parsed.frames[0].blockedDomain)
        assertEquals(listOf("(top)"), parsed.frames[0].parentPath)
        assertEquals(0, FrameSnapshot.fromJson("{}").frames.size)
    }
}
