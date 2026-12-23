package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameCaptureStatus
import com.lingion.sleepy.ui.screen.imports.FrameSnapshot
import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 新疆大学研究生 Gwork 系统：frameset 顶层，课表或登录页在 PageFrame 内。证据见 docs/history/xju-postgraduate-cross-verify-2026-09-16。 */
class JwXjuGworkImportTest {
    private val origin = "https://yjspy.xju.edu.cn/Gstudent"
    private fun fixture(name: String) = javaClass.getResource("/jw_fixtures/$name")!!.readText()

    private fun select(page: String, html: String) = FrameTraversalTree.selectBestFrame(FrameSnapshot.fromJson(
        JSONObject().put("ok", true).put("url", "$origin/Default.aspx").put("depth", 8).put("frames", JSONArray(listOf(
            JSONObject().put("name", "(top)").put("src", "$origin/Default.aspx").put("depth", 0).put("path", JSONArray())
                .put("html", "<html><title>新疆大学研究生培养管理信息系统</title><body><iframe id='PageFrame' name='PageFrame'></iframe></body></html>")
                .put("blocked", ""),
            JSONObject().put("name", "PageFrame").put("src", "$origin/$page").put("depth", 1)
                .put("path", JSONArray(listOf("PageFrame"))).put("html", html).put("blocked", ""),
        ))).toString()))

    @Test fun `only the postgraduate host is routed by url`() {
        assertEquals("xju_post", JwImportViewModel.detectProtocolFromUrlForTest("$origin/Default.aspx?UID=1"))
        assertEquals(null, JwImportViewModel.detectProtocolFromUrlForTest("https://jw.xju.edu.cn/"))
    }

    @Test fun `real timetable page is captured from PageFrame with time bands and Chinese node labels`() {
        val captured = select("Course/StuCourseQuery.aspx", fixture("xju-postgraduate-real-gwork.html"))
        assertEquals(FrameCaptureStatus.OK, captured.status)
        assertEquals(setOf(
            JwCourse("高级算法设计与分析1班", "待定", "孙冬璞", 3, 3, 4, 12, 19),
            JwCourse("高级算法设计与分析1班", "待定", "孙冬璞", 1, 5, 6, 12, 19),
            JwCourse("机器学习1班", "待定", "陈晨", 2, 5, 6, 3, 10),
            JwCourse("机器学习1班", "待定", "陈晨", 4, 7, 8, 3, 10),
            JwCourse("组合数学1班", "待定", "高峻", 2, 7, 8, 4, 11),
            JwCourse("组合数学1班", "待定", "高峻", 4, 9, 10, 4, 11),
        ), JwXjuParser(captured.html).generateCourseList().also { assertEquals(6, it.size) }.toSet())
    }

    @Test fun `sunday first header rowspan parity and multi course cell are recognised without a declared type`() {
        val html = fixture("xju-postgraduate-dgdata.html")
        val expected = listOf(
            JwCourse("数值分析", "理科楼-301", "张教授", 1, 1, 2, 1, 16, 1),
            JwCourse("矩阵论", "教学楼-201", "李教授", 2, 1, 1, 1, 16),
            JwCourse("随机过程", "综合楼-105", "王教授", 2, 3, 3, 2, 15, 2),
            JwCourse("最优化方法", "理科楼-402", "赵教授", 2, 3, 3, 1, 8),
            JwCourse("学术英语", "外语楼-210", "Smith", 4, 4, 4, 1, 16),
        )
        assertEquals(expected.toSet(), JwXjuParser(html).generateCourseList().toSet())
        val (courses, attempts) = JwParserRegistry.selectBest(html, declaredType = null)
        assertEquals(expected.toSet(), courses.toSet())
        assertEquals("xju_post", attempts.filter { it.courseCount == courses.size }.maxByOrNull { it.confidence }?.type)
        assertEquals("母版页前缀可省略", true, FrameTraversalTree.findAnchors("<table id='contentParent_dgData'></table>").isNotEmpty())
        assertEquals(emptyList<String>(), FrameTraversalTree.findAnchors("<table id='DataGrid1'></table>"))
    }

    @Test fun `expired session shell in PageFrame is not an empty timetable`() {
        assertEquals(FrameCaptureStatus.WRONG_PAGE, select("loging.aspx",
            "<form><input name='username'/><input name='password'/><input id='btLogin' value='登录'/></form>").status)
    }
}
