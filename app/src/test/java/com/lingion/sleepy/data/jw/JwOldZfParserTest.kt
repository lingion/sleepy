package com.lingion.sleepy.data.jw

import org.junit.Assert.assertEquals
import org.junit.Test

/** 老版正方（default2.aspx、xskbcx.aspx 时代）课表网格，以及同厂商的几种变体表。 */
class JwOldZfParserTest {
    private fun table(rows: String, attr: String = "id='Table1'") = "<html><body><table $attr>$rows</table></body></html>"
    private fun cell(vararg lines: String) = "<td><a href='xxdm.aspx'>${lines.joinToString("<br>")}</a></td>"
    private fun page(content: String, id: String = "Table1", span: Int = 1): String =
        "<table id='$id'><tr><td>第1节</td><td rowspan='$span'>$content</td></tr></table>"
    private val discrete = JwCourse("离散数学", "理科楼305", "陈老师", 1, 1, 2, 1, 4)

    /** issue 5：临沂大学个人课表页；星期来自列位置，同格两门课分别保留，网址没填类型时也要能兜底。 */
    @Test fun `personal timetable page keeps every course and is found without a declared type`() {
        val html = table("<tr><td>时间</td><td>星期一</td><td>星期二</td><td>星期三</td><td>星期四</td><td>星期五</td></tr>" +
            "<tr><td>第1节</td>" + cell("高等数学", "{第1-16周}", "张三", "A-101") + "<td></td>" + cell("大学英语", "{第2-16周}", "李四", "B-205") + "<td></td><td></td></tr>" +
            "<tr><td>第三节</td><td></td>" + cell("数据结构", "{第1-15周|单周}", "王五", "C-102") + "<td></td>" +
            "<td><a>大学物理<br>{第1-8周}<br>赵六<br>D-201</a><br><br><a>羽毛球<br>{第9-16周}<br>钱七<br>E-305</a></td><td></td></tr>")
        val expected = listOf(
            JwCourse("高等数学", "A-101", "张三", 1, 1, 1, 1, 16),
            JwCourse("大学英语", "B-205", "李四", 3, 1, 1, 2, 16),
            JwCourse("数据结构", "C-102", "王五", 2, 3, 3, 1, 15, 1),
            JwCourse("大学物理", "D-201", "赵六", 4, 3, 3, 1, 8),
            JwCourse("羽毛球", "E-305", "钱七", 4, 3, 3, 9, 16),
        )
        assertEquals(expected, JwOldZfParser(html).generateCourseList())
        assertEquals(expected, JwImportViewModel.tryAllParsersForTest(html))
        assertEquals(emptyList<JwCourse>(), JwOldZfParser("<html><body>空</body></html>").generateCourseList())
    }

    @Test fun `property lines shift the time teacher and room fields`() {
        for (property in listOf("通识必修", "专业必修", "学科必修", "体育必")) {
            assertEquals(property, listOf(JwCourse("课程", "A101", "张三", 1, 1, 2, 1, 16)), JwOldZfParser(
                table("<tr><td>第1节</td>" + cell("课程", property, "周一第1,2节{第1-16周}", "张三", "A101") + "</tr>")).generateCourseList())
        }
        assertEquals("四行且没有教师", listOf(JwCourse("体育", "操场", "", 1, 1, 1, 1, 16)), JwOldZfParser(
            table("<tr><td>第1节</td>" + cell("体育", "体育必", "周一第1节{第1-16周}", "操场") + "</tr>")).generateCourseList())
    }

    @Test fun `time text overrides the row header node day and span`() {
        for ((header, time, expected) in listOf(
            Triple("第3节", "周一第5节(01-02节){第1-16周}", JwCourse("课程", "A101", "张老师", 1, 1, 2, 1, 16)),
            Triple("第10节", "周天第10节{第17-17周}", JwCourse("课程", "A101", "张老师", 7, 10, 10, 17, 17)),
            Triple("第5节", "{第1周}", JwCourse("课程", "A101", "张老师", 1, 5, 5, 1, 1)),
        )) assertEquals(time, listOf(expected), JwOldZfParser(table("<tr><td>$header</td>" + cell("课程", time, "张老师", "A101") + "</tr>")).generateCourseList())
        assertEquals("时间没写节次时沿用跨行", listOf(discrete.copy(endNode = 3)),
            JwOldZfParser(page("<a href='#'>离散数学<br>{第1-4周}<br>陈老师<br>理科楼305</a>", span = 3)).generateCourseList())
    }

