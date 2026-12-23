package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 广州大学研究生课表。按来源版式合成，不代表真实登录导入。 */
class JwGzhuyjsParserTest {
    private fun block(name: String, time: String, teacher: String = "王", room: String = "研教楼") =
        "<div>$name<br>课程代码<br>培养环节<br>$teacher<br>$time<br>$room</div>"
    private fun row(cells: String) = "<tr>$cells</tr>"
    private fun page(vararg rows: String) = "<table class='tab_0'><tbody>" +
        (1..4).joinToString("") { row("<td colspan='8'>表头$it</td>") } + rows.joinToString("") + "</tbody></table>"

    @Test fun `three source rows keep teachers rooms sparse weeks and periods and ignore the footer row`() {
        val sparse = block("离散课", "1-3,3,7周 1,3-4小节")
        assertDeclaredOnly("gzhuyjs", page(
            row("<td>上午</td><td>${block("方法论", "1-2周 1到2小节")}${block("方法论", "5-5周 3到4小节", "李", "B")}</td>" +
                "<td><div>${block("<b>R&amp;D</b>", "2-3周 1到2小节", "", "")}</div></td>" + "<td></td>".repeat(4) +
                "<td>${block("周日课", "8-9周 2到3小节")}</td>"),
            row("<td>下午</td><td></td><td>${block("实验", "3-4周 7到8小节", "赵", "C")}</td>"),
            row("<td>晚上</td><td>$sparse$sparse</td><td></td><td>${block("专题", "6-6周 11到12小节", "孙", "D")}</td>"),
            row("<td>说明</td><td>${block("不能读第八行", "1-20周 1到2小节")}</td>"),
        ), meetings("方法论", "研教楼", "王", 1..2, 1, 1..2), meetings("方法论", "B", "李", 5..5, 1, 3..4),
            meetings("R&D", "", "", 2..3, 2, 1..2), meetings("周日课", "研教楼", "王", 8..9, 7, 2..3),
            meetings("实验", "C", "赵", 3..4, 2, 7..8), meetings("离散课", "研教楼", "王", listOf(1, 2, 3, 7), 1, listOf(1, 3, 4)),
            meetings("专题", "D", "孙", 6..6, 3, 11..12))
    }

    @Test fun `blank spans preserve weekday columns while a course spanning days is ambiguous`() {
        assertEquals(expect(meetings("周三课", "研教楼", "王", 2..2, 3, 3..4), meetings("周一课", "研教楼", "王", 3..3, 1, 7..8)),
            JwGzhuyjsParser(page(
                row("<td rowspan='2'>白天</td><td colspan='2'></td><td>${block("周三课", "2-2周 3到4小节")}</td>"),
                row("<td>${block("周一课", "3-3周 7到8小节")}</td><td colspan='2'>${block("跨日未知课", "1-3周 1到2小节")}</td>"),
            )).generateCourseList().occurrences())
    }

    @Test fun `malformed coordinates and foreign tables never become full semester courses`() {
        val malformed = listOf("全周 1到2小节", "-1-3周 1到2小节", "1.5-3周 1到2小节", "4-1周 1到2小节",
            "1-3周 0到2小节", "1-3周 4到2小节", "1-3周 -1到2小节", "1-3周 1.5到2小节", "待定", "")
        assertEquals(meetings("有效课", "研教楼", "王", 6..6, 1, 1..2), JwGzhuyjsParser(page(row("<td>上午</td><td>" +
            malformed.joinToString("") { block("坏课", it) } + "<div>短块<br>不能导致整表崩溃</div>" +
            block("有效课", "6-6周 1到2小节") + "</td>"))).generateCourseList().occurrences())
        for (css in listOf("other", "tab_0")) assertEquals(css, emptyList<JwCourse>(), JwGzhuyjsParser(
            "<table class='$css'><tr><td>标题</td><td>${block("误报", "1-20周 1到2小节")}</td></tr></table>").generateCourseList())
    }
}
