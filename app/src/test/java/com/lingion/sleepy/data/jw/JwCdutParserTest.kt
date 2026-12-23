package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 成都理工大学：一行一周，每天十二个物理格，课程代码对照图例表。页面为按来源解析器合成。 */
class JwCdutParserTest {
    private val legend = """<table class="tab2"><tr><td><b>(G1)地质学(ID77) 学分[2.5]</b><br>
        班次-A01(一班) 教师[王]<br>班次-B02(二班) 教师[李]</td></tr></table>"""
    private fun row(week: String, cells: String) = "<tr><td class='td1'>$week</td>$cells</tr>"
    private fun page(rows: String, metadata: String = "") = metadata + "<table class='tab1'>$rows</table>"
    private fun course(code: String, span: Int = 1, room: String = "A101") = "<td colspan='$span'>$code<span class='roomcss'>$room</span></td>"
    private fun blank(span: Int = 1) = "<td colspan='$span'></td>"
    private fun parse(html: String) = JwCdutParser(html).generateCourseList().occurrences()

    @Test fun `weekly rows keep holes room changes teacher groups and all seven days`() {
        val first = course("G1A1", 2) + blank(4) + course("G1B2", 2, "B201") + blank(64) + course("G1A1")
        val second = course("G1A1", 2) + blank(4) + course("G1B2", 2, "C301")
        assertDeclaredOnly("cdut", page(row("01周", first) + row("03周", second), legend),
            meetings("地质学", "A101", "王", listOf(1, 3), 1, 1..2, credit = 2.5f), meetings("地质学", "B201", "李", 1..1, 1, 6..7, credit = 2.5f),
            meetings("地质学", "C301", "李", 3..3, 1, 6..7, credit = 2.5f), meetings("地质学", "A101", "王", 1..1, 7, 1..1, credit = 2.5f))
    }

    @Test fun `midday slot room only cells and cross midday spans do not manufacture periods`() {
        val cross = blank(4) + course("跨午间", 3) + course("后续课", 2)
        val sixth = blank(5) + course("占位课") + course("午后课")
        val roomOnly = blank(12) + "<td><span class='roomcss'>提示</span></td>" + course("未知课程", 2, "东楼")
        assertEquals(expect(meetings("后续课", "A101", "", 4..4, 1, 7..8), meetings("午后课", "A101", "", 5..5, 1, 6..6),
            meetings("未知课程", "东楼", "", 12..12, 2, 2..3)), parse(page(row("04周", cross) + row("05周", sixth) + row("12周", roomOnly))))
    }

    @Test fun `invalid spans invalidate their row and invalid weeks their record`() {
        val rows = row("01周", course("不可部分导入") + "<td colspan='1.5'>坏格</td>" + course("错位课")) +
            row("02周", blank(11) + course("跨天", 2) + course("星期二")) + row("03周", blank(84) + course("第八天")) +
            listOf("", "-1周", "1.5周", "01到02周", "0周", "367周").joinToString("") { row(it, course("坏周")) } +
            row("第 8 周", course("有效课"))
        assertEquals(meetings("有效课", "A101", "", 8..8, 1, 1..1), parse(page(rows)))
        assertEquals("跨周行合并无法定位", emptyList<JwOccurrence>(),
            parse(page(row("01周", "<td rowspan='2'>跨周课</td>") + row("02周", course("错位课")), legend)))
        assertEquals("只有 id 没有来源样式类", emptyList<JwOccurrence>(), parse("<table id='tab1'>${row("01周", course("不是协议"))}</table>"))
    }

    @Test fun `conflicting legend entries leave the code instead of picking a name and teacher`() {
        val conflicting = """<table class='tab2'><tr><td><b>(G1)甲课(ID1) 学分[2]</b><br>班次-A01(一班) 教师[甲]</td>
            <td><b>(G1)乙课(ID2) 学分[3]</b><br>班次-A01(二班) 教师[乙]</td></tr></table>"""
        assertEquals(meetings("G1A1", "A101", "", 1..1, 1, 1..1), parse(page(row("01周", course("G1A1")), conflicting)))
    }
}
