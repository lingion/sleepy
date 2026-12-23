package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

class JwZtvtitExplicitPeriodTest {
    private fun parse(node: String) = JwZtvtitParser("<table class='scheduleTable'><tr week='fri'><td lesson='$node'>" +
        "<div class='courseInfo'><span>专题</span><span class='place'>A101</span><span class='teacher'>王</span>" +
        "<span class='WeekDetail'>第1-3单周</span></div></td></tr></table>").generateCourseList()

    @Test fun `explicit high lesson is kept up to the resource boundary and invalid lessons are rejected`() {
        for (node in listOf(35, 366)) assertEquals(listOf(JwCourse("专题", "A101", "王", 5, node, node, 1, 3, 1)), parse("$node"))
        for (node in listOf("0", "-1", "367", "2147483648", "待定", "")) assertEquals(node, emptyList<JwCourse>(), parse(node))
    }
}
