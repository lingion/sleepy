package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

class JwXjuParserTest {
    @Test fun `bracket segments keep their own teacher room and parity`() = assertImportRoutes(JwProtocol.TYPE_XJU_POST,
        page("数学｛1-5周单[教师:甲,地点:A]、6-8周双[教师:乙,地点:B]｝"),
        listOf(JwCourse("数学", "A", "甲", 7, 1, 1, 1, 5, 1), JwCourse("数学", "B", "乙", 7, 1, 1, 6, 8, 2)))

    @Test fun `invalid rowspan plain text or malformed weeks reject the cell`() {
        val valid = "数学｛3周[教师:甲,地点:A]｝"
        for (html in listOf("0", "-1", "1.5", "5", "999999").map { page(valid, it) } + page("数学 待定") + page(valid.replace("3周", "1.5-3周"))) {
            assertEquals(html, emptyList<JwCourse>(), JwXjuParser(html).generateCourseList())
        }
    }

    private fun page(raw: String, span: String = "1") = "<table id='ctl00_contentParent_dgData'>" +
        "<tr><th>节次</th><th>星期日</th><th>星期一</th></tr><tr><td align='center'>1</td>" +
        "<td rowspan='$span'>$raw</td><td></td></tr></table>"
}