    @Test fun `merged row headers use their first node and do not shift weekdays`() {
        val html = table("<tr><td colspan='2'>时间</td><td>星期一</td><td>星期二</td><td>星期三</td></tr>" +
            "<tr><td colspan='2'>上午</td><td>&nbsp;</td><td>&nbsp;</td><td>&nbsp;</td></tr>" +
            "<tr><td colspan='2'>第一节-第二节</td>" + cell("高等数学", "周一第1,2节{第1-16周}", "张老师", "A101") + "<td>&nbsp;</td><td>&nbsp;</td></tr>" +
            "<tr><td colspan='2'>第3-4节</td><td>&nbsp;</td><td>&nbsp;</td>" + cell("大学英语", "周三第3,4节{第2-16周|双周}", "王老师", "B202") + "</tr>" +
            "<tr><td colspan='2'>第五节</td><td>&nbsp;</td>" + cell("大学物理", "第1-16周", "李老师", "C303") + "<td>&nbsp;</td></tr>")
        val courses = JwOldZfParser(html).generateCourseList()
        assertEquals(listOf(
            JwCourse("高等数学", "A101", "张老师", 1, 1, 2, 1, 16),
            JwCourse("大学英语", "B202", "王老师", 3, 3, 4, 2, 16, 2),
            // 周次没有花括号时不被识别，按整学期 1-20 周保留课程。
            JwCourse("大学物理", "C303", "李老师", 2, 5, 5, 1, 20),
        ), courses)
        assertEquals("跨行行头下一行开头的空格仍占星期一", listOf(discrete.copy(day = 2)), JwOldZfParser(table("<tr><td rowspan='2'>第1节</td><td></td><td></td></tr>" +
            "<tr><td></td>" + cell("离散数学", "{第1-4周}(1-2节)", "陈老师", "理科楼305") + "</tr>")).generateCourseList())
    }

    /** 空格分隔的第二种老布局：属性标记只作用于本门课，时间写在末尾时教师和教室留空而不越界。 */
    @Test fun `space separated layout resets the property flag and tolerates a trailing time`() {
        for ((text, expected) in listOf(
            "高等数学 通识必修 {第1-16周} 张老师 A101 大学英语 {第2-16周|单周} 李老师 B202" to listOf(
                JwCourse("高等数学", "A101", "张老师", 1, 1, 1, 1, 16), JwCourse("大学英语", "B202", "李老师", 1, 1, 1, 2, 16, 1)),
            "高等数学 {第1-16周}" to listOf(JwCourse("高等数学", "", "", 1, 1, 1, 1, 16)),
        )) assertEquals(text, expected, JwOldZfParser(table("<tr><td>第1,2节</td><td>$text</td></tr>"), 1).generateCourseList())
        val oneLetterProperty = page("离散数学 A {第1-4周}(1-2节) 陈老师 理科楼305")
        assertEquals(listOf(discrete), JwOldZfParser(oneLetterProperty, 1).generateCourseList())
        assertEquals("第一种布局读不出时自动换第二种", listOf(discrete), JwOldZfParser(oneLetterProperty).generateCourseList())
    }

    @Test fun `table is located by id class or weekday text`() {
        val row = "<tr><td>第1节</td>" + cell("离散数学", "{第1-4周}(1-2节)", "陈老师", "理科楼305")
        for (html in listOf(
            table("$row</tr>", "id='table1'"),
            table("$row</tr>", "id='kbgrid_table'"),
            table("$row</tr>", "class='blacktab'"),
            "<table><tr><td>导航: 首页 选课 成绩</td></tr></table>" + table("$row<td>星期一</td><td>星期二</td></tr>", ""),
        )) assertEquals(html, listOf(discrete), JwOldZfParser(html).generateCourseList())
    }

