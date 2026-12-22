package com.lingion.sleepy.ui.screen.imports

import com.lingion.sleepy.data.jw.JwProtocol
import com.lingion.sleepy.data.jw.JwSchoolInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JwHhuFrameSessionTest {
    private val timetable: String
        get() = checkNotNull(javaClass.getResourceAsStream("/jw/hhu/hhu_semester_grid_synthetic.html"))
            .bufferedReader().use { it.readText() }

    // Synthetic WebVPN shell: links and messages appear in markup without presenting a login form.
    private val shell = """
        <html><head><script>var expired = "请重新登录"; var qz = "/logon.do";</script></head>
        <body><a href="/authserver/login">统一认证服务</a><iframe name="schedule"></iframe></body></html>
    """.trimIndent()

    @Test
    fun portalShellDoesNotBlockVerifiedHhuTimetableFrame() {
        assertTrue(FrameTraversalTree.looksLikeLoginPage(shell))
        val result = capture(shell, timetable)
        assertEquals(FrameCaptureStatus.OK, result.status)
        assertEquals(listOf("(top)", "schedule"), result.selectedFramePath)
        assertTrue(result.courseCount > 0)
    }

    @Test
    fun hiddenRoutingFieldsDoNotMakePortalARealLoginForm() {
        val routeForm = """
            <form action="/Logon.do?method=login">
                <input type="hidden" name="username" value="example">
                <input type="hidden" name="mode" value="portal">
                <input type="hidden" name="flow" value="example">
            </form>
            <script>var alternateRoute = "LoginToXk";</script>
        """.trimIndent()
        assertTrue(FrameTraversalTree.looksLikeLoginPage(routeForm))
        val result = capture(routeForm, timetable)
        assertEquals(FrameCaptureStatus.OK, result.status)
        assertTrue(result.courseCount > 0)
    }

    @Test
    fun timetableCanContainDormantLoginScripts() {
        val withScript = timetable.replace(
            "</html>",
            """<script>var expired = "请重新登录"; var login = "/authserver/login";</script></html>"""
        )
        assertEquals(FrameCaptureStatus.OK, capture("<html><body>Portal</body></html>", withScript).status)
    }

    @Test
    fun actualLoginFormBlocksCachedHhuTimetable() {
        val form = """<form action="/authserver/login"><input name="username"><input type="password"></form>"""
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(form, timetable).status)
    }

    @Test
    fun visibleExpiryBlocksCachedHhuTimetable() {
        val expired = """<p>会话已超时，请重新登录</p>"""
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(expired, timetable).status)
    }

    @Test
    fun singleVerifiedExpirySignalBlocksCachedHhuTimetable() {
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture("<p>会话已超时</p>", timetable).status)
        val usernameStep = """<form action="/Logon.do?method=login"><input name="username"></form>"""
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(usernameStep, timetable).status)
    }

    @Test
    fun hiddenLoginTemplateIsNotAnActiveLoginStep() {
        val hiddenForm = """
            <div style="display: none">
                <form action="/authserver/login"><input name="username"><input type="password"></form>
                <p>会话已超时，请重新登录</p>
            </div>
        """.trimIndent()
        assertTrue(FrameTraversalTree.looksLikeLoginPage(hiddenForm))
        assertEquals(FrameCaptureStatus.OK, capture(hiddenForm, timetable).status)
    }

    @Test
    fun hardLogoutRedirectStillBlocksCachedHhuTimetable() {
        val logout = """<script>window.parent.location.href='logout.aspx'</script>"""
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(logout, timetable).status)
    }

    @Test
    fun nonHhuCaptureRetainsExistingExpiryHandling() {
        val otherPage = """<table id="Table1"><tr><td>No course rows</td></tr></table>"""
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(shell, otherPage).status)
    }

    @Test
    fun identicalGridFromAnotherSchoolKeepsItsOwnSessionChecks() {
        val other = JwSchoolInfo("X", "示例大学", type = JwProtocol.TYPE_QZ, catalogId = "X_示例大学")
        for (type in listOf(JwProtocol.TYPE_QZ, JwProtocol.TYPE_URP, null)) {
            assertEquals(FrameCaptureStatus.SESSION_EXPIRED, capture(shell, timetable, other.copy(type = type)).status)
        }
    }

    private fun capture(
        top: String, child: String,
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
