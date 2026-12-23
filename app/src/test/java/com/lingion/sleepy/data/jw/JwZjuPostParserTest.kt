package com.lingion.sleepy.data.jw

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

/** 浙江大学研究生课表：节次由物理行号和 rowspan 决定。 */
class JwZjuPostParserTest {
    @Test fun `rowspan defines nodes and shifts weekdays of following rows`() {
        assertEquals(listOf(course("研讨", 1, 1, 3), course("专题", 2, 2, 2)), parse("<tr>${cell("研讨", "3")}</tr><tr>${cell("专题")}</tr>"))
        assertEquals(listOf(course("专题", 1, 1, 366)), parse("<tr>${cell("专题", "366")}</tr>"))
    }

    @Test fun `invalid or overflowing rowspan drops the arrangement`() {
        for (height in listOf("0", "-1", "367", "2147483648", "待定", "")) assertEquals(height, emptyList<JwCourse>(), parse("<tr>${cell("专题", height)}</tr>"))
        assertEquals(emptyList<JwCourse>(), parse("<tr></tr>".repeat(365) + "<tr>${cell("专题", "2")}</tr>"))
    }

    private fun course(name: String, day: Int, first: Int, last: Int) = JwCourse(name, "A101", "王", day, first, last, 1, 2)

    private fun cell(name: String, height: String? = null) =
        "<td${height?.let { " rowspan='$it'" }.orEmpty()}><a><strong>$name</strong><br><br>" +
            "类别<br>时间||(前二 周)<br>王<br>A101</a></td>"

    private fun parse(rows: String) = JwPostgradSchoolParser(JSONArray().put(
        "<div><form id='kcbForm'></form><table><tr><th>头</th></tr>$rows</table></div>"
    ).toString(), "zju_post").generateCourseList()
}
