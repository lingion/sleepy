package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameCaptureStatus
import com.lingion.sleepy.ui.screen.imports.FrameSnapshot
import com.lingion.sleepy.ui.screen.imports.FrameSnapshotList
import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 江苏海洋大学（老正方）：真实过期页带着 Table1 骨架和 logout 跳转脚本，必须先判登录失效。 */
class JwJouAdaptationTest {
    private val expired = jwClasspathText("jw/fixtures/jou/jou_zf_expired_top.html")

    @Test fun `expired capture outranks its own skeleton and a parseable inner frame`() {
        assertTrue(FrameTraversalTree.findAnchors(expired).contains("Table1"))
        val result = FrameTraversalTree.selectBestFrame(FrameSnapshotList("https://zf.jou.edu.cn/xskbcx.aspx", 8, listOf(
            FrameSnapshot("(top)", null, 0, emptyList(), expired, null),
            FrameSnapshot("content", null, 1, listOf("(top)"), jwClasspathText("jw/fixtures/jou/jou_zf_kbcx_table.html"), null),
        )))
        assertEquals(FrameCaptureStatus.SESSION_EXPIRED, result.status)
        assertTrue(result.diagnosticHint.contains("重新登录"))
        assertFalse(result.diagnosticHint.contains("__VIEWSTATE"))
        val school = JwSchoolInfo("J", "江苏海洋大学", "https://zf.jou.edu.cn/login_cas.aspx", JwProtocol.TYPE_ZF)
        val diagnosis = JwParseDiagnostics.classify(expired, "https://zf.jou.edu.cn/xskbcx.aspx", school, emptyList())
        assertEquals(JwParseDiagnostics.Category.SESSION_EXPIRED, diagnosis.category)
        assertTrue(diagnosis.matchedFeatures.contains("logout-redirect"))
    }

    @Test fun `only a bare logout redirect script is a login fingerprint`() {
        assertTrue(FrameTraversalTree.looksLikeLoginPage(expired))
        for (page in listOf("<a onclick=\"parent.location.href='logout.aspx'\">退出</a>",
            "<script>var a=1;parent.location.href='logout.aspx'</script>")) assertFalse(page, FrameTraversalTree.looksLikeLoginPage(page))
    }

    @Test fun `timetable page keeps every course field`() = assertImportRoutes("zf", jwClasspathText("jw/fixtures/jou/jou_zf_kbcx_table.html"), listOf(
        JwCourse("高等数学(下)", "定海楼A201", "张三丰", 1, 1, 1, 1, 16),
        JwCourse("体育(三)", "田径场", "王五", 2, 2, 2, 1, 16, 1),
        JwCourse("大学英语(四)", "文通楼305", "李四", 3, 3, 4, 1, 16, 2),
        JwCourse("海洋科学导论", "海洋楼110", "", 4, 5, 5, 1, 16),
        JwCourse("形势与政策", "报告厅", "陈甲", 5, 9, 10, 1, 8),
        JwCourse("就业指导", "教学楼B204", "周乙", 5, 9, 10, 9, 16, 1),
    ))
}
