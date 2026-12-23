package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 河海大学课表框架：门户外壳里的登录字样不算会话失效，真实登录步骤仍然拦下缓存课表。 */
class JwHhuFrameSessionTest {
    private val timetable = checkNotNull(javaClass.getResource("/jw/hhu/hhu_semester_grid_synthetic.html")).readText()

    // Synthetic WebVPN shell: links and messages appear in markup without presenting a login form.
    private val shell = """
        <html><head><script>var expired = "请重新登录"; var qz = "/logon.do";</script></head>
        <body><a href="/authserver/login">统一认证服务</a><iframe name="schedule"></iframe></body></html>
    """.trimIndent()

    @Test
    fun inactiveLoginMarkupDoesNotBlockTheTimetableFrame() {
        val inactive = mapOf(
            "门户外壳" to shell,
            "隐藏的路由字段" to """
                <form action="/Logon.do?method=login">
                    <input type="hidden" name="username" value="example">
                    <input type="hidden" name="mode" value="portal">
                    <input type="hidden" name="flow" value="example">
                </form>
                <script>var alternateRoute = "LoginToXk";</script>
            """.trimIndent(),
            "隐藏的登录模板" to """
                <div style="display: none">
                    <form action="/authserver/login"><input name="username"><input type="password"></form>
                    <p>会话已超时，请重新登录</p>
                </div>
            """.trimIndent(),
        )
        for ((name, top) in inactive) {
            assertTrue(name, FrameTraversalTree.looksLikeLoginPage(top))
            val result = capture(top)
            assertEquals(name, FrameCaptureStatus.OK, result.status)
            assertEquals(name, listOf("(top)", "schedule"), result.selectedFramePath)
            assertTrue(name, result.courseCount > 0)
        }
        val dormantScript = """<script>var expired = "请重新登录"; var login = "/authserver/login";</script></html>"""
        assertEquals("课表自带未触发的登录脚本", FrameCaptureStatus.OK,
            capture("<html><body>Portal</body></html>", timetable.replace("</html>", dormantScript)).status)
    }

    @Test
    fun activeLoginStepBlocksTheCachedTimetable() {
        val active = listOf(
            """<form action="/authserver/login"><input name="username"><input type="password"></form>""",
            """<form action="/Logon.do?method=login"><input name="username"></form>""",
            "<p>会话已超时，请重新登录</p>",
            "<p>会话已超时</p>",
            "<script>window.parent.location.href='logout.aspx'</script>",
        )
        for (top in active) assertEquals(top, FrameCaptureStatus.SESSION_EXPIRED, capture(top).status)
    }

    @Test
    fun otherPagesAndSchoolsKeepTheOrdinaryExpiryHandling() {
        val otherPage = """<table id="Table1"><tr><td>No course rows</td></tr></table>"""
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(shell, otherPage).status)
        for (type in listOf(JwProtocol.TYPE_QZ, JwProtocol.TYPE_URP, null)) {
            val other = JwSchoolInfo("X", "示例大学", type = type, catalogId = "X_示例大学")
            assertEquals("$type", FrameCaptureStatus.SESSION_EXPIRED, capture(shell, school = other).status)
        }
    }

    private fun capture(
        top: String, child: String = timetable,
        school: JwSchoolInfo = JwSchoolInfo("H", "河海大学", type = JwProtocol.TYPE_URP, catalogId = "H_河海大学"),
    ): FrameCaptureResult =
        FrameTraversalTree.selectBestFrame(
            FrameSnapshotList("https://vpn.example.test/app", 8, listOf(
                FrameSnapshot("(top)", null, 0, emptyList(), top, null),
                FrameSnapshot("schedule", null, 1, listOf("(top)"), child, null),
            )),
            declaredType = school.type, school = school,
        )
}
