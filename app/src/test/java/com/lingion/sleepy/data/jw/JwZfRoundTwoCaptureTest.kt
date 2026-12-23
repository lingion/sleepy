package com.lingion.sleepy.data.jw

import com.lingion.sleepy.ui.screen.imports.FrameCaptureStatus
import com.lingion.sleepy.ui.screen.imports.FrameSnapshot
import com.lingion.sleepy.ui.screen.imports.FrameSnapshotList
import com.lingion.sleepy.ui.screen.imports.FrameTraversalTree
import com.lingion.sleepy.ui.screen.imports.shouldUseZfNewFetch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 正方与强智 2024 页面在采集阶段的入口判断。 */
class JwZfRoundTwoCaptureTest {
    @Test fun `bare kbcx path reaches the existing ZF JSON collector`() {
        val school = JwSchoolInfo("G", "测试学校", "https://jw.example.edu.cn/kbcx/", JwProtocol.TYPE_ZF_NEW)
        assertTrue(shouldUseZfNewFetch(school.type,
            "https://jw.example.edu.cn/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151"))
    }

    @Test fun `timetable frames expose an anchor and an empty application table does not`() {
        val qz2024 = "<table><tr><td>上午</td><td name='kbDataTd'><ul><li class='qz-toolitiplists'><div class='qz-tooltipContent-title'>离散数学</div>" +
            "<div class='qz-tooltipContent-detailitem'>时间：1-4周[1-2节]</div></li></ul></td></tr></table>"
        val frames = FrameSnapshotList("https://jw.example.edu.cn/", 8, listOf(FrameSnapshot("(top)", null, 0, emptyList(), qz2024, null)))
        assertEquals(FrameCaptureStatus.OK, FrameTraversalTree.selectBestFrame(frames).status)
        for (id in listOf("Table6", "table_tb")) {
            assertTrue(id, FrameTraversalTree.findAnchors("<table id='$id'><tr><td>课表</td></tr></table>").isNotEmpty())
        }
        assertEquals(emptyList<String>(), FrameTraversalTree.findAnchors(
            "<table class='el-table__header'><tr><th><div>姓名</div></th></tr></table>" +
                "<table class='el-table__body'><tr><td><div class='cell' style='text-align: center;'>测试</div></td></tr></table>"))
    }
}