    @Test fun `rowspans reserve weekdays across following rows and expire`() {
        val html = """<table id="Table1"><tr><td>第1节</td><td rowspan="2"><a>数学<br>{第1-4周}<br>甲<br>A</a></td><td><a>物理<br>{第1-4周}<br>乙<br>B</a></td></tr>
          <tr><td>第2节</td><td><a>英语<br>{第5周}<br>丙<br>C</a></td></tr>
          <tr><td>第3节</td><td><a>历史<br>{第6周}<br>丁<br>D</a></td></tr></table>"""
        assertEquals(listOf(
            JwCourse("数学", "A", "甲", 1, 1, 2, 1, 4),
            JwCourse("物理", "B", "乙", 2, 1, 1, 1, 4),
            JwCourse("英语", "C", "丙", 2, 2, 2, 5, 5),
            JwCourse("历史", "D", "丁", 1, 3, 3, 6, 6),
        ), JwOldZfParser(html).generateCourseList())
    }

    @Test fun `generic zf replays the table tb branch without weekday header`() {
        val html = """
            <table id='table_tb'><tr><td id='td_4-5' rowspan='3'><table><tr><td>
            <p>离散数学</p><p>课程属性</p><p>理科楼305</p><p>陈老师</p><p>1-5周(单),8周</p>
            </td></tr></table></td></tr></table>
        """.trimIndent()
        assertEquals(listOf(JwCourse("离散数学", "理科楼305", "陈老师", 4, 5, 7, 1, 5, 1),
            JwCourse("离散数学", "理科楼305", "陈老师", 4, 5, 7, 8, 8)),
            JwOldZfParser(html).generateCourseList())
    }

    @Test fun `generic zf replays positional p fields`() {
        val html = """
            <table id='table1'><tr><td id='3-1' rowspan='2'><div><span class='title'>离散数学</span>
            <p>(1-2,5-6节)1-5周(单)</p><p>理科楼305</p><p>陈老师</p>
            </div></td></tr></table>
        """.trimIndent()
        assertEquals(listOf(JwCourse("离散数学", "理科楼305", "陈老师", 3, 1, 2, 1, 5, 1),
            JwCourse("离散数学", "理科楼305", "陈老师", 3, 5, 6, 1, 5, 1)),
            JwOldZfParser(html).generateCourseList())
    }

    @Test fun `class Table6 reads both layouts and its declared route`() {
        fun html(header: String, time: String) = "<table id='Table6'><tr><td>$header</td><td rowspan='2'><a href='#'>离散数学<br>$time<br>陈老师<br>理科楼305</a></td></tr></table>"
        val course = discrete.copy(endWeek = 5, type = 1)
        val periodFirst = html("第1节", "1-5单(1-2节)")
        assertEquals(listOf(course), JwOldZfParser(periodFirst).generateCourseList())
        assertEquals(listOf(course), JwParserRegistry.selectBest(periodFirst, "zf_cls").first)
        assertEquals("斜杠布局用来源跨度", listOf(course.copy(startNode = 3, endNode = 4)),
            JwOldZfParser(html("<span class='festival'>3</span>", "2节/单周(1-5)")).generateCourseList())
    }

    /** issue 5：手输地址时靠网址指纹识别协议。 */
    @Test fun `hand typed addresses resolve to their protocol`() {
        val viewModel = JwImportViewModel(android.app.Application())
        for ((url, type) in listOf(
            "http://202.199.155.33/Default2.aspx" to "zf",
            "https://jwgl.example.edu.cn/xskbcx.aspx" to "zf",
            "http://jwxt.lyu.edu.cn/jxd/" to "qz",
            "http://jwxt.ahut.edu.cn/jsxsd/" to "qz",
            "http://jwglxt.buct.edu.cn/" to "zf_new",
            "https://jwgl.hrbeu.edu.cn/jwapp/sys/wdkb/*default/index.do" to "wisedu",
            " " to null,
        )) assertEquals(url, type, viewModel.detectProtocolFromUrl(url))
    }
}
