package com.lingion.sleepy.data.jw

import org.junit.Test

/** 旧版 URP：displayTag 表（独立学分列、压缩续行）与 id 为 tb 的长表头表。 */
class JwUrpParserTest {
    @Test fun `full row keeps credit and compressed continuation inherits only course metadata`() {
        val continuation = row("5周", "星期四", "7", "2", "B2", "02")
        val course = JwCourse("课程甲", "A101", "甲老师", 1, 1, 2, 1, 2, credit = 2.5f)
        verify(display(FULL + continuation), listOf(course, course.copy(room = "B202", day = 4, startNode = 7, endNode = 8, startWeek = 5, endWeek = 5)))
        verify(display(continuation), emptyList())
        for ((first, step) in listOf(31 to 2, 1 to 31)) verify(
            display(FULL.replace("<td>1</td><td>2</td>", "<td>$first</td><td>$step</td>")), listOf(course.copy(startNode = first, endNode = first + step - 1)))
    }

    @Test fun `long header table reads Chinese nodes big periods and sparse parity`() {
        verify(tb(), listOf(1 to 3, 7 to 9).map { (from, to) -> course(3, 12, 13, from, to).copy(type = 1) })
        verify(tb("4周", "星期一", "第三大节", "2"), listOf(course(1, 5, 6, 4, 4)))
    }

    @Test fun `unknown values never fall back to first day first node or twenty weeks`() {
        for (html in listOf(tb(""), tb("待定"), tb("1.5-3周"), tb(day = "待定"), tb(nodes = "待定"), tb(step = "待定"))) verify(html, emptyList())
    }

    @Test fun `physical rowspans retain course and teacher without shifting arrangements`() {
        val html = tb("3周", "星期四", "1-2节", "2").replace("<td>数值分析</td><td>张</td>", "<td rowspan='2'>数值分析</td><td rowspan='2'>张</td>")
            .replace("</tbody>", row("8周", "星期日", "5-6节", "2", "实验楼", "201") + "</tbody>")
        verify(html, listOf(course(4, 1, 2, 3, 3), course(7, 5, 6, 8, 8).copy(room = "实验楼201")))
    }

    private fun verify(html: String, expected: List<JwCourse>) {
        assertImportRoutes("urp", html, expected)
        assertDeclaredHtmlFrame("urp", html, expected)
    }

    private fun course(day: Int, first: Int, last: Int, from: Int, to: Int) = JwCourse("数值分析", "主楼301", "张", day, first, last, from, to)

    private fun display(rows: String) = "<table class='displayTag'><thead>" +
        row("课程名称", "教师", "学分", "周次", "星期", "节次", "节数", "教学楼", "教室").replace("td>", "th>") + "</thead><tbody>$rows</tbody></table>"

    private fun tb(weeks: String = "1,3,7-9周(单)", day: String = "星期三", nodes: String = "第十二小节", step: String = "二") =
        "<table id='tb'><thead>" + row("课程名称", "代课教师", "周次", "星期", "节次", "节数", "教学楼", "教室").replace("td>", "th>") +
            "</thead><tbody>" + row("数值分析", "张", weeks, day, nodes, step, "主楼", "301") + "</tbody></table>"

    private companion object {
        fun row(vararg cells: String) = cells.joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
        val FULL = row("课程甲", "甲老师", "2.5", "1-2周", "星期一", "1", "2", "A1", "01")
    }
}
