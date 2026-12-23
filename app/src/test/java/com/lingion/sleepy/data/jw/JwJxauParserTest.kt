package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 江西农业大学：行是星期，列是大节，上下午和晚上之间各有一列分隔。 */
class JwJxauParserTest {
    private fun lesson(name: String = "农业", weeks: String = "1,3-4(周)", teacher: String = "李") =
        "<dl><a>$name</a><dd>$teacher</dd><dd>$weeks</dd><b>B</b></dl>"
    private fun page(cells: List<String>) = "<table id='KebiaoTable1'><tr><td>说明</td></tr><tr><td>表头</td></tr>" +
        "<tr><td class='left1'>星期三</td>" + cells.joinToString("") { "<td>$it</td>" } +
        "</tr>" + "<tr><td class='left1'>星期一</td></tr>".repeat(6) + "</table>"

    @Test fun `empty cells advance nodes while separator columns do not`() {
        assertDeclaredOnly("jxau", page(listOf(lesson(weeks = "2,5", teacher = "甲") + lesson("实验", "7-8", "乙"), lesson(), "", "",
            lesson("分隔假课"), lesson("晚课", "8"), lesson("第二分隔假课"), lesson("末课", "9"))),
            meetings("农业", "B", "甲", listOf(2, 5), 3, 1..2), meetings("实验", "B", "乙", 7..8, 3, 1..2),
            meetings("农业", "B", "李", listOf(1, 3, 4), 3, 3..4), meetings("晚课", "B", "李", 8..8, 3, 9..10),
            meetings("末课", "B", "李", 9..9, 3, 11..12))
    }

    @Test fun `each weekday label is read and rows without one are ignored`() {
        val rows = listOf("星期一", "周二", "星期三", "四", "周五", "星期六", "周日", "备注").joinToString("") { "<tr><td>$it</td><td>${lesson(weeks = "1")}</td></tr>" }
        assertEquals(expect(*Array(7) { meetings("农业", "B", "李", 1..1, it + 1, 1..2) }),
            JwJxauParser("<table id='KebiaoTable1'><tr></tr>$rows</table>").generateCourseList().occurrences())
    }

    @Test fun `high columns stop at the resource boundary and unknown weeks or merged cells are rejected`() {
        fun parse(group: Int) = JwJxauParser(page(List(group + 1) { "" } + lesson())).generateCourseList()
        assertEquals(meetings("农业", "B", "李", listOf(1, 3, 4), 3, 365..366), parse(183).occurrences())
        assertEquals(emptyList<JwCourse>(), parse(184))
        for (html in listOf(page(listOf(lesson(weeks = "1,待定"))), page(listOf(lesson())).replace("<td>", "<td colspan='2'>"))) {
            assertEquals(html, emptyList<JwCourse>(), JwJxauParser(html).generateCourseList())
        }
        assertTrue(JwParserRegistry.selectBest("""[{"courseName":"无关","weeks":[1]}]""", "jxau").first.isEmpty())
    }
}
