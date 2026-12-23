package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 华南农业大学：旧教务四种表格布局与新教务 Element UI 布局。 */
class JwScauParserTest {
    private fun c(day: Int, start: Int, end: Int, first: Int, last: Int, type: Int = 0, name: String = "数学", room: String = "A101", teacher: String = "李老师") =
        JwCourse(name, room, teacher, day, start, end, first, last, type)
    private fun expect(label: String, html: String, vararg expected: JwCourse) = assertJwRoutes("scau", html, expected.toList(), label)
    private fun primary(vararg cells: String) = "<table border='1'><tr>${cells.joinToString("") { "<td valign='top'>$it</td>" }}</tr></table>"

    @Test fun `采集样本逐门还原并自动识别，无关页面返回空`() {
        val source = jwResource("scau_sample.html")
        val parser = JwScauParser(source)
        assertEquals("""
            高等数学|张三|六教6A201|1|1-2|1-8|0
            大学物理|李四|主楼401|2|1-2|1-16|0
            数据结构|孙七|主楼510|4|1-2|3-15|1
            英语|王五|三教305|5|1-2|2-8|2
            体育|赵六|操场|1|3-4|1-16|0
            线性代数|陈八|七教703|2|3-4|2-12|0
            电路基础|周九|实验楼B202|3|3-4|1-16|0
            软件工程|吴十|主楼601|4|3-4|6-16|2
            操作系统|郑十一|主楼405|5|3-4|1-8|0
            数据库|王十二|主楼510|6|3-4|9-16|0
            计算机网络|林十三|实验楼C303|3|5-6|1-16|0
            编译原理|黄十四|主楼701|6|5-6|1-12|0
        """.trimIndent(), jwRows(parser.generateCourseList()))
        expect("样本", source, *parser.generateCourseList().toTypedArray())
        assertTrue(parser.confidence() >= 80)
        for (marker in listOf("border-primary", "bordercolor-fallback", "valign-top-td", "head-slice", "fullwidth-colon"))
            assertTrue(marker, "scau:$marker" in parser.matchedFeatures())
        assertEquals("只有边框一个特征", 30, JwScauParser("<table border='1'></table>").confidence())
        for (other in listOf("<table border='0'><tr><td>no courses</td></tr></table>", "<div id='kbtable'><table><tr><td><font title='老师'>test</font></td></tr></table></div>")) {
            assertTrue(other, JwScauParser(other).confidence() < 50)
            assertTrue(other, JwScauParser(other).generateCourseList().isEmpty())
        }
    }

    @Test fun `单元格写明节次时每个字段与稀疏周次都保留`() {
        fun slots(name: String, teacher: String, room: String, day: Int, nodes: IntRange, vararg weeks: Int) =
            weeks.flatMap { week -> nodes.map { JwLessonSlot(name, teacher, room, day, week, it) } }
        for ((cells, expected) in listOf(
            listOf("数学<br>(910节)(双)<br>王师<br>A101<br>2-4周,8周") to slots("数学", "王师", "A101", 1, 9..10, 2, 4, 8),
            listOf("数学(12节)<br>A101<br><br>1-3周", "英语<br>(34节)<br>李师<br>B202<br>31,61周") to
                slots("数学(12节)", "", "A101", 1, 1..2, 1, 2, 3) + slots("英语", "李师", "B202", 2, 3..4, 31, 61),
            listOf("数学<br>(12节)<br>王师<br>A<br>1周<br>物理<br>(56节)<br>陈师<br>B<br>3周") to
                slots("数学", "王师", "A", 1, 1..2, 1) + slots("物理", "陈师", "B", 1, 5..6, 3),
            listOf("数学<br>(12节)<br>王师<br>A<br>1-2周,bad") to emptyList(),
            listOf("数学<br>(12节)<br>王师<br>A<br>未知") to emptyList(),
        )) assertEquals(cells.toString(), expected.toSet(), jwLessonSlots(JwScauParser(primary(*cells.toTypedArray())).generateCourseList()))
    }

    @Test fun `带表头的旧表保留空格子占用的星期`() {
        fun cell(name: String, weeks: String) = "<td></td><td valign=top>$name<br>李老师<br>$weeks<br>A101<br>1节)</td>"
        expect("表头", "<table border=1><tr><th>节次</th><th>周一</th></tr><tr>${cell("单片机", "1-4,6-8周")}${cell("物理", "2-4周")}</tr></table>",
            c(1, 1, 2, 1, 4, name = "单片机"), c(1, 1, 2, 6, 8, name = "单片机"), c(3, 1, 2, 2, 4, name = "物理"))
    }

