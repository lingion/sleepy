package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 三峡大学旧版 GridScore 页面，与 jwapp 采集脚本的 JSON 是两种来源。页面为合成。 */
class JwCtguParserTest {
    private fun block(name: String, room: String, weeks: String, parity: String, teacher: String, separator: String = "<br>") =
        listOf(name, room, weeks, parity, teacher).joinToString(separator)
    private fun div(content: String) = "<div>$content</div>"
    private fun row(vararg cells: String) = cells.joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
    private fun table(body: String) = "<table id='ctl00_MainContentPlaceHolder_GridScore'><tr><th>节次</th>" +
        "一二三四五六日".map { "<th>周$it</th>" }.joinToString("") + "</tr>$body</table>"
    private fun parse(html: String) = JwCtguParser(html).generateCourseList().occurrences()
    private val lesson = block("首课", "A", "第3周", "每周", "张老师")
    private val first = meetings("首课", "A", "张老师", 3..3, 1, 1..2)

    @Test fun `rows give period pairs and columns weekdays with every parity`() {
        assertDeclaredOnly("ctgu", table(row(block("标签假课", "L", "第1-3周", "每周", "假老师"),
            block("单周课程(班级一)", "A101", "第1-7周", "单周", "张老师"), "", "", "", "", "", block("双周课程(班级二)", "B202", "第1-8周", "双周", "李老师")) +
            row("第三四节", "", "", block("每周课程", "C303", "第9-10周", "每周", "王老师"))),
            meetings("单周课程", "A101", "张老师", listOf(1, 3, 5, 7), 1, 1..2), meetings("双周课程", "B202", "李老师", listOf(2, 4, 6, 8), 7, 1..2),
            meetings("每周课程", "C303", "王老师", 9..10, 3, 3..4))
    }

    @Test fun `nested course containers stay separate and overlapping weeks are not doubled`() {
        val repeated = div(block("课程甲", "A", "第1,3,7-9周", "单周", "张老师"))
        assertEquals(expect(meetings("课程甲", "A", "张老师", listOf(1, 3, 5, 7, 9), 1, 1..2), meetings("课程乙", "B", "李老师", listOf(2, 8), 1, 1..2)),
            parse(table(row("第一二节", div(repeated + repeated + div(block("课程甲", "A", "第3-7周", "单周", "张老师")) +
                div(block("课程乙", "B", "第2,8周", "每周", "李老师", "&nbsp;")))))))
    }

    @Test fun `flat records decode markup and take the last field as teacher`() {
        for ((cell, expected) in mapOf(
            block("<span>网络&amp;协议</span>(A)", "", "第1-2周", "每周", "张&amp;李", "<BR />") + "<br>" + block("课程乙", "实验室", "第4周", "", "") to
                expect(meetings("网络&协议", "", "张&李", 1..2, 1, 1..2), meetings("课程乙", "实验室", "", 4..4, 1, 1..2)),
            "课程甲<br>A<br>第3周<br>每周<br>甲的说明<br>张老师<br>课程乙<br>B<br>第6周<br>双周<br>乙的说明<br>李老师" to
                expect(meetings("课程甲", "A", "张老师", 3..3, 1, 1..2), meetings("课程乙", "B", "李老师", 6..6, 1, 1..2)),
            "课程甲<br>A101<br>第2-4周<br>双周<br>必修<br>教学班一<br>学分三<br>说明甲<br>说明乙<br>张老师" to
                meetings("课程甲", "A101", "张老师", listOf(2, 4), 1, 1..2),
            "首课<br>A<br>第3周<br>每周<br>仅备注<br>" to meetings("首课", "A", "", 3..3, 1, 1..2),
        )) assertEquals(cell, expected, parse(table(row("第一二节", cell))))
    }

    @Test fun `malformed records are dropped without donating fields to valid courses`() {
        val invalid = listOf("第0-3周", "第-1-3周", "第1.5-3周", "第5-2周", "第1-3,待定周").joinToString("") { div(block("坏周", "A", it, "每周", "T")) } +
            listOf("待定", "单双周").joinToString("") { div(block("坏单双", "A", "第1-3周", it, "T")) }
        assertEquals(first, parse(table(row("节次", invalid + div(lesson), "", "", "", "", "", "", block("第八天", "A", "第1周", "每周", "T")))))
        for (bad in listOf(block("坏周课", "B", "第1-3,待定周", "每周", "李老师"), block("坏单双课", "B", "第6周", "待定", "李老师"))) {
            assertEquals(bad, first, parse(table(row("第一二节", "$lesson<br>$bad"))))
        }
    }

    @Test fun `unknown layouts are rejected as a whole instead of guessing positions or boundaries`() {
        for ((name, html) in mapOf(
            "没有编号的表" to "<table>${row("节次", lesson)}</table>",
            "没有星期表头" to "<table id='ctl00_MainContentPlaceHolder_GridScore'>${row("节次", lesson)}</table>",
            "空白格跨列" to table("<tr><td>第一二节</td><td colspan='2'></td><td>$lesson</td></tr>"),
            "节次标签跨行" to table("<tr><td rowspan='2'>说明</td><td>$lesson</td></tr>${row(lesson, lesson)}"),
            "数据行使用表头单元格" to table("<tr><th>第一二节</th><td>$lesson</td></tr>"),
            "平铺与容器混用" to table(row("第一二节", lesson + div(lesson))),
            "容器带说明文字" to table(row("第一二节", "<div><span>提示</span>${div(lesson)}</div>")),
            "记录之间有空行" to table(row("第一二节", "$lesson<br><br>$lesson")),
            "第二条记录周次无法辨认" to table(row("第一二节", "$lesson<br>" + block("后课", "B", "opaque", "每周", "李老师"))),
        )) assertEquals(name, emptyList<JwOccurrence>(), parse(html))
    }
}