    @Test fun `分组表按写明的组号换算节次，越界组号拒绝`() {
        fun paired(group: String) = "<table border=1 bordercolor='#000000'><tr><td valign=top>${group}节)</td></tr><tr><td valign=top>数学：李老师<br>1-3,5周<br>A101</td></tr></table>"
        for ((group, start) in listOf("1" to 1, "2" to 3, "31" to 61, "183" to 365))
            expect("第${group}组", paired(group), c(1, start, start + 1, 1, 3), c(1, start, start + 1, 5, 5))
        for (group in listOf("0", "184", "2147483648")) expect("第${group}组", paired(group))
    }

    @Test fun `没有组号的旧表按行推算，教室在周次之前`() {
        fun indexed(rows: String, border: String = "#000000") = "<table border='1' bordercolor='$border'><tr><th>课程表</th></tr><tr><th>星期一</th><th>星期二</th></tr>$rows</table>"
        fun one(name: String, weeks: String) = "<tr><td valign=top>$name：李老师<br>A101<br>$weeks</td></tr>"
        expect("空行仍占位", indexed("<tr><td valign='top'></td><td valign='top'></td></tr><tr><td>下午</td><td valign='top'></td><td valign='top'>数学：李老师<br>A101<br>1-3,5周</td></tr>"),
            c(2, 3, 4, 1, 3), c(2, 3, 4, 5, 5))
        expect("课名后缀的周次优先，单双仍取第三行", indexed(one("数学 1-5,9-11", "1-20周单")), c(1, 1, 2, 1, 5, 1), c(1, 1, 2, 9, 11, 1))
        expect("单双写在周字后", indexed(one("数学", "1-5,9-11周单")), c(1, 1, 2, 1, 5, 1), c(1, 1, 2, 9, 11, 1))
        expect("双周对齐到首个双数周", indexed(one("数学", "1-6周双")), c(1, 1, 2, 2, 6, 2))
        for ((label, html) in listOf("倒置周次" to indexed(one("数学", "3-1周")), "其他边框颜色的表" to indexed(one("数学", "1-5周"), "#ffffff")))
            assertEquals(label, emptyList<JwCourse>(), JwScauParser(html).generateCourseList())
    }

    @Test fun `新教务页面优先用单元格节次，其次用行标签，写错时不退回默认`() {
        fun page(label: String, timing: String, blankRows: Int = 0, name: String = "数学") = "<div class='el-table__body-wrapper'><table class='el-table__body'><tbody>" +
            "<tr><td>1-2节</td>${"<td></td>".repeat(7)}</tr>".repeat(blankRows) + "<tr><td>$label</td><td><div style='position: relative'><div></div><div></div><div style='display:none'>课程</div>" +
            "<div>$name</div><div>李老师</div><div>班级</div><div>$timing</div><div>A101</div></div></td>${"<td></td>".repeat(6)}</tr></tbody></table></div>"
        expect("行标签", page("1-2节", "(2-3,5-14周)", name = "* 数学(理论)"), c(1, 1, 2, 2, 3, name = "数学(理论)"), c(1, 1, 2, 5, 14, name = "数学(理论)"))
        expect("第七行", page("16-17节", "16-17节(1-8周)", blankRows = 6), c(1, 16, 17, 1, 8))
        for ((first, last) in listOf(31 to 32, 365 to 366)) {
            expect("行标签 $first", page("$first-${last}节", "(1-3周)"), c(1, first, last, 1, 3))
            expect("单元格 $first", page("1-2节", "$first-${last}节(1-3周)"), c(1, first, last, 1, 3))
        }
        for (nodes in listOf("0-1", "2-1", "366-367", "1-2147483648")) {
            expect("行标签 $nodes", page("${nodes}节", "(1-3周)"))
            expect("单元格 $nodes", page("1-2节", "${nodes}节(1-3周)"))
        }
        val school = JwImportViewModel.parseSchoolsJson(java.io.File("src/main/assets/schools.json").readText()).single { it.name == "华南农业大学" }
        for (type in listOf(school.type!!, JwImportViewModel.detectProtocolFromUrlForTest(school.url)!!))
            assertEquals(type, listOf(c(1, 1, 2, 1, 3)), JwImportViewModel.parseHtmlStatic(page("1-2节", "(1-3周)"), type).first)
    }

    @Test fun `周次文本拆段`() {
        val parser = JwScauParser("")
        for ((text, runs) in listOf("1-4,6-8周" to listOf(Triple(1, 4, 0), Triple(6, 8, 0)), "待定" to emptyList(), "1-8单周,10-16双周" to listOf(Triple(1, 7, 1), Triple(10, 16, 2))))
            assertEquals(text, runs, parser.parseWeekRuns(text))
        assertEquals(1 to 8, parser.parseWeekRange(listOf("", "", "1-4,6-8周"), 2))
        assertEquals(0 to 0, parser.parseWeekRange(listOf("", "", "待定"), 2))
    }
}
